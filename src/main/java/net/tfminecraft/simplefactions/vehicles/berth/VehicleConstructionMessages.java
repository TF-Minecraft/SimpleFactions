package net.tfminecraft.simplefactions.vehicles.berth;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleSlotGuard.CanBuildResult;
import org.bukkit.entity.Player;
import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;

public final class VehicleConstructionMessages {
    private VehicleConstructionMessages() {}

    public static final Reply UNAVAILABLE = Reply.of("vehicle.limit.unavailable");
    public static final Reply UNKNOWN_TYPE = Reply.of("vehicle.unknown-type");

    public static Reply forResult(CanBuildResult result, String vehicleTypeId) {
        if (result == null) {
            return null;
        }

        return switch (result) {
            case OK -> null;
            case TRANSPORT_LIMIT -> civilianLimit(null);
            case TOTAL_LIMIT -> Reply.of("vehicle.limit.total", "limit", VehiclesConfigLoader.getPersonalSlotLimit());
            case PER_TYPE_LIMIT -> perTypeLimit(vehicleTypeId);
            case UNKNOWN_TYPE -> UNKNOWN_TYPE;
            case UNAVAILABLE -> UNAVAILABLE;
        };
    }

    public static void suggestFindingVehicles(Player player, CanBuildResult result) {
        if (result == CanBuildResult.TRANSPORT_LIMIT || result == CanBuildResult.TOTAL_LIMIT || result == CanBuildResult.PER_TYPE_LIMIT) {
            Texts.send(player, "vehicle.limit.find");
        }
    }

    /** The words come from vehicles.yml; {@code recipient} is null for the player's own limit. */
    static Reply civilianLimit(String recipient) {
        return Reply.of("vehicle.limit.civilian", "text", Texts.name(VehiclesConfigLoader.transportFull(recipient)));
    }

    private static Reply perTypeLimit(String vehicleTypeId) {
        String type = vehicleTypeId == null || vehicleTypeId.isEmpty() ? "vehicle" : vehicleTypeId;
        return Reply.of("vehicle.limit.of-type", "vehicle", VehicleFindMessages.typeName(type),
                "limit", VehiclesConfigLoader.getPerPersonLimit(vehicleTypeId));
    }
}
