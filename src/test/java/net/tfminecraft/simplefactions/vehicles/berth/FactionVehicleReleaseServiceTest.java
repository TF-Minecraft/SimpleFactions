package net.tfminecraft.simplefactions.vehicles.berth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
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

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.vehicles.berth.FactionVehicleReleaseService.Outcome;
import net.tfminecraft.simplefactions.vehicles.berth.FactionVehicleReleaseService.Status;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleSlotGuard.CanBuildResult;
import net.tfminecraft.simplefactions.vehicles.owners.FakeOwnerApi;
import net.tfminecraft.simplefactions.vehicles.registry.OwnershipMode;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRecord;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRegistry;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.testsupport.NameKeyedMembers;
import net.tfminecraft.tlibs.character.CharacterRef;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.installation.InstallationKind;
import net.tfminecraft.simplefactions.installation.handler.InstallationHandler;

@ExtendWith(Said.class)
class FactionVehicleReleaseServiceTest {
    private static final CharacterRef LEADER = new CharacterRef(UUID.randomUUID(), NameKeyedMembers.characterOf("Leader"));
    private static final CharacterRef BOB = new CharacterRef(UUID.randomUUID(), NameKeyedMembers.characterOf("Bob"));
    private Path tempDir;
    private org.mockito.MockedStatic<org.bukkit.Bukkit> online;
    private PlayerVehicleRegistry registry;
    private List<String> assigned;
    private FactionVehicleReleaseService service;
    private Faction faction;
    private Faction enemy;
    private InstallationHandler handler;
    private List<War> savedWars;
    private List<Battle> savedBattles;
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
        tempDir = Files.createTempDirectory("sf-vehicle-release-");
        Path vehiclesYaml = tempDir.resolve("vehicles.yml");
        Files.writeString(vehiclesYaml, """
            personal-slot-limit: 1
            default-upkeep: 1
            default-per-person: 2

            categories:
              land_vehicles:
                coal_car:
                  size: 1
                  upkeep: 1
                  per-person: 2
              ships:
                ironclad:
                  size: 1
                  upkeep: 1
                  per-person: 1
              static_emplacements: {}
              aircraft: {}
            """);
        VehiclesConfigLoader.load(vehiclesYaml.toFile());
        FakeOwnerApi.install();

        registry = new PlayerVehicleRegistry();
        assigned = new ArrayList<>();
        service = new FactionVehicleReleaseService(registry, (uuid, name) -> {
            assigned.add(uuid + ":" + Members.key(name));
            return true;
        });

        faction = mock(Faction.class);
        enemy = mock(Faction.class);
        when(faction.getId()).thenReturn("red");
        when(faction.getLeader()).thenReturn("Leader");
        when(enemy.getId()).thenReturn("blue");
        when(enemy.getLeader()).thenReturn("Other");
        handler = mock(InstallationHandler.class);
        when(faction.getInstallationHandler()).thenReturn(handler);

        previousFactions = net.tfminecraft.simplefactions.managers.FactionManager.factions;
        net.tfminecraft.simplefactions.managers.FactionManager.factions = new ArrayList<>(List.of(faction, enemy));
        savedWars = new ArrayList<>(WarManager.get());
        savedBattles = new ArrayList<>(BattleManager.get());
        WarManager.get().clear();
        BattleManager.resetForTests();
    }

    @AfterEach
    void tearDown() throws IOException {
        online.close();
        net.tfminecraft.simplefactions.managers.FactionManager.factions = previousFactions;
        BattleManager.resetForTests();
        WarManager.get().clear();
        WarManager.get().addAll(savedWars);
        for (Battle battle : savedBattles) {
            BattleManager.addBattle(battle);
        }
        if (tempDir != null) {
            Files.walk(tempDir)
                    .sorted(java.util.Comparator.reverseOrder())
                    .forEach(path -> path.toFile().delete());
        }
    }

    @Test
    void take_poolVehicleBecomesLeadersPersonalVehicle() {
        registry.register(pool("gun-1", "coal_car"));

        SimpleFactions plugin = savingPlugin();
        try (MockedStatic<SimpleFactions> sf = mockStatic(SimpleFactions.class)) {
            sf.when(SimpleFactions::getInstance).thenReturn(plugin);
            Outcome outcome = service.take(faction, LEADER, "gun-1");
            assertEquals(Status.OK, outcome.status());
            assertEquals(OwnershipMode.PERSONAL, registry.getByVehicleUuid("gun-1").orElseThrow().getMode());
            assertEquals(List.of("gun-1:Leader"), assigned);
            verify(plugin).saveVehicleRegistry();
        }
    }

    @Test
    void take_failedSaveKeepsTheFactionVehicleAndItsOwner() {
        registry.register(pool("gun-1", "coal_car"));
        FactionVehicleReleaseService failing = new FactionVehicleReleaseService(
                registry,
                (uuid, name) -> {
                    assigned.add(uuid + ":" + Members.key(name));
                    return true;
                },
                () -> false);

        Outcome outcome = failing.take(faction, LEADER, "gun-1");

        assertEquals(Status.SAVE_FAILED, outcome.status());
        assertTrue(registry.getByVehicleUuid("gun-1").isPresent());
        assertTrue(assigned.isEmpty());
    }

    @Test
    void take_failedOwnerChangeRestoresTheFactionRecord() {
        registry.register(pool("gun-1", "coal_car"));
        FactionVehicleReleaseService unassignable =
                new FactionVehicleReleaseService(registry, (uuid, name) -> false, () -> true);

        Outcome outcome = unassignable.take(faction, LEADER, "gun-1");

        assertEquals(Status.OWNERSHIP_UNAVAILABLE, outcome.status());
        assertEquals(OwnershipMode.POOL, registry.getByVehicleUuid("gun-1").orElseThrow().getMode());
    }

    @Test
    void take_failedRollbackSaveReportsSaveFailed() {
        registry.register(pool("gun-1", "coal_car"));
        java.util.concurrent.atomic.AtomicInteger saves = new java.util.concurrent.atomic.AtomicInteger();
        FactionVehicleReleaseService service = new FactionVehicleReleaseService(
                registry, (uuid, name) -> false, () -> saves.incrementAndGet() == 1);

        Outcome outcome = service.take(faction, LEADER, "gun-1");

        assertEquals(Status.SAVE_FAILED, outcome.status());
        assertEquals(2, saves.get());
        assertTrue(registry.getByVehicleUuid("gun-1").isPresent());
    }

    @Test
    void take_refusesAnotherFactionsVehicleAtASameNamedInstallation() {
        Installation port = new Installation("port-1", "Harbour", InstallationKind.PORT, 1, 0, 0, 0L);
        when(handler.getById("port-1")).thenReturn(port);
        InstallationHandler enemyHandler = mock(InstallationHandler.class);
        when(enemyHandler.getById("port-1")).thenReturn(port);
        when(enemy.getInstallationHandler()).thenReturn(enemyHandler);
        registry.register(new PlayerVehicleRecord(
                UUID.randomUUID(), "ship-1", "ironclad", OwnershipMode.INSTALLATION, "port-1", "blue"));

        Outcome outcome = service.take(faction, LEADER, "ship-1");

        assertEquals(Status.NOT_FACTION_VEHICLE, outcome.status());
        assertTrue(registry.getByVehicleUuid("ship-1").isPresent());
        assertTrue(assigned.isEmpty());
    }

    @Test
    void take_installationVehicleBecomesLeadersPersonalVehicle() {
        when(handler.getById("port-1")).thenReturn(
                new Installation("port-1", "Harbour", InstallationKind.PORT, 1, 0, 0, 0L));
        registry.register(berthed("ship-1", "ironclad", "port-1"));

        try (MockedStatic<SimpleFactions> sf = mockStatic(SimpleFactions.class)) {
            sf.when(SimpleFactions::getInstance).thenReturn(savingPlugin());
            Outcome outcome = service.take(faction, LEADER, "ship-1");
            assertEquals(Status.OK, outcome.status());
            assertEquals(List.of("ship-1:Leader"), assigned);
            assertFalse(registry.isBerthed("ship-1"));
        }
    }

    @Test
    void take_refusesWhenPersonalLimitIsFull() {
        registry.register(pool("car-1", "coal_car"));
        own("owned", "ironclad", LEADER);

        Outcome outcome = service.take(faction, LEADER, "car-1");

        assertEquals(Status.NO_PERSONAL_ROOM, outcome.status());
        assertEquals(CanBuildResult.TOTAL_LIMIT, outcome.slotFailure());
        assertTrue(registry.getByVehicleUuid("car-1").isPresent());
        assertTrue(assigned.isEmpty());
        assertTrue(Said.text(FactionVehicleReleaseMessages.forTake(outcome)).contains("personal vehicle limit"));
    }

    @Test
    void take_refusesPerTypeLimit() {
        when(handler.getById("port-1")).thenReturn(
                new Installation("port-1", "Harbour", InstallationKind.PORT, 1, 0, 0, 0L));
        registry.register(berthed("ship-1", "ironclad", "port-1"));
        own("owned", "ironclad", LEADER);

        Outcome outcome = service.take(faction, LEADER, "ship-1");

        assertEquals(Status.NO_PERSONAL_ROOM, outcome.status());
        assertEquals(CanBuildResult.PER_TYPE_LIMIT, outcome.slotFailure());
    }

    @Test
    void take_refusesDuringStartedCampaignBattle() {
        registry.register(pool("car-1", "coal_car"));
        startBattle(true, false);

        Outcome outcome = service.take(faction, LEADER, "car-1");

        assertEquals(Status.IN_BATTLE, outcome.status());
        assertTrue(registry.getByVehicleUuid("car-1").isPresent());
        assertEquals(FactionCampaignBattleLock.BLOCKED, FactionVehicleReleaseMessages.forTake(outcome));
    }

    @Test
    void take_refusesDuringStartedCampaignRaid() {
        registry.register(pool("car-1", "coal_car"));
        startBattle(true, true);

        assertEquals(Status.IN_BATTLE, service.take(faction, LEADER, "car-1").status());
    }

    @Test
    void take_allowsScheduledBattleThatHasNotStarted() {
        registry.register(pool("car-1", "coal_car"));
        startBattle(false, false);

        try (MockedStatic<SimpleFactions> sf = mockStatic(SimpleFactions.class)) {
            sf.when(SimpleFactions::getInstance).thenReturn(savingPlugin());
            assertEquals(Status.OK, service.take(faction, LEADER, "car-1").status());
        }
    }

    @Test
    void take_refusesInstallationLock() {
        when(handler.getById("port-1")).thenReturn(
                new Installation("port-1", "Harbour", InstallationKind.PORT, 1, 0, 0, 0L));
        registry.register(berthed("ship-1", "ironclad", "port-1"));

        Installation installation = handler.getById("port-1");
        try (MockedStatic<VehicleInstallationLockService> lock = mockStatic(VehicleInstallationLockService.class)) {
            lock.when(() -> VehicleInstallationLockService.isInstallationLocked(org.mockito.ArgumentMatchers.same(installation), org.mockito.ArgumentMatchers.any()))
                    .thenReturn(true);
            Outcome outcome = service.take(faction, LEADER, "ship-1");
            assertEquals(Status.INSTALLATION_LOCKED, outcome.status());
            assertEquals(
                    VehicleInstallationLockService.UNBERTH_BLOCKED,
                    FactionVehicleReleaseMessages.forTake(outcome));
            assertTrue(registry.isBerthed("ship-1"));
        }
    }

    @Test
    void take_refusesAnotherFactionsPoolVehicle() {
        registry.register(new PlayerVehicleRecord(
                UUID.randomUUID(), "car-1", "coal_car", OwnershipMode.POOL, null, "blue"));

        assertEquals(Status.NOT_FACTION_VEHICLE, service.take(faction, LEADER, "car-1").status());
    }

    @Test
    void give_assignsRecipientWhenTheirLimitsAllow() {
        registry.register(pool("car-1", "coal_car"));

        try (MockedStatic<SimpleFactions> sf = mockStatic(SimpleFactions.class)) {
            sf.when(SimpleFactions::getInstance).thenReturn(savingPlugin());
            Outcome outcome = service.give(faction, "Leader", BOB, "car-1");
            assertEquals(Status.OK, outcome.status());
            assertEquals(List.of("car-1:Bob"), assigned);
            assertEquals(OwnershipMode.PERSONAL, registry.getByVehicleUuid("car-1").orElseThrow().getMode());
        }
    }

    @Test
    void give_refusesWhenRecipientHasNoRoom() {
        registry.register(pool("car-1", "coal_car"));
        own("owned", "ironclad", BOB);

        Outcome outcome = service.evaluateGive(faction, "Leader", BOB, "car-1");

        assertEquals(Status.NO_PERSONAL_ROOM, outcome.status());
        assertTrue(registry.getByVehicleUuid("car-1").isPresent());
        assertTrue(Said.text(FactionVehicleReleaseMessages.forGive(outcome, "Bob")).contains("Bob"));
    }

    @Test
    void give_refusesInstallationLockWithoutReleasing() {
        when(handler.getById("port-1")).thenReturn(
                new Installation("port-1", "Harbour", InstallationKind.PORT, 1, 0, 0, 0L));
        registry.register(berthed("ship-1", "ironclad", "port-1"));

        Installation installation = handler.getById("port-1");
        try (MockedStatic<VehicleInstallationLockService> lock = mockStatic(VehicleInstallationLockService.class)) {
            lock.when(() -> VehicleInstallationLockService.isInstallationLocked(org.mockito.ArgumentMatchers.same(installation), org.mockito.ArgumentMatchers.any()))
                    .thenReturn(true);
            Outcome outcome = service.evaluateGive(faction, "Leader", BOB, "ship-1");
            assertEquals(Status.INSTALLATION_LOCKED, outcome.status());
            assertTrue(Said.text(FactionVehicleReleaseMessages.forGive(outcome, "Bob")).contains("give"));
        }
    }

    private void startBattle(boolean started, boolean raid) {
        War war = new War(41, faction, enemy);
        WarManager.get().add(war);
        Battle battle = new Battle(raid ? "cr_battle_41" : "campaign_w41");
        battle.setWarId(war.getId());
        battle.setStarted(started);
        battle.setCampaignRaid(raid);
        BattleManager.addBattle(battle);
    }

    private void own(String vehicle, String type, CharacterRef owner) {
        registry.register(new PlayerVehicleRecord(owner.characterId(), vehicle, type, OwnershipMode.PERSONAL, null, null,
                owner.ownerId()));
    }

    @Test
    void releasedVehiclesCacheTheRecipientsAccountAndNeedARecipient() {
        registry.register(pool("car-1", "coal_car"));
        Outcome missing = service.give(faction, "Leader", null, "car-1");
        assertEquals(Status.OWNERSHIP_UNAVAILABLE, missing.status());
        assertTrue(assigned.isEmpty());

        try (MockedStatic<SimpleFactions> sf = mockStatic(SimpleFactions.class)) {
            sf.when(SimpleFactions::getInstance).thenReturn(savingPlugin());
            assertEquals(Status.OK, service.give(faction, "Leader", BOB, "car-1").status());
        }
        PlayerVehicleRecord row = registry.getByVehicleUuid("car-1").orElseThrow();
        assertEquals(BOB.characterId(), row.getPlayerUuid());
        assertEquals(BOB.ownerId(), row.getAccountUuid());
    }

    @Test
    void theFrameworkOwnerIsTheRecipientsCharacterWithAnEmptyCrew() {
        FakeOwnerApi api = FakeOwnerApi.install().stored("car-1", "coal_car", "char_none", "char_x;y;Crew");

        assertTrue(FactionVehicleReleaseService.assignFrameworkOwner("car-1", BOB.characterId()));
        assertEquals("char_" + BOB.characterId(), api.owner("car-1"));
        assertEquals(List.of(), api.vehicles.get("car-1").current().orElseThrow().whitelist());
        assertEquals(List.of("car-1 char_" + BOB.characterId() + " RELEASE"), api.writes);
        assertFalse(FactionVehicleReleaseService.assignFrameworkOwner("car-1", null));
        assertFalse(FactionVehicleReleaseService.assignFrameworkOwner("gone", BOB.characterId()));
    }

    private static PlayerVehicleRecord pool(String uuid, String typeId) {
        return new PlayerVehicleRecord(UUID.randomUUID(), uuid, typeId, OwnershipMode.POOL, null, "red");
    }

    private static PlayerVehicleRecord berthed(String uuid, String typeId, String installationId) {
        return new PlayerVehicleRecord(
                UUID.randomUUID(), uuid, typeId, OwnershipMode.INSTALLATION, installationId, "red");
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
