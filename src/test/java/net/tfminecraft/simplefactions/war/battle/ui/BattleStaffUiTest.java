package net.tfminecraft.simplefactions.war.battle.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarFlag;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.managers.StaffJoins;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.utils.Permissions;
import net.tfminecraft.simplefactions.war.battle.engine.capture.CapturePoint;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleStaffService;
import net.tfminecraft.simplefactions.war.battle.enums.BattleEndReason;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;
import net.tfminecraft.simplefactions.war.battle.enums.LifeType;
import net.tfminecraft.simplefactions.war.battle.events.BattleEndedEvent;
import net.tfminecraft.simplefactions.war.battle.events.BattleStartedEvent;
import net.tfminecraft.simplefactions.war.battle.persistence.BattlePersistenceService;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandManager;

class BattleStaffUiTest {
	private MockedStatic<Bukkit> bukkit;
	private MockedStatic<BattleStaffService> staff;
	private MockedStatic<BattlePersistenceService> persistence;
	private final List<Player> online = new ArrayList<>();
	private Battle battle;
	private BattleSide attacker;
	private BattleSide defender;
	private Player admin;
	private Player soldier;
	private boolean capEnabled;
	private int capMinutes;

	@BeforeEach
	void setUp() {
		BattleManager.resetForTests();
		WarbandManager.get().clear();
		bukkit = mockStatic(Bukkit.class);
		bukkit.when(() -> Bukkit.createBossBar(anyString(), any(BarColor.class), any(BarStyle.class), any(BarFlag[].class)))
				.thenAnswer(call -> mock(BossBar.class));
		bukkit.when(Bukkit::getOnlinePlayers).thenAnswer(call -> online);
		staff = mockStatic(BattleStaffService.class);
		persistence = mockStatic(BattlePersistenceService.class);
		battle = new Battle("b1");
		battle.setBattleType(BattleType.FIELD);
		attacker = new BattleSide("attacker", LifeType.COLLECTIVE, 10);
		defender = new BattleSide("defender", LifeType.COLLECTIVE, 8);
		battle.addSide(attacker);
		battle.addSide(defender);
		soldier = player("Soldier", false, false);
		Warband band = mock(Warband.class);
		when(band.getPlayers()).thenReturn(new ArrayList<>(List.of(soldier)));
		attacker.addBand(band);
		BattleManager.addBattle(battle);
		admin = player("Admin", true, false);
		capEnabled = Cache.battleTimeCapEnabled;
		capMinutes = Cache.battleTimeCapMinutes;
	}

	@AfterEach
	void tearDown() {
		Cache.battleTimeCapEnabled = capEnabled;
		Cache.battleTimeCapMinutes = capMinutes;
		BattleWatchService.resetForTests();
		BattleManager.resetForTests();
		WarbandManager.get().clear();
		persistence.close();
		staff.close();
		bukkit.close();
	}

	private Player player(String name, boolean simplefactionsAdmin, boolean warbandsAdmin) {
		Player player = mock(Player.class);
		when(player.getName()).thenReturn(name);
		when(player.getUniqueId()).thenReturn(UUID.nameUUIDFromBytes(name.getBytes()));
		when(player.hasPermission(Permissions.Permission_Admin)).thenReturn(simplefactionsAdmin);
		when(player.hasPermission(BattlePermissions.Permission_Admin)).thenReturn(warbandsAdmin);
		online.add(player);
		return player;
	}

	// --- watch ---

	@Test
	void watchingAddsTheStaffMemberToEverySideBarAndAgainStops() {
		battle.setStarted(true);

		assertEquals("Watching b1: you now see every side's lives. Run the same command again to stop.",
				Said.text(BattleWatchService.toggle(admin, battle)));
		assertEquals("b1", BattleWatchService.watching(admin.getUniqueId()));
		assertEquals("Stopped watching b1.", Said.text(BattleWatchService.toggle(admin, battle)));
		assertNull(BattleWatchService.watching(admin.getUniqueId()));
		assertEquals("You are not watching a battle.", Said.text(BattleWatchService.stop(admin)));
	}

	@Test
	void watchingNeedsARunningNonRaidBattle() {
		Said.refusal("b1 is not running.", BattleWatchService.toggle(admin, battle));
		battle.setStarted(true);
		battle.setBattleType(BattleType.RAID);
		Said.refusal("Raids show their own bars to the raiders. Use /battle info b1.",
				BattleWatchService.toggle(admin, battle));
	}

	@Test
	void stoppingKeepsAFightersBarAndCopesWithABattleThatIsGone() {
		battle.setStarted(true);
		BattleWatchService.toggle(soldier, battle);
		BattleWatchService.stop(soldier);
		BattleWatchService.toggle(admin, battle);
		BattleManager.resetForTests();
		assertEquals("Stopped watching b1.", Said.text(BattleWatchService.stop(admin)));
	}

	@Test
	void watchingAnotherBattleSwitchesAndEndingABattleForgetsItsWatchers() {
		battle.setStarted(true);
		Battle other = new Battle("b2");
		other.setStarted(true);
		BattleManager.addBattle(other);
		BattleWatchService.toggle(admin, battle);
		BattleWatchService.toggle(admin, other);
		assertEquals("b2", BattleWatchService.watching(admin.getUniqueId()));
		BattleWatchService.clearBattle("B2");
		assertNull(BattleWatchService.watching(admin.getUniqueId()));
	}

	// --- notices ---

	@Test
	void staffNoticesSkipTheActorAndNonStaff() {
		Player other = player("Other", false, true);
		BattleStaffNotices.toStaff(Reply.finished("hi"), "admin");
		Said.times(0, admin, "hi");
		Said.told(other, "hi");
		Said.times(0, soldier, "hi");
	}

	@Test
	void startAndEndAreAnnouncedToStaff() {
		BattleStaffNotices notices = new BattleStaffNotices();
		notices.onStarted(new BattleStartedEvent("b1", BattleType.SIEGE, 3, Set.of(), Set.of()));
		Said.told(admin, "b1 started (siege). Watch: /battle watch b1, details: /battle info b1");
		notices.onStarted(new BattleStartedEvent("gone", null, null, Set.of(), Set.of()));
		Said.part(admin, "gone started (battle)");

		Map<String, Integer> casualties = new LinkedHashMap<>();
		casualties.put("attacker", 3);
		casualties.put("defender", 5);
		notices.onEnded(ended("b1", "attacker", casualties));
		Said.told(admin, "b1 is over: attacker won, casualties attacker 3, defender 5.");
		notices.onEnded(ended("b1", null, Map.of()));
		Said.told(admin, "b1 is over: ended with no winner.");
		notices.onEnded(ended("b1", null, null));
	}

	private static BattleEndedEvent ended(String id, String winner, Map<String, Integer> casualties) {
		BattleEndedEvent event = mock(BattleEndedEvent.class);
		when(event.getBattleId()).thenReturn(id);
		when(event.hasWinner()).thenReturn(winner != null);
		when(event.getWinningSideId()).thenReturn(winner);
		when(event.getSideCasualties()).thenReturn(casualties);
		when(event.getEndReason()).thenReturn(BattleEndReason.TIMER);
		return event;
	}

	@Test
	void quittingStopsWatching() {
		battle.setStarted(true);
		BattleWatchService.toggle(admin, battle);
		BattleStaffNotices notices = new BattleStaffNotices();
		notices.onQuit(new PlayerQuitEvent(admin, (String) null));
		assertNull(BattleWatchService.watching(admin.getUniqueId()));
		notices.onQuit(new PlayerQuitEvent(admin, (String) null));
	}

	// --- info ---

	@Test
	void infoShowsARunningCampaignSiege() {
		Cache.battleTimeCapEnabled = true;
		Cache.battleTimeCapMinutes = 60;
		battle.setBattleType(BattleType.SIEGE);
		battle.setWarId(2);
		battle.setProvinceId(199);
		battle.setStarted(true);
		Instant now = Instant.parse("2026-11-08T10:00:00Z");
		battle.setStartedAt(now.minusSeconds(65));
		battle.setContestHoldRemainingSeconds(30);
		battle.setRecordedSideCasualty("attacker", 4);
		attacker.restoreLives(10, 10);
		battle.addPoint(new CapturePoint("A", null, attacker, 60));
		battle.addPoint(new CapturePoint("B", null, null, 0));

		List<String> lines = Said.texts(BattleInfoFormatter.lines(battle, now));

		assertEquals(List.of(
				"Battle b1 (b1, siege, war 2, province 199)",
				"State: running for 1:05",
				"Time cap in: 58:55",
				"Siege hold timer: 30s",
				"■ attacker: 10/10 lives, 1/0 online, 4 casualties",
				"■ defender: 8 lives, 0/0 online, 0 casualties",
				"■ Point A: attacker 60%",
				"■ Point B: nobody"), lines);
	}

	@Test
	void infoCoversBattlesWithoutTimers() {
		Instant now = Instant.now();
		assertEquals("State: not started", Said.text(BattleInfoFormatter.lines(battle, now).get(1)));
		battle.setStaffHold(true);
		assertEquals("State: on hold by staff", Said.text(BattleInfoFormatter.lines(battle, now).get(1)));
		battle.setStarted(true);
		assertEquals("State: running", Said.text(BattleInfoFormatter.lines(battle, now).get(1)));
		battle.setBattleType(null);
		assertTrue(Said.text(BattleInfoFormatter.lines(battle, now).get(0)).contains("(b1, battle)"));

		battle.setWarId(1);
		battle.setStartedAt(now);
		Cache.battleTimeCapEnabled = false;
		assertFalse(String.join("", Said.texts(BattleInfoFormatter.lines(battle, now))).contains("Time cap"));
		Cache.battleTimeCapEnabled = true;
		Cache.battleTimeCapMinutes = 0;
		assertFalse(String.join("", Said.texts(BattleInfoFormatter.lines(battle, now))).contains("Time cap"));
		Cache.battleTimeCapMinutes = 10;
		battle.setBattleType(BattleType.RAID);
		assertFalse(String.join("", Said.texts(BattleInfoFormatter.lines(battle, now))).contains("Time cap"));
		battle.setBattleType(BattleType.FIELD);
		assertTrue(String.join("", Said.texts(BattleInfoFormatter.lines(battle, now))).contains("Time cap in: 10:00"));
		battle.setWarId(null);
		assertFalse(String.join("", Said.texts(BattleInfoFormatter.lines(battle, now))).contains("Time cap"));
		battle.setWarId(1);
		battle.setStartedAt(null);
		assertFalse(String.join("", Said.texts(BattleInfoFormatter.lines(battle, now))).contains("Time cap"));
		battle.setStarted(false);
		battle.setStartedAt(now);
		assertFalse(String.join("", Said.texts(BattleInfoFormatter.lines(battle, now))).contains("Time cap"));
	}

	// --- commands ---

	private boolean battleCommand(String... args) {
		return BattleStaffCommands.battle(admin, args);
	}

	@Test
	void unknownSubcommandsAreLeftToTheOldHandler() {
		assertFalse(battleCommand("edit", "b1"));
		assertFalse(BattleStaffCommands.warband(admin, new String[] {"forcekick", "w"}));
		assertFalse(BattleStaffCommands.warband(admin, new String[] {"toggleopen"}));
		assertFalse(BattleStaffCommands.warband(admin, new String[] {"list"}));
	}

	@Test
	void battleCommandsNeedAKnownBattle() {
		assertTrue(battleCommand("info"));
		Said.told(admin, "Usage: /battle info <battleId>");
		assertTrue(battleCommand("info", "nope"));
		Said.refused(admin, "There is no battle with the id nope");
	}

	@Test
	void watchAndInfoRunStraightAway() {
		battle.setStarted(true);
		battleCommand("watch", "b1");
		assertEquals("b1", BattleWatchService.watching(admin.getUniqueId()));
		battleCommand("watch", "off");
		assertNull(BattleWatchService.watching(admin.getUniqueId()));
		battleCommand("info", "b1");
		Said.told(admin, "Battle b1 (b1, field)");
	}

	@Test
	void restartAbortAndEndAskFirst() {
		battle.setStarted(true);
		battleCommand("restart", "b1");
		Said.told(admin, "This cannot be undone: " + BattleStaffCommands.RESTART_RISK.plain());
		staff.verifyNoInteractions();
	}

	@Test
	void confirmedCommandsReachTheService() {
		staff.when(() -> BattleStaffService.restart(battle, "Admin")).thenReturn(new BattleStaffService.Result(true, Reply.finished("R")));
		staff.when(() -> BattleStaffService.abort(battle, "Admin")).thenReturn(new BattleStaffService.Result(true, Reply.finished("A")));
		staff.when(() -> BattleStaffService.end(battle, null, "Admin")).thenReturn(new BattleStaffService.Result(true, Reply.finished("N")));
		staff.when(() -> BattleStaffService.end(battle, "attacker", "Admin"))
				.thenReturn(new BattleStaffService.Result(false, Reply.of("battle.admin.failed", "reason", "W")));
		staff.when(() -> BattleStaffService.hold(battle, true, "Admin")).thenReturn(new BattleStaffService.Result(true, Reply.finished("H")));
		staff.when(() -> BattleStaffService.hold(battle, false, "Admin")).thenReturn(new BattleStaffService.Result(true, Reply.finished("O")));
		staff.when(() -> BattleStaffService.adjustLives(battle, "attacker", "add", 2, "Admin"))
				.thenReturn(new BattleStaffService.Result(true, Reply.finished("L")));

		battleCommand("restart", "b1", "confirm");
		battleCommand("abort", "b1", "confirm");
		battleCommand("end", "b1", "confirm");
		battleCommand("end", "b1", "nowinner", "confirm");
		battleCommand("end", "b1", "attacker", "confirm");
		battleCommand("hold", "b1", "on");
		battleCommand("lives", "b1", "attacker", "add", "2");

		Said.told(admin, "R");
		Said.told(admin, "A");
		Said.times(2, admin, "N");
		Said.refused(admin, "W");
		Said.told(admin, "H");
		Said.told(admin, "L");
	}

	@Test
	void holdAndLivesCheckTheirArguments() {
		staff.when(() -> BattleStaffService.hold(battle, false, "Admin")).thenReturn(new BattleStaffService.Result(true, Reply.finished("O")));
		battleCommand("hold", "b1");
		battleCommand("hold", "b1", "maybe");
		Said.times(2, admin, "Usage: /battle hold <battleId> on|off");
		battleCommand("lives", "b1", "attacker");
		Said.told(admin, "Usage: /battle lives <battleId> <sideId> add|remove|set <amount>, or auto before a campaign battle starts");
		battleCommand("lives", "b1", "attacker", "add", "lots");
		Said.refused(admin, "The amount must be a whole number.");
		staff.when(() -> BattleStaffService.adjustLives(battle, "attacker", "auto", 0, "Admin"))
				.thenReturn(new BattleStaffService.Result(true, Reply.finished("Back to the forces")));
		battleCommand("lives", "b1", "attacker", "AUTO");
		Said.told(admin, "Back to the forces");
		battleCommand("hold", "b1", "off");
		staff.verify(() -> BattleStaffService.hold(battle, false, "Admin"));
	}

	@Test
	void releasingAHoldThatStartsAnOverdueBattleAsksFirst() {
		staff.when(() -> BattleStaffService.hold(battle, false, "Admin")).thenReturn(new BattleStaffService.Result(true, Reply.finished("O")));
		staff.when(() -> BattleStaffService.hold(battle, true, "Admin")).thenReturn(new BattleStaffService.Result(true, Reply.finished("H")));
		staff.when(() -> BattleStaffService.startsOnRelease(battle)).thenReturn(true);
		battleCommand("hold", "b1", "off");
		Said.told(admin, "O");
		battle.setStaffHold(true);
		battleCommand("hold", "b1", "on");
		Said.told(admin, "H");
		battleCommand("hold", "b1", "off");
		Said.told(admin, "This cannot be undone: " + BattleStaffCommands.RELEASE_RISK.plain());
		battleCommand("hold", "b1", "off", "confirm");
		Said.times(2, admin, "O");
		staff.when(() -> BattleStaffService.startsOnRelease(battle)).thenReturn(false);
		battleCommand("hold", "b1", "off");
		Said.times(3, admin, "O");
	}

	@Test
	void endingForASideThatDoesNotExistShowsTheErrorWithoutAsking() {
		battle.setStarted(true);
		staff.when(() -> BattleStaffService.end(battle, "nobody", "Admin"))
				.thenReturn(new BattleStaffService.Result(false, Reply.of("battle.admin.failed", "reason", "No side nobody in this battle.")));
		battleCommand("end", "b1", "nobody");
		Said.refused(admin, "No side nobody in this battle.");
		battleCommand("end", "b1", "defender");
		Said.told(admin, "This cannot be undone: " + BattleStaffCommands.END_RISK.plain());
	}

	@Test
	void takingASideToZeroLivesAsksFirst() {
		assertNull(BattleStaffCommands.livesRisk(battle, new String[] {"lives", "b1", "attacker"}));
		assertNull(BattleStaffCommands.livesRisk(battle, new String[] {"lives", "b1", "nobody", "set", "0"}));
		assertNull(BattleStaffCommands.livesRisk(battle, new String[] {"lives", "b1", "attacker", "set", "x"}));
		assertNull(BattleStaffCommands.livesRisk(battle, new String[] {"lives", "b1", "attacker", "set", "1"}));
		assertNull(BattleStaffCommands.livesRisk(battle, new String[] {"lives", "b1", "attacker", "remove", "9"}));
		assertNull(BattleStaffCommands.livesRisk(battle, new String[] {"lives", "b1", "attacker", "add", "0"}));
		assertEquals("leaves attacker with no lives. If nobody on that side can still fight, the side loses the battle on the next check.",
				BattleStaffCommands.livesRisk(battle, new String[] {"lives", "b1", "attacker", "set", "0"}).plain());
		assertTrue(BattleStaffCommands.livesRisk(battle, new String[] {"lives", "b1", "attacker", "REMOVE", "10"}) != null);

		battle.setStarted(true);
		battleCommand("lives", "b1", "attacker", "set", "0");
		staff.verifyNoInteractions();
		staff.when(() -> BattleStaffService.adjustLives(battle, "attacker", "set", 0, "Admin"))
				.thenReturn(new BattleStaffService.Result(true, Reply.finished("Z")));
		battleCommand("lives", "b1", "attacker", "set", "0", "confirm");
		Said.told(admin, "Z");
	}

	@Test
	void forcekickDuringARunningBattleAsksFirst() {
		Warband band = Warband.createWithMemberIds("w1", UUID.randomUUID(), false);
		WarbandManager.addWarband(band);
		Player lead = player("Lead", false, true);
		assertFalse(BattleStaffCommands.warband(lead, new String[] {"confirm"}));
		battle.setStarted(true);
		var context = new net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService.CampaignBattleContext(
				battle, "attacker", mock(net.tfminecraft.simplefactions.war.core.War.class));
		try (MockedStatic<StaffJoins> joins = mockStatic(StaffJoins.class);
				MockedStatic<net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService> campaigns =
						mockStatic(net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService.class)) {
			campaigns.when(() -> net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService
					.findCampaignBattleForWarband(band)).thenReturn(context);
			joins.when(() -> StaffJoins.warbandKick(band, "Bob")).thenReturn(Reply.finished("kicked"));
			joins.when(() -> StaffJoins.kickRefusal(band, "Ghost")).thenReturn(
					Reply.of("warband.admin.not-in", "player", "Ghost", "warband", "w1"));
			BattleStaffCommands.warband(lead, new String[] {"forcekick", "w1", "Ghost"});
			Said.refused(lead, "Ghost is not in w1");
			BattleStaffCommands.warband(lead, new String[] {"forcekick", "w1", "Bob"});
			Said.told(lead, "This cannot be undone: removes them from the running battle b1. If they were their side's last soldier, that side loses at once.");
			joins.verify(() -> StaffJoins.warbandKick(band, "Bob"), org.mockito.Mockito.never());
			BattleStaffCommands.warband(lead, new String[] {"forcekick", "w1", "Bob", "confirm"});
			Said.told(lead, "kicked");
			battle.setStarted(false);
			BattleStaffCommands.warband(lead, new String[] {"forcekick", "w1", "Bob"});
			Said.times(2, lead, "kicked");
		}
	}

	@Test
	void vehiclesSwitchRunsStraightAwayAndChecksItsArguments() {
		staff.when(() -> BattleStaffService.setAllVehiclesUsable(battle, true, "Admin"))
				.thenReturn(new BattleStaffService.Result(true, Reply.finished("V")));
		staff.when(() -> BattleStaffService.setAllVehiclesUsable(battle, false, "Admin"))
				.thenReturn(new BattleStaffService.Result(false, Reply.of("battle.admin.failed", "reason", "Only campaign")));
		battleCommand("vehicles", "b1", "on");
		Said.told(admin, "V");
		battleCommand("vehicles", "b1", "OFF");
		Said.refused(admin, "Only campaign");
		battleCommand("vehicles", "b1");
		battleCommand("vehicles", "b1", "maybe");
		Said.times(2, admin, "Usage: /battle vehicles <battleId> on|off");
	}

	@Test
	void forceVehicleArmsAClickModeForTheWarbandsCampaignSide() {
		Warband band = Warband.createWithMemberIds("w1", UUID.randomUUID(), false);
		WarbandManager.addWarband(band);
		Player lead = player("Lead", false, true);
		var context = new net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService.CampaignBattleContext(
				battle, "attacker", mock(net.tfminecraft.simplefactions.war.core.War.class));
		try (MockedStatic<net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService> campaigns =
				mockStatic(net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService.class)) {
			assertTrue(BattleStaffCommands.warband(soldier, new String[] {"forcevehicle", "w1"}));
			Said.refused(soldier, "You do not have access to this command");

			assertTrue(BattleStaffCommands.warband(lead, new String[] {"forcevehicle"}));
			Said.told(lead, "Usage: /warband forcevehicle <warband>|disable");
			BattleStaffCommands.warband(lead, new String[] {"forcevehicle", "nope"});
			Said.refused(lead, "Warband not found");
			BattleStaffCommands.warband(lead, new String[] {"forcevehicle", "w1"});
			Said.refused(lead, "Warband w1 is not on a side of a campaign battle,"
					+ " so there is no battle to assign vehicles to.");
			assertNull(net.tfminecraft.simplefactions.vehicles.battle.BattleForcedVehicles.get(lead.getUniqueId()));

			campaigns.when(() -> net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService
					.findCampaignBattleForWarband(band)).thenReturn(context);
			BattleStaffCommands.warband(lead, new String[] {"forcevehicle", "w1"});
			Said.told(lead, "Force-vehicle mode on: right-click vehicles to let attacker use them in b1."
					+ " Click one again to undo. /warband forcevehicle disable to stop.");
			assertEquals(new net.tfminecraft.simplefactions.vehicles.battle.BattleForcedVehicles.Session("b1", "attacker"),
					net.tfminecraft.simplefactions.vehicles.battle.BattleForcedVehicles.get(lead.getUniqueId()));

			BattleStaffCommands.warband(lead, new String[] {"forcevehicle", "DISABLE"});
			Said.told(lead, "Force-vehicle mode off.");
			BattleStaffCommands.warband(lead, new String[] {"forcevehicle", "disable"});
			Said.told(lead, "Force-vehicle mode was not on.");
		}
	}

	@Test
	void noPromptWhenTheToolWouldOnlyRefuse() {
		staff.when(() -> BattleStaffService.restart(battle, "Admin")).thenReturn(new BattleStaffService.Result(false, Reply.of("battle.admin.failed", "reason", "R")));
		staff.when(() -> BattleStaffService.abort(battle, "Admin")).thenReturn(new BattleStaffService.Result(false, Reply.of("battle.admin.failed", "reason", "A")));
		staff.when(() -> BattleStaffService.end(battle, null, "Admin")).thenReturn(new BattleStaffService.Result(true, Reply.finished("E")));
		battleCommand("restart", "b1");
		Said.told(admin, "R");
		battle.setStarted(true);
		battle.setBattleType(BattleType.RAID);
		battleCommand("abort", "b1");
		Said.told(admin, "A");
		battleCommand("end", "b1");
		staff.verify(() -> BattleStaffService.end(battle, null, "Admin"), org.mockito.Mockito.never());
		battleCommand("lives", "b1", "attacker", "set", "0");
		staff.verify(() -> BattleStaffService.adjustLives(battle, "attacker", "set", 0, "Admin"), org.mockito.Mockito.never());
	}

	@Test
	void usageCoversEveryTool() {
		assertEquals("Usage: /battle end <battleId> [nowinner|<sideId>]", Said.text(BattleStaffCommands.usage("end")));
		assertEquals("Usage: /battle watch <battleId>|off", Said.text(BattleStaffCommands.usage("watch")));
		assertEquals("Usage: /battle restart <battleId>", Said.text(BattleStaffCommands.usage("restart")));
	}

	@Test
	void warbandToolsNeedStaffAndAWarband() {
		Warband band = mock(Warband.class);
		when(band.getId()).thenReturn("w1");
		WarbandManager.get().add(band);

		assertTrue(BattleStaffCommands.warband(soldier, new String[] {"toggleopen", "w1"}));
		Said.refused(soldier, "You do not have access to this command");

		Player warbandStaff = player("Lead", false, true);
		assertTrue(BattleStaffCommands.warband(warbandStaff, new String[] {"toggleopen", "nope"}));
		Said.refused(warbandStaff, "Warband not found");
	}

	@Test
	void staffOpenOrCloseAnyWarbandAndKickFromIt() {
		Warband band = Warband.createWithMemberIds("w1", UUID.randomUUID(), false);
		WarbandManager.addWarband(band);
		Player lead = player("Lead", false, true);
		boolean locked = band.isLocked();

		BattleStaffCommands.warband(lead, new String[] {"toggleopen", "w1"});
		assertEquals(!locked, band.isLocked());
		BattleStaffCommands.warband(lead, new String[] {"toggleopen", "w1"});
		assertEquals(locked, band.isLocked());
		Said.refused(lead, "Warband w1 is now invite only");
		Said.told(lead, "Warband w1 is now open");

		try (MockedStatic<StaffJoins> joins = mockStatic(StaffJoins.class)) {
			joins.when(() -> StaffJoins.warbandKick(band, "Sir Bob")).thenReturn(Reply.finished("kicked"));
			BattleStaffCommands.warband(lead, new String[] {"forcekick", "w1", "Sir", "Bob"});
			Said.told(lead, "kicked");
		}
	}

	// --- tab completion ---

	@Test
	void staffCompletionsCoverTheNewTools() {
		Player admin = player("Lead", false, true);
		CommandSender nobody = soldier;
		assertNull(BattleTabCompletion.staffCompletions(nobody, "battle", new String[] {"info", ""}));
		assertNull(BattleTabCompletion.staffCompletions(admin, "battle", new String[] {"info"}));
		assertNull(BattleTabCompletion.staffCompletions(admin, "battle", new String[] {"edit", ""}));
		assertNull(BattleTabCompletion.staffCompletions(admin, "warband", new String[] {"join", ""}));
		assertNull(BattleTabCompletion.staffCompletions(admin, "war", new String[] {"info", ""}));
		assertEquals(List.of("b1"), BattleTabCompletion.staffCompletions(admin, "battle", new String[] {"info", ""}));
		assertEquals(List.of("b1", "off"), BattleTabCompletion.staffCompletions(admin, "battle", new String[] {"watch", ""}));
		assertEquals(List.of("attacker", "defender", "nowinner"),
				BattleTabCompletion.staffCompletions(admin, "battle", new String[] {"end", "b1", ""}));
		assertEquals(List.of("nowinner"), BattleTabCompletion.staffCompletions(admin, "battle", new String[] {"end", "x", ""}));
		assertEquals(List.of("on", "off"), BattleTabCompletion.staffCompletions(admin, "battle", new String[] {"hold", "b1", ""}));
		assertEquals(List.of("on", "off"), BattleTabCompletion.staffCompletions(admin, "battle", new String[] {"vehicles", "b1", ""}));
		assertEquals(List.of("b1"), BattleTabCompletion.staffCompletions(admin, "battle", new String[] {"vehicles", ""}));
		assertEquals(List.of("attacker", "defender"),
				BattleTabCompletion.staffCompletions(admin, "battle", new String[] {"lives", "b1", ""}));
		assertEquals(List.of("add", "remove", "set", "auto"),
				BattleTabCompletion.staffCompletions(admin, "battle", new String[] {"lives", "b1", "attacker", ""}));
		assertEquals(List.of(), BattleTabCompletion.staffCompletions(admin, "battle", new String[] {"restart", "b1", ""}));
	}

	@Test
	void warbandStaffCompletionsListBandsAndMembers() {
		Player admin = player("Lead", false, true);
		Warband band = mock(Warband.class);
		when(band.getId()).thenReturn("w1");
		when(band.getPlayers()).thenReturn(new ArrayList<>(List.of(soldier)));
		WarbandManager.get().add(band);
		try (MockedStatic<Members> members = mockStatic(Members.class)) {
			members.when(() -> Members.name(soldier)).thenReturn("Soldier");
			members.when(() -> Members.completions(eq(List.of("Soldier")),
					org.mockito.AdditionalMatchers.aryEq(new String[] {"w1", ""}))).thenReturn(List.of("Soldier"));
			assertEquals(List.of("w1"), BattleTabCompletion.staffCompletions(admin, "warband", new String[] {"toggleopen", ""}));
			assertEquals(List.of("w1", "disable"),
					BattleTabCompletion.staffCompletions(admin, "warband", new String[] {"forcevehicle", ""}));
			assertEquals(List.of(), BattleTabCompletion.staffCompletions(admin, "warband", new String[] {"forcevehicle", "w1", ""}));
			assertEquals(List.of("Soldier"),
					BattleTabCompletion.staffCompletions(admin, "warband", new String[] {"forcekick", "w1", ""}));
			assertEquals(List.of(), BattleTabCompletion.staffCompletions(admin, "warband", new String[] {"forcekick", "x", ""}));
			assertEquals(List.of(), BattleTabCompletion.staffCompletions(admin, "warband", new String[] {"toggleopen", "w1", ""}));
		}
	}
}
