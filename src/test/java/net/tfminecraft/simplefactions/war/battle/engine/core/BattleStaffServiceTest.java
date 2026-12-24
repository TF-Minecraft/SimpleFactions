package net.tfminecraft.simplefactions.war.battle.engine.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarFlag;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.war.battle.campaign.warband.CampaignWarbandLeaveBlock;
import net.tfminecraft.simplefactions.war.battle.engine.capture.CapturePoint;
import net.tfminecraft.simplefactions.war.battle.enums.BattleEndReason;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;
import net.tfminecraft.simplefactions.war.battle.enums.LifeType;
import net.tfminecraft.simplefactions.war.battle.military.BattleCasualtyLedger;
import net.tfminecraft.simplefactions.war.battle.persistence.BattlePersistenceService;
import net.tfminecraft.simplefactions.war.battle.ui.BattleStaffNotices;
import net.tfminecraft.simplefactions.war.battle.ui.BattleWatchService;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.managers.LogManager;

class BattleStaffServiceTest {
	private MockedStatic<Bukkit> bukkit;
	private MockedStatic<BattlePersistenceService> persistence;
	private MockedStatic<BattleStaffNotices> notices;
	private MockedStatic<BattleEndSupport> endSupport;
	private Battle battle;
	private BattleSide attacker;
	private BattleSide defender;
	private Player soldier;
	private Location spawn;

	@BeforeEach
	void setUp() {
		bukkit = mockStatic(Bukkit.class);
		bukkit.when(() -> Bukkit.createBossBar(anyString(), any(BarColor.class), any(BarStyle.class), any(BarFlag[].class)))
				.thenAnswer(call -> mock(BossBar.class));
		bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of());
		persistence = mockStatic(BattlePersistenceService.class);
		notices = mockStatic(BattleStaffNotices.class);
		endSupport = mockStatic(BattleEndSupport.class);
		battle = new Battle("b1");
		battle.setBattleType(BattleType.FIELD);
		attacker = new BattleSide("attacker", LifeType.COLLECTIVE, 10);
		defender = new BattleSide("defender", LifeType.COLLECTIVE, 8);
		battle.addSide(attacker);
		battle.addSide(defender);
		soldier = mock(Player.class);
		when(soldier.getUniqueId()).thenReturn(UUID.randomUUID());
		when(soldier.getScoreboard()).thenReturn(mock(Scoreboard.class));
		Warband band = mock(Warband.class);
		when(band.getPlayers()).thenReturn(new ArrayList<>(List.of(soldier)));
		attacker.addBand(band);
		spawn = mock(Location.class);
		attacker.setSpawn(spawn);
		defender.addBand(mock(Warband.class));
		battle.setStarted(true);
		battle.snapshotStart();
	}

	@AfterEach
	void tearDown() {
		BattleWatchService.resetForTests();
		CampaignWarbandLeaveBlock.resetForTests();
		BattleRespawnRouting.resetForTests();
		BattleCasualtyLedger.resetForTests();
		endSupport.close();
		notices.close();
		persistence.close();
		bukkit.close();
	}

	@Test
	void restartPutsLivesPointsCasualtiesAndSoldiersBackToTheStart() {
		CapturePoint point = new CapturePoint("A", mock(Location.class), defender, 100);
		battle.addPoint(point);
		battle.snapshotStart();
		battle.getPointManager().setPoints(battle.getPoints());
		CapturePoint live = battle.getPointManager().getPoints().getFirst();
		live.setController(attacker);
		live.setCaptureProgress(70);
		battle.setControl("attacker", 250);
		point.setController(attacker);
		point.setCaptureProgress(40);
		attacker.tickLife();
		battle.setRecordedSideCasualty("attacker", 3);
		CampaignWarbandLeaveBlock.block("b1", "w", UUID.randomUUID());
		BattleRespawnRouting.scheduleJailRespawn(soldier.getUniqueId(), true);
		battle.setStartedAt(Instant.EPOCH);
		battle.stats().fighters.put("ghost", new net.tfminecraft.simplefactions.war.stats.FighterStats());

		BattleStaffService.Result result = BattleStaffService.restart(battle, "Staff");
		assertTrue(battle.getStats().fighters.isEmpty());

		assertTrue(result.ok());
		assertEquals("You restarted b1. Lives: attacker 10, defender 8.", Said.text(result.message()));
		assertEquals(10, attacker.getLives());
		assertSame(defender, point.getController());
		assertEquals(100, point.getCaptureProgress());
		assertSame(defender, battle.getPointManager().getPoints().getFirst().getController());
		assertEquals(100, battle.getPointManager().getPoints().getFirst().getCaptureProgress());
		assertEquals(0.0, battle.getControl("attacker"));
		assertTrue(battle.getRecordedSideCasualties().isEmpty());
		assertTrue(battle.getStartedAt().isAfter(Instant.EPOCH));
		assertFalse(BattleRespawnRouting.consumeJailRespawn(soldier.getUniqueId()));
		verify(soldier).teleport(spawn);
		Said.title(soldier, "Battle restarted", "Staff restarted the battle", 5, 50, 5);
		persistence.verify(() -> BattlePersistenceService.persistBattle(battle));
		notices.verify(() -> BattleStaffNotices.toStaff(
				Said.saying("Staff restarted b1. Lives: attacker 10, defender 8."), eq("Staff")));
	}

	@Test
	void theVehicleSwitchIsForCampaignBattlesAndTellsTheOtherStaff() {
		BattleStaffService.Result refused = BattleStaffService.setAllVehiclesUsable(battle, true, "Staff");
		assertFalse(refused.ok());
		Said.refusal("Only campaign battles limit vehicles, so there is nothing to switch.", refused.message());
		assertFalse(BattleStaffService.setAllVehiclesUsable(null, true, "Staff").ok());
		assertFalse(battle.isAllVehiclesUsable());

		battle.setWarId(4);
		BattleStaffService.Result on = BattleStaffService.setAllVehiclesUsable(battle, true, "Staff");
		assertTrue(on.ok());
		assertEquals("You let either side use every vehicle in b1, ignoring installation commitments.", Said.text(on.message()));
		assertTrue(battle.isAllVehiclesUsable());
		notices.verify(() -> BattleStaffNotices.toStaff(
				Said.saying("Staff let either side use every vehicle in b1, ignoring installation commitments."), eq("Staff")));

		BattleStaffService.Result off = BattleStaffService.setAllVehiclesUsable(battle, false, "Staff");
		assertEquals("You restored the normal vehicle rules in b1.", Said.text(off.message()));
		assertFalse(battle.isAllVehiclesUsable());
		persistence.verify(() -> BattlePersistenceService.persistBattle(battle), org.mockito.Mockito.times(2));
	}

	@Test
	void restartingABattleSavedBeforeStartStatesSaysWhatItCouldNotReset() {
		defender.setStartLives(null);
		assertTrue(Said.text(BattleStaffService.restart(battle, "Staff").message()).endsWith("capture points stayed as they were."));
	}

	@Test
	void restartWithoutASpawnLeavesSoldiersWhereTheyStand() {
		attacker.setSpawn(null);
		BattleStaffService.restart(battle, "Staff");
		verify(soldier, never()).teleport(any(Location.class));
	}

	@Test
	void restartingASiegeRefillsTheHoldTimerAndASequentialFieldResyncsItsPoints() {
		battle.setBattleType(BattleType.SIEGE);
		battle.setContestDurationSeconds(90);
		battle.setContestHoldRemainingSeconds(5);
		BattleStaffService.restart(battle, "Staff");
		assertEquals(90, battle.getContestHoldRemainingSeconds());

		battle.setBattleType(BattleType.FIELD);
		battle.setCapturePointsEnabled(true);
		battle.setSequentialCapture(true);
		assertTrue(BattleStaffService.restart(battle, "Staff").ok());
	}

	@Test
	void onlyRunningFieldOrSiegeBattlesCanBeRestartedOrStopped() {
		Said.refusal("That battle is not running.", BattleStaffService.restart(null, "Staff").message());
		battle.setBattleType(BattleType.RAID);
		Said.refusal("Raids cannot be stopped. End the raid instead.", BattleStaffService.abort(battle, "Staff").message());
		battle.setStarted(false);
		assertFalse(BattleStaffService.restart(battle, "Staff").ok());
	}

	@Test
	void abortStopsWithoutAResultAndHoldsTheBattle() {
		attacker.tickLife();
		battle.setWarId(4);

		battle.stats();
		BattleStaffService.Result result = BattleStaffService.abort(battle, "Staff");
		assertNull(battle.getStats());

		assertTrue(result.ok());
		assertTrue(Said.text(result.message()).endsWith("(/war admin schedule 4 battlestart) or set a new battle day (setday)."));
		assertFalse(battle.hasStarted());
		assertTrue(battle.isStaffHold());
		assertEquals(10, attacker.getLives());
		Said.title(soldier, "Battle stopped", "Staff stopped the battle. No result was recorded.", 5, 50, 5);
		endSupport.verifyNoInteractions();
	}

	@Test
	void abortingTheWarsFirstBattleGivesBackItsPreBattleOptions() {
		battle.setWarId(4);
		net.tfminecraft.simplefactions.war.core.War war = mock(net.tfminecraft.simplefactions.war.core.War.class);
		try (MockedStatic<net.tfminecraft.simplefactions.managers.WarManager> wars =
				mockStatic(net.tfminecraft.simplefactions.managers.WarManager.class)) {
			wars.when(() -> net.tfminecraft.simplefactions.managers.WarManager.getById(4)).thenReturn(war);
			battle.setFirstBattleOfWar(true);
			BattleStaffService.abort(battle, "Staff");
			verify(war).setFirstBattleStarted(false);
			wars.verify(() -> net.tfminecraft.simplefactions.managers.WarManager.persist(war));

			// A later battle (after raids, a no-winner end or autoresolve) leaves the flag alone.
			battle.setFirstBattleOfWar(false);
			battle.setStarted(true);
			BattleStaffService.abort(battle, "Staff");
			verify(war).setFirstBattleStarted(false);
		}
	}

	@Test
	void onlyAPreparedCampaignBattleStartsOnRelease() {
		assertFalse(BattleStaffService.startsOnRelease(null));
		battle.setStarted(true);
		battle.setWarId(4);
		assertFalse(BattleStaffService.startsOnRelease(battle));
		battle.setStarted(false);
		battle.setWarId(null);
		assertFalse(BattleStaffService.startsOnRelease(battle));
	}

	@Test
	void releasingAnOverdueCampaignBattleSaysItStartsAtOnce() {
		battle.setStarted(false);
		battle.setWarId(4);
		net.tfminecraft.simplefactions.war.core.War war = mock(net.tfminecraft.simplefactions.war.core.War.class);
		try (MockedStatic<net.tfminecraft.simplefactions.managers.WarManager> wars =
				mockStatic(net.tfminecraft.simplefactions.managers.WarManager.class)) {
			wars.when(() -> net.tfminecraft.simplefactions.managers.WarManager.getById(4)).thenReturn(war);
			assertTrue(Said.text(BattleStaffService.hold(battle, true, "Staff").message()).endsWith("will not start on schedule."));
			String due = "It starts when its battle is scheduled and due.";
			assertTrue(Said.text(BattleStaffService.hold(battle, false, "Staff").message()).endsWith(due));
			when(war.getScheduledBattleAt()).thenReturn(Instant.EPOCH);
			assertTrue(Said.text(BattleStaffService.hold(battle, false, "Staff").message()).endsWith(due));
			when(war.getBattleSchedulePhase()).thenReturn(net.tfminecraft.simplefactions.war.enums.BattleSchedulePhase.SCHEDULED);
			assertTrue(Said.text(BattleStaffService.hold(battle, false, "Staff").message()).endsWith("starts within a minute."));
			when(war.getScheduledBattleAt()).thenReturn(null);
			assertTrue(Said.text(BattleStaffService.hold(battle, false, "Staff").message()).endsWith(due));
			when(war.getScheduledBattleAt()).thenReturn(Instant.now().plusSeconds(3600));
			assertTrue(Said.text(BattleStaffService.hold(battle, false, "Staff").message()).endsWith(due));
		}
	}

	@Test
	void correctingARaidsLivesLeavesItsOwnBarsAlone() {
		battle.setCampaignRaid(true);
		BattleStaffService.adjustLives(battle, "defender", "set", 5, "Staff");
		assertEquals(5, defender.getLives());
	}

	@Test
	void endingLeavesTheStaffNoticeToTheBattlesEndEvent() {
		BattleStaffService.end(battle, null, "Staff");
		notices.verifyNoInteractions();
	}

	@Test
	void abortingAManualBattlePointsToTheEditor() {
		assertTrue(Said.text(BattleStaffService.abort(battle, "Staff").message()).endsWith("(/battle edit)."));
	}

	@Test
	void endChecksTheBattleAndTheWinner() {
		Said.refusal("That battle is not running.", BattleStaffService.end(null, null, "Staff").message());
		Said.refusal("No side nobody in this battle.", BattleStaffService.end(battle, "nobody", "Staff").message());
		battle.setStarted(false);
		assertFalse(BattleStaffService.end(battle, null, "Staff").ok());
	}

	@Test
	void endWithAWinnerUsesTheSidesOwnIdAndSavesAManualBattle() {
		BattleStaffService.Result result = BattleStaffService.end(battle, "ATTACKER", "Staff");

		assertEquals("You ended b1 with attacker as the winner.", Said.text(result.message()));
		endSupport.verify(() -> BattleEndSupport.endBattle(battle, "attacker", BattleEndReason.SIDE_WIN));
		persistence.verify(() -> BattlePersistenceService.persistBattle(battle));
	}

	@Test
	void endWithNoWinnerLeavesTheCampaignBattleToItsResult() {
		battle.setWarId(4);

		assertEquals("You ended b1 with no winner.", Said.text(BattleStaffService.end(battle, null, "Staff").message()));

		endSupport.verify(() -> BattleEndSupport.endBattle(battle, null, BattleEndReason.TIMER));
		persistence.verify(() -> BattlePersistenceService.persistBattle(battle), never());
	}

	@Test
	void holdOnlyAppliesToABattleThatIsNotRunning() {
		Said.refusal("No such battle.", BattleStaffService.hold(null, true, "Staff").message());
		assertFalse(BattleStaffService.hold(battle, true, "Staff").ok());
		battle.setStarted(false);

		assertEquals("You put b1 on hold.", Said.text(BattleStaffService.hold(battle, true, "Staff").message()));
		assertTrue(battle.isStaffHold());
		assertEquals("You released the hold on b1.", Said.text(BattleStaffService.hold(battle, false, "Staff").message()));
		assertFalse(battle.isStaffHold());
	}

	@Test
	void livesCanBeAddedRemovedOrSetDuringTheBattle() {
		assertEquals("You changed attacker lives in b1 from 10 to 13.", Said.text(BattleStaffService.adjustLives(battle, "attacker", "ADD", 3, "Staff").message()));
		BattleStaffService.adjustLives(battle, "attacker", "remove", 20, "Staff");
		assertEquals(0, attacker.getLives());
		BattleStaffService.adjustLives(battle, "attacker", "set", Integer.MAX_VALUE, "Staff");
		assertEquals(Integer.MAX_VALUE, attacker.getLives());
		assertEquals(Integer.valueOf(10), attacker.getStartLives());
	}

	@Test
	void livesCorrectionsAreChecked() {
		assertFalse(BattleStaffService.adjustLives(null, "attacker", "add", 1, "Staff").ok());
		Said.refusal("No side x in this battle.", BattleStaffService.adjustLives(battle, "x", "add", 1, "Staff").message());
		Said.refusal("The amount must be 0 or more.", BattleStaffService.adjustLives(battle, "attacker", "add", -1, "Staff").message());
		Said.refusal("Use add, remove or set.", BattleStaffService.adjustLives(battle, "attacker", "double", 1, "Staff").message());
		battle.setStarted(false);
		assertFalse(BattleStaffService.adjustLives(battle, "attacker", "add", 1, "Staff").ok());
	}

	@Test
	void beforeACampaignBattleStaffSetTheLivesASideStartsWith() {
		battle.setStarted(false);
		battle.setWarId(7);
		net.tfminecraft.simplefactions.war.core.War war = mock(net.tfminecraft.simplefactions.war.core.War.class);
		try (MockedStatic<net.tfminecraft.simplefactions.managers.WarManager> wars =
				mockStatic(net.tfminecraft.simplefactions.managers.WarManager.class);
				MockedStatic<net.tfminecraft.simplefactions.war.battle.military.BattleLivesService> lives =
						mockStatic(net.tfminecraft.simplefactions.war.battle.military.BattleLivesService.class)) {
			wars.when(() -> net.tfminecraft.simplefactions.managers.WarManager.getById(7)).thenReturn(war);
			lives.when(() -> net.tfminecraft.simplefactions.war.battle.military.BattleLivesService
					.previewCampaignSideLives(war, battle, "attacker"))
					.thenAnswer(call -> new net.tfminecraft.simplefactions.war.battle.military.BattleLivesService
							.SideLivesPreview(4, 20, 2, attacker.getLivesOverride() == null ? 18 : attacker.getLivesOverride(), 0));

			assertEquals("You set attacker to start b1 with 25 lives (was 18). Use auto to go back to what its forces give.", Said.text(BattleStaffService.adjustLives(battle, "attacker", "add", 7, "Staff").message()));
			assertEquals(Integer.valueOf(25), attacker.getLivesOverride());
			BattleStaffService.adjustLives(battle, "attacker", "remove", 100, "Staff");
			assertEquals(Integer.valueOf(0), attacker.getLivesOverride());
			Said.refusal("Use add, remove, set or auto.", BattleStaffService.adjustLives(battle, "attacker", "double", 1, "Staff").message());
			assertEquals("You put attacker back on the lives its forces give in b1 (18 now).", Said.text(BattleStaffService.adjustLives(battle, "attacker", "AUTO", 0, "Staff").message()));
			assertNull(attacker.getLivesOverride());

			battle.setWarId(8);
			Said.refusal("That battle is not running. Set its lives before it starts with /battle setlives.", BattleStaffService.adjustLives(battle, "attacker", "set", 3, "Staff").message());
			battle.setWarId(null);
			assertFalse(BattleStaffService.adjustLives(battle, "attacker", "set", 3, "Staff").ok());
		}
	}

	private static void assertSame(Object expected, Object actual) {
		org.junit.jupiter.api.Assertions.assertSame(expected, actual);
	}

	@Test
	void theLogKeepsTheNameAsItIsStoredAndStaffReadItInColour() {
		battle.setDisplayName("Battle of §cVarn");
		try (MockedStatic<LogManager> log = mockStatic(LogManager.class)) {
			BattleStaffService.Result result = BattleStaffService.setAllVehiclesUsable(battle, true, "Staff");
			assertFalse(result.ok());
			battle.setWarId(4);
			result = BattleStaffService.setAllVehiclesUsable(battle, true, "Staff");
			assertEquals("You let either side use every vehicle in Battle of Varn, ignoring installation commitments.",
					Said.text(result.message()));
			assertTrue(result.message().legacy().contains("§cVarn"), result.message().legacy());
			log.verify(() -> LogManager.war("STAFF_BATTLE_%s battle=%s war=%s by=%s: %s", "VEHICLES_ALL", "b1", 4, "Staff",
					"let either side use every vehicle in Battle of §cVarn, ignoring installation commitments."));
		}
	}
}
