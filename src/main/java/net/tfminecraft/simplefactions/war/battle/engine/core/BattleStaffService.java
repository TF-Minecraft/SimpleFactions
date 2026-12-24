package net.tfminecraft.simplefactions.war.battle.engine.core;

import java.time.Instant;
import java.util.Locale;
import java.util.function.Function;

import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.managers.LogManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.enums.BattleSchedulePhase;
import net.tfminecraft.simplefactions.war.battle.campaign.warband.CampaignWarbandLeaveBlock;
import net.tfminecraft.simplefactions.war.battle.engine.capture.BattleCapturePoints;
import net.tfminecraft.simplefactions.war.battle.engine.raid.RaidAttackerEliminationService;
import net.tfminecraft.simplefactions.war.battle.engine.win.FieldWinService;
import net.tfminecraft.simplefactions.war.battle.engine.win.SiegeContestService;
import net.tfminecraft.simplefactions.war.battle.enums.BattleEndReason;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;
import net.tfminecraft.simplefactions.war.battle.military.BattleCasualtyLedger;
import net.tfminecraft.simplefactions.war.battle.military.BattleLivesService;
import net.tfminecraft.simplefactions.war.battle.persistence.BattlePersistenceService;
import net.tfminecraft.simplefactions.war.battle.ui.BattleStaffNotices;
import net.tfminecraft.simplefactions.war.battle.ui.BattleWatchService;
import net.kyori.adventure.text.Component;

/**
 * Staff controls for a running battle: restart it from its start, stop it without a result,
 * end it now, hold it, correct a side's lives and open every vehicle to both sides. None of them fire the battle start or end
 * events again, so mercenary pay and loot are not counted twice. Restart and stop also clear
 * the battle's stats.
 */
public final class BattleStaffService {
	public record Result(boolean ok, Reply message) {
		static Result ok(Reply message) {
			return new Result(true, message);
		}

		static Result error(Reply message) {
			return new Result(false, message);
		}
	}

	private BattleStaffService() {}

	/** Puts the running battle back to its start: lives, casualties, points, timers and spawns. */
	public static Result restart(Battle battle, String by) {
		Result refusal = requireRunningFieldOrSiege(battle, Reply.of("battle.admin.raid-no-restart"));
		if (refusal != null) {
			return refusal;
		}
		boolean recorded = battle.getSides().stream().allMatch(side -> side.getStartLives() != null);
		resetToStart(battle);
		battle.setStartedAt(Instant.now());
		if (battle.getBattleType() == BattleType.SIEGE) {
			battle.setContestHoldRemainingSeconds(BattleContestSetup.getEffectiveDurationSeconds(battle));
		}
		for (Player player : battle.getAllParticipants()) {
			BattleRespawnRouting.clear(player.getUniqueId());
			BattleSide side = battle.getSideByPlayer(player);
			if (side.getSpawn() != null) {
				player.teleport(side.getSpawn());
			}
			Texts.title(player, Texts.part("battle.live.restarted"), Texts.part("battle.live.restarted-subtitle"), 5, 50, 5);
		}
		for (BattleSide side : battle.getSides()) {
			side.updateBossBar(battle.getAllParticipants());
		}
		BattlePersistenceService.persistBattle(battle);
		return done(battle, by, "RESTART", name -> Reply.of(
				recorded ? "battle.admin.deed-restarted" : "battle.admin.deed-restarted-old",
				"battle", name, "lives", livesSummary(battle)));
	}

	/** Stops the battle with no winner and no casualties, and holds it until staff start it again. */
	public static Result abort(Battle battle, String by) {
		Result refusal = requireRunningFieldOrSiege(battle, Reply.of("battle.admin.raid-no-stop"));
		if (refusal != null) {
			return refusal;
		}
		resetToStart(battle);
		RaidAttackerEliminationService.clearBattleState(battle);
		for (Player player : battle.getAllParticipants()) {
			BattleRespawnRouting.clear(player.getUniqueId());
			Texts.title(player, Texts.part("battle.live.stopped"), Texts.part("battle.live.stopped-subtitle"), 5, 50, 5);
		}
		battle.end();
		// No result: a later end of this held battle must not archive empty stats.
		battle.setStats(null);
		battle.setStaffHold(true);
		War war = battle.getWarId() == null ? null : WarManager.getById(battle.getWarId());
		// An aborted first battle did not happen: the war keeps its pre-battle options.
		if (war != null && battle.isFirstBattleOfWar()) {
			war.setFirstBattleStarted(false);
			WarManager.persist(war);
		}
		BattleWatchService.clearBattle(battle.getId());
		BattlePersistenceService.persistBattle(battle);
		return done(battle, by, "ABORT", name -> battle.getWarId() == null
				? Reply.of("battle.admin.deed-stopped", "battle", name)
				: Reply.of("battle.admin.deed-stopped-campaign", "battle", name, "war", battle.getWarId()));
	}

	/** Ends the running battle now; {@code winnerSideId} null means no winner. */
	public static Result end(Battle battle, String winnerSideId, String by) {
		if (battle == null || !battle.hasStarted()) {
			return Result.error(Reply.of("battle.admin.not-running"));
		}
		if (winnerSideId != null && battle.getSideById(winnerSideId) == null) {
			return Result.error(Reply.of("battle.admin.no-such-side", "side", winnerSideId));
		}
		String winner = winnerSideId == null ? null : battle.getSideById(winnerSideId).getId();
		BattleEndSupport.endBattle(battle, winner, winner == null ? BattleEndReason.TIMER : BattleEndReason.SIDE_WIN);
		if (battle.getWarId() == null) {
			BattlePersistenceService.persistBattle(battle);
		}
		// The battle's own end notice tells the other staff, so no second line from here.
		return done(battle, by, "END", name -> winner == null
				? Reply.of("battle.admin.deed-ended", "battle", name)
				: Reply.of("battle.admin.deed-ended-winner", "battle", name, "side", winner), false);
	}

	/** Holds a prepared battle so the scheduler does not start it, or releases the hold. */
	public static Result hold(Battle battle, boolean on, String by) {
		if (battle == null) {
			return Result.error(Reply.of("battle.admin.no-such-battle"));
		}
		if (battle.hasStarted()) {
			return Result.error(Reply.of("battle.admin.already-running"));
		}
		boolean overdue = startsOnRelease(battle);
		battle.setStaffHold(on);
		BattlePersistenceService.persistBattle(battle);
		War war = battle.getWarId() == null ? null : WarManager.getById(battle.getWarId());
		String key;
		if (war == null) {
			key = on ? "battle.admin.deed-held" : "battle.admin.deed-released";
		} else if (on) {
			key = "battle.admin.deed-held-campaign";
		} else {
			key = overdue ? "battle.admin.deed-released-due" : "battle.admin.deed-released-campaign";
		}
		return done(battle, by, on ? "HOLD" : "RELEASE", name -> Reply.of(key, "battle", name));
	}

	/** True when the battle waits only for its hold: its war is scheduled and the start time has passed. */
	public static boolean startsOnRelease(Battle battle) {
		War war = battle == null || battle.hasStarted() || battle.getWarId() == null ? null
				: WarManager.getById(battle.getWarId());
		return war != null && war.getBattleSchedulePhase() == BattleSchedulePhase.SCHEDULED
				&& war.getScheduledBattleAt() != null && !war.getScheduledBattleAt().isAfter(CampaignClock.now());
	}

	/**
	 * Adds, removes or sets a side's lives. During the battle this changes the lives left. Before
	 * it starts it sets the lives the side starts with, instead of the ones its forces would give;
	 * {@code auto} goes back to those. Lives only limit respawns: deaths beyond what the forces
	 * brought wound nobody.
	 */
	public static Result adjustLives(Battle battle, String sideId, String operation, int amount, String by) {
		if (battle == null) {
			return Result.error(Reply.of("battle.admin.no-such-battle"));
		}
		BattleSide side = battle.getSideById(sideId);
		if (side == null) {
			return Result.error(Reply.of("battle.admin.no-such-side", "side", sideId));
		}
		if (amount < 0) {
			return Result.error(Reply.of("battle.admin.amount-negative"));
		}
		String op = operation.toLowerCase(Locale.ROOT);
		if (!battle.hasStarted()) {
			return adjustStartLives(battle, side, op, amount, by);
		}
		int before = side.getLives();
		long after = newLives(op, before, amount);
		if (after == Long.MIN_VALUE) {
			return Result.error(Reply.of("battle.admin.lives-operation"));
		}
		int lives = (int) Math.max(0, Math.min(Integer.MAX_VALUE, after));
		side.restoreLives(lives, side.getMaxLives());
		// Campaign raids draw their own bars and hide the side bars.
		if (!battle.isCampaignRaid()) {
			side.updateBossBar(battle.getAllParticipants());
		}
		BattlePersistenceService.persistBattle(battle);
		return done(battle, by, "LIVES", name -> Reply.of("battle.admin.deed-lives", "side", side.getId(),
				"battle", name, "before", before, "after", lives));
	}

	private static Result adjustStartLives(Battle battle, BattleSide side, String op, int amount, String by) {
		War war = battle.getWarId() == null ? null : WarManager.getById(battle.getWarId());
		if (war == null) {
			return Result.error(Reply.of("battle.admin.lives-manual"));
		}
		// The current starting lives: a staff value already set, or what the forces give.
		int before = BattleLivesService.previewCampaignSideLives(war, battle, side.getId()).sideLives();
		if (op.equals("auto")) {
			side.setLivesOverride(null);
			BattlePersistenceService.persistBattle(battle);
			int lives = BattleLivesService.previewCampaignSideLives(war, battle, side.getId()).sideLives();
			return done(battle, by, "START_LIVES", name -> Reply.of("battle.admin.deed-start-lives-auto",
					"side", side.getId(), "battle", name, "lives", lives));
		}
		long after = newLives(op, before, amount);
		if (after == Long.MIN_VALUE) {
			return Result.error(Reply.of("battle.admin.start-lives-operation"));
		}
		int lives = (int) Math.max(0, Math.min(Integer.MAX_VALUE, after));
		side.setLivesOverride(lives);
		BattlePersistenceService.persistBattle(battle);
		return done(battle, by, "START_LIVES", name -> Reply.of("battle.admin.deed-start-lives", "side", side.getId(),
				"battle", name, "after", lives, "before", before));
	}

	private static long newLives(String op, int before, int amount) {
		return switch (op) {
			case "add" -> (long) before + amount;
			case "remove" -> (long) before - amount;
			case "set" -> amount;
			default -> Long.MIN_VALUE;
		};
	}

	/** Emergency switch for a campaign battle: every vehicle can be used by either side. */
	public static Result setAllVehiclesUsable(Battle battle, boolean on, String by) {
		if (battle == null || battle.getWarId() == null) {
			return Result.error(Reply.of("battle.admin.vehicles-campaign-only"));
		}
		battle.setAllVehiclesUsable(on);
		BattlePersistenceService.persistBattle(battle);
		return done(battle, by, on ? "VEHICLES_ALL" : "VEHICLES_NORMAL", name -> Reply.of(
				on ? "battle.admin.deed-vehicles-all" : "battle.admin.deed-vehicles-normal", "battle", name));
	}

	private static void resetToStart(Battle battle) {
		for (BattleSide side : battle.getSides()) {
			side.resetLivesToStart();
		}
		BattleCasualtyLedger.clear(battle);
		// A restarted fight keeps no stats from before, but everyone in it is still a fighter.
		battle.setStats(new net.tfminecraft.simplefactions.war.stats.BattleStats());
		battle.getAllParticipants().forEach(battle::captureParticipant);
		SiegeContestService.clearBattleState(battle);
		FieldWinService.clearEmptySideTracking(battle);
		battle.restorePointStarts();
		if (battle.getBattleType() == BattleType.FIELD && battle.isCapturePointsEnabled() && battle.isSequentialCapture()) {
			BattleCapturePoints.syncLinearChain(battle);
		}
		// The running battle captures on its own copies of the points; put those back too.
		battle.getPointManager().setPoints(battle.getPoints());
		battle.resetControl();
		CampaignWarbandLeaveBlock.clearBattle(battle.getId());
	}

	private static Result requireRunningFieldOrSiege(Battle battle, Reply raidRefusal) {
		if (battle == null || !battle.hasStarted()) {
			return Result.error(Reply.of("battle.admin.not-running"));
		}
		if (battle.getBattleType() == BattleType.RAID) {
			return Result.error(raidRefusal);
		}
		return null;
	}

	private static String livesSummary(Battle battle) {
		StringBuilder summary = new StringBuilder();
		for (BattleSide side : battle.getSides()) {
			if (!summary.isEmpty()) {
				summary.append(", ");
			}
			summary.append(side.getId()).append(' ').append(side.getLives());
		}
		return summary.toString();
	}

	/** What was done, for the log, the rest of the staff and the one who did it; given how to write the battle's name. */
	private static Result done(Battle battle, String by, String action, Function<Component, Reply> deed) {
		return done(battle, by, action, deed, true);
	}

	private static Result done(Battle battle, String by, String action, Function<Component, Reply> deed, boolean notify) {
		// The log keeps the name as it is stored, colour codes and all.
		LogManager.war("STAFF_BATTLE_%s battle=%s war=%s by=%s: %s", action, battle.getId(), battle.getWarId(), by,
				deed.apply(Component.text(battle.getDisplayName())).shipped());
		Reply shown = deed.apply(Texts.name(battle.getDisplayName()));
		if (notify) {
			BattleStaffNotices.toStaff(Reply.of("battle.admin.other", "staff", by, "deed", shown), by);
		}
		return Result.ok(Reply.of("battle.admin.you", "deed", shown));
	}
}
