package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.identity.Members;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.enums.SFGUI;
import net.tfminecraft.simplefactions.espionage.*;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.managers.holder.SFInventoryHolder;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;

/** Read-only versions of the normal menus: original slots and template icons, cached intelligence only. */
@SuppressWarnings("deprecation")
public final class ReportedMenus {
    public static final Set<SFGUI> READABLE = java.util.EnumSet.of(SFGUI.MILITARY_VIEW, SFGUI.GOVERNMENT_VIEW,
            SFGUI.INSTALLATIONS_VIEW, SFGUI.INSTALLATION_DETAIL_VIEW, SFGUI.LAW_VIEW, SFGUI.LAW_SELECT,
            SFGUI.TAX_VIEW, SFGUI.TAX_VIEW_SPECIFIC, SFGUI.UPGRADE_VIEW, SFGUI.COMPANY_VIEW,
            SFGUI.COUNCIL_VIEW, SFGUI.PROPOSALS, SFGUI.MOVEMENT_LIST, SFGUI.STABILITY_VIEW,
            SFGUI.LOAN_MAIN_VIEW, SFGUI.LOANS_GIVEN_VIEW, SFGUI.LOANS_TAKEN_VIEW,
            SFGUI.COMPANY_SLOTS_VIEW, SFGUI.COMPANY_ROSTER_VIEW, SFGUI.COMPANY_UPGRADE_VIEW, SFGUI.CONTRACT_LIST_VIEW);
    private ReportedMenus() {}

    private static void prepare(Inventory inventory) {
        inventory.clear();
        if (inventory.getHolder(false) instanceof SFInventoryHolder holder) holder.markReported();
    }

    public static ItemStack mask(ItemStack template, String title, List<String> lore) {
        ItemStack item = template.clone();
        var meta = item.getItemMeta();
        meta.setDisplayName(StringFormatter.formatHex(title));
        meta.setLore(lore.stream().map(StringFormatter::formatHex).toList());
        // Template icons carry appearance only. Report items never carry mutation payloads.
        for (var key : new java.util.HashSet<>(meta.getPersistentDataContainer().getKeys())) meta.getPersistentDataContainer().remove(key);
        item.setItemMeta(meta);
        return item;
    }

    /** A reported number with its unit, or "Unknown". */
    static Component known(IntelligenceReport report, String metric, String units) {
        String value = report == null ? IntelligenceReport.UNKNOWN : report.display(metric);
        return value.equals(IntelligenceReport.UNKNOWN) ? unknown() : Component.text(value + units);
    }

    static Component unknown() {
        return MenuText.coloured(MenuText.text("menu.unknown"));
    }

    private static Object reported(List<String> names) {
        return names.isEmpty() ? unknown() : MenuText.coloured(names.getFirst());
    }

    /** The leader's name for a menu text, or "Unknown". */
    static Component guildLeader(Player viewer, Guild guild) {
        String name = knownGuildLeader(viewer, guild);
        return name == null ? unknown() : Texts.name(name);
    }

    /** The leader's name, or null when the viewer does not know it. */
    static String knownGuildLeader(Player viewer, Guild guild) {
        String dead = net.tfminecraft.simplefactions.guild.LeaderlessGuilds.deadLeaderLabel(guild);
        if (dead != null) return dead;
        if (EspionageService.canViewExact(viewer, guild.getFaction()) || guild.getFaction().isLeader(guild.getLeader()))
            return Members.display(viewer, guild.getLeader());
        var report = EspionageService.report(viewer, guild.getFaction());
        var names = report == null ? List.<String>of() : report.details("guild-leader", "guild-leader:" + guild.getId());
        return names.isEmpty() ? null : names.getFirst();
    }

    /** Vehicles berthed at a foreign installation, from the daily report. */
    public static ItemStack berthedVehicles(IntelligenceReport report, String installationId) {
        return EspionageView.item(Material.MINECART, MenuText.name("menu.report.berthed-vehicles"),
                VehicleIntelligence.lore(report, installationId).toArray(String[]::new));
    }

    public static ItemStack branch(Player viewer, Guild guild, net.tfminecraft.simplefactions.guild.branch.Branch branch) {
        var report = EspionageService.report(viewer, guild.getFaction());
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.level-tag", "level", MenuText.coloured(IntelligenceLedger.value(report, guild, "Branch:" + branch.getId(), "")));
        lore.add(""); lore.addAll(branch.getDescription()); lore.add("");
        MenuText.add(lore, "menu.effects-header");
        var levels = report == null ? null : report.estimate(IntelligenceLedger.key(guild, "Branch:" + branch.getId()));
        for (var key : branch.getModifierKeys()) {
            var modifier = branch.getModifier(key);
            if (modifier == null) continue;
            Component estimate = unknown();
            if (levels != null) {
                double first = modifier.getCurrent((int) Math.min(Integer.MAX_VALUE, levels.lower()));
                double second = modifier.getCurrent((int) Math.min(Integer.MAX_VALUE, levels.upper()));
                estimate = EffectDisplay.range(key, first, second, levels.isExact() ? String.valueOf(first)
                        : MenuText.word("menu.range", "from", Math.floor(Math.min(first, second)), "to", Math.ceil(Math.max(first, second))));
            }
            MenuText.add(lore, "menu.effect.value", "effect", MenuText.coloured(key.getName()), "value", estimate);
        }
        return mask(branch.getIconItem(), branch.getName(), lore);
    }

    public static void military(Inventory inventory, Player viewer, Faction faction, InventoryManager manager) {
        var report = EspionageService.report(viewer, faction);
        prepare(inventory);
        inventory.setItem(4, EspionageView.reportHeader(viewer, report));
        inventory.setItem(10, EspionageView.factionItem(viewer, faction, net.tfminecraft.simplefactions.enums.MenuItemType.MILITARY));
        int slot = 12;
        for (var regiment : faction.getMilitary().getRegiments()) {
            if (slot > 38) break;
            List<String> lore = new ArrayList<>();
            MenuText.add(lore, regiment.isLevy() ? "menu.report.levies" : "menu.report.slots",
                    "slots", known(report, "Regiment:" + regiment.getId() + (regiment.isLevy() ? ":Levies" : ":Soldiers"), ""));
            MenuText.add(lore, "menu.report.upkeep"); lore.add(""); lore.addAll(regiment.getDescription());
            inventory.setItem(slot++, mask(regiment.getIcon(), regiment.getName(), lore));
        }
        queue(inventory, report, "training", "training", "menu.report.training-queue");
        inventory.setItem(49, EspionageView.item(Material.MINECART, MenuText.name("menu.report.faction-vehicles"), VehicleIntelligence.lore(report, null).toArray(String[]::new)));
        inventory.setItem(53, manager.createBackButton(SFGUI.MILITARY_VIEW));
    }

    private static void queue(Inventory inventory, IntelligenceReport report, String field, String key, String label) {
        boolean known = report != null && report.allows(field);
        List<String> names = known ? report.details(field, key) : List.of();
        for (int index = 0; index < 3; index++) {
            if (known && index >= names.size()) continue;
            boolean training = field.equals("training");
            inventory.setItem(39 + index, item(Material.CLOCK, known ? MenuText.name(index > 0 ? "menu.report.queued"
                            : training ? "menu.report.training" : "menu.report.upgrading", "name", MenuText.coloured(names.get(index)))
                            : MenuText.name(label),
                    known && training ? MenuText.lines("menu.report.seconds-left", "seconds", known(report, "Training:" + index, ""))
                            : MenuText.lines(known ? "menu.report.time-left" : "menu.report.queue-status")));
        }
    }

    public static void upgrades(Inventory inventory, Player viewer, Guild guild, InventoryManager manager) {
        var report = EspionageService.report(viewer, guild.getFaction());
        prepare(inventory);
        int slot = 9;
        for (var upgrade : guild.getUpgrades()) {
            if (slot > 17) break;
            List<String> lore = new ArrayList<>();
            MenuText.add(lore, "menu.report.level", "level", MenuText.coloured(IntelligenceLedger.value(report, guild, "Upgrade:" + upgrade.getId(), "")));
            lore.addAll(upgrade.getDescription()); MenuText.add(lore, "menu.report.effects");
            inventory.setItem(slot++, mask(upgrade.getIconItem(), upgrade.getName(), lore));
        }
        queue(inventory, report, "upgrades", "upgrading:" + guild.getId(), "menu.report.upgrade-queue");
        inventory.setItem(53, manager.createBackButton(SFGUI.UPGRADE_VIEW));
    }

    public static void government(Inventory inventory, Player viewer, Faction faction, InventoryManager manager) {
        prepare(inventory);
        var report = EspionageService.report(viewer, faction);
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.faction.ruler", "title", faction.getRulerTitle(), "leader", Texts.name(Members.display(viewer, faction.getLeader())));
        MenuText.add(lore, "menu.report.admin-power", "power", known(report, "Administrative power", ""));
        lore.add("");
        MenuText.add(lore, "menu.faction.ruling-system", "system", faction.getGovernmentString());
        inventory.setItem(10, mask(new ItemStack(Material.WRITABLE_BOOK), MenuText.name("menu.faction.government"), lore));
        inventory.setItem(11, mask(IconGetter.getIconOrDefault("stability", Material.GREEN_DYE), MenuText.name("menu.state.name",
                "status", MenuText.coloured(IntelligenceReport.stabilityState(report)),
                "stability", MenuText.coloured(IntelligenceReport.stabilityRange(report))), MenuText.lines("menu.report.modifiers")));
        inventory.setItem(12, mask(IconGetter.getIconOrDefault("overlord", Material.BLACK_DYE),
                MenuText.name("menu.report.legitimacy", "legitimacy", known(report, "Legitimacy", "")), MenuText.lines("menu.report.effects")));
        List<String> council = MenuText.lines("menu.report.council-size", "members", known(report, "Council size", ""));
        MenuText.add(council, "menu.report.council-members");
        inventory.setItem(13, item(Material.PAPER, MenuText.name("menu.report.council"), council));
        if (faction.getGovernment().hasElections())
            inventory.setItem(14, item(Material.PAPER, MenuText.name("menu.report.elections"), MenuText.lines("menu.report.election-details")));
        inventory.setItem(15, item(Material.WRITABLE_BOOK, MenuText.name("menu.report.proposals"), MenuText.lines("menu.report.no-foreign-proposals")));
        inventory.setItem(24, item(Material.PAPER, MenuText.name("menu.report.current-proposals"), MenuText.lines("menu.report.proposals-unknown")));
        inventory.setItem(33, item(Material.PAPER, MenuText.name("menu.report.movements"), MenuText.lines("menu.report.movements-unknown")));
        inventory.setItem(53, manager.createBackButton(SFGUI.GOVERNMENT_VIEW));
    }

    public static void installations(Inventory inventory, Player viewer, Faction faction, InventoryManager manager) {
        prepare(inventory);
        var report = EspionageService.report(viewer, faction);
        inventory.setItem(10, EspionageView.factionItem(viewer, faction, net.tfminecraft.simplefactions.enums.MenuItemType.INSTALLATIONS));
        var entries = report == null ? List.<String>of() : report.details("installation-details", "installations");
        int slot = 12;
        for (String entry : entries) {
            if (slot > 38) break;
            String[] fields = entry.split("\n", 3);
            if (fields.length < 3) continue;
            Material material = fields[1].equals("TRAIN_STATION") ? Material.MINECART : Material.GREEN_CONCRETE;
            List<String> lore = installationLore(report, fields[0]);
            lore.add(VehicleIntelligence.lore(report, fields[0]).getFirst());
            inventory.setItem(slot++, item(material, installationName(fields[2]), lore));
        }
        if (report == null || !report.allows("installation-details")) inventory.setItem(12, item(Material.GRAY_CONCRETE,
                MenuText.name("menu.faction.installations"), MenuText.lines("menu.report.locations")));
        var construction = report == null ? List.<String>of() : report.details("installation-details", "construction");
        if (!construction.isEmpty() || report == null || !report.allows("installation-details")) inventory.setItem(39,
                item(Material.YELLOW_CONCRETE, construction.isEmpty() ? MenuText.name("menu.report.construction")
                        : installationName(construction.getFirst()), MenuText.lines("menu.report.time-left")));
        inventory.setItem(53, manager.createBackButton(SFGUI.INSTALLATIONS_VIEW));
    }

    public static void laws(Inventory inventory, Player viewer, Faction faction, InventoryManager manager) {
        prepare(inventory); var report = EspionageService.report(viewer, faction);
        int[] slots = {10,11,12,13,14,15,16,19,20,21,22,23,24,25}; int index = 0;
        for (var group : faction.getLawHandler().getGroupList()) {
            if (index >= slots.length) break;
            var current = report == null ? List.<String>of() : report.details("laws", "law:" + group.getId());
            inventory.setItem(slots[index++], EspionageView.item(Material.WRITABLE_BOOK, StringFormatter.formatHex(group.getName()),
                    MenuText.text("menu.report.current-law", "law", reported(current))));
        }
        inventory.setItem(53, manager.createBackButton(SFGUI.LAW_VIEW));
    }

    public static Inventory open(Player viewer, String id, SFGUI type, int size, String title) {
        return create(id, type, size, title);
    }

    private static Inventory create(String id, SFGUI type, int size, String title) {
        return SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(id, type), size, title);
    }

    private static ItemStack item(Material material, String name, List<String> lore) {
        return EspionageView.item(material, name, lore.toArray(String[]::new));
    }

    private static String installationName(String name) {
        return MenuText.name("menu.report.installation", "installation", MenuText.coloured(name));
    }

    private static List<String> installationLore(IntelligenceReport report, String id) {
        List<String> lore = MenuText.lines("menu.report.level", "level", known(report, "Installation:" + id + ":Level", ""));
        MenuText.add(lore, "menu.report.coordinates");
        return lore;
    }

    public static void taxes(Inventory inventory, Player viewer, Faction faction, InventoryManager manager) {
        prepare(inventory);
        var report = EspionageService.report(viewer, faction); int slot = 0;
        for (var target : net.tfminecraft.simplefactions.government.proposal.TaxTarget.values()) {
            if (!faction.getTaxHandler().canCollectTax(target)) continue;
            inventory.setItem(slot++, taxItem(target, MenuText.lines("menu.report.tax-rate", "rate", known(report, "Tax:" + target.name(), ""))));
        }
        inventory.setItem(17, manager.createBackButton(SFGUI.TAX_VIEW));
    }

    private static ItemStack taxItem(net.tfminecraft.simplefactions.government.proposal.TaxTarget target, List<String> lore) {
        return item(Material.GOLD_INGOT, MenuText.name("menu.report.tax", "tax", target.getDisplayName()), lore);
    }

    public static void company(Inventory inventory, InventoryManager manager) {
        prepare(inventory);
        inventory.setItem(4, item(Material.IRON_SWORD, MenuText.name("menu.report.company"), MenuText.lines("menu.report.company-details")));
        inventory.setItem(11, item(Material.IRON_SWORD, MenuText.name("menu.report.company-slots"), MenuText.lines("menu.report.slots-unknown")));
        inventory.setItem(13, item(Material.PLAYER_HEAD, MenuText.name("menu.report.company-roster"), MenuText.lines("menu.report.roster-unknown")));
        inventory.setItem(15, item(Material.GOLD_INGOT, MenuText.name("menu.report.company-upgrades"), MenuText.lines("menu.report.upgrades-unknown")));
        inventory.setItem(22, item(Material.WRITABLE_BOOK, MenuText.name("menu.report.contracts"), MenuText.lines("menu.report.contracts-unknown")));
        inventory.setItem(26, manager.createBackButton(SFGUI.COMPANY_VIEW));
    }

    public static void loans(Inventory inventory, InventoryManager manager) {
        prepare(inventory);
        inventory.setItem(2, item(Material.GOLD_INGOT, MenuText.name("menu.report.loans-given"), MenuText.lines("menu.report.loans-given-unknown")));
        inventory.setItem(4, item(Material.GOLD_INGOT, MenuText.name("menu.report.loans-taken"), MenuText.lines("menu.report.loans-taken-unknown")));
        inventory.setItem(8, manager.createBackButton(SFGUI.LOAN_MAIN_VIEW));
    }

    /** Only navigation survives masking. No foreign click reaches the original mutation handlers. */
    public static void navigate(org.bukkit.event.inventory.InventoryClickEvent event, Player viewer, SFInventoryHolder holder, InventoryManager manager) {
        Faction faction = EspionageAccess.owner(holder);
        if (faction == null || event.getCurrentItem() == null || event.getCurrentItem().getType() == Material.BARRIER) return;
        int slot = event.getSlot();
        var guild = net.tfminecraft.simplefactions.managers.FactionManager.getGuildByString(holder.getId());
        switch (holder.getType()) {
            case INSTALLATIONS_VIEW -> {
                var report = EspionageService.report(viewer, faction);
                var entries = report == null ? List.<String>of() : report.details("installation-details", "installations");
                if (slot >= 12 && slot <= 38) {
                    int position = 12;
                    for (String entry : entries) {
                        String[] fields = entry.split("\n", 3);
                        if (fields.length != 3) continue;
                        if (position++ == slot) {
                            manager.installationDetailView(viewer, faction, fields[0]);
                            break;
                        }
                    }
                }
            }
            case TAX_VIEW -> {
                var types = java.util.Arrays.stream(net.tfminecraft.simplefactions.government.proposal.TaxTarget.values())
                        .filter(faction.getTaxHandler()::canCollectTax).toList();
                if (slot >= 0 && slot < types.size() && types.get(slot).name().endsWith("_ID")) {
                    var target = types.get(slot);
                    var inventory = create(faction.getId(), SFGUI.TAX_VIEW_SPECIFIC, 54,
                            MenuText.title("menu.report.tax-title", "tax", target.getDisplayName())); prepare(inventory);
                    int position = 0;
                    if (target == net.tfminecraft.simplefactions.government.proposal.TaxTarget.GUILD_ID)
                        for (var entry : faction.getGuildHandler().getGuilds()) {
                            if (entry.isBase() || position >= 53) continue;
                            inventory.setItem(position++, mask(entry.getBanner(),
                                    MenuText.name("menu.guild.name", "guild", Texts.name(entry.getName())), MenuText.lines("menu.report.tax-rate", "rate", unknown())));
                        }
                    else inventory.setItem(0, taxItem(target, MenuText.lines("menu.report.specific-rates")));
                    inventory.setItem(53, manager.createBackButton(SFGUI.TAX_VIEW_SPECIFIC)); viewer.openInventory(inventory);
                }
            }
            case GOVERNMENT_VIEW -> {
                if (slot == 13) {
                    var inventory = create(faction.getId(), SFGUI.COUNCIL_VIEW, 54, MenuText.title("menu.report.council-title")); prepare(inventory);
                    for (int index : new int[]{10,11,12,13,14,15,16,19,20,21,22,23,24,25})
                        inventory.setItem(index, item(Material.PLAYER_HEAD,
                                MenuText.name("menu.report.council-seat"), MenuText.lines("menu.report.office-holder")));
                    inventory.setItem(53, manager.createBackButton(SFGUI.COUNCIL_VIEW)); viewer.openInventory(inventory);
                }
                if (slot == 24) placeholder(viewer, faction.getId(), SFGUI.PROPOSALS, 27, "menu.report.proposals", 13, "menu.report.proposals", 26, manager);
                if (slot == 33) placeholder(viewer, faction.getId(), SFGUI.MOVEMENT_LIST, 54, "menu.report.movements", 10, "menu.report.movements", 53, manager);
            }
            case LAW_VIEW -> {
                int[] slots = {10,11,12,13,14,15,16,19,20,21,22,23,24,25};
                for (int index = 0; index < slots.length && index < faction.getLawHandler().getGroupList().size(); index++) {
                    if (slot != slots[index]) continue;
                    var group = faction.getLawHandler().getGroupList().get(index);
                    var inventory = create(faction.getId(), SFGUI.LAW_SELECT, 27, MenuText.title("menu.report.law-title")); prepare(inventory);
                    int position = 0;
                    var report = EspionageService.report(viewer, faction);
                    var current = report == null ? List.<String>of() : report.details("laws", "law:" + group.getId());
                    for (var law : group.getLaws().values()) {
                        if (position >= 26) break;
                        inventory.setItem(position++, mask(law.getIcon(), law.getName(), MenuText.lines(current.isEmpty() ? "menu.report.policy-unknown"
                                : current.getFirst().equals(law.getName()) ? "menu.report.policy-current" : "menu.report.policy-other")));
                    }
                    inventory.setItem(26, manager.createBackButton(SFGUI.LAW_SELECT)); viewer.openInventory(inventory);
                }
            }
            case LOAN_MAIN_VIEW -> {
                if (slot == 2 || slot == 4) placeholder(viewer, holder.getId(), slot == 2 ? SFGUI.LOANS_GIVEN_VIEW : SFGUI.LOANS_TAKEN_VIEW,
                        54, slot == 2 ? "menu.report.loans-given" : "menu.report.loans-taken", 0, "menu.report.loan-records", 53, manager);
            }
            case COMPANY_VIEW -> {
                if (slot == 11) placeholder(viewer, holder.getId(), SFGUI.COMPANY_SLOTS_VIEW, 54, "menu.report.company-slots", 9, "menu.report.company-slots", 53, manager);
                if (slot == 13) placeholder(viewer, holder.getId(), SFGUI.COMPANY_ROSTER_VIEW, 54, "menu.report.company-roster", 9, "menu.report.company-roster", 53, manager);
                if (slot == 15) placeholder(viewer, holder.getId(), SFGUI.COMPANY_UPGRADE_VIEW, 54, "menu.report.company-upgrades", 9, "menu.report.company-upgrades", 53, manager);
                if (slot == 22) placeholder(viewer, holder.getId(), SFGUI.CONTRACT_LIST_VIEW, 54, "menu.report.contracts", 0, "menu.report.contracts", 53, manager);
            }
            default -> { }
        }
    }

    private static void placeholder(Player viewer, String id, SFGUI type, int size, String titleKey, int slot, String nameKey, int back, InventoryManager manager) {
        var inventory = create(id, type, size, MenuText.title(titleKey)); prepare(inventory);
        inventory.setItem(slot, item(Material.PAPER, MenuText.name(nameKey), MenuText.lines("menu.report.details")));
        inventory.setItem(back, manager.createBackButton(type)); viewer.openInventory(inventory);
    }

    public static void installationDetail(Inventory inventory, Player viewer, Faction faction, String id, InventoryManager manager) {
        prepare(inventory);
        var report = EspionageService.report(viewer, faction);
        var entries = report == null ? List.<String>of() : report.details("installation-details", "installations");
        String title = MenuText.name("menu.report.installation-details"); Material icon = Material.GREEN_CONCRETE;
        for (String entry : entries) {
            String[] fields = entry.split("\n", 3);
            if (fields.length == 3 && fields[0].equals(id)) {
                title = installationName(fields[2]); icon = fields[1].equals("TRAIN_STATION") ? Material.MINECART : Material.GREEN_CONCRETE;
            }
        }
        inventory.setItem(49, item(icon, title, installationLore(report, id)));
        inventory.setItem(0, berthedVehicles(report, id));
        inventory.setItem(53, manager.createBackButton(SFGUI.INSTALLATION_DETAIL_VIEW));
    }
}
