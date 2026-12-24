package net.tfminecraft.simplefactions.admin;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import net.kyori.adventure.text.Component;
import net.tfminecraft.simplefactions.economy.TreasuryActions;
import net.tfminecraft.simplefactions.economy.TreasuryTopology;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.MemberDepartures;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.installation.InstallationConstruction;
import net.tfminecraft.simplefactions.installation.handler.ConstructResult;
import net.tfminecraft.simplefactions.installation.handler.InstallationHandler;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Bank;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.settlement.Settlement;
import net.tfminecraft.simplefactions.settlement.handler.CapitalResult;
import net.tfminecraft.simplefactions.settlement.handler.SettlementHandler;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.utils.RandomRGB;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;

/**
 * Staff versions of the leader-only faction and guild commands. Each skips the
 * leader check and any price, and nothing else: the same naming, colour and
 * membership rules apply. Each returns the lines to show the staff member.
 */
public final class StaffAdminService {
	/** Faction fields staff set with {@code /faction admin set}. */
	public static final List<String> FIELDS = List.of("culture", "religion", "rulingsystem", "rulertitle");
	static final Reply NEEDS_CHARACTER = Reply.of("staff.admin.faction.move-needs-character");
	private static final Reply NONE = Reply.of("staff.admin.none");
	private static final Reply NO_BANNER = Reply.of("staff.admin.no-banner");

	private StaffAdminService() {}

	/**
	 * A move checked by {@link #previewCapital}, applied by {@link #moveCapital} once staff confirm.
	 * It holds the faction itself, so a faction deleted and refounded under the same id is not touched.
	 */
	public record CapitalMove(Faction faction, int fromCapital, int province, String name) {}

	/** Display name as the player commands store it: {@code _} for spaces, default colour, hex codes. */
	static String displayName(String input) {
		return StringFormatter.formatHex(Formatter.formatName(input));
	}

	static boolean validName(String input) {
		return !Formatter.formatId(input).isBlank();
	}

	/** Why {@code rgb} cannot be used, or null. {@code current} is the colour it replaces. */
	static Reply colourProblem(String rgb, String current) {
		return switch (FactionManager.validateRGB(rgb)) {
			case 1 -> Reply.of("common.colour-format");
			case 2 -> Reply.of("common.colour-not-a-number");
			case 3 -> Reply.of("common.colour-out-of-range");
			case 4 -> Reply.of("common.colour-reserved");
			default -> !RandomRGB.sameRGB(rgb, current) && !RandomRGB.isFree(rgb) ? Reply.of("staff.admin.colour-used") : null;
		};
	}

	static boolean isBanner(ItemStack item) {
		// Not *_BANNER_PATTERN, which has no banner meta.
		return item != null && item.getType().toString().endsWith("_BANNER");
	}

	// ---- Faction ----

	public static List<Reply> info(Faction faction) {
		List<Reply> lines = new ArrayList<>();
		lines.add(Reply.of("staff.admin.faction.heading", "faction", name(faction), "id", faction.getId()));
		lines.add(Reply.of("staff.admin.faction.leader", "leader", character(faction.getLeader())));
		lines.add(Reply.of("staff.admin.faction.size", "members", faction.getMembers().size(),
				"provinces", faction.getProvinces().size(), "colour", faction.getRGB()));
		lines.add(Reply.of("staff.admin.faction.culture", "culture", orNone(faction.getCulture()),
				"religion", orNone(faction.getReligion()), "government", orNone(faction.getGovernmentString()),
				"ruler", orNone(faction.getRulerTitle())));
		Settlement capital = faction.hasCapital() ? faction.getSettlementHandler().getByProvince(faction.getCapital()) : null;
		lines.add(Reply.of("staff.admin.faction.capital",
				"capital", faction.hasCapital() ? place(faction.getCapital(), capital) : NONE, "changes", faction.getCapitalMoves()));
		for (Settlement other : faction.getSettlementHandler().getAll()) {
			if (other != capital) lines.add(Reply.of("staff.admin.faction.settlement", "settlement", Texts.name(other.getName()),
					"id", other.getId(), "province", other.getCenterProvince()));
		}
		for (Guild guild : faction.getGuildHandler().getGuilds()) {
			if (guild.isBase()) continue;
			lines.add(Reply.of("staff.admin.faction.guild", "guild", name(guild), "id", guild.getId(),
					"leader", character(guild.getLeader()), "members", guild.getMembers().size()));
		}
		InstallationHandler installations = faction.getInstallationHandler();
		for (Installation installation : installations.getAll()) {
			lines.add(Reply.of("staff.admin.faction.installation", "installation", Texts.name(installation.getName()),
					"id", installation.getId(), "kind", installation.getKind().getDisplayName(),
					"level", installation.getLevel(), "province", installation.getProvince()));
		}
		InstallationConstruction building = installations.getPendingConstruction();
		if (building != null) {
			lines.add(Reply.of(building.isUpgrade() ? "staff.admin.faction.upgrading" : "staff.admin.faction.building",
					"installation", Texts.name(building.getName()), "id", building.getId(),
					"kind", building.getKind().getDisplayName(), "province", building.getProvince()));
		}
		lines.add(bank(faction.getBank()));
		return lines;
	}

	private static Component name(Faction faction) {
		return Texts.name(faction.getName());
	}

	private static Component name(Guild guild) {
		return Texts.name(guild.getName());
	}

	private static Reply bank(Bank bank) {
		return bank == null ? Reply.of("staff.admin.faction.no-bank")
				: Reply.of("staff.admin.faction.bank", "money", Formatter.formatMoney(bank.getWealth()));
	}

	private static Reply character(String key) {
		return key == null || key.isEmpty() ? Reply.of("staff.admin.nobody")
				: Reply.of("staff.admin.character", "name", Members.display(key), "key", key);
	}

	private static Object orNone(String value) {
		return value == null || value.isBlank() ? NONE : Texts.name(value);
	}

	/** Where a capital or guild seat is; its settlement may be gone. */
	private static Reply place(int province, Settlement settlement) {
		return settlement == null ? Reply.of("staff.admin.in-province", "province", province)
				: Reply.of("staff.admin.in-settlement", "province", province,
						"settlement", Texts.name(settlement.getName()), "id", settlement.getId());
	}

	/** Where a character belongs, searched by name or character ID across every realm. */
	public static List<Reply> who(String input) {
		List<Reply> lines = new ArrayList<>();
		for (Faction faction : FactionManager.getCopy()) {
			String key = Members.find(faction.getMembers(), input);
			if (key == null) continue;
			Component guilds = Component.empty();
			for (Guild guild : faction.getGuildHandler().getGuilds()) {
				if (guild.isBase() || !guild.isMember(key)) continue;
				guilds = guilds.append(Texts.part(guild.isLeader(key) ? "staff.admin.faction.member-guild-leader"
						: "staff.admin.faction.member-guild", "guild", name(guild), "id", guild.getId()));
			}
			lines.add(Reply.of("staff.admin.faction.member", "character", character(key),
					"faction", name(faction), "id", faction.getId(),
					"leads", key.equals(faction.getLeader()) ? Reply.of("staff.admin.faction.member-leads") : "", "guilds", guilds));
		}
		if (lines.isEmpty()) lines.add(Reply.of("staff.admin.faction.member-unknown", "name", input));
		return lines;
	}

	public static List<Reply> rename(Faction faction, String input) {
		if (!validName(input)) return List.of(Reply.of("staff.admin.faction.bad-name"));
		String old = faction.getName();
		faction.setName(displayName(input));
		FactionManager.getMap().enqueue("nation", faction.getRGB());
		return List.of(Reply.of("staff.admin.faction.renamed", "old", Texts.name(old), "faction", name(faction)));
	}

	/** {@code which} is a settlement id, or {@code capital} for the faction capital. */
	public static List<Reply> renameSettlement(Faction faction, String which, String input) {
		SettlementHandler settlements = faction.getSettlementHandler();
		Settlement settlement = null;
		if (which.equalsIgnoreCase("capital")) {
			if (faction.hasCapital()) settlement = settlements.getByProvince(faction.getCapital());
		} else {
			// Ids keep the founder's capitals, so staff need not match them.
			String id = Formatter.formatId(which);
			for (Settlement each : settlements.getAll()) {
				if (each.getId().equalsIgnoreCase(id)) settlement = each;
			}
		}
		if (settlement == null) {
			return List.of(Reply.of("staff.admin.faction.settlement-unknown", "faction", name(faction),
					"id", which, "faction-id", faction.getId()));
		}
		return List.of(settlements.rename(settlement.getCenterProvince(), input, false).getMessage());
	}

	/**
	 * Checks moving {@code faction}'s capital to {@code province}, where the staff
	 * member stands. Returns the move to confirm, or null with the refusal in {@code lines}.
	 */
	public static CapitalMove previewCapital(Player staff, Faction faction, int province, String name, List<Reply> lines) {
		if (province == -2) {
			lines.add(Reply.of("common.province-unresolved"));
			return null;
		}
		if (province == 0) {
			lines.add(Reply.of("land.admin.no-province"));
			return null;
		}
		if (!faction.ownsProvince(province)) {
			lines.add(Reply.of("staff.admin.faction.move-not-owned", "faction", name(faction),
					"province", province, "id", faction.getId()));
			return null;
		}
		SettlementHandler settlements = faction.getSettlementHandler();
		Settlement existing = settlements.getByProvince(province);
		boolean inCapital = faction.hasCapital() && faction.getCapital() == province;
		if (inCapital && existing != null) {
			lines.add(Reply.of("staff.admin.faction.move-already-there", "province", province,
					"faction", name(faction), "id", faction.getId()));
			return null;
		}
		// Only a real move goes through the treasury, which needs the character making it.
		if (faction.hasCapital() && !inCapital && Members.session(staff).isEmpty()) {
			lines.add(NEEDS_CHARACTER);
			return null;
		}
		// Also refuses a missing or invalid name when a new settlement would be founded.
		CapitalResult check = settlements.validateFactionCapital(staff, province, name);
		if (!check.isSuccess()) {
			lines.add(check.getMessage());
			return null;
		}
		if (inCapital) {
			// A capital whose settlement is gone: found it again in place, as /faction setcapital <name> does.
			lines.add(Reply.of("staff.admin.faction.move-preview-found", "settlement", Texts.name(displayName(name)),
					"faction", name(faction), "province", province));
		} else {
			lines.add(Reply.of(existing != null ? "staff.admin.faction.move-preview" : "staff.admin.faction.move-preview-new",
					"faction", name(faction), "from", faction.hasCapital() ? place(faction.getCapital(), null)
							: Reply.of("staff.admin.faction.move-from-nowhere"), "province", province,
					"settlement", Texts.name(existing != null ? existing.getName() : displayName(name))));
		}
		List<Integer> lost = faction.hasCapital() && !inCapital
				? faction.getProvinceHandler().previewProvincesLostIfCapitalMoved(province) : List.of();
		if (!lost.isEmpty()) lines.add(Reply.of("staff.admin.faction.move-loses", "faction", name(faction), "provinces", lost));
		lines.add(Reply.of("staff.admin.faction.move-how"));
		return new CapitalMove(faction, faction.getCapital(), province, existing != null ? null : name);
	}

	/** Applies a confirmed move if nothing changed since the preview. */
	public static List<Reply> moveCapital(Player staff, CapitalMove move, int standing) {
		Faction faction = move.faction();
		if (FactionManager.getByString(faction.getId()) != faction) return List.of(Reply.of("staff.admin.faction.move-faction-gone"));
		if (faction.getCapital() != move.fromCapital()) return List.of(Reply.of("staff.admin.faction.move-outdated"));
		if (standing != move.province()) {
			return List.of(Reply.of("staff.admin.faction.move-elsewhere", "province", move.province()));
		}
		if (!faction.hasCapital() || faction.getCapital() == move.province()) {
			// A first capital, or a capital without its settlement, is founded in place.
			CapitalResult result = faction.getSettlementHandler().applyFactionCapital(staff, move.province(), move.name());
			if (!result.isSuccess()) return List.of(result.getMessage());
			faction.setCapital(move.province());
			faction.getProvinceHandler().revalidateClaims();
			return List.of(result.getMessage(), Reply.of("staff.admin.faction.capital-set", "faction", name(faction),
					"province", move.province()));
		}
		// The treasury journal records the character that made the change.
		if (Members.session(staff).isEmpty()) return List.of(NEEDS_CHARACTER);
		List<Integer> before = new ArrayList<>(faction.getProvinces());
		if (!TreasuryTopology.capital(staff, faction, move.province(), move.name(), false, 0, TreasuryActions.newId(), false)) {
			return List.of(Reply.of("staff.admin.faction.move-failed"));
		}
		before.removeAll(faction.getProvinces());
		List<Reply> lines = new ArrayList<>();
		lines.add(Reply.of("staff.admin.faction.capital-moved", "faction", name(faction), "province", move.province()));
		if (!before.isEmpty()) lines.add(Reply.of("land.admin.cut-off", "faction", name(faction), "provinces", before));
		return lines;
	}

	public static List<Reply> setColour(Faction faction, String rgb) {
		String old = faction.getRGB();
		Reply problem = colourProblem(rgb, old);
		if (problem != null) return List.of(problem);
		FactionManager.getMap().enqueue("nation", old);
		faction.setRGB(rgb);
		FactionManager.getMap().enqueue("nation", faction.getRGB());
		return List.of(Reply.of("staff.admin.faction.coloured", "faction", name(faction), "colour", rgb));
	}

	public static List<Reply> setBanner(Faction faction, ItemStack held) {
		if (!isBanner(held)) return List.of(NO_BANNER);
		faction.setBanner(held);
		return List.of(Reply.of("staff.admin.faction.banner-changed", "faction", name(faction)));
	}

	public static List<Reply> set(Faction faction, String field, String input) {
		String value = input.replace("_", " ");
		if (value.startsWith("<") && value.endsWith(">")) {
			return List.of(Reply.of("staff.admin.faction.value-needed", "value", value));
		}
		switch (field.toLowerCase()) {
			case "culture" -> faction.setCulture(value);
			case "religion" -> faction.setReligion(value);
			case "rulingsystem" -> faction.setGovernment(value);
			case "rulertitle" -> faction.setRulerTitle(value);
			default -> {
				return List.of(Reply.of("staff.admin.faction.unknown-field", "field", field, "fields", String.join(", ", FIELDS)));
			}
		}
		return List.of(Reply.of("staff.admin.faction.field-set", "field", field.toLowerCase(), "faction", name(faction),
				"value", Texts.name(value)));
	}

	/** Ids staff can pass to {@link #removeInstallation}: built installations and a new one under construction. */
	public static List<String> installationIds(Faction faction) {
		InstallationHandler installations = faction.getInstallationHandler();
		List<String> ids = new ArrayList<>();
		for (Installation installation : installations.getAll()) ids.add(installation.getId());
		InstallationConstruction building = installations.getPendingConstruction();
		if (building != null && !building.isUpgrade()) ids.add(building.getId());
		return ids;
	}

	/** The leader's {@code /faction deconstruct}: takes down an installation or cancels its construction. */
	public static List<Reply> removeInstallation(Faction faction, String input) {
		String id = input;
		// Ids keep the builder's capitals, so staff need not match them.
		for (String each : installationIds(faction)) {
			if (each.equalsIgnoreCase(input)) id = each;
		}
		ConstructResult result = faction.getInstallationHandler().deconstruct(id);
		if (result.isSuccess()) return List.of(result.getMessage());
		return List.of(Reply.of("staff.admin.faction.installation-refused", "reason", result.getMessage(), "faction-id", faction.getId()));
	}

	/** Removes a character from the faction and any guild in it; leaders must be replaced first. */
	public static List<Reply> kick(Faction faction, String input) {
		String key = Members.find(faction.getMembers(), input);
		if (key == null) return List.of(Reply.of("staff.admin.faction.no-member", "faction", name(faction), "name", input));
		if (key.equals(faction.getLeader())) {
			return List.of(Reply.of("staff.admin.faction.kick-leader", "player", Members.display(key), "faction", name(faction)));
		}
		for (Guild guild : faction.getGuildHandler().getGuilds()) {
			if (!guild.isBase() && guild.isLeader(key)) {
				return List.of(Reply.of("staff.admin.faction.kick-guild-leader", "player", Members.display(key), "guild", name(guild)));
			}
		}
		MemberDepartures.leaveRealm(faction, key, false);
		Members.online(key).ifPresent(kicked -> Texts.send(kicked, "staff.removed-from-faction", "faction", name(faction)));
		return List.of(Reply.of("staff.admin.faction.kicked", "player", Members.display(key), "faction", name(faction)));
	}

	// ---- Guild ----

	/** The refusal for a faction's main guild, whose settings are the faction's own; null for any other guild. */
	static Reply baseGuild(Guild guild, String instead) {
		return guild.isBase() ? Reply.of("staff.admin.guild.is-main", "id", guild.getId(), "faction", name(guild.getFaction()),
				"command", instead, "faction-id", guild.getFaction().getId()) : null;
	}

	public static List<Reply> guildInfo(Guild guild) {
		List<Reply> lines = new ArrayList<>();
		Faction faction = guild.getFaction();
		lines.add(Reply.of("staff.admin.guild.heading", "guild", name(guild), "id", guild.getId()));
		lines.add(Reply.of(guild.isBase() ? "staff.admin.guild.faction-main" : "staff.admin.guild.faction",
				"faction", name(faction), "id", faction.getId()));
		lines.add(Reply.of("staff.admin.faction.leader", "leader", character(guild.getLeader())));
		List<String> names = new ArrayList<>();
		for (String member : guild.getMembers()) names.add(Members.display(member));
		lines.add(Reply.of("staff.admin.guild.members", "count", names.size(), "members", String.join(", ", names)));
		Settlement seat = guild.hasCapital() ? faction.getSettlementHandler().getByProvince(guild.getCapital()) : null;
		lines.add(Reply.of("staff.admin.guild.seat", "seat", guild.hasCapital() ? place(guild.getCapital(), seat) : NONE,
				"colour", guild.getRGB()));
		lines.add(bank(guild.getBank()));
		return lines;
	}

	public static List<Reply> guildRename(Guild guild, String input) {
		Reply base = baseGuild(guild, "rename");
		if (base != null) return List.of(base);
		if (!validName(input)) return List.of(Reply.of("staff.admin.guild.bad-name"));
		String old = guild.getName();
		guild.setName(displayName(input));
		return List.of(Reply.of("staff.admin.guild.renamed", "old", Texts.name(old), "guild", name(guild)));
	}

	public static List<Reply> guildSetColour(Guild guild, String rgb) {
		Reply base = baseGuild(guild, "setcolour");
		if (base != null) return List.of(base);
		Reply problem = colourProblem(rgb, guild.getRGB());
		if (problem != null) return List.of(problem);
		guild.setRGB(rgb);
		return List.of(Reply.of("staff.admin.guild.coloured", "guild", name(guild), "colour", rgb));
	}

	public static List<Reply> guildSetBanner(Guild guild, ItemStack held) {
		Reply base = baseGuild(guild, "setbanner");
		if (base != null) return List.of(base);
		if (!isBanner(held)) return List.of(NO_BANNER);
		guild.setBanner(held);
		return List.of(Reply.of("staff.admin.guild.banner-changed", "guild", name(guild)));
	}

	/** Sends a member back to the faction's main guild, as a guild leader's kick does. */
	public static List<Reply> guildKick(Guild guild, String input) {
		Reply base = baseGuild(guild, "kick");
		if (base != null) return List.of(base);
		String key = Members.find(guild.getMembers(), input);
		if (key == null) return List.of(Reply.of("staff.admin.guild.no-member", "guild", name(guild), "name", input));
		if (guild.isLeader(key)) {
			return List.of(Reply.of("staff.admin.guild.kick-leader", "player", Members.display(key), "guild", name(guild)));
		}
		MemberDepartures.leaveGuild(guild, key);
		Members.online(key).ifPresent(kicked -> Texts.send(kicked, "staff.removed-from-guild", "guild", name(guild),
				"faction", name(guild.getFaction())));
		return List.of(Reply.of("staff.admin.guild.kicked", "player", Members.display(key), "guild", name(guild),
				"faction", name(guild.getFaction())));
	}
}
