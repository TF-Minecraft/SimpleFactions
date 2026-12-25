package net.tfminecraft.simplefactions.war.declare;

import java.util.ArrayList;
import java.util.List;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.diplomacy.RelationType;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.income.TradeBreakdown;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.FactionModifier;
import net.tfminecraft.simplefactions.settlement.Settlement;
import net.tfminecraft.simplefactions.tiers.Title;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.war.resolution.PillageApplyService;
import net.tfminecraft.simplefactions.war.resolution.WarReparationsService;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;

/**
 * What a war would win, shown while a leader browses the declare menus, so they can
 * judge a war before asking staff for a code. Money figures use today's trade income.
 */
public final class WarGoalPreview {
	private WarGoalPreview() {}

	/** Every decisive war ends in reparations from the loser, whatever the goal. */
	public static List<String> reparations(Faction attacker, Faction defender) {
		List<String> lines = new ArrayList<>();
		String percent = percent(Cache.warReparationsIncomePercent);
		int days = Cache.warReparationsDays;
		double won = dailyReparations(defender);
		MenuText.add(lines, "menu.declare.if-you-win", "faction", Texts.name(defender.getName()), "percent", percent,
				"days", days, "daily", money(won), "total", money(won * days));
		MenuText.add(lines, "menu.declare.if-you-lose", "daily", money(dailyReparations(attacker)));
		return lines;
	}

	/** The reparations a defeated faction and its subjects would pay a day, at today's income. */
	public static double dailyReparations(Faction payer) {
		double total = 0;
		for (Faction faction : WarReparationsService.payerAndVassals(payer)) {
			for (Guild guild : faction.getGuildHandler().getGuilds()) {
				TradeBreakdown trade = guild.getTradeBreakdown();
				total += trade == null ? 0 : Math.max(0, trade.getIncome());
			}
		}
		return total * Cache.warReparationsIncomePercent / 100.0;
	}

	/** The defender's relation toward the attacker after a subjugation or tributary win. */
	public static List<String> subjectEffects(RelationType type, Faction attacker, Faction defender) {
		List<String> lines = new ArrayList<>();
		if (type == null) {
			return lines;
		}
		if (type.hasGiveModifiers()) {
			MenuText.add(lines, "menu.declare.you-get");
			for (FactionModifier mod : type.getGiveModifiers()) {
				MenuText.add(lines, "menu.declare.effect", "effect",
						Texts.name(new FactionModifier(defender, mod).getString(attacker)));
			}
		}
		if (type.hasRecieveModifiers()) {
			MenuText.add(lines, "menu.declare.they-get");
			for (FactionModifier mod : type.getRecieveModifiers()) {
				MenuText.add(lines, "menu.declare.effect", "effect",
						Texts.name(new FactionModifier(attacker, mod).getString(defender)));
			}
		}
		return lines;
	}

	public static List<String> usurp(Faction defender) {
		List<String> lines = new ArrayList<>();
		Title title = defender.getHighestTitle();
		if (title != null) {
			MenuText.add(lines, "menu.declare.usurp-title", "title", MenuText.coloured(title.getName()));
		}
		int subjects = RelationManager.getSubjects(defender).size();
		if (subjects > 0) {
			MenuText.add(lines, "menu.declare.usurp-subjects", "count", subjects);
		}
		MenuText.add(lines, "menu.declare.usurp-result");
		return lines;
	}

	public static List<String> pillage(Settlement settlement) {
		List<Guild> guilds = PillageApplyService.guildsIn(settlement);
		return MenuText.lines(guilds.size() == 1 ? "menu.declare.loot-one-guild" : "menu.declare.loot",
				"amount", money(PillageApplyService.previewLoot(guilds)), "days", Cache.pillageLootDays,
				"guilds", guilds.size(), "percent", percent(Math.abs(Cache.pillageTradeHitPercent)),
				"recovery", Cache.pillageTradeHitDays);
	}

	/** The richest settlement the attacker may pillage, or null when none is eligible. */
	public static List<String> bestPillage(List<PillageEligibility.PillageSettlementOption> options) {
		double best = -1;
		String name = null;
		for (PillageEligibility.PillageSettlementOption option : options) {
			if (!option.eligible()) {
				continue;
			}
			double loot = PillageApplyService.previewLoot(PillageApplyService.guildsIn(option.settlement()));
			if (loot > best) {
				best = loot;
				name = option.settlement().getName();
			}
		}
		return name == null ? null : MenuText.lines("menu.declare.best-loot", "amount", money(best),
				"settlement", Texts.name(name));
	}

	private static String money(double amount) {
		return Formatter.formatMoney(amount);
	}

	private static String percent(double percent) {
		return percent == Math.rint(percent) ? String.valueOf((long) percent) : String.valueOf(percent);
	}
}
