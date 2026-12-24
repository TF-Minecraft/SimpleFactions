package net.tfminecraft.simplefactions.war.campaign.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import net.tfminecraft.simplefactions.testsupport.Said;
import java.time.Duration;
import java.time.LocalDate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleScheduleService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleScheduleTickService;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.enums.WarGoalType;
import net.tfminecraft.simplefactions.war.enums.WarType;

class CampaignTimeCommandServiceTest {
	private static final LocalDate BATTLE_DAY = LocalDate.of(2026, 8, 21);

	private int previousWindowEnd;

	@BeforeEach
	void setUp() {
		previousWindowEnd = Cache.warBattleWindowEndHour;
		Cache.warBattleWindowEndHour = 24;
		CampaignClock.reset();
		BattleScheduleTickService.onClockOffsetChanged();
		WarManager.get().clear();
	}

	@AfterEach
	void tearDown() {
		Cache.warBattleWindowEndHour = previousWindowEnd;
		CampaignClock.reset();
		BattleScheduleTickService.onClockOffsetChanged();
		WarManager.get().clear();
	}

	@Test
	void add_parsesAndAdvancesOffset() {
		CampaignTimeResult result = CampaignTimeCommandService.add("1h");

		assertTrue(result.success());
		assertTrue(CampaignClock.isSpoofed());
		assertEquals(Duration.ofHours(1), CampaignClock.getOffset());
	}

	@Test
	void add_invalidDuration_returnsError() {
		CampaignTimeResult result = CampaignTimeCommandService.add("bad");

		assertFalse(result.success());
		assertTrue(Said.text(result.message()).contains("Invalid duration"));
	}

	@Test
	void remove_movesTheClockBackAndMayGoBehindRealTime() {
		CampaignClock.add(Duration.ofHours(2));

		CampaignTimeResult back = CampaignTimeCommandService.remove("30m");
		assertTrue(back.success());
		assertEquals(Duration.ofMinutes(90), CampaignClock.getOffset());
		assertTrue(Said.text(back.message()).contains("moved back by 30m"));
		assertFalse(Said.text(back.message()).contains("behind real time"));

		CampaignTimeResult behind = CampaignTimeCommandService.remove("2h");
		assertTrue(Said.text(behind.message()).contains("behind real time"));
		assertEquals(Duration.ofMinutes(-30), CampaignClock.getOffset());
	}

	@Test
	void remove_invalidDuration_returnsError() {
		CampaignTimeResult result = CampaignTimeCommandService.remove("soon");

		assertFalse(result.success());
		assertTrue(Said.text(result.message()).contains("/war admin time remove"));
	}

	@Test
	void remove_reportsUpdatedWars() {
		War war = warWithBattleDay();
		WarManager.get().add(war);
		CampaignTimeCommandService.skipToBattleDay(war);
		CampaignClock.add(Duration.ofHours(20));

		CampaignTimeResult result = CampaignTimeCommandService.remove("1s");

		assertTrue(result.success());
	}

	@Test
	void reset_clearsOffset() {
		CampaignClock.add(Duration.ofHours(2));

		CampaignTimeResult result = CampaignTimeCommandService.reset();

		assertTrue(result.success());
		assertFalse(CampaignClock.isSpoofed());
		assertEquals(Duration.ZERO, CampaignClock.getOffset());
	}

	@Test
	void skipToBattleDay_setsParisMidnightOnWarBattleDay() {
		War war = warWithBattleDay();

		CampaignTimeResult result = CampaignTimeCommandService.skipToBattleDay(war);

		assertTrue(result.success());
		assertEquals(BATTLE_DAY, BattleScheduleService.battleDayDate(CampaignClock.now()));
		assertEquals(0, BattleScheduleService.battleDayHour(CampaignClock.now()));
	}

	@Test
	void skipToBattleDay_unknownWar() {
		CampaignTimeResult result = CampaignTimeCommandService.skipToBattleDay(null);

		assertFalse(result.success());
		Said.refusal("Unknown war id.", result.message());
	}

	@Test
	void statusLines_includesParisHour() {
		CampaignClock.add(Duration.ofHours(1));

		boolean hasParisHour = CampaignTimeCommandService.statusLines().stream()
				.anyMatch(line -> Said.text(line).contains("Paris battle-day hour"));

		assertTrue(hasParisHour);
	}

	private War warWithBattleDay() {
		Faction attacker = mock(Faction.class);
		Faction defender = mock(Faction.class);
		when(attacker.getId()).thenReturn("atk");
		when(defender.getId()).thenReturn("def");
		when(attacker.getMembers()).thenReturn(java.util.List.of());
		when(defender.getMembers()).thenReturn(java.util.List.of());
		War war = new War(1, attacker, defender);
		war.setGoal(WarGoalType.SUBJUGATE);
		war.setWarType(WarType.SUBJUGATE);
		war.setBattleDay(BATTLE_DAY);
		WarManager.get().add(war);
		return war;
	}
}
