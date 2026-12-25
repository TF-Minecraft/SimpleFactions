package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.identity.Members;

import net.tfminecraft.simplefactions.espionage.EspionageAccess;
import net.tfminecraft.simplefactions.espionage.IntelligenceLedger;
import net.tfminecraft.simplefactions.espionage.EspionageService;
import net.tfminecraft.simplefactions.war.freeze.PreparationFreeze;
import net.tfminecraft.simplefactions.util.LegacyModelData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.enums.FactionModifiers;
import net.tfminecraft.simplefactions.enums.GuildModifier;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.guild.branch.Branch;
import net.tfminecraft.simplefactions.guild.branch.BranchModifier;
import net.tfminecraft.simplefactions.guild.income.Cashflow;
import net.tfminecraft.simplefactions.guild.income.GuildDonation;
import net.tfminecraft.simplefactions.guild.income.Ledger;
import net.tfminecraft.simplefactions.guild.income.LedgerHistory;
import net.tfminecraft.simplefactions.guild.loans.Loan;
import net.tfminecraft.simplefactions.guild.loans.LoanHandler;
import net.tfminecraft.simplefactions.guild.upgrade.Upgrade;
import net.tfminecraft.simplefactions.guild.upgrade.UpgradeExpansion;
import net.tfminecraft.simplefactions.loaders.RankLoader;
import net.tfminecraft.simplefactions.loaders.RelationLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.income.BranchIncomePreview;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.FactionModifier;
import net.tfminecraft.simplefactions.objects.Modifier;
import net.tfminecraft.simplefactions.rest.RestServer;
import net.tfminecraft.simplefactions.war.resolution.PillageTradeHit;
import net.tfminecraft.simplefactions.utils.FactionRanker;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.utils.HomeSettlementNames;
import net.tfminecraft.simplefactions.guild.income.DividendBreakdown;
import net.tfminecraft.simplefactions.enums.MenuItemType;
import net.tfminecraft.simplefactions.enums.RankType;
import net.tfminecraft.simplefactions.keys.Keys;
import net.tfminecraft.tlibs.objects.api.ItemAPI;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;
import net.tfminecraft.tlibs.utils.TimeFormatter;
import net.tfminecraft.tlibs.TLibs;

public class GuildCreator {
	private static final long TOP_INCOMES_TTL_MS = 10_000;
	private static final Map<Guild, Double> topIncomes = new HashMap<>();
	private static long topIncomesAt;

	/**
	 * Net income of a guild for the Top 5 list. Each one walks a ledger, and every guild menu
	 * paint lists every guild, so the figures are reused for a few seconds.
	 */
	private static double topIncome(Guild guild) {
		long now = System.currentTimeMillis();
		if (now - topIncomesAt > TOP_INCOMES_TTL_MS) {
			topIncomes.clear();
			topIncomesAt = now;
		}
		return topIncomes.computeIfAbsent(guild, g -> g.getLedger().getNetIncome());
	}

    public ItemStack createPublicListItem(Player viewer, Guild guild) {
        return createListItem(viewer, guild);
    }

	FactionRanker r = new FactionRanker();

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createListItem(Player p, Guild guild) {
		ItemStack i = new ItemStack(guild.getBanner());
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.guild.name", "guild", Texts.name(guild.getName())));
        boolean own = EspionageService.canViewExact(p, guild.getFaction());
        var report = own ? null : EspionageService.report(p, guild.getFaction());
		List<String> lore = new ArrayList<String>();
		MenuText.add(lore, "menu.guild.kind", "type", MenuText.coloured(guild.getType().getName()));
		if(guild.hasCapital()) MenuText.add(lore, "menu.guild.size", "size", guild.getSize());
		MenuText.add(lore, "menu.guild.part-of", "faction", Texts.name(guild.getFaction().getName()));
		MenuText.add(lore, "menu.based-in", "place", Texts.name(HomeSettlementNames.of(guild)));
		lore.add(" ");
		MenuText.add(lore, "menu.guild.leader", "leader", ReportedMenus.guildLeader(p, guild));
		if(guild.isLeaderless() && guild.getFaction().isLeader(p)) {
			MenuText.add(lore, "menu.guild.appoint", "id", guild.getId());
		}
		MenuText.add(lore, "menu.members", "members", own ? guild.getMembers().size() : known(report, guild, "Members", ""));
		lore.add(" ");
        if (guild.hasCapital()) {
            MenuText.add(lore, "menu.guild.trade-power", "power",
                    own ? guild.getTradeBreakdown().getTradePower() : known(report, guild, "Trade power", ""));
            Object income = own ? guild.getLedger().getNetIncome() + "d/day" : known(report, guild, "Income", "d/day");
            Double midpoint = r.visibleGuildValue(p, guild, RankType.INCOME);
            MenuText.add(lore, midpoint != null && midpoint <= 0 ? "menu.guild.income-loss" : "menu.guild.income", "income", income);
        }
        Integer rank = r.getVisibleGuildRank(p, guild, RankType.WEALTH);
        Object wealth = own ? guild.getWealth() + "d" : known(report, guild, "Wealth", "d");
        if (rank == null) MenuText.add(lore, "menu.wealth.total", "wealth", wealth);
        else MenuText.add(lore, own ? "menu.wealth.ranked" : "menu.wealth.ranked-estimate", "wealth", wealth, "rank", rank);
		meta.setLore(lore);
		NamespacedKey id = new NamespacedKey(SimpleFactions.plugin, "id");
		meta.getPersistentDataContainer().set(id, PersistentDataType.STRING, guild.getId());
		i.setItemMeta(meta);
		return i;
	}

    private static Component known(net.tfminecraft.simplefactions.espionage.IntelligenceReport report,
                                   Guild guild, String metric, String units) {
        return ReportedMenus.known(report, "Guild:" + guild.getId() + ":" + metric, units);
    }

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createHostFactionItem(Guild guild) {
		Faction faction = guild.getFaction();
		ItemStack i = new ItemStack(faction.getBanner());
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.faction.name", "faction", Texts.name(faction.getName())));
		List<String> lore = new ArrayList<String>();
		MenuText.add(lore, "menu.guild.host-faction");
		MenuText.click(lore, "menu.click.open-faction");
		meta.setLore(lore);
		NamespacedKey id = new NamespacedKey(SimpleFactions.plugin, "id");
		meta.getPersistentDataContainer().set(id, PersistentDataType.STRING, faction.getId());
		i.setItemMeta(meta);
		return i;
	}

    @SuppressWarnings("deprecation")
	public ItemStack createMenuItem(Player p, Guild guild, MenuItemType t) {
		ItemStack i = new ItemStack(Material.DIRT, 1);
		if(t.equals(MenuItemType.BANNER)) {
			i = new ItemStack(guild.getBanner());
			ItemMeta m = i.getItemMeta();
			m.setDisplayName(MenuText.name("menu.guild.banner", "guild", Texts.name(guild.getName())));
            List<String> lore = new ArrayList<>();
            if(guild.isBase()) MenuText.add(lore, "menu.guild.guild-of", "type", MenuText.coloured(guild.getType().getName()),
                    "faction", Texts.name(guild.getFaction().getName()));
			else MenuText.add(lore, "menu.guild.part-of", "faction", Texts.name(guild.getFaction().getName()));
            m.setLore(lore);
			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.BANNER_GET)) {
			i = new ItemStack(Material.CHEST, 1);
			ItemMeta m = i.getItemMeta();
			m.setDisplayName(MenuText.name("menu.faction.get-banner"));
			List<String> lore = new ArrayList<>();
			MenuText.click(lore, "menu.click.get-banner");
			m.setLore(lore);
			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.BANNER_RANDOM)) {
			ItemAPI api = TLibs.getItemAPI();
			i = api.getCreator().getItemsAdderItem("mcicons:icon_refresh");
			ItemMeta m = i.getItemMeta();
			m.setDisplayName(MenuText.name("menu.faction.random-banner"));
			List<String> lore = new ArrayList<>();
			MenuText.click(lore, "menu.click.random-banner");
			m.setLore(lore);
			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.LEADER)) {
			i = new ItemStack(Material.PLAYER_HEAD, 1);
			SkullMeta m = (SkullMeta) i.getItemMeta();
			m.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
			m.setDisplayName(MenuText.name("menu.guild.leader-name", "leader", ReportedMenus.guildLeader(p, guild)));
            if (ReportedMenus.knownGuildLeader(p, guild) != null) MemberHeads.apply(m, guild.getLeader());
			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.WEALTH)) {
			i = new ItemStack(Material.GOLD_NUGGET, 1);
			ItemMeta m = i.getItemMeta();
			m.setDisplayName(MenuText.name("menu.wealth.name", "wealth", guild.getWealth() + "d"));
			List<String> lore = new ArrayList<String>();
			for(Modifier mod : guild.getWealthModifiers()) {
				EffectDisplay.addWealth(lore, mod.getAmount(), mod.getType());
			}
			m.setLore(lore);
			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.TRADE_BREAKDOWN)) {
			i = new ItemStack(Material.EMERALD, 1);
			ItemMeta m = i.getItemMeta();
			m.setDisplayName(MenuText.name("menu.trade.name"));
			List<String> lore = new ArrayList<String>();
			MenuText.add(lore, "menu.trade.income", "income", guild.getTradeBreakdown().getIncome());
			Faction host = guild.getFaction();
			if (host != null && host.getGovernment() != null) {
				net.tfminecraft.simplefactions.government.stability.StabilityReport report = host.getGovernment().stateReport();
				double compatibility = net.tfminecraft.simplefactions.government.stability.GovernmentIncompatibility.factor(guild);
				if (compatibility < 0.999) {
					MenuText.add(lore, "menu.trade.strained", "percent", Formatter.formatDouble(compatibility * 100));
				}
				if (guild.isBase() && report.stability < 100) {
					MenuText.add(lore, "menu.trade.state-output", "percent", Formatter.formatDouble(report.stability));
				}
			}
			MenuText.add(lore, "menu.trade.upkeep", "upkeep", guild.getTradeBreakdown().getUpkeep());
			MenuText.add(lore, "menu.trade.tariffs", "tariffs", guild.getTradeBreakdown().getTariffs());
			MenuText.add(lore, "menu.trade.power", "power", guild.getTradeBreakdown().getTradePower());
			String pillageLine = PillageTradeHit.breakdownLine(guild);
			if (pillageLine != null) {
				lore.add(pillageLine);
			}
			lore.add("");
			MenuText.add(lore, "menu.trade.contributors-header");
			int x = 0;
			for(Faction f : guild.getTradeBreakdown().getFactionsByIncomeDesc()) {
				if(x == 10) break;
				x++;
				double tariffs = guild.getTradeBreakdown().getTariffsByFaction(f);
				MenuText.add(lore, tariffs > 0 ? "menu.trade.contributor-tariffs" : "menu.trade.contributor", "faction", Texts.name(f.getName()),
						"income", guild.getTradeBreakdown().getIncomeByFaction(f), "tariffs", tariffs);
			}
			lore.add("");
			MenuText.add(lore, "menu.trade.top-header");
			x = 0;
			java.util.function.ToDoubleFunction<Guild> net = GuildCreator::topIncome;
			List<Guild> top = r.getVisibleRankedGuildList(p, RankType.INCOME, net);
			for(Guild g : top) {
				if (r.visibleGuildValue(p, g, RankType.INCOME, net) == null) continue;
				x++;
				Object income = EspionageService.canViewExact(p, g.getFaction()) ? net.applyAsDouble(g) + "d/day"
						: known(EspionageService.report(p, g.getFaction()), g, "Income", "d/day");
				MenuText.add(lore, "menu.trade.top-guild", "place", x, "guild", Texts.name(g.getName()), "size", g.getSize(), "income", income);
				if(x > 4) break;
			}
			m.setLore(lore);
			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.MEMBERS)) {
				i = new ItemStack(Material.PLAYER_HEAD, 1);
				ItemMeta m = i.getItemMeta();
				m.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
				m.setDisplayName(MenuText.name("menu.guild.members-name", "members", guild.getMembers().size(), "max", Cache.maxMembers));
				List<String> lore = net.tfminecraft.simplefactions.espionage.RosterLore.guild(p, guild);
				m.setLore(lore);
				i.setItemMeta(m);
		}
		if(IconGetter.hasIcon(t.toString())) {
			ItemStack icon = IconGetter.getIcon(t.toString());
			i.setType(icon.getType());
			ItemMeta m = i.getItemMeta();
			LegacyModelData.set(m, LegacyModelData.get(icon.getItemMeta()));
			if (i.getType() == Material.PLAYER_HEAD) {
				m.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
			}
			i.setItemMeta(m);
		}
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createUpgradesItem(Player p, Guild guild) {
		ItemStack i = new ItemStack(Material.GOLD_INGOT);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.upgrade.list-name"));

		List<String> lore = new ArrayList<>();
		int outputPenalty = net.tfminecraft.simplefactions.inactivity.InactivityService.guildPercent(guild);
		if (outputPenalty > 0) {
			MenuText.add(lore, "menu.upgrade.inactive", "percent", outputPenalty);
		}
		for(Upgrade u : guild.getUpgrades()) {
			MenuText.add(lore, "menu.upgrade.entry", "upgrade", MenuText.coloured(u.getName()), "level", u.getLevel());
		}
		if(guild.isLeader(p)) {
			lore.add("");
			MenuText.click(lore, "menu.click.view");
		}
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createBranchItem(Player p, Guild guild, Branch branch) {
		ItemStack i = branch.getIconItem();
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(StringFormatter.formatHex(branch.getName()));

		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.level-tag", "level", branch.getLevel());
		lore.add("");
		lore.addAll(branch.getDescription());
		lore.add("");
		if(!guild.hasCapital()) {
				lore.add("");
				MenuText.add(lore, "menu.branch.no-capital");
		} else {
			MenuText.add(lore, "menu.effects-header");

			for (GuildModifier m : branch.getModifierKeys()) {
				BranchModifier mod = branch.getModifier(m);
				if (mod == null) continue;

				MenuText.add(lore, "menu.effect.per-level", "effect", MenuText.coloured(m.getName()),
						"value", EffectDisplay.value(m, mod.getCurrent(branch.getLevel())), "step", EffectDisplay.value(m, mod.getPerLevel()));
			}
		}

		meta.getPersistentDataContainer().set(Keys.BRANCH_ID, PersistentDataType.STRING, branch.getId());
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createBranchUpgradeItem(Player p, Guild guild, Branch branch) {
		ItemStack i = TLibs.getItemAPI().getCreator().getItemsAdderItem("mcicons:icon_up_gray");
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.branch.upgrade", "branch", MenuText.coloured(branch.getName())));
		meta.setLore(upgradeLore(guild, branch, null));
		meta.getPersistentDataContainer().set(Keys.BRANCH_ID, PersistentDataType.STRING, branch.getId());
		meta.getPersistentDataContainer().set(Keys.BOOLEAN_FLAG, PersistentDataType.BOOLEAN, true);
		i.setItemMeta(meta);
		return i;
	}

	@SuppressWarnings("deprecation")
	public void writeUpgradeEstimate(ItemStack item, Guild guild, Branch branch, BranchIncomePreview.Estimate estimate) {
		ItemMeta meta = item.getItemMeta();
		meta.setLore(upgradeLore(guild, branch, estimate));
		item.setItemMeta(meta);
	}

	@SuppressWarnings("deprecation")
	private List<String> upgradeLore(Guild guild, Branch branch, BranchIncomePreview.Estimate estimate) {
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.current-level", "level", branch.getLevel());
		lore.add("");
		MenuText.add(lore, "menu.branch.cost", "cost", guild.getExpansionCost());
		if (!guild.hasCapital()) {
			lore.add("");
			MenuText.add(lore, "menu.branch.no-capital");
		} else {
			lore.add("");
			MenuText.add(lore, "menu.branch.trade-income", "income", Formatter.formatDouble(guild.getTradeBreakdown().getNetTradeIncome()));
			lore.addAll(incomeChangeLines(estimate));
		}
		lore.add("");
		MenuText.click(lore, "menu.click.upgrade");
		return lore;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createBranchDowngradeItem(Player p, Guild guild, Branch branch) {
		ItemStack i = TLibs.getItemAPI().getCreator().getItemsAdderItem("mcicons:icon_down_gray");
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.branch.downgrade", "branch", MenuText.coloured(branch.getName())));
		meta.setLore(downgradeLore(guild, branch, null));
		meta.getPersistentDataContainer().set(Keys.BRANCH_ID, PersistentDataType.STRING, branch.getId());
		meta.getPersistentDataContainer().set(Keys.BOOLEAN_FLAG, PersistentDataType.BOOLEAN, false);
		i.setItemMeta(meta);
		return i;
	}

	@SuppressWarnings("deprecation")
	public void writeDowngradeEstimate(ItemStack item, Guild guild, Branch branch, BranchIncomePreview.Estimate estimate) {
		ItemMeta meta = item.getItemMeta();
		meta.setLore(downgradeLore(guild, branch, estimate));
		item.setItemMeta(meta);
	}

	@SuppressWarnings("deprecation")
	private List<String> downgradeLore(Guild guild, Branch branch, BranchIncomePreview.Estimate estimate) {
		List<String> lore = new ArrayList<>();
		if (branch.getLevel() <= 0) {
			MenuText.add(lore, "menu.branch.lowest-level");
			lore.add("");
			MenuText.add(lore, "menu.branch.no-downgrade");
			return lore;
		}
		MenuText.add(lore, "menu.current-level", "level", branch.getLevel());
		lore.add("");
		MenuText.add(lore, "menu.branch.downgrade-header");
		MenuText.add(lore, "menu.branch.downgrade-note");
		for (GuildModifier modifier : branch.getModifierKeys()) {
			BranchModifier effect = branch.getModifier(modifier);
			if (effect == null) continue;
			double change = Math.round((effect.getCurrent(branch.getLevel() - 1)
					- effect.getCurrent(branch.getLevel())) * 100.0) / 100.0;
			MenuText.add(lore, "menu.branch.downgrade-effect", "effect", MenuText.coloured(modifier.getName()), "change", EffectDisplay.change(modifier, change));
		}
		lore.add("");
		if (!guild.hasCapital()) {
			lore.add("");
			MenuText.add(lore, "menu.branch.no-capital");
		} else {
			MenuText.add(lore, "menu.branch.trade-income", "income", Formatter.formatDouble(guild.getTradeBreakdown().getNetTradeIncome()));
			lore.addAll(incomeChangeLines(estimate));
		}
		lore.add("");
		MenuText.add(lore, "menu.branch.refund", "refund", guild.getRefund());
		lore.add("");
		MenuText.click(lore, "menu.click.downgrade");
		return lore;
	}

	/** The guild's own change, then the realm-wide one when sister guilds or the treasury move too. */
	private List<String> incomeChangeLines(BranchIncomePreview.Estimate estimate) {
		if (estimate == null) return MenuText.lines("menu.branch.change", "change", MenuText.coloured(MenuText.text("menu.branch.calculating")));
		if (Double.isNaN(estimate.own())) return MenuText.lines("menu.impact.unavailable");
		List<String> lines = MenuText.lines("menu.branch.change", "change", signedPerDay(estimate.own()));
		if (estimate.realm() != estimate.own()) {
			MenuText.add(lines, "menu.branch.realm-change", "change", signedPerDay(estimate.realm()));
			MenuText.add(lines, "menu.branch.realm-note");
		}
		return lines;
	}

	private static Component signedPerDay(double delta) {
		return MenuText.coloured(MenuText.text(delta >= 0 ? "menu.value.good" : "menu.value.bad",
				"value", (delta >= 0 ? "+" : "") + String.format("%.2f", delta) + "d/day"));
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createLedgerItem(Player p, Guild g) {
		if (!EspionageService.canViewExact(p, g.getFaction()))
			return EspionageView.ledgerItem(EspionageService.report(p, g.getFaction()), g);
		Ledger ledger = g.getLedger();
		// Military and vehicle lines stay covert even when the rest of the ledger is public.
		boolean military = EspionageService.canViewCovert(p, g.getFaction());
		ItemStack i = new ItemStack(Material.WRITABLE_BOOK, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.ledger.name"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.ledger.about");
		lore.add(LedgerDayCountdown.loreLine());
		lore.add("");
		MenuText.add(lore, "menu.ledger.income-header");
		MenuText.add(lore, "menu.divider");
		boolean hasIncome = false;
		for (Cashflow cf : Cashflow.values()) {
			if (!military && EspionageAccess.covert(cf)) continue;
			double value = ledger.getIncome(cf);
			boolean showZeroPillageTrade = cf == Cashflow.TRADE
					&& value == 0
					&& PillageTradeHit.percent(g) != 0;
			if (value <= 0 && !showZeroPillageTrade) continue;

			hasIncome = true;
			ledgerLine(lore, cf, MenuText.coloured(MenuText.text("menu.value.good", "value", String.format("+%.2f", value) + "d")
				+ (cf == Cashflow.TRADE ? PillageTradeHit.ledgerSuffix(g) : "")));
		}
		// Foreign viewers get the daily report's ranges for the covert lines, always listed so absence reveals nothing.
		var report = military ? null : EspionageService.report(p, g.getFaction());
		if (!military) {
			hasIncome = true;
			ledgerLine(lore, Cashflow.VEHICLE_FEES, MenuText.coloured(
					IntelligenceLedger.value(report, g, "Cashflow:" + Cashflow.VEHICLE_FEES.name(), "d")));
		}
		if (!hasIncome) MenuText.add(lore, "menu.ledger.no-income");
		lore.add("");
		MenuText.add(lore, "menu.ledger.expenses-header");
		MenuText.add(lore, "menu.divider");
		boolean hasExpenses = false;
		for (Cashflow cf : Cashflow.values()) {
			if (!military && EspionageAccess.covert(cf)) continue;
			double value = ledger.getIncome(cf);
			if (value >= 0) continue;

			hasExpenses = true;
			ledgerLine(lore, cf, MenuText.coloured(MenuText.text("menu.value.bad", "value", String.format("%.2f", value) + "d")));
		}
		if (!military) {
			hasExpenses = true;
			for (Cashflow cf : List.of(Cashflow.MILITARY_UPKEEP, Cashflow.VEHICLE_UPKEEP, Cashflow.MERCENARY_PAYMENTS))
				ledgerLine(lore, cf, MenuText.coloured(IntelligenceLedger.value(report, g, "Cashflow:" + cf.name(), "d")));
		}
		if (!hasExpenses) {
			MenuText.add(lore, "menu.ledger.no-expenses");
		}
		lore.add("");
		double net = ledger.getNetIncome();
		MenuText.add(lore, "menu.ledger.net-header");
		MenuText.add(lore, "menu.ledger.total", "total", MenuText.coloured(MenuText.text(net >= 0 ? "menu.value.good" : "menu.value.bad",
				"value", String.format("%+.2f", net) + "d")));
		lore.add("");
		MenuText.add(lore, "menu.ledger.personal");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	private static void ledgerLine(List<String> lore, Cashflow cashflow, Component amount) {
		MenuText.add(lore, "menu.ledger.line", "source", MenuText.coloured(cashflow.getDisplay()), "amount", amount);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createDividendItem(Player p, Guild g) {
		ItemStack i = new ItemStack(Material.GOLD_INGOT, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.dividends.name"));
		List<String> lore = new ArrayList<>();
		if (g.isBase()) {
			MenuText.add(lore, "menu.dividends.capital");
			meta.setLore(lore);
			i.setItemMeta(meta);
			return i;
		}
		DividendBreakdown breakdown = g.getLedger().getDividendBreakdown();
		MenuText.add(lore, "menu.dividends.about");
		MenuText.add(lore, "menu.dividends.rate", "percent", String.format("%.2f", g.getDividendPercent()));
		MenuText.add(lore, "menu.dividends.base", "amount", String.format("%.2f", breakdown.base()));
		MenuText.add(lore, "menu.dividends.pool", "amount", String.format("%.2f", breakdown.pool()));
		MenuText.add(lore, "menu.dividends.tax", "amount", String.format("%.2f", breakdown.tax()));
		MenuText.add(lore, "menu.dividends.share", "amount", String.format("%.2f", breakdown.perMember()));
		MenuText.add(lore, "menu.dividends.eligible", "members", breakdown.eligibleCount());
		if (g.getBank() != null && breakdown.pool() > g.getBank().getWealth()) {
			lore.add("");
			MenuText.add(lore, "menu.dividends.limited");
		}
		lore.add("");
		if (g.isLeader(p)) {
			MenuText.click(lore, "menu.click.set-percentage");
		} else {
			MenuText.add(lore, "menu.leader-only");
		}
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createDonationItem(Player p, Guild g) {
		ItemStack i = IconGetter.getIconOrDefault("tributary", Material.BLACK_DYE);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.donations.name"));
		List<String> lore = new ArrayList<>();
		double sent = g.getDonationAmount();
		MenuText.add(lore, "menu.donations.about");
		if (sent <= 0) {
			MenuText.add(lore, "menu.donations.nothing");
		} else {
			MenuText.add(lore, "menu.donations.sent", "amount", Formatter.formatMoney(sent));
			MenuText.add(lore, "menu.donations.fee", "percent", (int) Math.round(GuildDonation.FEE_RATE * 100),
					"fee", Formatter.formatMoney(GuildDonation.fee(sent)));
			MenuText.add(lore, "menu.donations.cost", "cost", Formatter.formatMoney(GuildDonation.cost(sent)));
		}
		MenuText.add(lore, "menu.donations.note", "cost", Math.round(GuildDonation.cost(100)));
		lore.add("");
		if (g.isLeader(p)) {
			MenuText.click(lore, "menu.click.set-amount");
		} else {
			MenuText.add(lore, "menu.leader-only");
		}
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Preserve the existing additional-tooltip component selection and legacy item text; hiding the whole tooltip is different.
	@SuppressWarnings({"deprecation"})
	public ItemStack createLedgerCitizensItem(Guild g) {
		ItemStack i = new ItemStack(Material.PLAYER_HEAD);
		ItemMeta m = i.getItemMeta();
		m.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
		m.setDisplayName(MenuText.name("menu.ledger.citizens.name"));
		m.setLore(ledgerSourceLore(g, LedgerHistory.Source.CITIZENS, "menu.ledger.citizens.header",
				g.getLedger().getCitizenTaxBreakdown(), "menu.ledger.citizens.nothing"));
		i.setItemMeta(m);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createLedgerGuildsItem(Guild g) {
		ItemStack i = new ItemStack(Material.BARREL);
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.ledger.guild-taxes.name"));

		Map<String, Double> today = new HashMap<>();
		for (Guild sub : g.getFaction().getGuildHandler().getGuilds()) {
			if (sub.isBase()) continue;

			double paid = Math.abs(sub.getLedger().getIncome(Cashflow.GUILD_PAYMENTS));
			if (paid <= 0) continue;
			today.merge(sub.getName(), paid, Double::sum);
		}

		m.setLore(ledgerSourceLore(g, LedgerHistory.Source.GUILD_TAXES, "menu.ledger.guild-taxes.header", today, "menu.ledger.guild-taxes.nothing"));
		i.setItemMeta(m);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createLedgerVassalsItem(Guild g) {
		ItemStack i = new ItemStack(Material.IRON_INGOT);
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.ledger.vassals.name"));

		Map<String, Double> today = new HashMap<>();
		for (Faction v : RelationManager.getSubjects(g.getFaction())) {
			Guild vg = v.getOrCreateMainGuild();
			double paid = Math.abs(vg.getLedger().getIncome(Cashflow.OVERLORD_TAX));
			if (paid <= 0) continue;
			today.merge(v.getName(), paid, Double::sum);
		}

		m.setLore(ledgerSourceLore(g, LedgerHistory.Source.VASSALS, "menu.ledger.vassals.header", today, "menu.ledger.vassals.nothing"));
		i.setItemMeta(m);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createLedgerTributesItem(Guild g) {
		Faction receiver = g.getFaction();

		ItemStack i = new ItemStack(Material.GOLD_INGOT);
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.ledger.tributes.name"));

		// payerFaction -> amount
		Map<String, Double> today = new HashMap<>();

		for (Faction payer : FactionManager.getCopy()) { // or FactionManager.factions if you prefer
			if (payer == null) continue;
			if (payer.getId().equalsIgnoreCase(receiver.getId())) continue;

			Guild payerGuild = payer.getOrCreateMainGuild();
			if (payerGuild == null) continue;

			double base = payerGuild.getLedger().getInternalTaxableIncome();
			if (base <= 0) continue;

			double totalFromPayer = 0.0;

			for (FactionModifier mod : payer.getModifiers()) {
				if (mod.getFrom() == null) continue;
				if (!mod.getType().equals(FactionModifiers.TRIBUTE)) continue;
				if (!mod.getFrom().getId().equalsIgnoreCase(receiver.getId())) continue;

				totalFromPayer += base * (mod.getAmount() / 100.0);
			}

			if (totalFromPayer > 0) {
				today.merge(payer.getName(), totalFromPayer, Double::sum);
			}
		}

		m.setLore(ledgerSourceLore(g, LedgerHistory.Source.TRIBUTES, "menu.ledger.tributes.header", today, "menu.ledger.tributes.nothing"));
		i.setItemMeta(m);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createLedgerTariffsItem(Guild g) {
		ItemStack i = new ItemStack(Material.EMERALD);
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.ledger.tariffs.name"));

		// payerFaction -> tariffs its guilds pay us
		Map<String, Double> today = new HashMap<>();
		for (Guild payer : FactionManager.getAllGuilds()) {
			if (payer == null || payer.getFaction() == null) continue;
			double paid = payer.getTradeBreakdown().getTariffsByFaction(g.getFaction());
			if (paid <= 0) continue;
			today.merge(payer.getFaction().getName(), paid, Double::sum);
		}

		m.setLore(ledgerSourceLore(g, LedgerHistory.Source.TARIFFS, "menu.ledger.tariffs.header", today, "menu.ledger.tariffs.nothing"));
		i.setItemMeta(m);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createLedgerDepositsItem(Guild g) {
		ItemStack i = new ItemStack(Material.CHEST);
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.ledger.deposits.name"));

		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.ledger.deposits.about");
		lore.addAll(ledgerSourceLore(g, LedgerHistory.Source.DEPOSITS, "menu.ledger.deposits.header",
				g.getLedger().getHistory().getDepositsToday(), "menu.ledger.deposits.nothing"));
		m.setLore(lore);
		i.setItemMeta(m);
		return i;
	}

	private static List<String> ledgerSourceLore(Guild g, LedgerHistory.Source source, String headerKey,
			Map<String, Double> today, String nothingToday) {
		LedgerHistory history = g.getLedger().getHistory();
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, headerKey);
		addLedgerSourceSection(lore, "menu.ledger.today", today, nothingToday);
		addLedgerSourceSection(lore, "menu.ledger.last-day", history.getLastDay(source), "menu.ledger.nothing-last-day");
		addLedgerSourceSection(lore, "menu.ledger.lifetime", history.getLifetime(source), "menu.ledger.nothing-yet");
		return lore;
	}

	private static void addLedgerSourceSection(List<String> lore, String headerKey, Map<String, Double> amounts, String nothing) {
		lore.add("");
		MenuText.add(lore, headerKey, "amount", String.format("%.2f", LedgerHistory.total(amounts)));

		int count = 0;
		for (var e : LedgerHistory.descending(amounts)) {
			if (e.getValue() <= 0) continue;
			// Citizen and deposit rows are member keys; guild and faction names pass through unchanged.
			MenuText.add(lore, "menu.ledger.payer", "name", Texts.name(Members.display(e.getKey())), "amount", String.format("%.2f", e.getValue()));

			if (++count >= 5) break;
		}

		if (count == 0) MenuText.add(lore, nothing);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createUpgradeItem(Player p, Guild guild, Upgrade upgrade) {
		ItemStack i = upgrade.getIconItem();
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(StringFormatter.formatHex(upgrade.getName()));

		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.level-tag", "level", upgrade.getLevel());
		lore.add("");
		lore.addAll(upgrade.getDescription());
		lore.add("");
		MenuText.add(lore, "menu.effects-header");

		for (GuildModifier m : upgrade.getModifierKeys()) {
			BranchModifier mod = upgrade.getModifier(m);
			if (mod == null) continue;

			MenuText.add(lore, "menu.effect.per-level", "effect", MenuText.coloured(m.getName()),
					"value", EffectDisplay.value(m, mod.getCurrent(upgrade.getLevel())), "step", EffectDisplay.value(m, mod.getPerLevel()));
		}

		lore.add("");
		double totalUpkeep = upgrade.getUpkeep() * upgrade.getLevel();
		MenuText.add(lore, "menu.upgrade.upkeep", "upkeep", String.format("%.2f", totalUpkeep));

		meta.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, upgrade.getId());
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createUpgradeUpgradeItem(Player p, Guild guild, Upgrade upgrade) {
		ItemStack i = TLibs.getItemAPI().getCreator().getItemsAdderItem("mcicons:icon_up_gray");
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.upgrade.upgrade", "upgrade", MenuText.coloured(upgrade.getName())));

		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.current-level", "level", upgrade.getLevel());
		lore.add("");
		
		MenuText.add(lore, "menu.upgrade.time", "time", TimeFormatter.formatTime(upgrade.getExpansionTime()));
		lore.add("");
		
		double upkeepIncrease = upgrade.getUpkeep();
		MenuText.add(lore, "menu.upgrade.upkeep-more", "change", String.format("%.2f", upkeepIncrease));

		meta.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, upgrade.getId());
		meta.getPersistentDataContainer().set(Keys.BOOLEAN_FLAG, PersistentDataType.BOOLEAN, true);
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createUpgradeDowngradeItem(Player p, Guild guild, Upgrade upgrade) {
		ItemStack i = TLibs.getItemAPI().getCreator().getItemsAdderItem("mcicons:icon_down_gray");
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.upgrade.downgrade", "upgrade", MenuText.coloured(upgrade.getName())));

		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.current-level", "level", upgrade.getLevel());
		lore.add("");
		
		if (upgrade.getLevel() <= 0) {
			MenuText.add(lore, "menu.upgrade.no-downgrade");
		} else {
			double upkeepDecrease = upgrade.getUpkeep();
			MenuText.add(lore, "menu.upgrade.upkeep-less", "change", String.format("%.2f", upkeepDecrease));
		}

		meta.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, upgrade.getId());
		meta.getPersistentDataContainer().set(Keys.BOOLEAN_FLAG, PersistentDataType.BOOLEAN, false);
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createUpgradeQueueItem(UpgradeExpansion expansion, int index, Guild guild) {
		ItemStack i = expansion.getUpgrade().getIconItem().clone();
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.upgrade.upgrading", "upgrade", MenuText.coloured(expansion.getUpgrade().getName())));
		
		List<String> lore = new ArrayList<>();
		if(index == 0) {
			MenuText.add(lore, "menu.upgrade.time-left", "time", TimeFormatter.formatTime(expansion.getTimeLeft()));
			if(expansion.getUpgrade().isWarRelated()) {
				String frozen = PreparationFreeze.frozenLore(PreparationFreeze.freeze(guild.getFaction(), net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock.now()));
				if(frozen != null) lore.add(frozen);
			}
		} else {
			MenuText.add(lore, "menu.upgrade.queued");
		}
		MenuText.click(lore, "menu.click.cancel");
		
		meta.setLore(lore);
		meta.getPersistentDataContainer().set(
				Keys.QUEUE_CANCEL,
				PersistentDataType.STRING,
				QueueCancelPayload.guildUpgrade(guild.getId(), index));
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createRelocateItem(Player p, Faction target, Guild guild) {
		boolean factionChange = !guild.getFaction().getId().equalsIgnoreCase(target.getId());
		int province = RestServer.getProvince(p);
		boolean newProvince = !target.hasProvince(province);
		ItemStack i = new ItemStack(Material.FILLED_MAP);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name(factionChange ? "menu.relocate.name-to" : "menu.relocate.name-within", "faction", Texts.name(target.getName())));
		List<String> lore = new ArrayList<>();
		if(factionChange) {
			MenuText.add(lore, "menu.relocate.to", "faction", Texts.name(target.getName()));
		} else {
			if(newProvince) {
				MenuText.add(lore, "menu.relocate.outside", "faction", Texts.name(target.getName()));
			} else {
				MenuText.add(lore, "menu.relocate.within", "faction", Texts.name(target.getName()));
			}
		}
		lore.add("");
		double cost = guild.getRelocationCost(province);
		MenuText.add(lore, "menu.relocate.cost", "cost", cost);
		lore.add("");
		MenuText.click(lore, "menu.click.relocate");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createElevationItem(Player p, Guild guild) {
		ItemStack i = IconGetter.getIconOrDefault("guild_elevate", Material.BLACK_DYE);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.elevate.name"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.elevate.about", "relation", MenuText.coloured(RelationLoader.getElevationTarget().getName()));
		lore.add("");
		double cost = guild.getElevationCost();
		MenuText.add(lore, "menu.admin-power-cost", "cost", Formatter.formatDouble(cost));
		lore.add("");
		if(guild.canBeElevated(null)) {
			MenuText.click(lore, "menu.click.elevate");
		} else {
			MenuText.add(lore, "menu.unavailable");
		}
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createEvictionItem(Player p, Guild guild) {
		ItemStack i = TLibs.getItemAPI().getCreator().getItemsAdderItem("mcicons:icon_cancel");
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.evict.name"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.evict.about");
		lore.add("");
		double cost = guild.getEvictionCost();
		MenuText.add(lore, "menu.admin-power-cost", "cost", Formatter.formatDouble(cost));
		MenuText.add(lore, "menu.evict.stability", "percent", Formatter.formatDouble(guild.getStabilityEffect()));
		lore.add("");
		if(guild.canBeEvicted(null)) {
			MenuText.click(lore, "menu.click.evict");
		} else {
			MenuText.add(lore, "menu.unavailable");
		}
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createLoansItem(Player p, Guild guild) {
		ItemStack i = IconGetter.getIconOrDefault("guild_loans", Material.BLACK_DYE);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.loans.name"));
		List<String> lore = new ArrayList<>();
		LoanHandler handler = guild.getLoanHandler();
		MenuText.add(lore, "menu.loans.given", "loans", handler.getLoansGiven().size());
		MenuText.add(lore, "menu.loans.taken", "loans", handler.getLoansTaken().size());
		lore.add("");
		MenuText.add(lore, "menu.loans.lent", "amount", Formatter.formatDouble(handler.getTotalLent()));
		MenuText.add(lore, "menu.loans.owed", "amount", Formatter.formatDouble(handler.getTotalOwed()));
		MenuText.add(lore, "menu.loans.interest", "amount", Formatter.formatDouble(handler.getDailyInterestChange()));
		lore.add("");
		MenuText.add(lore, "menu.loans.score", "score", MenuText.coloured(handler.getCreditScoreString()));
		MenuText.add(lore, "menu.loans.score-note");
		lore.add("");
		MenuText.click(lore, "menu.click.view-details");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}
}
