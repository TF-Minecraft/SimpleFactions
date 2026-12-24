package net.tfminecraft.simplefactions.war.battle.campaign;

import net.tfminecraft.simplefactions.identity.Members;
import java.util.Map;
import java.util.Optional;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.persistence.BattlePersistenceService;
import net.tfminecraft.simplefactions.war.battle.events.BattleEndedEvent;
import net.tfminecraft.simplefactions.war.battle.military.BattleCasualtyService;
import net.tfminecraft.simplefactions.war.battle.military.BattleCasualtyTally;
import net.tfminecraft.simplefactions.war.enums.CampaignPhase;
import net.tfminecraft.simplefactions.war.history.BattleResolution;
import net.tfminecraft.simplefactions.war.history.WarHistoryEvents;
import net.tfminecraft.simplefactions.war.battle.campaign.BattleNamingService;
import net.tfminecraft.simplefactions.war.enums.ObjectiveHolder;
import net.tfminecraft.simplefactions.war.enums.WarEndReason;
import net.tfminecraft.simplefactions.war.enums.CampaignBattleKind;
import net.tfminecraft.simplefactions.war.campaign.progression.BelligerentRole;
import net.tfminecraft.simplefactions.war.campaign.progression.postbattle.CampaignBattleEndService;
import net.tfminecraft.simplefactions.war.campaign.progression.CampaignChoiceService;
import net.tfminecraft.simplefactions.war.campaign.progression.CampaignSideService.CampaignSideRole;
import net.tfminecraft.simplefactions.war.campaign.progression.CampaignSideService;
import net.tfminecraft.simplefactions.war.campaign.progression.postbattle.CampaignMilitaryWalkoverService;
import net.tfminecraft.simplefactions.war.campaign.progression.postbattle.CampaignPostBattleChoiceService;
import net.tfminecraft.simplefactions.war.campaign.ui.CampaignPushTarget;
import net.tfminecraft.simplefactions.war.campaign.progression.OccupationService;
import net.tfminecraft.simplefactions.war.pathfinder.TitleManagerProvinceOwnerLookup;
import net.tfminecraft.simplefactions.war.resolution.ResolutionContext;
import net.tfminecraft.simplefactions.war.resolution.WarResolutionService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleScheduleService;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleSideMembers;
import net.tfminecraft.simplefactions.war.campaign.schedule.CampaignScheduleService;
import net.tfminecraft.simplefactions.war.campaign.zoc.FortControlService;
import net.tfminecraft.simplefactions.installation.WartimeInstallationService;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.war.campaign.raid.fight.CampaignRaidBattleService;
import net.tfminecraft.simplefactions.war.campaign.schedule.ScheduledCampaignBattle;
import net.tfminecraft.tlibs.feedback.Message;

public class CampaignBattleOutcomeService implements Listener {
	public record CampaignBattleApplyResult(
			boolean progressionApplied,
			boolean postBattleChoicePending,
			Optional<WarEndReason> autoEndReason) {}

	@EventHandler
	public void onBattleEnded(BattleEndedEvent event) {
		handleBattleEnded(event);
	}

	static void handleBattleEnded(BattleEndedEvent event) {
		if (event == null || event.getWarId() == null) {
			return;
		}

		War war = WarManager.getById(event.getWarId());
		if (war == null || !war.isActive()) {
			return;
		}

		if (CampaignRaidBattleService.isCampaignRaidEvent(war, event)) {
			return;
		}

		Battle battle = BattleManager.getByString(event.getBattleId());
		BelligerentRole winnerRole = mapWinningSide(war, battle, event.getWinningSideId());
		Integer battleProvinceId = battle != null && battle.getProvinceId() != null
				? battle.getProvinceId()
				: war.getScheduledBattleProvinceId();

		CampaignBattleApplyResult result = applyCampaignBattleOutcome(
				war,
				winnerRole,
				battleProvinceId,
				battle,
				event.getSideCasualties(),
				null,
				BattleResolution.FOUGHT);

		if (battle != null) {
			finalizeCampaignBattleAfterOutcome(war, battle);
		} else if (WarManager.getById(war.getId()) != null) {
			WarManager.persist(war);
		}
		broadcastBattleEnded(war, event.getWinningSideId(), result);
	}

	public static void finalizeCampaignBattleAfterOutcome(War war, Battle battle) {
		if (battle != null) {
			BattlePersistenceService.deleteCampaignBattle(battle);
		}
		if (war != null && WarManager.getById(war.getId()) != null) {
			WarManager.persist(war);
		}
	}

	public static void finalizeCampaignBattleAfterOutcome(War war) {
		finalizeCampaignBattleAfterOutcome(war, war != null ? BattleManager.getByWarId(war.getId()) : null);
	}

	/** A result without a live battle: a staff decision unless {@code resolution} says otherwise. */
	public static CampaignBattleApplyResult applyCampaignBattleOutcome(
			War war,
			BelligerentRole winnerRole,
			Integer battleProvinceId) {
		return applyCampaignBattleOutcome(war, winnerRole, battleProvinceId, BattleResolution.STAFF);
	}

	public static CampaignBattleApplyResult applyCampaignBattleOutcome(
			War war,
			BelligerentRole winnerRole,
			Integer battleProvinceId,
			BattleResolution resolution) {
		return applyCampaignBattleOutcome(war, winnerRole, battleProvinceId, null, null, null, resolution);
	}

	public static CampaignBattleApplyResult applyCampaignBattleOutcome(
			War war,
			BelligerentRole winnerRole,
			Integer battleProvinceId,
			Battle battle,
			Map<String, Integer> sideCasualties) {
		return applyCampaignBattleOutcome(war, winnerRole, battleProvinceId, battle, sideCasualties, null);
	}

	public static CampaignBattleApplyResult applyCampaignBattleOutcome(
			War war,
			BelligerentRole winnerRole,
			Integer battleProvinceId,
			Battle battle,
			Map<String, Integer> sideCasualties,
			CampaignSideRole lastBattleOffensiveOverride) {
		return applyCampaignBattleOutcome(war, winnerRole, battleProvinceId, battle, sideCasualties,
				lastBattleOffensiveOverride, battle != null ? BattleResolution.FOUGHT : BattleResolution.STAFF);
	}

	/** {@code resolution} only labels the battle in the war history; the outcome is the same. */
	public static CampaignBattleApplyResult applyCampaignBattleOutcome(
			War war,
			BelligerentRole winnerRole,
			Integer battleProvinceId,
			Battle battle,
			Map<String, Integer> sideCasualties,
			CampaignSideRole lastBattleOffensiveOverride,
			BattleResolution resolution) {
		if (war == null) {
			return new CampaignBattleApplyResult(false, false, Optional.empty());
		}

		int battleNumber = war.getCampaignBattlesFought() + 1;
		CampaignPhase leg = war.getCampaignPhase();
		war.setPostponementsThisCycle(0);
		// A forfeit, naval auto-loss, autoresolve or staff result settles the first battle as surely as a fight.
		war.setBuildup(false);

		CampaignPushTarget preBattlePushTarget = war.getPushTarget();
		ObjectiveHolder preBattleObjectiveHeldBy = war.getObjectiveHeldBy();

		if (lastBattleOffensiveOverride != null) {
			CampaignBattleEndService.snapshotBattleStart(war, lastBattleOffensiveOverride);
		} else {
			CampaignBattleEndService.snapshotBattleStart(war);
		}

		BattleCasualtyTally tally = battle != null
				? BattleCasualtyService.applyBattleCasualties(
						war,
						battle,
						sideCasualties != null ? sideCasualties : Map.of(),
						resolution)
				: BattleCasualtyTally.empty();

		if (winnerRole != null) {
			CampaignBattleEndService.spendOffensiveFuel(war);
		}
		CampaignBattleEndService.clearHoldPeace(war);

		ScheduledCampaignBattle foughtSlot = CampaignScheduleService.slotAtActiveIndex(war).orElse(null);

		boolean progressionApplied = false;
		if (winnerRole != null && battleProvinceId != null) {
			CampaignSideRole winner = CampaignSideService.belligerentRoleToCoalition(winnerRole);
			if (foughtSlot != null
					&& foughtSlot.kind() == CampaignBattleKind.SIEGE
					&& foughtSlot.fortInstallationId() != null
					&& winner != null) {
				FortControlService.setControllerAtProvince(war, foughtSlot.fortInstallationId(), foughtSlot.provinceId(), winner);
			}

			occupationService().applyBattleWin(war, battleProvinceId, winnerRole);
			WartimeInstallationService.occupySiegeFort(war, winnerRole, foughtSlot);
			BattleNamingService.recordLocationBattle(war, battleProvinceId, foughtSlot);
			if (CampaignScheduleService.hasActiveSchedule(war)) {
				CampaignScheduleService.advanceIndex(war);
			}
			war.setCampaignBattlesFought(war.getCampaignBattlesFought() + 1);
			progressionApplied = true;
		}
		// After casualties and occupation, before the battle can end the war.
		WarHistoryEvents.battleResolved(new WarHistoryEvents.ResolvedBattle(war, resolution, battleNumber, leg,
				battleProvinceId, foughtSlot, winnerRole, battle, sideCasualties, tally));

		CampaignSideRole winner = winnerRole == null ? null
				: CampaignSideService.belligerentRoleToCoalition(winnerRole);
		if (winner != null && battleProvinceId != null) {
			Optional<WarEndReason> battleVictory = WarResolutionService.tryEndAfterBattle(
					war,
					battleProvinceId,
					winner,
					preBattlePushTarget,
					preBattleObjectiveHeldBy);
			if (battleVictory.isPresent()) {
				return new CampaignBattleApplyResult(progressionApplied, false, battleVictory);
			}
		}

		if (winner != null) {
			if (CampaignPostBattleChoiceService.resolveMandatoryHoldIfNeeded(war, winner)) {
				BattleScheduleService.advanceAfterBattle(war, CampaignClock.now());
				// Back to VOTING like any other battle: a war left SCHEDULED is never scheduled again,
				// and its choice deadline never applies.
				BattleScheduleService.openVote(war);
				notifyPostBattleChoicePending(war);
				return new CampaignBattleApplyResult(progressionApplied, true, Optional.empty());
			}
			CampaignBattleEndService.beginPostBattleChoice(war, winner);
		}

		Optional<WarEndReason> autoEnd = Optional.empty();
		if (!CampaignPostBattleChoiceService.needsAnyChoice(war)) {
			CampaignMilitaryWalkoverService.resolvePendingWalkovers(war);
			if (WarManager.getById(war.getId()) != null) {
				autoEnd = WarResolutionService.evaluateAndMaybeEnd(war, ResolutionContext.none());
			}
		}

		if (WarManager.getById(war.getId()) != null) {
			BattleScheduleService.advanceAfterBattle(war, CampaignClock.now());
			BattleScheduleService.openVote(war);
		}

		boolean choicePending = CampaignPostBattleChoiceService.needsAnyChoice(war);
		if (choicePending) {
			notifyPostBattleChoicePending(war);
		}

		return new CampaignBattleApplyResult(progressionApplied, choicePending, autoEnd);
	}

	public static void notifyPostBattleChoicePending(War war) {
		if (war == null || !CampaignPostBattleChoiceService.needsAnyChoice(war)) {
			return;
		}
		if (Bukkit.getServer() == null) {
			return;
		}
		CampaignSideRole leaderCoalition = CampaignPostBattleChoiceService.choiceLeaderCoalition(war);
		if (leaderCoalition == null) {
			return;
		}
		Message message = Texts.get(CampaignPostBattleChoiceService.needsWinnerChoice(war)
				? "battle.campaign.choose-push" : "battle.campaign.choose-attack");
		for (String memberName : BattleSideMembers.collectEligibleMemberNames(
				CampaignSideService.toSide(war, leaderCoalition))) {
			Player player = Members.player(memberName);
			if (player != null && player.isOnline()) {
				message.send(player);
			}
		}
	}

	private static BelligerentRole mapWinningSide(War war, Battle battle, String winningSideId) {
		return CampaignBattleSides.roleFor(war, battle, winningSideId);
	}

	private static OccupationService occupationService() {
		return new OccupationService(
				SimpleFactions.plugin.getProvinceManager(),
				new TitleManagerProvinceOwnerLookup());
	}

	private static void broadcastBattleEnded(
			War war,
			String winningSideId,
			CampaignBattleApplyResult result) {
		Reply message;
		if (result.autoEndReason().isPresent()) {
			message = Reply.of("battle.campaign.ended-war");
		} else if (winningSideId == null || winningSideId.isBlank()) {
			message = Reply.of("battle.campaign.ended-no-winner", "id", war.getId());
		} else {
			message = Reply.of("battle.campaign.ended", "side", winningSideId, "id", war.getId());
		}
		if (Bukkit.getServer() == null) {
			return;
		}
		for (String memberName : BattleSideMembers.collectEligibleMemberNames(war.getAttackers())) {
			Player player = Members.player(memberName);
			if (player != null && player.isOnline()) {
				message.send(player);
			}
		}
		for (String memberName : BattleSideMembers.collectEligibleMemberNames(war.getDefenders())) {
			Player player = Members.player(memberName);
			if (player != null && player.isOnline()) {
				message.send(player);
			}
		}
	}
}
