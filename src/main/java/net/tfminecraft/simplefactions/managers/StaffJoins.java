package net.tfminecraft.simplefactions.managers;

import java.util.List;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.HeldRealms;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.mercenary.MercenaryResult;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompanies;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompany;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompanyService;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryEligibility;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.battle.campaign.warband.CampaignWarbandBattleService;
import net.tfminecraft.simplefactions.war.battle.campaign.warband.CampaignWarbandSignupService;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.tlibs.character.CharacterInfo;

/**
 * Staff tools that put a character straight into a guild, mercenary company or
 * warband. They skip the invite; a warband forcejoin also skips the signup hours,
 * the roster cap and the rejoin block. Every other joining rule still applies.
 * Each returns what to show the staff member.
 */
public final class StaffJoins {
	private StaffJoins() {}

	static String noMatch(String input) {
		return "§cNo living character matches " + input + "§c; use an online character's name or a character ID";
	}

	/** Typed character IDs reach offline and dead characters too, so only the living pass. */
	private static String living(String input) {
		String key = Members.findOnline(input);
		return key != null && Members.info(key).map(CharacterInfo::alive).orElse(false) ? key : null;
	}

	/** {@code /guild forcejoin}: a stranger or a member of the base guild joins a guild of the same realm. */
	public static String guild(Guild guild, String input) {
		if (guild.isBase()) return "§cThis is the base guild, use /faction forcejoin instead";
		Faction realm = guild.getFaction();
		if (HeldRealms.isClosing(realm)) return HeldRealms.CLOSING;
		String key = living(input);
		if (key == null) return noMatch(input);
		if (guild.isMember(key)) return "§c" + Members.display(key) + " §cis already in " + guild.getName();
		Guild current = FactionManager.getGuildByMember(key);
		if (current != null && current.getFaction() != realm) {
			return "§c" + Members.display(key) + " §cbelongs to " + current.getFaction().getName()
					+ "§c, another faction";
		}
		if (current != null && !current.isBase()) {
			return "§c" + Members.display(key) + " §cis already in the guild " + current.getName();
		}
		if (current != null && current.isLeader(key)) {
			return "§c" + Members.display(key) + " §cleads the faction and cannot join a guild";
		}
		guild.addMember(key);
		realm.updatePrestige();
		Members.online(key).ifPresent(joiner -> joiner.sendMessage("§aStaff added you to the guild " + guild.getName()));
		// The whole realm hears of it, as with an accepted invite.
		List<String> realmMembers = realm.getMembers();
		for (Player online : Bukkit.getOnlinePlayers()) {
			String member = Members.key(online);
			if (member != null && !member.equals(key) && realmMembers.contains(member)) {
				online.sendMessage("§a" + Members.display(key) + " joined the guild " + guild.getName() + "§a!");
			}
		}
		return "§aAdded " + Members.display(key) + " §ato " + guild.getName();
	}

	/** {@code /company admin add}: enlists a character in a free slot. */
	public static String company(MercenaryCompany company, String input) {
		String key = living(input);
		if (key == null) return noMatch(input);
		// The service words these two refusals for the joining player, so staff get their own.
		if (!MercenaryEligibility.canJoin(key)) {
			return "§c" + Members.display(key) + " §cdoes not have the mercenary trait, so cannot enlist";
		}
		MercenaryCompany current = MercenaryCompanies.findByMember(key);
		if (current != null) return "§c" + Members.display(key) + " §calready serves in " + current.getName();
		MercenaryResult result = MercenaryCompanyService.join(company, key);
		if (!result.ok()) return "§cCannot enlist " + Members.display(key) + ": " + result.message();
		Members.online(key).ifPresent(joiner -> joiner.sendMessage("§aStaff enlisted you in " + company.getName() + "."));
		Members.online(company.getLeader()).ifPresent(leader ->
				leader.sendMessage("§a" + Members.display(key) + " signed on with the company."));
		return "§aEnlisted " + Members.display(key) + " §ain " + company.getName();
	}

	/** {@code /warband forcejoin}: signs a character up as if the warband were open to them. */
	public static Reply warband(Warband warband, String input) {
		String key = living(input);
		UUID account = key == null ? null : Members.accountId(key).orElse(null);
		if (account == null) return Reply.of("warband.admin.no-match", "name", input);
		if (holdsSlot(warband, account, key)) {
			return Reply.of("warband.admin.already-in", "player", Members.display(key), "warband", warband.getId());
		}
		Faction faction = FactionManager.getByMember(key);
		if (warband.isFaction() && faction == null) {
			return Reply.of("warband.admin.needs-faction", "player", Members.display(key));
		}
		Player online = Members.player(key);
		Reply failure = CampaignWarbandSignupService.staffSignupMember(account, key, warband, faction, online);
		if (failure != null) {
			return Reply.of("warband.admin.cannot-add", "player", Members.display(key), "reason", failure.plain());
		}
		if (online != null) Texts.send(online, "warband.staff-added", "warband", warband.getId());
		return Reply.of("warband.admin.added", "player", Members.display(key), "warband", warband.getId());
	}

	/** {@code /warband forcekick}: takes a character out of any warband, as if they had been dismissed. */
	public static Reply warbandKick(Warband warband, String input) {
		Reply refusal = kickRefusal(warband, input);
		if (refusal != null) return refusal;
		String key = Members.findOnline(input);
		UUID account = Members.accountId(key).orElseThrow();
		Player online = Members.player(key);
		CampaignWarbandBattleService.processLeave(account, online, warband, false);
		if (online != null) Texts.send(online, "warband.staff-removed", "warband", warband.getId());
		return Reply.of("warband.admin.removed", "player", Members.display(key), "warband", warband.getId());
	}

	/** Why {@code /warband forcekick} would refuse, or null when it would remove the character. */
	public static Reply kickRefusal(Warband warband, String input) {
		String key = Members.findOnline(input);
		UUID account = key == null ? null : Members.accountId(key).orElse(null);
		if (account == null || !warband.hasMember(account)) {
			return Reply.of("warband.admin.not-in", "player", input, "warband", warband.getId());
		}
		if (!holdsSlot(warband, account, key)) {
			String held = Members.key(warband.getMemberCharacter(account).orElseThrow());
			return Reply.of("warband.admin.slot-held", "player", Members.display(key), "warband", warband.getId(),
					"holder", Members.display(held), "key", held);
		}
		if (!warband.isFaction() && account.equals(warband.getLeaderId())) {
			return Reply.of("warband.admin.leads", "player", Members.display(key), "warband", warband.getId());
		}
		return null;
	}

	/** The account is in the warband as this character; an old slot with no character recorded counts too. */
	private static boolean holdsSlot(Warband warband, UUID account, String key) {
		if (!warband.hasMember(account)) return false;
		var held = warband.getMemberCharacter(account);
		return held.isEmpty() || key.equals(Members.key(held.get()));
	}
}
