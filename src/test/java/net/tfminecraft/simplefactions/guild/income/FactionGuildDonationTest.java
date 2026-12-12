package net.tfminecraft.simplefactions.guild.income;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.bukkit.command.Command;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.TestCharacters;
import net.tfminecraft.simplefactions.managers.CommandManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.testsupport.FactionDomainFixture;
import net.tfminecraft.simplefactions.testsupport.TestTreasuries;

class FactionGuildDonationTest {
    private FactionDomainFixture fixture;
    private TestCharacters characters;
    private Faction realm;
    private Guild smiths;
    private Player rulerPlayer;
    private Player guildLeaderPlayer;
    private Player memberPlayer;

    @BeforeEach
    void setUp() {
        fixture = new FactionDomainFixture();
        characters = TestCharacters.install();
        String rulerKey = characters.character(UUID.randomUUID(), "King Aldric");
        String guildLeaderKey = characters.character(UUID.randomUUID(), "Master Borin");
        String memberKey = characters.character(UUID.randomUUID(), "Citizen Cora");

        realm = fixture.saved("realm", rulerKey);
        realm.addMember(memberKey);
        smiths = fixture.guild(realm, "smiths", guildLeaderKey);
        TestTreasuries.set(realm.getBank(), 500.0);
        TestTreasuries.set(smiths.getBank(), 50.0);

        rulerPlayer = fixture.player("ruler");
        guildLeaderPlayer = fixture.player("borin");
        memberPlayer = fixture.player("cora");
        characters.play(rulerPlayer, rulerKey);
        characters.play(guildLeaderPlayer, guildLeaderKey);
        characters.play(memberPlayer, memberKey);
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    private boolean run(Player actor, String... args) {
        Command command = mock(Command.class);
        when(command.getName()).thenReturn("faction");
        return new CommandManager().onCommand(actor, command, "faction", args);
    }

    @Test
    void factionLeaderDonatesToMemberGuildUpdatesBalancesAndLedger() {
        assertTrue(run(rulerPlayer, "donate", "smiths", "125.50"));

        assertEquals(374.50, realm.getBank().getWealth(), 1e-9);
        assertEquals(175.50, smiths.getBank().getWealth(), 1e-9);
        assertEquals(125.50, smiths.getLedger().getHistory().getDepositsToday().get(realm.getName()), 1e-9);
        verify(guildLeaderPlayer).sendMessage(contains("125.50d"));
    }

    @Test
    void rejectsInsufficientFundsInvalidAmountsNonLeaderBaseGuildAndForeignGuild() {
        assertTrue(run(rulerPlayer, "donate", "smiths", "600"));
        verify(rulerPlayer).sendMessage(contains("Not enough funds"));

        assertTrue(run(rulerPlayer, "donate", "smiths", "0"));
        assertTrue(run(rulerPlayer, "donate", "smiths", "-5"));
        assertTrue(run(rulerPlayer, "donate", "smiths", "1.005"));

        assertTrue(run(rulerPlayer, "donate", "realm", "10"));
        verify(rulerPlayer).sendMessage(contains("own base guild"));

        assertTrue(run(memberPlayer, "donate", "smiths", "10"));
        verify(memberPlayer).sendMessage(contains("faction leader"));

        Faction other = fixture.saved("other", characters.character(UUID.randomUUID(), "Other King"));
        Guild foreign = fixture.guild(other, "masons", characters.character(UUID.randomUUID(), "Mason Lead"));
        assertTrue(run(rulerPlayer, "donate", "masons", "10"));
        verify(rulerPlayer).sendMessage(contains("not a guild in your faction"));

        assertFalse(FactionGuildDonation.donate(rulerPlayer, realm.getOrCreateMainGuild(), foreign, 10));
        assertFalse(FactionGuildDonation.donate(null, realm.getOrCreateMainGuild(), smiths, 10));
        assertFalse(FactionGuildDonation.donate(rulerPlayer, smiths, smiths, 10));
        assertFalse(FactionGuildDonation.donate(rulerPlayer, realm.getOrCreateMainGuild(), realm.getOrCreateMainGuild(), 10));
        assertFalse(FactionGuildDonation.donate(rulerPlayer, realm.getOrCreateMainGuild(), smiths, 0));
        assertFalse(FactionGuildDonation.donate(rulerPlayer, realm.getOrCreateMainGuild(), smiths, 600));

        // Command edge cases: usage, unknown guild, missing banks.
        assertTrue(run(rulerPlayer, "donate", "smiths"));
        verify(rulerPlayer).sendMessage(contains("Usage:"));
        assertTrue(run(rulerPlayer, "donate", "missing", "10"));
        verify(rulerPlayer).sendMessage(contains("No guild by the id missing"));

        var savedGuildBank = smiths.getBank();
        smiths.setBank(null);
        assertTrue(run(rulerPlayer, "donate", "smiths", "10"));
        verify(rulerPlayer).sendMessage(contains("has not established a bank"));
        assertFalse(FactionGuildDonation.donate(rulerPlayer, realm.getOrCreateMainGuild(), smiths, 10));
        smiths.setBank(savedGuildBank);

        var savedFactionBank = realm.getOrCreateMainGuild().getBank();
        realm.getOrCreateMainGuild().setBank(null);
        assertTrue(run(rulerPlayer, "donate", "smiths", "10"));
        verify(rulerPlayer).sendMessage(contains("Your faction has not established a bank"));
        realm.getOrCreateMainGuild().setBank(savedFactionBank);

        // TreasuryActions guards when economy is not ready or invalid args.
        net.tfminecraft.simplefactions.economy.EconomyRuntime.failClosed(new RuntimeException("test"));
        assertTrue(run(rulerPlayer, "donate", "smiths", "10"));
        assertFalse(net.tfminecraft.simplefactions.economy.TreasuryActions.donateToGuild(
                rulerPlayer, realm.getOrCreateMainGuild(), smiths, 10));
        net.tfminecraft.simplefactions.economy.EconomyRuntime.recovered();

        assertFalse(net.tfminecraft.simplefactions.economy.TreasuryActions.donateToGuild(
                null, realm.getOrCreateMainGuild(), smiths, 10));
        assertFalse(net.tfminecraft.simplefactions.economy.TreasuryActions.donateToGuild(
                memberPlayer, realm.getOrCreateMainGuild(), smiths, 10));
        assertFalse(net.tfminecraft.simplefactions.economy.TreasuryActions.donateToGuild(
                rulerPlayer, realm.getOrCreateMainGuild(), foreign, 10));
        assertFalse(net.tfminecraft.simplefactions.economy.TreasuryActions.donateToGuild(
                rulerPlayer, realm.getOrCreateMainGuild(), smiths, -1));
        assertFalse(net.tfminecraft.simplefactions.economy.TreasuryActions.donateToGuild(
                rulerPlayer, realm.getOrCreateMainGuild(), smiths, 999));

        assertEquals(500.0, realm.getBank().getWealth(), 1e-9);
        assertEquals(50.0, smiths.getBank().getWealth(), 1e-9);
        assertTrue(smiths.getLedger().getHistory().getDepositsToday().isEmpty());
    }
}
