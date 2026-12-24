package net.tfminecraft.simplefactions.guild.income;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import net.tfminecraft.simplefactions.testsupport.Said;
import org.junit.jupiter.api.extension.ExtendWith;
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

@ExtendWith(Said.class)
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
        Said.worked(guildLeaderPlayer, Said.plain(realm.getName()) + " donated 125.50d to " + Said.plain(smiths.getName()) + "'s bank.");
        assertEquals(java.util.List.of("============[Bank Report]==============",
                "Donated to " + Said.plain(smiths.getName()) + ": 125.50d", "New Faction Balance: 374.50d",
                "New Guild Balance: 175.50d", "====================================="), Said.all(rulerPlayer));
    }

    @Test
    void rejectsInsufficientFundsInvalidAmountsNonLeaderBaseGuildAndForeignGuild() {
        assertTrue(run(rulerPlayer, "donate", "smiths", "600"));
        Said.part(rulerPlayer, "Not enough funds");

        assertTrue(run(rulerPlayer, "donate", "smiths", "0"));
        assertTrue(run(rulerPlayer, "donate", "smiths", "-5"));
        assertTrue(run(rulerPlayer, "donate", "smiths", "1.005"));

        assertTrue(run(rulerPlayer, "donate", "realm", "10"));
        Said.part(rulerPlayer, "own base guild");

        assertTrue(run(memberPlayer, "donate", "smiths", "10"));
        Said.part(memberPlayer, "faction leader");

        Faction other = fixture.saved("other", characters.character(UUID.randomUUID(), "Other King"));
        Guild foreign = fixture.guild(other, "masons", characters.character(UUID.randomUUID(), "Mason Lead"));
        assertTrue(run(rulerPlayer, "donate", "masons", "10"));
        Said.part(rulerPlayer, "not a guild in your faction");

        assertFalse(FactionGuildDonation.donate(rulerPlayer, realm.getOrCreateMainGuild(), foreign, 10));
        assertFalse(FactionGuildDonation.donate(null, realm.getOrCreateMainGuild(), smiths, 10));
        assertFalse(FactionGuildDonation.donate(rulerPlayer, smiths, smiths, 10));
        assertFalse(FactionGuildDonation.donate(rulerPlayer, realm.getOrCreateMainGuild(), realm.getOrCreateMainGuild(), 10));
        assertFalse(FactionGuildDonation.donate(rulerPlayer, realm.getOrCreateMainGuild(), smiths, 0));
        assertFalse(FactionGuildDonation.donate(rulerPlayer, realm.getOrCreateMainGuild(), smiths, 600));

        // Command edge cases: usage, unknown guild, missing banks.
        assertTrue(run(rulerPlayer, "donate", "smiths"));
        Said.part(rulerPlayer, "Usage:");
        assertTrue(run(rulerPlayer, "donate", "missing", "10"));
        Said.part(rulerPlayer, "No guild by the id missing");

        var savedGuildBank = smiths.getBank();
        smiths.setBank(null);
        assertTrue(run(rulerPlayer, "donate", "smiths", "10"));
        Said.part(rulerPlayer, "has not established a bank");
        assertFalse(FactionGuildDonation.donate(rulerPlayer, realm.getOrCreateMainGuild(), smiths, 10));
        smiths.setBank(savedGuildBank);

        var savedFactionBank = realm.getOrCreateMainGuild().getBank();
        realm.getOrCreateMainGuild().setBank(null);
        assertTrue(run(rulerPlayer, "donate", "smiths", "10"));
        Said.part(rulerPlayer, "Your faction has not established a bank");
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
