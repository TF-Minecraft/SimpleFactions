package net.tfminecraft.simplefactions.vehicles.handover;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.vehicles.berth.FactionVehicleReleaseMessages;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleConstructionMessages;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages;
import net.tfminecraft.simplefactions.vehicles.handover.VehicleHandoverService.Outcome;

public final class VehicleHandoverMessages {
    public static final Reply NEED_CHARACTERS = Reply.of("vehicle.handover.need-characters");
    private VehicleHandoverMessages() {}

    public static Reply usage() {
        return Reply.of("vehicle.usage.handover");
    }

    public static Reply self() {
        return Reply.of("vehicle.handover.self");
    }

    public static Reply recipientOffline(String playerName) {
        return FactionVehicleReleaseMessages.recipientOffline(playerName);
    }

    public static Reply armed(String playerName) {
        return Reply.of("vehicle.handover.armed", "player", playerName);
    }

    public static Reply prompt(String ownerName, String vehicleTypeId) {
        return Reply.of("vehicle.handover.asks", "player", ownerName,
                "vehicle", VehicleFindMessages.typeName(vehicleTypeId));
    }

    public static Reply sent(String recipientName) {
        return Reply.of("vehicle.handover.sent", "player", recipientName);
    }

    public static Reply expired() {
        return Reply.of("vehicle.handover.expired");
    }

    public static Reply successOwner(String recipientName) {
        return Reply.of("vehicle.handover.done", "player", recipientName);
    }

    public static Reply successRecipient(String ownerName) {
        return Reply.of("vehicle.handover.received", "player", ownerName);
    }

    public static Reply ownershipUnavailable() {
        return Reply.of("vehicle.handover.not-assigned");
    }

    public static Reply feeChanged() {
        return Reply.of("vehicle.handover.fee-changed");
    }

    public static Reply forOutcome(Outcome outcome, String recipientName) {
        if (outcome == null) {
            return null;
        }
        return switch (outcome.status()) {
            case OK -> null;
            case NOT_OWNER -> Reply.of("vehicle.handover.not-owner");
            case IN_BATTLE -> Reply.of("vehicle.handover.in-battle");
            case UNKNOWN_TYPE -> VehicleConstructionMessages.UNKNOWN_TYPE;
            case NO_ROOM -> outcome.slotFailure() == null
                    ? Reply.of("vehicle.limit.this-vehicle-other", "player", recipientName)
                    : FactionVehicleReleaseMessages.personalRoom(
                            outcome.slotFailure(), outcome.vehicleTypeId(), recipientName);
        };
    }
}
