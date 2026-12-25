package net.tfminecraft.simplefactions.vehicles.pool;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRecord;

public final class FactionVehiclePoolLore {
    private static final int MAX_LISTED = 10;

    private FactionVehiclePoolLore() {}

    public static List<String> lines(
            List<PlayerVehicleRecord> pool,
            int artillerySlots,
            Set<String> unpaidUuids) {
        List<PlayerVehicleRecord> vehicles = pool == null ? List.of() : pool;
        int slots = Math.max(0, artillerySlots);
        int artillery = 0;
        for (PlayerVehicleRecord record : vehicles) {
            if (FactionVehiclePoolService.isArtillery(record.getVehicleTypeId())) {
                artillery++;
            }
        }

        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.vehicle-pool.artillery", "used", artillery, "max", slots);
        MenuText.add(lore, "menu.vehicle-pool.leader");
        if (vehicles.isEmpty()) {
            MenuText.add(lore, "menu.vehicle-pool.empty");
            return lore;
        }

        int unpaid = 0;
        for (PlayerVehicleRecord record : vehicles) {
            if (unpaidUuids != null && unpaidUuids.contains(record.getVehicleUuid())) {
                unpaid++;
            }
        }
        if (unpaid > 0) {
            MenuText.add(lore, "menu.vehicle-pool.unpaid", "unpaid", unpaid, "vehicles", vehicles.size());
        }

        int listed = 0;
        for (PlayerVehicleRecord record : vehicles) {
            if (listed == MAX_LISTED) {
                break;
            }
            double upkeep = VehiclesConfigLoader.getUpkeep(record.getVehicleTypeId());
            boolean unpaidUpkeep = unpaidUuids != null && unpaidUuids.contains(record.getVehicleUuid());
            MenuText.add(lore, unpaidUpkeep ? "menu.vehicle-pool.entry-unpaid" : "menu.vehicle-pool.entry",
                    "vehicle", VehicleFindMessages.typeName(record.getVehicleTypeId()), "id", shortId(record.getVehicleUuid()),
                    "upkeep", Formatter.formatMoney(upkeep));
            listed++;
        }
        int remaining = vehicles.size() - listed;
        if (remaining > 0) {
            MenuText.add(lore, "menu.vehicle-pool.more", "vehicles", remaining);
        }
        return lore;
    }

    /** Enough of the vehicle id to tell two vehicles of the same type apart. */
    private static String shortId(String vehicleUuid) {
        if (vehicleUuid == null) {
            return "?";
        }
        return vehicleUuid.length() <= 6 ? vehicleUuid : vehicleUuid.substring(0, 6);
    }
}
