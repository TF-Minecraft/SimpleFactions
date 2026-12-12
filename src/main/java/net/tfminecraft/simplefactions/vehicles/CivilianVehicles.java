package net.tfminecraft.simplefactions.vehicles;

import net.tfminecraft.vehicleframework.vehicles.ActiveVehicle;
import net.tfminecraft.vehicleframework.vehicles.Vehicle;

/** Older optional VehicleFramework versions have no civilian flag. Keep their restrictions. */
public final class CivilianVehicles {
    private CivilianVehicles() {}

    public static boolean isCivilian(Vehicle definition) {
        try {
            return definition != null && definition.isCivilian();
        } catch (NoSuchMethodError unavailable) {
            return false;
        }
    }

    public static boolean isCivilian(ActiveVehicle vehicle) {
        try {
            return vehicle != null && vehicle.isCivilian();
        } catch (NoSuchMethodError unavailable) {
            return false;
        }
    }
}
