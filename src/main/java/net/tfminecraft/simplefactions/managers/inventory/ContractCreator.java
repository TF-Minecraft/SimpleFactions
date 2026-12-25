package net.tfminecraft.simplefactions.managers.inventory;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.keys.Keys;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompany;
import net.tfminecraft.simplefactions.mercenary.contract.ContractBook;
import net.tfminecraft.simplefactions.mercenary.contract.ContractStatus;
import net.tfminecraft.simplefactions.mercenary.contract.MercenaryContract;
import net.tfminecraft.simplefactions.mercenary.contract.SlotReservations;
import net.tfminecraft.tlibs.utils.TimeFormatter;

public class ContractCreator {
    /** Stated on every contract item, because reading it as either/or is ruinous. */

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createContractsButton(MercenaryCompany company) {
        ItemStack item = new ItemStack(Material.PAPER, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.contract.list-name"));
        meta.setLore(buildContractsButtonLore(company));
        item.setItemMeta(meta);
        return item;
    }

    public List<String> buildContractsButtonLore(MercenaryCompany company) {
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.contract.active", "contracts", company.getContractHandler().getActive().size());
        MenuText.add(lore, "menu.contract.offered", "contracts", company.getContractHandler().getOffered().size());
        long now = System.currentTimeMillis();
        MenuText.add(lore, "menu.contract.free-today-of", "slots", SlotReservations.remaining(company, now, now + 86400000L),
                "max", company.getSlots());
        lore.add(" ");
        MenuText.add(lore, "menu.contract.list-lore");
        return lore;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createContractItem(MercenaryContract contract) {
        ItemStack item = new ItemStack(material(contract.getStatus()), 1);
        ItemMeta meta = item.getItemMeta();
        Faction hirer = contract.getHirer();
        meta.setDisplayName(hirer != null ? MenuText.name("menu.contract.name", "faction", Texts.name(hirer.getName()))
                : MenuText.name("menu.contract.name-unknown"));
        meta.setLore(buildContractLore(contract));
        meta.getPersistentDataContainer()
                .set(Keys.CONTRACT_ID, PersistentDataType.STRING, contract.getId());
        item.setItemMeta(meta);
        return item;
    }

    public List<String> buildContractLore(MercenaryContract contract) {
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.contract.status", "status", label(contract.getStatus()));
        MenuText.add(lore, "menu.contract.slots", "slots", contract.getSlots());
        MenuText.add(lore, "menu.contract.per-day", "price", Formatter.formatMoney(contract.getDailyPrice()));
        MenuText.add(lore, "menu.contract.per-battle", "price", Formatter.formatMoney(contract.getBattlePrice()));
        MenuText.add(lore, "menu.contract.both-prices");
        lore.add(" ");
        MenuText.add(lore, "menu.contract.duration", "days", contract.getDurationDays());
        if (contract.isOffered()) {
            MenuText.add(lore, "menu.contract.lapses-in", "time", TimeFormatter.formatTime(
                    (int) Math.max(0, (contract.getOfferExpiry() - System.currentTimeMillis()) / 1000)));
        } else if (contract.isActive()) {
            MenuText.add(lore, "menu.contract.days-left", "days", Math.max(0, contract.getDaysRemaining()));
            MenuText.add(lore, "menu.contract.days-served", "days", contract.getDaysServed());
            Integer pending = contract.getPendingSlots(System.currentTimeMillis());
            if (pending != null) {
                MenuText.add(lore, "menu.contract.change-waiting", "slots", pending);
            }
        }
        return lore;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createDetailItem(MercenaryContract contract) {
        ItemStack item = new ItemStack(Material.WRITTEN_BOOK, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.contract.kind-name", "contract", contract.getKind().getDisplay()));
        meta.setLore(buildDetailLore(contract));
        item.setItemMeta(meta);
        return item;
    }

    public List<String> buildDetailLore(MercenaryContract contract) {
        List<String> lore = new ArrayList<>();
        Faction hirer = contract.getHirer();
        if (hirer != null) MenuText.add(lore, "menu.contract.hirer", "faction", Texts.name(hirer.getName()));
        else MenuText.add(lore, "menu.contract.hirer-unknown");
        MenuText.add(lore, "menu.company.of", "company", Texts.name(contract.getCompany().getName()));
        MenuText.add(lore, "menu.contract.status", "status", label(contract.getStatus()));
        lore.add(" ");
        MenuText.add(lore, "menu.contract.slots-hired", "slots", contract.getSlots());
        MenuText.add(lore, "menu.contract.per-slot-day", "price", Formatter.formatMoney(contract.getPricePerSlotPerDay()));
        MenuText.add(lore, "menu.contract.per-slot-battle", "price", Formatter.formatMoney(contract.getPricePerSlotPerBattle()));
        MenuText.add(lore, "menu.contract.both-prices");
        lore.add(" ");
        MenuText.add(lore, "menu.contract.absence-refund", "amount", Formatter.formatMoney(contract.getAbsenceRefundPerSlotPerBattle()));
        MenuText.add(lore, "menu.contract.breach-refund", "amount", Formatter.formatMoney(contract.getBreachRefund()));
        MenuText.add(lore, "menu.contract.owed", "amount", Formatter.formatMoney(contract.getServedDaysOwed()));
        lore.add(" ");
        MenuText.add(lore, "menu.contract.signed-at", "reputation", contract.getReputationAtSigning());
        MenuText.add(lore, "menu.contract.opened", "date", Cache.getFantasyDate(contract.getIssueDate()));
        MenuText.add(lore, "menu.contract.ends", "date", Cache.getFantasyDate(contract.getDueDate()));
        Integer pending = contract.getPendingSlots(System.currentTimeMillis());
        if (pending != null) {
            lore.add(" ");
            MenuText.add(lore, "menu.contract.change-waiting-from", "old", contract.getSlots(), "new", pending);
            MenuText.add(lore, "menu.contract.per-day-accepted", "price", Formatter.formatMoney(contract.getPricePerSlotPerDay() * pending));
            MenuText.add(lore, "menu.contract.per-battle-accepted", "price", Formatter.formatMoney(contract.getPricePerSlotPerBattle() * pending));
            MenuText.add(lore, "menu.contract.lapses-in", "time", TimeFormatter.formatTime(
                    (int) Math.max(0, (contract.getPendingExpiry() - System.currentTimeMillis()) / 1000)));
        }
        lore.add(" ");
        MenuText.add(lore, "menu.contract.all-wars");
        return lore;
    }

    /** The offer's two answers, shown only to the hiring faction's government. */
    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createAcceptButton(MercenaryContract contract) {
        ItemStack item = new ItemStack(Material.LIME_DYE, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.contract.accept"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.contract.cost-per-day", "price", Formatter.formatMoney(contract.getDailyPrice()));
        MenuText.add(lore, "menu.contract.cost-per-battle", "price", Formatter.formatMoney(contract.getBattlePrice()));
        lore.add(" ");
        MenuText.add(lore, "menu.contract.who-accepts");
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createDeclineButton() {
        ItemStack item = new ItemStack(Material.GRAY_DYE, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.contract.decline"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.contract.decline-lore");
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    /** Shown to the company leader on an active contract with no change waiting. */
    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createChangeSlotsButton() {
        ItemStack item = new ItemStack(Material.LIME_DYE, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.contract.change-slots"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.contract.change-slots-lore");
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createWithdrawSlotsButton() {
        ItemStack item = new ItemStack(Material.ORANGE_DYE, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.contract.withdraw-slots"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.contract.slots-stay");
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    /** Shown to the hiring government while a slot change is waiting. */
    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createAcceptSlotsButton(MercenaryContract contract) {
        Integer pending = contract.getPendingSlots(System.currentTimeMillis());
        int slots = pending == null ? contract.getSlots() : pending;
        ItemStack item = new ItemStack(Material.LIME_DYE, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.contract.accept-slots"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.contract.slots-from", "old", contract.getSlots(), "new", slots);
        MenuText.add(lore, "menu.contract.per-day", "price", Formatter.formatMoney(contract.getPricePerSlotPerDay() * slots));
        MenuText.add(lore, "menu.contract.per-battle", "price", Formatter.formatMoney(contract.getPricePerSlotPerBattle() * slots));
        MenuText.add(lore, "menu.contract.both-prices");
        lore.add(" ");
        MenuText.add(lore, "menu.contract.who-accepts");
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createDeclineSlotsButton() {
        ItemStack item = new ItemStack(Material.GRAY_DYE, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.contract.decline-slots"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.contract.slots-stay");
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createDraftButton(MercenaryCompany company) {
        ItemStack item = new ItemStack(Material.WRITABLE_BOOK, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.contract.draft"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.contract.draft-lore", "minimums", ContractBook.minimumsSummary());
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    public static String label(ContractStatus status) {
        return MenuText.word(switch (status) {
            case OFFERED -> "menu.contract.state.offered";
            case ACTIVE -> "menu.contract.state.active";
            case COMPLETED -> "menu.contract.state.completed";
            case BREACHED -> "menu.contract.state.breached";
            case TERMINATED -> "menu.contract.state.terminated";
        });
    }

    private static Material material(ContractStatus status) {
        return switch (status) {
            case OFFERED -> Material.WRITABLE_BOOK;
            case ACTIVE -> Material.WRITTEN_BOOK;
            case COMPLETED -> Material.BOOK;
            case BREACHED -> Material.SHIELD;
            case TERMINATED -> Material.PAPER;
        };
    }
}
