package net.tfminecraft.simplefactions.vehicles.owners;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.tfminecraft.vehicleframework.api.VehicleOwners;
import net.tfminecraft.simplefactions.vehicles.fees.VehiclePayments;

import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.ServicesManager;

import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRegistry;
import net.tfminecraft.vehicleframework.api.QuarantinedVehicle;
import net.tfminecraft.vehicleframework.api.VehicleAccessGroups;
import net.tfminecraft.vehicleframework.api.VehicleOwnershipAuthority;
import net.tfminecraft.vehicleframework.api.VehicleQuarantineSource;

/** The VehicleFramework services SimpleFactions provides; only loaded once the API probe passed. */
public final class VehicleOwnershipServices {
    static final String GROUP_ACCESS_API = "net.tfminecraft.vehicleframework.api.VehicleAccessGroups";

    private VehicleOwnershipServices() {}

    /** Lists held-back vehicles for {@code /vf admin quarantine}, even when the vehicle stage stopped early. */
    public static void registerQuarantine(ServicesManager services, Plugin plugin, VehicleQuarantine quarantine) {
        services.register(VehicleQuarantineSource.class, () -> quarantined(quarantine), plugin, ServicePriority.Normal);
    }

    /** Registered last in the vehicle stage; VehicleFramework refuses non-staff changes until then. */
    public static void registerAuthority(ServicesManager services, Plugin plugin, BooleanSupplier ready,
            PlayerVehicleRegistry registry, Consumer<String> cleanup) {
        services.register(VehicleOwnershipAuthority.class, new Authority(ready, registry, cleanup),
                plugin, ServicePriority.Normal);
    }

    // Also compiles against the pinned VF API predating the two default deletion methods.
    record Authority(BooleanSupplier available, PlayerVehicleRegistry registry, Consumer<String> cleanup)
            implements VehicleOwnershipAuthority {
        @Override public boolean ready() {
            return available.getAsBoolean();
        }

        public boolean mayDelete(String uuid, String owner, UUID account) {
            if (!ready() || VehicleQuarantine.held(uuid)) return false;
            var payments = VehiclePayments.current();
            if (payments == null || !payments.ready() || payments.blockedVehicle(uuid)) return false;
            return personal(uuid, owner, account);
        }

        boolean personal(String uuid, String owner, UUID account) {
            if (registry.isFactionOwned(uuid)) return false;
            var row = registry.getByVehicleUuid(uuid);
            if (row.isEmpty()) return true;
            var record = row.get();
            return VehicleOwners.characterId(owner).filter(id -> id.equals(record.getPlayerUuid())).isPresent()
                    && (record.getAccountUuid() == null || record.getAccountUuid().equals(account));
        }

        public boolean mayDismantle(String uuid, String owner, UUID account, String type) {
            var row = registry.getByVehicleUuid(uuid).orElse(null);
            return row != null && row.getMode() == net.tfminecraft.simplefactions.vehicles.registry.OwnershipMode.PERSONAL
                    && type.equalsIgnoreCase(row.getVehicleTypeId())
                    && net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader.transport(type)
                    && mayDelete(uuid, owner, account);
        }

        public boolean dismantlingBlocked(String owner) {
            return VehicleOwners.characterId(owner).map(character ->
                    net.tfminecraft.simplefactions.vehicles.berth.FactionCampaignBattleLock.blocks(
                            net.tfminecraft.simplefactions.managers.FactionManager.getByMember(
                                    net.tfminecraft.simplefactions.identity.Members.key(character)))).orElse(true);
        }

        public void ownerDeleted(String uuid) {
            cleanup.accept(uuid);
        }
    }

    /**
     * Answers the vehicle group switches. VehicleFramework before 2.15 has no such service, so
     * nothing is registered and vehicles keep their whitelists only.
     */
    public static boolean registerGroupAccess(ServicesManager services, Plugin plugin, PlayerVehicleRegistry registry,
            BooleanSupplier ready) {
        return registerGroupAccess(services, plugin, registry, ready, GROUP_ACCESS_API);
    }

    static boolean registerGroupAccess(ServicesManager services, Plugin plugin, PlayerVehicleRegistry registry,
            BooleanSupplier ready, String apiClass) {
        try {
            Class.forName(apiClass);
        } catch (ClassNotFoundException | LinkageError missing) {
            plugin.getLogger().warning("VehicleFramework 2.15 or newer is needed for faction, guild, ally and vassal "
                    + "vehicle access; vehicles keep their whitelists only");
            return false;
        }
        services.register(VehicleAccessGroups.class, new VehicleGroupAccess(registry, ready), plugin, ServicePriority.Normal);
        return true;
    }

    static List<QuarantinedVehicle> quarantined(VehicleQuarantine quarantine) {
        List<QuarantinedVehicle> out = new ArrayList<>();
        for (VehicleQuarantine.Entry entry : quarantine.list()) {
            try {
                out.add(new QuarantinedVehicle(UUID.fromString(entry.vehicle()), entry.owner(), entry.reason()));
            } catch (IllegalArgumentException notUuid) {
                // VehicleFramework IDs are UUIDs; a stray registry key cannot be shown by ID.
            }
        }
        return out;
    }
}
