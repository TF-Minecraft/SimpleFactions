package net.tfminecraft.simplefactions.guild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import net.tfminecraft.simplefactions.testsupport.Said;
import org.junit.jupiter.api.extension.ExtendWith;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import org.bukkit.command.Command;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.managers.BankManager;
import net.tfminecraft.simplefactions.managers.CommandManager;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.testsupport.FactionDomainFixture;
import net.tfminecraft.simplefactions.testsupport.TestTreasuries;

@ExtendWith(Said.class)
class DisbandLeftoverBankTest {
    private FactionDomainFixture fixture;
    private TestCharacters characters;
    private Faction realm;
    private Guild smiths;
    private String rulerKey;
    private String guildLeaderKey;
    private Player rulerPlayer;
    private Player guildLeaderPlayer;
    private final List<String> logMessages = new ArrayList<>();
    private Handler logHandler;
    private org.mockito.MockedConstruction<net.tfminecraft.simplefactions.database.Database> databases;
    @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder;

    @BeforeEach
    void setUp() {
        fixture = new FactionDomainFixture();
        when(fixture.ui.plugin.getDataFolder()).thenReturn(folder.toFile());
        databases = org.mockito.Mockito.mockConstruction(net.tfminecraft.simplefactions.database.Database.class,
                (database, context) -> when(database.saveFactionDurably(org.mockito.ArgumentMatchers.any())).thenReturn(true));
        characters = TestCharacters.install();
        rulerKey = characters.character(UUID.randomUUID(), "King Aldric");
        guildLeaderKey = characters.character(UUID.randomUUID(), "Master Borin");
        realm = fixture.saved("realm", rulerKey);
        smiths = fixture.guild(realm, "smiths", guildLeaderKey);
        rulerPlayer = fixture.player("ruler");
        guildLeaderPlayer = fixture.player("borin");
        characters.play(rulerPlayer, rulerKey);
        characters.play(guildLeaderPlayer, guildLeaderKey);

        Logger logger = SimpleFactions.getInstance().getLogger();
        logHandler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record != null && record.getMessage() != null) {
                    logMessages.add(record.getMessage());
                }
            }
            @Override public void flush() {}
            @Override public void close() {}
        };
        logger.addHandler(logHandler);
    }

    @AfterEach
    void tearDown() {
        SimpleFactions.getInstance().getLogger().removeHandler(logHandler);
        HeldRealms.resetForTests();
        databases.close();
        fixture.close();
    }

    private boolean run(Player actor, String cmdName, String... args) {
        Command command = mock(Command.class);
        when(command.getName()).thenReturn(cmdName);
        return new CommandManager().onCommand(actor, command, cmdName, args);
    }

    @Test
    void guildDisbandWarnsWithoutConfirmThenBurnsAndLogsOnConfirm() {
        TestTreasuries.set(smiths.getBank(), 125.50);
        BankManager.banks.add(smiths.getBank());

        assertTrue(run(guildLeaderPlayer, "guild", "delete", "smiths"));
        assertEquals(java.util.List.of("Warning: " + Said.plain(smiths.getName())
                + " still has 125.50d in its bank! Disbanding will permanently forfeit this balance.",
                "Run /guild delete smiths confirm to disband anyway."), Said.all(guildLeaderPlayer));
        assertNotNull(realm.getGuildHandler().getGuild("smiths"));
        assertEquals(125.50, smiths.getBank().getWealth(), 1e-9);

        assertTrue(run(guildLeaderPlayer, "guild", "delete", "smiths", "confirm"));
        assertNull(realm.getGuildHandler().getGuild("smiths"));
        assertEquals(0.0, smiths.getBank().getWealth(), 1e-9);
        assertTrue(!BankManager.banks.contains(smiths.getBank()));
        assertTrue(logMessages.stream().anyMatch(m -> m.contains("[Disband] Guild smiths") && m.contains("125.50d")));
    }

    @Test
    void guildDisbandRejectsUnknownThirdArg() {
        TestTreasuries.set(smiths.getBank(), 10.0);

        assertTrue(run(guildLeaderPlayer, "guild", "delete", "smiths", "yes"));
        Said.part(guildLeaderPlayer, "/guild delete <guild id> [confirm]");
        assertNotNull(realm.getGuildHandler().getGuild("smiths"));
        assertEquals(10.0, smiths.getBank().getWealth(), 1e-9);
    }

    @Test
    void factionDisbandWarnsAcrossMainAndSubGuildBanksThenBurnsAndLogsOnConfirm() {
        TestTreasuries.set(realm.getBank(), 200.25);
        TestTreasuries.set(smiths.getBank(), 50.75);
        BankManager.banks.add(realm.getBank());
        BankManager.banks.add(smiths.getBank());

        assertTrue(run(rulerPlayer, "faction", "delete", "realm"));
        assertEquals(java.util.List.of("Warning: " + Said.plain(realm.getName())
                + " still has 251.00d in its banks! Disbanding will permanently forfeit this balance.",
                "Run /faction delete realm confirm to disband anyway."), Said.all(rulerPlayer));
        assertNotNull(FactionManager.getByString("realm"));
        assertEquals(200.25, realm.getBank().getWealth(), 1e-9);
        assertEquals(50.75, smiths.getBank().getWealth(), 1e-9);

        assertTrue(run(rulerPlayer, "faction", "delete", "realm", "confirm"));
        assertNull(FactionManager.getByString("realm"));
        assertEquals(0.0, realm.getBank().getWealth(), 1e-9);
        assertEquals(0.0, smiths.getBank().getWealth(), 1e-9);
        assertTrue(!BankManager.banks.contains(realm.getBank()));
        assertTrue(!BankManager.banks.contains(smiths.getBank()));
        assertTrue(logMessages.stream().anyMatch(m -> m.contains("[Disband] Faction realm") && m.contains("251.00d")));
    }

    @Test
    void coversDeleteTabCompletionForceDeleteAndBurnGuards() {
        TestTreasuries.set(realm.getBank(), 15.0);
        TestTreasuries.set(smiths.getBank(), 20.0);
        var tab = new net.tfminecraft.simplefactions.utils.TabCompletion();
        Command fCmd = mock(Command.class);
        when(fCmd.getName()).thenReturn("faction");
        Command gCmd = mock(Command.class);
        when(gCmd.getName()).thenReturn("guild");

        assertEquals(List.of("confirm"), tab.onTabComplete(rulerPlayer, fCmd, "faction", new String[] {"delete", "realm", "co"}));
        assertEquals(List.of("confirm"), tab.onTabComplete(guildLeaderPlayer, gCmd, "guild", new String[] {"delete", "smiths", "co"}));
        assertTrue(tab.onTabComplete(rulerPlayer, fCmd, "faction", new String[] {"delete", "realm", "no"}).isEmpty());
        assertTrue(tab.onTabComplete(guildLeaderPlayer, gCmd, "guild", new String[] {"delete", "smiths", "no"}).isEmpty());

        // Zero-wealth faction tab completion hits hasLeftoverBankWealth false branch.
        TestTreasuries.set(realm.getBank(), 0.0);
        TestTreasuries.set(smiths.getBank(), 0.0);
        assertTrue(tab.onTabComplete(rulerPlayer, fCmd, "faction", new String[] {"delete", "realm", "co"}).isEmpty());
        TestTreasuries.set(realm.getBank(), 15.0);
        TestTreasuries.set(smiths.getBank(), 20.0);

        // Burn returning false aborts both faction delete and forcedelete.
        try (var actions = org.mockito.Mockito.mockStatic(net.tfminecraft.simplefactions.economy.TreasuryActions.class)) {
            actions.when(() -> net.tfminecraft.simplefactions.economy.TreasuryActions.burn(
                    org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyMap()))
                    .thenReturn(false);
            assertTrue(run(rulerPlayer, "faction", "delete", "realm", "confirm"));
            assertNotNull(FactionManager.getByString("realm"));
            when(rulerPlayer.hasPermission("simplefactions.admin")).thenReturn(true);
            assertTrue(run(rulerPlayer, "faction", "forcedelete", "realm", "confirm"));
            assertNotNull(FactionManager.getByString("realm"));
            when(rulerPlayer.hasPermission("simplefactions.admin")).thenReturn(false);
        }

        // Invalid 3rd arg on faction delete.
        assertTrue(run(rulerPlayer, "faction", "delete", "realm", "nope"));
        Said.part(rulerPlayer, "/faction delete <faction id> [confirm]");

        // Burn guards: empty map, non-positive entries, economy offline.
        assertTrue(net.tfminecraft.simplefactions.economy.TreasuryActions.burn(rulerPlayer, "empty", java.util.Map.of()));
        assertTrue(net.tfminecraft.simplefactions.economy.TreasuryActions.burn(rulerPlayer, "zero", java.util.Map.of(smiths, 0.0)));
        net.tfminecraft.simplefactions.economy.EconomyRuntime.failClosed(new RuntimeException("test"));
        assertTrue(run(rulerPlayer, "faction", "delete", "realm", "confirm"));
        Said.part(rulerPlayer, "treasury is not ready");
        assertTrue(run(guildLeaderPlayer, "guild", "delete", "smiths", "confirm"));
        assertNotNull(FactionManager.getByString("realm"));

        // Admin forcedelete when economy is offline logs unburned and deletes faction.
        when(rulerPlayer.hasPermission("simplefactions.admin")).thenReturn(true);
        assertTrue(run(rulerPlayer, "faction", "forcedelete", "realm", "confirm"));
        assertNull(FactionManager.getByString("realm"));
        assertTrue(logMessages.stream().anyMatch(m -> m.contains("left unburned in ledger")));
        net.tfminecraft.simplefactions.economy.EconomyRuntime.recovered();
    }

    @Test
    void forceDeleteWithReadyEconomyBurnsLeftoverBalances() {
        TestTreasuries.set(realm.getBank(), 40.0);
        when(rulerPlayer.hasPermission("simplefactions.admin")).thenReturn(true);
        assertTrue(run(rulerPlayer, "faction", "forcedelete", "realm", "confirm"));
        assertNull(FactionManager.getByString("realm"));
        assertEquals(0.0, realm.getBank().getWealth(), 1e-9);
        assertTrue(logMessages.stream().anyMatch(m -> m.contains("[Disband] Faction realm") && m.contains("40.00d forfeited")));
    }
}
