package net.tfminecraft.simplefactions.war.campaign.admin;



import java.time.Instant;

import java.time.LocalDate;

import java.time.format.DateTimeParseException;

import java.util.List;



import net.kyori.adventure.text.Component;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.war.history.WarHistoryEvents;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.war.core.War;

import net.tfminecraft.simplefactions.war.battle.campaign.BattleNamingService;
import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleLaunchService;

import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleOutcomeService;

import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleRosterService;

import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleLaunchService;
import net.tfminecraft.simplefactions.war.core.WarDevMode;

import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;

import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleStaffService;

import net.tfminecraft.simplefactions.war.battle.persistence.BattlePersistenceService;

import net.tfminecraft.simplefactions.war.battle.template.BattleTemplate;

import net.tfminecraft.simplefactions.war.battle.warband.Warband;

import net.tfminecraft.simplefactions.war.battle.warband.WarbandManager;

import net.tfminecraft.simplefactions.war.enums.WarEndReason;

import net.tfminecraft.simplefactions.war.campaign.progression.BelligerentRole;
import net.tfminecraft.simplefactions.war.campaign.progression.CampaignChoiceService;
import net.tfminecraft.simplefactions.war.campaign.progression.postbattle.CampaignPostBattleChoiceService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleScheduleService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleWindowService;
import net.tfminecraft.simplefactions.war.campaign.availability.AvailabilityCalendar;
import net.tfminecraft.simplefactions.war.campaign.availability.AvailabilityScheduler;
import net.tfminecraft.simplefactions.war.campaign.availability.LockedBattleDay;

public final class WarScheduleAdminService {

	private WarScheduleAdminService() {}



	public static List<Reply> devModeReminderLines() {

		if (WarDevMode.isEnabled()) {

			return List.of();

		}

		return List.of(

				Reply.of("war.admin.devmode.reminder"));

	}




	/** The war's battle days and, per date shown, its state and marks per hour. */
	public static WarScheduleAdminResult availability(War war, Instant now) {
		WarScheduleAdminResult invalid = requireScheduling(war);
		if (invalid != null) {
			return invalid;
		}
		List<Reply> lines = AvailabilityScheduler.describe(war, now);
		return new WarScheduleAdminResult(true, lines.getFirst(), lines.subList(1, lines.size()));
	}

	/** Drops the next battle day; the war waits for the next one the marks give. */
	public static WarScheduleAdminResult skipDay(War war) {
		WarScheduleAdminResult invalid = requireScheduling(war);
		if (invalid != null) {
			return invalid;
		}
		LockedBattleDay next = war.getAvailability().head();
		if (next == null) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.nothing-to-skip"));
		}
		Battle battle = BattleManager.getByWarId(war.getId());
		if (battle != null && battle.hasStarted()) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.skip-running"));
		}
		AvailabilityScheduler.skip(war);
		return WarScheduleAdminResult.ok(Reply.of("war.admin.schedule.skipped", "day", next.date(),
				"next", war.getBattleDay() == null ? "none yet" : war.getBattleDay()));
	}

	/** Makes a date (yyyy-MM-dd) a battle day now, whatever the marks say. */
	public static WarScheduleAdminResult lockDay(War war, String dayArg, Instant now) {
		WarScheduleAdminResult invalid = requireScheduling(war);
		if (invalid != null) {
			return invalid;
		}
		LocalDate day = parseDay(dayArg);
		if (day == null) {
			return WarScheduleAdminResult.error(DAY_FORMAT);
		}
		Reply refusal = AvailabilityScheduler.lockDay(war, day, now);
		return refusal != null ? WarScheduleAdminResult.error(refusal)
				: WarScheduleAdminResult.ok(Reply.of("war.admin.schedule.locked", "day", day,
						"time", AvailabilityCalendar.timeLockAt(day)));
	}

	/**
	 * Moves the first date a war in its buildup can be fought on, earlier or later. Players can mark
	 * dates from it on; the date's day lock must still be ahead, and no battle day may come before it.
	 */
	public static WarScheduleAdminResult setEarliestDay(War war, String dayArg, Instant now) {
		WarScheduleAdminResult invalid = requireScheduling(war);
		if (invalid != null) {
			return invalid;
		}
		if (!war.isBuildupFrozen()) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.not-in-buildup", "id", war.getId()));
		}
		LocalDate day = parseDay(dayArg);
		if (day == null) {
			return WarScheduleAdminResult.error(DAY_FORMAT);
		}
		if (!now.isBefore(AvailabilityCalendar.dayLockAt(day))) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.vote-closed"));
		}
		for (LockedBattleDay locked : war.getAvailability().battleDays()) {
			if (locked.date().isBefore(day)) {
				return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.earlier-day-locked",
						"day", locked.date(), "id", war.getId()));
			}
		}
		war.getAvailability().setEarliestBattleDay(day);
		WarHistoryEvents.votesChanged(war);
		return WarScheduleAdminResult.ok(Reply.of("war.admin.schedule.earliest-set", "id", war.getId(), "day", day));
	}

	/** Takes a battle day (yyyy-MM-dd) back. */
	public static WarScheduleAdminResult unlockDay(War war, String dayArg) {
		WarScheduleAdminResult invalid = requireScheduling(war);
		if (invalid != null) {
			return invalid;
		}
		LocalDate day = parseDay(dayArg);
		if (day == null) {
			return WarScheduleAdminResult.error(DAY_FORMAT);
		}
		Reply refusal = AvailabilityScheduler.unlockDay(war, day);
		return refusal != null ? WarScheduleAdminResult.error(refusal)
				: WarScheduleAdminResult.ok(Reply.of("war.admin.schedule.unlocked", "day", day));
	}

	/**
	 * Sets a battle day's start time (0 and 1 mean after midnight); the next battle day when no date
	 * is given. The next battle day is set on its province once its picks have locked
	 * ({@code vote_close_hour} that day): at once when that time has come.
	 */
	public static WarScheduleAdminResult setHour(War war, int hour, String dayArg, Instant now) {
		WarScheduleAdminResult invalid = requireScheduling(war);
		if (invalid != null) {
			return invalid;
		}
		Integer normalized = BattleWindowService.normalizeInputHour(hour);
		if (normalized == null) {
			return WarScheduleAdminResult.error(
					Reply.of("war.admin.schedule.bad-start-hour", "hours", BattleWindowService.describeValidHours()));
		}
		LocalDate day = dayArg == null ? war.getBattleDay() : parseDay(dayArg);
		if (day == null) {
			return WarScheduleAdminResult.error(dayArg == null
					? Reply.of("war.admin.schedule.no-day-for-hour") : DAY_FORMAT);
		}
		Reply refusal = AvailabilityScheduler.setHour(war, day, normalized, now);
		if (refusal != null) {
			return WarScheduleAdminResult.error(refusal);
		}
		String label = BattleWindowService.formatHourLabel(normalized);
		return WarScheduleAdminResult.ok(war.getScheduledBattleAt() != null && day.equals(war.getBattleDay())
				? Reply.of("war.admin.schedule.hour-set-province", "day", day, "hour", label,
						"province", war.getScheduledBattleProvinceId())
				: Reply.of("war.admin.schedule.hour-set", "day", day, "hour", label,
						"close", BattleWindowService.formatHourLabel(Cache.warVoteCloseHour)));
	}

	/** Dev: marks an hour of a date for every member of the given sides, under test accounts. */
	public static WarScheduleAdminResult castVote(War war, String dayArg, int hour, String sideArg) {
		WarScheduleAdminResult invalid = requireScheduling(war);
		if (invalid != null) {
			return invalid;
		}
		LocalDate day = parseDay(dayArg);
		if (day == null) {
			return WarScheduleAdminResult.error(DAY_FORMAT);
		}
		Integer normalized = BattleWindowService.normalizeInputHour(hour);
		if (normalized == null) {
			return WarScheduleAdminResult.error(
					Reply.of("war.admin.schedule.bad-vote-hour", "hours", BattleWindowService.describeValidHours()));
		}
		BelligerentRole[] sides = parseSideArg(sideArg);
		if (sides.length == 0) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.bad-side"));
		}
		int added = AvailabilityScheduler.castMarks(war, day, normalized, sides);
		return WarScheduleAdminResult.ok(Reply.of("war.admin.schedule.marked", "day", day,
				"hour", BattleWindowService.formatHourLabel(normalized), "count", added));
	}

	private static final Reply DAY_FORMAT = Reply.of("war.admin.schedule.bad-day");

	private static LocalDate parseDay(String dayArg) {
		try {
			return LocalDate.parse(dayArg == null ? "" : dayArg.trim());
		} catch (DateTimeParseException e) {
			return null;
		}
	}

	private static WarScheduleAdminResult requireScheduling(War war) {
		WarScheduleAdminResult invalid = requireActiveWar(war);
		if (invalid == null && !AvailabilityScheduler.isScheduling(war)) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.no-schedule"));
		}
		return invalid;
	}

	public static WarScheduleAdminResult setScheduled(War war, String isoInstant) {

		if (war == null) {

			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.not-found"));

		}

		if (!war.isActive()) {

			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.not-active"));

		}

		if (isoInstant == null || isoInstant.isBlank()) {

			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.bad-instant"));

		}



		Instant scheduledAt;

		try {

			scheduledAt = Instant.parse(isoInstant.trim());

		} catch (DateTimeParseException e) {

			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.unreadable-instant", "instant", isoInstant));

		}



		if (!BattleScheduleService.applyScheduledInstant(war, scheduledAt)) {

			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.not-scheduled"));

		}



		return WarScheduleAdminResult.ok(

				Reply.of("war.admin.schedule.scheduled", "time", war.getScheduledBattleAt(),
						"province", war.getScheduledBattleProvinceId()));

	}



	public static WarScheduleAdminResult battleCreate(War war) {

		if (war == null) {

			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.not-found"));

		}

		if (!war.isActive()) {

			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.not-active"));

		}

		Battle existing = BattleManager.getByWarId(war.getId());

		if (existing != null) {

			CampaignBattleRosterService.ensureEnrolledForced(war, existing);

			seedCampaignSidePhantomsIfEnabled(war, existing);

			return WarScheduleAdminResult.ok(

					Reply.of("war.admin.schedule.battle-exists", "battle", existing.getId(),
							"province", String.valueOf(war.getScheduledBattleProvinceId())));

		}

		return createFreshCampaignBattle(war, null);

	}



	public static WarScheduleAdminResult battleDelete(War war) {

		if (war == null) {

			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.not-found"));

		}

		if (!war.isActive()) {

			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.not-active"));

		}

		Battle battle = BattleManager.getByWarId(war.getId());

		if (battle == null) {

			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.no-battle"));

		}

		if (battle.hasStarted()) {

			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.reset-running"));

		}

		Integer replacementProvince = BattleScheduleService.resolveScheduledProvinceId(war);
		if (replacementProvince == null) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.no-province"));
		}
		try {
			var type = net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleTypeResolver.resolve(war, replacementProvince);
			Battle replacement = net.tfminecraft.simplefactions.war.battle.engine.core.BattleFactory.createBlank(type, battle.getId());
			net.tfminecraft.simplefactions.war.battle.engine.core.BattleFactory.applyCampaignDefault(replacement);
		} catch (IllegalArgumentException | IllegalStateException error) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.reset-failed", "reason", String.valueOf(error.getMessage())));
		}

		String removedBattleId = battle.getId();

		BattlePersistenceService.deleteCampaignBattle(battle);

		BattleManager.clearEditorSessions(battle);

		return createFreshCampaignBattle(war, removedBattleId);

	}



	public static WarScheduleAdminResult battleStart(War war) {

		if (war == null) {

			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.not-found"));

		}

		if (!war.isActive()) {

			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.not-active"));

		}

		Battle battle = BattleManager.getByWarId(war.getId());
		if (battle == null) {
			battle = CampaignBattleLaunchService.prepareScheduledBattle(war);
		}
		String startError = CampaignBattleLaunchService.startPreparedBattle(war, battle);
		if (startError != null) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.battle-refused", "reason", startError));
		}
		return WarScheduleAdminResult.ok(Reply.of("war.admin.schedule.battle-started", "battle", Texts.name(battle.getDisplayName())));
	}

	/** Restart, abort, end or hold this war's campaign battle; see {@link BattleStaffService}. */
	public static WarScheduleAdminResult battleStaff(War war, String action, String arg, String by) {
		Battle battle = war == null ? null : BattleManager.getByWarId(war.getId());
		if (battle == null) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.no-battle"));
		}
		BattleStaffService.Result result = switch (action) {
			case "battlerestart" -> BattleStaffService.restart(battle, by);
			case "battleabort" -> BattleStaffService.abort(battle, by);
			case "battleend" -> BattleStaffService.end(battle,
					arg == null || arg.equalsIgnoreCase("nowinner") ? null : arg, by);
			default -> "on".equalsIgnoreCase(arg) || "off".equalsIgnoreCase(arg)
					? BattleStaffService.hold(battle, "on".equalsIgnoreCase(arg), by) : null;
		};
		if (result == null) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.usage-battlehold"));
		}
		return result.ok()
				? WarScheduleAdminResult.ok(
						Reply.of("war.admin.schedule.battle-done", "result", Texts.name(result.message())))
				: WarScheduleAdminResult.error(
						Reply.of("war.admin.schedule.battle-refused", "reason", Texts.name(result.message())));
	}

	public static WarScheduleAdminResult winBattle(War war, BelligerentRole winner) {
		WarScheduleAdminResult validation = requireActiveWar(war);
		if (validation != null) {
			return validation;
		}
		if (winner == null) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.bad-winner"));
		}
		if (BattleScheduleService.needsPostBattleChoice(war) && !war.isPostBattleChoiceResolved()) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.choice-pending"));
		}
		Integer provinceId = BattleScheduleService.resolveBattleProvinceId(war);
		if (provinceId == null) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.no-battle-province"));
		}
		CampaignBattleOutcomeService.CampaignBattleApplyResult result =
				CampaignBattleOutcomeService.applyCampaignBattleOutcome(war, winner, provinceId);
		CampaignBattleOutcomeService.finalizeCampaignBattleAfterOutcome(war);
		if (result.autoEndReason().isPresent()) {
			return WarScheduleAdminResult.ok(Reply.of("war.admin.schedule.won-war",
					"side", winner.name().toLowerCase(), "province", provinceId,
					"ending", formatWarEndSummary(result.autoEndReason().get())));
		}
		return WarScheduleAdminResult.ok(Reply.of(result.postBattleChoicePending()
						? "war.admin.schedule.won-choice" : "war.admin.schedule.won",
				"side", winner.name().toLowerCase(), "province", provinceId));
	}

	public static WarScheduleAdminResult battleChoice(War war, String choice) {
		WarScheduleAdminResult validation = requireActiveWar(war);
		if (validation != null) {
			return validation;
		}
		if (choice == null || choice.isBlank()) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.usage-choice"));
		}
		boolean applied = switch (choice.toLowerCase()) {
			case "push" -> CampaignChoiceService.applyPush(war);
			case "hold" -> CampaignChoiceService.applyHold(war);
			case "attack" -> CampaignChoiceService.applyLoserAttack(war);
			case "accept", "peace", "acceptpeace", "accept-peace" -> CampaignChoiceService.applyLoserAcceptPeace(war);
			default -> false;
		};
		if (!applied && choice.equalsIgnoreCase("attack") && CampaignPostBattleChoiceService.needsLoserResponse(war)) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.cannot-attack"));
		}
		if (!applied) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.no-choice"));
		}
		if (WarManager.getById(war.getId()) == null) {
			return WarScheduleAdminResult.ok(
					Reply.of("war.admin.schedule.choice-war-over", "ending", formatWarEndSummary(war.getEndReason())));
		}
		return appliedChoiceMessage(choice);
	}

	static WarScheduleAdminResult appliedChoiceMessage(String choice) {
		return switch (choice.toLowerCase()) {
			case "push" -> WarScheduleAdminResult.ok(Reply.of("war.admin.schedule.choice-push"));
			case "hold" -> WarScheduleAdminResult.ok(Reply.of("war.admin.schedule.choice-hold"));
			case "attack" -> WarScheduleAdminResult.ok(Reply.of("war.admin.schedule.choice-attack"));
			default -> WarScheduleAdminResult.ok(Reply.of("war.admin.schedule.choice-accept"));
		};
	}

	private static WarScheduleAdminResult createFreshCampaignBattle(War war, String removedBattleId) {
		Integer provinceId = BattleScheduleService.resolveScheduledProvinceId(war);
		if (provinceId == null) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.no-province"));
		}

		BattlePersistenceService.purgeCampaignWarbandsForWar(war.getId());
		BattleScheduleService.markScheduledAtProvince(war, provinceId);

		Battle battle = BattleManager.getByWarId(war.getId());

		CampaignBattleRosterService.ensureEnrolledForced(war, battle);

		seedCampaignSidePhantomsIfEnabled(war, battle);

		BattlePersistenceService.persistBattle(battle);

		Component name = Texts.name(battle.getDisplayName());
		return WarScheduleAdminResult.ok(removedBattleId == null
				? Reply.of("war.admin.schedule.battle-created", "battle", name, "province", provinceId)
				: Reply.of("war.admin.schedule.battle-reset", "removed", removedBattleId, "battle", name,
						"province", provinceId));
	}



	private static WarScheduleAdminResult requireActiveWar(War war) {
		if (war == null) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.not-found"));
		}
		if (!war.isActive()) {
			return WarScheduleAdminResult.error(Reply.of("war.admin.schedule.not-active"));
		}
		return null;
	}

	private static BelligerentRole[] parseSideArg(String sideArg) {
		if (sideArg == null || sideArg.isBlank() || sideArg.equalsIgnoreCase("both")) {

			return new BelligerentRole[] {BelligerentRole.ATTACKER, BelligerentRole.DEFENDER};

		}

		if (sideArg.equalsIgnoreCase("attacker")) {

			return new BelligerentRole[] {BelligerentRole.ATTACKER};

		}

		if (sideArg.equalsIgnoreCase("defender")) {

			return new BelligerentRole[] {BelligerentRole.DEFENDER};

		}

		return new BelligerentRole[0];

	}



	private static void seedCampaignSidePhantomsIfEnabled(War war, Battle battle) {

		seedCampaignSidePhantomsIfEnabled(war, battle, BattleTemplate.ATTACKER_SIDE);

		seedCampaignSidePhantomsIfEnabled(war, battle, BattleTemplate.DEFENDER_SIDE);

	}



	private static void seedCampaignSidePhantomsIfEnabled(War war, Battle battle, String battleSideId) {

		Warband warband = CampaignBattleRosterService.getCampaignWarband(battle, battleSideId);

		if (warband == null) {

			return;

		}

		WarDevMode.seedCampaignSideIfEnabled(warband, war, battle, battleSideId);

	}

	static String formatWarEndSummary(WarEndReason reason) {
		if (reason == null) {
			return Texts.word("war.admin.schedule.ending");
		}
		return Texts.word(switch (reason) {
			case WHITE_PEACE -> "war.admin.schedule.ending-peace";
			case ATTACKER_VICTORY -> "war.admin.schedule.ending-attackers";
			case DEFENDER_VICTORY -> "war.admin.schedule.ending-defenders";
			case ADMIN_END -> "war.admin.schedule.ending-admin";
		});
	}
}
