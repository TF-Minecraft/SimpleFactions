package net.tfminecraft.simplefactions.war.campaign.admin;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import net.kyori.adventure.text.Component;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleScheduleService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleScheduleTickService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleWindowService;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignDurationParser;
import net.tfminecraft.tlibs.utils.TimeFormatter;

public final class CampaignTimeCommandService {
	private static final DateTimeFormatter SCHEDULE_FORMAT =
			DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
	private static final Reply INVALID_DURATION = Reply.of("war.admin.time.bad-add");
	private static final Reply INVALID_REMOVE_DURATION = Reply.of("war.admin.time.bad-remove");

	private CampaignTimeCommandService() {}

	public static List<Reply> statusLines() {
		Instant scheduleNow = CampaignClock.now();
		List<Reply> lines = new ArrayList<>();
		lines.add(Reply.of("war.admin.time.offset", "offset", formatOffset(CampaignClock.getOffset())));
		lines.add(Reply.of("war.admin.time.paris",
				"time", scheduleNow.atZone(BattleWindowService.SCHEDULE_ZONE).format(SCHEDULE_FORMAT)));
		lines.add(Reply.of("war.admin.time.hour", "hour", BattleScheduleService.battleDayHour(scheduleNow)));
		lines.add(Reply.of("war.admin.time.real",
				"time", Instant.now().atZone(ZoneOffset.UTC).format(SCHEDULE_FORMAT)));
		lines.add(Reply.of("war.admin.time.spoofed", "spoofed", CampaignClock.isSpoofed() ? "yes" : "no"));
		lines.add(Reply.of("war.admin.time.wars", "count", WarManager.getActive().size()));
		return lines;
	}

	public static CampaignTimeResult add(String... durationTokens) {
		Duration duration;
		try {
			duration = CampaignDurationParser.parse(durationTokens);
			CampaignClock.add(duration);
		} catch (IllegalArgumentException ex) {
			return CampaignTimeResult.error(INVALID_DURATION);
		}
		int ticked = applyClockChange();
		String paris = CampaignClock.now().atZone(BattleWindowService.SCHEDULE_ZONE).format(SCHEDULE_FORMAT);
		return CampaignTimeResult.ok(Reply.of("war.admin.time.added", "duration", formatOffset(duration), "time", paris,
				"updated", updated(ticked)));
	}

	/**
	 * Moves the campaign clock back. Anything that already fired while the clock was ahead
	 * (closed votes, started battles, raids) stays as it is. Going behind real time is allowed.
	 */
	public static CampaignTimeResult remove(String... durationTokens) {
		Duration duration;
		try {
			duration = CampaignDurationParser.parse(durationTokens);
			CampaignClock.add(duration.negated());
		} catch (IllegalArgumentException ex) {
			return CampaignTimeResult.error(INVALID_REMOVE_DURATION);
		}
		int ticked = applyClockChange();
		String paris = CampaignClock.now().atZone(BattleWindowService.SCHEDULE_ZONE).format(SCHEDULE_FORMAT);
		return CampaignTimeResult.ok(Reply.of(CampaignClock.getOffset().isNegative()
						? "war.admin.time.removed-behind" : "war.admin.time.removed",
				"duration", formatOffset(duration).substring(1),
				"offset", formatOffset(CampaignClock.getOffset()),
				"time", paris,
				"updated", updated(ticked)));
	}

	public static CampaignTimeResult reset() {
		CampaignClock.reset();
		applyClockChange();
		return CampaignTimeResult.ok(Reply.of("war.admin.time.reset"));
	}

	/**
	 * Jumps campaign schedule to the start of {@code war.getBattleDay()}: 00:00 Paris, or the
	 * window end hour on that morning when battles run past midnight.
	 */
	public static CampaignTimeResult skipToBattleDay(War war) {
		if (war == null) {
			return CampaignTimeResult.error(Reply.of("war.admin.time.no-war"));
		}
		if (war.getBattleDay() == null) {
			return CampaignTimeResult.error(Reply.of("war.admin.time.no-battle-day"));
		}
		Instant target = BattleWindowService.campaignDayStart(war.getBattleDay());
		Duration delta = Duration.between(Instant.now(), target);
		CampaignClock.reset();
		CampaignClock.add(delta);
		int ticked = applyClockChange();

		if (!BattleScheduleService.battleDayDate(CampaignClock.now()).equals(war.getBattleDay())) {
			return CampaignTimeResult.error(Reply.of("war.admin.time.not-aligned"));
		}

		String paris = CampaignClock.now().atZone(BattleWindowService.SCHEDULE_ZONE).format(SCHEDULE_FORMAT);
		return CampaignTimeResult.ok(Reply.of("war.admin.time.skipped", "day", war.getBattleDay(), "id", war.getId(),
				"time", paris, "updated", updated(ticked)));
	}

	private static Component updated(int wars) {
		return wars > 0 ? Texts.part("war.admin.time.updated", "count", wars) : Component.empty();
	}

	private static int applyClockChange() {
		BattleScheduleTickService.onClockOffsetChanged();
		return BattleScheduleTickService.tick(CampaignClock.now());
	}

	private static String formatOffset(Duration duration) {
		if (duration == null || duration.isZero()) {
			return "real time";
		}
		long seconds = duration.getSeconds();
		long magnitude = Math.abs(seconds);
		long days = magnitude / 86_400;
		int remainder = (int) (magnitude % 86_400);
		String formatted = days > 0 ? days + "d" : "";
		if (remainder > 0 || days == 0) {
			formatted += (days > 0 ? " " : "") + TimeFormatter.formatTime(remainder);
		}
		return seconds < 0 ? "-" + formatted : "+" + formatted;
	}
}
