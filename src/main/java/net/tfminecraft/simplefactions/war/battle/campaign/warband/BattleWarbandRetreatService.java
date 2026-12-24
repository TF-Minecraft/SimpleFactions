package net.tfminecraft.simplefactions.war.battle.campaign.warband;


import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService;
import java.time.Duration;
import java.time.Instant;

import org.bukkit.Sound;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleSides;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleEndSupport;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.enums.BattleEndReason;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;
import net.tfminecraft.simplefactions.war.battle.template.BattleTemplate;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandManager;
import net.tfminecraft.simplefactions.war.core.Side;
import net.tfminecraft.simplefactions.war.core.War;

public final class BattleWarbandRetreatService {
	public enum RetreatResult {
		SUCCESS,
		REJECTED_NOT_IN_WARBAND,
		REJECTED_NOT_LEADER,
		REJECTED_PENDING_LEADER,
		REJECTED_NOT_IN_BATTLE,
		REJECTED_BATTLE_NOT_STARTED,
		REJECTED_NOT_CAMPAIGN_BATTLE,
		REJECTED_RAID,
		REJECTED_WRONG_BATTLE_TYPE,
		REJECTED_WAR_INACTIVE,
		REJECTED_TOO_EARLY,
		REJECTED_NO_OPPONENT
	}

	private BattleWarbandRetreatService() {
	}

	public static boolean canRetreat(Player player, Instant now) {
		return retreatRejection(player, now) == null;
	}

	public static RetreatResult retreatRejection(Player player, Instant now) {
		if (player == null) {
			return RetreatResult.REJECTED_NOT_IN_WARBAND;
		}
		Warband warband = WarbandManager.getByLeader(player);
		if (warband == null) {
			if (WarbandManager.getByMemberId(player.getUniqueId()) != null) {
				return RetreatResult.REJECTED_NOT_LEADER;
			}
			return RetreatResult.REJECTED_NOT_IN_WARBAND;
		}
		CampaignBattleJoinService.CampaignBattleContext ctx =
				CampaignBattleJoinService.findCampaignBattleForWarband(warband);
		if (ctx == null) {
			return RetreatResult.REJECTED_NOT_IN_BATTLE;
		}

		Battle battle = ctx.battle();
		if (!battle.hasStarted()) {
			return RetreatResult.REJECTED_BATTLE_NOT_STARTED;
		}
		if (battle.isCampaignRaid() || battle.getBattleType() == BattleType.RAID) {
			return RetreatResult.REJECTED_RAID;
		}
		BattleType battleType = battle.getBattleType();
		if (battleType != BattleType.FIELD && battleType != BattleType.SIEGE) {
			return RetreatResult.REJECTED_WRONG_BATTLE_TYPE;
		}
		if (battle.getStartedAt() == null) {
			return RetreatResult.REJECTED_TOO_EARLY;
		}
		long elapsedSeconds = Duration.between(battle.getStartedAt(), now).getSeconds();
		if (elapsedSeconds < Cache.battleRetreatMinElapsedSeconds) {
			return RetreatResult.REJECTED_TOO_EARLY;
		}

		String opponentSideId = opponentSideId(battle, ctx.sideId());
		if (opponentSideId == null) {
			return RetreatResult.REJECTED_NO_OPPONENT;
		}
		return null;
	}

	public static RetreatResult retreat(Player player, Instant now) {
		RetreatResult rejection = retreatRejection(player, now);
		if (rejection != null) {
			return rejection;
		}

		Warband warband = WarbandManager.getByLeader(player);
		CampaignBattleJoinService.CampaignBattleContext ctx =
				CampaignBattleJoinService.findCampaignBattleForWarband(warband);
		Battle battle = ctx.battle();
		String opponentSideId = opponentSideId(battle, ctx.sideId());
		BattleEndSupport.endBattle(battle, opponentSideId, BattleEndReason.RETREAT);
		return RetreatResult.SUCCESS;
	}

	public static String opponentSideId(Battle battle, String retreatingSideId) {
		if (battle == null || retreatingSideId == null) {
			return null;
		}
		String opponentId = opposingBattleSideId(battle, retreatingSideId);
		if (opponentId == null) {
			return null;
		}
		BattleSide opponent = battle.getSideById(opponentId);
		return opponent != null ? opponentId : null;
	}

	private static String opposingBattleSideId(Battle battle, String retreatingSideId) {
		War war = battle.getWarId() != null ? WarManager.getById(battle.getWarId()) : null;
		Side retreating = CampaignBattleSides.warSideFor(war, battle, retreatingSideId);
		if (war != null && retreating != null) {
			Side opponent = retreating == war.getAttackers() ? war.getDefenders() : war.getAttackers();
			return CampaignBattleSides.battleSideFor(war, battle, opponent);
		}
		if (BattleTemplate.ATTACKER_SIDE.equalsIgnoreCase(retreatingSideId)) {
			return BattleTemplate.DEFENDER_SIDE;
		}
		if (BattleTemplate.DEFENDER_SIDE.equalsIgnoreCase(retreatingSideId)) {
			return BattleTemplate.ATTACKER_SIDE;
		}
		return null;
	}

	public static long remainingSecondsUntilRetreat(Battle battle, Instant now) {
		if (battle == null || battle.getStartedAt() == null || now == null) {
			return Cache.battleRetreatMinElapsedSeconds;
		}
		long elapsedSeconds = Duration.between(battle.getStartedAt(), now).getSeconds();
		return Math.max(0L, Cache.battleRetreatMinElapsedSeconds - elapsedSeconds);
	}

	public static final class Messages {
		public static final Reply NOT_IN_WARBAND = Reply.of("battle.retreat.no-warband");
		public static final Reply NOT_LEADER = Reply.of("battle.retreat.not-leader");
		public static final Reply PENDING_LEADER = Reply.of("battle.retreat.no-leader");
		public static final Reply NOT_IN_BATTLE = Reply.of("battle.retreat.no-battle");
		public static final Reply BATTLE_NOT_STARTED = Reply.of("battle.retreat.not-started");
		public static final Reply NOT_CAMPAIGN = Reply.of("battle.retreat.not-campaign");
		public static final Reply RAID = Reply.of("battle.retreat.raid");
		public static final Reply WRONG_BATTLE_TYPE = Reply.of("battle.retreat.wrong-type");
		public static final Reply WAR_INACTIVE = Reply.of("battle.retreat.no-war");
		public static final Reply NO_OPPONENT = Reply.of("battle.retreat.no-opponent");
		public static final Reply SUCCESS = Reply.of("battle.retreat.done");

		private Messages() {
		}

		public static Reply messageForResult(RetreatResult result) {
			return messageForResult(result, null, null);
		}

		public static Reply messageForResult(RetreatResult result, Player player, Instant now) {
			if (result == null) {
				return null;
			}
			return switch (result) {
				case SUCCESS -> SUCCESS;
				case REJECTED_NOT_IN_WARBAND -> NOT_IN_WARBAND;
				case REJECTED_NOT_LEADER -> NOT_LEADER;
				case REJECTED_PENDING_LEADER -> PENDING_LEADER;
				case REJECTED_NOT_IN_BATTLE -> NOT_IN_BATTLE;
				case REJECTED_BATTLE_NOT_STARTED -> BATTLE_NOT_STARTED;
				case REJECTED_NOT_CAMPAIGN_BATTLE -> NOT_CAMPAIGN;
				case REJECTED_RAID -> RAID;
				case REJECTED_WRONG_BATTLE_TYPE -> WRONG_BATTLE_TYPE;
				case REJECTED_WAR_INACTIVE -> WAR_INACTIVE;
				case REJECTED_NO_OPPONENT -> NO_OPPONENT;
				case REJECTED_TOO_EARLY -> buildTooEarlyMessage(player, now);
			};
		}

		private static Reply buildTooEarlyMessage(Player player, Instant now) {
			if (player == null || now == null) {
				return Reply.of("battle.retreat.too-early");
			}
			Warband warband = WarbandManager.getByLeader(player);
			if (warband == null) {
				return Reply.of("battle.retreat.too-early");
			}
			CampaignBattleJoinService.CampaignBattleContext ctx =
					CampaignBattleJoinService.findCampaignBattleForWarband(warband);
			if (ctx == null) {
				return Reply.of("battle.retreat.too-early");
			}
			Battle battle = ctx.battle();
			long remainingSeconds = BattleWarbandRetreatService.remainingSecondsUntilRetreat(battle, now);
			long remainingMinutes = (remainingSeconds + 59L) / 60L;
			if (remainingMinutes <= 1L) {
				return Reply.of("battle.retreat.another-minute");
			}
			return Reply.of("battle.retreat.another-minutes", "minutes", remainingMinutes);
		}
	}

	public static final class ConfirmHandler {
		private ConfirmHandler() {
		}

		public static void handleConfirm(Player player, boolean confirmed) {
			if (player == null) {
				return;
			}
			if (FactionManager.inv != null) {
				FactionManager.inv.confirming.remove(player);
			}
			if (!confirmed) {
				player.closeInventory();
				return;
			}
			Instant now = Instant.now();
			RetreatResult result = BattleWarbandRetreatService.retreat(player, now);
			Messages.messageForResult(result, player, now).send(player);
			if (result == RetreatResult.SUCCESS) {
				player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
			}
		}
	}
}
