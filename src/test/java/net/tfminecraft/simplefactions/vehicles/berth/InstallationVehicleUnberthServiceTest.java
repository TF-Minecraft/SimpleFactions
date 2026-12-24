package net.tfminecraft.simplefactions.vehicles.berth;


import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.vehicles.owners.FakeOwnerApi;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRegistry;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRecord;
import net.tfminecraft.simplefactions.vehicles.registry.OwnershipMode;
import net.tfminecraft.simplefactions.vehicles.registry.VehicleOwnershipQueries;
import net.tfminecraft.simplefactions.vehicles.berth.InstallationVehicleUnberthService;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleInstallationLockService;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.installation.InstallationKind;

@ExtendWith(Said.class)
class InstallationVehicleUnberthServiceTest {
    private static final net.tfminecraft.tlibs.character.CharacterRef LEADER = new net.tfminecraft.tlibs.character.CharacterRef(
            UUID.randomUUID(), net.tfminecraft.simplefactions.testsupport.NameKeyedMembers.characterOf("Leader"));
    private static final net.tfminecraft.tlibs.character.CharacterRef OTHER = new net.tfminecraft.tlibs.character.CharacterRef(
            UUID.randomUUID(), net.tfminecraft.simplefactions.testsupport.NameKeyedMembers.characterOf("Other"));
    private Path tempDir;
    private org.mockito.MockedStatic<org.bukkit.Bukkit> online;
    private PlayerVehicleRegistry registry;
    private List<String> assigned;
    private InstallationVehicleUnberthService service;
    private Faction faction;
    private Installation port;
    private List<Faction> previousFactions;

    @BeforeEach
    void setUp() throws IOException {
        online = org.mockito.Mockito.mockStatic(org.bukkit.Bukkit.class);
        online.when(() -> org.bukkit.Bukkit.getPlayerExact(org.mockito.ArgumentMatchers.anyString())).thenAnswer(call -> {
            org.bukkit.entity.Player player = mock(org.bukkit.entity.Player.class);
            when(player.getName()).thenReturn(call.getArgument(0));
            when(player.getUniqueId()).thenReturn(UUID.nameUUIDFromBytes(call.<String>getArgument(0).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            return player;
        });
        tempDir = Files.createTempDirectory("sf-unberth-");
        Path vehiclesYaml = tempDir.resolve("vehicles.yml");
        Files.writeString(vehiclesYaml, """
            personal-slot-limit: 2
            default-upkeep: 1
            default-per-person: 1

            categories:
              aircraft:
                cloudskimmer:
                  size: 1
                  upkeep: 1
                  per-person: 1
              ships: {}
              static_emplacements: {}
            """);
        VehiclesConfigLoader.load(vehiclesYaml.toFile());
        FakeOwnerApi.install();
        registry = new PlayerVehicleRegistry();
        assigned = new ArrayList<>();
        service = new InstallationVehicleUnberthService(
                registry, (uuid, name) -> {
                    assigned.add(uuid + ":" + net.tfminecraft.simplefactions.identity.Members.key(name));
                    return true;
                });
        faction = mock(Faction.class);
        when(faction.getLeader()).thenReturn("Leader");
        when(faction.getId()).thenReturn("red");
        port = new Installation("port-1", "Harbour", InstallationKind.PORT, 1, 0, 0, 0L);
        net.tfminecraft.simplefactions.installation.handler.InstallationHandler handler =
                mock(net.tfminecraft.simplefactions.installation.handler.InstallationHandler.class);
        when(handler.getById("port-1")).thenReturn(port);
        when(faction.getInstallationHandler()).thenReturn(handler);
        previousFactions = net.tfminecraft.simplefactions.managers.FactionManager.factions;
        net.tfminecraft.simplefactions.managers.FactionManager.factions = new ArrayList<>(List.of(faction));
    }

    @AfterEach
    void tearDown() throws IOException {
        online.close();
        net.tfminecraft.simplefactions.managers.FactionManager.factions = previousFactions;
        if (tempDir != null) {
            Files.walk(tempDir)
                    .sorted(java.util.Comparator.reverseOrder())
                    .forEach(path -> path.toFile().delete());
        }
    }

    @Test
    void unberth_successAssignsLeaderAndClearsRegistry() {
        String vehicleUuid = UUID.randomUUID().toString();
        registry.register(
                new PlayerVehicleRecord(
                        UUID.randomUUID(),
                        vehicleUuid,
                        "cloudskimmer",
                        OwnershipMode.INSTALLATION,
                        port.getId(),
                        "red"));

        SimpleFactions plugin = savingPlugin();
        try (MockedStatic<SimpleFactions> sf = mockStatic(SimpleFactions.class)) {
            sf.when(SimpleFactions::getInstance).thenReturn(plugin);

            InstallationVehicleUnberthService.UnberthOutcome outcome =
                    service.unberth(faction, LEADER, port, vehicleUuid);

            assertEquals(InstallationVehicleUnberthService.UnberthResult.OK, outcome.result());
            assertEquals(OwnershipMode.PERSONAL, registry.getByVehicleUuid(vehicleUuid).orElseThrow().getMode());
            assertEquals(List.of(vehicleUuid + ":Leader"), assigned);
            verify(plugin).saveVehicleRegistry();
        }
    }

    @Test
    void unberth_rejectsNonLeader() {
        String vehicleUuid = UUID.randomUUID().toString();
        registry.register(
                new PlayerVehicleRecord(
                        UUID.randomUUID(),
                        vehicleUuid,
                        "cloudskimmer",
                        OwnershipMode.INSTALLATION,
                        port.getId(),
                        "red"));

        InstallationVehicleUnberthService.UnberthOutcome outcome =
                service.unberth(faction, OTHER, port, vehicleUuid);

        assertEquals(InstallationVehicleUnberthService.UnberthResult.NOT_LEADER, outcome.result());
        assertTrue(registry.getByVehicleUuid(vehicleUuid).isPresent());
        assertTrue(assigned.isEmpty());
    }

    @Test
    void unberth_rejectsPersonalVehicle() {
        String vehicleUuid = UUID.randomUUID().toString();
        registry.register(
                new PlayerVehicleRecord(
                        UUID.randomUUID(),
                        vehicleUuid,
                        "cloudskimmer",
                        OwnershipMode.PERSONAL,
                        null));

        InstallationVehicleUnberthService.UnberthOutcome outcome =
                service.unberth(faction, LEADER, port, vehicleUuid);

        assertEquals(InstallationVehicleUnberthService.UnberthResult.NOT_BERTHED, outcome.result());
    }

    @Test
    void unberth_rejectsWhenInstallationLocked() {
        String vehicleUuid = UUID.randomUUID().toString();
        registry.register(
                new PlayerVehicleRecord(
                        UUID.randomUUID(),
                        vehicleUuid,
                        "cloudskimmer",
                        OwnershipMode.INSTALLATION,
                        port.getId(),
                        "red"));

        try (MockedStatic<VehicleInstallationLockService> lock = mockStatic(VehicleInstallationLockService.class)) {
            lock.when(() -> VehicleInstallationLockService.isInstallationLocked(eq(port), any()))
                    .thenReturn(true);

            InstallationVehicleUnberthService.UnberthOutcome outcome =
                    service.unberth(faction, LEADER, port, vehicleUuid);

            assertEquals(InstallationVehicleUnberthService.UnberthResult.EMBARGO, outcome.result());
            assertTrue(registry.getByVehicleUuid(vehicleUuid).isPresent());
            assertTrue(assigned.isEmpty());
        }
    }

    @Test
    void unberth_rejectsWhenPersonalLimitIsFull() {
        String vehicleUuid = UUID.randomUUID().toString();
        registry.register(
                new PlayerVehicleRecord(
                        UUID.randomUUID(),
                        vehicleUuid,
                        "cloudskimmer",
                        OwnershipMode.INSTALLATION,
                        port.getId(),
                        "red"));
        registry.register(new PlayerVehicleRecord(LEADER.characterId(), "other", "cloudskimmer",
                OwnershipMode.PERSONAL, null, null, LEADER.ownerId()));

        InstallationVehicleUnberthService.UnberthOutcome outcome =
                service.unberth(faction, LEADER, port, vehicleUuid);

        assertEquals(InstallationVehicleUnberthService.UnberthResult.NO_PERSONAL_ROOM, outcome.result());
        assertTrue(registry.getByVehicleUuid(vehicleUuid).isPresent());
        assertTrue(assigned.isEmpty());
        assertTrue(Said.text(InstallationVehicleUnberthService.messageFor(outcome)).contains("cloudskimmer"));
    }

    /** A plugin mock whose registry saves succeed. */
    private static SimpleFactions savingPlugin() {
        // A default answer rather than when(), so it is safe inside another stubbing call.
        return org.mockito.Mockito.mock(SimpleFactions.class, invocation ->
                invocation.getMethod().getReturnType() == boolean.class
                        ? Boolean.TRUE
                        : org.mockito.Answers.RETURNS_DEFAULTS.answer(invocation));
    }
}
