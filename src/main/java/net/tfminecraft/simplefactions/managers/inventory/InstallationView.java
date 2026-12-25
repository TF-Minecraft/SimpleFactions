package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.identity.Members;

import net.tfminecraft.simplefactions.espionage.EspionageService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.holder.SFInventoryHolder;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.loaders.InstallationConfigLoader;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.enums.SFGUI;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.installation.InstallationConstruction;
import net.tfminecraft.simplefactions.installation.handler.InstallationHandler;
import net.tfminecraft.simplefactions.keys.Keys;
import net.tfminecraft.simplefactions.vehicles.berth.InstallationVehicleUnberthService;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRecord;
import net.tfminecraft.vehicleframework.VehicleFramework;

public class InstallationView {
    public InventoryManager inv;
    public InstallationCreator creator = new InstallationCreator();

    public InstallationView(InventoryManager inv) {
        this.inv = inv;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public void installationsView(Inventory inventory, Player player, Faction f, boolean open) {
		if (!EspionageService.canViewExact(player, f)) {
            if (open || inventory == null) inventory = ReportedMenus.open(player, f.getId(), SFGUI.INSTALLATIONS_VIEW, 54, MenuText.title("menu.installation.list-title"));
            ReportedMenus.installations(inventory, player, f, inv);
            if (open) player.openInventory(inventory);
            return;
        }
        if (open) {
            inventory =
                    SimpleFactions.plugin
                            .getServer()
                            .createInventory(
                                    new SFInventoryHolder(f.getId(), SFGUI.INSTALLATIONS_VIEW),
                                    54,
                                    MenuText.title("menu.installation.list-title"));
        }

        InstallationHandler handler = f.getInstallationHandler();
        inventory.setItem(10, creator.createSummary(f));

        List<Installation> installations = new ArrayList<>(handler.getAll());
        installations.sort(
                Comparator.comparing((Installation installation) -> installation.getKind().name())
                        .thenComparing(Installation::getId));

        for (int index = 0; index < installations.size(); index++) {
            int slot = index + 12;
            if (slot >= 39) slot++;
            if (slot > 44) {
                break;
            }
            inventory.setItem(slot, creator.createInstallationIcon(installations.get(index)));
        }
        for (int slot = 12 + installations.size() + (installations.size() >= 27 ? 1 : 0); slot <= 44; slot++) {
            inventory.setItem(slot, new ItemStack(Material.AIR, 1));
        }

        InstallationConstruction pending = handler.getPendingConstruction();
        if (pending != null) {
            inventory.setItem(39, creator.createConstructionIcon(pending, f));
        } else {
            inventory.setItem(39, new ItemStack(Material.AIR, 1));
        }

        inventory.setItem(53, inv.createBackButton(SFGUI.INSTALLATIONS_VIEW));
        if (open) {
            player.openInventory(inventory);
        }
    }

    public void installationDetailView(Player player, Faction f, String installationId) {
        installationDetailView(player, f, installationId, null);
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public void installationDetailView(Player player, Faction f, String installationId, Inventory inventory) {
		if (!EspionageService.canViewExact(player, f)) {
            boolean show = inventory == null;
            if (show) inventory = ReportedMenus.open(player, f.getId(), SFGUI.INSTALLATION_DETAIL_VIEW, 54, MenuText.title("menu.installation.detail-title"));
            ReportedMenus.installationDetail(inventory, player, f, installationId, inv);
            if (show) player.openInventory(inventory);
            return;
        }
        InstallationHandler handler = f.getInstallationHandler();
        InstallationConstruction pending = handler.getPendingConstruction();
        boolean isPending = isPendingConstruction(pending, installationId);
        Installation installation = handler.getById(installationId);
        boolean upgrading = isPendingUpgrade(pending, installationId) && installation != null;

        if (!isPending && installation == null) {
            if (inventory == null) {
                Texts.send(player, "installation.unknown-id", "id", installationId);
            }
            installationsView(null, player, f, true);
            return;
        }

        boolean open = inventory == null;
        if (open) {
            inventory =
                    SimpleFactions.plugin
                            .getServer()
                            .createInventory(
                                    new SFInventoryHolder(f.getId(), SFGUI.INSTALLATION_DETAIL_VIEW, installationId),
                                    54,
                                    MenuText.title("menu.installation.detail-title"));
        }
        inventory.clear();

        boolean leader = Members.is(player, f.getLeader());
        if (isPending) {
            inventory.setItem(
                    49,
                    creator.createConstructionDetailItem(
                            pending, handler.getById(pending.getId())));
        } else {
            inventory.setItem(
                    49,
                    creator.createDetailItem(installation, upgrading ? pending : null));
            // Berthed vehicles stay covert even when installations are public.
            boolean vehicles = EspionageService.canViewCovert(player, f);
            if (!vehicles) inventory.setItem(0, ReportedMenus.berthedVehicles(EspionageService.report(player, f), installation.getId()));
            List<PlayerVehicleRecord> berthed = vehicles
                    ? SimpleFactions.getVehicleRegistry().getByInstallation(f.getId(), installation.getId())
                    : new ArrayList<>();
            berthed.sort(Comparator.comparing(PlayerVehicleRecord::getVehicleTypeId));
            for (int index = 0; index < berthed.size() && index < 42; index++) {
                PlayerVehicleRecord record = berthed.get(index);
                Optional<Location> location =
                        VehicleFramework.getVehicleManager()
                                .getOfflineLocation(record.getVehicleUuid());
                inventory.setItem(
                        berthedVehicleSlot(index),
                        creator.createBerthedVehicleIcon(record, location, leader));
            }
        }

        if (leader) {
            inventory.setItem(
                    11, creator.createDeconstructButton(installationId, isPending));
            if (upgrading) {
                inventory.setItem(
                        13, creator.createCancelUpgradeButton(installation, pending));
            } else if (!isPending
                    && InstallationConfigLoader.getMaximumLevel(installation.getKind())
                            > installation.getLevel()) {
                inventory.setItem(13, creator.createUpgradeButton(installation));
            } else {
                inventory.setItem(13, new ItemStack(Material.AIR, 1));
            }
        } else {
            inventory.setItem(11, new ItemStack(Material.AIR, 1));
            inventory.setItem(13, new ItemStack(Material.AIR, 1));
        }

        inventory.setItem(53, inv.createBackButton(SFGUI.INSTALLATION_DETAIL_VIEW));
        if (open) player.openInventory(inventory);
    }

    static int berthedVehicleSlot(int index) {
        if (index < 0 || index >= 42) {
            return -1;
        }
        return index + (index >= 11 ? 1 : 0) + (index >= 12 ? 1 : 0) + (index >= 13 ? 1 : 0);
    }

    public void click(InventoryClickEvent event, Inventory inventory, Player player) {
        event.setCancelled(true);
        if (!(inventory.getHolder(false) instanceof SFInventoryHolder holder)) {
            return;
        }

        Faction f = FactionManager.getByString(holder.getId());
        if (f == null) {
            return;
        }

        if (holder.getType() == SFGUI.INSTALLATIONS_VIEW) {
            ItemStack item = event.getCurrentItem();
            if (item == null || !item.hasItemMeta()) {
                return;
            }
            ItemMeta meta = item.getItemMeta();
            String queuePayload = meta.getPersistentDataContainer().get(Keys.QUEUE_CANCEL, PersistentDataType.STRING);
            if (queuePayload != null) {
                if (!Members.is(player, f.getLeader())) {
                    return;
                }
                inv.openQueueCancelConfirm(player, f, queuePayload, MenuText.name("menu.installation.cancel-queued"));
                player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
                return;
            }
            if (!meta.getPersistentDataContainer().has(Keys.STRING_KEY, PersistentDataType.STRING)) {
                return;
            }
            String id =
                    meta.getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
            installationDetailView(player, f, id);
            player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
            return;
        }

        if (holder.getType() == SFGUI.INSTALLATION_DETAIL_VIEW) {
            int slot = event.getSlot();
            if (slot == 13) {
                ItemStack upgradeItem = event.getCurrentItem();
                if (upgradeItem == null
                        || !upgradeItem.hasItemMeta()
                        || !Members.is(player, f.getLeader())) {
                    return;
                }
                String id = upgradeItem.getItemMeta()
                        .getPersistentDataContainer()
                        .get(Keys.STRING_KEY, PersistentDataType.STRING);
                if (id == null) {
                    return;
                }
                inv.confirming.put(player, f);
                InstallationConstruction pending = f.getInstallationHandler()
                        .getPendingConstruction();
                String action =
                        pending != null
                                && pending.isUpgrade()
                                && pending.getId().equalsIgnoreCase(id)
                                        ? "installation_cancel_upgrade"
                                        : "installation_upgrade";
                inv.confirmView(player, f, action, id);
                player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
                return;
            }
            if (slot >= 0 && slot <= 44 && slot != 11) {
                handleBerthedVehicleClick(event, inventory, player, f);
                return;
            }
            if (slot != 11 || !Members.is(player, f.getLeader())) {
                return;
            }
            ItemStack item = event.getCurrentItem();
            if (item == null || !item.hasItemMeta()) {
                return;
            }
            ItemMeta meta = item.getItemMeta();
            if (!meta.getPersistentDataContainer().has(Keys.STRING_KEY, PersistentDataType.STRING)) {
                return;
            }
            String id =
                    meta.getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
            inv.confirming.put(player, f);
            inv.installationConfirmFromCommand.put(player, false);
            inv.confirmView(player, f, "installation", id);
            player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
        }
    }

    private void handleBerthedVehicleClick(
            InventoryClickEvent event, Inventory inventory, Player player, Faction faction) {
        if (!Members.is(player, faction.getLeader())) {
            return;
        }
        ItemStack item = event.getCurrentItem();
        if (item == null || !item.hasItemMeta()) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (!meta.getPersistentDataContainer().has(Keys.STRING_KEY, PersistentDataType.STRING)) {
            return;
        }
        String vehicleUuid =
                meta.getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
        ItemStack detailItem = inventory.getItem(49);
        if (detailItem == null || !detailItem.hasItemMeta()) {
            return;
        }
        ItemMeta detailMeta = detailItem.getItemMeta();
        if (!detailMeta.getPersistentDataContainer().has(Keys.STRING_KEY, PersistentDataType.STRING)) {
            return;
        }
        String installationId =
                detailMeta.getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
        Installation installation = faction.getInstallationHandler().getById(installationId);
        if (installation == null) {
            return;
        }

        InstallationVehicleUnberthService service =
                SimpleFactions.getInstance().getInstallationVehicleUnberthService();
        InstallationVehicleUnberthService.UnberthOutcome outcome =
                service.unberth(faction, Members.session(player).map(session -> session.ref()).orElse(null),
                        installation, vehicleUuid);
        InstallationVehicleUnberthService.messageFor(outcome).send(player);
        if (outcome.result() == InstallationVehicleUnberthService.UnberthResult.OK) {
            installationDetailView(player, faction, installationId);
            player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
        }
    }

    static boolean isPendingConstruction(InstallationConstruction pending, String installationId) {
        return pending != null
                && !pending.isUpgrade()
                && pending.getId().equalsIgnoreCase(installationId);
    }

    static boolean isPendingUpgrade(InstallationConstruction pending, String installationId) {
        return pending != null
                && pending.isUpgrade()
                && pending.getId().equalsIgnoreCase(installationId);
    }
}
