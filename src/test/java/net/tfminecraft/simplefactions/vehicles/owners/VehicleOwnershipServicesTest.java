package net.tfminecraft.simplefactions.vehicles.owners;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRecord;
import net.tfminecraft.simplefactions.vehicles.registry.OwnershipMode;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.ServicesManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRegistry;
import net.tfminecraft.vehicleframework.api.QuarantinedVehicle;
import net.tfminecraft.vehicleframework.api.VehicleAccessGroups;
import net.tfminecraft.vehicleframework.api.VehicleOwnershipAuthority;
import net.tfminecraft.vehicleframework.api.VehicleQuarantineSource;

class VehicleOwnershipServicesTest {
    @Test
    void deletionRequiresPersonalOwnershipAndForwardsStoredCleanup() {
        var registry = new PlayerVehicleRegistry();
        var removed = new java.util.ArrayList<String>();
        var authority = new VehicleOwnershipServices.Authority(() -> true, registry, removed::add);
        var character = UUID.randomUUID();
        var account = UUID.randomUUID();
        String owner = "char_" + character;
        try (var current = org.mockito.Mockito.mockStatic(
                net.tfminecraft.simplefactions.vehicles.fees.VehiclePayments.class)) {
            var payments = mock(net.tfminecraft.simplefactions.vehicles.fees.VehiclePayments.class);
            current.when(net.tfminecraft.simplefactions.vehicles.fees.VehiclePayments::current).thenReturn(payments);
            assertFalse(authority.mayDelete("v", owner, account));
            org.mockito.Mockito.when(payments.ready()).thenReturn(true);
            assertTrue(authority.mayDelete("v", owner, account));
            assertFalse(authority.mayDismantle("v", owner, account, "cart"));
            assertFalse(authority.dismantlingBlocked(owner));
            assertTrue(authority.dismantlingBlocked("none"));
            registry.register(new PlayerVehicleRecord(character, "v", "cart", OwnershipMode.PERSONAL, null));
            try (var config = org.mockito.Mockito.mockStatic(net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader.class)) {
                config.when(() -> net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader.transport("cart")).thenReturn(true);
                assertTrue(authority.mayDismantle("v", owner, account, "cart"));
                assertFalse(authority.mayDismantle("v", owner, account, "gun"));
            }
            org.mockito.Mockito.when(payments.blockedVehicle("v")).thenReturn(true);
            assertFalse(authority.mayDelete("v", owner, account));
        }
        registry.register(new PlayerVehicleRecord(character, "v", "cart", OwnershipMode.PERSONAL, null));
        assertTrue(authority.personal("v", owner, account));
        assertFalse(authority.personal("v", "char_" + account, account));
        registry.register(PlayerVehicleRecord.upkeep(character, "v", "cart", "town", null));
        assertFalse(authority.personal("v", owner, account));
        authority.ownerDeleted("v");
        assertEquals(List.of("v"), removed);
    }

    @TempDir Path folder;

    @Test
    void theQuarantineSourceListsHeldBackVehiclesByIdForStaff() throws Exception {
        ServicesManager services = mock(ServicesManager.class);
        Plugin plugin = mock(Plugin.class);
        UUID vehicle = UUID.randomUUID();
        FakeOwnerApi.install().stored(vehicle.toString(), "cart", "player_Old");
        VehicleQuarantine quarantine = new VehicleQuarantine(folder);
        quarantine.load(List.of(new VehicleQuarantine.Entry(vehicle.toString(), "player_Old", "renamed")));
        quarantine.setFindings(List.of(new VehicleQuarantine.Entry("not-a-uuid", null, "reconcile: odd row")));

        VehicleOwnershipServices.registerQuarantine(services, plugin, quarantine);

        ArgumentCaptor<VehicleQuarantineSource> source = ArgumentCaptor.forClass(VehicleQuarantineSource.class);
        verify(services).register(eq(VehicleQuarantineSource.class), source.capture(), eq(plugin),
                eq(ServicePriority.Normal));
        assertEquals(List.of(new QuarantinedVehicle(vehicle, "player_Old", "renamed")),
                source.getValue().quarantinedVehicles());
    }

    @Test
    void groupAccessIsRegisteredOnlyWhenVehicleFrameworkHasTheService() {
        ServicesManager services = mock(ServicesManager.class);
        Plugin plugin = mock(Plugin.class);
        java.util.logging.Logger logger = mock(java.util.logging.Logger.class);
        org.mockito.Mockito.when(plugin.getLogger()).thenReturn(logger);
        AtomicBoolean ready = new AtomicBoolean(true);

        assertTrue(VehicleOwnershipServices.registerGroupAccess(services, plugin, new PlayerVehicleRegistry(), ready::get));

        ArgumentCaptor<VehicleAccessGroups> groups = ArgumentCaptor.forClass(VehicleAccessGroups.class);
        verify(services).register(eq(VehicleAccessGroups.class), groups.capture(), eq(plugin), eq(ServicePriority.Normal));
        assertTrue(groups.getValue() instanceof VehicleGroupAccess);
        ready.set(false);
        assertFalse(groups.getValue().ready());

        ServicesManager old = mock(ServicesManager.class);
        assertFalse(VehicleOwnershipServices.registerGroupAccess(old, plugin, new PlayerVehicleRegistry(), ready::get,
                "net.tfminecraft.vehicleframework.api.Missing"));
        org.mockito.Mockito.verifyNoInteractions(old);
        verify(logger).warning(org.mockito.ArgumentMatchers.contains("VehicleFramework 2.15 or newer"));
    }

    @Test
    void theAuthorityAnswersReadyFromSimpleFactionsOnEveryCall() {
        ServicesManager services = mock(ServicesManager.class);
        AtomicBoolean ready = new AtomicBoolean(true);

        VehicleOwnershipServices.registerAuthority(services, mock(Plugin.class), ready::get, new PlayerVehicleRegistry(), id -> {});

        ArgumentCaptor<VehicleOwnershipAuthority> authority = ArgumentCaptor.forClass(VehicleOwnershipAuthority.class);
        verify(services).register(eq(VehicleOwnershipAuthority.class), authority.capture(), any(Plugin.class),
                eq(ServicePriority.Normal));
        assertTrue(authority.getValue().ready());
        ready.set(false);
        assertFalse(authority.getValue().ready());
    }
}
