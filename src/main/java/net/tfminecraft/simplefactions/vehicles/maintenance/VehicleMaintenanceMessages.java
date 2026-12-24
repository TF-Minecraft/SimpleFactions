package net.tfminecraft.simplefactions.vehicles.maintenance;

import java.util.Comparator;
import java.util.List;

import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages;
import net.tfminecraft.simplefactions.vehicles.maintenance.VehicleMaintenancePayService.PaymentSource;
import net.tfminecraft.simplefactions.vehicles.maintenance.VehicleUpkeepProjection.VehicleCost;

public final class VehicleMaintenanceMessages {
    /** The dearest vehicles a shortfall warning names; the others share one line. */
    static final int NAMED_VEHICLES = 3;

    private VehicleMaintenanceMessages() {}

    public static Reply repairBlocked() {
        return Reply.of("vehicle.maintenance.repair-blocked");
    }

    public static Reply payArmed() {
        return payArmed(PaymentSource.POUCH);
    }

    public static Reply payArmed(PaymentSource source) {
        return Reply.of(source == PaymentSource.BANK
                ? "vehicle.maintenance.armed-bank" : "vehicle.maintenance.armed-pouch");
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

    public static Reply paySuccess() {
        return Reply.of("vehicle.maintenance.paid");
    }

    public static Reply notUnpaid() {
        return Reply.of("vehicle.maintenance.not-unpaid");
    }

    public static Reply insufficientPouch() {
        return Reply.of("vehicle.maintenance.pouch-short");
    }

    public static Reply insufficientBank() {
        return Reply.of("vehicle.maintenance.bank-short");
    }

    public static Reply unknownType() {
        return Reply.of("vehicle.unknown");
    }

    public static Reply notLeader() {
        return Reply.of("vehicle.maintenance.not-leader");
    }

    public static Reply payUsage() {
        return Reply.of("vehicle.usage.pay");
    }

    public static Reply vehicleUsage() {
        return Reply.of("vehicle.usage.all");
    }

    public static Reply transferUsage() {
        return Reply.of("vehicle.usage.transfer");
    }
}
