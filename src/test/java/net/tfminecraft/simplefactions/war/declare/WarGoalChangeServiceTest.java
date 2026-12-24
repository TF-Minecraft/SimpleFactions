package net.tfminecraft.simplefactions.war.declare;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.testsupport.Said;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.managers.LogManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleSideMembers;
import net.tfminecraft.simplefactions.war.core.Side;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.core.WarDemand;
import net.tfminecraft.simplefactions.war.enums.WarGoalType;
import net.tfminecraft.simplefactions.war.enums.WarType;
import net.tfminecraft.simplefactions.war.history.WarHistoryEvents;
import net.tfminecraft.simplefactions.war.notice.WarNotices;

/** Staff swap a war's main goal before its first battle; the route is rebuilt and both sides told. */
class WarGoalChangeServiceTest {
	private Faction attacker;
	private Faction defender;
	private War war;
	private MockedStatic<WarManager> wars;
	private MockedStatic<WarNotices> notices;
	private MockedStatic<WarHistoryEvents> history;
	private MockedStatic<BattleSideMembers> members;
	private MockedStatic<LogManager> logs;
	private MockedStatic<WarDemandRules> rules;
	private MockedConstruction<WarGoalValidator> validators;
	private WarValidationResult verdict;

	@BeforeEach
	void setUp() {
		attacker = mock(Faction.class);
		defender = mock(Faction.class);
		when(attacker.getId()).thenReturn("alms");
		when(defender.getId()).thenReturn("sun");
		when(defender.getName()).thenReturn("Sunsora");
		war = new War(4, new Side(attacker), new Side(defender), WarGoalType.PILLAGE, WarType.PILLAGE, null, 20,
				java.time.Instant.parse("2026-11-30T05:18:00Z"));
		war.setTargetSettlementId("Neo_Nordbaum");
		wars = mockStatic(WarManager.class);
		wars.when(() -> WarManager.regenerateCampaign(war)).thenReturn(true);
		notices = mockStatic(WarNotices.class);
		history = mockStatic(WarHistoryEvents.class);
		members = mockStatic(BattleSideMembers.class);
		members.when(() -> BattleSideMembers.collectEligibleMemberNames(war.getAttackers())).thenReturn(Set.of("Jing"));
		members.when(() -> BattleSideMembers.collectEligibleMemberNames(war.getDefenders())).thenReturn(Set.of("Sol"));
		logs = mockStatic(LogManager.class);
		rules = mockStatic(WarDemandRules.class, org.mockito.Mockito.CALLS_REAL_METHODS);
		rules.when(() -> WarDemandRules.isCivilWar(any())).thenReturn(false);
		verdict = WarValidationResult.ok();
		validators = mockConstruction(WarGoalValidator.class,
				(validator, context) -> when(validator.validate(any())).thenAnswer(call -> verdict));
	}

	@AfterEach
	void tearDown() {
		validators.close();
		rules.close();
		logs.close();
		members.close();
		history.close();
		notices.close();
		wars.close();
	}

	@Test
	void aPillageWarBecomesADeJureAnnexAndBothSidesAreTold() {
		assertNull(WarGoalChangeService.change(war, annex("COUNTY_21")));

		assertEquals(WarGoalType.DE_JURE_ANNEX, war.getGoal());
		assertEquals(WarType.DE_JURE, war.getWarType());
		assertEquals("COUNTY_21", war.getTargetTitleId());
		assertNull(war.getTargetSettlementId());
		notices.verify(() -> WarNotices.send(org.mockito.ArgumentMatchers.eq("Jing"), Said.holding("is now")));
		notices.verify(() -> WarNotices.send(org.mockito.ArgumentMatchers.eq("Sol"), Said.holding("is now")));
		history.verify(() -> WarHistoryEvents.votesChanged(war));
	}

	@Test
	void aGoalWithoutARouteLeavesTheWarAsItWas() {
		wars.when(() -> WarManager.regenerateCampaign(war)).thenReturn(false);

		assertEquals(WarGoalChangeService.NO_ROUTE, WarGoalChangeService.change(war, annex("COUNTY_21")));

		assertEquals(WarGoalType.PILLAGE, war.getGoal());
		assertEquals(WarType.PILLAGE, war.getWarType());
		assertEquals("Neo_Nordbaum", war.getTargetSettlementId());
		assertNull(war.getTargetTitleId());
		wars.verify(() -> WarManager.regenerateCampaign(war), org.mockito.Mockito.times(1));
		notices.verify(() -> WarNotices.send(anyString(), org.mockito.ArgumentMatchers.any()), never());
	}

	@Test
	void aWarWithABattleDayKeepsItsGoal() {
		war.getAvailability().putBattleDay(net.tfminecraft.simplefactions.war.campaign.availability.LockedBattleDay
				.open(java.time.LocalDate.of(2026, 12, 6), false));

		assertEquals(WarGoalChangeService.HAS_BATTLE_DAY, WarGoalChangeService.change(war, annex("COUNTY_21")));
		assertEquals(WarGoalType.PILLAGE, war.getGoal());
	}

	@Test
	void theGoalMustPassItsOwnRules() {
		verdict = WarValidationResult.fail(Reply.of("war.declare.title-out-of-reach"));

		Said.refusal("You must hold a province in this title, or border it by land or sea.",
				WarGoalChangeService.change(war, annex("COUNTY_99")));
		assertEquals(WarGoalType.PILLAGE, war.getGoal());
	}

	@Test
	void theSecondDemandCannotBeRepeatedAsTheGoal() {
		war.setSecondDemand(true, new WarDemand(WarGoalType.DE_JURE_ANNEX, "alms", "sun", null, "COUNTY_21", null,
				null, null));

		assertEquals(WarGoalChangeService.SAME_AS_SECOND, WarGoalChangeService.change(war, annex("COUNTY_21")));
		assertNull(WarGoalChangeService.change(war, annex("COUNTY_25")));
	}

	@Test
	void endedRaidCivilAndFoughtWarsKeepTheirGoal() {
		assertEquals(WarGoalChangeService.NOT_ACTIVE, WarGoalChangeService.change(null, annex("COUNTY_21")));
		war.setFirstBattleStarted(true);
		assertEquals(WarGoalChangeService.LOCKED, WarGoalChangeService.change(war, annex("COUNTY_21")));
		war.setFirstBattleStarted(false);
		rules.when(() -> WarDemandRules.isCivilWar(war)).thenReturn(true);
		assertEquals(WarGoalChangeService.NOT_CHANGEABLE, WarGoalChangeService.change(war, annex("COUNTY_21")));
		rules.when(() -> WarDemandRules.isCivilWar(war)).thenReturn(false);
		war.setMovementId("movement");
		assertEquals(WarGoalChangeService.NOT_CHANGEABLE, WarGoalChangeService.change(war, annex("COUNTY_21")));
		war.setMovementId(null);
		war.setWarType(WarType.RAID);
		assertEquals(WarGoalChangeService.NOT_CHANGEABLE, WarGoalChangeService.change(war, annex("COUNTY_21")));
		war.setWarType(WarType.PILLAGE);
		war.end(net.tfminecraft.simplefactions.war.enums.WarEndReason.ADMIN_END);
		assertEquals(WarGoalChangeService.NOT_ACTIVE, WarGoalChangeService.change(war, annex("COUNTY_21")));
	}

	@Test
	void everyGoalKeepsOnlyItsOwnArguments() {
		assertNull(WarGoalChangeService.change(war, new WarDeclareRequest(attacker, defender,
				WarGoalType.CHANGE_GOVERNMENT, "COUNTY_21", "x", "y", "gov", "lead", "town")));
		assertEquals("gov", war.getGovernmentLawId());
		assertEquals("lead", war.getLeadershipLawId());
		assertNull(war.getTargetTitleId());
		assertNull(war.getTargetSettlementId());
		assertNull(WarGoalChangeService.change(war, new WarDeclareRequest(attacker, defender,
				WarGoalType.TRANSFER_SUBJECT, null, "vassal", null, null, null, null)));
		assertEquals("vassal", war.getSubjectFactionId());
		assertNull(war.getGovernmentLawId());
		assertNull(WarGoalChangeService.change(war, new WarDeclareRequest(attacker, defender,
				WarGoalType.SUBJUGATE, null, null, "subject", null, null, null)));
		assertEquals("subject", war.getRelationTypeId());
		assertNull(war.getSubjectFactionId());
		assertNull(WarGoalChangeService.change(war, new WarDeclareRequest(attacker, defender,
				WarGoalType.PILLAGE, null, null, null, null, null, "Neo_Nordbaum")));
		assertEquals("Neo_Nordbaum", war.getTargetSettlementId());
		assertNull(war.getRelationTypeId());
	}

	private WarDeclareRequest annex(String titleId) {
		return new WarDeclareRequest(attacker, defender, WarGoalType.DE_JURE_ANNEX, titleId, null);
	}
}
