package net.tfminecraft.simplefactions.war.battle.campaign.warband;

import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.messages.Reply;


import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService;
import java.util.UUID;

import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.engine.win.FieldWinService;
import net.tfminecraft.simplefactions.war.battle.engine.win.SiegeWinService;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;
import net.tfminecraft.simplefactions.war.battle.ui.BattleInventoryManager;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.war.battle.persistence.BattlePersistenceService;

public final class CampaignWarbandBattleService {
	private CampaignWarbandBattleService() {
	}

	public static Reply validateMidBattleJoin(
			net.tfminecraft.simplefactions.war.core.War war,
			Battle battle,
			String sideId,
			Warband warband,
			String memberKey,
			UUID playerId) {
		return validateMidBattleJoin(war, battle, sideId, warband, memberKey, playerId, false);
	}

	/** {@code staff} lets staff put back someone who left this battle. */
	public static Reply validateMidBattleJoin(
			net.tfminecraft.simplefactions.war.core.War war,
			Battle battle,
			String sideId,
			Warband warband,
			String memberKey,
			UUID playerId,
			boolean staff) {
		if (war == null || battle == null || warband == null || memberKey == null) {
			return Reply.of("warband.join.campaign-invalid");
		}
		if (!battle.hasStarted()) {
			return null;
		}
		net.tfminecraft.simplefactions.objects.Faction faction =
				net.tfminecraft.simplefactions.managers.FactionManager.getByMember(memberKey);
		if (faction == null) {
			return Reply.of("warband.join.campaign-no-faction");
		}
		net.tfminecraft.simplefactions.war.core.Side battleSide =
				CampaignBattleJoinService.resolveWarSide(war, battle, sideId);
		if (battleSide == null) {
			return Reply.of("warband.join.faction-not-on-side");
		}
		Reply mercenaryError = CampaignBattleJoinService.validateMercenaryRoster(
				war, battle, sideId, battleSide, memberKey, playerId);
		if (mercenaryError != null) {
			return mercenaryError;
		}
		net.tfminecraft.simplefactions.war.core.Side playerSide =
				CampaignBattleJoinService.rosterSideFor(war, memberKey, faction);
		if (playerSide == null || playerSide != battleSide) {
			return Reply.of("warband.join.faction-not-on-side");
		}
		if (!staff && playerId != null
				&& CampaignWarbandLeaveBlock.isBlocked(battle.getId(), warband.getId(), playerId)) {
			return Reply.of("warband.join.cannot-rejoin");
		}
		BattleSide battleSideEntity = battle.getSideById(sideId);
		if (battleSideEntity == null || battleSideEntity.getLives() <= 0) {
			return Reply.of("warband.join.no-lives");
		}
		return null;
	}

	public static void onMemberJoined(Player player, Warband warband, CampaignBattleJoinService.CampaignBattleContext ctx) {
		if (player == null || warband == null || ctx == null || !warband.hasMember(player)) {
			return;
		}
		var joined = Members.session(player).filter(Members::isCurrent).orElse(null);
		if (joined == null) return;
		Battle battle = ctx.battle();
		if (!battle.hasStarted()) {
			return;
		}
		BattleSide side = battle.getSideById(ctx.sideId());
		if (side == null) {
			return;
		}
		if (battle.isCampaignRaid()) {
			BattleManager.currentBattle.put(player, battle);
			if (battle.hasTeleport() && side.getSpawn() != null) {
				player.teleport(side.getSpawn());
			}
			return;
		}
		side.tickLife();
		side.updateBossBar(battle.getAllParticipants());
		BattleManager.currentBattle.put(player, battle);
		side.addBossBarPlayer(player);
		if (battle.hasTeleport() && side.getSpawn() != null) {
			player.teleport(side.getSpawn());
		}
		if (battle.getBattleType() == BattleType.FIELD && battle.getPointManager().getPoints().size() > 0) {
			new org.bukkit.scheduler.BukkitRunnable() {
				@Override
				public void run() {
					if (!player.isOnline() || !battle.hasStarted()
							|| BattleManager.currentBattle.get(player) != battle
							|| !Members.isCurrent(joined)
							|| !Members.session(player).filter(joined::equals).isPresent()
							|| !warband.hasMember(player)) {
						return;
					}
					BattleInventoryManager inv = new BattleInventoryManager();
					inv.spawnList(player, battle);
				}
			}.runTaskLater(net.tfminecraft.simplefactions.SimpleFactions.plugin, 2L);
		}
	}

	public static void processLeave(Player player, Warband warband, boolean voluntaryLeave) {
		if (player == null || warband == null) {
			return;
		}
		processLeave(player.getUniqueId(), player, warband, voluntaryLeave);
	}

	/** {@code player} is null when the account is offline, e.g. a character kicked from its faction. */
	public static void processLeave(UUID playerId, Player player, Warband warband, boolean voluntaryLeave) {
		boolean wasLeader = playerId.equals(warband.getLeaderId());
		CampaignBattleJoinService.CampaignBattleContext ctx =
				CampaignBattleJoinService.findCampaignBattleForWarband(warband);

		if (ctx != null && ctx.battle().hasStarted() && voluntaryLeave) {
			CampaignWarbandLeaveBlock.block(ctx.battle().getId(), warband.getId(), playerId);
		}
		if (player != null) detachFromBattle(player, warband);
		warband.removeMember(playerId);

		if (wasLeader) {
			UUID nextLeader = warband.getOldestRealMemberId(null);
			if (nextLeader != null) {
				warband.setLeaderId(nextLeader);
			} else {
				warband.resetToPendingLeader();
			}
		}

		if (ctx != null && ctx.battle().hasStarted() && warband.getRealMemberCount() == 0) {
			checkSideAutoLose(ctx.battle(), ctx.sideId());
		}
		BattlePersistenceService.persistWarband(warband);
		if (ctx != null) {
			BattlePersistenceService.persistBattle(ctx.battle());
		}
	}

	private static void checkSideAutoLose(Battle battle, String sideId) {
		BattleSide side = battle.getSideById(sideId);
		for (Warband band : side.getBands()) {
			if (band.getRealMemberCount() > 0) {
				return;
			}
		}
		side.setLives(0);
		if (battle.getBattleType() == BattleType.SIEGE) {
			SiegeWinService.checkSiegeWin(battle);
		} else if (battle.getBattleType() == BattleType.FIELD) {
			FieldWinService.checkFieldWin(battle);
		}
	}

	private static void detachFromBattle(Player player, Warband warband) {
		BattleManager.currentBattle.remove(player);
		BattleSide side = findSideForWarband(warband);
		if (side != null) {
			side.removeBossBarPlayer(player);
		}
	}

	private static BattleSide findSideForWarband(Warband warband) {
		for (Battle battle : BattleManager.get()) {
			for (BattleSide side : battle.getSides()) {
				if (side.getBands().contains(warband)) {
					return side;
				}
			}
		}
		return null;
	}

	public static boolean isWarSideMainLeader(
			net.tfminecraft.simplefactions.war.core.War war,
			Warband warband,
			String memberKey) {
		if (war == null || warband == null || memberKey == null || memberKey.isBlank()) {
			return false;
		}
		String sideId = warband.getCampaignSideId();
		if (sideId == null) {
			return false;
		}
		net.tfminecraft.simplefactions.war.core.Side side =
				net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidWarbandService.isRaidWarband(warband)
						? CampaignBattleJoinService.resolveWarSide(war, null, sideId)
						: CampaignBattleJoinService.resolveWarSide(war, sideId);
		if (side == null) {
			return false;
		}
		for (net.tfminecraft.simplefactions.war.core.Participant par : side.getMainParticipants()) {
			if (par.getLeader() != null
					&& memberKey.equals(par.getLeader().getLeader())) {
				return true;
			}
		}
		return false;
	}
}
