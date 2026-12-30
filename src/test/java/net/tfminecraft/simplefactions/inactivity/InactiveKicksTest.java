package net.tfminecraft.simplefactions.inactivity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.database.JsonUtil;
import net.tfminecraft.simplefactions.government.Government;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.handler.GuildHandler;
import net.tfminecraft.simplefactions.testsupport.FactionDomainFixture;
import net.tfminecraft.simplefactions.testsupport.PersistenceFilesFixture;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.utils.FactionCleanup;
import net.tfminecraft.simplefactions.war.core.War;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Members whose account is away for four weeks leave; empty guilds disband and empty realms close. */
class InactiveKicksTest {
  private static final long DAY = 24L * 60L * 60L * 1000L;
  private static final long NOW = 1_000L * DAY;

  private PersistenceFilesFixture disk;
  private FactionDomainFixture fixture;
  private Field history;
  private Object originalHistory;
  private final Map<String, Integer> away = new HashMap<>();
  private final Set<String> onlineAccounts = new HashSet<>();
  private final Set<String> dead = new HashSet<>();

  @BeforeEach
  void setup() throws Exception {
    disk = new PersistenceFilesFixture();
    Files.createDirectories(disk.root.resolve("Data"));
    fixture = new FactionDomainFixture();
    when(fixture.ui.plugin.getLogger()).thenReturn(mock(Logger.class));
    history = FactionCleanup.class.getDeclaredField("offlineDays");
    history.setAccessible(true);
    originalHistory = history.get(null);
    disk.write("Cache/logins.json", "{}");
    history.set(null, null);
    AccountActivity.accounts = key -> key.startsWith("Unknown") ? Optional.empty() : Optional.of(account(key));
    AccountActivity.lastSeen = this::awayClock;
    AccountActivity.online = id -> onlineAccounts.stream().anyMatch(key -> account(key).equals(id));
    InactiveKicks.alive = key -> !dead.contains(key);
  }

  private Long awayClock(UUID id) {
      for (var entry : away.entrySet()) {
        if (account(entry.getKey()).equals(id)) return NOW - entry.getValue() * DAY - 1;
      }
      return 0L;
  }

  @AfterEach
  void cleanup() throws Exception {
    try {
      AccountActivity.resetForTests();
      InactiveKicks.resetForTests();
      if (history != null) history.set(null, originalHistory);
      if (fixture != null) fixture.close();
    } finally {
      if (disk != null) disk.close();
    }
  }

  private static UUID account(String key) {
    return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
  }

  private void days(String key, int days) {
    away.put(key, days);
  }

  private Faction realm(String leader, String... members) {
    Faction faction = fixture.saved("home", leader);
    for (String member : members) faction.addMember(member);
    return faction;
  }

  private void run() {
    InactiveKicks.run(NOW, disk.root);
  }

  @SuppressWarnings("unchecked")
  private void atWar(Faction faction) throws Exception {
    War war = mock(War.class);
    when(war.isActive()).thenReturn(true);
    when(war.isParticipating(faction)).thenReturn(true);
    Field wars = WarManager.class.getDeclaredField("wars");
    wars.setAccessible(true);
    ((List<War>) wars.get(null)).add(war);
  }

  @Test
  void awayMembersLeaveWhileAnyCharacterOfAnActiveAccountKeepsItsPlace() throws Exception {
    Faction faction = realm("Alice", "Bob", "Carl", "Unknown", "Eve");
    days("Alice", 1);
    days("Bob", 30);
    days("Carl", 10);
    days("Eve", 40);
    onlineAccounts.add("Eve");
    Guild smiths = fixture.guild(faction, "smiths", "Fay");
    smiths.addMember("Gus");
    days("Fay", 29);
    days("Gus", 5);
    Guild miners = fixture.guild(faction, "miners", "Hal");
    days("Hal", 35);
    FactionCleanup.restoreOfflineDays(Map.of("Carl", 31));

    run();

    assertEquals(Set.of("Alice", "Carl", "Unknown", "Eve", "Gus"), new HashSet<>(faction.getMembers()));
    assertEquals("Alice", faction.getLeader());
    assertEquals("Gus", smiths.getLeader());
    assertNull(faction.getGuildHandler().getGuild(miners.getId()));
    assertEquals(10, FactionCleanup.daysOffline("Carl"), "The account count replaces the character count");
    assertTrue(Files.exists(disk.root.resolve("Data/home.json")));

    Player bob = mock(Player.class);
    when(bob.getUniqueId()).thenReturn(account("Bob"));
    InactiveKicks.tellReturning(bob);
    InactiveKicks.tellReturning(bob);
    verify(bob, times(1)).sendMessage(argThat((String line) -> Said.plain(line).contains("was removed from home")));
    InactiveKicks.tellReturning(null);
  }

  @Test
  void aRealmLeaderPassesToTheFirstMemberWhoStays() {
    Faction faction = realm("Alice", "Bob", "Carl");
    days("Alice", 50);
    days("Bob", 2);
    days("Carl", 2);
    dead.add("Bob");

    run();

    assertEquals("Carl", faction.getLeader());
  }

  @Test
  void aRealmWhoseOwnGuildEmptiesTakesItsLeaderFromAGuildMember() {
    Faction faction = realm("Alice");
    Guild smiths = fixture.guild(faction, "smiths", "Fay");
    smiths.addMember("Gus");
    days("Alice", 50);
    days("Fay", 1);
    days("Gus", 1);

    run();

    assertEquals("Gus", faction.getLeader());
    assertTrue(faction.getOrCreateMainGuild().isMember("Gus"));
    assertFalse(smiths.isMember("Gus"));
    assertEquals("Fay", smiths.getLeader());
  }

  @Test
  void withNobodyAliveToTakeOverTheSeatsAreLeftEmpty() {
    Faction faction = realm("Alice");
    Guild smiths = fixture.guild(faction, "smiths", "Fay");
    Guild miners = fixture.guild(faction, "miners", "Hal");
    miners.addMember("Ian");
    days("Alice", 50);
    days("Fay", 1);
    dead.add("Fay");
    days("Hal", 40);
    days("Ian", 1);
    dead.add("Ian");

    run();

    assertEquals("", faction.getLeader());
    assertEquals("Fay", smiths.getLeader());
    assertTrue(miners.isLeaderless());
  }

  @Test
  void aGuildLeaderTakesTheRealmWhenOnlyGuildLeadersStay() {
    Faction faction = realm("Alice");
    Guild smiths = fixture.guild(faction, "smiths", "Fay");
    days("Alice", 50);
    days("Fay", 1);

    run();

    assertEquals("Fay", faction.getLeader());
    assertEquals(List.of("Fay"), faction.getMembers());
    assertTrue(faction.getOrCreateMainGuild().isMember("Fay"));
    assertTrue(smiths.isLeaderless());
    assertEquals("Fay", smiths.getDeadLeader());
    assertEquals(NOW, smiths.getEmptySince());
    assertSame(smiths, faction.getGuildHandler().getGuild(smiths.getId()), "The guild waits for a new leader");
  }

  @Test
  void aMemberAboutToInheritAGuildTakesTheRealmInstead() {
    Faction faction = realm("Alice");
    // The realm leader is also listed as this guild's leader, as in one realm on the live server.
    Guild smiths = fixture.guild(faction, "smiths", "Alice");
    smiths.addMember("Gus");
    days("Alice", 50);
    days("Gus", 1);

    run();

    assertEquals("Gus", faction.getLeader());
    assertEquals(List.of("Gus"), faction.getMembers());
    assertTrue(smiths.isLeaderless());
  }

  @Test
  void onlyOneGuildLosesItsLeaderToTheRealm() {
    Faction faction = realm("Alice");
    Guild smiths = fixture.guild(faction, "smiths", "Fay");
    Guild miners = fixture.guild(faction, "miners", "Hal");
    days("Alice", 50);
    days("Fay", 1);
    days("Hal", 1);

    run();

    assertEquals("Fay", faction.getLeader());
    assertTrue(smiths.isLeaderless());
    assertEquals("Hal", miners.getLeader());
    assertTrue(miners.isMember("Hal"));
  }

  @Test
  void anElectiveRealmHoldsAnElectionForItsLeader() {
    Faction real = realm("Alice", "Bob");
    days("Alice", 50);
    days("Bob", 1);
    Faction faction = spy(real);
    Government government = spy(real.getGovernment());
    doReturn(true).when(government).hasLeaderElections();
    doReturn(government).when(faction).getGovernment();
    FactionManager.factions.set(FactionManager.factions.indexOf(real), faction);

    run();

    assertEquals("", faction.getLeader());
    verify(government).beginDeathElection(NOW);
  }

  @Test
  void aRealmWithEveryoneAwayClosesOnlyAtPeace() throws Exception {
    Faction faction = realm("Alice", "Bob");
    fixture.guild(faction, "smiths", "Fay");
    days("Alice", 40);
    days("Bob", 40);
    days("Fay", 40);
    atWar(faction);

    run();

    assertTrue(FactionManager.factions.contains(faction));
    assertEquals(3, faction.getMembers().size());

    Field wars = WarManager.class.getDeclaredField("wars");
    wars.setAccessible(true);
    ((List<?>) wars.get(null)).clear();
    run();

    assertFalse(FactionManager.factions.contains(faction));
    assertFalse(Files.exists(disk.root.resolve("Data/home.json")));
  }

  @Test
  void anAlreadyEmptyRealmClosesAtPeace() throws Exception {
    Faction faction = fixture.saved("empty", "Ghost");
    faction.forceRemoveMember("Ghost");
    atWar(faction);
    run();
    assertTrue(FactionManager.factions.contains(faction));
    Field wars = WarManager.class.getDeclaredField("wars");
    wars.setAccessible(true);
    ((List<?>) wars.get(null)).clear();
    run();
    assertFalse(FactionManager.factions.contains(faction));
  }

  @Test
  void aRealmWithNobodyAwayIsLeftUntouched() {
    Faction faction = realm("Alice");
    days("Alice", 3);
    run();
    assertEquals(List.of("Alice"), faction.getMembers());
  }

  @Test
  void oneBrokenRealmDoesNotStopTheOthersAndFailedSavesAreLogged() throws Exception {
    Faction broken = mock(Faction.class);
    when(broken.getId()).thenReturn("broken");
    when(broken.getGuildHandler()).thenReturn(mock(GuildHandler.class));
    when(broken.getMembers()).thenThrow(new IllegalStateException("boom"));
    Faction faction = realm("Alice", "Bob");
    // Ranks are compared across every realm, so the broken one ranks like the real one.
    when(broken.getRank()).thenReturn(faction.getRank());
    when(broken.getPrestige()).thenReturn(0.0);
    FactionManager.factions.add(0, broken);
    days("Alice", 1);
    days("Bob", 40);
    try (var databases = mockConstruction(net.tfminecraft.simplefactions.database.Database.class,
        (database, context) -> when(database.saveFactionDurably(any())).thenReturn(false))) {
      run();
    }

    assertEquals(List.of("Alice"), faction.getMembers());

    // Notices that cannot be written are dropped, not thrown.
    faction.addMember("Carl");
    days("Carl", 40);
    disk.remove("Cache");
    disk.write("Cache", "occupied");
    assertDoesNotThrow(this::run);
    assertEquals(List.of("Alice"), faction.getMembers());

    // The notice waits for the next pass that can write it.
    disk.remove("Cache");
    run();
    assertTrue(Files.readString(disk.root.resolve("Cache/inactivity-kicks.json")).contains(account("Carl").toString()));
  }

  @Test
  void unreadableOrUnwritableNoticesAreLeftAlone() throws Exception {
    Player bob = mock(Player.class);
    when(bob.getUniqueId()).thenReturn(account("Bob"));
    disk.write("Cache/inactivity-kicks.json", "{broken");
    InactiveKicks.tellReturning(bob);
    realm("Alice", "Bob");
    days("Alice", 1);
    days("Bob", 40);
    run();
    assertEquals("{broken", Files.readString(disk.root.resolve("Cache/inactivity-kicks.json")));
    verify(bob, never()).sendMessage(anyString());
    Said.nothing(bob);

    disk.write("Cache/inactivity-kicks.json", "null");
    InactiveKicks.tellReturning(bob);
    disk.write("Cache/inactivity-kicks.json", "{\"notices\":null}");
    InactiveKicks.tellReturning(bob);
    var saved = new InactiveKicks.Saved();
    saved.notices.put(account("Bob").toString(), List.of());
    disk.write("Cache/inactivity-kicks.json", JsonUtil.GSON.toJson(saved));
    InactiveKicks.tellReturning(bob);
    saved.notices.put(account("Bob").toString(), List.of("hello"));
    disk.write("Cache/inactivity-kicks.json", JsonUtil.GSON.toJson(saved));
    disk.remove("Cache");
    Files.createDirectories(disk.root.resolve("Cache/inactivity-kicks.json"));
    InactiveKicks.tellReturning(bob);
    verify(bob, never()).sendMessage(anyString());
    Said.nothing(bob);
  }

  @Test
  void accountTimesComeFromTheServerAndUnknownAccountsCountForNothing() {
    AccountActivity.resetForTests();
    UUID id = account("Alice");
    AccountActivity.accounts = key -> Optional.of(id);
    assertEquals(AccountActivity.UNKNOWN, AccountActivity.daysOffline("dummy_guard", NOW));
    assertEquals(Optional.empty(), AccountActivity.account(null));
    OfflinePlayer offline = mock(OfflinePlayer.class);
    when(offline.getLastSeen()).thenReturn(NOW - 3 * DAY);
    when(Bukkit.getOfflinePlayer(id)).thenReturn(offline);
    assertEquals(3, AccountActivity.daysOffline("Alice", NOW));
    when(Bukkit.getOfflinePlayer(id)).thenReturn(null);
    assertEquals(AccountActivity.UNKNOWN, AccountActivity.daysOffline("Alice", NOW));
    when(Bukkit.getServer()).thenReturn(null);
    assertEquals(AccountActivity.UNKNOWN, AccountActivity.daysOffline("Alice", NOW));
    AccountActivity.lastSeen = ignored -> null;
    assertEquals(AccountActivity.UNKNOWN, AccountActivity.daysOffline("Alice", NOW));
    AccountActivity.lastSeen = ignored -> NOW + DAY;
    assertEquals(0, AccountActivity.daysOffline("Alice", NOW));

    Player player = mock(Player.class);
    assertEquals(Set.of("Alice"), AccountActivity.accountKeys(player, "Alice"));
    when(player.getUniqueId()).thenReturn(id);
    assertEquals(Set.of("Alice"), AccountActivity.accountKeys(player, "Alice"));
    AccountActivity.characterKeys = account -> List.of("Alice", "Alva");
    assertEquals(List.of("Alice", "Alva"), List.copyOf(AccountActivity.accountKeys(player, "Alice")));
  }

  @Test
  void comingOnWithOneCharacterMakesTheWholeAccountActive() throws Exception {
    Faction faction = realm("Alice", "Bob");
    Faction other = fixture.saved("away", "Cara");
    FactionCleanup.restoreOfflineDays(Map.of("Bob", 40, "Cara", 35, "Other", 2));
    Player bob = fixture.player("Bob");
    when(bob.getUniqueId()).thenReturn(account("Bob"));
    AccountActivity.characterKeys = id -> List.of("Bob", "Cara", "Nobody");
    FactionCleanup.restoreOfflineDays(Map.of("Bob", 40, "Cara", 35, "Nobody", 40));

    InactivityService.onLogin(bob);

    assertEquals(0, FactionCleanup.daysOffline("Bob"));
    assertEquals(0, FactionCleanup.daysOffline("Cara"));
    assertEquals(0, FactionCleanup.daysOffline("Nobody"));
    assertTrue(faction.getActiveMembers().contains("Bob"));
    assertTrue(other.getActiveMembers().contains("Cara"));
    Said.worked(bob, "You are active again.");
  }

  @Test
  void theDailyCountUsesTheAccountAndSyncSkipsUnchangedOrUnknownMembers() throws Exception {
    Faction faction = realm("Alice", "Unknown");
    AccountActivity.lastSeen = id -> System.currentTimeMillis() - 6 * DAY - 60_000L;
    FactionCleanup.restoreOfflineDays(Map.of("Unknown", 3));
    Map<String, Integer> planned = FactionCleanup.planOfflineDays(java.util.Arrays.asList(null, faction));
    assertEquals(Map.of("Alice", 6, "Unknown", 4), planned);

    AccountActivity.lastSeen = this::awayClock;
    days("Alice", 6);
    FactionCleanup.restoreOfflineDays(Map.of("Alice", 6));
    long before = Files.getLastModifiedTime(disk.root.resolve("Cache/logins.json")).toMillis();
    Files.writeString(disk.root.resolve("Cache/logins.json"), "marker");
    FactionCleanup.syncAccounts(java.util.Arrays.asList(null, faction), NOW);
    assertEquals("marker", Files.readString(disk.root.resolve("Cache/logins.json")), "Nothing changed, nothing written");
    assertTrue(before > 0);
    FactionCleanup.syncAccounts(null, NOW);
    onlineAccounts.add("Alice");
    FactionCleanup.syncAccounts(List.of(faction), NOW);
    assertEquals("marker", Files.readString(disk.root.resolve("Cache/logins.json")), "An online account is left to its login");
    onlineAccounts.clear();

    days("Alice", 7);
    disk.remove("Cache");
    Files.createDirectories(disk.root.resolve("Cache/logins.json"));
    assertDoesNotThrow(() -> FactionCleanup.syncAccounts(List.of(faction), NOW));
    assertDoesNotThrow(() -> FactionCleanup.ping(List.of("Alice")));
    FactionCleanup.ping(List.of());
    FactionCleanup.ping((java.util.Collection<String>) null);
    disk.remove("Cache");
    FactionCleanup.ping(java.util.Arrays.asList("Alice", null, " "));
    assertEquals(0, FactionCleanup.daysOffline("Alice"));
    history.set(null, null);
    disk.write("Cache/logins.json", "{broken");
    FactionCleanup.ping(List.of("Alice"));
    FactionCleanup.syncAccounts(List.of(faction), NOW);
    assertEquals("{broken", Files.readString(disk.root.resolve("Cache/logins.json")));
  }

  @Test
  void inactivityKicksAreSkippedWhenDisabledInCache() throws Exception {
    Faction faction = realm("Leader", "dummy_1");
    days("Leader", 40);
    dead.add("dummy_1");

    Cache.inactivityKicksEnabled = false;
    run();

    assertEquals(40, FactionCleanup.daysOffline("Leader"));
    assertEquals("Leader", faction.getLeader());
    assertTrue(faction.getMembers().contains("Leader"));
    assertTrue(faction.getMembers().contains("dummy_1"));
    assertFalse(Files.exists(disk.root.resolve("Cache/inactivity-kicks.json")));

    Cache.inactivityKicksEnabled = true;
    run();

    assertEquals("", faction.getLeader());
    assertFalse(faction.getMembers().contains("Leader"));
    assertTrue(faction.getMembers().contains("dummy_1"));
  }
}
