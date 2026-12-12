package net.tfminecraft.simplefactions.guild;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.bukkit.command.Command;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;

import net.tfminecraft.simplefactions.database.Database;
import net.tfminecraft.simplefactions.managers.CommandManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.testsupport.FactionDomainFixture;

class GuildAssignmentsTest {
    private FactionDomainFixture fixture;
    private TestCharacters characters;
    private MockedConstruction<Database> databases;
    private String ruler;
    private String smithLeader;
    private String offlineMember;
    private String onlineMember;
    private Faction realm;
    private Guild smiths;
    private Guild bakers;
    private Player rulerPlayer;
    private Player onlineMemberPlayer;
    private int saveFailures;

    @BeforeEach
    void setUp() {
        fixture = new FactionDomainFixture();
        characters = TestCharacters.install();
        databases = mockConstruction(Database.class,
                (db, ctx) -> when(db.saveFactionDurably(any())).thenAnswer(inv -> saveFailures-- <= 0));
        ruler = characters.character(UUID.randomUUID(), "Queen Ada");
        smithLeader = characters.character(UUID.randomUUID(), "Master Borin");
        offlineMember = characters.character(UUID.randomUUID(), "Offline Cora");
        onlineMember = characters.character(UUID.randomUUID(), "Online Dax");
        String bakerLeader = characters.character(UUID.randomUUID(), "Chef Eve");

        realm = fixture.saved("realm", ruler);
        realm.addMember(offlineMember);
        realm.addMember(onlineMember);
        smiths = fixture.guild(realm, "smiths", smithLeader);
        bakers = fixture.guild(realm, "bakers", bakerLeader);

        rulerPlayer = fixture.player("ruler");
        onlineMemberPlayer = fixture.player("dax");
        characters.play(rulerPlayer, ruler);
        characters.play(onlineMemberPlayer, onlineMember);
    }

    @AfterEach
    void tearDown() {
        databases.close();
        fixture.close();
    }

    private boolean run(Player actor, String... args) {
        Command command = mock(Command.class);
        when(command.getName()).thenReturn("faction");
        return new CommandManager().onCommand(actor, command, "faction", args);
    }

    @Test
    void leaderAssignsOfflineMemberWithSpacedNameIntoGuildAndBetweenGuilds() {
        assertTrue(run(rulerPlayer, "assign", "smiths", "Offline", "Cora"));
        assertTrue(smiths.isMember(offlineMember));
        assertFalse(realm.getOrCreateMainGuild().isMember(offlineMember));
        verify(rulerPlayer).sendMessage(contains("Assigned Offline Cora"));

        assertTrue(run(rulerPlayer, "assign", "bakers", "Offline", "Cora"));
        assertTrue(bakers.isMember(offlineMember));
        assertFalse(smiths.isMember(offlineMember));
    }

    @Test
    void leaderAssignsOnlineMemberAndNotifiesThem() {
        assertTrue(run(rulerPlayer, "assign", "smiths", "Online", "Dax"));
        assertTrue(smiths.isMember(onlineMember));
        verify(onlineMemberPlayer).sendMessage(contains("assigned you to"));
    }

    @Test
    void rejectsNonLeaderOtherFactionGuildLeaderDeadAndFactionLeader() {
        assertTrue(run(onlineMemberPlayer, "assign", "smiths", "Offline", "Cora"));
        verify(onlineMemberPlayer).sendMessage(contains("Only a faction leader"));

        String otherLeader = characters.character(UUID.randomUUID(), "Other King");
        Faction other = fixture.saved("other", otherLeader);
        fixture.guild(other, "masons", characters.character(UUID.randomUUID(), "Mason Lead"));
        assertTrue(run(rulerPlayer, "assign", "masons", "Offline", "Cora"));
        verify(rulerPlayer).sendMessage(contains("not a guild in your faction"));

        assertTrue(run(rulerPlayer, "assign", "bakers", "Master", "Borin"));
        verify(rulerPlayer).sendMessage(contains("cannot be moved to another guild"));
        assertTrue(smiths.isMember(smithLeader));
        assertFalse(bakers.isMember(smithLeader));

        assertTrue(run(rulerPlayer, "assign", "smiths", "Queen", "Ada"));
        verify(rulerPlayer).sendMessage(contains("faction leader cannot be assigned"));

        characters.kill(offlineMember);
        assertTrue(run(rulerPlayer, "assign", "smiths", "Offline", "Cora"));
        verify(rulerPlayer).sendMessage(contains("is not alive"));
    }

    @Test
    void rollsBackMembershipWhenDurableSaveFails() {
        saveFailures = 1;
        assertTrue(run(rulerPlayer, "assign", "smiths", "Offline", "Cora"));
        verify(rulerPlayer).sendMessage(contains("Could not save"));
        assertFalse(smiths.isMember(offlineMember));
        assertTrue(realm.getOrCreateMainGuild().isMember(offlineMember));
    }
}
