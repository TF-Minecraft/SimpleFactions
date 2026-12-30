package net.tfminecraft.simplefactions.managers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedConstruction;

import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompany;
import net.tfminecraft.simplefactions.database.Database;
import net.tfminecraft.simplefactions.economy.TreasuryActions;
import net.tfminecraft.simplefactions.events.FactionDeleteEvent;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.HeldRealms;
import net.tfminecraft.simplefactions.guild.TestCharacters;
import net.tfminecraft.simplefactions.inactivity.InactivityService;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.testsupport.FactionDomainFixture;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.testsupport.TestTreasuries;
import net.tfminecraft.simplefactions.utils.Permissions;

/** Staff can delete any faction at peace, from the game or the console, after a confirmation. */
@ExtendWith(Said.class)
class StaffFactionDeleteTest {
    @TempDir Path folder;
    private FactionDomainFixture fixture;
    private TestCharacters characters;
    private MockedConstruction<Database> databases;
    private boolean saves = true;
    private Faction failFor;
    private Faction realm;
    private Guild smiths;
    private String ruler;
    private String smith;
    private Player staff;

    @BeforeEach
    void setUp() throws Exception {
        fixture = new FactionDomainFixture();
        when(fixture.ui.plugin.getDataFolder()).thenReturn(folder.toFile());
        databases = mockConstruction(Database.class,
                (database, context) -> when(database.saveFactionDurably(any())).thenAnswer(call -> saves && call.getArgument(0) != failFor));
        characters = TestCharacters.install();
        ruler = characters.character(UUID.randomUUID(), "Queen Ada");
        smith = characters.character(UUID.randomUUID(), "Master Borin");
        realm = fixture.saved("realm", ruler);
        smiths = fixture.guild(realm, "smiths", smith);
        staff = fixture.player("staff");
        when(staff.hasPermission(Permissions.Permission_Admin)).thenReturn(true);
        Files.createDirectories(folder.resolve("Data"));
        Files.writeString(folder.resolve("Data/realm.json"), "{}");
    }

    @AfterEach
    void tearDown() {
        HeldRealms.resetForTests();
        databases.close();
        fixture.close();
    }

    private boolean run(CommandSender sender, String... args) {
        Command command = mock(Command.class);
        when(command.getName()).thenReturn("faction");
        return new CommandManager().onCommand(sender, command, "faction", args);
    }

    @Test
    void withoutConfirmItOnlySaysWhatWouldBeLost() {
        TestTreasuries.set(realm.getBank(), 40.0);
        TestTreasuries.set(smiths.getBank(), 2.5);
        int members = realm.getMembers().size();

        assertTrue(run(staff, "forcedelete", "realm"));

        Said.part(staff, members + " members");
        Said.part(staff, "42.50d");
        Said.part(staff, "/faction forcedelete realm confirm");
        assertSame(realm, FactionManager.getByString("realm"));
        assertEquals(40.0, realm.getBank().getWealth(), 1e-9);
    }

    @Test
    void theConsoleDeletesAFactionWithItsMoneyFileAndAgreements() {
        TestTreasuries.set(realm.getBank(), 40.0);
        TestTreasuries.set(smiths.getBank(), 2.5);
        BankManager.banks.add(realm.getBank());
        BankManager.banks.add(smiths.getBank());
        MercenaryCompany company = mock(MercenaryCompany.class);
        smiths.setCompany(company);
        Faction other = fixture.saved("other", characters.character(UUID.randomUUID(), "Bo Reed"));
        fixture.subject(other, realm);
        ConsoleCommandSender console = mock(ConsoleCommandSender.class);
        when(console.getName()).thenReturn("CONSOLE");
        when(console.hasPermission(Permissions.Permission_Admin)).thenReturn(true);

        assertTrue(run(console, "forcedelete", "realm", "CONFIRM"));

        assertNull(FactionManager.getByString("realm"));
        assertFalse(Files.exists(folder.resolve("Data/realm.json")));
        assertEquals(0.0, realm.getBank().getWealth(), 1e-9);
        assertEquals(0.0, smiths.getBank().getWealth(), 1e-9);
        assertFalse(BankManager.banks.contains(realm.getBank()));
        assertFalse(BankManager.banks.contains(smiths.getBank()));
        assertFalse(other.getRelations().containsKey("realm"));
        verify(company).disband();
    }

    @Test
    void deletingSomeoneElsesFactionAlsoAsksStaffToConfirm() {
        assertTrue(run(staff, "delete", "realm"));
        Said.part(staff, "/faction forcedelete realm confirm");
        assertSame(realm, FactionManager.getByString("realm"));

        assertTrue(run(staff, "delete", "realm", "confirm"));
        assertNull(FactionManager.getByString("realm"));
    }

    @Test
    void itRefusesStrangersWrongUsageAndUnknownFactions() {
        Player stranger = fixture.player("stranger");
        assertTrue(run(stranger, "forcedelete", "realm", "confirm"));
        Said.part(stranger, "do not have access");
        for (String[] args : List.of(new String[] {"forcedelete"}, new String[] {"forcedelete", "realm", "yes"},
                new String[] {"forcedelete", "realm", "confirm", "now"})) {
            assertTrue(run(staff, args));
        }
        assertEquals(java.util.Collections.nCopies(3, "Usage: /faction forcedelete <faction> [confirm]"), Said.all(staff));
        assertTrue(run(staff, "forcedelete", "missing"));
        Said.part(staff, "missing");
        assertSame(realm, FactionManager.getByString("realm"));
    }

    @Test
    void aFactionAtWarIsKept() {
        try (var wars = mockStatic(WarManager.class, CALLS_REAL_METHODS)) {
            wars.when(() -> WarManager.isAtWar(realm)).thenReturn(true);
            assertTrue(run(staff, "forcedelete", "realm", "confirm"));
        }
        Said.part(staff, "at war");
        assertSame(realm, FactionManager.getByString("realm"));
    }

    @Test
    void aCancelledDeletionOrAnUnpaidBankChangesNothing() {
        TestTreasuries.set(realm.getBank(), 40.0);
        PluginManager real = Bukkit.getPluginManager();
        PluginManager cancelling = mock(PluginManager.class);
        doAnswer(call -> {
            if (call.getArgument(0) instanceof FactionDeleteEvent event) event.setCancelled(true);
            return null;
        }).when(cancelling).callEvent(any());
        when(Bukkit.getPluginManager()).thenReturn(cancelling);
        assertTrue(run(staff, "forcedelete", "realm", "confirm"));
        assertSame(realm, FactionManager.getByString("realm"));

        when(Bukkit.getPluginManager()).thenReturn(real);
        try (var treasury = mockStatic(TreasuryActions.class)) {
            assertTrue(run(staff, "forcedelete", "realm", "confirm"));
        }
        Said.part(staff, "nothing was deleted");
        assertSame(realm, FactionManager.getByString("realm"));
        assertEquals(40.0, realm.getBank().getWealth(), 1e-9);
        assertFalse(HeldRealms.isClosing(realm), "it stays open");
    }

    @Test
    void aFactionThatCannotBeSavedAsClosingKeepsItsMoneyAndCompanies() {
        TestTreasuries.set(realm.getBank(), 40.0);
        MercenaryCompany company = mock(MercenaryCompany.class);
        smiths.setCompany(company);
        saves = false;
        assertTrue(run(staff, "forcedelete", "realm", "confirm"));
        Said.part(staff, "could not be saved, so nothing was deleted");
        assertSame(realm, FactionManager.getByString("realm"));
        assertFalse(HeldRealms.isClosing(realm));
        assertEquals(40.0, realm.getBank().getWealth(), 1e-9);
        verify(company, never()).disband();
        assertEquals(2, databases.constructed().size(), "written again without the mark");

        saves = true;
        assertTrue(run(staff, "forcedelete", "realm", "confirm"));
        assertNull(FactionManager.getByString("realm"));
    }

    @Test
    void aDeletionThatStopsPartWayIsFinishedByTheHourlyCheckOrByStaff() {
        TestTreasuries.set(realm.getBank(), 40.0);
        failFor = fixture.saved("other", characters.character(UUID.randomUUID(), "Bo Reed"));
        assertTrue(run(staff, "forcedelete", "realm", "confirm"));
        Said.part(staff, "not fully deleted yet");
        assertTrue(HeldRealms.isClosing(realm));

        // A second try whose banks cannot be emptied does not reopen it.
        TestTreasuries.set(realm.getBank(), 5.0);
        try (var treasury = mockStatic(TreasuryActions.class)) {
            assertTrue(run(staff, "forcedelete", "realm", "confirm"));
        }
        assertTrue(HeldRealms.isClosing(realm));

        // Neither does handing the leadership on, and a company still there goes with it.
        realm.setLeader(smith);
        assertTrue(HeldRealms.isClosing(realm));
        MercenaryCompany company = mock(MercenaryCompany.class);
        smiths.setCompany(company);

        failFor = null;
        try (var wars = mockStatic(WarManager.class, CALLS_REAL_METHODS)) {
            wars.when(() -> WarManager.isAtWar(realm)).thenReturn(true);
            HeldRealms.closeExpired(System.currentTimeMillis(), folder);
        }
        assertSame(realm, FactionManager.getByString("realm"), "a war it was drawn into ends first");
        HeldRealms.closeExpired(System.currentTimeMillis(), folder);
        assertNull(FactionManager.getByString("realm"));
        assertFalse(Files.exists(folder.resolve("Data/realm.json")));
        verify(company).disband();
    }

    @Test
    void aFileThatCannotBeRemovedIsNotReportedAsDeleted() throws Exception {
        Files.delete(folder.resolve("Data/realm.json"));
        Files.delete(folder.resolve("Data"));
        assertTrue(run(staff, "forcedelete", "realm", "confirm"));
        assertNull(FactionManager.getByString("realm"));
        Said.part(staff, "not fully deleted yet");
    }

    @Test
    void staffSeatAGuildLeaderWhenNobodyLeadsTheRealm() {
        characters.kill(ruler);
        realm.succeedDeadLeader(ruler, "");
        String name = "Master Borin";
        try (var away = mockStatic(InactivityService.class)) {
            away.when(() -> InactivityService.isMemberInactive(smith)).thenReturn(true);
            assertTrue(run(staff, "forceleader", "realm", name));
        }
        Said.part(staff, "not eligible");
        assertEquals(smith, smiths.getLeader());

        assertTrue(run(staff, "forceleader", "realm", name));

        assertEquals(smith, realm.getLeader());
        assertTrue(smiths.isLeaderless());
        assertFalse(smiths.getMembers().contains(smith));
        assertTrue(realm.getMembers().contains(smith));
    }

    @Test
    void aRuledRealmStillRefusesAGuildLeader() {
        assertTrue(run(staff, "forceleader", "realm", "Master Borin"));
        Said.part(staff, "not eligible");
        assertEquals(ruler, realm.getLeader());
        assertEquals(smith, smiths.getLeader());
    }
}
