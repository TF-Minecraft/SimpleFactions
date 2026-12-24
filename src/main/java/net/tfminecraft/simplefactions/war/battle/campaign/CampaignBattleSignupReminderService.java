package net.tfminecraft.simplefactions.war.battle.campaign;

import net.tfminecraft.simplefactions.identity.Members;
import java.time.Instant;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandManager;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleSideMembers;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.enums.BattleSchedulePhase;
import net.tfminecraft.tlibs.feedback.Message;
import net.tfminecraft.tlibs.utils.TimeFormatter;

public final class CampaignBattleSignupReminderService {
	private static final int REMINDER_WINDOW_SECONDS = 60;

	private CampaignBattleSignupReminderService() {
	}

	public static void processReminders(War war, Instant now) {
		if (war == null || !war.isActive() || now == null) {
			return;
		}
		if (war.getBattleSchedulePhase() != BattleSchedulePhase.SCHEDULED) {
			return;
		}
		Instant scheduledAt = war.getScheduledBattleAt();
		if (scheduledAt == null) {
			return;
		}
		Battle battle = BattleManager.getByWarId(war.getId());
		if (battle == null || battle.hasStarted()) {
			return;
		}
		List<Integer> offsets = Cache.battleSignupReminderSecondsBefore;
		if (offsets == null || offsets.isEmpty()) {
			return;
		}

		int offset = findNextDueReminderOffset(war, scheduledAt, now);
		if (offset < 0) {
			return;
		}
		broadcastReminder(war, battle, offset);
		war.getSignupRemindersSent().add(offset);
		WarManager.persist(war);
	}

	private static int findNextDueReminderOffset(War war, Instant scheduledAt, Instant now) {
		List<Integer> offsets = Cache.battleSignupReminderSecondsBefore;
		int nextOffset = -1;
		for (int offset : offsets) {
			if (war.getSignupRemindersSent().contains(offset)) {
				continue;
			}
			Instant reminderAt = scheduledAt.minusSeconds(offset);
			if (now.isBefore(reminderAt) || !now.isBefore(reminderAt.plusSeconds(REMINDER_WINDOW_SECONDS))) {
				continue;
			}
			if (nextOffset < 0 || offset < nextOffset) {
				nextOffset = offset;
			}
		}
		return nextOffset;
	}

	private static void broadcastReminder(War war, Battle battle, int offsetSeconds) {
		Message message = Texts.get("battle.campaign.starting", "battle", Texts.name(battle.getDisplayName()),
				"time", TimeFormatter.formatTime(offsetSeconds));
		broadcastToUnassignedBelligerents(war, message);
	}

	private static void broadcastToUnassignedBelligerents(War war, Message message) {
		broadcastToUnassignedSide(war.getAttackers(), message);
		broadcastToUnassignedSide(war.getDefenders(), message);
	}

	private static void broadcastToUnassignedSide(
			net.tfminecraft.simplefactions.war.core.Side side,
			Message message) {
		for (String memberName : BattleSideMembers.collectEligibleMemberNames(side)) {
			Player player = Members.player(memberName);
			if (player == null || !player.isOnline()) {
				continue;
			}
			if (WarbandManager.getByMemberId(player.getUniqueId()) != null) {
				continue;
			}
			message.send(player);
		}
	}
}
