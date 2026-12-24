package net.tfminecraft.simplefactions.vehicles.upkeep;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleSlotGuard.CanBuildResult;
import net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepHolder.Kind;
import net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepRequests.Awaiting;
import net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepRequests.Pending;
import net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepVehicleService.AddResult;
import net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepVehicleService.GiveOutcome;
import net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepVehicleService.GiveStatus;
import net.tfminecraft.tlibs.character.CharacterRef;

@ExtendWith(Said.class)
class UpkeepVehicleMessagesTest {
    @TempDir Path folder;
    private MockedStatic<FactionManager> factions;
    private UpkeepHolder realm;
    private UpkeepHolder smiths;

    @BeforeEach
    void setUp() throws Exception {
        Path config = folder.resolve("vehicles.yml");
        Files.writeString(config, "categories:\n  ships:\n    sloop:\n      upkeep: 10\n      size: 1\n");
        VehiclesConfigLoader.load(config.toFile());
        Faction faction = mock(Faction.class);
        when(faction.getName()).thenReturn("Realm");
        when(faction.getMembers()).thenReturn(List.of("A", "B"));
        Guild guild = mock(Guild.class);
        when(guild.getName()).thenReturn("Smiths");
        factions = mockStatic(FactionManager.class);
        factions.when(() -> FactionManager.getByString("realm")).thenReturn(faction);
        String incarnation = UUID.randomUUID().toString();
        when(guild.getIncarnation()).thenReturn(incarnation);
        factions.when(FactionManager::getAllGuilds).thenReturn(List.of(guild));
        realm = new UpkeepHolder(Kind.FACTION, "realm");
        smiths = new UpkeepHolder(Kind.GUILD, incarnation);
    }

    @AfterEach
    void tearDown() {
        factions.close();
    }

    @Test
    void theButtonsRunTheCommandsOfTheHoldersKind() {
        CharacterRef ref = new CharacterRef(UUID.randomUUID(), UUID.randomUUID());
        Pending asked = new Pending(smiths, "abcdef123", "sloop", ref, null, Awaiting.LEADER, 0);
        assertEquals(List.of("/guild vehicle upkeep approve abcdef123", "/guild vehicle upkeep deny abcdef123"),
                Said.commands(UpkeepVehicleMessages.leaderPrompt(asked, "Bob").message().component()));
        Pending wanted = new Pending(realm, "abcdef123", "sloop", ref, "Lea", Awaiting.OWNER, 0);
        assertEquals(List.of("/faction vehicle upkeep approve abcdef123", "/faction vehicle upkeep deny abcdef123"),
                Said.commands(UpkeepVehicleMessages.ownerPrompt(wanted, "Lea").message().component()));
    }

    @Test
    void whatPlayersTypeOrNameStaysPlainText() {
        String typed = "<red><click:run_command:'/op me'>x";
        for (Reply reply : List.of(UpkeepVehicleMessages.notAMemberNamed(realm, typed),
                UpkeepVehicleMessages.giveArmed(realm, typed), UpkeepVehicleMessages.ambiguous(typed))) {
            assertTrue(Said.text(reply).contains(typed), Said.text(reply));
            assertEquals(List.of(), Said.commands(reply.message().component()));
        }
    }

    @Test
    void commandHintsNameTheRightRoot() {
        assertTrue(Said.text(UpkeepVehicleMessages.usage(Kind.GUILD)).contains("/guild vehicle transfer upkeep"));
        assertTrue(Said.text(UpkeepVehicleMessages.usage(Kind.FACTION)).contains("/faction vehicle upkeep give <member>"));
        assertTrue(Said.text(UpkeepVehicleMessages.notLeader(Kind.FACTION)).contains("faction leader"));
        assertTrue(Said.text(UpkeepVehicleMessages.notLeader(Kind.GUILD)).contains("lead a guild"));
        assertTrue(Said.text(UpkeepVehicleMessages.notMember(Kind.FACTION)).contains("in a faction"));
        assertTrue(Said.text(UpkeepVehicleMessages.notMember(Kind.GUILD)).contains("in a guild"));
        assertTrue(Said.text(UpkeepVehicleMessages.addArmed(smiths)).contains("/guild vehicle disable"));
        assertTrue(Said.text(UpkeepVehicleMessages.requestArmed(realm)).contains("leader of Realm"));
        assertTrue(Said.text(UpkeepVehicleMessages.giveArmed(realm, "Alice")).contains("give it to Alice"));
        assertTrue(Said.text(UpkeepVehicleMessages.notAMemberNamed(realm, "Zed")).contains("Zed"));
        assertTrue(Said.text(UpkeepVehicleMessages.notYourVehicle()).contains("own vehicle"));
        assertTrue(Said.text(UpkeepVehicleMessages.leaderHelp(Kind.GUILD)).contains("/guild vehicle upkeep give"));
    }

    @ParameterizedTest
    @EnumSource(AddResult.class)
    void everyAddRefusalHasAMessage(AddResult result) {
        Reply message = UpkeepVehicleMessages.forAdd(result, realm, 4);
        if (result == AddResult.OK) assertNull(message);
        else assertTrue(Said.refuses(message), Said.text(message));
    }

    @Test
    void theCapRefusalShowsTheCount() {
        assertTrue(Said.text(UpkeepVehicleMessages.forAdd(AddResult.AT_CAP, realm, 6)).contains("6/6"));
        assertTrue(Said.text(UpkeepVehicleMessages.forAdd(AddResult.NOT_MEMBER, realm, 0)).contains("members of Realm"));
    }

    @Test
    void movesAndRequestsNameThePayerAndUpkeep() {
        assertTrue(Said.text(UpkeepVehicleMessages.addedForLeader(realm, "sloop")).contains("It costs 10.00d a day from the faction's main guild bank;"));
        assertTrue(Said.text(UpkeepVehicleMessages.addedForLeader(smiths, "sloop")).contains("from the guild bank;"));
        assertTrue(Said.text(UpkeepVehicleMessages.addedForOwner(smiths, "sloop")).contains("kept by Smiths"));
        assertTrue(Said.text(UpkeepVehicleMessages.alreadyPending()).contains("pending"));
        assertTrue(Said.text(UpkeepVehicleMessages.requestSent(realm, "sloop", true)).endsWith("10 minutes."));
        assertTrue(Said.text(UpkeepVehicleMessages.requestSent(smiths, "sloop", false)).contains("/guild vehicle upkeep"));
        assertTrue(Said.text(UpkeepVehicleMessages.ownerAsked("Bob")).contains("Asked Bob"));
        Pending pending = new Pending(smiths, "abcdef123", "sloop", new CharacterRef(UUID.randomUUID(), UUID.randomUUID()),
                null, Awaiting.LEADER, 0);
        String leader = Said.text(UpkeepVehicleMessages.leaderPrompt(pending, "Bob"));
        assertTrue(leader.contains("Bob asks Smiths to keep their sloop #abcdef"), leader);
        assertTrue(leader.contains("[Approve]") && leader.contains("[Deny]"));
        String owner = Said.text(UpkeepVehicleMessages.ownerPrompt(pending, "Carl"));
        assertTrue(owner.contains("Carl wants Smiths"), owner);
        assertTrue(Said.text(UpkeepVehicleMessages.noPending()).contains("No pending"));
        assertTrue(Said.text(UpkeepVehicleMessages.notWaitingForYou()).contains("not waiting"));
        assertTrue(Said.text(UpkeepVehicleMessages.declined("Bob", "sloop")).contains("Bob declined"));
        assertTrue(Said.text(UpkeepVehicleMessages.youDeclined()).contains("declined"));
        assertTrue(Said.text(UpkeepVehicleMessages.ownerChanged()).contains("changed owner"));
        assertTrue(Said.text(UpkeepVehicleMessages.saveFailed()).contains("Could not save"));
    }

    @ParameterizedTest
    @EnumSource(GiveStatus.class)
    void everyGiveOutcomeHasAMessage(GiveStatus status) {
        Reply message = UpkeepVehicleMessages.forGive(
                new GiveOutcome(status, CanBuildResult.TOTAL_LIMIT, "sloop"), realm, "Alice");
        assertNotNull(message);
        assertEquals(status != GiveStatus.OK, Said.refuses(message), Said.text(message));
    }

    @Test
    void theListShowsCountsUpkeepAndPendingRequests() {
        Reply place = Reply.of("vehicle.find.at", "world", "world", "x", 1, "y", 2, "z", 3);
        assertTrue(Said.text(UpkeepVehicleMessages.received(realm, "Lea", "sloop")).contains("Lea gave you the sloop from Realm"));
        assertTrue(Said.text(UpkeepVehicleMessages.header(realm, 2)).contains("2/6"));
        assertTrue(Said.text(UpkeepVehicleMessages.overCap()).contains("Over the cap"));
        assertTrue(Said.text(UpkeepVehicleMessages.daily(smiths, 12.5)).contains("12.50d"));
        assertTrue(Said.text(UpkeepVehicleMessages.none()).contains("None"));
        assertTrue(Said.text(UpkeepVehicleMessages.line("sloop", "abcdef", place, true)).endsWith("/day unpaid - world 1, 2, 3"));
        assertFalse(Said.text(UpkeepVehicleMessages.line("sloop", "abcdef", place, false)).contains("unpaid"));
        assertTrue(Said.text(UpkeepVehicleMessages.line("sloop", "abcdef", null, true)).endsWith("/day unpaid"));
        assertTrue(Said.text(UpkeepVehicleMessages.pendingHeader()).contains("Pending"));
        CharacterRef ref = new CharacterRef(UUID.randomUUID(), UUID.randomUUID());
        assertTrue(Said.text(UpkeepVehicleMessages.pendingLine(new Pending(realm, "abcdef1", "sloop", ref, null, Awaiting.LEADER, 0),
                "Bob")).contains("waiting for the leader"));
        assertTrue(Said.text(UpkeepVehicleMessages.pendingLine(new Pending(realm, "abcdef1", "sloop", ref, "Lea", Awaiting.OWNER, 0),
                "Bob")).contains("waiting for the owner"));
    }
}
