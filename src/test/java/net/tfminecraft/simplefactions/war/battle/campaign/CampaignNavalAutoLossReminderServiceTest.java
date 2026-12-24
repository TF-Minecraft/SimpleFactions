package net.tfminecraft.simplefactions.war.battle.campaign;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.campaign.progression.AttackerNavalContestService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleWindowService;
import net.tfminecraft.simplefactions.war.campaign.schedule.ScheduledCampaignBattle;
import net.tfminecraft.simplefactions.war.campaign.ui.CampaignUiCopy;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.enums.BattleSchedulePhase;
import net.tfminecraft.simplefactions.war.enums.CampaignBattleKind;
import net.tfminecraft.simplefactions.war.enums.CampaignPhase;
import net.tfminecraft.simplefactions.war.enums.WarGoalType;
import net.tfminecraft.simplefactions.war.enums.WarType;
import net.tfminecraft.simplefactions.war.campaign.progression.CampaignSideService.CampaignSideRole;
import net.tfminecraft.simplefactions.war.campaign.progression.postbattle.CampaignPostBattleChoiceService.PostBattleChoicePhase;

class CampaignNavalAutoLossReminderServiceTest {
	private static final LocalDate BATTLE_DAY = LocalDate.of(2026, 8, 21);

	private Faction attacker;
	private Faction defender;

	@BeforeEach
	void setUp() {
		BattleManager.resetForTests();
		Cache.warBattleWindowStartHour = 20;
		Cache.warBattleWindowEndHour = 24;
		attacker = mock(Faction.class);
		defender = mock(Faction.class);
		when(attacker.getId()).thenReturn("atk");
		when(defender.getId()).thenReturn("def");
		when(attacker.getLeader()).thenReturn("Alice");
		when(defender.getLeader()).thenReturn("Bob");
		when(attacker.getMembers()).thenReturn(List.of("Alice"));
		when(defender.getMembers()).thenReturn(List.of("Bob"));
	}

	@AfterEach
	void tearDown() {
		BattleManager.resetForTests();
	}

	@Test
	void processReminders_pingsAttackerLeaderWhenWouldAutoLose() {
		War war = navalVotingWar();
		Player alice = mock(Player.class);
		when(alice.isOnline()).thenReturn(true);
		Instant now = BattleWindowService.atScheduleHour(BATTLE_DAY, 14);

		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
				MockedStatic<AttackerNavalContestService> contest =
						mockStatic(AttackerNavalContestService.class)) {
			contest.when(() -> AttackerNavalContestService.wouldAttackerAutoLoseNaval(war)).thenReturn(true);
			bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(alice);

			CampaignNavalAutoLossReminderService.processReminders(war, now);

			Said.told(alice, "Berth a naval vehicle at a committed port before the naval battle or you will auto-lose.");
		}
	}

	@Test
	void processReminders_pingsOffensiveLeaderDuringCounterPush() {
		War war = navalVotingWar();
		war.setInitiativeHolderCoalition(CampaignSideRole.DEFENDER);
		Player alice = mock(Player.class);
		Player bob = mock(Player.class);
		when(alice.isOnline()).thenReturn(true);
		when(bob.isOnline()).thenReturn(true);
		Instant now = BattleWindowService.atScheduleHour(BATTLE_DAY, 14);

		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
				MockedStatic<AttackerNavalContestService> contest =
						mockStatic(AttackerNavalContestService.class)) {
			contest.when(() -> AttackerNavalContestService.wouldAttackerAutoLoseNaval(war)).thenReturn(true);
			bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(alice);
			bukkit.when(() -> Bukkit.getPlayerExact("Bob")).thenReturn(bob);

			CampaignNavalAutoLossReminderService.processReminders(war, now);

			Said.told(bob, "Berth a naval vehicle at a committed port before the naval battle or you will auto-lose.");
			Said.nothing(alice);
		}
	}

	@Test
	void processReminders_skipsWhenAttackerHasBerthedNavy() {
		War war = navalVotingWar();
		Player alice = mock(Player.class);
		when(alice.isOnline()).thenReturn(true);
		Instant now = BattleWindowService.atScheduleHour(BATTLE_DAY, 14);

		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
				MockedStatic<AttackerNavalContestService> contest =
						mockStatic(AttackerNavalContestService.class)) {
			contest.when(() -> AttackerNavalContestService.wouldAttackerAutoLoseNaval(war)).thenReturn(false);
			bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(alice);

			CampaignNavalAutoLossReminderService.processReminders(war, now);

			Said.nothing(alice);
		}
	}

	private War navalVotingWar() {
		War war = new War(1, attacker, defender);
		war.setGoal(WarGoalType.SUBJUGATE);
		war.setWarType(WarType.SUBJUGATE);
		war.setObjectiveProvinceId(30);
		war.setCampaignStartProvinceId(20);
		war.setCampaignProvinces(List.of(5, 10, 20, 30));
		war.setCursorIndex(2);
		war.setInitiativeHolderCoalition(CampaignSideRole.AGGRESSOR);
		war.setCampaignPhase(CampaignPhase.INVASION);
		war.setPostBattleChoicePhase(PostBattleChoicePhase.NONE);
		war.setPostBattleChoiceResolved(true);
		war.setBattleDay(BATTLE_DAY);
		war.setBattleSchedulePhase(BattleSchedulePhase.VOTING);
		war.setCampaignBattleSchedule(List.of(
				new ScheduledCampaignBattle(20, CampaignBattleKind.NAVAL, false, null)));
		war.setCampaignScheduleIndex(0);
		return war;
	}
}
