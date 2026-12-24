package net.tfminecraft.simplefactions.vehicles.fees;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.vehicles.fees.VehicleFeeService.Quote;

public final class VehicleFeeMessages {
    private VehicleFeeMessages() {}

    /** The amount, the rate it comes from and the faction that gets it. */
    private static Reply ask(String key, Quote quote, String name, String value) {
        return Reply.of(key, name, value, "amount", Formatter.formatMoney(quote.amount()),
                "rate", quote.kind().formatRate(quote.rate()), "faction", Texts.name(quote.faction().getName()));
    }

    private static Reply amount(String key, double amount) {
        return Reply.of(key, "amount", Formatter.formatMoney(amount));
    }

    public static Reply registrationConfirm(Quote quote, String vehicleTypeId) {
        return ask("vehicle.fee.registration-ask", quote, "vehicle", VehicleFindMessages.typeName(vehicleTypeId));
    }

    public static Reply registrationPaid(Quote quote) {
        return amount("vehicle.fee.registration-paid", quote.amount());
    }

    public static Reply registrationUnaffordable(Quote quote) {
        return amount("vehicle.fee.registration-too-dear", quote.amount());
    }

    public static Reply registrationRefunded(double amount) {
        return amount("vehicle.fee.registration-refunded", amount);
    }

    public static Reply registrationRefundShort(double amount) {
        return amount("vehicle.fee.registration-refund-short", amount);
    }

    public static Reply claimConfirm(Quote quote, String lastOwner) {
        return ask("vehicle.fee.claim-ask", quote, "player", lastOwner);
    }

    public static Reply claimUnaffordable(Quote quote) {
        return amount("vehicle.fee.transfer-too-dear", quote.amount());
    }

    public static Reply claimPaid(Quote quote) {
        return amount("vehicle.fee.transfer-paid", quote.amount());
    }

    public static Reply claimRefunded() {
        return Reply.of("vehicle.fee.claim-refunded");
    }

    public static Reply claimRefundedPart(double amount) {
        return amount("vehicle.fee.claim-refunded-part", amount);
    }

    public static Reply claimRefundShort(double amount) {
        return amount("vehicle.fee.claim-refund-short", amount);
    }

    public static Reply handoverConfirm(Quote quote, String recipient) {
        return ask("vehicle.fee.handover-ask", quote, "player", recipient);
    }

    public static Reply handoverUnaffordable(Quote quote) {
        return amount("vehicle.fee.transfer-too-dear", quote.amount());
    }

    public static Reply handoverPaid(Quote quote) {
        return amount("vehicle.fee.transfer-paid", quote.amount());
    }
}
