package net.tfminecraft.simplefactions.vehicles.maintenance;

import java.util.Comparator;
import java.util.List;

import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages;
import net.tfminecraft.simplefactions.vehicles.maintenance.VehicleMaintenancePayService.PaymentSource;
import net.tfminecraft.simplefactions.vehicles.maintenance.VehicleUpkeepProjection.VehicleCost;

public final class VehicleMaintenanceMessages {
    /** The dearest vehicles a shortfall warning names; the others share one line. */
    static final int NAMED_VEHICLES = 3;

    private VehicleMaintenanceMessages() {}

    public static String repairBlocked() {
        return "§cMaintenance unpaid. Use /faction vehicle maintenance pay bank, then right-click the vehicle to pay from your bank.";
    }

    public static String payArmed() {
        return payArmed(PaymentSource.POUCH);
    }

    public static String payArmed(PaymentSource source) {
        return "§aRight-click the vehicle to pay one day of maintenance from your "
                + (source == PaymentSource.BANK ? "bank" : "pouch") + "."
                + " §7(The amount is the vehicle's daily upkeep.)";
    }

    /** Which vehicles cost what a day, and how much the bank lacks for them. The lines add up to {@code total}. */
    static void sendBankShortfall(Player player, List<VehicleCost> costs, double total, double balance,
            int secondsUntilCharge) {
        // Round up so the final partial minute does not read as already due.
        int minutes = (secondsUntilCharge + 59) / 60;
        Texts.send(player, "vehicle.upkeep.short",
                "total", Formatter.formatMoney(total),
                "bank", Formatter.formatMoney(balance),
                "shortfall", Formatter.formatMoney(total - balance),
                "time", minutes / 60 + "h " + minutes % 60 + "m");
        List<VehicleCost> dearest = costs.stream()
                .sorted(Comparator.comparingDouble(VehicleCost::total).reversed()).toList();
        // "1 more" would take the same line as naming it.
        int named = dearest.size() <= NAMED_VEHICLES + 1 ? dearest.size() : NAMED_VEHICLES;
        double rest = total;
        for (VehicleCost cost : dearest.subList(0, named)) {
            rest -= cost.total();
            Texts.send(player, cost.tax() > 0.0 ? "vehicle.upkeep.short-taxed" : "vehicle.upkeep.short-vehicle",
                    "vehicle", Texts.name(VehicleFindMessages.vehicleName(cost.vehicle(), cost.typeId())),
                    "cost", Formatter.formatMoney(cost.total()),
                    "tax", Formatter.formatMoney(cost.tax()));
        }
        if (named < dearest.size()) {
            Texts.send(player, "vehicle.upkeep.short-more",
                    "count", dearest.size() - named, "cost", Formatter.formatMoney(rest));
        }
        Texts.send(player, "vehicle.upkeep.short-find");
    }

    public static String paySuccess() {
        return "§aPaid vehicle maintenance.";
    }

    public static String notUnpaid() {
        return "§cThis vehicle has no unpaid maintenance.";
    }

    public static String insufficientPouch() {
        return "§cInsufficient pouch balance to pay vehicle maintenance.";
    }

    public static String insufficientBank() {
        return "§cInsufficient bank balance to pay vehicle maintenance.";
    }

    public static String unknownType() {
        return "§cThis vehicle is not registered for faction upkeep.";
    }

    public static String notLeader() {
        return "§cOnly faction leaders can pay from their pouch. Use /faction vehicle maintenance pay bank to pay from your own bank.";
    }

    public static String payUsage() {
        return "§cUsage: §e/faction vehicle maintenance pay bank§c, then right-click the vehicle."
                + " §7No amount needed; it pays one day of the vehicle's upkeep.";
    }

    public static String vehicleUsage() {
        return "§cUsage: §e/faction vehicle transfer <installation id|pool>§7, §e/faction vehicle take§7, "
                + "§e/faction vehicle give <player>§7, §e/faction vehicle handover <player>§7, "
                + "§e/faction vehicle maintenance pay bank§7, "
                + "or §e/faction vehicle disable §7(stops right-click mode)";
    }

    public static String transferUsage() {
        return "§cUsage: §e/faction vehicle transfer <installation id|pool>";
    }
}
