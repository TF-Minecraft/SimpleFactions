package net.tfminecraft.simplefactions.war.stats;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;

import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.war.battle.ui.BattlePermissions;
import net.tfminecraft.tlibs.feedback.Message;
import net.tfminecraft.simplefactions.messages.MenuText;

/**
 * The {@code /battle stats} command, the one-line notice when a battle ends, the staff
 * fighter table in chat, and the formatting the menu shares.
 */
public final class BattleStatsView {
	static final DateTimeFormatter DATE =
			DateTimeFormatter.ofPattern("d MMM yyyy HH:mm 'UTC'", Locale.ENGLISH).withZone(ZoneOffset.UTC);

	private BattleStatsView() {
	}

	/** {@code /battle stats [page | <id> [table] | war [<war>]]} opens the stats menu. */
	public static void command(Player player, String[] args) {
		boolean staff = BattlePermissions.isAdmin(player);
		if (Members.key(player) == null && !staff) {
			Texts.send(player, "battle.stats.no-character");
			return;
		}
		if (args.length >= 2 && args[1].equalsIgnoreCase("war")) {
			if (args.length >= 3) {
				BattleStatsMenu.war(player, args[2]);
			} else {
				BattleStatsMenu.wars(player, 1);
			}
			return;
		}
		if (args.length >= 2 && !args[1].matches("[0-9]{1,6}")) {
			BattleRecord record = BattleStatsArchive.get(args[1].toLowerCase(Locale.ROOT));
			if (record == null || (!staff && record.fighter(Members.key(player)) == null)) {
				Texts.send(player, "battle.stats.unknown");
			} else if (staff && args.length >= 3 && args[2].equalsIgnoreCase("table")) {
				fighterTable(player, record);
			} else {
				BattleStatsMenu.battle(player, record, 1);
			}
			return;
		}
		BattleStatsMenu.home(player, args.length >= 2 ? Integer.parseInt(args[1]) : 1);
	}

	/** One clickable line to every online fighter of a just-finished battle. */
	static void announce(BattleRecord record) {
		Message over = Texts.get("battle.stats.over", "battle", Texts.name(record.name), "id", record.id);
		for (FighterStats fighter : record.fighters) {
			Player player = Members.player(fighter.key);
			if (player != null && player.isOnline()) {
				over.send(player);
			}
		}
	}

	/** Staff only: every fighter's line and the class shares, in chat for copying. */
	static void fighterTable(Player player, BattleRecord record) {
		List<FighterStats> ranked = new ArrayList<>(record.fighters);
		ranked.sort(Comparator.comparingInt((FighterStats f) -> f.kills).thenComparingDouble(f -> f.damage).reversed());
		Texts.send(player, "battle.admin.stats.heading", "battle", Texts.name(record.name));
		for (FighterStats f : ranked) {
			Texts.send(player, "battle.admin.stats.fighter", "fighter", f.name, "side", f.side, "class", classSuffix(f),
					"kills", f.kills, "assists", f.assists, "deaths", f.deaths, "team-kills", f.teamKills,
					"damage", round(f.damage), "healing", round(f.healing), "cc", round(f.cc),
					"friendly-damage", round(f.friendlyDamage), "friendly-cc", round(f.friendlyCc),
					"taken", round(f.damageTaken),
					"blocked", f.blockedHits > 0 ? Reply.of("battle.admin.stats.blocked", "count", f.blockedHits) : "",
					"logouts", f.logouts > 0 ? Reply.of("battle.admin.stats.logouts", "count", f.logouts) : "");
		}
		Texts.send(player, "battle.admin.stats.classes");
		for (ClassShare share : shares(record)) {
			Texts.send(player, "battle.admin.stats.class",
					"class", share.name() == null ? Reply.of("battle.admin.stats.no-class") : share.name(),
					"fighters", share.fighters(), "damage", share.damage(), "healing", share.healing(),
					"kills", share.kills(), "all-kills", share.allKills());
		}
	}

	/** What one class did in a battle; the name is null for fighters without a class. */
	private record ClassShare(String name, int fighters, String damage, String healing, int kills, int allKills) {
	}

	private static List<ClassShare> shares(BattleRecord record) {
		double damage = 0;
		double healing = 0;
		int kills = 0;
		Map<String, double[]> byClass = new LinkedHashMap<>();
		for (FighterStats f : record.fighters) {
			double[] sums = byClass.computeIfAbsent(f.className, c -> new double[4]);
			sums[0]++;
			sums[1] += f.damage;
			sums[2] += f.healing;
			sums[3] += f.kills;
			damage += f.damage;
			healing += f.healing;
			kills += f.kills;
		}
		List<ClassShare> shares = new ArrayList<>();
		for (Map.Entry<String, double[]> entry : byClass.entrySet()) {
			double[] sums = entry.getValue();
			shares.add(new ClassShare(entry.getKey(), (int) sums[0], percent(sums[1], damage), percent(sums[2], healing),
					(int) sums[3], kills));
		}
		return shares;
	}

	/** For the menu, per class: fighters, share of damage, share of healing, kills. */
	static List<String> classShares(BattleRecord record) {
		List<String> lines = new ArrayList<>();
		MenuText.add(lines, "menu.stats.classes");
		for (ClassShare share : shares(record)) {
			MenuText.add(lines, "menu.stats.class",
					"class", share.name() == null ? MenuText.word("battle.admin.stats.no-class") : share.name(),
					"fighters", share.fighters(), "damage", share.damage(), "healing", share.healing(),
					"kills", share.kills(), "all-kills", share.allKills());
		}
		return lines;
	}

	/** 1 + how many fighters did strictly better, so ties share a place. */
	static int rank(List<FighterStats> fighters, FighterStats own, ToDoubleFunction<FighterStats> value) {
		double mine = value.applyAsDouble(own);
		int better = 0;
		for (FighterStats other : fighters) {
			if (value.applyAsDouble(other) > mine) {
				better++;
			}
		}
		return better + 1;
	}

	static String duration(long millis) {
		long minutes = Math.max(0, millis) / 60_000L;
		return minutes >= 60 ? minutes / 60 + "h " + minutes % 60 + "m" : minutes + "m";
	}

	static String kind(BattleRecord record) {
		String type = switch (record.type == null ? "" : record.type) {
			case "" -> MenuText.word("menu.stats.kind-battle");
			case "FIELD" -> MenuText.word("menu.stats.kind-field");
			case "SIEGE" -> MenuText.word("menu.stats.kind-siege");
			case "RAID" -> MenuText.word("menu.stats.kind-raid");
			default -> record.type.charAt(0) + record.type.substring(1).toLowerCase(Locale.ROOT);
		};
		if (record.naval) type = MenuText.word("menu.stats.kind-naval", "kind", type.toLowerCase(Locale.ROOT));
		return record.raid ? MenuText.word("menu.stats.kind-in-raid", "kind", type) : type;
	}

	static String reason(String endReason) {
		return switch (endReason == null ? "" : endReason) {
			case "SIDE_WIN" -> MenuText.word("menu.stats.reason-won");
			case "RETREAT" -> MenuText.word("menu.stats.reason-retreat");
			case "TIMER" -> MenuText.word("menu.stats.reason-time");
			case "CONTROL" -> MenuText.word("menu.stats.reason-control");
			case "WAR_ENDED" -> MenuText.word("menu.stats.reason-war-ended");
			case "RAID_CLEARED" -> MenuText.word("menu.stats.reason-raid-over");
			default -> MenuText.word("menu.stats.reason-other");
		};
	}

	static String classSuffix(FighterStats fighter) {
		return fighter.className == null ? "" : ", " + fighter.className;
	}

	static String round(double value) {
		return Long.toString(Math.round(value));
	}

	static String percent(double part, double total) {
		return (total <= 0 ? 0 : Math.round(part * 100 / total)) + "%";
	}
}
