package net.tfminecraft.simplefactions.war.campaign.ui;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattlePlacementValidator;
import net.tfminecraft.simplefactions.war.campaign.availability.AvailabilityCalendar;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.enums.BattleSchedulePhase;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleScheduleService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleWindowService;
import net.tfminecraft.tlibs.utils.TimeFormatter;

public final class CampaignScheduleCountdown {
	private CampaignScheduleCountdown() {}

	public static Optional<String> formatNextMilestone(War war, Instant now) {
		if (war == null || now == null) {
			return Optional.empty();
		}
		Battle battle = BattleManager.getByWarId(war.getId());
		if (battle != null && battle.hasStarted()) {
			return Optional.empty();
		}

		BattleSchedulePhase phase = war.getBattleSchedulePhase();
		if (phase == BattleSchedulePhase.SCHEDULED) {
			Instant scheduledAt = war.getScheduledBattleAt();
			if (scheduledAt != null) {
				if (!now.isBefore(scheduledAt) && (battle == null || !battle.hasStarted())) {
					if (battle != null) {
						Reply startError = BattlePlacementValidator.validateForStart(battle);
						if (startError != null) {
							return Optional.of("Cannot start: " + startError.plain());
						}
					}
				}
				return formatCountdown("Starts in %s", scheduledAt, now);
			}
			return Optional.empty();
		}

		if (phase != BattleSchedulePhase.VOTING && phase != BattleSchedulePhase.BUILDUP) {
			return Optional.empty();
		}

		LocalDate battleDay = war.getBattleDay();
		if (battleDay != null && !BattleScheduleService.isOnBattleDay(war, now)) {
			return formatCountdown("Battle day in %s", BattleWindowService.campaignDayStart(battleDay), now);
		}
		if (battleDay != null && BattleScheduleService.isBeforeVoteClose(war, now)) {
			return formatCountdown("Picks lock in %s", BattleWindowService.atScheduleHour(battleDay, Cache.warVoteCloseHour), now);
		}
		Instant nextLock = AvailabilityCalendar.nextLockAt(war, now);
		return nextLock == null ? Optional.empty() : formatCountdown("Next decision in %s", nextLock, now);
	}

	private static Optional<String> formatCountdown(String label, Instant target, Instant now) {
		long seconds = Math.max(0L, target.getEpochSecond() - now.getEpochSecond());
		if (seconds == 0L) {
			return Optional.of("Starting now");
		}
		long days = seconds / 86_400;
		int remainder = (int) (seconds % 86_400);
		String formatted = days > 0 ? days + "d" : "";
		if (remainder > 0 || days == 0) {
			formatted += (days > 0 ? " " : "") + TimeFormatter.formatTime(remainder);
		}
		return Optional.of(String.format(label, formatted));
	}
}
