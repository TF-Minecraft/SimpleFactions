package net.tfminecraft.simplefactions.war.core;

import java.util.Locale;

import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.war.enums.BattleSchedulePhase;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignDurationParser;
import net.tfminecraft.simplefactions.war.history.WarHistoryAdmin;

/**
 * Which {@code /war admin} commands have effects staff cannot take back, and what those
 * effects are. Null means the command runs without asking.
 */
public final class WarAdminRisks {
	private WarAdminRisks() {}

	/** {@code args} start at {@code admin} and carry no trailing {@code confirm}. */
	public static Reply describe(String[] args) {
		if (args == null || args.length < 3) {
			return null;
		}
		String sub = lower(args[1]);
		return switch (sub) {
			case "end" -> knownWar(args[2]) ? Reply.of("staff.admin.risk.war-end") : null;
			case "win" -> args.length >= 4 && knownWar(args[2])
					? Reply.of("staff.admin.risk.war-win", "winner", lower(args[3])) : null;
			case "path" -> knownWar(args[2])
					? Reply.of("staff.admin.risk.war-path") : null;
			case "devmode" -> devmode(lower(args[2]));
			case "time" -> time(args);
			case "schedule" -> args.length >= 4 && knownWar(args[2]) ? scheduleIfApplies(args) : null;
			case "buildup" -> args.length >= 4 && knownWar(args[2]) ? buildup(args) : null;
			case "reparations" -> args.length >= 4 && FactionManager.getByString(args[2]) != null
					&& FactionManager.getByString(args[3]) != null
					? Reply.of("staff.admin.risk.reparations") : null;
			case "truce" -> truce(lower(args[2]));
			case "history" -> lower(args[2]).equals("upload-battles") ? WarHistoryAdmin.UPLOAD_RISK : null;
			case "forceinstallation" -> WarForceInstallation.risk(args);
			case "goal" -> args.length >= 4 && knownWar(args[2])
					? Reply.of("staff.admin.risk.war-goal") : null;
			default -> null;
		};
	}

	/** Unknown or malformed war ids skip the prompt, so the command itself says what is wrong. */
	private static boolean knownWar(String id) {
		return WarCommandHelper.parseWarId(id).map(WarManager::getById).isPresent();
	}

	/** The battle tools only ask when the war's battle is running and, to restart or stop it, not a raid. */
	private static Reply scheduleIfApplies(String[] args) {
		String action = lower(args[3]);
		War war = WarCommandHelper.parseWarId(args[2]).map(WarManager::getById).orElseThrow();
		if (war.getBattleSchedulePhase() == BattleSchedulePhase.BUILDUP && WarCommandManager.BUILDUP_REFUSED.contains(action)) {
			return null;
		}
		if (action.equals("setscheduled")) {
			return args.length >= 5 && pastInstant(args[4])
					? Reply.of("staff.admin.risk.start-passed")
					: null;
		}
		if (action.equals("battlestart") || action.equals("battlehold")) {
			var battle = net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager.getByWarId(
					WarCommandHelper.parseWarId(args[2]).orElseThrow());
			if (action.equals("battlehold")) {
				return args.length >= 5 && lower(args[4]).equals("off") && battle != null && battle.isStaffHold()
						&& net.tfminecraft.simplefactions.war.battle.engine.core.BattleStaffService.startsOnRelease(battle)
								? Reply.of("staff.admin.risk.release")
								: null;
			}
			return battle != null && battle.hasStarted() ? null : schedule(action);
		}
		if (action.equals("battlerestart") || action.equals("battleabort") || action.equals("battleend")) {
			var battle = net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager.getByWarId(
					WarCommandHelper.parseWarId(args[2]).orElseThrow());
			boolean raid = battle != null
					&& battle.getBattleType() == net.tfminecraft.simplefactions.war.battle.enums.BattleType.RAID;
			if (battle == null || !battle.hasStarted() || (raid && !action.equals("battleend"))) {
				return null;
			}
			if (action.equals("battleend") && args.length >= 5 && !lower(args[4]).equals("nowinner")
					&& battle.getSideById(args[4]) == null) {
				return null;
			}
		}
		return schedule(action);
	}

	private static Reply truce(String action) {
		return switch (action) {
			case "clear" -> Reply.of("staff.admin.risk.truce-clear");
			case "clearcooldown" -> Reply.of("staff.admin.risk.truce-cooldown");
			default -> null;
		};
	}

	private static Reply devmode(String action) {
		return switch (action) {
			case "on" -> Reply.of("staff.admin.risk.devmode-start");
			case "off" -> Reply.of("staff.admin.risk.devmode-stop");
			default -> null;
		};
	}

	private static Reply time(String[] args) {
		String action = lower(args[2]);
		Reply forward = Reply.of("staff.admin.risk.clock-forward", "wars", activeWars());
		return switch (action) {
			case "add" -> validDuration(args) ? forward : null;
			case "skip-to-battle-day" -> args.length >= 4 && knownWar(args[3]) ? forward : null;
			case "reset" -> CampaignClock.getOffset().isNegative() ? forward : null;
			default -> null;
		};
	}

	private static boolean pastInstant(String value) {
		try {
			return !java.time.Instant.parse(value).isAfter(CampaignClock.now());
		} catch (java.time.format.DateTimeParseException invalid) {
			return false;
		}
	}

	private static boolean validDuration(String[] args) {
		try {
			CampaignDurationParser.parse(java.util.Arrays.copyOfRange(args, 3, args.length));
			return true;
		} catch (IllegalArgumentException invalid) {
			return false;
		}
	}

	/** Asks only for commands that will run: a bad date or a war with nothing to change gets its usage line instead. */
	private static Reply buildup(String[] args) {
		War war = WarCommandHelper.parseWarId(args[2]).map(WarManager::getById).orElseThrow();
		String action = lower(args[3]);
		if (action.equals("setday") && (args.length < 5 || !isDate(args[4]))) {
			return null;
		}
		return switch (action) {
			case "end" -> Reply.of("staff.admin.risk.buildup-end");
			case "setday" -> Reply.of("staff.admin.risk.buildup-setday");
			default -> null;
		};
	}

	private static Reply schedule(String action) {
		return switch (action) {
			case "skipday" -> Reply.of("staff.admin.risk.skipday");
			case "lockday" -> Reply.of("staff.admin.risk.lockday");
			case "unlockday" -> Reply.of("staff.admin.risk.unlockday");
			case "battledelete" -> Reply.of("staff.admin.risk.battle-delete");
			case "battlestart" -> Reply.of("staff.admin.risk.battle-start");
			case "winbattle" -> Reply.of("staff.admin.risk.battle-win");
			case "choice", "battlechoice", "defenderchoice", "pushchoice", "holdchoice" ->
					Reply.of("staff.admin.risk.battle-choice");
			case "battlerestart" -> Reply.of("staff.admin.risk.battle-restart");
			case "battleabort" -> Reply.of("staff.admin.risk.battle-abort-campaign");
			case "battleend" -> Reply.of("staff.admin.risk.battle-end-campaign");
			default -> null;
		};
	}

	private static Reply activeWars() {
		int count = WarManager.getActive().size();
		return count == 1 ? Reply.of("staff.admin.risk.clock-one-war") : Reply.of("staff.admin.risk.clock-all-wars", "count", count);
	}

	private static String lower(String value) {
		return value.toLowerCase(Locale.ROOT);
	}

	private static boolean isDate(String value) {
		try {
			java.time.LocalDate.parse(value);
			return true;
		} catch (java.time.format.DateTimeParseException notADate) {
			return false;
		}
	}
}
