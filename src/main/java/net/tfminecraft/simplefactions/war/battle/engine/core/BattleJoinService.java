package net.tfminecraft.simplefactions.war.battle.engine.core;

import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandManager;
import net.tfminecraft.simplefactions.war.battle.persistence.BattlePersistenceService;

public final class BattleJoinService {
	private BattleJoinService() {
	}

	/**
	 * @return null on success, or why not
	 */
	public static Reply join(Player leader, Battle battle, String sideId) {
		if (leader == null) {
			return Reply.of("battle.join.players-only");
		}
		Reply redirect = campaignPlayerJoinRedirect(battle);
		if (redirect != null) {
			return redirect;
		}
		return join(WarbandManager.getByLeader(leader), battle, sideId);
	}

	static Reply campaignPlayerJoinRedirect(Battle battle) {
		if (battle != null && battle.getWarId() != null) {
			return Reply.of("battle.join.campaign");
		}
		return null;
	}

	/**
	 * @return null on success, or why not
	 */
	public static Reply join(Warband warband, Battle battle, String sideId) {
		if (battle == null) {
			return Reply.of("battle.join.not-found");
		}
		if (sideId == null || sideId.isBlank()) {
			return Reply.of("battle.join.no-side");
		}
		if (warband == null) {
			return Reply.of("battle.join.no-warband");
		}
		if (battle.hasStarted()) {
			return Reply.of("battle.join.started");
		}
		if (battle.isLocked()) {
			return Reply.of("battle.join.locked");
		}
		if (!warband.isPendingLeader()
				&& BattleManager.getBattleByMemberId(warband.getLeaderId()) != null) {
			return Reply.of("battle.join.in-a-battle");
		}
		BattleSide side = battle.getSideById(sideId);
		if (side == null) {
			return Reply.of("battle.join.unknown-side", "side", sideId);
		}
		for (Warband band : side.getBands()) {
			if (band.getId().equalsIgnoreCase(warband.getId())) {
				return Reply.of("battle.join.in-this-battle");
			}
		}
		if (battle.getWarId() != null) {
			War war = WarManager.getById(battle.getWarId());
			if (war == null || !war.isActive()) {
				return Reply.of("battle.join.no-war");
			}
			Reply campaignError = CampaignBattleJoinService.validateJoin(war, battle, warband, sideId);
			if (campaignError != null) {
				return campaignError;
			}
		}
		side.addBand(warband);
		BattlePersistenceService.persistBattle(battle);
		BattlePersistenceService.persistWarband(warband);
		return null;
	}
}
