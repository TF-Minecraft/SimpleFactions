package net.tfminecraft.simplefactions.vehicles.berth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.RequestManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.request.VehicleGiveConsentRequest;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.vehicles.owners.FakeOwnerApi;
import net.tfminecraft.simplefactions.vehicles.registry.OwnershipMode;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRecord;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRegistry;
import net.tfminecraft.simplefactions.vehicles.registry.VehicleOwnershipQueries;

@ExtendWith(Said.class)
class FactionVehicleGiveServiceTest {
    private Path tempDir;
    private List<Faction> previousFactions;
    private PlayerVehicleRegistry registry;
    private List<String> assigned;
    private FactionVehicleGiveService giveService;
    private Faction faction;
    private Player leader;
    private Player recipient;
    private UUID leaderUuid;
    private UUID recipientUuid;

    @BeforeEach
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("sf-vehicle-give-");
        Path vehiclesYaml = tempDir.resolve("vehicles.yml");
        Files.writeString(vehiclesYaml, """
            personal-slot-limit: 2
            default-upkeep: 1
            default-per-person: 1

            categories:
              land_vehicles:
                coal_car:
                  size: 1
                  upkeep: 1
                  per-person: 1
              ships: {}
              static_emplacements: {}
              aircraft: {}
            """);
        VehiclesConfigLoader.load(vehiclesYaml.toFile());
        FakeOwnerApi.install();

        previousFactions = FactionManager.factions;
        FactionManager.factions = new ArrayList<>();

        registry = new PlayerVehicleRegistry();
        assigned = new ArrayList<>();
        FactionVehicleReleaseService releaseService = new FactionVehicleReleaseService(registry, (uuid, name) -> {
            assigned.add(uuid + ":" + net.tfminecraft.simplefactions.identity.Members.key(name));
            return true;
        });
        giveService = new FactionVehicleGiveService(releaseService);

        leaderUuid = UUID.randomUUID();
        recipientUuid = UUID.randomUUID();
        leader = player(leaderUuid, "Leader");
        recipient = player(recipientUuid, "Bob");

        faction = mock(Faction.class);
        when(faction.getId()).thenReturn("red");
        when(faction.getLeader()).thenReturn("Leader");
        when(faction.getOrCreateMainGuild()).thenReturn(mock(net.tfminecraft.simplefactions.guild.Guild.class));
        FactionManager.factions.add(faction);
    }

    @AfterEach
    void tearDown() throws IOException {
        RequestManager.remove(recipient);
        FactionManager.factions = previousFactions;
        if (tempDir != null) {
            Files.walk(tempDir)
                    .sorted(java.util.Comparator.reverseOrder())
                    .forEach(path -> path.toFile().delete());
        }
    }

    @Test
    void accept_makesTheVehicleTheRecipientsPersonalVehicle() {
        registry.register(new PlayerVehicleRecord(
                UUID.randomUUID(), "car-1", "coal_car", OwnershipMode.POOL, null, "red"));

        SimpleFactions plugin = savingPlugin();
        when(plugin.getFactionVehicleGiveService()).thenReturn(giveService);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
                MockedStatic<SimpleFactions> factions = mockStatic(SimpleFactions.class)) {
            factions.when(SimpleFactions::getInstance).thenReturn(plugin);
            bukkit.when(() -> Bukkit.getPlayer(leaderUuid)).thenReturn(leader);
            bukkit.when(() -> Bukkit.getPlayerExact("Bob")).thenReturn(recipient);

            giveService.offer(leader, recipient, faction, "car-1", "coal_car");
            assertTrue(RequestManager.getRequest(recipient) instanceof VehicleGiveConsentRequest);

            RequestManager.accept(recipient);

            assertEquals(List.of("car-1:Bob"), assigned);
            assertEquals(OwnershipMode.PERSONAL, registry.getByVehicleUuid("car-1").orElseThrow().getMode());
            assertTrue(Said.all(recipient).stream().anyMatch(line -> line.contains("personal vehicle")));
            assertTrue(Said.all(leader).stream().anyMatch(line -> line.contains("Bob")));
            assertFalse(RequestManager.hasRequest(recipient));
        }
    }

    @Test
    void offer_isNotAnnouncedWhenTheRecipientAlreadyHasARequest() {
        VehicleGiveConsentRequest pending = new VehicleGiveConsentRequest(
                null, "red", "car-1", "coal_car", recipient.getUniqueId(), leaderUuid, ref(leaderUuid, "Leader"), ref(recipientUuid, "Bob"));
        RequestManager.addRequest(leader, recipient, pending);

        giveService.offer(leader, recipient, faction, "car-1", "coal_car");

        assertTrue(RequestManager.getRequest(recipient) == pending);
        Said.nothing(recipient);
        assertTrue(Said.all(leader).stream().noneMatch(line -> line.contains("Sent")));
    }

    @Test
    void accept_refusesAnExpiredRequest() {
        registry.register(new PlayerVehicleRecord(
                UUID.randomUUID(), "car-1", "coal_car", OwnershipMode.POOL, null, "red"));
        VehicleGiveConsentRequest expired = org.mockito.Mockito.spy(new VehicleGiveConsentRequest(
                null, "red", "car-1", "coal_car", recipient.getUniqueId(), leaderUuid, ref(leaderUuid, "Leader"), ref(recipientUuid, "Bob")));
        org.mockito.Mockito.doReturn(true).when(expired).timedOut();

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
                MockedStatic<SimpleFactions> factions = mockStatic(SimpleFactions.class)) {
            factions.when(SimpleFactions::getInstance).thenReturn(savingPlugin());
            bukkit.when(() -> Bukkit.getPlayer(leaderUuid)).thenReturn(leader);
            bukkit.when(() -> Bukkit.getPlayerExact("Bob")).thenReturn(recipient);

            RequestManager.addRequest(leader, recipient, expired);
            giveService.acceptRequest(recipient);

            assertTrue(registry.getByVehicleUuid("car-1").isPresent());
            assertTrue(assigned.isEmpty());
            Said.total(1, recipient);
            Said.told(recipient, FactionVehicleReleaseMessages.giveExpired());
        }
    }

    @Test
    void accept_refusesWhenTheRecipientHasNoRoom() {
        registry.register(new PlayerVehicleRecord(
                UUID.randomUUID(), "car-1", "coal_car", OwnershipMode.POOL, null, "red"));
        registry.register(new PlayerVehicleRecord(UUID.randomUUID(), "owned", "coal_car", OwnershipMode.PERSONAL, null,
                null, recipientUuid));

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
                MockedStatic<SimpleFactions> factions = mockStatic(SimpleFactions.class)) {
            factions.when(SimpleFactions::getInstance).thenReturn(savingPlugin());
            bukkit.when(() -> Bukkit.getPlayer(leaderUuid)).thenReturn(leader);
            bukkit.when(() -> Bukkit.getPlayerExact("Bob")).thenReturn(recipient);

            giveService.offer(leader, recipient, faction, "car-1", "coal_car");
            giveService.acceptRequest(recipient);

            assertTrue(registry.getByVehicleUuid("car-1").isPresent());
            assertTrue(assigned.isEmpty());
            assertTrue(Said.all(recipient).stream().anyMatch(line -> line.contains("Bob") || line.contains("maximum")));
        }
    }

    private static net.tfminecraft.tlibs.character.CharacterRef ref(UUID account, String name) {
        return new net.tfminecraft.tlibs.character.CharacterRef(account,
                net.tfminecraft.simplefactions.testsupport.NameKeyedMembers.characterOf(name));
    }

    @Test
    void accept_refusesWhenTheRecipientNowPlaysAnotherCharacter() {
        registry.register(new PlayerVehicleRecord(
                UUID.randomUUID(), "car-1", "coal_car", OwnershipMode.POOL, null, "red"));
        VehicleGiveConsentRequest offered = new VehicleGiveConsentRequest(
                null, "red", "car-1", "coal_car", recipientUuid, leaderUuid, ref(leaderUuid, "Leader"),
                ref(recipientUuid, "Bob's other character"));
        RequestManager.addRequest(leader, recipient, offered);

        giveService.acceptRequest(recipient);

        assertTrue(assigned.isEmpty());
        Said.total(1, recipient);
        Said.refused(recipient, "§cThis request belongs to another character.");
        assertEquals(ref(leaderUuid, "Leader"), offered.getLeaderCharacter());
    }

    @Test
    void offer_needsBothPlayersToHaveACharacter() {
        Player nobody = player(UUID.randomUUID(), null);

        giveService.offer(leader, nobody, faction, "car-1", "coal_car");

        assertFalse(RequestManager.hasRequest(nobody));
        Said.total(1, leader);
        Said.told(leader, FactionVehicleReleaseMessages.ownershipUnavailable());
    }

    private static Player player(UUID uuid, String name) {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(uuid);
        when(player.getName()).thenReturn(name);
        when(player.isOnline()).thenReturn(true);
        return player;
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
