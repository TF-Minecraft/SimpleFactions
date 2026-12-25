package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.war.freeze.PreparationFreeze;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.loaders.InstallationConfigLoader;
import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.installation.InstallationConstruction;
import net.tfminecraft.simplefactions.installation.InstallationKind;
import net.tfminecraft.simplefactions.installation.handler.InstallationHandler;
import net.tfminecraft.simplefactions.keys.Keys;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRecord;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages;
import net.tfminecraft.tlibs.utils.TimeFormatter;

public class InstallationCreator {

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createSummary(Faction f) {
        InstallationHandler handler = f.getInstallationHandler();
        int forts = 0;
        int ports = 0;
        int airports = 0;
        int trainStations = 0;
        double totalUpkeep = 0;
        for (Installation installation : handler.getAll()) {
            totalUpkeep += InstallationConfigLoader.getDailyUpkeep(
                    installation.getKind(), installation.getLevel());
            switch (installation.getKind()) {
                case FORT:
                    forts++;
                    break;
                case PORT:
                    ports++;
                    break;
                case AIRPORT:
                    airports++;
                    break;
                case TRAIN_STATION:
                    trainStations++;
                    break;
                default:
                    break;
            }
        }

        ItemStack item = new ItemStack(Material.GREEN_CONCRETE, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.faction.installations"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.installation.total", "installations", handler.getAll().size());
        MenuText.add(lore, "menu.faction.installation-counts", "forts", forts, "ports", ports, "airports", airports, "stations", trainStations);
        MenuText.add(lore, "menu.faction.installation-upkeep", "upkeep", Formatter.formatDouble(totalUpkeep));
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createInstallationIcon(Installation installation) {
        ItemStack item = iconFor(installation.getKind());
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name(installation));
        meta.setLore(createOperationalLore(installation));
        meta.getPersistentDataContainer()
                .set(Keys.STRING_KEY, PersistentDataType.STRING, installation.getId());
        item.setItemMeta(meta);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createConstructionIcon(InstallationConstruction construction, Faction faction) {
        ItemStack item = new ItemStack(Material.YELLOW_CONCRETE, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name(construction));
        List<String> lore = createConstructionLore(construction, faction.getInstallationHandler().getById(construction.getId()));
        String frozen = PreparationFreeze.frozenLore(PreparationFreeze.freeze(faction, net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock.now()));
        if (frozen != null) lore.add(frozen);
        MenuText.click(lore, "menu.click.cancel");
        meta.setLore(lore);
        meta.getPersistentDataContainer()
                .set(Keys.STRING_KEY, PersistentDataType.STRING, construction.getId());
        meta.getPersistentDataContainer()
                .set(Keys.QUEUE_CANCEL, PersistentDataType.STRING,
                        QueueCancelPayload.installation(faction.getId(), construction.getId()));
        item.setItemMeta(meta);
        return item;
    }

    private static String name(Installation installation) {
        return MenuText.name("menu.report.installation", "installation", Texts.name(installation.getName()));
    }

    private static String name(InstallationConstruction construction) {
        return MenuText.name(construction.isUpgrade() ? "menu.installation.upgrading" : "menu.installation.building",
                "installation", Texts.name(construction.getName()));
    }

    private static List<String> createConstructionLore(InstallationConstruction construction, Installation current) {
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.installation.kind", "kind", construction.getKind().getDisplayName());
        if (construction.isUpgrade() && current != null) {
            MenuText.add(lore, "menu.installation.upgrade-to", "level", current.getLevel() + 1);
        }
        MenuText.add(lore, "menu.installation.province", "id", construction.getProvince());
        MenuText.add(lore, "menu.installation.coordinates", "x", construction.getCenterX(), "z", construction.getCenterZ());
        MenuText.add(lore, "menu.upgrade.time-left", "time", TimeFormatter.formatTime(construction.getTimeLeft()));
        return lore;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createDetailItem(Installation installation) {
        return createDetailItem(installation, null);
    }

    @SuppressWarnings("deprecation")
    public ItemStack createDetailItem(
            Installation installation, InstallationConstruction pendingUpgrade) {
        ItemStack item = iconFor(installation.getKind());
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name(installation));
        meta.setLore(createOperationalLore(installation, pendingUpgrade));
        meta.getPersistentDataContainer()
                .set(Keys.STRING_KEY, PersistentDataType.STRING, installation.getId());
        item.setItemMeta(meta);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createConstructionDetailItem(InstallationConstruction construction) {
        return createConstructionDetailItem(construction, null);
    }

    public ItemStack createConstructionDetailItem(
            InstallationConstruction construction, Installation current) {
        ItemStack item = new ItemStack(Material.YELLOW_CONCRETE, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name(construction));
        List<String> lore = createConstructionLore(construction, current);
        MenuText.add(lore, construction.isUpgrade() ? "menu.installation.status-upgrading" : "menu.installation.status-building");
        meta.setLore(lore);
        meta.getPersistentDataContainer()
                .set(Keys.STRING_KEY, PersistentDataType.STRING, construction.getId());
        item.setItemMeta(meta);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createDeconstructButton(String id, boolean pending) {
        return createDeconstructButton(id, pending, false);
    }

    @SuppressWarnings("deprecation")
    public ItemStack createDeconstructButton(String id, boolean pending, boolean upgrade) {
        ItemStack item = new ItemStack(Material.RED_CONCRETE, 1);
        ItemMeta meta = item.getItemMeta();
        List<String> lore = new ArrayList<>();
        if (pending) {
            meta.setDisplayName(MenuText.name(upgrade ? "menu.installation.cancel-upgrade" : "menu.installation.cancel-construction"));
            MenuText.click(lore, upgrade ? "menu.click.cancel-upgrade" : "menu.click.cancel-build");
        } else {
            meta.setDisplayName(MenuText.name("menu.installation.deconstruct"));
            MenuText.click(lore, "menu.click.deconstruct");
        }
        meta.setLore(lore);
        meta.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    @SuppressWarnings("deprecation")
    public ItemStack createCancelUpgradeButton(
            Installation installation, InstallationConstruction upgrade) {
        ItemStack item = new ItemStack(Material.BARRIER, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.installation.cancel-upgrade"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.installation.target-level", "level", installation.getLevel() + 1);
        MenuText.add(lore, "menu.upgrade.time-left", "time", TimeFormatter.formatTime(upgrade.getTimeLeft()));
        MenuText.click(lore, "menu.click.cancel");
        meta.setLore(lore);
        meta.getPersistentDataContainer()
                .set(Keys.STRING_KEY, PersistentDataType.STRING, upgrade.getId());
        item.setItemMeta(meta);
        return item;
    }

    private List<String> createOperationalLore(Installation installation) {
        return createOperationalLore(installation, null);
    }

    private List<String> createOperationalLore(
            Installation installation, InstallationConstruction pendingUpgrade) {
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.installation.kind", "kind", installation.getKind().getDisplayName());
        int maximum = InstallationConfigLoader.getMaximumLevel(installation.getKind());
        if (maximum > 1) {
            MenuText.add(lore, "menu.installation.level", "level", installation.getLevel(), "max", maximum);
        }
        if (pendingUpgrade != null && pendingUpgrade.isUpgrade()) {
            MenuText.add(lore, "menu.installation.upgrading-to", "level", installation.getLevel() + 1,
                    "time", TimeFormatter.formatTime(pendingUpgrade.getTimeLeft()));
        }
        MenuText.add(lore, "menu.installation.province", "id", installation.getProvince());
        MenuText.add(lore, "menu.installation.coordinates", "x", installation.getCenterX(), "z", installation.getCenterZ());
        MenuText.add(lore, "menu.installation.upkeep", "upkeep", Formatter.formatDouble(
                InstallationConfigLoader.getDailyUpkeep(installation.getKind(), installation.getLevel())));
        for (var slot : InstallationConfigLoader
                .getCategorySlots(installation.getKind(), installation.getLevel())
                .entrySet()) {
            addSlots(lore, slot.getKey(), slot.getValue());
        }
        return lore;
    }

    private static void addSlots(List<String> lore, String category, int slots) {
        MenuText.add(lore, "menu.installation.slots", "category", MenuText.coloured(categoryDisplayName(category)), "slots", slots);
    }

    @SuppressWarnings("deprecation")
    public ItemStack createUpgradeButton(Installation installation) {
        int nextLevel = installation.getLevel() + 1;
        ItemStack item = new ItemStack(Material.ANVIL, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.installation.upgrade"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.installation.next-level", "level", nextLevel);
        MenuText.add(lore, "menu.installation.upkeep", "upkeep", Formatter.formatDouble(
                InstallationConfigLoader.getDailyUpkeep(installation.getKind(), nextLevel)));
        MenuText.add(lore, "menu.installation.build-time", "time", TimeFormatter.formatTime(
                InstallationConfigLoader.getConstructionTimeSeconds(installation.getKind(), nextLevel)));
        for (var slot : InstallationConfigLoader
                .getCategorySlots(installation.getKind(), nextLevel)
                .entrySet()) {
            addSlots(lore, slot.getKey(), slot.getValue());
        }
        MenuText.click(lore, "menu.click.upgrade");
        meta.setLore(lore);
        meta.getPersistentDataContainer()
                .set(Keys.STRING_KEY, PersistentDataType.STRING, installation.getId());
        item.setItemMeta(meta);
        return item;
    }

    static String categoryDisplayName(String categoryId) {
        String configuredName = VehiclesConfigLoader.getCategoryDisplayName(categoryId);
        if (configuredName != null) {
            return configuredName;
        }
        return VehicleFindMessages.typeName(categoryId);
    }

    static ItemStack iconFor(InstallationKind kind) {
        Material fallback = kind == InstallationKind.TRAIN_STATION ? Material.MINECART : Material.GREEN_CONCRETE;
        return IconGetter.getIconOrDefault("installation_" + kind.getCommandName(), fallback);
    }

    static ItemStack vehicleIcon(String vehicleTypeId) {
        if (vehicleTypeId == null || vehicleTypeId.isBlank()) {
            return new ItemStack(Material.MINECART, 1);
        }
        return IconGetter.getIconOrDefault("vehicle_" + vehicleTypeId.trim(), Material.MINECART);
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createBerthedVehicleIcon(
            PlayerVehicleRecord record, Optional<Location> location, boolean leader) {
        ItemStack item = vehicleIcon(record.getVehicleTypeId());
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.vehicle.name", "vehicle", Texts.name(VehicleFindMessages.resolveVehicleName(record.getVehicleUuid()))));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.vehicle.type-line", "type", VehicleFindMessages.typeName(record.getVehicleTypeId()));
        MenuText.add(lore, "menu.vehicle.location", "location", VehicleFindMessages.location(location));
        if (leader) {
            MenuText.click(lore, "menu.click.take-vehicle");
        }
        meta.setLore(lore);
        meta.getPersistentDataContainer()
                .set(Keys.STRING_KEY, PersistentDataType.STRING, record.getVehicleUuid());
        item.setItemMeta(meta);
        return item;
    }
}
