package net.tfminecraft.simplefactions.war.battle.campaign.warband;


import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService;
import java.time.Instant;
import java.util.UUID;

import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService.CampaignBattleContext;
import net.tfminecraft.simplefactions.war.core.WarDevMode;
import net.tfminecraft.simplefactions.war.battle.persistence.BattlePersistenceService;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandManager;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandVehicleRules;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidWarbandService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleScheduleService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleWindowService;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.messages.MenuText;

public final class CampaignWarbandSignupService {
	private CampaignWarbandSignupService() {
	}

	public static boolean isSignupOpen(War war, Instant now) {
		if (war == null || now == null) {
			return false;
		}
		if (!BattleScheduleService.isOnBattleDay(war, now)) {
			return false;
		}
		int hour = BattleWindowService.scheduleHour(now);
		if (hour >= Cache.warRaidWindowStartHour && hour < Cache.warRaidWindowEndHour) {
			return false;
		}
		return hour >= Cache.warRaidWindowEndHour;
	}

	/** Why campaign signup is closed right now: no battle day, a past one, a later one, or the raid window. */
	public static Reply signupClosedReason(War war, Instant now) {
		java.time.LocalDate day = war.getBattleDay();
		if (day == null) {
			return Reply.of("warband.join.signup-no-day");
		}
		if (day.isBefore(BattleScheduleService.battleDayDate(now))) {
			return Reply.of("warband.join.signup-day-passed", "day", day);
		}
		if (!BattleScheduleService.isOnBattleDay(war, now)) {
			return Reply.of("warband.join.signup-on-day", "day", day, "time", signupOpens());
		}
		return Reply.of("warband.join.signup-after-raids", "time", signupOpens());
	}

	/** The same reason, short enough for item lore. */
	public static String signupClosedLore(War war, Instant now) {
		java.time.LocalDate day = war.getBattleDay();
		if (day == null) {
			return MenuText.text("menu.warband.signup-no-day");
		}
		if (day.isBefore(BattleScheduleService.battleDayDate(now))) {
			return MenuText.text("menu.warband.signup-passed");
		}
		if (!BattleScheduleService.isOnBattleDay(war, now)) {
			return MenuText.text("menu.warband.signup-on-day", "day", day, "time", signupOpens());
		}
		return MenuText.text("menu.warband.signup-today", "time", signupOpens());
	}

	private static String signupOpens() {
		return String.format(java.util.Locale.ROOT, "%02d:00", Cache.warRaidWindowEndHour);
	}

	public static Reply signup(Player player, Warband warband, Faction playerFaction) {
		if (player == null || warband == null) {
			return Reply.of("warband.join.invalid");
		}
		return signupMember(player.getUniqueId(), Members.key(player), warband, playerFaction, player);
	}

	public static Reply signupMember(UUID playerId, String memberKey, Warband warband, Faction playerFaction) {
		return signupMember(playerId, memberKey, warband, playerFaction, null);
	}

	public static Reply signupMember(
			UUID playerId,
			String memberKey,
			Warband warband,
			Faction playerFaction,
			Player onlinePlayer) {
		return signupMember(playerId, memberKey, warband, playerFaction, onlinePlayer, CampaignClock.now());
	}

	public static Reply signupMember(
			UUID playerId,
			String memberKey,
			Warband warband,
			Faction playerFaction,
			Player onlinePlayer,
			Instant now) {
		return signupMember(playerId, memberKey, warband, playerFaction, onlinePlayer, now, false);
	}

	/**
	 * Staff forcejoin: the same as a signup, but past the signup hours, the roster cap and the
	 * block on rejoining a battle. Side, faction, identity and vehicle checks still apply.
	 */
	public static Reply staffSignupMember(
			UUID playerId, String memberKey, Warband warband, Faction playerFaction, Player onlinePlayer) {
		return signupMember(playerId, memberKey, warband, playerFaction, onlinePlayer, CampaignClock.now(), true);
	}

	private static Reply signupMember(
			UUID playerId,
			String memberKey,
			Warband warband,
			Faction playerFaction,
			Player onlinePlayer,
			Instant now,
			boolean staff) {
		Reply failure = signupFailure(playerId, memberKey, warband, playerFaction, onlinePlayer, now, staff);
		if(failure != null) return failure;
		if(warband.hasMember(playerId)) return null;
		var character = Warband.participant(playerId, memberKey, onlinePlayer).orElseThrow();
		CampaignBattleContext ctx = CampaignBattleJoinService.findCampaignBattleForWarband(warband);
		CampaignWarbandSideLock.Tie tie = CampaignWarbandSideLock.tieOf(warband);
		boolean firstSignup = warband.getRealMemberCount() == 0;
		applyLeaderRules(ctx, warband, playerId, memberKey);
		warband.addMember(playerId, character);
		if (tie != null && warband.getMemberCharacter(playerId).isPresent()) {
			CampaignWarbandSideLock.bind(tie.war(), tie.coalition(), playerId);
		}

		if (ctx != null && firstSignup) {
			WarDevMode.seedDummyMembersOnFirstSignupIfEnabled(
					warband, ctx.war(), ctx.battle(), ctx.sideId());
		}
		if (ctx != null && ctx.battle().hasStarted() && onlinePlayer != null) {
			CampaignWarbandBattleService.onMemberJoined(onlinePlayer, warband, ctx);
		}
		BattlePersistenceService.persistWarband(warband);
		return null;
	}

	/** The same eligibility checks as signup, without changing the roster or binding a side. */
	public static Reply signupFailure(UUID playerId, String memberKey, Warband warband,
			Faction playerFaction, Player onlinePlayer, Instant now) {
		return signupFailure(playerId, memberKey, warband, playerFaction, onlinePlayer, now, false);
	}

	private static Reply signupFailure(UUID playerId, String memberKey, Warband warband,
			Faction playerFaction, Player onlinePlayer, Instant now, boolean staff) {
		if (playerId == null || memberKey == null || warband == null) {
			return Reply.of("warband.join.invalid");
		}
		Warband current = WarbandManager.getByMemberId(playerId);
		if (current != null && current != warband) {
			return Reply.of("warband.join.already-in-another");
		}
		if (onlinePlayer != null) {
			Reply vehicleError = WarbandVehicleRules.joinBlockedReason(onlinePlayer);
			if (vehicleError != null) {
				return vehicleError;
			}
		}
		if (warband.hasMember(playerId)) {
			return Warband.participant(playerId, memberKey, onlinePlayer)
					.filter(character -> warband.getMemberCharacter(playerId).filter(character::equals).isPresent())
					.isPresent() && !warband.isIdentityHeld() ? null : Reply.of("warband.join.slot-held");
		}
		if (warband.isIdentityHeld()) return Reply.of("warband.join.held-for-review");

		CampaignBattleContext ctx = CampaignBattleJoinService.findCampaignBattleForWarband(warband);
		if (!staff
				&& !CampaignRaidWarbandService.isRaidWarband(warband)
				&& ctx != null
				&& !WarDevMode.isEnabled()
				&& !isSignupOpen(ctx.war(), now)) {
			return signupClosedReason(ctx.war(), now);
		}
		if (ctx != null) {
			Reply joinError = CampaignBattleJoinService.validateWarbandMemberJoin(
					ctx.war(), ctx.battle(), ctx.sideId(), warband, memberKey, playerId, staff);
			if (joinError != null) {
				return joinError;
			}
		}
		CampaignWarbandSideLock.Tie tie = CampaignWarbandSideLock.tieOf(warband);
		Reply sideError = tie == null ? null : CampaignWarbandSideLock.refusal(tie.war(), tie.coalition(), playerId);
		if (sideError != null) {
			return sideError;
		}

        return Warband.participant(playerId, memberKey, onlinePlayer).isPresent()
                ? null : Reply.of("warband.join.character-not-ready");
	}

	private static void applyLeaderRules(
			CampaignBattleContext ctx,
			Warband warband,
			UUID playerId,
			String memberKey) {
		if (warband.isPendingLeader()) {
			warband.setLeaderId(playerId);
			return;
		}
		if (ctx != null && CampaignWarbandBattleService.isWarSideMainLeader(ctx.war(), warband, memberKey)) {
			warband.setLeaderId(playerId);
		}
	}
}
