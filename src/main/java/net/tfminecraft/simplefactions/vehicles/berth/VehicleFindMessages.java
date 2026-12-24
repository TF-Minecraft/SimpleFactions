package net.tfminecraft.simplefactions.vehicles.berth;

import java.util.List;
import java.util.Optional;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRecord;
import net.tfminecraft.simplefactions.vehicles.registry.OwnershipMode;
import net.tfminecraft.simplefactions.vehicles.registry.VehicleOwnershipQueries;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.installation.handler.InstallationHandler;
import net.tfminecraft.vehicleframework.data.StoredVehicleMeta;
import net.tfminecraft.vehicleframework.VehicleFramework;
import net.tfminecraft.vehicleframework.vehicles.ActiveVehicle;

public final class VehicleFindMessages {
    private VehicleFindMessages() {}

    public static Reply notLeader() {
        return Reply.of("vehicle.find.not-leader");
    }

    public static Reply usage() {
        return Reply.of("vehicle.usage.find");
    }

    public static Reply unknownInstallation() {
        return VehicleTransferMessages.unknownInstallation();
    }

    public static Reply vehicleLine(String displayName, Optional<Location> location) {
        return Reply.of("vehicle.find.line", "vehicle", Texts.name(displayName), "location", location(location));
    }

    /** Where a vehicle is, as a part of a chat line. */
    public static Reply location(Optional<Location> location) {
        if (location == null || location.isEmpty() || location.get().getWorld() == null) {
            return Reply.of("vehicle.find.stored");
        }
        Location loc = location.get();
        return Reply.of("vehicle.find.at", "world", loc.getWorld().getName(),
                "x", String.format("%.0f", loc.getX()),
                "y", String.format("%.0f", loc.getY()),
                "z", String.format("%.0f", loc.getZ()));
    }

    /** The same for the lore of the berthed vehicles menu. */
    public static String formatLocation(Optional<Location> location) {
        if (location == null || location.isEmpty()) {
            return "§7location unknown (stored)";
        }
        Location loc = location.get();
        if (loc.getWorld() == null) {
            return "§7location unknown (stored)";
        }
        return String.format(
                "§f%s %.0f, %.0f, %.0f",
                loc.getWorld().getName(),
                loc.getX(),
                loc.getY(),
                loc.getZ());
    }

    public static Installation resolveInstallation(InstallationHandler handler, String query) {
        if (handler == null || query == null || query.isBlank()) {
            return null;
        }
        Installation byId = handler.getById(query);
        if (byId != null) {
            return byId;
        }
        for (Installation installation : handler.getAll()) {
            if (installation.getName().equalsIgnoreCase(query)) {
                return installation;
            }
        }
        return null;
    }

    public static String resolveVehicleName(String vehicleUuid) {
        ActiveVehicle live = VehicleFramework.getVehicleManager().get(vehicleUuid);
        if (live != null) {
            return live.getName();
        }
        Optional<StoredVehicleMeta> stored =
                VehicleFramework.getVehicleManager().readStoredVehicle(vehicleUuid);
        if (stored.isPresent()) {
            String name = stored.get().getName();
            if (name != null && !name.isBlank()) {
                return name;
            }
            return stored.get().getTypeId();
        }
        return vehicleUuid;
    }

    /** The vehicle's name, or its type in words when VehicleFramework cannot tell. */
    public static String vehicleName(String vehicleUuid, String typeId) {
        try {
            String name = resolveVehicleName(vehicleUuid);
            if (name != null && !name.isBlank() && !name.equals(vehicleUuid) && !name.equals(typeId)) return name;
        } catch (RuntimeException | LinkageError unavailable) {
            // The type says enough.
        }
        return typeName(typeId);
    }

    /** A vehicle type or category from vehicles.yml in words; null stays null. */
    public static String typeName(String id) {
        return id == null ? null : id.replace('_', ' ');
    }

    public static void sendPersonalVehicles(Player player) {
        var character = VehicleOwnershipQueries.characterId(player);
        var records = SimpleFactions.getVehicleRegistry().getAll().stream()
                .filter(record -> record.getMode() == OwnershipMode.PERSONAL)
                .filter(record -> record.getPlayerUuid() != null && record.getPlayerUuid().equals(character))
                .toList();
        Texts.send(player, "vehicle.find.header-personal");
        sendVehicles(player, records, Reply.of("vehicle.find.none-personal"));
    }

    public static void sendPoolVehicles(Player player, String factionId) {
        Texts.send(player, "vehicle.find.header-pool");
        sendVehicles(player, SimpleFactions.getVehicleRegistry().getPoolVehicles(factionId),
                Reply.of("vehicle.find.none-pool"));
    }

    private static void sendVehicles(Player player, List<PlayerVehicleRecord> records, Reply emptyMessage) {
        if (records.isEmpty()) {
            emptyMessage.send(player);
            return;
        }
        for (var record : records) {
            String name = resolveVehicleName(record.getVehicleUuid());
            Optional<Location> location =
                    VehicleFramework.getVehicleManager().getOfflineLocation(record.getVehicleUuid());
            vehicleLine(name, location).send(player);
        }
    }

    public static void sendInstallationVehicles(Player player, Installation installation) {
        var name = Texts.name(installation.getName());
        Texts.send(player, "vehicle.find.header-installation", "installation", name);
        var records =
                net.tfminecraft.simplefactions.SimpleFactions.getVehicleRegistry()
                        .getByInstallation(
                                net.tfminecraft.simplefactions.installation.InstallationOwners.ownerIdOf(installation),
                                installation.getId());
        sendVehicles(player, records, Reply.of("vehicle.find.none-installation", "installation", name));
    }
}
