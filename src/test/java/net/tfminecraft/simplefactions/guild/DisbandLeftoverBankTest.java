package net.tfminecraft.simplefactions.guild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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

    @BeforeEach
    void setUp() {
        fixture = new FactionDomainFixture();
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
        verify(guildLeaderPlayer).sendMessage(contains("125.50d"));
        verify(guildLeaderPlayer).sendMessage(contains("/guild delete smiths confirm"));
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
        verify(guildLeaderPlayer).sendMessage(contains("/guild delete <guild id> [confirm]"));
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
        verify(rulerPlayer).sendMessage(contains("251.00d"));
        verify(rulerPlayer).sendMessage(contains("/faction delete realm confirm"));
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
}
