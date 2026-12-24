package net.tfminecraft.simplefactions.war.battle.campaign;


import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.war.battle.campaign.warband.CampaignWarbandBattleService;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.core.Side;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.mercenary.contract.MercenaryEngagements;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.military.BattleLivesService;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;

public final class CampaignBattleJoinService {
	private CampaignBattleJoinService() {}

	public record CampaignBattleContext(Battle battle, String sideId, War war) {}

	public static CampaignBattleContext findCampaignBattleForWarband(Warband warband) {
		if (warband == null) {
			return null;
		}
		for (Battle battle : BattleManager.get()) {
			if (battle == null || battle.getWarId() == null) {
				continue;
			}
			War war = WarManager.getById(battle.getWarId());
			if (war == null || !war.isActive()) {
				continue;
			}
			for (BattleSide side : battle.getSides()) {
				for (Warband band : side.getBands()) {
					if (band != null && band.getId().equalsIgnoreCase(warband.getId())) {
						return new CampaignBattleContext(battle, side.getId(), war);
					}
				}
			}
		}
		return null;
	}

	public static Side resolveWarSide(War war, String battleSideId) {
		Battle battle = war != null ? BattleManager.getByWarId(war.getId()) : null;
		return resolveWarSide(war, battle, battleSideId);
	}

	public static Side resolveWarSide(War war, Battle battle, String battleSideId) {
		return CampaignBattleSides.warSideFor(war, battle, battleSideId);
	}

	public static Reply validateJoin(War war, Battle battle, Warband warband, String sideId) {
		if (war == null || battle == null || warband == null) {
			return Reply.of("battle.join.invalid");
		}
		if (!warbandSideMatches(war, battle, warband, sideId)) {
			return Reply.of("warband.join.warband-not-on-side");
		}
		return validateRosterHasRoom(war, battle, sideId, warband, warband.getMemberCount());
	}

	public static Reply validateWarbandMemberJoin(
			War war,
			Battle battle,
			String sideId,
			Warband warband,
			Player joiningPlayer) {
		if (joiningPlayer == null) {
			return Reply.of("warband.join.campaign-invalid");
		}
		return validateWarbandMemberJoin(war, battle, sideId, warband, Members.key(joiningPlayer), joiningPlayer.getUniqueId());
	}

	public static Reply validateWarbandMemberJoin(
			War war,
			Battle battle,
			String sideId,
			Warband warband,
			String memberKey) {
		return validateWarbandMemberJoin(war, battle, sideId, warband, memberKey, null);
	}

	public static Reply validateWarbandMemberJoin(
			War war,
			Battle battle,
			String sideId,
			Warband warband,
			String memberKey,
			java.util.UUID playerId) {
		return validateWarbandMemberJoin(war, battle, sideId, warband, memberKey, playerId, false);
	}

	/** {@code staff} skips the roster cap and the rejoin block, for staff forcejoin. */
	public static Reply validateWarbandMemberJoin(
			War war,
			Battle battle,
			String sideId,
			Warband warband,
			String memberKey,
			java.util.UUID playerId,
			boolean staff) {
		if (war == null || battle == null || warband == null || memberKey == null) {
			return Reply.of("warband.join.campaign-invalid");
		}
		Faction faction = FactionManager.getByMember(memberKey);
		if (faction == null) {
			return Reply.of("warband.join.campaign-no-faction");
		}
		Side battleSide = resolveWarSide(war, battle, sideId);
		if (battleSide == null) {
			return Reply.of("warband.join.faction-not-on-side");
		}
		Reply mercenaryError = validateMercenaryRoster(
				war, battle, sideId, battleSide, memberKey, playerId);
		if (mercenaryError != null) {
			return mercenaryError;
		}
		Side playerSide = rosterSideFor(war, memberKey, faction);
		if (playerSide == null || playerSide != battleSide) {
			return Reply.of("warband.join.faction-not-on-side");
		}
		if (!warbandSideMatches(war, battle, warband, sideId)) {
			return Reply.of("warband.join.warband-not-on-side");
		}
		if (battle.hasStarted()) {
			return CampaignWarbandBattleService.validateMidBattleJoin(
					war, battle, sideId, warband, memberKey, playerId, staff);
		}
		return staff ? null : validateRosterHasRoom(war, battle, sideId, warband, 1);
	}

	public static Side rosterSideFor(War war, String memberKey, Faction faction) {
		if (war == null) {
			return null;
		}
		Side contracted = MercenaryEngagements.sideFor(war, memberKey);
		if (contracted != null) {
			return contracted;
		}
		return faction == null ? null : war.getSide(faction);
	}

	public static Reply validateMercenaryRoster(
			War war,
			Battle battle,
			String sideId,
			Side battleSide,
			String memberKey,
			java.util.UUID playerId) {
		MercenaryEngagements.Engagement engagement =
				MercenaryEngagements.forPlayer(war, memberKey);
		if (engagement == null) {
			return null;
		}
		Side contracted = engagement.hirer() == null ? null : war.getSide(engagement.hirer());
		if (contracted == null || contracted != battleSide) {
			return Reply.of("warband.join.contract-other-side");
		}
		Side opposing = war.getOppositeSide(engagement.hirer());
		if (!net.tfminecraft.simplefactions.mercenary.contract.MercenaryLoyalty.canDeployAgainst(
				memberKey, opposing)) {
			return Reply.of("warband.join.contract-own-realm");
		}
		BattleSide roster = battle.getSideById(sideId);
		boolean alreadyOn = playerId != null && roster != null && isOnRoster(roster, playerId);
		int covering = MercenaryEngagements.coveringMembers(engagement, roster);
		if (!alreadyOn && covering >= engagement.promisedSlots()) {
			return Reply.of("warband.join.contract-covered");
		}
		return null;
	}

	private static boolean isOnRoster(BattleSide side, java.util.UUID playerId) {
		for (Warband band : side.getBands()) {
			if (band != null && band.hasMember(playerId)) {
				return true;
			}
		}
		return false;
	}

	public static boolean warbandSideMatches(Warband warband, String sideId) {
		if (warband == null || sideId == null) {
			return false;
		}
		if (warband.isFaction() && warband.getCampaignSideId() != null) {
			return sideId.equalsIgnoreCase(warband.getCampaignSideId());
		}
		return true;
	}

	private static boolean warbandSideMatches(War war, Battle battle, Warband warband, String sideId) {
		if (battle.isCampaignRaid() && warband.isFaction() && warband.getCampaignSideId() != null) {
			// Raid shells retain the war coalition; a counter-raid reverses the battle roles.
			Side coalition = resolveWarSide(war, null, warband.getCampaignSideId());
			return coalition != null && coalition == resolveWarSide(war, battle, sideId);
		}
		return warbandSideMatches(warband, sideId);
	}

	public static Reply validateRosterHasRoom(
			War war,
			Battle battle,
			String sideId,
			Warband warband,
			int additionalMembers) {
		if (additionalMembers <= 0) {
			return null;
		}
		if (battle.hasStarted()) {
			return null;
		}
		int cap = previewSidePoolLives(war, battle, sideId);
		int rosterAfter = countSideRoster(battle, sideId) + additionalMembers;
		if (rosterAfter > cap) {
			return Reply.of("warband.join.roster-full", "max", cap);
		}
		return null;
	}

	public static int countSideRoster(Battle battle, String sideId) {
		BattleSide side = battle != null ? battle.getSideById(sideId) : null;
		if (side == null) {
			return 0;
		}
		int total = 0;
		for (Warband band : side.getBands()) {
			if (band != null) {
				total += band.getMemberCount();
			}
		}
		return total;
	}

	/** Max side roster size before battle start (pool lives from committed regiments). */
	public static int previewSidePoolLives(War war, Battle battle, String sideId) {
		return BattleLivesService.previewCampaignSideLives(war, battle, sideId).poolLives();
	}
}
