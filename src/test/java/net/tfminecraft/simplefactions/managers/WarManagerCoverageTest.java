package net.tfminecraft.simplefactions.managers;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.testsupport.Said;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.army.Regiment;
import net.tfminecraft.simplefactions.database.Database;
import net.tfminecraft.simplefactions.diplomacy.Relation;
import net.tfminecraft.simplefactions.diplomacy.RelationType;
import net.tfminecraft.simplefactions.enums.Terrain;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.installation.InstallationKind;
import net.tfminecraft.simplefactions.loaders.RegimentLoader;
import net.tfminecraft.simplefactions.loaders.RelationLoader;
import net.tfminecraft.simplefactions.map.provinces.Province;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.request.Request;
import net.tfminecraft.simplefactions.testsupport.FactionDomainFixture;
import net.tfminecraft.simplefactions.testsupport.PersistenceFilesFixture;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.civilwar.CivilWarSnapshot;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.wounds.TestForces;
import net.tfminecraft.simplefactions.war.wounds.WarLedger;
import net.tfminecraft.simplefactions.war.wounds.WarWounds;
import net.tfminecraft.simplefactions.war.enums.BattleSchedulePhase;
import net.tfminecraft.simplefactions.war.enums.WarEndReason;
import net.tfminecraft.simplefactions.war.enums.WarGoalType;
import net.tfminecraft.simplefactions.war.enums.WarType;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class WarManagerCoverageTest {
  private FactionDomainFixture fixture;
  private PersistenceFilesFixture files;
  private Map<Player, Request> previousRequests;
  private List<Battle> previousBattles;
  private Object previousDeclareError;
  private RelationType alliance;
  private final Map<Field, Object> originalSettings = new LinkedHashMap<>();

  @BeforeEach
  void setup() throws Exception {
    files = new PersistenceFilesFixture();
    Files.createDirectories(files.root.resolve("Data"));
    fixture = new FactionDomainFixture();
    previousRequests = new HashMap<>(requests());
    requests().clear();
    previousBattles = new ArrayList<>(BattleManager.get());
    BattleManager.get().clear();
    previousDeclareError = field(WarManager.class, "lastDeclareError").get(null);
    alliance = fixture.relationType("ally", Map.of("link", "ally"));
    fixture.regiment("guard", false, 3, 0);
    setting("warPathfinderNeutralPenalty", 8.0);
    setting("warPathfinderSeaPassEnabled", true);
    setting("warPathfinderWaterCost", 0.0);
    setting("warInitiativeFactor", 1.5);
    setting("warPortSeaZocRadius", 2);
    Map<WarGoalType, Integer> maxBattles = new EnumMap<>(WarGoalType.class);
    for (WarGoalType goal : WarGoalType.values()) maxBattles.put(goal, 4);
    setting("warGoalMaxBattles", maxBattles);
    setting("tradeCarry", new HashMap<>(Map.of(Terrain.PLAINS, 0.85)));
    setting("pillageRangeProvinces", 4);
    setting("provinceCost", 0);
  }

  @AfterEach
  void close() throws Exception {
    try {
      if (previousRequests != null) {
        requests().clear();
        requests().putAll(previousRequests);
      }
      if (previousBattles != null) {
        BattleManager.get().clear();
        BattleManager.get().addAll(previousBattles);
      }
      field(WarManager.class, "lastDeclareError").set(null, previousDeclareError);
      for (var original : originalSettings.entrySet())
        original.getKey().set(null, original.getValue());
      if (fixture != null) fixture.close();
    } finally {
      if (files != null) files.close();
    }
  }

  private static Field field(Class<?> owner, String name) throws Exception {
    Field field = owner.getDeclaredField(name);
    field.setAccessible(true);
    return field;
  }

  @SuppressWarnings("unchecked")
  private static Map<Player, Request> requests() throws Exception {
    return (Map<Player, Request>) field(RequestManager.class, "requests").get(null);
  }


  private void ally(Faction first, Faction second) {
    first.setRelation(second, new Relation(alliance, RelationLoader.getDefaultAttitude()));
    second.setRelation(first, new Relation(alliance, RelationLoader.getDefaultAttitude()));
  }

  private void setting(String name, Object value) throws Exception {
    Field field = field(Cache.class, name);
    originalSettings.putIfAbsent(field, field.get(null));
    field.set(null, value);
  }

  private void offensiveArmy() {
    RegimentLoader.oList.clear();
    YamlConfiguration config = new YamlConfiguration();
    config.set("guard.item.material", "PAPER");
    config.set("guard.default-slots", 3);
    config.set("guard.offense", true);
    RegimentLoader.oList.add(new Regiment("guard", config.getConfigurationSection("guard")));
    fixture.lawGroup("military", Map.of("effects.faction.regiments", List.of("guard 3")));
  }

  private ProvinceManager graph(boolean connected, boolean sea) {
    fixture.provincesEnabled(true);
    Province first = new Province(1, "PLAINS", 50, 10, 0);
    Province second = new Province(2, sea ? "SEA" : "PLAINS", 50, 20, 0);
    Province third = new Province(3, "PLAINS", 50, 30, 0);
    if (connected) {
      first.addNeighbour(2);
      second.addNeighbour(1);
      second.addNeighbour(3);
      third.addNeighbour(2);
    }
    ProvinceManager manager = new ProvinceManager();
    manager.start(Map.of(1, first, 2, second, 3, third));
    when(fixture.ui.plugin.getProvinceManager()).thenReturn(manager);
    return manager;
  }

  private void land(Faction faction, int province) {
    faction.addProvince(province);
    faction.setCapital(province, true, false);
  }

  @Test
  void anEndedWarIsNeverEndedTwice() {
    War ended = mock(War.class);
    when(ended.isActive()).thenReturn(false);

    WarManager.endWar(ended, net.tfminecraft.simplefactions.war.enums.WarEndReason.WHITE_PEACE);

    verify(ended, never()).end(any());
  }

  @Test
  void disabledProvincesAndInvalidDeclarationsLeaveWarStateUnchanged() {
    Faction attacker = fixture.saved("attacker", "Alice");
    Faction defender = fixture.saved("defender", "Bob");
    assertNull(WarManager.declareWar(attacker, defender, WarGoalType.WAR, null, null));
    assertEquals(Reply.of("common.provinces-disabled"), WarManager.getLastDeclareError());
    fixture.provincesEnabled(true);
    assertNull(WarManager.declareWar(attacker, attacker, WarGoalType.WAR, null, null));
    assertTrue(Said.text(WarManager.getLastDeclareError()).contains("own faction"));
    assertTrue(WarManager.get().isEmpty());
  }

  @Test
  void declarationsRequireOffensiveRegimentsBeforeCreatingAnyWar() {
    graph(true, false);
    Faction attacker = fixture.saved("attacker", "Alice");
    Faction defender = fixture.saved("defender", "Bob");
    land(attacker, 1);
    land(defender, 3);

    assertNull(WarManager.declareWar(attacker, defender, WarGoalType.WAR, null, null));

    assertTrue(Said.text(WarManager.getLastDeclareError()).contains("offensive regiment"));
    assertTrue(WarManager.get().isEmpty());
  }

  @Test
  void aDisconnectedGraphDeniesWarBeforeCommittingTroopsOrSaving() {
    offensiveArmy();
    graph(false, false);
    Faction attacker = fixture.saved("attacker", "Alice");
    Faction defender = fixture.saved("defender", "Bob");
    land(attacker, 1);
    land(defender, 3);

    assertNull(WarManager.declareWar(attacker, defender, WarGoalType.WAR, null, null));

    assertTrue(Said.text(WarManager.getLastDeclareError()).contains("no campaign route"));
    assertTrue(WarManager.get().isEmpty());
    assertFalse(Files.exists(files.root.resolve("Wars/war_0.json")));
  }

  @ParameterizedTest
  @EnumSource(
      value = WarGoalType.class,
      names = {"WAR", "SUBJUGATE", "TRANSFER_SUBJECT", "CHANGE_GOVERNMENT", "PILLAGE"})
  void declarationsPreserveTheirGoalMetadataAndCommitTheRealParticipants(WarGoalType goal) {
    offensiveArmy();
    graph(true, false);
    fixture.lawGroup(
        "government", Map.of("effects.faction.rules", List.of("CAN_HAVE_VASSALS true")));
    fixture.lawGroup("leadership", Map.of());
    fixture.law("government", "republic", Map.of());
    fixture.law("leadership", "elected", Map.of());
    Faction attacker = fixture.saved("attacker", "Alice");
    Faction defender = fixture.saved("defender", "Bob");
    land(attacker, 1);
    land(defender, 3);
    String subjectId = null;
    String relationId = null;
    String governmentId = null;
    String leadershipId = null;
    String settlementId = null;
    if (goal == WarGoalType.TRANSFER_SUBJECT) {
      Faction subject = fixture.saved("subject", "Cara");
      fixture.subject(defender, subject);
      land(subject, 2);
      subjectId = subject.getId();
    } else if (goal == WarGoalType.SUBJUGATE) {
      relationId = "vassal";
    } else if (goal == WarGoalType.CHANGE_GOVERNMENT) {
      governmentId = "republic";
      leadershipId = "elected";
    } else if (goal == WarGoalType.PILLAGE) {
      var city = defender.getSettlementHandler().found("Defender city", 3, 30, 0);
      assertTrue(city.isSuccess(), Said.text(city.getMessage()));
      settlementId = city.getSettlement().getId();
    }
    War war =
        WarManager.declareWar(
            attacker,
            defender,
            goal,
            null,
            subjectId,
            relationId,
            governmentId,
            leadershipId,
            settlementId);

    assertNotNull(war, () -> Said.text(WarManager.getLastDeclareError()));
    assertNull(WarManager.getLastDeclareError());
    assertSame(war, WarManager.getById(0));
    assertEquals(goal, war.getGoal());
    assertEquals(subjectId, war.getSubjectFactionId());
    assertEquals(relationId, war.getRelationTypeId());
    assertEquals(governmentId, war.getGovernmentLawId());
    assertEquals(leadershipId, war.getLeadershipLawId());
    assertEquals(settlementId, war.getTargetSettlementId());
    assertTrue(war.getLedger().battles().isEmpty(), "A new war has fought no battles");
    War stored = new Database().loadWars().getFirst();
    assertEquals(goal, stored.getGoal());
    assertEquals(war.getCampaignProvinces(), stored.getCampaignProvinces());
    assertEquals(subjectId, stored.getSubjectFactionId());
    assertEquals(relationId, stored.getRelationTypeId());
    assertEquals(governmentId, stored.getGovernmentLawId());
    assertEquals(leadershipId, stored.getLeadershipLawId());
    assertEquals(settlementId, stored.getTargetSettlementId());
    // Every declared war starts in its buildup, frozen, marking when it can fight a week ahead.
    assertEquals(BattleSchedulePhase.BUILDUP, war.getBattleSchedulePhase());
    assertTrue(war.isBuildupFrozen());
    assertNull(war.getBattleDay());
    assertEquals(
        war.getAvailability().getEarliestBattleDay(), stored.getAvailability().getEarliestBattleDay());
    assertTrue(stored.isBuildupFrozen());
  }

  @Test
  void withTheBuildupOffADeclaredWarVotesOnTheNextBattleDayAtOnce() throws Exception {
    setting("warBuildupEnabled", false);
    setting("warFirstBattleDayAfterDeclare", true);
    offensiveArmy();
    graph(true, false);
    Faction attacker = fixture.saved("attacker", "Alice");
    Faction defender = fixture.saved("defender", "Bob");
    land(attacker, 1);
    land(defender, 3);

    War war = WarManager.declareWar(attacker, defender, WarGoalType.WAR, null, null);

    assertNotNull(war, () -> Said.text(WarManager.getLastDeclareError()));
    assertEquals(BattleSchedulePhase.VOTING, war.getBattleSchedulePhase());
    assertFalse(war.isBuildupFrozen());
    assertNull(war.getBattleDay());
    assertEquals(
        net.tfminecraft.simplefactions.war.campaign.runtime.BattleWindowService.scheduleDate(
                war.getStartedAt())
            .plusDays(1),
        war.getAvailability().getEarliestBattleDay());
  }

  @Test
  void warQueriesDistinguishAnActiveCoalitionFromAnEndedWarAndAnUnrelatedFaction() {
    Faction attacker = fixture.saved("attacker", "Alice");
    Faction defender = fixture.saved("defender", "Bob");
    Faction subject = fixture.saved("subject", "Cara");
    Faction unrelated = fixture.saved("unrelated", "Dave");
    fixture.subject(attacker, subject);
    War ended = WarManager.addWar(new War(0, attacker, defender));
    ended.end(WarEndReason.ADMIN_END);
    War current = WarManager.addWar(new War(2, attacker, defender));

    assertEquals(List.of(current), WarManager.getActive());
    assertEquals(1, WarManager.newId());
    assertSame(current, WarManager.findSharedActiveWar(attacker, defender));
    assertSame(current, WarManager.findSharedActiveWar(attacker, subject));
    assertTrue(WarManager.exists(attacker, subject));
    assertFalse(WarManager.existsHostile(attacker, subject));
    assertTrue(WarManager.existsHostile(attacker, defender));
    assertFalse(WarManager.existsHostile(attacker, unrelated));
    assertTrue(WarManager.isAtWar(subject));
    assertFalse(WarManager.isAtWar(unrelated));
    assertFalse(WarManager.isAtWar(null));
    assertNull(WarManager.findSharedActiveWar(null, defender));
    assertNull(WarManager.findSharedActiveWar(attacker, null));
    assertNull(WarManager.findSharedActiveWar(attacker, unrelated));
    assertNull(WarManager.getByFaction(unrelated));
    assertNull(WarManager.getById(99));
    WarManager.getActive().clear();
    assertEquals(2, WarManager.get().size());
    WarManager.get().remove(ended);
    assertSame(current, WarManager.getByFaction(attacker));
  }

  @ParameterizedTest
  @EnumSource(WarEndReason.class)
  void endingAWarDeletesItsSaveAndNotifiesOnlyItsOnlineMembers(WarEndReason reason) {
    Faction attacker = fixture.saved("attacker", "Alice");
    Faction defender = fixture.saved("defender", "Bob");
    Player alice = fixture.player("Alice");
    Player bob = fixture.player("Bob");
    Player unrelated = fixture.player("Cara");
    when(bob.isOnline()).thenReturn(false);
    War war = WarManager.addWar(new War(39, attacker, defender));
    Regiment guard = attacker.getMilitary().getRegiment("guard");
    guard.setCurrentSlots(guard.getFreeSlots() + 2);
    woundBattle(war, "attacker", "guard", 10);
    assertEquals(2, WarWounds.woundedSlots(attacker, guard));
    clearInvocations(alice, bob, unrelated);
    Said.clear();
    war.getAvailability().putBattleDay(
        net.tfminecraft.simplefactions.war.campaign.availability.LockedBattleDay.open(
            java.time.LocalDate.of(2026, 11, 20), false));

    WarManager.endWar(war, reason);

    assertFalse(war.isActive());
    assertTrue(war.getAvailability().battleDays().isEmpty(), "No battle day of an ended war is still to come");
    assertEquals(reason, war.getEndReason());
    assertNull(WarManager.getById(39));
    assertTrue(war.getLedger().isSettled());
    assertEquals(guard.getFreeSlots(), guard.getCurrentSlots(), "The wounded paid slots are lost; law slots stay");
    assertEquals(0, WarWounds.woundedSlots(attacker, guard));
    assertFalse(Files.exists(files.root.resolve("Wars/war_39.json")));
    String message =
        switch (reason) {
          case WHITE_PEACE -> "The war has ended in white peace.";
          case ATTACKER_VICTORY -> "The war has ended. The attacking side wins.";
          case DEFENDER_VICTORY -> "The war has ended. The defending side wins.";
          default -> "The war has ended.";
        };
    Said.told(alice, message);
    Said.nothing(bob);
    Said.nothing(unrelated);
  }

  @Test
  void absentWarOrEndReasonDoesNotTerminateAnExistingWar() {
    Faction attacker = fixture.saved("attacker", "Alice");
    Faction defender = fixture.saved("defender", "Bob");
    War war = WarManager.addWar(new War(40, attacker, defender));
    WarManager.endWar(null, WarEndReason.ADMIN_END);
    WarManager.endWar(war, null);
    assertTrue(war.isActive());
    assertSame(war, WarManager.getById(40));
    assertTrue(Files.exists(files.root.resolve("Wars/war_40.json")));
  }

  @Test
  void aCampaignCanBeRegeneratedFromCurrentLandAndPersistedThroughThePublicManager() {
    graph(true, false);
    Faction attacker = fixture.saved("attacker", "Alice");
    Faction defender = fixture.saved("defender", "Bob");
    land(attacker, 1);
    land(defender, 3);
    War war = WarManager.addWar(new War(41, attacker, defender));
    war.setWarType(WarType.SUBJUGATE);
    war.setGoal(WarGoalType.SUBJUGATE);

    assertTrue(WarManager.regenerateCampaign(war));

    assertEquals(List.of(1, 2, 3), war.getCampaignProvinces());
    assertEquals(3, war.getObjectiveProvinceId());
    War stored = new Database().loadWars().getFirst();
    assertEquals(war.getCampaignBattleSchedule(), stored.getCampaignBattleSchedule());
    assertFalse(war.getCampaignBattleSchedule().isEmpty());
    assertFalse(WarManager.regenerateCampaign(null));
    war.end(WarEndReason.ADMIN_END);
    assertFalse(WarManager.regenerateCampaign(war));
    when(fixture.ui.plugin.getProvinceManager()).thenReturn(null);
    assertFalse(WarManager.regenerateCampaign(war));
  }

  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void crossingAnEnemyPortBlockadeWithoutANavyCannotStartWarOrCivilWar(boolean civil) {
    offensiveArmy();
    graph(true, true);
    Faction attacker = fixture.saved("attacker", "Alice");
    Faction defender = fixture.saved("defender", "Bob");
    land(attacker, 1);
    land(defender, 3);
    defender
        .getInstallationHandler()
        .load(
            List.of(
                new Installation("harbor", "Harbor", InstallationKind.PORT, 3, 30, 0, 1000L)
                    .toData()));

    War war =
        civil
            ? WarManager.startCivilWar(
                attacker, defender, WarGoalType.CHANGE_LAW, "movement", null, null, null)
            : WarManager.declareWar(attacker, defender, WarGoalType.WAR, null, null);

    assertNull(war);
    assertTrue(
        Said.text(WarManager.getLastDeclareError()).toLowerCase(java.util.Locale.ROOT).contains("port"),
        Said.text(WarManager.getLastDeclareError()));
    assertTrue(WarManager.get().isEmpty());
  }

  @Test
  void aCivilWarValidatesRequiredInputsAndProvinceAvailability() {
    Faction attacker = fixture.saved("attacker", "Alice");
    Faction defender = fixture.saved("defender", "Bob");
    assertNull(
        WarManager.startCivilWar(
            attacker, defender, WarGoalType.CHANGE_LAW, "movement", null, null, null));
    assertEquals(Reply.of("common.provinces-disabled"), WarManager.getLastDeclareError());
    fixture.provincesEnabled(true);
    assertNull(
        WarManager.startCivilWar(
            null, defender, WarGoalType.CHANGE_LAW, "movement", null, null, null));
    assertNull(
        WarManager.startCivilWar(
            attacker, null, WarGoalType.CHANGE_LAW, "movement", null, null, null));
    assertNull(WarManager.startCivilWar(attacker, defender, null, "movement", null, null, null));
    assertTrue(Said.text(WarManager.getLastDeclareError()).contains("Could not start"));
    assertTrue(WarManager.get().isEmpty());
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 2})
  void aCivilWarStoresUniqueMainsAndBackersAndRefreshesRebelLawSlotsAfterReload(int paidSlots) {
    offensiveArmy();
    graph(true, false);
    fixture.lawGroup("government", Map.of("effects.faction.regiments", List.of("guard 4")));
    Faction attacker = fixture.saved("rebels", "Alice");
    Faction defender = fixture.saved("host", "Bob");
    Faction extra = fixture.saved("extra", "Cara");
    Faction backer = fixture.saved("backer", "Dave");
    Faction incomplete = fixture.saved("incomplete", "Elena");
    FactionManager.factions.remove(incomplete);
    incomplete.setId(null);
    land(attacker, 1);
    land(defender, 3);
    CivilWarSnapshot snapshot = new CivilWarSnapshot();
    snapshot.setHostFactionId(defender.getId());
    snapshot.setTempRebelFactionId(attacker.getId());
    attacker.getMilitary().getRegiment("guard").setCurrentSlots(7 + paidSlots);
    assertEquals(7 + paidSlots, attacker.getMilitary().getManpower(true));
    War war =
        WarManager.startCivilWar(
            attacker,
            defender,
            WarGoalType.CHANGE_LAW,
            "movement",
            Arrays.asList(null, incomplete, attacker, extra),
            Arrays.asList(null, incomplete, attacker, extra, backer, backer),
            snapshot);

    assertNotNull(war, () -> Said.text(WarManager.getLastDeclareError()));
    assertEquals(
        List.of(attacker, extra),
        war.getAttackers().getMainParticipants().stream().map(p -> p.getLeader()).toList());
    assertEquals(List.of(backer), war.getAttackers().getMainParticipants().getFirst().getBackers());
    assertTrue(war.getAttackers().getMainParticipants().stream().allMatch(p -> p.isCivilWar()));
    assertTrue(war.getDefenders().getMainParticipants().stream().allMatch(p -> p.isCivilWar()));
    assertEquals("movement", war.getMovementId());
    assertSame(snapshot, war.getCivilWarSnapshot());
    assertEquals(BattleSchedulePhase.BUILDUP, war.getBattleSchedulePhase());
    assertTrue(war.isBuildupFrozen());
    assertTrue(war.isParticipating(backer));
    int rebelSlots = attacker.getMilitary().getManpower(true);
    assertEquals(paidSlots, rebelSlots);
    assertTrue(war.getLedger().battles().isEmpty());
    WarManager.start();
    War restored = WarManager.getById(0);
    assertNotSame(war, restored);
    assertEquals("rebels", restored.getCivilWarSnapshot().getTempRebelFactionId());
    assertEquals(rebelSlots, attacker.getMilitary().getManpower(true));
    assertTrue(restored.getLedger().battles().isEmpty());
    assertTrue(restored.isParticipating(extra));
    assertTrue(restored.isParticipating(backer));
  }

  @Test
  void deJureDeclarationPreservesTheClaimedTitleWithoutAnnexingLandBeforeVictory() {
    offensiveArmy();
    graph(true, false);
    Faction attacker = fixture.saved("attacker", "Alice");
    Faction defender = fixture.saved("defender", "Bob");
    land(attacker, 1);
    land(defender, 3);
    defender.addProvince(2);
    var title = fixture.title("border", "province", 2);
    attacker.addTitle(title);

    War war = WarManager.declareWar(attacker, defender, WarGoalType.DE_JURE_ANNEX, "border", null);

    assertNotNull(war, () -> Said.text(WarManager.getLastDeclareError()));
    assertEquals("border", war.getTargetTitleId());
    assertEquals("border", new Database().loadWars().getFirst().getTargetTitleId());
    assertFalse(attacker.ownsProvince(2));
    assertTrue(defender.ownsProvince(2));
    assertEquals(2, war.getObjectiveProvinceId());
  }

  @Test
  void missingProvinceServicesPreventCampaignMutationAndWarCreation() {
    offensiveArmy();
    fixture.provincesEnabled(true);
    Faction attacker = fixture.saved("attacker", "Alice");
    Faction defender = fixture.saved("defender", "Bob");
    when(fixture.ui.plugin.getProvinceManager()).thenReturn(null);
    assertNull(WarManager.declareWar(attacker, defender, WarGoalType.WAR, null, null));
    assertTrue(Said.text(WarManager.getLastDeclareError()).contains("no campaign route"));
    assertNull(
        WarManager.startCivilWar(
            attacker, defender, WarGoalType.CHANGE_LAW, "movement", null, null, null));
    assertTrue(Said.text(WarManager.getLastDeclareError()).contains("no campaign route"));
    War candidate = new War(90, attacker, defender);
    var previousCampaign = candidate.getCampaignProvinces();
    SimpleFactions.plugin = null;
    try {
      assertFalse(WarManager.regenerateCampaign(candidate));
    } finally {
      SimpleFactions.plugin = fixture.ui.plugin;
    }
    assertSame(previousCampaign, candidate.getCampaignProvinces());
    assertTrue(WarManager.get().isEmpty());
    assertFalse(Files.exists(files.root.resolve("Wars/war_90.json")));
  }

  @Test
  void endingOneOfSeveralWarsSettlesOnlyItsOwnWounds() {
    Faction attacker = fixture.saved("attacker", "Alice");
    Faction defender = fixture.saved("defender", "Bob");
    Faction other = fixture.saved("other", "Cara");
    War retained = WarManager.addWar(new War(91, attacker, defender));
    War ended = WarManager.addWar(new War(92, attacker, other));
    Regiment guard = attacker.getMilitary().getRegiment("guard");
    guard.setCurrentSlots(guard.getFreeSlots() + 3);
    woundBattle(retained, "attacker", "guard", 5);
    woundBattle(ended, "attacker", "guard", 10);
    assertEquals(3, WarWounds.woundedSlots(attacker, guard), "One pool: both wars wound the same regiment");

    WarManager.endWar(ended);

    assertSame(retained, WarManager.getById(91));
    assertTrue(retained.isActive());
    assertNull(WarManager.getById(92));
    assertTrue(ended.getLedger().isSettled());
    assertFalse(retained.getLedger().isSettled());
    assertEquals(guard.getFreeSlots() + 1, guard.getCurrentSlots(), "Only the ended war's 2 slots are lost");
    assertEquals(1, WarWounds.woundedSlots(attacker, guard), "The other war's wound stays pending");
    assertTrue(Files.exists(files.root.resolve("Wars/war_91.json")));
    assertFalse(Files.exists(files.root.resolve("Wars/war_92.json")));
  }

  @Test
  void aLegacyRaidNeedsNoCampaignRouteWhenProvinceServicesAreUnavailable() {
    Faction attacker = fixture.saved("attacker", "Alice");
    Faction defender = fixture.saved("defender", "Bob");
    War raid = new War(93, attacker, defender);
    raid.setWarType(WarType.RAID);
    when(fixture.ui.plugin.getProvinceManager()).thenReturn(null);
    var priorCampaign = raid.getCampaignProvinces();

    assertTrue(WarManager.populateCampaignIfNeeded(raid));

    assertSame(priorCampaign, raid.getCampaignProvinces());
    assertFalse(WarManager.regenerateCampaign(raid));
    assertTrue(WarManager.get().isEmpty());
    assertFalse(Files.exists(files.root.resolve("Wars/war_93.json")));
  }

  /** Records one battle in which {@code side}'s faction loses {@code deaths} lives on paid slots of a regiment. */
  private static void woundBattle(War war, String side, String regiment, int deaths) {
    String factionId = "attacker".equals(side) ? war.getAttackers().getMainParticipants().getFirst().getLeader().getId()
        : war.getDefenders().getMainParticipants().getFirst().getLeader().getId();
    WarLedger.SideRecord wounded = new WarLedger.SideRecord(
        deaths, List.of(TestForces.faction(factionId, TestForces.paid(regiment, 100))));
    WarLedger.SideRecord untouched = new WarLedger.SideRecord(0, List.of());
    war.getLedger().addBattle("battle", "fought", "2026-01-01T00:00:00Z", 1,
        "attacker".equals(side) ? wounded : untouched, "attacker".equals(side) ? untouched : wounded);
  }

}
