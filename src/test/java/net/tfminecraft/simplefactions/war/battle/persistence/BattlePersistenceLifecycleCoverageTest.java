package net.tfminecraft.simplefactions.war.battle.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.nio.file.*;
import java.util.*;
import net.tfminecraft.simplefactions.database.*;
import net.tfminecraft.simplefactions.testsupport.*;
import net.tfminecraft.simplefactions.war.battle.engine.capture.CapturePoint;
import net.tfminecraft.simplefactions.war.battle.engine.core.*;
import net.tfminecraft.simplefactions.war.battle.enums.*;
import net.tfminecraft.simplefactions.war.battle.template.BattleTemplate;
import net.tfminecraft.simplefactions.war.battle.warband.*;
import org.bukkit.*;
import org.bukkit.boss.*;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BattlePersistenceLifecycleCoverageTest {
  private FactionDomainFixture fixture;
  private PersistenceFilesFixture files;
  private List<Battle> priorBattles;
  private List<Warband> priorWarbands;

  @BeforeEach
  void setup() throws Exception {
    files = new PersistenceFilesFixture();
    fixture = new FactionDomainFixture();
    priorBattles = new ArrayList<>(BattleManager.get());
    priorWarbands = new ArrayList<>(WarbandManager.get());
    BattleManager.resetForTests();
    WarbandManager.resetForTests();
    when(Bukkit.createBossBar(anyString(), any(BarColor.class), any(BarStyle.class)))
        .thenAnswer(c -> mock(BossBar.class));
  }

  @AfterEach
  void close() throws Exception {
    BattlePersistenceService.stopAutosave();
    BattleManager.resetForTests();
    WarbandManager.resetForTests();
    BattleManager.get().addAll(priorBattles);
    WarbandManager.get().addAll(priorWarbands);
    fixture.close();
    files.close();
  }

  private Battle battle(String id) {
    Battle battle = BattleFactory.createBlank(BattleType.FIELD, id);
    battle.setLocked(false);
    BattleManager.addBattle(battle);
    return battle;
  }

  private Warband band(Battle battle, String id) {
    Warband band = Warband.createWithMemberIds(id, UUID.randomUUID(), false);
    WarbandManager.addWarband(band);
    assertNull(BattleJoinService.join(band, battle, BattleTemplate.ATTACKER_SIDE));
    return band;
  }

  @ParameterizedTest
  @ValueSource(strings = {"Battles", "Warbands"})
  void autosaveIgnoresJsonFilesItDoesNotOwn(String directory) throws Exception {
    Battle battle = battle("active");
    Warband band = band(battle, "fighters");
    Path notes = files.write(directory + "/notes.json", "{\"note\":\"preserve me\"}");
    assertDoesNotThrow(BattlePersistenceService::saveAll);
    assertEquals("{\"note\":\"preserve me\"}", Files.readString(notes));
    assertTrue(Files.exists(files.root.resolve("Battles/battle_active.json")));
    assertTrue(Files.exists(files.root.resolve("Warbands/warband_fighters.json")));
    assertSame(band, WarbandManager.getByString("fighters"));
  }

  @Test
  void loadIgnoresForeignJsonEvenWhenItLooksLikeABattle() throws Exception {
    Battle active = battle("active");
    active.setStarted(true);
    new Database().saveBattle(active);
    files.write("Battles/notes.json", "{\"id\":\"foreign\",\"started\":true}");
    BattlePersistenceService.loadAll();
    assertEquals(1, BattleManager.get().size());
    assertNotNull(BattleManager.getByString("active"));
    assertNull(BattleManager.getByString("foreign"));
    assertTrue(Files.exists(files.root.resolve("Battles/notes.json")));
  }

  @Test
  void malformedBattleFilesDoNotHideAValidSiblingAndUnknownReferencesAreSkipped() throws Exception {
    Battle active = battle("active");
    active.setSequentialCapture(true);
    active.addPoint(
        new CapturePoint(
            "one", new Location(fixture.ui.world, 0, 64, 0), active.getSideById("defender"), 100));
    active.addPoint(
        new CapturePoint(
            "two", new Location(fixture.ui.world, 10, 64, 0), active.getSideById("defender"), 100));
    Warband band = band(active, "fighters");
    BattleData data = BattleMapper.toData(active);
    data.sides.add(null);
    data.sides.add(new BattleSideData());
    data.sides.get(0).warbandIds.add("deleted");
    JsonUtil.writeJson(files.root.resolve("Battles/battle_active.json").toFile(), data);
    files.write("Battles/battle_empty.json", "null");
    files.write("Battles/battle_missing_id.json", "{}");
    files.write("Battles/battle_blank_id.json", "{\"id\":\" \"}");
    files.write("Battles/battle_malformed.json", "{bad");
    new Database().saveWarband(band);
    BattlePersistenceService.loadAll();
    Battle loaded = BattleManager.getByString("active");
    assertNotNull(loaded);
    assertEquals(2, loaded.getPoints().size());
    assertEquals(1, loaded.getSideById("attacker").getBands().size());
    assertEquals("fighters", loaded.getSideById("attacker").getBands().getFirst().getId());
    assertTrue(Files.exists(files.root.resolve("Battles/battle_malformed.json")));
  }

  @Test
  void autosaveSchedulesOneTaskCancelsTheOldOneAndPersistsCurrentState() {
    var tasks = new ArrayList<BukkitTask>();
    var callbacks = new ArrayList<Runnable>();
    when(fixture.ui.scheduler.runTaskTimer(
            eq(fixture.ui.plugin), any(Runnable.class), eq(1200L), eq(1200L)))
        .thenAnswer(
            c -> {
              callbacks.add(c.getArgument(1));
              BukkitTask task = mock(BukkitTask.class);
              tasks.add(task);
              return task;
            });
    Battle active = battle("timer");
    band(active, "fighters");
    BattlePersistenceService.startAutosave();
    BattlePersistenceService.startAutosave();
    verify(tasks.get(0)).cancel();
    verify(tasks.get(1), never()).cancel();
    callbacks.get(1).run();
    assertTrue(Files.exists(files.root.resolve("Battles/battle_timer.json")));
    BattlePersistenceService.stopAutosave();
    BattlePersistenceService.stopAutosave();
    verify(tasks.get(1), times(1)).cancel();
  }

  @Test
  void deleteManualBattleDeletesItsRosterButKeepsAnUnrelatedCampaign() throws Exception {
    Battle manual = battle("manual");
    Warband band = band(manual, "fighters");
    var attacker = fixture.saved("attacker", "Alice");
    var defender = fixture.saved("defender", "Bob");
    net.tfminecraft.simplefactions.managers.WarManager.addWar(
        new net.tfminecraft.simplefactions.war.core.War(23, attacker, defender));
    Battle campaign = battle("campaign");
    campaign.setWarId(23);
    BattlePersistenceService.saveAll();
    BattlePersistenceService.deleteManualBattle(manual);
    assertNull(BattleManager.getByString("manual"));
    assertNull(WarbandManager.getByString("fighters"));
    assertSame(campaign, BattleManager.getByString("campaign"));
    assertFalse(Files.exists(files.root.resolve("Battles/battle_manual.json")));
    assertFalse(Files.exists(files.root.resolve("Warbands/warband_fighters.json")));
  }

  @Test
  void deletingAManualBattlePreservesAStoredBandAlsoReferencedByCampaign() throws Exception {
    var attacker = fixture.saved("attacker", "Alice");
    var defender = fixture.saved("defender", "Bob");
    net.tfminecraft.simplefactions.managers.WarManager.addWar(
        new net.tfminecraft.simplefactions.war.core.War(23, attacker, defender));
    Battle manual = battle("manual");
    Warband shared = band(manual, "shared");
    Battle campaign = battle("campaign");
    campaign.setWarId(23);
    // Older persisted records may reference one band from both battles. Load the
    // supported on-disk shape and preserve every reference that survives deletion.
    BattleData campaignData = BattleMapper.toData(campaign);
    campaignData.sides.getFirst().warbandIds.add(shared.getId());
    new Database().saveBattle(manual);
    new Database().saveWarband(shared);
    JsonUtil.writeJson(files.root.resolve("Battles/battle_campaign.json").toFile(), campaignData);
    BattlePersistenceService.loadAll();
    Battle loadedManual = BattleManager.getByString("manual");
    Battle loadedCampaign = BattleManager.getByString("campaign");
    assertNotNull(loadedManual);
    assertNotNull(loadedCampaign);
    Warband restored = WarbandManager.getByString("shared");
    assertNotNull(restored);
    assertTrue(loadedCampaign.getSideById("attacker").getBands().contains(restored));
    BattlePersistenceService.deleteManualBattle(loadedManual);
    assertSame(restored, WarbandManager.getByString("shared"));
    assertTrue(Files.exists(files.root.resolve("Warbands/warband_shared.json")));
    BattlePersistenceService.saveAll();
    BattlePersistenceService.loadAll();
    assertNotNull(WarbandManager.getByString("shared"));
  }

  @Test
  void staleKnownFilesArePrunedAndUnreferencedManualBandsAreRemoved() throws Exception {
    Battle active = battle("active");
    Warband referenced = band(active, "fighters");
    Warband orphan = Warband.createWithMemberIds("orphan", UUID.randomUUID(), false);
    WarbandManager.addWarband(orphan);
    new Database().saveWarband(orphan);
    files.write("Battles/battle_stale.json", "{}");
    files.write("Warbands/warband_stale.json", "{}");
    files.write("Battles/readme.txt", "keep");
    files.write("Warbands/readme.txt", "keep");
    files.write("Battles/battle_active.json.bak", "battle backup");
    files.write("Warbands/warband_fighters.json.bak", "roster backup");
    BattlePersistenceService.saveAll();
    assertNull(WarbandManager.getByString("orphan"));
    assertSame(referenced, WarbandManager.getByString("fighters"));
    for (String path :
        List.of(
            "Battles/battle_stale.json",
            "Warbands/warband_stale.json",
            "Warbands/warband_orphan.json")) assertFalse(Files.exists(files.root.resolve(path)));
    assertEquals("keep", Files.readString(files.root.resolve("Battles/readme.txt")));
    assertEquals("keep", Files.readString(files.root.resolve("Warbands/readme.txt")));
    assertEquals(
        "battle backup", Files.readString(files.root.resolve("Battles/battle_active.json.bak")));
    assertEquals(
        "roster backup",
        Files.readString(files.root.resolve("Warbands/warband_fighters.json.bak")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"sides", "points", "respawnPoints", "warbandIds"})
  void omittedOptionalCollectionsDoNotDiscardAPersistedBattle(String field) throws Exception {
    String side = "{\"id\":\"attacker\",\"" + field + "\":null}";
    String json = "{\"id\":\"legacy\",\"sides\":[" + side + "],\"" + field + "\":null}";
    files.write("Battles/battle_legacy.json", json);
    BattlePersistenceService.loadAll();
    assertNotNull(BattleManager.getByString("legacy"));
    assertTrue(Files.exists(files.root.resolve("Battles/battle_legacy.json")));
  }

  @Test
  void savedEnumModesDoNotDependOnTheServersLocale() throws Exception {
    Locale original = Locale.getDefault();
    try {
      Locale.setDefault(Locale.forLanguageTag("tr-TR"));
      files.write(
          "Battles/battle_individual.json",
          "{\"id\":\"individual\",\"lifeType\":\"individual\",\"defenderRespawnMode\":\"infinite\"}");
      BattlePersistenceService.loadAll();
      assertEquals(
          DefenderRespawnMode.INFINITE,
          BattleManager.getByString("individual").getDefenderRespawnMode());
    } finally {
      Locale.setDefault(original);
    }
  }

  @Test
  void loadingRemovesAnOrphanCampaignAndKeepsAManualBattle() {
    Battle orphan = battle("orphan");
    orphan.setWarId(999);
    new Database().saveBattle(orphan);
    Battle manual = battle("manual");
    new Database().saveBattle(manual);
    BattlePersistenceService.loadAll();
    assertNull(BattleManager.getByString("orphan"));
    assertNotNull(BattleManager.getByString("manual"));
    assertFalse(Files.exists(files.root.resolve("Battles/battle_orphan.json")));
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void duplicateCampaignsKeepOneMatchingSavedBattle(boolean sameId) {
    var attacker = fixture.saved("attacker", "Alice");
    var defender = fixture.saved("defender", "Bob");
    net.tfminecraft.simplefactions.managers.WarManager.addWar(
        new net.tfminecraft.simplefactions.war.core.War(23, attacker, defender));
    Battle first = battle("campaign");
    first.setWarId(23);
    new Database().saveBattle(first);
    Battle second = battle(sameId ? "CAMPAIGN" : "duplicate");
    second.setWarId(23);
    new Database().saveBattle(second);
    BattlePersistenceService.loadAll();
    assertEquals(1, BattleManager.get().size());
    assertNotNull(BattleManager.getByWarId(23));
    String kept = BattleManager.get().getFirst().getId();
    assertTrue(Files.exists(files.root.resolve("Battles/battle_" + kept + ".json")));
  }

  @Test
  void startedManualBattleWinsOverAnIdleDuplicate() throws Exception {
    when(fixture.ui.plugin.getLogger()).thenReturn(mock(java.util.logging.Logger.class));
    Battle idle = battle("idle");
    new Database().saveBattle(idle);
    Battle active = battle("started");
    active.setStarted(true);
    new Database().saveBattle(active);
    BattlePersistenceService.loadAll();
    assertEquals(1, BattleManager.get().size());
    assertEquals("started", BattleManager.get().getFirst().getId());
    assertFalse(Files.exists(files.root.resolve("Battles/battle_idle.json")));
    try (var left = Files.list(files.root.resolve("Battles"))) {
      assertEquals(1, left.filter(path -> path.toString().contains("battle_idle.json.set-aside-")).count());
    }
    verify(fixture.ui.plugin.getLogger()).warning(contains("Multiple manual battle files"));
  }

  @Test
  void incompleteCleanupInputsLeaveUnrelatedLiveStateAndFilesAlone() {
    Battle manual = battle("manual");
    Warband members = band(manual, "members");
    new Database().saveBattle(manual);
    new Database().saveWarband(members);
    Battle campaign = battle("campaign");
    campaign.setWarId(23);
    BattlePersistenceService.persistBattle(null);
    BattlePersistenceService.persistWarband(null);
    BattlePersistenceService.deleteManualBattle(null);
    BattlePersistenceService.deleteManualBattle(campaign);
    BattlePersistenceService.deleteCampaignBattle(null);
    BattlePersistenceService.deleteCampaignBattle(manual);
    BattlePersistenceService.deleteRaidBattle(null);
    BattlePersistenceService.purgeCampaignWarbandsForBattle(null);
    BattlePersistenceService.deleteWarband(null);
    BattlePersistenceService.purgeCampaignWarbandsForWar(23);
    assertSame(manual, BattleManager.getByString("manual"));
    assertSame(campaign, BattleManager.getByString("campaign"));
    assertSame(members, WarbandManager.getByString("members"));
    assertTrue(Files.exists(files.root.resolve("Battles/battle_manual.json")));
    assertTrue(Files.exists(files.root.resolve("Warbands/warband_members.json")));
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void absentBattleDirectoriesDoNotPreventLoadingOrSaving(boolean regularFile) throws Exception {
    if (regularFile) files.write("Battles", "not a directory");
    BattlePersistenceService.loadAll();
    assertTrue(BattleManager.get().isEmpty());
    BattlePersistenceService.saveAll();
    assertTrue(WarbandManager.get().isEmpty());
    if (regularFile)
      assertEquals("not a directory", Files.readString(files.root.resolve("Battles")));
  }

  @Test
  void unreadableBattleDirectoryLeavesItUntouched() throws Exception {
    Path path = files.root.resolve("Battles");
    Files.createDirectories(path);
    org.junit.jupiter.api.Assumptions.assumeTrue(
        Files.getFileStore(path).supportsFileAttributeView("posix"));
    var permissions = Files.getPosixFilePermissions(path);
    try {
      Files.setPosixFilePermissions(path, Set.of());
      org.junit.jupiter.api.Assumptions.assumeFalse(Files.isReadable(path));
      assertThrows(IllegalStateException.class, BattlePersistenceService::loadAll);
      assertTrue(BattleManager.get().isEmpty());
    } finally {
      Files.setPosixFilePermissions(path, permissions);
    }
  }

  @Test
  void mapperRoundTripRetainsSpawnsContestAndUnknownOptionalValues() {
    Battle active = battle("roundtrip");
    var origin =
        new net.tfminecraft.simplefactions.war.battle.template.BattleLocation(
            "world", 1, 64, 2, 20, 15);
    var corner =
        new net.tfminecraft.simplefactions.war.battle.template.BattleLocation(
            "world", 10, 90, 20, 0, 0);
    active.setContestArea(
        new net.tfminecraft.simplefactions.war.battle.template.ContestArea(origin, corner));
    active.setNavalSpawn(origin.toBukkitLocation());
    active.setDefenderRespawnMode(DefenderRespawnMode.INFINITE);
    active.getSideById("attacker").addRespawnPoint(origin.toBukkitLocation());
    active.getSideById("attacker").setSpawn(corner.toBukkitLocation());
    BattleData data = BattleMapper.toData(active);
    data.defenderRespawnMode = "unknown-legacy-mode";
    Battle restored = BattleMapper.fromData(data);
    assertNotNull(restored.getContestArea());
    assertEquals(10, restored.getContestArea().getMax().getX());
    assertEquals(origin.toBukkitLocation(), restored.getNavalSpawn());
    assertEquals(
        List.of(origin.toBukkitLocation()), restored.getSideById("attacker").getRespawnPoints());
    assertNull(restored.getDefenderRespawnMode());
    assertNull(BattleMapper.toData(null));
  }

  @Test
  void mapperSkipsInvalidCaptureLocationsAndFallsBackForUnknownController() {
    when(Bukkit.getWorld("missing-world")).thenReturn(null);
    BattleData data = BattleMapper.toData(battle("points"));
    data.points.add(null);
    data.points.add(new CapturePointData());
    var missing = new CapturePointData();
    missing.id = "unloaded";
    missing.location =
        new net.tfminecraft.simplefactions.war.battle.template.BattleLocation(
            "missing-world", 1, 64, 1, 0, 0);
    data.points.add(missing);
    var valid = new CapturePointData();
    valid.id = "fallback";
    valid.controllerSideId = "unknown";
    valid.location =
        new net.tfminecraft.simplefactions.war.battle.template.BattleLocation(
            "world", 1, 64, 1, 0, 0);
    valid.captureProgress = 70;
    data.points.add(valid);
    data.sides.getFirst().respawnPoints.add(missing.location);
    Battle restored = BattleMapper.fromData(data);
    assertEquals(1, restored.getPoints().size());
    assertSame(restored.getSides().getFirst(), restored.getPoints().getFirst().getController());
    assertEquals(70, restored.getPoints().getFirst().getCaptureProgress());
    assertTrue(restored.getSides().getFirst().getRespawnPoints().isEmpty());
  }

  @Test
  void deletingARegisteredWarbandRemovesOnlyItsStateAndOwnedFile() throws Exception {
    Battle active = battle("active");
    Warband fighters = band(active, "fighters");
    BattlePersistenceService.saveAll();
    BattlePersistenceService.deleteWarband(fighters);
    assertNull(WarbandManager.getByString("fighters"));
    assertFalse(Files.exists(files.root.resolve("Warbands/warband_fighters.json")));
    assertTrue(Files.exists(files.root.resolve("Battles/battle_active.json")));
  }

  @Test
  void aNewWarbandStaysUntilItsLastMemberLogsOut() {
    var alice = fixture.player("Alice");
    when(Bukkit.getPlayer(alice.getUniqueId())).thenReturn(alice);
    Warband band = new Warband("newcomers", alice);
    WarbandManager.addWarband(band);
    BattlePersistenceService.saveAll();
    BattlePersistenceService.saveAll();
    assertSame(band, WarbandManager.getByString("newcomers"));
    var bob = fixture.player("Bob");
    when(Bukkit.getPlayer(bob.getUniqueId())).thenReturn(bob);
    band.addPlayer(bob);
    // It is still only saved once it is in a battle.
    assertFalse(Files.exists(files.root.resolve("Warbands/warband_newcomers.json")));

    net.tfminecraft.simplefactions.war.battle.warband.WarbandMembershipService.getInstance()
        .handleQuit(alice);
    BattlePersistenceService.saveAll();
    // Somebody is left who can invite, open or delete it.
    assertSame(band, WarbandManager.getByString("newcomers"));
    assertTrue(band.isLeader(bob));
    net.tfminecraft.simplefactions.war.battle.warband.WarbandMembershipService.getInstance()
        .handleQuit(bob);
    BattlePersistenceService.saveAll();
    assertNull(WarbandManager.getByString("newcomers"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "null", "{}", "{bad", "{\"id\":\"cut\",\"startedAt\":\"x\"}"})
  void anUnreadableBattleAndItsWarbandsOutliveEverySave(String contents) throws Exception {
    Warband members = Warband.createWithMemberIds("members", UUID.randomUUID(), false);
    new Database().saveWarband(members);
    String roster = Files.readString(files.root.resolve("Warbands/warband_members.json"));
    Path broken = files.write("Battles/battle_cut.json", contents);
    for (int start = 0; start < 2; start++) {
      BattlePersistenceService.loadAll();
      assertTrue(BattleManager.get().isEmpty());
      BattlePersistenceService.saveAll();
      BattlePersistenceService.saveAll();
      new Database().deleteBattleFile("cut");
      assertEquals(contents, Files.readString(broken));
      assertEquals(roster, Files.readString(files.root.resolve("Warbands/warband_members.json")));
    }
    // Out of play as before, but its name is taken so that nothing can write over the file.
    assertNull(WarbandManager.getByString("members"));
    assertTrue(WarbandCharacters.isHeld(files.root.resolve("Warbands/warband_members.json").toFile()));

    Battle repaired = BattleFactory.createBlank(BattleType.FIELD, "cut");
    BattleData data = BattleMapper.toData(repaired);
    data.sides.getFirst().warbandIds.add("members");
    JsonUtil.writeJson(broken.toFile(), data);
    BattlePersistenceService.loadAll();
    assertEquals("members", BattleManager.getByString("cut").getSides().getFirst().getBands().getFirst().getId());
    BattlePersistenceService.deleteManualBattle(BattleManager.getByString("cut"));
    assertFalse(Files.exists(broken));
    assertFalse(Files.exists(files.root.resolve("Warbands/warband_members.json")));
  }

  @Test
  void aNewBattleWithTheIdOfAnUnreadableOneMovesTheOldFileAside() throws Exception {
    Path path = files.write("Battles/battle_arena.json", "{cut off");
    BattlePersistenceService.loadAll();
    Battle replacement = battle("arena");
    BattlePersistenceService.persistBattle(replacement);
    BattlePersistenceService.saveAll();
    assertEquals("arena", JsonUtil.readJson(path.toFile(), BattleData.class).id);
    BattlePersistenceService.deleteManualBattle(replacement);
    assertFalse(Files.exists(path), "a battle that really ended is cleaned up");
    BattlePersistenceService.loadAll();
    BattlePersistenceService.saveAll();
    try (var left = Files.list(files.root.resolve("Battles"))) {
      Path aside = left.toList().getFirst();
      assertTrue(aside.getFileName().toString().startsWith("battle_arena.json.set-aside-"));
      assertEquals("{cut off", Files.readString(aside));
    }
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void aCampaignBattleStaysOnlyWhileItsWarFileCannotBeRead(boolean warFileExists) throws Exception {
    if (warFileExists) files.write("Wars/war_23.json", "");
    Warband roster = Warband.createWithMemberIds("roster", UUID.randomUUID(), true);
    Warband orphan = Warband.createWithMemberIds("orphan", UUID.randomUUID(), true);
    new Database().saveWarband(roster);
    new Database().saveWarband(orphan);
    Battle campaign = BattleFactory.createBlank(BattleType.FIELD, "campaign");
    campaign.setWarId(23);
    campaign.getSides().getFirst().addBand(roster);
    new Database().saveBattle(campaign);
    var wars = new ArrayList<>(net.tfminecraft.simplefactions.managers.WarManager.get());
    try {
      net.tfminecraft.simplefactions.managers.WarManager.start();
      BattlePersistenceService.loadAll();
      BattlePersistenceService.saveAll();
      assertTrue(BattleManager.get().isEmpty());
      assertEquals(warFileExists, Files.exists(files.root.resolve("Battles/battle_campaign.json")));
      assertEquals(warFileExists, Files.exists(files.root.resolve("Warbands/warband_roster.json")));
      assertFalse(Files.exists(files.root.resolve("Warbands/warband_orphan.json")));
      assertEquals(warFileExists, Files.exists(files.root.resolve("Wars/war_23.json")));
    } finally {
      net.tfminecraft.simplefactions.managers.WarManager.get().clear();
      net.tfminecraft.simplefactions.managers.WarManager.get().addAll(wars);
    }
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void aBattleThatCannotBeResumedIsHeldUnlessItIsInPlay(boolean inPlay) throws Exception {
    net.tfminecraft.simplefactions.managers.WarManager.addWar(
        new net.tfminecraft.simplefactions.war.core.War(
            23, fixture.saved("attacker", "Alice"), fixture.saved("defender", "Bob")));
    Battle campaign = BattleFactory.createBlank(BattleType.FIELD, "campaign");
    campaign.setWarId(23);
    new Database().saveBattle(campaign);
    Path path = files.root.resolve("Battles/battle_campaign.json");
    try (var raids = mockStatic(
            net.tfminecraft.simplefactions.war.campaign.raid.fight.CampaignRaidResumeService.class);
        var rosters = mockStatic(
            net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleRosterService.class)) {
      if (inPlay) rosters.when(() -> net.tfminecraft.simplefactions.war.battle.campaign
          .CampaignBattleRosterService.ensureEnrolled(any(), any())).thenThrow(new IllegalStateException("roster"));
      else raids.when(() -> net.tfminecraft.simplefactions.war.campaign.raid.fight
          .CampaignRaidResumeService.applyLoadedBattle(any())).thenThrow(new IllegalStateException("raid"));
      BattlePersistenceService.loadAll();
    }
    assertEquals(inPlay, BattleManager.getByString("campaign") != null);
    assertEquals(!inPlay, SaveFiles.isHeld(path.toFile()));
    BattlePersistenceService.saveAll();
    assertTrue(Files.exists(path));
  }

  @Test
  void aDuplicateThatCannotBeMovedAsideStaysWhereItIs() throws Exception {
    when(fixture.ui.plugin.getLogger()).thenReturn(mock(java.util.logging.Logger.class));
    Battle started = battle("started");
    started.setStarted(true);
    new Database().saveBattle(started);
    new Database().saveBattle(battle("idle"));
    try (var disk = mockStatic(Files.class, CALLS_REAL_METHODS)) {
      disk.when(() -> Files.move(any(Path.class), any(Path.class))).thenThrow(new java.io.IOException("disk"));
      BattlePersistenceService.loadAll();
    }
    BattlePersistenceService.saveAll();
    assertEquals(1, BattleManager.get().size());
    assertTrue(Files.exists(files.root.resolve("Battles/battle_idle.json")));
  }

  @Test
  void aBattleStaysLinkedToAWarbandThatCannotBeRead() throws Exception {
    Battle manual = battle("manual");
    Warband members = band(manual, "members");
    BattlePersistenceService.saveAll();
    Path path = files.root.resolve("Warbands/warband_members.json");
    String good = Files.readString(path);
    Files.writeString(path, "");
    BattlePersistenceService.loadAll();
    BattlePersistenceService.saveAll();
    assertTrue(BattleManager.getByString("manual").getSideById("attacker").getBands().isEmpty());
    assertEquals("", Files.readString(path));
    Files.writeString(path, good);
    BattlePersistenceService.loadAll();
    BattlePersistenceService.saveAll();
    assertEquals(
        members.getMemberIds(),
        BattleManager.getByString("manual").getSideById("attacker").getBands().getFirst().getMemberIds());
    assertEquals(good, Files.readString(path));
  }

  @Test
  void filesInAFolderThatCannotBeEnteredAreHeldNotAbsent() throws Exception {
    files.write("Battles/battle_locked.json", "{\"id\":\"locked\"}");
    Path folder = files.root.resolve("Battles");
    org.junit.jupiter.api.Assumptions.assumeTrue(
        Files.getFileStore(folder).supportsFileAttributeView("posix"));
    var permissions = Files.getPosixFilePermissions(folder);
    try {
      Files.setPosixFilePermissions(
          folder, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
      org.junit.jupiter.api.Assumptions.assumeFalse(
          Files.isReadable(folder.resolve("battle_locked.json")));
      BattlePersistenceService.loadAll();
    } finally {
      Files.setPosixFilePermissions(folder, permissions);
    }
    BattlePersistenceService.saveAll();
    assertEquals("{\"id\":\"locked\"}", Files.readString(folder.resolve("battle_locked.json")));
  }
}
