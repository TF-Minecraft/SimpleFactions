package net.tfminecraft.simplefactions.war.battle.campaign.warband;


import net.tfminecraft.simplefactions.war.battle.military.BattleForces;
import net.tfminecraft.simplefactions.war.wounds.TestForces;
import net.tfminecraft.simplefactions.war.battle.campaign.warband.CampaignWarbandSignupService;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.war.core.WarDevMode;
import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleFactory;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;

import net.tfminecraft.simplefactions.war.battle.template.BattleTemplate;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandManager;
import net.tfminecraft.simplefactions.war.campaign.progression.CampaignSideService.CampaignSideRole;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaid;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidState;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleWindowService;
import net.tfminecraft.simplefactions.war.core.War;

class CampaignWarbandSignupServiceTest {
	private static final LocalDate BATTLE_DAY = LocalDate.of(2026, 8, 21);
	private static final int PROVINCE_ID = 20;

	private Faction attacker;
	private Faction defender;
	private net.tfminecraft.simplefactions.testsupport.PersistenceFilesFixture files;

	@BeforeEach
	void setUp() throws Exception {
		files = new net.tfminecraft.simplefactions.testsupport.PersistenceFilesFixture();
		BattleManager.resetForTests();
		WarbandManager.resetForTests();
		WarDevMode.resetForTests();
		Cache.warBattleLivesPerRegiment = 5;
		Cache.warBattleMinSideLives = 1;
		Cache.warRaidWindowStartHour = 19;
		Cache.warRaidWindowEndHour = 20;

		attacker = mock(Faction.class);
		defender = mock(Faction.class);
		when(attacker.getId()).thenReturn("atk");
		when(defender.getId()).thenReturn("def");
		when(attacker.getName()).thenReturn("Attacker");
		when(defender.getName()).thenReturn("Defender");
		when(attacker.getLeader()).thenReturn("Alice");
		when(defender.getLeader()).thenReturn("Carol");
	}

	@org.junit.jupiter.api.AfterEach
	void cleanup() throws Exception { if (files != null) files.close(); }

	@Test
	void isSignupOpen_falseDuringRaidCallHour() {
		War war = battleDayWar();

		assertFalse(CampaignWarbandSignupService.isSignupOpen(
				war, BattleWindowService.atScheduleHour(BATTLE_DAY, 19)));
	}

	@Test
	void isSignupOpen_falseOffBattleDay() {
		War war = battleDayWar();
		war.setBattleDay(BATTLE_DAY.plusDays(1));

		assertFalse(CampaignWarbandSignupService.isSignupOpen(
				war, BattleWindowService.atScheduleHour(BATTLE_DAY, 20)));
	}

	@Test
	void isSignupOpen_falseBeforeSignupOnBattleDay() {
		War war = battleDayWar();

		assertFalse(CampaignWarbandSignupService.isSignupOpen(
				war, BattleWindowService.atScheduleHour(BATTLE_DAY, 10)));
	}

	@Test
	void isSignupOpen_trueAtSignupHour() {
		War war = battleDayWar();

		assertTrue(CampaignWarbandSignupService.isSignupOpen(
				war, BattleWindowService.atScheduleHour(BATTLE_DAY, 20)));
	}


	@Test
	void signupMember_blockedDuringRaidCall() {
		War war = battleDayWar();
		Warband shell = createShellOnBattle(war);
		UUID aliceId = UUID.randomUUID();
		Instant raidCall = BattleWindowService.atScheduleHour(BATTLE_DAY, 19);

		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
				MockedStatic<FactionManager> factions = mockStatic(FactionManager.class);
				MockedStatic<WarManager> wars = mockStatic(WarManager.class);
				MockedStatic<BattleForces> pool = mockStatic(BattleForces.class)) {
			mockBukkitPlayerLookup(bukkit, aliceId, "Alice");
			factions.when(() -> FactionManager.getByMember("Alice")).thenReturn(attacker);
			wars.when(() -> WarManager.getById(1)).thenReturn(war);
			pool.when(() -> BattleForces.build(eq(war), org.mockito.ArgumentMatchers.any(), eq(war.getAttackers()), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
					.thenReturn(TestForces.regiments(5));

			Said.refusal("Campaign warband signup opens after the raid window, at 20:00.", CampaignWarbandSignupService.signupMember(
							aliceId, "Alice", shell, attacker, null, raidCall));
			assertFalse(shell.hasMember(aliceId));
		}
	}

	@Test
	void signupClosedReason_namesTheMissingDayOrTheDayItOpens() {
		War war = battleDayWar();
		Instant dayBefore = BattleWindowService.atScheduleHour(BATTLE_DAY.minusDays(1), 21);
		Instant dayAfter = BattleWindowService.atScheduleHour(BATTLE_DAY.plusDays(1), 12);
		Instant raidHour = BattleWindowService.atScheduleHour(BATTLE_DAY, 19);
		Said.refusal("Campaign warband signup opens on the battle day, 2026-08-21, at 20:00.", CampaignWarbandSignupService.signupClosedReason(war, dayBefore));
		assertEquals("Signup opens 2026-08-21 at 20:00", org.bukkit.ChatColor.stripColor(CampaignWarbandSignupService.signupClosedLore(war, dayBefore)));
		assertTrue(Said.text(CampaignWarbandSignupService.signupClosedReason(war, dayAfter)).contains("(2026-08-21) has passed"));
		assertEquals("Signup closed: the battle day has passed", org.bukkit.ChatColor.stripColor(CampaignWarbandSignupService.signupClosedLore(war, dayAfter)));
		assertEquals("Signup opens at 20:00", org.bukkit.ChatColor.stripColor(CampaignWarbandSignupService.signupClosedLore(war, raidHour)));
		war.setBattleDay(null);
		assertTrue(Said.text(CampaignWarbandSignupService.signupClosedReason(war, dayBefore)).contains("battle vote is still open"));
		assertEquals("Signup closed: no battle day yet", org.bukkit.ChatColor.stripColor(CampaignWarbandSignupService.signupClosedLore(war, dayBefore)));
	}

	@Test
	void staffSignupMember_skipsTheSignupHoursRosterCapAndRejoinBlock() {
		War war = battleDayWar();
		Warband shell = createShellOnBattle(war);
		UUID aliceId = UUID.randomUUID();
		Battle battle = BattleManager.getByString("campaign_w1");

		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
				MockedStatic<FactionManager> factions = mockStatic(FactionManager.class);
				MockedStatic<WarManager> wars = mockStatic(WarManager.class);
				MockedStatic<BattleForces> pool = mockStatic(BattleForces.class)) {
			mockBukkitPlayerLookup(bukkit, aliceId, "Alice");
			factions.when(() -> FactionManager.getByMember("Alice")).thenReturn(attacker);
			wars.when(() -> WarManager.getById(1)).thenReturn(war);
			assertTrue(CampaignWarbandSignupService.signupMember(aliceId, "Alice", shell, attacker) != null);

			assertNull(CampaignWarbandSignupService.staffSignupMember(aliceId, "Alice", shell, attacker, null));
			assertTrue(shell.hasMember(aliceId));

			battle.setStarted(true);
			CampaignWarbandLeaveBlock.block(battle.getId(), shell.getId(), aliceId);
			Said.refusal("You cannot rejoin this warband for this battle", CampaignBattleJoinService
					.validateWarbandMemberJoin(war, battle, BattleTemplate.ATTACKER_SIDE, shell, "Alice", aliceId));
			assertNull(CampaignBattleJoinService.validateWarbandMemberJoin(
					war, battle, BattleTemplate.ATTACKER_SIDE, shell, "Alice", aliceId, true));
		} finally {
			CampaignWarbandLeaveBlock.resetForTests();
		}
	}

	@Test
	void staffSignupMember_passesAFullRosterInOpenHoursAndTheRejoinBlockMidBattle() {
		War war = battleDayWar();
		Warband shell = createShellOnBattle(war);
		UUID aliceId = UUID.randomUUID();
		Instant signupHour = BattleWindowService.atScheduleHour(BATTLE_DAY, 20);

		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
				MockedStatic<FactionManager> factions = mockStatic(FactionManager.class);
				MockedStatic<WarManager> wars = mockStatic(WarManager.class);
				MockedStatic<BattleForces> pool = mockStatic(BattleForces.class);
				MockedStatic<net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock> clock =
						mockStatic(net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock.class)) {
			clock.when(net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock::now).thenReturn(signupHour);
			mockBukkitPlayerLookup(bukkit, aliceId, "Alice");
			factions.when(() -> FactionManager.getByMember("Alice")).thenReturn(attacker);
			wars.when(() -> WarManager.getById(1)).thenReturn(war);
			Cache.warBattleMinSideLives = 0;
			assertTrue(Said.text(CampaignWarbandSignupService.signupMember(aliceId, "Alice", shell, attacker, null, signupHour))
					.startsWith("Cannot join: side roster is full"));
			assertNull(CampaignWarbandSignupService.staffSignupMember(aliceId, "Alice", shell, attacker, null));
		}
	}

	@Test
	void staffSignupMember_letsSomeoneWhoLeftBackIntoARunningBattle() {
		War war = battleDayWar();
		Warband shell = createShellOnBattle(war);
		UUID bobId = UUID.randomUUID();
		Instant signupHour = BattleWindowService.atScheduleHour(BATTLE_DAY, 20);
		Battle battle = BattleManager.getByString("campaign_w1");

		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
				MockedStatic<FactionManager> factions = mockStatic(FactionManager.class);
				MockedStatic<WarManager> wars = mockStatic(WarManager.class);
				MockedStatic<BattleForces> pool = mockStatic(BattleForces.class)) {
			mockBukkitPlayerLookup(bukkit, bobId, "Bob");
			factions.when(() -> FactionManager.getByMember("Bob")).thenReturn(attacker);
			wars.when(() -> WarManager.getById(1)).thenReturn(war);
			battle.setStarted(true);
			CampaignWarbandLeaveBlock.block(battle.getId(), shell.getId(), bobId);
			Said.refusal("You cannot rejoin this warband for this battle", CampaignWarbandSignupService.signupMember(bobId, "Bob", shell, attacker, null, signupHour));
			assertNull(CampaignWarbandSignupService.staffSignupMember(bobId, "Bob", shell, attacker, null));
			assertTrue(shell.hasMember(bobId));
		} finally {
			CampaignWarbandLeaveBlock.resetForTests();
		}
	}

	@Test
	void unassignedAccountStillReceivesCampaignValidationBeforeAnyRosterMutation() {
		War war = battleDayWar();
		Warband shell = createShellOnBattle(war);
		UUID outsider = UUID.randomUUID();
		try (MockedStatic<FactionManager> factions = mockStatic(FactionManager.class);
				MockedStatic<WarManager> wars = mockStatic(WarManager.class)) {
			wars.when(() -> WarManager.getById(1)).thenReturn(war);
			assertNull(WarbandManager.getByMemberId(outsider));
			Said.refusal("You must be in a faction to join this campaign battle", CampaignWarbandSignupService.signupMember(outsider, "Outsider", shell, null, null,
							BattleWindowService.atScheduleHour(BATTLE_DAY, 20)));
			assertEquals(0, shell.getMemberCount());
			assertTrue(shell.isPendingLeader());
			assertNull(WarbandManager.getByMemberId(outsider));
		}
	}

	@Test
	void signupMember_allowedAfterRaidCall() {
		War war = battleDayWar();
		Warband shell = createShellOnBattle(war);
		UUID aliceId = UUID.randomUUID();
		Instant signupHour = BattleWindowService.atScheduleHour(BATTLE_DAY, 20);

		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
				MockedStatic<FactionManager> factions = mockStatic(FactionManager.class);
				MockedStatic<WarManager> wars = mockStatic(WarManager.class);
				MockedStatic<BattleForces> pool = mockStatic(BattleForces.class)) {
			mockBukkitPlayerLookup(bukkit, aliceId, "Alice");
			factions.when(() -> FactionManager.getByMember("Alice")).thenReturn(attacker);
			wars.when(() -> WarManager.getById(1)).thenReturn(war);
			pool.when(() -> BattleForces.build(eq(war), org.mockito.ArgumentMatchers.any(), eq(war.getAttackers()), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
					.thenReturn(TestForces.regiments(5));

			assertNull(CampaignWarbandSignupService.signupMember(
					aliceId, "Alice", shell, attacker, null, signupHour));
			assertTrue(shell.hasMember(aliceId));
		}
	}

	@Test
	void signupMember_tiesTheAccountToItsCoalition() {
		War war = battleDayWar();
		Warband shell = createShellOnBattle(war);
		UUID aliceId = UUID.randomUUID();

		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
				MockedStatic<FactionManager> factions = mockStatic(FactionManager.class);
				MockedStatic<WarManager> wars = mockStatic(WarManager.class);
				MockedStatic<BattleForces> pool = mockStatic(BattleForces.class)) {
			mockBukkitPlayerLookup(bukkit, aliceId, "Alice");
			factions.when(() -> FactionManager.getByMember("Alice")).thenReturn(attacker);
			wars.when(() -> WarManager.getById(1)).thenReturn(war);
			pool.when(() -> BattleForces.build(eq(war), org.mockito.ArgumentMatchers.any(), eq(war.getAttackers()), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
					.thenReturn(TestForces.regiments(5));

			assertNull(CampaignWarbandSignupService.signupMember(
					aliceId, "Alice", shell, attacker, null, BattleWindowService.atScheduleHour(BATTLE_DAY, 20)));
			assertEquals(CampaignSideRole.AGGRESSOR, war.getAccountCoalition(aliceId));
			wars.verify(() -> WarManager.persist(war));
		}
	}

	@Test
	void signupMember_refusesTheOtherSideToAnAccountAlreadyTiedToOne() {
		War war = battleDayWar();
		Warband attackerShell = Warband.createCampaignSideShell(war, war.getAttackers(), BattleTemplate.ATTACKER_SIDE);
		Warband defenderShell = Warband.createCampaignSideShell(war, war.getDefenders(), BattleTemplate.DEFENDER_SIDE);
		addWarbandsToBattle(war, attackerShell, defenderShell);
		WarbandManager.addWarband(attackerShell);
		WarbandManager.addWarband(defenderShell);
		UUID accountId = UUID.randomUUID();
		war.bindAccountCoalition(accountId, CampaignSideRole.AGGRESSOR);
		Instant signupHour = BattleWindowService.atScheduleHour(BATTLE_DAY, 20);

		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
				MockedStatic<FactionManager> factions = mockStatic(FactionManager.class);
				MockedStatic<WarManager> wars = mockStatic(WarManager.class);
				MockedStatic<BattleForces> pool = mockStatic(BattleForces.class)) {
			mockBukkitPlayerLookup(bukkit, accountId, "Alice");
			factions.when(() -> FactionManager.getByMember("Alice")).thenReturn(attacker);
			factions.when(() -> FactionManager.getByMember("Bob")).thenReturn(defender);
			wars.when(() -> WarManager.getById(1)).thenReturn(war);
			pool.when(() -> BattleForces.build(eq(war), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
					.thenReturn(TestForces.regiments(5));

			assertEquals(CampaignWarbandSideLock.OTHER_SIDE, CampaignWarbandSignupService.signupMember(
					accountId, "Bob", defenderShell, defender, null, signupHour));
			assertFalse(defenderShell.hasMember(accountId));

			assertNull(CampaignWarbandSignupService.signupMember(
					accountId, "Alice", attackerShell, attacker, null, signupHour));
			assertTrue(attackerShell.hasMember(accountId));
		}
	}

	@Test
	void signupMember_raidWarbandNotBlocked() {
		War war = battleDayWar();
		CampaignRaid raid = new CampaignRaid();
		raid.setId("harbor_raid");
		raid.setAttackerCoalition(net.tfminecraft.simplefactions.war.campaign.progression.CampaignSideService.CampaignSideRole.AGGRESSOR);
		raid.setDisplayName("Harbor Raid");
		raid.setWarId(1);
		raid.setState(CampaignRaidState.MUSTER);
		war.setActiveCampaignRaid(raid);
		Warband raidShell = Warband.createRaidShell(
				"harbor_raid_attacker",
				war.getAttackers(),
				BattleTemplate.ATTACKER_SIDE);
		addWarbandToBattle(war, raidShell);
		WarbandManager.addWarband(raidShell);
		UUID aliceId = UUID.randomUUID();
		Instant raidCall = BattleWindowService.atScheduleHour(BATTLE_DAY, 19);

		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
				MockedStatic<FactionManager> factions = mockStatic(FactionManager.class);
				MockedStatic<WarManager> wars = mockStatic(WarManager.class);
				MockedStatic<BattleForces> pool = mockStatic(BattleForces.class)) {
			mockBukkitPlayerLookup(bukkit, aliceId, "Alice");
			factions.when(() -> FactionManager.getByMember("Alice")).thenReturn(attacker);
			wars.when(() -> WarManager.getById(1)).thenReturn(war);
			wars.when(WarManager::getActive).thenReturn(List.of(war));
			pool.when(() -> BattleForces.build(eq(war), org.mockito.ArgumentMatchers.any(), eq(war.getAttackers()), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
					.thenReturn(TestForces.regiments(5));

			assertNull(CampaignWarbandSignupService.signupMember(
					aliceId, "Alice", raidShell, attacker, null, raidCall));
			assertTrue(raidShell.hasMember(aliceId));
		}
	}

	private War battleDayWar() {
		War war = new War(1, attacker, defender);
		war.setScheduledBattleProvinceId(PROVINCE_ID);
		war.setBattleDay(BATTLE_DAY);
		return war;
	}

	// Exercise the retained compatibility entry point so legacy behavior stays covered.
	@SuppressWarnings("deprecation")
	private Warband createShellOnBattle(War war) {
		Warband shell = Warband.createCampaignSideShell(war, war.getAttackers(), BattleTemplate.ATTACKER_SIDE);
		addWarbandToBattle(war, shell);
		WarbandManager.addWarband(shell);
		return shell;
	}

	private void addWarbandToBattle(War war, Warband shell) {
		addWarbandsToBattle(war, shell, null);
	}

	private void addWarbandsToBattle(War war, Warband attackerShell, Warband defenderShell) {
		BossBar bossBar = mock(BossBar.class);
		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
			bukkit.when(() -> Bukkit.createBossBar(org.mockito.ArgumentMatchers.anyString(),
					org.mockito.ArgumentMatchers.any(BarColor.class),
					org.mockito.ArgumentMatchers.any(BarStyle.class))).thenReturn(bossBar);
			bukkit.when(() -> Bukkit.createBossBar(org.mockito.ArgumentMatchers.anyString(),
					org.mockito.ArgumentMatchers.any(BarColor.class),
					org.mockito.ArgumentMatchers.any(BarStyle.class),
					org.mockito.ArgumentMatchers.any())).thenReturn(bossBar);

			Battle battle = BattleFactory.createBlank(BattleType.FIELD, "campaign_w1");
			battle.setWarId(1);
			battle.setProvinceId(PROVINCE_ID);
			battle.setLocked(false);
			battle.getSideById(BattleTemplate.ATTACKER_SIDE).addBand(attackerShell);
			if (defenderShell != null) {
				battle.getSideById(BattleTemplate.DEFENDER_SIDE).addBand(defenderShell);
			}
			BattleManager.addBattle(battle);
		}
	}

	private void mockBukkitPlayerLookup(MockedStatic<Bukkit> bukkit, UUID owner, String name) {
		org.bukkit.entity.Player player = mock(org.bukkit.entity.Player.class);
		when(player.getUniqueId()).thenReturn(owner);
		when(player.getName()).thenReturn(name);
		bukkit.when(() -> Bukkit.getPlayerExact(name)).thenReturn(player);
	}
}
