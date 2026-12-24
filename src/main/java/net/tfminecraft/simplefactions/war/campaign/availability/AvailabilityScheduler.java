package net.tfminecraft.simplefactions.war.campaign.availability;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.mercenary.contract.MercenaryEngagements;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.campaign.availability.AvailabilityTally.HourCount;
import net.tfminecraft.simplefactions.war.campaign.availability.BattleAvailability.NoBattleReason;
import net.tfminecraft.simplefactions.war.campaign.progression.BelligerentRole;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleAutoresolveService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleScheduleLookups;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleScheduleService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleSideMembers;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleWindowService;
import net.tfminecraft.simplefactions.war.campaign.ui.CampaignUiTimeFormatter;
import net.tfminecraft.simplefactions.war.campaign.vote.BattleVoteReminders;
import net.tfminecraft.simplefactions.war.core.Side;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.enums.BattleSchedulePhase;
import net.tfminecraft.simplefactions.war.history.WarHistoryEvents;
import net.tfminecraft.simplefactions.war.notice.WarNotices;
import net.tfminecraft.simplefactions.war.resolution.WarResolutionService;

/**
 * Turns marks into battles, every minute and in date order, catching up after downtime:
 * <ul>
 * <li>Day lock ({@code day_lock_hours_before} the date's window opens): the date becomes a battle
 * day when, at one start hour, enough of each side ({@link AvailabilityTally#need}) marked it.
 * After {@code max_days_without_battle} dates in a row without one, the last becomes a battle day
 * anyway (forced). At most {@value #MAX_QUEUED} battle days whose window has not opened yet wait at
 * once.</li>
 * <li>Time lock ({@code time_lock_hours_before}): a battle day gets its start hour, among the hours
 * still at least {@link #MIN_LEAD} ahead. A forced day one side never marked is autoresolved
 * instead.</li>
 * <li>From {@code vote_close_hour} (16:00) on its date, when installation picks lock, the earliest
 * battle day with its hour fixed is set on its province, once no battle is being fought. Until then
 * the war stays VOTING, so retreats, picks and intel keep their timing.</li>
 * </ul>
 * Dates whose day lock had passed before the war's locks were first processed (a new war, a migrated
 * one) are never decided, and neither is a date whose battle window closed before its lock was
 * processed (the server was down).
 */
public final class AvailabilityScheduler {
	/** Battle days that may wait to be fought at once, e.g. Thursday with its time fixed and Friday. */
	static final int MAX_QUEUED = 2;
	/** A start time fixed late must still be at least this far ahead. */
	static final Duration MIN_LEAD = Duration.ofMinutes(10);

	private AvailabilityScheduler() {
	}

	/** Wars with a campaign schedule; legacy raid wars have none. */
	public static boolean isScheduling(War war) {
		return war != null && war.isActive() && war.getBattleSchedulePhase() != BattleSchedulePhase.IDLE;
	}

	/** One pass over the war's locks. Returns whether the war changed and must be saved. */
	public static boolean process(War war, Instant now) {
		if (!isScheduling(war) || now == null) {
			return false;
		}
		BattleAvailability availability = war.getAvailability();
		LocalDate today = BattleWindowService.scheduleDate(now);
		boolean changed = false;
		if (availability.getEarliestBattleDay() == null) {
			availability.setEarliestBattleDay(today);
			changed = true;
		}
		changed |= processDayLocks(war, now);
		changed |= processTimeLocks(war, now);
		changed |= dropMissedBattleDays(war, now);
		changed |= availability.pruneBefore(today);
		changed |= sync(war);
		if (war.getBattleSchedulePhase() == BattleSchedulePhase.VOTING
				&& BattleScheduleService.applyPostBattleChoiceDeadline(war, now)) {
			changed = true;
		}
		if (war.isActive()) {
			changed |= scheduleNext(war, now);
		}
		if (changed && war.isActive()) {
			WarHistoryEvents.votesChanged(war);
		}
		return changed;
	}

	/**
	 * Walks the day locks that fell due since the last pass, in date order. The cursor follows every
	 * date's lock, also before the war's earliest battle day (those dates are not decided), so a date
	 * whose lock passed while it could not be a battle day is never decided later: when the buildup
	 * ends early, for example. The first pass only places the cursor, so the dates whose lock had
	 * already passed then (a new war, a migrated one) are not decided and do not count in the streak.
	 */
	static boolean processDayLocks(War war, Instant now) {
		BattleAvailability availability = war.getAvailability();
		LocalDate decided = availability.getLastDayLockProcessed();
		if (decided == null) {
			availability.setLastDayLockProcessed(lastDayLockPassed(now));
			return true;
		}
		LocalDate date = decided.plusDays(1);
		// A date two days back has closed its window whatever the config, so a long downtime is not walked day by day.
		LocalDate stale = BattleWindowService.scheduleDate(now).minusDays(2);
		if (date.isBefore(stale)) {
			date = stale;
		}
		LocalDate earliest = availability.getEarliestBattleDay();
		boolean changed = false;
		while (!AvailabilityCalendar.dayLockAt(date).isAfter(now)) {
			if ((earliest == null || !date.isBefore(earliest)) && now.isBefore(AvailabilityCalendar.windowClosesAt(date))) {
				decide(war, date, now);
			}
			availability.setLastDayLockProcessed(date);
			date = date.plusDays(1);
			changed = true;
		}
		return changed;
	}

	/** The latest date whose day lock is not after {@code now}. */
	public static LocalDate lastDayLockPassed(Instant now) {
		LocalDate date = BattleWindowService.scheduleDate(now).plusDays(Math.max(0, Cache.warAvailabilityDayLockHours) / 24 + 2);
		while (AvailabilityCalendar.dayLockAt(date).isAfter(now)) {
			date = date.minusDays(1);
		}
		return date;
	}

	private static void decide(War war, LocalDate date, Instant now) {
		BattleAvailability availability = war.getAvailability();
		if (availability.battleDay(date) != null) {
			// Staff locked it already.
			availability.setNoBattleStreak(0);
			return;
		}
		if (waitingBattleDays(war, now) >= MAX_QUEUED) {
			// Battle days are waiting: battles are coming, so this is no day without one.
			availability.setNoBattleStreak(0);
			availability.setNoBattleReason(date, NoBattleReason.QUEUE_FULL);
			return;
		}
		List<HourCount> counts = AvailabilityTally.count(war, date);
		if (AvailabilityTally.meetsNeed(counts, AvailabilityTally.need(war, BelligerentRole.ATTACKER),
				AvailabilityTally.need(war, BelligerentRole.DEFENDER))) {
			lock(war, date, false, now);
			return;
		}
		int streak = availability.getNoBattleStreak() + 1;
		if (Cache.warAvailabilityMaxDaysWithoutBattle > 0 && streak >= Cache.warAvailabilityMaxDaysWithoutBattle) {
			lock(war, date, true, now);
			return;
		}
		availability.setNoBattleStreak(streak);
	}

	/**
	 * Battle days that count toward {@link #MAX_QUEUED}: those whose battle window has not opened yet.
	 * A day whose window is open, or whose battle is being fought, is under way, so the next days can
	 * still become battle days (Thursday, Friday and Saturday in a row).
	 */
	static int waitingBattleDays(War war, Instant now) {
		Battle battle = BattleManager.getByWarId(war.getId());
		LocalDate fighting = battle != null && battle.hasStarted() ? war.getBattleDay() : null;
		int waiting = 0;
		for (LockedBattleDay day : war.getAvailability().battleDays()) {
			if (!day.date().equals(fighting)
					&& now.isBefore(BattleWindowService.atScheduleHour(day.date(), Cache.warBattleWindowStartHour))) {
				waiting++;
			}
		}
		return waiting;
	}

	/** Makes the date a battle day and tells everyone. Players are asked for their times only while they can still change. */
	static void lock(War war, LocalDate date, boolean forced, Instant now) {
		BattleAvailability availability = war.getAvailability();
		availability.putBattleDay(LockedBattleDay.open(date, forced));
		availability.setNoBattleStreak(0);
		availability.setNoBattleReason(date, null);
		Instant timeLock = AvailabilityCalendar.timeLockAt(date);
		WarHistoryEvents.battleDayLocked(war, date, timeLock, forced);
		boolean timeOpen = timeLock.isAfter(now);
		tellEveryone(war, Reply.of(timeOpen ? "war.days.locked-time-open" : "war.days.locked",
				"date", Texts.name(AvailabilityCalendar.label(date)), "war", Texts.name(war.getName()),
				"time", Texts.name(CampaignUiTimeFormatter.formatDateTime(timeLock))));
		if (timeOpen) {
			BattleVoteReminders.battleDayLocked(war, date, now);
		}
	}

	static boolean processTimeLocks(War war, Instant now) {
		BattleAvailability availability = war.getAvailability();
		boolean changed = false;
		for (LockedBattleDay day : new ArrayList<>(availability.battleDays())) {
			if (day.hour() != null || AvailabilityCalendar.timeLockAt(day.date()).isAfter(now)) {
				continue;
			}
			List<HourCount> counts = AvailabilityTally.count(war, day.date());
			if (counts.isEmpty()) {
				// A battle window with no start hour (window_start_hour = window_end_hour) has no time to fix.
				continue;
			}
			// Processed late (after downtime), only start times still ahead can be picked.
			Instant earliestStart = now.plus(MIN_LEAD);
			List<HourCount> ahead = counts.stream()
					.filter(count -> !BattleWindowService.atScheduleHour(day.date(), count.hour()).isBefore(earliestStart))
					.toList();
			if (ahead.isEmpty()) {
				// Too late for any start time: no battle that day, and the streak goes on as it was.
				availability.removeBattleDay(day.date());
				availability.setNoBattleReason(day.date(), NoBattleReason.TOO_LATE);
				tellEveryone(war, Reply.of("war.days.too-late", "war", Texts.name(war.getName()),
						"date", Texts.name(AvailabilityCalendar.label(day.date()))));
				changed = true;
				continue;
			}
			boolean resolve = day.forced() && AvailabilityTally.oneSideAbsent(counts);
			int hour = day.forced() ? AvailabilityTally.pickForcedHour(ahead) : AvailabilityTally.pickHour(ahead);
			availability.putBattleDay(day.withHour(hour, resolve));
			tellEveryone(war, Reply.of(resolve ? "war.days.autoresolved" : "war.days.time-set",
					"war", Texts.name(war.getName()),
					"date", Texts.name(AvailabilityCalendar.label(day.date())),
					"time", Texts.name(CampaignUiTimeFormatter.formatUtcHour(day.date(), hour))));
			changed = true;
		}
		return changed;
	}

	/** Battle days whose window closed unfought, except the one a battle is set for, which the launcher owns. */
	static boolean dropMissedBattleDays(War war, Instant now) {
		BattleAvailability availability = war.getAvailability();
		boolean placed = war.getBattleSchedulePhase() == BattleSchedulePhase.SCHEDULED
				|| war.getBattleSchedulePhase() == BattleSchedulePhase.AUTORESOLVE_PENDING;
		boolean changed = false;
		for (LockedBattleDay day : new ArrayList<>(availability.battleDays())) {
			boolean owned = placed && day.date().equals(war.getBattleDay());
			if (!owned && !now.isBefore(AvailabilityCalendar.windowClosesAt(day.date()))) {
				availability.removeBattleDay(day.date());
				changed = true;
			}
		}
		return changed;
	}

	/**
	 * Keeps the war's battle day on the earliest locked one, and its phase on BUILDUP (frozen, no
	 * battle day yet) or VOTING. A war with a battle set leaves both to that battle.
	 */
	public static boolean sync(War war) {
		BattleSchedulePhase phase = war.getBattleSchedulePhase();
		if (phase == BattleSchedulePhase.SCHEDULED || phase == BattleSchedulePhase.AUTORESOLVE_PENDING) {
			return false;
		}
		LockedBattleDay head = war.getAvailability().head();
		LocalDate day = head == null ? null : head.date();
		boolean changed = false;
		if (!Objects.equals(day, war.getBattleDay())) {
			boolean hadDay = war.getBattleDay() != null;
			war.setBattleDay(day);
			if (hadDay) {
				BattleScheduleService.clearForNewBattleDay(war);
			}
			changed = true;
		}
		BattleSchedulePhase wanted = day == null && war.isBuildupFrozen()
				? BattleSchedulePhase.BUILDUP
				: BattleSchedulePhase.VOTING;
		if (phase != wanted) {
			war.setBattleSchedulePhase(wanted);
			changed = true;
		}
		return changed;
	}

	/**
	 * Sets the earliest battle day on its province once its hour is fixed, its picks have locked
	 * ({@code vote_close_hour} on that day, or later when processed late) and nothing is being fought.
	 */
	static boolean scheduleNext(War war, Instant now) {
		LockedBattleDay head = war.getAvailability().head();
		if (war.getBattleSchedulePhase() != BattleSchedulePhase.VOTING || head == null || head.hour() == null
				|| now.isBefore(BattleWindowService.atScheduleHour(head.date(), Cache.warVoteCloseHour))) {
			return false;
		}
		Battle battle = BattleManager.getByWarId(war.getId());
		if (battle != null && battle.hasStarted()) {
			return false;
		}
		Integer provinceId = BattleScheduleService.resolveScheduledProvinceId(war);
		if (provinceId == null) {
			if (!BattleScheduleService.hasNoNextBattle(war)) {
				// The post-battle choice is still open; its deadline settles it.
				return false;
			}
			WarResolutionService.endWhitePeace(war);
			return true;
		}
		if (head.autoresolve()) {
			return BattleAutoresolveService.resolve(war);
		}
		return BattleScheduleService.scheduleBattleAtProvince(war, provinceId,
				BattleWindowService.atScheduleHour(head.date(), head.hour()));
	}

	/** Staff: makes a date a battle day now. Null when done, otherwise why not. */
	public static Reply lockDay(War war, LocalDate date, Instant now) {
		if (date.isBefore(BattleWindowService.scheduleDate(now))) {
			return Reply.of("war.admin.schedule.day-past");
		}
		if (war.getAvailability().battleDay(date) != null) {
			return Reply.of("war.admin.schedule.day-already");
		}
		if (!now.isBefore(AvailabilityCalendar.windowClosesAt(date))) {
			return Reply.of("war.admin.schedule.day-closed");
		}
		lock(war, date, false, now);
		sync(war);
		WarHistoryEvents.votesChanged(war);
		return null;
	}

	/** Staff: takes a battle day back. A day already decided stays "no battle"; a later one is decided at its day lock. */
	public static Reply unlockDay(War war, LocalDate date) {
		if (war.getAvailability().battleDay(date) == null) {
			return Reply.of("war.admin.schedule.day-not-battle");
		}
		if (date.equals(war.getBattleDay())) {
			Reply busy = busy(war);
			if (busy != null) {
				return busy;
			}
			reopen(war);
		}
		war.getAvailability().removeBattleDay(date);
		sync(war);
		WarHistoryEvents.votesChanged(war);
		return null;
	}

	/**
	 * Staff: fixes a battle day's start hour (already normalised). When it is the next battle day, a
	 * battle already set goes back to waiting and is set again at once when its picks have locked.
	 */
	public static Reply setHour(War war, LocalDate date, int hour, Instant now) {
		LockedBattleDay day = war.getAvailability().battleDay(date);
		if (day == null) {
			return Reply.of("war.admin.schedule.day-not-battle");
		}
		if (!BattleWindowService.atScheduleHour(date, hour).isAfter(now)) {
			return Reply.of("war.admin.schedule.time-passed");
		}
		boolean next = date.equals(war.getBattleDay());
		Reply busy = next ? busy(war) : null;
		if (busy != null) {
			return busy;
		}
		war.getAvailability().putBattleDay(day.withHour(hour, false));
		if (next) {
			reopen(war);
			scheduleNext(war, now);
		}
		WarHistoryEvents.votesChanged(war);
		return null;
	}

	/** Staff: drops the next battle day. Returns false when there is none. */
	public static boolean skip(War war) {
		LockedBattleDay head = war.getAvailability().head();
		if (head == null) {
			return false;
		}
		reopen(war);
		war.getAvailability().removeBattleDay(head.date());
		sync(war);
		WarHistoryEvents.postponed(war);
		WarHistoryEvents.votesChanged(war);
		return true;
	}

	/** Why the war's current battle day cannot be changed now; null when it can. */
	private static Reply busy(War war) {
		Battle battle = BattleManager.getByWarId(war.getId());
		if (battle != null && battle.hasStarted()) {
			return Reply.of("war.admin.schedule.day-fighting");
		}
		return war.getBattleSchedulePhase() == BattleSchedulePhase.AUTORESOLVE_PENDING
				? Reply.of("war.admin.schedule.day-autoresolving") : null;
	}

	/** A battle set on its province goes back to waiting for its day; the prepared battle is kept for reuse. */
	private static void reopen(War war) {
		BattleSchedulePhase phase = war.getBattleSchedulePhase();
		if (phase == BattleSchedulePhase.SCHEDULED || phase == BattleSchedulePhase.AUTORESOLVE_PENDING) {
			BattleScheduleService.releaseScheduledBattle(war);
		}
	}

	/** Dev: marks the hour on the date for every member of the given sides, under test accounts. Returns marks added. */
	public static int castMarks(War war, LocalDate date, int hour, BelligerentRole... sides) {
		int added = 0;
		for (BelligerentRole role : sides) {
			Side side = role == BelligerentRole.ATTACKER ? war.getAttackers() : war.getDefenders();
			for (String member : BattleSideMembers.collectEligibleMemberNames(side)) {
				UUID account = BattleScheduleLookups.spoofMemberUuid(member);
				Set<Integer> hours = new TreeSet<>(war.getAvailability().marksOn(account, date));
				if (hours.add(hour)) {
					war.getAvailability().setMarks(account, date, hours);
					added++;
				}
			}
		}
		WarHistoryEvents.votesChanged(war);
		return added;
	}

	/** Staff summary: the battle days, then each visible date with its state and marks per hour. */
	public static List<Reply> describe(War war, Instant now) {
		BattleAvailability availability = war.getAvailability();
		List<Reply> lines = new ArrayList<>();
		lines.add(Reply.of("war.admin.schedule.marks", "id", war.getId(),
				"attackers", AvailabilityTally.need(war, BelligerentRole.ATTACKER),
				"defenders", AvailabilityTally.need(war, BelligerentRole.DEFENDER),
				"streak", availability.getNoBattleStreak()));
		for (LockedBattleDay day : availability.battleDays()) {
			lines.add(Reply.of("war.admin.schedule.marks-battle-day", "day", day.date(), "details",
					(day.hour() == null ? Texts.word("war.admin.schedule.marks-time-open")
							: BattleWindowService.formatHourLabel(day.hour()))
							+ (day.forced() ? Texts.word("war.admin.schedule.marks-forced") : "")
							+ (day.autoresolve() ? Texts.word("war.admin.schedule.marks-autoresolved") : "")));
		}
		for (LocalDate date : AvailabilityCalendar.visibleDates(war, now)) {
			StringBuilder marks = new StringBuilder();
			for (HourCount count : AvailabilityTally.count(war, date)) {
				marks.append(" ").append(BattleWindowService.formatHourLabel(count.hour()).replace(" CET", ""))
						.append(" ").append(count.attackers()).append("/").append(count.defenders());
			}
			lines.add(Reply.of("war.admin.schedule.marks-date", "day", date,
					"state", AvailabilityCalendar.state(war, date).toJson(), "marks", marks));
		}
		Instant next = AvailabilityCalendar.nextLockAt(war, now);
		lines.add(Reply.of("war.admin.schedule.marks-next-lock",
				"time", next == null ? "-" : Texts.name(CampaignUiTimeFormatter.formatDateTime(next))));
		return lines;
	}

	/** A line for every member of both sides and every mercenary they hired, now or at their next login. */
	static void tellEveryone(War war, Reply news) {
		Set<String> members = new LinkedHashSet<>();
		for (Side side : new Side[] {war.getAttackers(), war.getDefenders()}) {
			members.addAll(BattleSideMembers.collectEligibleMemberNames(side));
			for (MercenaryEngagements.Engagement engagement : MercenaryEngagements.on(war, side)) {
				members.addAll(engagement.company().getEnlisted());
			}
		}
		for (String member : members) {
			WarNotices.send(member, news);
		}
	}
}
