package net.tfminecraft.simplefactions.vehicles.berth;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;
import net.tfminecraft.simplefactions.vehicles.berth.FactionVehicleReleaseService.Outcome;
import net.tfminecraft.simplefactions.vehicles.berth.FactionVehicleReleaseService.Status;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleSlotGuard.CanBuildResult;

public final class FactionVehicleReleaseMessages {
    private FactionVehicleReleaseMessages() {}

    public static Reply notLeader() {
        return Reply.of("vehicle.release.not-leader");
    }

    public static Reply takeArmed() {
        return Reply.of("vehicle.release.take-armed");
    }

    public static Reply giveArmed(String playerName) {
        return Reply.of("vehicle.release.give-armed", "player", playerName);
    }

    public static Reply giveUsage() {
        return Reply.of("vehicle.usage.give");
    }

    public static Reply giveSelf() {
        return Reply.of("vehicle.release.give-self");
    }

    public static Reply recipientOffline(String playerName) {
        return Reply.of("vehicle.release.recipient-offline", "player", playerName);
    }

    public static Reply notFactionVehicle() {
        return Reply.of("vehicle.release.not-faction-vehicle");
    }

    public static Reply giveBlocked() {
        return Reply.of("vehicle.release.give-locked");
    }

    public static Reply saveFailed() {
        return Reply.of("vehicle.release.save-failed");
    }

    public static Reply ownershipUnavailable() {
        return Reply.of("vehicle.release.not-assigned");
    }

    public static Reply takenOut() {
        return Reply.of("vehicle.release.taken");
    }

    public static Reply giveSuccessLeader(String playerName) {
        return Reply.of("vehicle.release.gave", "player", playerName);
    }

    public static Reply giveSuccessRecipient(String leaderName) {
        return Reply.of("vehicle.release.received", "player", leaderName);
    }

    public static Reply givePrompt(String leaderName, String vehicleTypeId) {
        String type = vehicleTypeId == null || vehicleTypeId.isBlank() ? "vehicle" : vehicleTypeId;
        return Reply.of("vehicle.release.asks", "player", leaderName, "vehicle", VehicleFindMessages.typeName(type));
    }

    public static Reply giveSent(String playerName) {
        return Reply.of("vehicle.release.sent", "player", playerName);
    }

    public static Reply giveExpired() {
        return Reply.of("vehicle.release.expired");
    }

    public static Reply forTake(Outcome outcome) {
        return forOutcome(outcome, true, null);
    }

    public static Reply forGive(Outcome outcome, String recipientName) {
        return forOutcome(outcome, false, recipientName);
    }

    private static Reply forOutcome(Outcome outcome, boolean self, String recipientName) {
        if (outcome == null) {
            return notFactionVehicle();
        }
        Status status = outcome.status();
        return switch (status) {
            case OK -> self ? takenOut() : giveSuccessLeader(recipientName);
            case NOT_LEADER -> notLeader();
            case NOT_FACTION_VEHICLE -> notFactionVehicle();
            case INSTALLATION_LOCKED -> self
                    ? VehicleInstallationLockService.UNBERTH_BLOCKED
                    : giveBlocked();
            case IN_BATTLE -> FactionCampaignBattleLock.BLOCKED;
            case NO_PERSONAL_ROOM, UNKNOWN_TYPE -> personalRoom(
                    outcome.slotFailure() == null
                            ? (status == Status.UNKNOWN_TYPE
                                    ? CanBuildResult.UNKNOWN_TYPE
                                    : CanBuildResult.TOTAL_LIMIT)
                            : outcome.slotFailure(),
                    outcome.vehicleTypeId(),
                    self ? null : recipientName);
            case OWNERSHIP_UNAVAILABLE -> ownershipUnavailable();
            case SAVE_FAILED -> saveFailed();
        };
    }

    public static Reply personalRoom(CanBuildResult slot, String vehicleTypeId, String otherPlayer) {
        if (otherPlayer == null || otherPlayer.isBlank()) {
            return VehicleConstructionMessages.forResult(slot, vehicleTypeId);
        }
        if (slot == null) {
            return Reply.of("vehicle.limit.no-room-other", "player", otherPlayer);
        }
        return switch (slot) {
            case OK -> null;
            case TRANSPORT_LIMIT -> VehicleConstructionMessages.civilianLimit(otherPlayer);
            case TOTAL_LIMIT -> Reply.of("vehicle.limit.total-other", "player", otherPlayer,
                    "limit", VehiclesConfigLoader.getPersonalSlotLimit());
            case PER_TYPE_LIMIT -> Reply.of("vehicle.limit.of-type-other", "player", otherPlayer,
                    "vehicle", typeName(vehicleTypeId), "limit", VehiclesConfigLoader.getPerPersonLimit(vehicleTypeId));
            case UNKNOWN_TYPE -> VehicleConstructionMessages.UNKNOWN_TYPE;
            case UNAVAILABLE -> VehicleConstructionMessages.UNAVAILABLE;
        };
    }

    private static String typeName(String vehicleTypeId) {
        return vehicleTypeId == null || vehicleTypeId.isBlank() ? "that" : VehicleFindMessages.typeName(vehicleTypeId);
    }
}
