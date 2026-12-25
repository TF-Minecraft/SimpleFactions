package net.tfminecraft.simplefactions.managers.inventory;

import net.kyori.adventure.text.Component;
import net.tfminecraft.simplefactions.identity.Members;

import net.tfminecraft.simplefactions.espionage.EspionageService;
import net.tfminecraft.simplefactions.espionage.IntelligenceLedger;
import net.tfminecraft.simplefactions.espionage.SpecialPosition;
import net.tfminecraft.simplefactions.espionage.EspionageConfig;
import net.tfminecraft.simplefactions.espionage.IntelligenceTier;
import net.tfminecraft.simplefactions.espionage.SharingPartner;
import net.tfminecraft.simplefactions.espionage.SabotageText;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.income.Cashflow;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.enums.SFGUI;
import net.tfminecraft.simplefactions.enums.MenuItemType;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;
import net.tfminecraft.simplefactions.espionage.IntelligenceReport;
import net.tfminecraft.simplefactions.espionage.SpecialPositionAssignment;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.managers.holder.SFInventoryHolder;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;

/** Foreign reports retain normal navigation through read-only, masked menus. */
@SuppressWarnings("deprecation")
public final class EspionageView {
    private EspionageView() {}

    /** A menu item from finished texts. */
    public static ItemStack item(Material material, String title, String... lore) {
        return item(material, title, List.of(lore));
    }

    private static ItemStack item(Material material, String title, List<String> lore) {
        ItemStack item = new ItemStack(material);
        var meta = item.getItemMeta();
        meta.setDisplayName(title);
        meta.setLore(new ArrayList<>(lore));
        item.setItemMeta(meta);
        return item;
    }

    public static ItemStack directoryItem(Player viewer, Faction target) {
        return new FactionCreator().createListItem(viewer, target);
    }

    public static void foreign(Inventory inventory, Player viewer, Faction target, InventoryManager manager) {
        IntelligenceReport report = EspionageService.report(viewer, target);
        inventory.clear();
        FactionCreator creator = new FactionCreator();
        inventory.setItem(4, reportHeader(viewer, report));
        int[] slots = {10, 11, 12, 13, 14, 16, 23, 25, 28, 29, 31, 32, 33, 34};
        MenuItemType[] types = {MenuItemType.BANNER, MenuItemType.GOVERNMENT, MenuItemType.WEALTH,
                MenuItemType.PRESTIGE, MenuItemType.MEMBERS, MenuItemType.MODIFIERS, MenuItemType.GUILDS,
                MenuItemType.TAX, MenuItemType.LAWS, MenuItemType.MILITARY, MenuItemType.DIPLOMACY,
                MenuItemType.INSTALLATIONS, MenuItemType.TIER, MenuItemType.TITLES};
        for (int index = 0; index < slots.length; index++) inventory.setItem(slots[index], creator.createMenuItem(viewer, target, types[index]));
        inventory.setItem(15, ledgerItem(report, target.getOrCreateMainGuild()));
        inventory.setItem(20, foreignPositionsItem(viewer, target));
        inventory.setItem(53, manager.createBackButton(SFGUI.FACTION_VIEW));
    }

    static ItemStack reportHeader(Player viewer, IntelligenceReport report) {
        var observer = FactionManager.getByMember(Members.key(viewer));
        var spy = observer == null ? null : observer.getEspionage().getSpymaster();
        boolean missingSpymaster = !EspionageService.hasSpymaster(observer);
        List<String> lore = new ArrayList<>(MenuText.lines("menu.espionage.quality", "quality", missingSpymaster
                ? MenuText.word("menu.espionage.quality-absent")
                : report == null ? IntelligenceTier.UNKNOWN.label() : report.qualityLabel()));
        if (report == null) MenuText.add(lore, "menu.espionage.undated");
        else MenuText.add(lore, "menu.espionage.dated", "date", report.loreDate());
        if (missingSpymaster) MenuText.add(lore, "menu.espionage.no-findings");
        else MenuText.add(lore, "menu.espionage.findings", "spymaster", Texts.name(Members.display(spy.playerName)));
        if (!missingSpymaster && report != null && EspionageConfig.sharingAllowed() && report.sharedTier() != IntelligenceTier.UNKNOWN)
            MenuText.add(lore, "menu.espionage.shared-exactly", "tier", report.sharedTier().label());
        return item(Material.SPYGLASS, MenuText.name("menu.espionage.report"), lore);
    }

    public static ItemStack ledgerItem(IntelligenceReport report, Guild guild) {
        return item(Material.WRITABLE_BOOK, MenuText.name("menu.ledger.name"), IntelligenceLedger.summary(report, guild));
    }

    public static void guild(Inventory inventory, Player viewer, Guild guild, InventoryManager manager) {
        var report = EspionageService.report(viewer, guild.getFaction());
        var creator = new GuildCreator();
        inventory.clear();
        inventory.setItem(4, reportHeader(viewer, report));
        inventory.setItem(10, creator.createMenuItem(viewer, guild, MenuItemType.BANNER));
        inventory.setItem(11, creator.createMenuItem(viewer, guild, MenuItemType.LEADER));
        inventory.setItem(12, item(Material.GOLD_NUGGET, MenuText.name("menu.wealth.name", "wealth", value(report, guild, "Wealth", "d"))));
        List<String> trade = new ArrayList<>();
        MenuText.add(trade, "menu.trade.income", "income", value(report, guild, "Cashflow:TRADE", "d/day"));
        MenuText.add(trade, "menu.trade.upkeep", "upkeep", value(report, guild, "Cashflow:TRADE_UPKEEP", "d/day"));
        MenuText.add(trade, "menu.trade.tariffs", "tariffs", value(report, guild, "Cashflow:TARIFF_PAYMENTS", "d/day"));
        MenuText.add(trade, "menu.trade.power", "power", value(report, guild, "Trade power", ""));
        inventory.setItem(13, item(Material.EMERALD, MenuText.name("menu.trade.name"), trade));
        inventory.setItem(14, ledgerItem(report, guild));
        List<String> roster = net.tfminecraft.simplefactions.espionage.RosterLore.guild(viewer, guild);
        inventory.setItem(15, head(MenuText.name("menu.guild.members-name", "members", value(report, guild, "Members", ""),
                "max", net.tfminecraft.simplefactions.Cache.maxMembers), roster));
        if (guild.hasUpgrades()) inventory.setItem(16, item(Material.GOLD_INGOT, MenuText.name("menu.upgrade.list-name"), click("menu.click.inspect-upgrades")));
        for (int group = 0; group < 10; group++) {
            var branch = guild.getBranch(group);
            if (branch != null) inventory.setItem(group + 29, ReportedMenus.branch(viewer, guild, branch));
        }
        List<String> company = new ArrayList<>(MenuText.lines("menu.report.company-details"));
        MenuText.click(company, "menu.click.inspect");
        inventory.setItem(GuildView.COMPANY_SLOT, item(Material.IRON_SWORD, MenuText.name("menu.report.company"), company));
        if (!guild.isBase()) {
            List<String> dividends = new ArrayList<>();
            MenuText.add(dividends, "menu.report.dividend-rate", "rate", value(report, guild, "Dividend rate", "%"));
            MenuText.add(dividends, "menu.report.dividend-pool", "amount", value(report, guild, "Dividend pool", "d"));
            MenuText.add(dividends, "menu.report.dividend-tax", "amount", value(report, guild, "Dividend tax", "d"));
            MenuText.add(dividends, "menu.report.dividend-share", "amount", value(report, guild, "Dividend per member", "d"));
            inventory.setItem(17, item(Material.GOLD_INGOT, MenuText.name("menu.dividends.name"), dividends));
        }
        inventory.setItem(25, ReportedMenus.mask(IconGetter.getIconOrDefault("guild_loans", Material.BLACK_DYE),
                        MenuText.name("menu.loans.name"), MenuText.lines("menu.report.loans")));
        inventory.setItem(GuildView.HOST_FACTION_SLOT, creator.createHostFactionItem(guild));
        inventory.setItem(53, manager.createBackButton(SFGUI.GUILD_VIEW));
        for (var entry : java.util.Map.of(12, MenuItemType.WEALTH, 13, MenuItemType.TRADE_BREAKDOWN, 15, MenuItemType.MEMBERS).entrySet())
            inventory.setItem(entry.getKey(), FactionCreator.applyIcon(inventory.getItem(entry.getKey()), entry.getValue()));
    }

    public static void foreignLedger(Player viewer, Guild guild, InventoryManager manager) {
        Inventory inventory = Bukkit.createInventory(new SFInventoryHolder(guild.getId(), SFGUI.FOREIGN_LEDGER_VIEW),
                27, MenuText.title("menu.ledger.title", "guild", guild.getName()));
        var report = EspionageService.report(viewer, guild.getFaction());
        if (guild.isBase()) {
            Material[] icons = {Material.PLAYER_HEAD, Material.BARREL, Material.IRON_INGOT, Material.GOLD_INGOT,
                    Material.EMERALD, Material.CHEST};
            String[] titles = {"menu.ledger.citizens.name", "menu.ledger.guild-taxes.name", "menu.ledger.vassals.name", "menu.ledger.tributes.name",
                    "menu.ledger.tariffs.name", "menu.ledger.deposits.name"};
            Cashflow[] flows = {Cashflow.CITIZENS, Cashflow.GUILDS, Cashflow.VASSALS, Cashflow.TRIBUTES,
                    Cashflow.TARIFFS, null};
            for (int index = 0; index < icons.length; index++) {
                List<String> lore = new ArrayList<>(MenuText.lines("menu.report.today", "amount", flows[index] == null ? ReportedMenus.unknown()
                        : value(report, guild, "Cashflow:" + flows[index].name(), "d/day")));
                MenuText.add(lore, "menu.report.contributors");
                inventory.setItem(10 + index, icons[index] == Material.PLAYER_HEAD ? head(MenuText.name(titles[index]), lore)
                        : item(icons[index], MenuText.name(titles[index]), lore));
            }
        }
        inventory.setItem(26, manager.createBackButton(SFGUI.FOREIGN_LEDGER_VIEW));
        viewer.openInventory(inventory);
    }

    /** A guild's reported number: green or red, or "Unknown". */
    private static Component value(IntelligenceReport report, Guild guild, String metric, String units) {
        return MenuText.coloured(IntelligenceLedger.value(report, guild, metric, units));
    }

    private static ItemStack head(String title, List<String> lore) {
        ItemStack result = item(Material.PLAYER_HEAD, title, lore);
        var meta = result.getItemMeta();
        meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        result.setItemMeta(meta);
        return result;
    }

    /** Lore of only "Click to ...". */
    private static List<String> click(String action) {
        List<String> lore = new ArrayList<>();
        MenuText.click(lore, action);
        return lore;
    }

    public static ItemStack factionItem(Player viewer, Faction target, MenuItemType type) {
        IntelligenceReport report = EspionageService.report(viewer, target);
        List<String> lore = new ArrayList<>();
        return switch (type) {
            case GOVERNMENT -> {
                MenuText.add(lore, "menu.faction.ruler", "title", target.getRulerTitle(), "leader", Texts.name(Members.display(viewer, target.getLeader())));
                MenuText.add(lore, "menu.report.admin-power", "power", ReportedMenus.known(report, "Administrative power", ""));
                MenuText.add(lore, "menu.report.stability", "stability", MenuText.coloured(IntelligenceReport.stabilityRange(report)));
                lore.add(" ");
                MenuText.add(lore, "menu.faction.ruling-system", "system", target.getGovernmentString());
                ItemStack head = head(MenuText.name("menu.faction.government"), lore);
                SkullMeta meta = (SkullMeta) head.getItemMeta();
                MemberHeads.apply(meta, target.getLeader());
                head.setItemMeta(meta);
                yield head;
            }
            case WEALTH -> {
                Integer rank = new net.tfminecraft.simplefactions.utils.FactionRanker()
                        .getVisibleRank(viewer, target, net.tfminecraft.simplefactions.enums.RankType.WEALTH);
                if (rank == null) MenuText.add(lore, "menu.report.ranking-unknown");
                else MenuText.add(lore, "menu.report.ranking", "rank", rank);
                yield item(Material.GOLD_NUGGET, MenuText.name("menu.wealth.name", "wealth", ReportedMenus.known(report, "Wealth", "d")), lore);
            }
            case PRESTIGE -> {
                MenuText.add(lore, "menu.faction.rank.current", "rank", MenuText.coloured(target.getRank().getName()));
                MenuText.add(lore, "menu.report.prestige-ranking", "rank", new net.tfminecraft.simplefactions.utils.FactionRanker().getPrestigeRank(target));
                yield item(Material.DIAMOND, MenuText.name("menu.faction.prestige", "prestige", target.getPrestige()), lore);
            }
            case MEMBERS -> head(MenuText.name("menu.members-name", "members", ReportedMenus.known(report, "Members", "")),
                    net.tfminecraft.simplefactions.espionage.RosterLore.faction(viewer, target));
            case MODIFIERS -> {
                MenuText.add(lore, "menu.faction.prosperity", "prosperity", ReportedMenus.known(report, "Prosperity", ""));
                MenuText.add(lore, "menu.report.faction-modifiers");
                yield item(Material.GOLDEN_APPLE, MenuText.name("menu.faction.modifiers"), lore);
            }
            case TAX -> item(Material.GOLD_INGOT, MenuText.name("menu.faction.tax-rates"), MenuText.lines("menu.report.tax-rates"));
            case LAWS -> item(Material.WRITABLE_BOOK, MenuText.name("menu.faction.laws"), MenuText.lines("menu.report.laws"));
            // The public faction view opens military and diplomacy through the item's faction id.
            case MILITARY -> {
                MenuText.add(lore, "menu.report.army", "soldiers", ReportedMenus.known(report, "Army", ""));
                MenuText.add(lore, "menu.report.professional-army", "soldiers", ReportedMenus.known(report, "Professional army", ""));
                MenuText.add(lore, "menu.report.army-levies", "soldiers", ReportedMenus.known(report, "Levies", ""));
                MenuText.add(lore, "menu.report.mercenaries", "soldiers", ReportedMenus.known(report, "Mercenaries", ""));
                yield withFactionId(item(Material.IRON_SWORD, MenuText.name("menu.faction.military"), lore), target);
            }
            case INSTALLATIONS -> item(Material.GREEN_CONCRETE, MenuText.name("menu.faction.installations"),
                    MenuText.lines("menu.report.installations", "installations", ReportedMenus.known(report, "Installations", "")));
            case DIPLOMACY -> {
                MenuText.add(lore, "menu.report.diplomatic-capacity");
                MenuText.click(lore, "menu.click.view-diplomacy");
                yield withFactionId(item(Material.WRITABLE_BOOK, MenuText.name("menu.faction.diplomacy"), lore), target);
            }
            default -> throw new IllegalArgumentException("No private faction item for " + type);
        };
    }

    private static ItemStack withFactionId(ItemStack item, Faction target) {
        var meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(new NamespacedKey(SimpleFactions.plugin, "id"), PersistentDataType.STRING, target.getId());
        item.setItemMeta(meta);
        return item;
    }

    public static ItemStack positionButton() {
        List<String> lore = new ArrayList<>(MenuText.lines("menu.espionage.positions-lore"));
        MenuText.click(lore, "menu.click.view-offices");
        return item(Material.ENDER_EYE, MenuText.name("menu.espionage.positions"), lore);
    }

    public static ItemStack foreignPositionsItem(Player viewer, Faction faction) {
        List<String> lore = new ArrayList<>();
        var report = EspionageService.report(viewer, faction);
        for (var office : SpecialPosition.values()) {
            var holder = EspionageService.canViewExact(viewer, faction) ? faction.getEspionage().holder(office) : null;
            String name = EspionageService.canViewExact(viewer, faction)
                    ? holder == null ? IntelligenceReport.VACANT : Members.display(viewer, holder.playerName)
                    : report == null ? IntelligenceReport.UNKNOWN : report.officeHolder(office);
            String aptitude = EspionageService.canViewExact(viewer, faction)
                    ? Integer.toString(switch (office) {
                            case SPYMASTER -> EspionageService.effectiveAptitude(faction, holder);
            })
            : report == null ? IntelligenceReport.UNKNOWN : report.display(IntelligenceReport.officeAptitudeKey(office));
            MenuText.add(lore, "menu.espionage.office-line", "office", office.label(), "holder",
                    name.equals(IntelligenceReport.UNKNOWN) ? ReportedMenus.unknown()
                            : name.equals(IntelligenceReport.VACANT) ? MenuText.word("menu.espionage.vacant") : Texts.name(name));
            if (aptitude.equals(IntelligenceReport.UNKNOWN)) MenuText.add(lore, "menu.espionage.aptitude-unknown");
            else MenuText.add(lore, "menu.espionage.aptitude", "aptitude", aptitude);
            }
        MenuText.click(lore, "menu.click.inspect-offices");
        return item(Material.ENDER_EYE, MenuText.name("menu.espionage.positions"), lore);
    }

    public static void foreignPositions(Player viewer, Faction faction, InventoryManager manager) {
        Inventory inventory = Bukkit.createInventory(new SFInventoryHolder(faction.getId(), SFGUI.FOREIGN_POSITIONS_VIEW),
                27, MenuText.title("menu.espionage.foreign-title"));
        inventory.setItem(4, EspionageService.canViewExact(viewer, faction)
                ? item(Material.PAPER, MenuText.name("menu.espionage.court-offices"), MenuText.lines("menu.espionage.exact")) : reportHeader(viewer, EspionageService.report(viewer, faction)));
        inventory.setItem(13, foreignPositionsItem(viewer, faction));
        inventory.setItem(26, manager.createBackButton(SFGUI.FOREIGN_POSITIONS_VIEW));
        viewer.openInventory(inventory);
    }

    public static void positions(Player viewer, Faction faction, InventoryManager manager) {
        if (!EspionageService.isOwn(viewer, faction)) { foreignPositions(viewer, faction, manager); return; }
        Inventory inventory = Bukkit.createInventory(new SFInventoryHolder(faction.getId(), SFGUI.SPECIAL_POSITIONS),
                27, MenuText.title("menu.espionage.positions-title"));
        int slot = 10;
        for (SpecialPosition office : SpecialPosition.values()) {
            var holder = office == SpecialPosition.SPYMASTER ? EspionageService.spymaster(faction) : faction.getEspionage().holder(office);
            List<String> lore = new ArrayList<>(MenuText.lines("menu.espionage.holder", "holder", holderName(viewer, holder)));
            MenuText.click(lore, "menu.click.inspect-office");
            ItemStack option = item(Material.ENDER_EYE, MenuText.name("menu.espionage.office-name", "office", office.label()), lore);
            var meta = option.getItemMeta();
            meta.getPersistentDataContainer().set(new NamespacedKey(SimpleFactions.plugin, "special-office"),
                    PersistentDataType.STRING, office.name());
            option.setItemMeta(meta);
            inventory.setItem(slot++, option);
        }
        inventory.setItem(26, manager.createBackButton(SFGUI.SPECIAL_POSITIONS));
        viewer.openInventory(inventory);
    }

    public static void spymasterOffice(Player viewer, Faction faction, InventoryManager manager) {
        if (!EspionageService.isOwn(viewer, faction)) return;
        Inventory inventory = Bukkit.createInventory(new SFInventoryHolder(faction.getId(), SFGUI.SPYMASTER_VIEW),
                27, MenuText.title("menu.espionage.spymaster-title"));
        SpecialPositionAssignment holder = EspionageService.spymaster(faction);
        long now = System.currentTimeMillis();
        List<String> about = new ArrayList<>(MenuText.lines("menu.espionage.aptitude", "aptitude", EspionageService.effectiveAptitude(faction, holder)));
        buildUpLine(about, holder, now);
        MenuText.add(about, holder == null ? "menu.espionage.falls-to-leader"
                : holder.automatic ? "menu.espionage.held-by-leader" : "menu.espionage.appointed-by-leader");
        MenuText.add(about, "menu.espionage.duties");
        if (holder == null) MenuText.add(about, EspionageConfig.militaryOnly() ? "menu.espionage.open-military" : "menu.espionage.open-all");
        else MenuText.add(about, EspionageConfig.militaryOnly() ? "menu.espionage.guarded-military" : "menu.espionage.guarded-all");
        if (holder != null && holder.isHolder(viewer.getUniqueId())) MenuText.click(about, "menu.click.inspect-conduct");
        else MenuText.add(about, "menu.espionage.conduct-private");
        ItemStack head = item(Material.PLAYER_HEAD, MenuText.name("menu.espionage.spymaster", "spymaster", holderName(viewer, holder)), about);
        if (holder != null) {
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            meta.setOwningPlayer(Bukkit.getOfflinePlayer(holder.playerId));
            head.setItemMeta(meta);
        }
        inventory.setItem(13, head);
        if (faction.isLeader(Members.key(viewer))) {
            long next = EspionageService.nextAppointmentAt(faction);
            List<String> appoint = new ArrayList<>(MenuText.lines("menu.espionage.appoint-lore"));
            buildUpTerms(appoint);
            if (faction.getEspionage().appointmentCount(SpecialPosition.SPYMASTER) == 0) MenuText.add(appoint, "menu.espionage.first-appointment");
            else if (EspionageConfig.stabilityPenalty() <= 0 || EspionageConfig.penaltyDays() <= 0) MenuText.add(appoint, "menu.espionage.no-unrest");
            else MenuText.add(appoint, "menu.espionage.unrest", "points", EspionageConfig.stabilityPenalty(), "days", EspionageConfig.penaltyDays());
            if (now < next) MenuText.add(appoint, "menu.espionage.next-appointment", "time", EspionageService.duration(next - now));
            else MenuText.add(appoint, "menu.espionage.can-appoint");
            inventory.setItem(11, item(Material.NAME_TAG, MenuText.name("menu.espionage.appoint"), appoint));
            inventory.setItem(15, item(Material.REDSTONE, MenuText.name("menu.espionage.remove"), MenuText.lines("menu.espionage.remove-lore")));
        }
        inventory.setItem(26, manager.createBackButton(SFGUI.SPYMASTER_VIEW));
        viewer.openInventory(inventory);
    }

    public static void settings(Player viewer, Faction faction, InventoryManager manager) {
        SpecialPositionAssignment holder = EspionageService.spymaster(faction);
        if (!EspionageService.isOwn(viewer, faction) || holder == null || !holder.isHolder(viewer.getUniqueId())) return;
        Inventory inventory = Bukkit.createInventory(new SFInventoryHolder(faction.getId(), SFGUI.SPYMASTER_SETTINGS),
                        27, MenuText.title("menu.espionage.conduct-title"));
        List<String> about = new ArrayList<>(MenuText.lines("menu.espionage.aptitude", "aptitude", EspionageService.effectiveAptitude(faction, holder)));
        buildUpLine(about, holder, System.currentTimeMillis());
        MenuText.add(about, "menu.espionage.instructions-lore");
        inventory.setItem(4, item(Material.PAPER, MenuText.name("menu.espionage.instructions"), about));
        inventory.setItem(11, conduct(true, holder.offenseReduction));
        inventory.setItem(15, conduct(false, holder.defenseReduction));
        if (EspionageConfig.sharingAllowed()) {
            var overlord = faction.getOverlord();
            inventory.setItem(SHARE_OVERLORD_SLOT, sharing(MenuText.name("menu.espionage.share-overlord"), faction.getEspionage().sharing(SharingPartner.OVERLORD),
                    overlord == null ? MenuText.lines("menu.espionage.no-overlord")
                            : MenuText.lines("menu.espionage.overlord", "faction", Texts.name(overlord.getName()))));
            int vassals = faction.getVassals().size();
            inventory.setItem(SHARE_VASSALS_SLOT, sharing(MenuText.name("menu.espionage.share-vassals"), faction.getEspionage().sharing(SharingPartner.VASSALS),
                    vassals == 0 ? MenuText.lines("menu.espionage.no-vassals") : MenuText.lines("menu.espionage.vassals", "vassals", vassals)));
            int allies = net.tfminecraft.simplefactions.managers.RelationManager.getAllies(faction).size();
            inventory.setItem(SHARE_ALLIES_SLOT, sharing(MenuText.name("menu.espionage.share-allies"), faction.getEspionage().sharing(SharingPartner.ALLIES),
                    allies == 0 ? MenuText.lines("menu.espionage.no-allies") : MenuText.lines("menu.espionage.allies", "allies", allies)));
        }
        inventory.setItem(26, manager.createBackButton(SFGUI.SPYMASTER_SETTINGS));
        viewer.openInventory(inventory);
    }

    private static Object holderName(Player viewer, SpecialPositionAssignment holder) {
        return holder == null ? MenuText.word("menu.espionage.vacant") : Texts.name(Members.display(viewer, holder.playerName));
    }

    private static void buildUpLine(List<String> lore, SpecialPositionAssignment holder, long now) {
        long remaining = EspionageService.buildUpRemaining(holder, now);
        if (remaining <= 0) MenuText.add(lore, "menu.espionage.network-established");
        else MenuText.add(lore, "menu.espionage.network-building", "time", EspionageService.duration(remaining));
    }

    private static void buildUpTerms(List<String> lore) {
        if (!EspionageConfig.buildsUp()) MenuText.add(lore, "menu.espionage.full-at-once");
        else MenuText.add(lore, "menu.espionage.builds-up", "percent", Math.round(EspionageConfig.startingAptitude() * 100),
                "time", EspionageService.duration(Math.round(EspionageConfig.buildUpDays() * 86_400_000)));
    }

    private static final int SHARE_OVERLORD_SLOT = 21, SHARE_ALLIES_SLOT = 22, SHARE_VASSALS_SLOT = 23;

    private static ItemStack sharing(String title, IntelligenceTier tier, List<String> partner) {
        List<String> lore = new ArrayList<>(partner);
        if (tier == IntelligenceTier.UNKNOWN) MenuText.add(lore, "menu.espionage.sharing-nothing");
        else MenuText.add(lore, "menu.espionage.sharing", "tier", tier.label());
        MenuText.add(lore, "menu.espionage.sharing-lore");
        MenuText.click(lore, "menu.click.cycle-sharing");
        return item(tier == IntelligenceTier.UNKNOWN ? Material.BOOK : Material.WRITABLE_BOOK, title, lore);
    }

    static IntelligenceTier nextSharing(IntelligenceTier tier) {
        var tiers = IntelligenceTier.values();
        return tiers[(tier.ordinal() + 1) % tiers.length];
    }

    private static ItemStack conduct(boolean offense, int reduction) {
        var level = SabotageText.level(offense, reduction);
        List<String> lore = new ArrayList<>(SabotageText.lore(offense));
        if (!lore.isEmpty()) lore.add("");
        lore.add(level.name());
        lore.addAll(level.lore());
        List<String> footer = SabotageText.footer();
        if (!footer.isEmpty()) lore.add("");
        lore.addAll(footer);
        return item(reduction == 0 ? Material.LIME_DYE : Material.RED_DYE,
                MenuText.name("menu.espionage.conduct", "conduct", MenuText.coloured(SabotageText.title(offense))),
                lore.stream().map(StringFormatter::formatHex).toList());
    }

    private static void candidates(Player viewer, Faction faction, InventoryManager manager, int page) {
        if (!EspionageService.isOwn(viewer, faction) || !faction.isLeader(Members.key(viewer))) return;
        List<String> members = faction.getMembers().stream().distinct()
                .filter(name -> EspionageService.eligible(faction, name))
                .sorted(java.util.Comparator.comparing(Members::display, String.CASE_INSENSITIVE_ORDER)).toList();
        int safePage = Math.max(0, Math.min(page, Math.max(0, (members.size() - 1) / 45)));
        Inventory inventory = Bukkit.createInventory(new SFInventoryHolder(faction.getId(), SFGUI.SPYMASTER_SELECT, safePage),
                54, MenuText.title("menu.espionage.appoint-title"));
        int start = safePage * 45;
        for (int index = start; index < Math.min(start + 45, members.size()); index++) {
            String name = members.get(index);
            List<String> lore = new ArrayList<>(MenuText.lines("menu.espionage.candidate-guild", "represents",
                    MenuText.coloured(net.tfminecraft.simplefactions.utils.Represents.represents(faction, name))));
            buildUpTerms(lore);
            if (!Members.isOnline(name)) MenuText.add(lore, "menu.espionage.candidate-offline");
            else MenuText.click(lore, "menu.click.appoint-spymaster");
            ItemStack head = item(Material.PLAYER_HEAD, MenuText.name("menu.member", "member", Texts.name(Members.display(viewer, name))), lore);
            var meta = head.getItemMeta();
            meta.getPersistentDataContainer().set(new NamespacedKey(SimpleFactions.plugin, "spy-candidate"),
                    PersistentDataType.STRING, name);
            head.setItemMeta(meta);
            inventory.setItem(index - start, head);
        }
        if (safePage > 0) inventory.setItem(45, item(Material.ARROW, MenuText.name("menu.previous-page")));
        if (start + 45 < members.size()) inventory.setItem(52, item(Material.ARROW, MenuText.name("menu.next-page")));
        inventory.setItem(53, manager.createBackButton(SFGUI.SPYMASTER_SELECT));
        viewer.openInventory(inventory);
    }

    public static boolean handles(SFGUI type) {
        return type == SFGUI.SPECIAL_POSITIONS || type == SFGUI.SPYMASTER_VIEW
                || type == SFGUI.SPYMASTER_SETTINGS || type == SFGUI.SPYMASTER_SELECT || type == SFGUI.FOREIGN_LEDGER_VIEW || type == SFGUI.FOREIGN_POSITIONS_VIEW;
    }

    public static void click(InventoryClickEvent event, Player viewer, SFInventoryHolder menu, InventoryManager manager) {
        event.setCancelled(true);
        if (menu.getType() == SFGUI.FOREIGN_POSITIONS_VIEW) {
            var faction = FactionManager.getByString(menu.getId());
            if (faction == null) viewer.closeInventory();
            else if (event.getRawSlot() == 26) manager.factionView(viewer, faction);
            else foreignPositions(viewer, faction, manager); // Recheck current tier and viewing permission.
            return;
        }
        if (menu.getType() == SFGUI.FOREIGN_LEDGER_VIEW) {
            if (event.getRawSlot() == 26) {
                var guild = FactionManager.getGuildByString(menu.getId());
                if (guild != null) {
                    if (guild.isBase()) manager.factionView(viewer, guild.getFaction());
                    else manager.guildView(viewer, guild);
                }
            }
            return;
        }
        Faction faction = FactionManager.getByString(menu.getId());
        if (faction == null || !EspionageService.isOwn(viewer, faction)) {
            viewer.closeInventory();
            return;
        }
        int slot = event.getRawSlot();
        if (menu.getType() == SFGUI.SPECIAL_POSITIONS) {
            if (slot == 26) manager.factionView(viewer, faction);
            else if (event.getCurrentItem() != null && event.getCurrentItem().hasItemMeta()) {
                String office = event.getCurrentItem().getItemMeta().getPersistentDataContainer()
                        .get(new NamespacedKey(SimpleFactions.plugin, "special-office"), PersistentDataType.STRING);
                if (SpecialPosition.SPYMASTER.name().equals(office)) spymasterOffice(viewer, faction, manager);
            }
        } else if (menu.getType() == SFGUI.SPYMASTER_VIEW) {
            if (slot == 26) positions(viewer, faction, manager);
            else if (slot == 13) settings(viewer, faction, manager);
            else if (slot == 11) candidates(viewer, faction, manager, 0);
            else if (slot == 15 && EspionageService.remove(viewer, faction)) spymasterOffice(viewer, faction, manager);
        } else if (menu.getType() == SFGUI.SPYMASTER_SETTINGS) {
            if (slot == 26) spymasterOffice(viewer, faction, manager);
            else if (slot == 11 || slot == 15) {
                SpecialPositionAssignment holder = EspionageService.spymaster(faction);
                if (holder == null || !holder.isHolder(viewer.getUniqueId())) {
                    viewer.closeInventory();
                    return;
                }
                int current = slot == 11 ? holder.offenseReduction : holder.defenseReduction;
                if (EspionageService.setSabotage(viewer, faction, slot == 11, (current + 25) % 125)) {
                    settings(viewer, faction, manager);
                }
            } else if (slot == SHARE_OVERLORD_SLOT || slot == SHARE_ALLIES_SLOT || slot == SHARE_VASSALS_SLOT) {
                var partner = slot == SHARE_OVERLORD_SLOT ? SharingPartner.OVERLORD
                        : slot == SHARE_ALLIES_SLOT ? SharingPartner.ALLIES : SharingPartner.VASSALS;
                if (EspionageService.setSharing(viewer, faction, partner, nextSharing(faction.getEspionage().sharing(partner))))
                    settings(viewer, faction, manager);
            }
        } else {
            if (!faction.isLeader(Members.key(viewer))) { viewer.closeInventory(); return; }
            if (slot == 53) spymasterOffice(viewer, faction, manager);
            else if (slot == 45 || slot == 52) candidates(viewer, faction, manager, menu.getPage() + (slot == 45 ? -1 : 1));
            else if (event.getCurrentItem() != null && event.getCurrentItem().hasItemMeta()) {
                String candidate = event.getCurrentItem().getItemMeta().getPersistentDataContainer()
                        .get(new NamespacedKey(SimpleFactions.plugin, "spy-candidate"), PersistentDataType.STRING);
                if (candidate != null && EspionageService.appoint(viewer, faction, Members.player(candidate))) {
                    spymasterOffice(viewer, faction, manager);
                }
            }
        }
    }
}
