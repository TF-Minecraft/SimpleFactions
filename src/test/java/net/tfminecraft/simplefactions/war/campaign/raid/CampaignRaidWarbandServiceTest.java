package net.tfminecraft.simplefactions.war.campaign.raid;


import net.tfminecraft.simplefactions.war.campaign.raid.fight.CampaignRaidMusterScheduler;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.template.BattleTemplate;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandManager;
import net.tfminecraft.simplefactions.war.campaign.progression.CampaignSideService.CampaignSideRole;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleWindowService;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.enums.BattleSchedulePhase;
import net.tfminecraft.simplefactions.war.enums.WarGoalType;
import net.tfminecraft.simplefactions.war.enums.WarType;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.installation.InstallationKind;
import net.tfminecraft.simplefactions.installation.handler.InstallationHandler;

class CampaignRaidWarbandServiceTest {
	private static final LocalDate BATTLE_DAY = LocalDate.of(2026, 8, 21);
	private static final UUID ALICE_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
	private static final UUID BOB_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
	private static final UUID CAROL_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");

	private Faction attacker;
	private Faction defender;
	private War war;
	private CampaignRaid raid;
	private Instant raidWindow;

	@BeforeEach
	void setUp() {
		Cache.warVoteCloseHour = 16;
		Cache.warRaidWindowStartHour = 19;
		Cache.warRaidWindowEndHour = 20;
		Cache.campaignRaidMusterSeconds = 60;
		WarbandManager.resetForTests();
		CampaignRaidMusterScheduler.resetForTests();

		attacker = mock(Faction.class);
		defender = mock(Faction.class);
		when(attacker.getId()).thenReturn("atk");
		when(defender.getId()).thenReturn("def");
		when(attacker.getName()).thenReturn("Attacker");
		when(defender.getName()).thenReturn("Defender");
		when(attacker.getLeader()).thenReturn("Alice");
		when(defender.getLeader()).thenReturn("Carol");

		Installation atkPort = new Installation("port-atk", "Atk Port", InstallationKind.PORT, 10, 0, 0, 0L);
		Installation defPort = new Installation("port-def", "Def Port", InstallationKind.PORT, 20, 0, 0, 0L);
		InstallationHandler attackerHandler = mock(InstallationHandler.class);
		InstallationHandler defenderHandler = mock(InstallationHandler.class);
		when(attacker.getInstallationHandler()).thenReturn(attackerHandler);
		when(defender.getInstallationHandler()).thenReturn(defenderHandler);
		when(attackerHandler.getById("port-atk")).thenReturn(atkPort);
		when(defenderHandler.getById("port-def")).thenReturn(defPort);

		FactionManager.factions.add(attacker);
		FactionManager.factions.add(defender);

		war = new War(1, attacker, defender);
		war.setGoal(WarGoalType.SUBJUGATE);
		war.setWarType(WarType.SUBJUGATE);
		war.setBattleDay(BATTLE_DAY);
		war.setBattleSchedulePhase(BattleSchedulePhase.VOTING);
		war.setOccupiedByAttacker(new ArrayList<>());
		war.setOccupiedByDefender(new ArrayList<>());
		WarManager.addWar(war);

		raidWindow = BattleWindowService.atScheduleHour(BATTLE_DAY, 19);
		CampaignRaidService.beginMuster(war, attacker, "port-atk", "port-def", raidWindow);
		raid = CampaignRaidService.getActive(war);
	}

	@AfterEach
	void tearDown() {
		FactionManager.factions.remove(attacker);
		FactionManager.factions.remove(defender);
		WarManager.get().clear();
		BattleManager.resetForTests();
		WarbandManager.resetForTests();
		CampaignRaidMusterScheduler.resetForTests();
	}

	@Test
	void beginMuster_reservesBothRaidWarbands() {
		assertNotNull(CampaignRaidWarbandService.getAttackerWarband(raid));
		assertNotNull(CampaignRaidWarbandService.getDefenderWarband(raid));
		assertEquals(0, CampaignRaidWarbandService.getDefenderWarband(raid).getRealMemberCount());
		assertEquals(2, WarbandManager.get().size());
	}

	@Test
	void createRaidWarbands_producesCorrectIdsAndIsIdempotent() {
		assertEquals("def_port_raid_attacker", CampaignRaidWarbandService.attackerWarbandId(raid));
		assertEquals("def_port_raid_defender", CampaignRaidWarbandService.defenderWarbandId(raid));

		Warband atk = CampaignRaidWarbandService.getAttackerWarband(raid);
		assertNotNull(atk);
		assertTrue(CampaignRaidWarbandService.isRaidWarband(atk));
		assertTrue(atk.isPendingLeader());
		assertTrue(atk.isLocked());
		assertTrue(atk.isFaction());
		assertEquals(BattleTemplate.ATTACKER_SIDE, atk.getCampaignSideId());
		assertEquals("The Attacker Host", atk.getName());

		CampaignRaidWarbandService.createRaidWarbands(war, raid);
		Warband def = CampaignRaidWarbandService.getDefenderWarband(raid);
		assertNotNull(def);
		assertEquals(BattleTemplate.DEFENDER_SIDE, def.getCampaignSideId());
		assertEquals(2, WarbandManager.get().size());
	}

	@Test
	void createAttackerWarband_repairsAMissingShellWithoutChangingTheDefenderOrMuster() {
		Warband missing = CampaignRaidWarbandService.getAttackerWarband(raid);
		Warband defenders = CampaignRaidWarbandService.getDefenderWarband(raid);
		defenders.addMember(CAROL_ID);
		defenders.setLeaderId(CAROL_ID);
		Instant musterEnd = raid.getMusterEndsAt();
		WarbandManager.deleteWarband(missing);
		assertNull(CampaignRaidWarbandService.getAttackerWarband(raid));

		CampaignRaidWarbandService.createAttackerWarband(war, raid);
		Warband repaired = CampaignRaidWarbandService.getAttackerWarband(raid);
		CampaignRaidWarbandService.createAttackerWarband(war, raid);

		assertNotNull(repaired);
		assertNotSame(missing, repaired);
		assertSame(repaired, CampaignRaidWarbandService.getAttackerWarband(raid));
		assertEquals(1, WarbandManager.get().stream()
				.filter(band -> band.getId().equalsIgnoreCase(repaired.getId())).count());
		assertEquals(2, WarbandManager.get().size());
		assertTrue(repaired.getMemberIds().isEmpty());
		assertTrue(repaired.isLocked());
		assertTrue(repaired.isPendingLeader());
		assertTrue(repaired.isFaction());
		assertEquals(BattleTemplate.ATTACKER_SIDE, repaired.getCampaignSideId());
		assertSame(defenders, CampaignRaidWarbandService.getDefenderWarband(raid));
		assertEquals(Set.of(CAROL_ID), defenders.getMemberIds());
		assertEquals(CAROL_ID, defenders.getLeaderId());
		assertSame(raid, CampaignRaidService.getActive(war));
		assertEquals(CampaignRaidState.MUSTER, raid.getState());
		assertEquals(musterEnd, raid.getMusterEndsAt());
	}

	@Test
	void signupAttacker_addsMemberAndPromotesWarLeader() {
		Player bob = mock(Player.class);
		when(bob.getUniqueId()).thenReturn(BOB_ID);
		when(bob.getName()).thenReturn("Bob");
		Player alice = mock(Player.class);
		when(alice.getUniqueId()).thenReturn(ALICE_ID);
		when(alice.getName()).thenReturn("Alice");
		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
			bukkit.when(() -> Bukkit.getPlayerExact("Bob")).thenReturn(bob);
			bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(alice);
			CampaignRaidWarbandService.signupAttacker(war, raid, BOB_ID, "Bob");
			Warband atk = CampaignRaidWarbandService.getAttackerWarband(raid);
			assertTrue(atk.hasMember(BOB_ID));
			assertEquals(BOB_ID, atk.getLeaderId());
			CampaignRaidWarbandService.signupAttacker(war, raid, ALICE_ID, "Alice");
			assertTrue(atk.hasMember(ALICE_ID));
			assertEquals(ALICE_ID, atk.getLeaderId());
		}
	}

	@Test
	void enrollOnlineDefenders_addsWarbandFreeDefenders() {
		when(defender.getMembers()).thenReturn(List.of("Carol", "Dave"));

		Player carol = mock(Player.class);
		when(carol.getUniqueId()).thenReturn(CAROL_ID);
		when(carol.getName()).thenReturn("Carol");
		when(carol.isOnline()).thenReturn(true);

		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
			bukkit.when(() -> Bukkit.getPlayerExact("Carol")).thenReturn(carol);
			bukkit.when(() -> Bukkit.getPlayerExact("Dave")).thenReturn(null);

			CampaignRaidWarbandService.enrollOnlineDefenders(war, raid);
		}

		Warband def = CampaignRaidWarbandService.getDefenderWarband(raid);
		assertTrue(def.hasMember(CAROL_ID));
		assertEquals(CAROL_ID, def.getLeaderId());
	}

	@Test
	void enrollOnlineDefenders_skipsPlayersInAWarbandThatHasABattle() {
		when(defender.getMembers()).thenReturn(List.of("Carol", "Dave"));

		Warband other = Warband.createWithMemberIds("other_band", CAROL_ID, true);
		WarbandManager.addWarband(other);
		BattleSide side = mock(BattleSide.class);
		when(side.getBands()).thenReturn(List.of(other));
		Battle battle = mock(Battle.class);
		when(battle.getSides()).thenReturn(List.of(side));
		BattleManager.addBattle(battle);

		Player carol = mock(Player.class);
		when(carol.getUniqueId()).thenReturn(CAROL_ID);
		when(carol.getName()).thenReturn("Carol");
		when(carol.isOnline()).thenReturn(true);

		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
			bukkit.when(() -> Bukkit.getPlayerExact("Carol")).thenReturn(carol);
			bukkit.when(() -> Bukkit.getPlayerExact("Dave")).thenReturn(null);

			CampaignRaidWarbandService.enrollOnlineDefenders(war, raid);
		}

		Warband def = CampaignRaidWarbandService.getDefenderWarband(raid);
		assertFalse(def.hasMember(CAROL_ID));
	}

	@Test
	void enrollOnlineDefenders_takesDefendersOutOfAWarbandInNoBattle() {
		when(defender.getMembers()).thenReturn(List.of("Carol", "Dave"));

		Warband other = Warband.createWithMemberIds("other_band", CAROL_ID, true, BOB_ID);
		WarbandManager.addWarband(other);

		Player carol = mock(Player.class);
		when(carol.getUniqueId()).thenReturn(CAROL_ID);
		when(carol.getName()).thenReturn("Carol");
		when(carol.isOnline()).thenReturn(true);

		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
			bukkit.when(() -> Bukkit.getPlayerExact("Carol")).thenReturn(carol);
			bukkit.when(() -> Bukkit.getPlayerExact("Dave")).thenReturn(null);

			CampaignRaidWarbandService.enrollOnlineDefenders(war, raid);
		}

		Warband def = CampaignRaidWarbandService.getDefenderWarband(raid);
		assertTrue(def.hasMember(CAROL_ID));
		assertFalse(other.hasMember(CAROL_ID));
		assertEquals(BOB_ID, other.getLeaderId());
	}

	@Test
	void destroyRaidWarbands_removesBothFromManager() {
		CampaignRaidWarbandService.createRaidWarbands(war, raid);
		assertEquals(2, WarbandManager.get().size());

		CampaignRaidWarbandService.destroyRaidWarbands(war, raid);

		assertNull(CampaignRaidWarbandService.getAttackerWarband(raid));
		assertNull(CampaignRaidWarbandService.getDefenderWarband(raid));
		assertTrue(WarbandManager.get().isEmpty());
	}

	@Test
	void promoteLeaderIfNeeded_promotesOldestRemainingMember() {
		Warband atk = CampaignRaidWarbandService.getAttackerWarband(raid);
		atk.addMember(BOB_ID);
		atk.setLeaderId(BOB_ID);
		atk.addMember(ALICE_ID);

		atk.removeMember(BOB_ID);
		CampaignRaidWarbandService.promoteLeaderIfNeeded(atk);

		assertEquals(ALICE_ID, atk.getLeaderId());
	}

	@Test
	void promoteLeaderIfNeeded_resetsPendingLeaderWhenEmpty() {
		Warband atk = CampaignRaidWarbandService.getAttackerWarband(raid);
		atk.addMember(BOB_ID);
		atk.setLeaderId(BOB_ID);
		atk.removeMember(BOB_ID);

		CampaignRaidWarbandService.promoteLeaderIfNeeded(atk);

		assertTrue(atk.isPendingLeader());
	}

	@Test
	void tryEnrollDefenderOnLogin_enrollsDuringFighting() {
		CampaignRaidService.transitionToFighting(war, raidWindow.plusSeconds(60));

		Player carol = mock(Player.class);
		when(carol.getUniqueId()).thenReturn(CAROL_ID);
		when(carol.getName()).thenReturn("Carol");

		try (MockedStatic<FactionManager> factions = mockStatic(FactionManager.class);
				MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
			bukkit.when(() -> Bukkit.getPlayerExact("Carol")).thenReturn(carol);
			factions.when(() -> FactionManager.getByMember("Carol")).thenReturn(defender);
			factions.when(() -> FactionManager.getByLeader("Carol")).thenReturn(null);

			CampaignRaidWarbandService.tryEnrollDefenderOnLogin(carol);
		}

		Warband def = CampaignRaidWarbandService.getDefenderWarband(raid);
		assertTrue(def.hasMember(CAROL_ID));
	}
}
