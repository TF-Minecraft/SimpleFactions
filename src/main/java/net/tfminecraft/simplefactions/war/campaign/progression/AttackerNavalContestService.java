package net.tfminecraft.simplefactions.war.campaign.progression;



import net.tfminecraft.tlibs.feedback.Message;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.war.history.BattleResolution;
import net.tfminecraft.simplefactions.war.campaign.progression.CampaignSideService.CampaignSideRole;
import net.tfminecraft.simplefactions.war.campaign.progression.postbattle.CampaignPostBattleChoiceService;
import java.util.Optional;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleOutcomeService;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.persistence.BattlePersistenceService;
import net.tfminecraft.simplefactions.war.campaign.runtime.pick.BattleInstallationInPlayService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleSideMembers;
import net.tfminecraft.simplefactions.war.campaign.schedule.CampaignScheduleService;
import net.tfminecraft.simplefactions.war.core.Side;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.installation.InstallationKind;
import net.tfminecraft.simplefactions.installation.handler.InstallationHandler;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRecord;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRegistry;

public final class AttackerNavalContestService {
	private static final String SHIPS_CATEGORY = "ships";

	private AttackerNavalContestService() {}

	public static boolean isNavalSlotActive(War war) {
		return CampaignScheduleService.slotAtActiveIndex(war)
				.map(slot -> CampaignNavyGate.isNavalKind(slot.kind()))
				.orElse(false);
	}

	public static boolean wouldAttackerAutoLoseNaval(War war) {
		return isNavalSlotActive(war) && !hasBerthedNavalAtInPlayPort(war);
	}

	public static boolean hasBerthedNavalAtInPlayPort(War war) {
		Side offensive = offensiveSide(war);
		if (offensive == null) {
			return false;
		}
		PlayerVehicleRegistry registry = vehicleRegistryOrNull();
		if (registry == null) {
			return false;
		}
		for (Faction faction : BattleSideMembers.collectParticipatingFactions(offensive)) {
			if (hasBerthedNavalAtInPlayPort(war, faction, registry)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Applies an automatic naval-slot loss when the coalition on the offensive has no berthed navy
	 * at an in-play port. The other coalition wins the slot.
	 *
	 * @return true if auto-loss was applied and the caller should not start a live battle
	 */
	public static boolean applyIfAttackerHasNoBerthedNavy(War war, int battleProvinceId) {
		if (war == null || !war.isActive() || battleProvinceId <= 0) {
			return false;
		}
		if (CampaignPostBattleChoiceService.needsAnyChoice(war)) {
			return false;
		}
		if (!wouldAttackerAutoLoseNaval(war)) {
			return false;
		}

		Battle existing = BattleManager.getByWarId(war.getId());
		if (existing != null && existing.hasStarted()) {
			return false;
		}

		purgeUnstartedBattle(war);

		CampaignSideRole offensive = CampaignCapabilityService.battleOffensiveCoalition(war);
		CampaignSideRole winner = offensive != null ? offensive.opposing() : CampaignSideRole.DEFENDER;
		CampaignBattleOutcomeService.applyCampaignBattleOutcome(
				war,
				CampaignSideService.coalitionToBelligerentRole(winner),
				battleProvinceId,
				null,
				null,
				offensive,
				BattleResolution.NAVAL_DEFAULT);
		CampaignBattleOutcomeService.finalizeCampaignBattleAfterOutcome(war);
		broadcastAutoLoss(war);
		return true;
	}

	private static Side offensiveSide(War war) {
		if (war == null) {
			return null;
		}
		return CampaignSideService.toSide(war, CampaignCapabilityService.battleOffensiveCoalition(war));
	}

	private static boolean hasBerthedNavalAtInPlayPort(
			War war,
			Faction faction,
			PlayerVehicleRegistry registry) {
		InstallationHandler handler = faction.getInstallationHandler();
		for (Installation installation : handler.getAll()) {
			if (installation == null || installation.getKind() != InstallationKind.PORT) {
				continue;
			}
			if (!BattleInstallationInPlayService.isInPlay(war, faction.getId(), installation.getId())) {
				continue;
			}
			if (hasBerthedShip(registry, faction.getId(), installation.getId())) {
				return true;
			}
		}
		return false;
	}

	private static boolean hasBerthedShip(PlayerVehicleRegistry registry, String factionId, String installationId) {
		for (PlayerVehicleRecord record : registry.getByInstallation(factionId, installationId)) {
			Optional<String> categoryId = VehiclesConfigLoader.getCategoryId(record.getVehicleTypeId());
			if (categoryId.isPresent() && SHIPS_CATEGORY.equalsIgnoreCase(categoryId.get())) {
				return true;
			}
		}
		return false;
	}

	private static PlayerVehicleRegistry vehicleRegistryOrNull() {
		if (SimpleFactions.plugin == null) {
			return null;
		}
		return SimpleFactions.getVehicleRegistry();
	}

	private static void purgeUnstartedBattle(War war) {
		Battle battle = BattleManager.getByWarId(war.getId());
		if (battle == null || battle.hasStarted()) {
			return;
		}
		BattlePersistenceService.deleteCampaignBattle(battle);
		BattleManager.clearEditorSessions(battle);
		BattleManager.deleteBattle(battle);
	}

	private static void broadcastAutoLoss(War war) {
		if (Bukkit.getServer() == null) {
			return;
		}
		Message message = Texts.get("war.forfeit.naval");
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
