package net.tfminecraft.simplefactions.vehicles.berth;

import net.tfminecraft.simplefactions.vehicles.berth.VehicleSlotGuard.CanBuildResult;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;

public final class VehicleConstructionMessages {
    private VehicleConstructionMessages() {}

    public static final String UNAVAILABLE = "§cVehicle limits cannot be checked right now. Try again later.";

    public static String forResult(CanBuildResult result, String vehicleTypeId) {
        if (result == null) {
            return null;
        }

        return switch (result) {
            case OK -> null;
            case TRANSPORT_LIMIT -> VehiclesConfigLoader.transportFull(null);
            case TOTAL_LIMIT -> totalLimit();
            case PER_TYPE_LIMIT -> perTypeLimit(vehicleTypeId);
            case UNKNOWN_TYPE -> "§cThis vehicle type is not registered for faction upkeep.";
            case UNAVAILABLE -> UNAVAILABLE;
        };
    }

    public static void suggestFindingVehicles(Player player, CanBuildResult result) {
        if (result == CanBuildResult.TRANSPORT_LIMIT || result == CanBuildResult.TOTAL_LIMIT || result == CanBuildResult.PER_TYPE_LIMIT) {
            player.sendMessage(Component.text("Lost a vehicle? Use ")
                    .append(Component.text("/vf findvehicles", TextColor.color(0xC9A24F))
                            .clickEvent(ClickEvent.runCommand("/vf findvehicles")))
                    .append(Component.text(" to locate or permanently delete it from anywhere.")));
        }
    }

    private static String totalLimit() {
        int limit = VehiclesConfigLoader.getPersonalSlotLimit();
        return "§cYou have reached your personal vehicle limit (" + limit + ").";
    }

    private static String perTypeLimit(String vehicleTypeId) {
        String type = vehicleTypeId == null || vehicleTypeId.isEmpty() ? "vehicle" : vehicleTypeId;
        int limit = VehiclesConfigLoader.getPerPersonLimit(vehicleTypeId);
        return "§cYou already have the maximum number of " + type + " vehicles (" + limit + ").";
    }
}
