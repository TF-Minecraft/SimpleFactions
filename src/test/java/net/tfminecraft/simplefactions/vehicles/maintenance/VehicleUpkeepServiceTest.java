package net.tfminecraft.simplefactions.vehicles.maintenance;



import net.tfminecraft.simplefactions.vehicles.owners.FakeOwnerApi;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRegistry;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRecord;
import net.tfminecraft.simplefactions.vehicles.registry.OwnershipMode;
import net.tfminecraft.simplefactions.vehicles.registry.VehicleOwnershipQueries;
import net.tfminecraft.simplefactions.vehicles.maintenance.VehicleMaintenanceStore;
import net.tfminecraft.simplefactions.vehicles.maintenance.VehicleUpkeepService;
import net.tfminecraft.simplefactions.vehicles.maintenance.VehicleHealthDecayApi;
import net.tfminecraft.simplefactions.vehicles.maintenance.DenarEconomyPlayerBank.PlayerBank;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.ArgumentMatchers.anyString;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import net.tfminecraft.tlibs.character.CharacterInfo;
import net.tfminecraft.tlibs.character.CharacterRef;
import net.tfminecraft.tlibs.character.CharacterStatus;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.objects.Bank;
import net.tfminecraft.simplefactions.objects.Faction;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.government.proposal.FeeKind;
import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;
import net.tfminecraft.simplefactions.vehicles.fees.VehicleFeeService;
import net.tfminecraft.simplefactions.player.PlayerEconomyManager;
import net.tfminecraft.simplefactions.player.income.PlayerCashflow;

@ExtendWith(Said.class)
class VehicleUpkeepServiceTest {
    private static final String FIND = "/vf findvehicles shows where they are and lets you give them up.";

    private Path tempDir;
    private PlayerVehicleRegistry registry;
    private PlayerEconomyManager economyManager;
    private TestPlayerBank bank;
    private VehicleMaintenanceStore store;
    private RecordingDecayApi decayApi;
    private VehicleUpkeepService service;

    @BeforeEach
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("sf-vehicle-upkeep-");
        Path vehiclesYaml = tempDir.resolve("vehicles.yml");
        Files.writeString(vehiclesYaml, """
            personal-slot-limit: 1

            categories:
              ships:
                ironclad:
                  upkeep: 20
                  size: 1
              static_emplacements: {}
              aircraft: {}
            """);
        VehiclesConfigLoader.load(vehiclesYaml.toFile());

        registry = new PlayerVehicleRegistry();
        economyManager = new PlayerEconomyManager();
        bank = new TestPlayerBank();
        store = new VehicleMaintenanceStore();
        decayApi = new RecordingDecayApi();
        service = new VehicleUpkeepService(registry, economyManager, bank, store, decayApi);
        FakeOwnerApi.install();
    }

    @AfterEach
    void tearDown() throws IOException {
        if (tempDir != null) {
            Files.walk(tempDir)
                .sorted(java.util.Comparator.reverseOrder())
                .forEach(path -> path.toFile().delete());
        }
    }











    @Test
    void startupDefaultServiceDoesNotWarnOutsideThePrechargeWindow() {
        var defaultService = new VehicleUpkeepService(registry, economyManager);
        Player player = mock(Player.class);
        defaultService.warnBankShortfalls(List.of(player), 0);
        defaultService.warnBankShortfalls(List.of(player), -1);
        Said.nothing(player);
    }

    @Test
    void warnsPlayerWhoseBankCannotCoverUpkeep() {
        UUID playerUuid = net.tfminecraft.simplefactions.testsupport.NameKeyedMembers.characterOf("Alice");
        bank.setBalance(playerUuid, 5.0);
        bank.remember("Alice", playerUuid);
        FakeOwnerApi.install().stored("vehicle-1", "ironclad", "player_Alice");
        Player alice = onlinePlayer("Alice", playerUuid);
        registry.register(new PlayerVehicleRecord(playerUuid, "vehicle-1", "ironclad", OwnershipMode.PERSONAL, null));

        service.warnBankShortfalls(List.of(alice), 3 * 3600 + 12 * 60);

        assertEquals(List.of(heading("20.00", "5.00", "15.00", "3h 12m"), "■ ironclad: 20.00 denars a day", tip()),
                Said.all(alice));
    }

    @Test
    void roundsTheLastPartOfAMinuteUp() {
        Player alice = mock(Player.class);
        VehicleMaintenanceMessages.sendBankShortfall(alice, List.of(), 10, 0, 59);
        VehicleMaintenanceMessages.sendBankShortfall(alice, List.of(), 10, 0, 3601);
        Said.told(alice, heading("10.00", "0.00", "10.00", "0h 1m"));
        Said.told(alice, heading("10.00", "0.00", "10.00", "1h 1m"));
    }

    @Test
    void namesTheDearestVehiclesAndSumsTheRestSoTheLinesAddUp() throws IOException {
        Path vehiclesYaml = tempDir.resolve("many.yml");
        Files.writeString(vehiclesYaml, """
            categories:
              ships:
                ironclad:
                  upkeep: 10
                  size: 1
                aa_turret:
                  upkeep: 1.25
                  size: 1
                karve:
                  upkeep: 0
                  size: 1
            """);
        VehiclesConfigLoader.load(vehiclesYaml.toFile());
        UUID id = net.tfminecraft.simplefactions.testsupport.NameKeyedMembers.characterOf("Alice");
        Player alice = onlinePlayer("Alice", id);
        FakeOwnerApi owners = FakeOwnerApi.install();
        String[] types = {"aa_turret", "karve", "aa_turret", "ironclad", "aa_turret"};
        for (int i = 0; i < types.length; i++) {
            owners.stored("vehicle-" + i, types[i], "player_Alice");
            registry.register(new PlayerVehicleRecord(id, "vehicle-" + i, types[i], OwnershipMode.PERSONAL, null));
        }

        service.warnBankShortfalls(List.of(alice), 600);
        String turret = "■ aa turret: 1.25 denars a day";
        assertEquals(List.of(heading("13.75", "0.00", "13.75", "0h 10m"), "■ ironclad: 10.00 denars a day",
                turret, turret, turret, tip()), Said.all(alice), "four fit, and what costs nothing is left out");

        owners.stored("vehicle-5", "aa_turret", "player_Alice");
        registry.register(new PlayerVehicleRecord(id, "vehicle-5", "aa_turret", OwnershipMode.PERSONAL, null));
        Player again = onlinePlayer("Alice", id);
        service.warnBankShortfalls(List.of(again), 600);
        assertEquals(List.of(heading("15.00", "0.00", "15.00", "0h 10m"), "■ ironclad: 10.00 denars a day",
                turret, turret, "■ and 2 more: 2.50 denars a day", tip()), Said.all(again));
    }

    @Test
    void theTaxIsPartOfEachVehiclesCostAndOfTheSum() {
        UUID id = net.tfminecraft.simplefactions.testsupport.NameKeyedMembers.characterOf("Alice");
        FakeOwnerApi.install().stored("vehicle-1", "ironclad", "player_Alice");
        registry.register(new PlayerVehicleRecord(id, "vehicle-1", "ironclad", OwnershipMode.PERSONAL, null));
        bank.setBalance(id, 20.0);
        Player alice = onlinePlayer("Alice", id);
        try (var fees = mockStatic(VehicleFeeService.class)) {
            fees.when(() -> VehicleFeeService.quote(FeeKind.VEHICLE_TAX,
                    net.tfminecraft.simplefactions.identity.Members.key(id), "ironclad"))
                    .thenReturn(new VehicleFeeService.Quote(FeeKind.VEHICLE_TAX, "ironclad", null, 12.5, 2.5));
            service.warnBankShortfalls(List.of(alice), 600);
        }
        assertEquals(List.of(heading("22.50", "20.00", "2.50", "0h 10m"),
                "■ ironclad: 22.50 denars a day, 2.50 of it tax", tip()), Said.all(alice));
    }

    private static String heading(String total, String balance, String shortfall, String time) {
        return "Your vehicles cost " + total + " denars a day and your bank holds " + balance + ". Put " + shortfall
                + " more in it within " + time + ". They are paid from the bank, not your pouch: /deco deposit";
    }

    private static String tip() {
        return FIND;
    }

    @Test
    void doesNotWarnWhenBankCoversUpkeep() {
        UUID playerUuid = net.tfminecraft.simplefactions.testsupport.NameKeyedMembers.characterOf("Alice");
        bank.setBalance(playerUuid, 20.0);
        bank.remember("Alice", playerUuid);
        FakeOwnerApi.install().stored("vehicle-1", "ironclad", "player_Alice");
        Player alice = onlinePlayer("Alice", playerUuid);
        registry.register(new PlayerVehicleRecord(playerUuid, "vehicle-1", "ironclad", OwnershipMode.PERSONAL, null));

        service.warnBankShortfalls(List.of(alice), 600);

        Said.nothing(alice);
    }

    @Test
    void doesNotWarnPlayersWithoutVehicles() {
        UUID playerUuid = net.tfminecraft.simplefactions.testsupport.NameKeyedMembers.characterOf("Alice");
        bank.remember("Alice", playerUuid);
        Player alice = onlinePlayer("Alice", playerUuid);
        registry.register(new PlayerVehicleRecord(playerUuid, "vehicle-1", "ironclad", OwnershipMode.PERSONAL, null));

        service.warnBankShortfalls(List.of(alice), 600);

        Said.nothing(alice);
    }

    @Test
    void oneWarningPassListsTheVehiclesOnceAndWarnsEachPlayerWhatASingleProjectionGives() {
        UUID aliceId = net.tfminecraft.simplefactions.testsupport.NameKeyedMembers.characterOf("Alice");
        UUID bobId = net.tfminecraft.simplefactions.testsupport.NameKeyedMembers.characterOf("Bob");
        UUID carolId = net.tfminecraft.simplefactions.testsupport.NameKeyedMembers.characterOf("Carol");
        bank.setBalance(aliceId, 5.0);
        bank.setBalance(bobId, 10.0);
        FakeOwnerApi owners = FakeOwnerApi.install()
                .stored("vehicle-1", "ironclad", "player_Alice")
                .stored("vehicle-2", "ironclad", "player_Bob")
                .stored("vehicle-3", "ironclad", "player_Bob");
        registry.register(new PlayerVehicleRecord(aliceId, "vehicle-1", "ironclad", OwnershipMode.PERSONAL, null));
        registry.register(new PlayerVehicleRecord(bobId, "vehicle-2", "ironclad", OwnershipMode.PERSONAL, null));
        registry.register(new PlayerVehicleRecord(bobId, "vehicle-3", "ironclad", OwnershipMode.PERSONAL, null));
        Player alice = onlinePlayer("Alice", aliceId);
        Player bob = onlinePlayer("Bob", bobId);
        Player carol = onlinePlayer("Carol", carolId);
        // No name, so no character session.
        Player loggingIn = mock(Player.class);

        // Nobody to project for: the vehicles are not listed at all, as before.
        service.warnBankShortfalls(List.of(loggingIn), 600);
        assertEquals(0, owners.lists);

        service.warnBankShortfalls(List.of(loggingIn, alice, bob, carol), 600);

        assertEquals(1, owners.lists);
        double aliceCost = VehicleUpkeepProjection.projectedDailyUpkeep(aliceId.toString(), registry)
                + VehicleUpkeepProjection.projectedDailyTax(aliceId.toString(), registry);
        double bobCost = VehicleUpkeepProjection.projectedDailyUpkeep(bobId.toString(), registry)
                + VehicleUpkeepProjection.projectedDailyTax(bobId.toString(), registry);
        assertEquals(20.0, aliceCost);
        assertEquals(40.0, bobCost);
        assertEquals(5, owners.lists);
        Said.told(alice, heading("20.00", "5.00", "15.00", "0h 10m"));
        Said.told(bob, heading("40.00", "10.00", "30.00", "0h 10m"));
        Said.nothing(carol);
        Said.nothing(loggingIn);
    }

    private static Player onlinePlayer(String name, UUID uuid) {
        Player player = mock(Player.class);
        when(player.getName()).thenReturn(name);
        when(player.getUniqueId()).thenReturn(uuid);
        return player;
    }

    @Test
    void hourlyDecaySparesADeadPayersVehicleWhileItWaitsForTheEstate() {
        UUID dead = UUID.randomUUID();
        UUID living = UUID.randomUUID();
        registry.register(new PlayerVehicleRecord(dead, "inherited", "ironclad", OwnershipMode.PERSONAL, null));
        registry.register(new PlayerVehicleRecord(living, "owned", "ironclad", OwnershipMode.PERSONAL, null));
        registry.register(new PlayerVehicleRecord(null, "orphan", "ironclad", OwnershipMode.PERSONAL, null));
        registry.register(new PlayerVehicleRecord(dead, "pooled", "ironclad", OwnershipMode.POOL, null));
        for (String vehicle : List.of("inherited", "owned", "orphan", "pooled", "unregistered")) store.markUnpaid(vehicle, 1L);
        CharacterRef deadRef = new CharacterRef(UUID.randomUUID(), dead);
        try (var members = mockStatic(net.tfminecraft.simplefactions.identity.Members.class, CALLS_REAL_METHODS);
             var estates = mockStatic(net.tfminecraft.tlibs.character.estate.Estates.class)) {
            members.when(() -> net.tfminecraft.simplefactions.identity.Members.info(anyString())).thenReturn(Optional.empty());
            members.when(() -> net.tfminecraft.simplefactions.identity.Members.info(dead.toString())).thenReturn(Optional.of(
                    new CharacterInfo(deadRef, "Dead", CharacterStatus.DEAD, null, Set.of(), 0, Instant.EPOCH)));
            estates.when(() -> net.tfminecraft.tlibs.character.estate.Estates.stateOf(dead))
                    .thenReturn(Optional.of(net.tfminecraft.tlibs.character.estate.EstateState.OPEN));
            service.tickHourlyDecay();
            assertEquals(Set.of("owned", "orphan", "pooled", "unregistered"),
                    decayApi.calls.stream().map(call -> call.uuid).collect(java.util.stream.Collectors.toSet()));
            assertTrue(store.isUnpaid("inherited"), "the marker stays until the recipient pays");
        }
    }

    @Test
    void hourlyDecaySparesAHeldRealmsVehicles() {
        registry.register(new PlayerVehicleRecord(null, "pooled", "ironclad", OwnershipMode.POOL, null));
        registry.register(new PlayerVehicleRecord(null, "berthed", "ironclad", OwnershipMode.INSTALLATION, null));
        store.markUnpaid("pooled", 1L);
        store.markUnpaid("berthed", 1L);
        Faction held = org.mockito.Mockito.mock(Faction.class);
        var handler = org.mockito.Mockito.mock(net.tfminecraft.simplefactions.objects.handler.GuildHandler.class);
        var main = org.mockito.Mockito.mock(net.tfminecraft.simplefactions.guild.Guild.class);
        org.mockito.Mockito.when(held.getId()).thenReturn("realm");
        org.mockito.Mockito.when(held.getGuildHandler()).thenReturn(handler);
        org.mockito.Mockito.when(handler.getGuild("realm")).thenReturn(main);
        org.mockito.Mockito.when(main.isHeld()).thenReturn(true);
        try (var pools = mockStatic(net.tfminecraft.simplefactions.vehicles.pool.FactionVehiclePoolService.class)) {
            pools.when(() -> net.tfminecraft.simplefactions.vehicles.pool.FactionVehiclePoolService.payingFaction(
                    org.mockito.ArgumentMatchers.argThat(row -> row != null && "pooled".equals(row.getVehicleUuid()))))
                    .thenReturn(held);
            service.tickHourlyDecay();
            assertEquals(Set.of("berthed"),
                    decayApi.calls.stream().map(call -> call.uuid).collect(java.util.stream.Collectors.toSet()));
            assertTrue(store.isUnpaid("pooled"));
        }
    }

    @Test
    void hourlyDecayDamagesUnpaidVehicles() {
        store.markUnpaid("vehicle-1", 1L);
        service.tickHourlyDecay();
        assertEquals(1, decayApi.calls.size());
        assertEquals("vehicle-1", decayApi.calls.get(0).uuid);
        assertEquals(UnpaidVehicleEffects.DEFAULT, decayApi.calls.get(0).effects);
    }

    @Test
    void hourlyDecayUsesEachVehicleTypesUnpaidEffectsAndSkipsTypesThatDoNotDecay() throws IOException {
        Path vehiclesYaml = tempDir.resolve("unpaid.yml");
        Files.writeString(vehiclesYaml, """
            categories:
              ships:
                ironclad:
                  upkeep: 20
                  size: 1
                sloop:
                  upkeep: 8
                  size: 1
            unpaid-effects:
              categories:
                ships:
                  min-health-percent: 10
              types:
                sloop:
                  hourly-damage-percent: 0
            """);
        VehiclesConfigLoader.load(vehiclesYaml.toFile());
        UUID owner = UUID.randomUUID();
        registry.register(new PlayerVehicleRecord(owner, "ship-1", "ironclad", OwnershipMode.PERSONAL, null));
        registry.register(new PlayerVehicleRecord(owner, "ship-2", "sloop", OwnershipMode.PERSONAL, null));
        store.markUnpaid("ship-1", 1L);
        store.markUnpaid("ship-2", 1L);

        service.tickHourlyDecay();

        assertEquals(1, decayApi.calls.size());
        assertEquals("ship-1", decayApi.calls.get(0).uuid);
        assertEquals(new UnpaidVehicleEffects(20, 10, Map.of(), true, true, true), decayApi.calls.get(0).effects);
    }















    private static Faction factionWithInstallation(String id, String installationId, Bank factionBank) {
        net.tfminecraft.simplefactions.installation.handler.InstallationHandler handler =
                mock(net.tfminecraft.simplefactions.installation.handler.InstallationHandler.class);
        when(handler.getById(installationId))
                .thenReturn(mock(net.tfminecraft.simplefactions.installation.Installation.class));
        Faction faction = mock(Faction.class);
        when(faction.getId()).thenReturn(id);
        when(faction.getBank()).thenReturn(factionBank);
        when(faction.getLeader()).thenReturn("Alice");
        when(faction.getInstallationHandler()).thenReturn(handler);
        return faction;
    }

    // Existing configuration identifies offline profiles by player name, not UUID.
    @SuppressWarnings("deprecation")
    private static MockedStatic<Bukkit> mockBukkit(String playerName, UUID playerUuid) {
        MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
        Server server = mock(Server.class);
        OfflinePlayer offline = mock(OfflinePlayer.class);
        when(offline.getUniqueId()).thenReturn(playerUuid);
        bukkit.when(Bukkit::getServer).thenReturn(server);
        bukkit.when(() -> Bukkit.getPlayerExact(playerName)).thenReturn(null);
        bukkit.when(() -> Bukkit.getOfflinePlayer(playerName)).thenReturn(offline);
        bukkit.when(() -> Bukkit.getPlayer(playerUuid)).thenReturn(null);
        return bukkit;
    }

    private static final class RecordingDecayApi implements VehicleHealthDecayApi {
        private final List<DecayCall> calls = new ArrayList<>();

        @Override
        public boolean unloadedDamage(String vehicleUuid, UnpaidVehicleEffects effects) {
            calls.add(new DecayCall(vehicleUuid, effects));
            return true;
        }
    }

    private record DecayCall(String uuid, UnpaidVehicleEffects effects) {}

    private static final class TestPlayerBank implements PlayerBank {
        private final Map<UUID, Double> balances = new HashMap<>();

        private final Map<String, UUID> names = new HashMap<>();

        void setBalance(UUID playerUuid, double balance) {
            balances.put(playerUuid, balance);
        }

        void remember(String playerName, UUID playerUuid) {
            names.put(playerName.toLowerCase(java.util.Locale.ROOT), playerUuid);
        }

        @Override
        public UUID resolve(String playerName) {
            if (playerName == null) {
                return null;
            }
            return names.get(playerName.toLowerCase(java.util.Locale.ROOT));
        }

        @Override
        public double getBankBalance(UUID playerUuid) {
            return balances.getOrDefault(playerUuid, 0.0);
        }
        public boolean withdrawFromBank(UUID playerUuid, double amount) {
            double balance = getBankBalance(playerUuid);
            if (balance < amount) {
                return false;
            }
            balances.put(playerUuid, balance - amount);
            return true;
        }
        public boolean depositToBank(UUID playerUuid, double amount) {
            if (playerUuid == null || amount <= 0.0) {
                return false;
            }
            balances.put(playerUuid, getBankBalance(playerUuid) + amount);
            return true;
        }
    }
}
