package net.tfminecraft.simplefactions.managers.inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.player.PlayerEconomyManager;
import net.tfminecraft.simplefactions.player.income.PlayerCashflow;
import net.tfminecraft.simplefactions.player.income.PlayerLedger;
import net.tfminecraft.simplefactions.vehicles.maintenance.VehicleUpkeepProjection;

public final class PlayerLedgerCreator {

    public ItemStack createLedgerBook(Player player) {
        return createLedgerBook(
            PlayerEconomyManager.get().getLedger(player.getUniqueId()),
            player.getUniqueId());
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createLedgerBook(PlayerLedger ledger, UUID playerUuid) {
        ItemStack item = new ItemStack(Material.WRITABLE_BOOK, 1);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(MenuText.name("menu.ledger.name"));
        meta.setLore(buildLore(ledger, playerUuid));
        item.setItemMeta(meta);
        return item;
    }

    public List<String> buildLore(PlayerLedger ledger) {
        return buildLore(ledger, null);
    }

    public List<String> buildLore(PlayerLedger ledger, UUID playerUuid) {
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.ledger.today-only");
        lore.add(LedgerDayCountdown.loreLine());
        lore.add("");
        MenuText.add(lore, "menu.ledger.income-header");
        MenuText.add(lore, "menu.divider");
        boolean hasIncome = false;
        for (PlayerCashflow cashflow : PlayerCashflow.values()) {
            double value = ledger.getAmount(cashflow);
            if (value <= 0) {
                continue;
            }
            hasIncome = true;
            line(lore, cashflow, "menu.value.good", String.format("+%.2f", value));
        }
        if (!hasIncome) {
            MenuText.add(lore, "menu.ledger.no-income");
        }
        lore.add("");
        MenuText.add(lore, "menu.ledger.expenses-header");
        MenuText.add(lore, "menu.divider");
        boolean hasExpenses = false;
        for (PlayerCashflow cashflow : PlayerCashflow.values()) {
            double value = cashflow == PlayerCashflow.VEHICLE_UPKEEP
                    ? VehicleUpkeepProjection.displayVehicleExpense(ledger, playerUuid)
                    : cashflow == PlayerCashflow.VEHICLE_TAX
                    ? VehicleUpkeepProjection.displayVehicleTax(ledger, playerUuid)
                    : ledger.getAmount(cashflow);
            if (value >= 0) {
                continue;
            }
            hasExpenses = true;
            line(lore, cashflow, "menu.value.bad", String.format("%.2f", value));
        }
        if (!hasExpenses) {
            MenuText.add(lore, "menu.ledger.no-expenses");
        }
        lore.add("");
        double net = VehicleUpkeepProjection.displayNetDaily(ledger, playerUuid);
        MenuText.add(lore, "menu.ledger.net-header");
        MenuText.add(lore, "menu.ledger.total", "total", MenuText.coloured(MenuText.text(net >= 0 ? "menu.value.good" : "menu.value.bad",
                "value", String.format("%+.2f", net) + "d")));
        return lore;
    }

    private static void line(List<String> lore, PlayerCashflow cashflow, String amount, String value) {
        MenuText.add(lore, "menu.ledger.line", "source", MenuText.coloured(cashflow.getDisplay()),
                "amount", MenuText.coloured(MenuText.text(amount, "value", value + "d")));
    }
}
