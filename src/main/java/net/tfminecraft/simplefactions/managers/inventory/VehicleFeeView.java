package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.identity.Members;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.enums.SFGUI;
import net.tfminecraft.simplefactions.government.Government;
import net.tfminecraft.simplefactions.government.proposal.FeeChange;
import net.tfminecraft.simplefactions.government.proposal.FeeKind;
import net.tfminecraft.simplefactions.government.proposal.Proposal;
import net.tfminecraft.simplefactions.keys.Keys;
import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.managers.holder.SFInventoryHolder;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Bracket;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.handler.VehicleFeeHandler;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages;
import net.tfminecraft.simplefactions.vehicles.fees.VfBuildersCatalog;

/**
 * Fee proposal menus: pick the tax or fee, then all vehicles or a VFBuilders category,
 * then a vehicle in it, then type the new rate in chat.
 */
public class VehicleFeeView {
    private static final String GENERAL = "*";

    private final InventoryManager inv;

    public VehicleFeeView(InventoryManager inv) {
        this.inv = inv;
    }

    /** Whether the faction's vehicle tax law allows any charge to be proposed. */
    public static boolean anyChargeable(Faction f) {
        for (FeeKind kind : FeeKind.values()) {
            if (f.getVehicleFeeHandler().canCharge(kind)) {
                return true;
            }
        }
        return false;
    }

    public void feeProposalView(Player player, Faction f, Inventory i) {
        boolean open = i == null;
        if (open) {
            i = SimpleFactions.plugin.getServer().createInventory(
                    new SFInventoryHolder(f.getId(), SFGUI.FEE_PROPOSAL_VIEW), 9, MenuText.title("menu.vehicle-fee.title"));
        }
        i.clear();
        int x = 0;
        for (FeeKind kind : FeeKind.values()) {
            if (!f.getVehicleFeeHandler().canCharge(kind)) {
                continue;
            }
            i.setItem(x, kindItem(f, kind));
            x++;
        }
        i.setItem(8, inv.createBackButton(SFGUI.FEE_PROPOSAL_VIEW));
        if (open) {
            player.openInventory(i);
        }
    }

    public void feeCategoryView(Player player, Faction f, FeeKind kind, Inventory i) {
        boolean open = i == null;
        if (open) {
            i = SimpleFactions.plugin.getServer().createInventory(
                    new SFInventoryHolder(f.getId(), SFGUI.FEE_CATEGORY_VIEW, kind.name()), 54, MenuText.title("menu.vehicle-fee.category-title"));
        }
        i.clear();
        i.setItem(0, generalItem(player, f, kind));
        int x = 1;
        for (VfBuildersCatalog.Category category : VfBuildersCatalog.categories()) {
            if (x >= 53) {
                break;
            }
            i.setItem(x, categoryItem(f, kind, category));
            x++;
        }
        i.setItem(53, inv.createBackButton(SFGUI.FEE_CATEGORY_VIEW));
        if (open) {
            player.openInventory(i);
        }
    }

    public void feeVehicleView(Player player, Faction f, FeeKind kind, String categoryId, Inventory i) {
        VfBuildersCatalog.Category category = VfBuildersCatalog.category(categoryId);
        if (category == null) {
            feeCategoryView(player, f, kind, null);
            return;
        }
        boolean open = i == null;
        if (open) {
            i = SimpleFactions.plugin.getServer().createInventory(
                    new SFInventoryHolder(f.getId(), SFGUI.FEE_VEHICLE_VIEW, kind.name() + ":" + category.id()),
                    54, MenuText.title("menu.vehicle-fee.vehicle-title"));
        }
        i.clear();
        int x = 0;
        for (VfBuildersCatalog.Entry entry : category.vehicles()) {
            if (x >= 53) {
                break;
            }
            i.setItem(x, vehicleItem(player, f, kind, entry));
            x++;
        }
        i.setItem(53, inv.createBackButton(SFGUI.FEE_VEHICLE_VIEW));
        if (open) {
            player.openInventory(i);
        }
    }

    /** Where the back button of each fee menu leads. */
    public void back(Player player, Faction f, SFInventoryHolder h) {
        switch (h.getType()) {
            case FEE_PROPOSAL_VIEW -> inv.governmentView.proposalView(player, f, null);
            case FEE_CATEGORY_VIEW -> feeProposalView(player, f, null);
            case FEE_VEHICLE_VIEW -> {
                String secondary = h.getSecondaryId();
                FeeKind kind = secondary == null ? null : parseKind(secondary.split(":", 2)[0]);
                if (kind == null) {
                    feeProposalView(player, f, null);
                } else {
                    feeCategoryView(player, f, kind, null);
                }
            }
            default -> {
            }
        }
    }

    public void click(InventoryClickEvent e, Inventory inventory, Player p) {
        e.setCancelled(true);
        if (!(inventory.getHolder(false) instanceof SFInventoryHolder h)) {
            return;
        }
        ItemStack item = e.getCurrentItem();
        if (item == null || item.getItemMeta() == null) {
            return;
        }
        Faction f = FactionManager.getByString(h.getId());
        if (f == null) {
            return;
        }
        String key = item.getItemMeta().getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
        if (key == null) {
            return;
        }
        switch (h.getType()) {
            case FEE_PROPOSAL_VIEW -> {
                FeeKind kind = parseKind(key);
                if (kind != null) {
                    feeCategoryView(p, f, kind, null);
                    p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
                }
            }
            case FEE_CATEGORY_VIEW -> {
                String secondary = h.getSecondaryId();
                FeeKind kind = secondary == null ? null : parseKind(secondary.split(":", 2)[0]);
                if (kind == null) {
                    return;
                }
                if (GENERAL.equals(key)) {
                    startInput(p, f, kind, null);
                } else {
                    feeVehicleView(p, f, kind, key, null);
                    p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
                }
            }
            case FEE_VEHICLE_VIEW -> {
                String secondary = h.getSecondaryId();
                FeeKind kind = secondary == null ? null : parseKind(secondary.split(":", 2)[0]);
                if (kind != null) {
                    startInput(p, f, kind, key);
                }
            }
            default -> {
            }
        }
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    private void startInput(Player p, Faction f, FeeKind kind, String vehicleTypeId) {
        if (!canPropose(p, f, kind, vehicleTypeId)) {
            p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            Texts.send(p, "menu.vehicle-fee.cannot-propose");
            return;
        }
        inv.setChangingFee(f, p, kind, vehicleTypeId);
        String target = vehicleTypeId == null ? MenuText.word("menu.vehicle-fee.every-vehicle") : VehicleFindMessages.typeName(vehicleTypeId);
        Texts.title(p, Texts.part("menu.vehicle-fee.ask-title", "fee", kind.getDisplayName()),
                Texts.part("menu.vehicle-fee.ask-subtitle", "vehicles", target), 20, 40, 20);
        Texts.send(p, kind.isPercent() ? "menu.vehicle-fee.ask-percentage" : "menu.vehicle-fee.ask-multiple", "fee", kind.getDisplayName(),
                "vehicles", target, "range", rangeText(f.getVehicleFeeHandler(), kind));
        p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        p.closeInventory();
    }

    private static boolean canPropose(Player p, Faction f, FeeKind kind, String vehicleTypeId) {
        Government gov = f.getGovernment();
        Proposal proposal = new Proposal(Members.key(p), gov);
        proposal.setFeeProposal(new FeeChange(kind, vehicleTypeId, 0.0));
        return gov.canProposeOrStartMovement(p) && gov.canBeProposed(proposal);
    }

    // Items

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    private ItemStack kindItem(Faction f, FeeKind kind) {
        VehicleFeeHandler handler = f.getVehicleFeeHandler();
        Material material = switch (kind) {
            case VEHICLE_TAX -> Material.GOLD_INGOT;
            case REGISTRATION_FEE -> Material.WRITABLE_BOOK;
            case TRANSFER_FEE -> Material.PAPER;
        };
        ItemStack item = new ItemStack(material);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.vehicle-fee.name", "fee", kind.getDisplayName()));
        List<String> lore = new ArrayList<>(MenuText.lines(switch (kind) {
            case VEHICLE_TAX -> "menu.vehicle-fee.vehicle-tax-lore";
            case REGISTRATION_FEE -> "menu.vehicle-fee.registration-fee-lore";
            case TRANSFER_FEE -> "menu.vehicle-fee.transfer-fee-lore";
        }));
        MenuText.add(lore, "menu.vehicle-fee.who-pays");
        lore.add("");
        MenuText.add(lore, "menu.vehicle-fee.general-rate", "rate", kind.formatRate(handler.getRate(kind)));
        MenuText.add(lore, "menu.vehicle-fee.allowed", "range", rangeText(handler, kind));
        int own = handler.getTypeRates(kind).size();
        if (own > 0) {
            MenuText.add(lore, "menu.vehicle-fee.own-rates", "vehicles", own);
        }
        MenuText.click(lore, "menu.click.choose-vehicles");
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, kind.name());
        item.setItemMeta(m);
        return item;
    }


    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    private ItemStack generalItem(Player p, Faction f, FeeKind kind) {
        VehicleFeeHandler handler = f.getVehicleFeeHandler();
        ItemStack item = new ItemStack(Material.GOLD_BLOCK);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.vehicle-fee.all-vehicles"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.vehicle-fee.general-rate", "rate", kind.formatRate(handler.getRate(kind)));
        MenuText.add(lore, "menu.vehicle-fee.allowed", "range", rangeText(handler, kind));
        MenuText.add(lore, "menu.vehicle-fee.all-vehicles-lore");
        addProposeLine(lore, p, f, kind, null);
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, GENERAL);
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    private ItemStack categoryItem(Faction f, FeeKind kind, VfBuildersCatalog.Category category) {
        ItemStack item = category.icon() != null ? category.icon() : new ItemStack(Material.CHEST);
        ItemMeta m = item.getItemMeta();
        if (!m.hasDisplayName()) {
            m.setDisplayName(MenuText.name("menu.vehicle.name", "vehicle", Formatter.formatName(category.id())));
        }
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.vehicle-fee.vehicles", "vehicles", category.vehicles().size());
        int own = 0;
        for (VfBuildersCatalog.Entry entry : category.vehicles()) {
            if (f.getVehicleFeeHandler().hasTypeRate(kind, entry.vehicleTypeId())) {
                own++;
            }
        }
        if (own > 0) {
            MenuText.add(lore, "menu.vehicle-fee.category-own-rates", "vehicles", own);
        }
        MenuText.click(lore, "menu.click.view-vehicles");
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, category.id());
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    private ItemStack vehicleItem(Player p, Faction f, FeeKind kind, VfBuildersCatalog.Entry entry) {
        VehicleFeeHandler handler = f.getVehicleFeeHandler();
        String typeId = entry.vehicleTypeId();
        ItemStack item = entry.icon() != null ? entry.icon() : new ItemStack(Material.MINECART);
        ItemMeta m = item.getItemMeta();
        if (!m.hasDisplayName()) {
            m.setDisplayName(MenuText.name("menu.vehicle.name", "vehicle", Formatter.formatName(typeId)));
        }
        double upkeep = VehiclesConfigLoader.getUpkeep(typeId);
        double rate = handler.getRate(kind, typeId);
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.vehicle-fee.upkeep", "upkeep", Formatter.formatMoney(upkeep));
        if (handler.hasTypeRate(kind, typeId)) {
            MenuText.add(lore, "menu.vehicle-fee.own-rate", "rate", kind.formatRate(rate));
            MenuText.add(lore, "menu.proposal.general-rate", "rate", kind.formatRate(handler.getRate(kind)));
        } else {
            MenuText.add(lore, "menu.vehicle-fee.rate-general", "rate", kind.formatRate(rate));
        }
        MenuText.add(lore, kind.isPercent() ? "menu.vehicle-fee.charge-daily" : "menu.vehicle-fee.charge", "amount",
                Formatter.formatMoney(kind.amount(handler.getChargedRate(kind, typeId), upkeep)));
        addProposeLine(lore, p, f, kind, typeId);
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, typeId);
        item.setItemMeta(m);
        return item;
    }

    private static void addProposeLine(List<String> lore, Player p, Faction f, FeeKind kind, String vehicleTypeId) {
        if (canPropose(p, f, kind, vehicleTypeId)) MenuText.click(lore, "menu.click.propose-change");
        else MenuText.add(lore, "menu.government.target-taken");
    }

    private static String rangeText(VehicleFeeHandler handler, FeeKind kind) {
        Bracket bracket = handler.getBracket(kind);
        if (bracket == null) {
            return MenuText.word("menu.vehicle-fee.no-range");
        }
        return MenuText.word("menu.vehicle-fee.range", "from", kind.formatRate(handler.getMin(kind)), "to", kind.formatRate(handler.getMax(kind)));
    }

    private static FeeKind parseKind(String name) {
        try {
            return FeeKind.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
