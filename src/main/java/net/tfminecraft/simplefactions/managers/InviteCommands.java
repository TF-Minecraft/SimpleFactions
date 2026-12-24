package net.tfminecraft.simplefactions.managers;

import net.tfminecraft.simplefactions.identity.Members;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.Reply;

/**
 * Faction and guild invites: Accept/Decline chat buttons, {@code join [id]} and {@code decline <id>}.
 * {@code /faction decline} without an id still answers diplomatic requests.
 */
public final class InviteCommands {

	private static final String FACTION = "faction";
	private static final String GUILD = "guild";

	private InviteCommands() {}

	public static boolean handles(String command, String[] args) {
		if (!command.equalsIgnoreCase(FACTION) && !command.equalsIgnoreCase(GUILD)) return false;
		if (args.length == 0) return false;
		if (args[0].equalsIgnoreCase("join")) return args.length <= 2;
		return args[0].equalsIgnoreCase("decline") && args.length == 2;
	}

	public static boolean handle(Player p, String command, String[] args) {
		boolean guild = command.equalsIgnoreCase(GUILD);
		if (Members.key(p) == null) {
			CommandManager.NO_CHARACTER.send(p);
			return true;
		}
		if (args[0].equalsIgnoreCase("decline")) {
			if (guild) declineGuild(p, args[1]);
			else declineFaction(p, args[1]);
		} else if (args.length == 2) {
			if (guild) joinGuild(p, args[1]);
			else joinFaction(p, args[1]);
		} else if (guild) {
			List<Guild> invites = guildInvites(Members.key(p));
			joinOnlyInvite(p, GUILD, invites.stream().map(Guild::getId).toList(),
					invites.stream().map(Guild::getName).toList());
		} else {
			List<Faction> invites = factionInvites(Members.key(p));
			joinOnlyInvite(p, FACTION, invites.stream().map(Faction::getId).toList(),
					invites.stream().map(Faction::getName).toList());
		}
		return true;
	}

	/** The Accept/Decline line sent under an invite. */
	public static Reply buttons(String command, String id) {
		return Reply.of(command.equals(GUILD) ? "invite.guild.buttons" : "invite.faction.buttons", "id", id);
	}

	private static void joinOnlyInvite(Player p, String command, List<String> ids, List<String> names) {
		if (ids.isEmpty()) {
			Texts.send(p, command.equals(GUILD) ? "invite.guild.none" : "invite.faction.none");
			return;
		}
		if (ids.size() == 1) {
			if (command.equals(GUILD)) joinGuild(p, ids.get(0));
			else joinFaction(p, ids.get(0));
			return;
		}
		Texts.send(p, command.equals(GUILD) ? "invite.guild.several" : "invite.faction.several", "count", ids.size());
		for (int i = 0; i < ids.size(); i++) {
			Texts.send(p, "invite.line", "name", Texts.name(names.get(i)), "buttons", buttons(command, ids.get(i)));
		}
	}

	/** Ids of the player's pending invites that start with {@code prefix}, for tab completion. */
	public static List<String> inviteIds(String command, String player, String prefix) {
		List<String> ids = command.equalsIgnoreCase(GUILD)
				? guildInvites(player).stream().map(Guild::getId).toList()
				: factionInvites(player).stream().map(Faction::getId).toList();
		String start = prefix.toLowerCase(Locale.ROOT);
		return new ArrayList<>(ids.stream().filter(id -> id.toLowerCase(Locale.ROOT).startsWith(start)).toList());
	}

	static List<Guild> guildInvites(String player) {
		List<Guild> invites = new ArrayList<>();
		for (Faction f : FactionManager.factions) {
			for (Guild g : f.getGuildHandler().getGuilds()) {
				if (g.isInvited(player)) invites.add(g);
			}
		}
		return invites;
	}

	static List<Faction> factionInvites(String player) {
		List<Faction> invites = new ArrayList<>();
		for (Faction f : FactionManager.factions) {
			if (f.isInvited(player)) invites.add(f);
		}
		return invites;
	}

	private static void joinGuild(Player p, String id) {
		if (FactionManager.getGuildByLeader(Members.key(p)) != null) {
			Texts.send(p, "invite.guild.you-lead-one");
			return;
		}
		if (!FactionManager.canJoinGuild(p)) {
			Texts.send(p, "guild.already-in-one");
			return;
		}
		Guild g = FactionManager.getGuildByString(id);
		if (g == null) {
			Texts.send(p, "guild.unknown-id", "id", id);
			return;
		}
		Guild previous = FactionManager.getGuildByMember(Members.key(p));
		// An invite sent while they had no faction must not move them out of one they joined since.
		if (previous != null && previous.getFaction() != g.getFaction()) {
			Texts.send(p, "invite.guild.leave-first", "faction", Texts.name(previous.getFaction().getName()));
			return;
		}
		if (!g.consumeInvite(Members.key(p))) {
			Texts.send(p, "invite.guild.not-invited");
			return;
		}
		if (previous != null) {
			previous.kick(Members.key(p));
		}
		g.addMember(Members.key(p));
		Texts.send(p, "guild.joined-yours", "guild", Texts.name(g.getName()));
		g.getFaction().updatePrestige();
		tellOthers(g.getFaction(), p,
				Reply.of("guild.joined", "player", Members.name(p), "guild", Texts.name(g.getName())));
	}

	private static void joinFaction(Player p, String id) {
		if (FactionManager.getByMember(Members.key(p)) != null) {
			Texts.send(p, "invite.faction.leave-first");
			return;
		}
		Faction f = FactionManager.getByString(id);
		if (f == null) {
			Texts.send(p, "invite.faction.unknown");
			return;
		}
		if (net.tfminecraft.simplefactions.guild.HeldRealms.isHeld(f)) {
			Texts.send(p, "invite.faction.no-living-members", "faction", Texts.name(f.getName()));
			return;
		}
		if (!f.consumeInvite(Members.key(p))) {
			Texts.send(p, "invite.faction.not-invited");
			return;
		}
		f.addMember(Members.key(p));
		Texts.send(p, "faction.joined-yours", "faction", Texts.name(f.getName()));
		f.updatePrestige();
		tellOthers(f, p, Reply.of("faction.joined", "player", Members.name(p)));
	}

	private static void declineGuild(Player p, String id) {
		Guild g = FactionManager.getGuildByString(id);
		if (g != null && net.tfminecraft.simplefactions.guild.LeaderlessGuilds.decline(p, g)) return;
		if (g == null || !g.consumeInvite(Members.key(p))) {
			Texts.send(p, "invite.guild.none-from-it");
			return;
		}
		Texts.send(p, "invite.declined-yours", "name", Texts.name(g.getName()));
		tellLeader(g.getLeader(), p, g.getName());
	}

	private static void declineFaction(Player p, String id) {
		Faction f = FactionManager.getByString(id);
		if (f == null || !f.consumeInvite(Members.key(p))) {
			Texts.send(p, "invite.faction.none-from-it");
			return;
		}
		Texts.send(p, "invite.declined-yours", "name", Texts.name(f.getName()));
		tellLeader(f.getLeader(), p, f.getName());
	}

	private static void tellOthers(Faction f, Player joiner, Reply message) {
		for (Player pl : Bukkit.getOnlinePlayers()) {
			if (!pl.equals(joiner) && f.getMembers().contains(Members.key(pl))) {
				message.send(pl);
			}
		}
	}

	private static void tellLeader(String leader, Player decliner, String name) {
		Members.online(leader).ifPresent(online ->
				Texts.send(online, "invite.declined", "player", Members.name(decliner), "name", Texts.name(name)));
	}
}
