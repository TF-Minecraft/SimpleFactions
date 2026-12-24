package net.tfminecraft.simplefactions.war.battle.ui;

import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;

import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.managers.StaffJoins;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.utils.StaffConfirm;
import net.tfminecraft.simplefactions.vehicles.battle.BattleForcedVehicles;
import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleStaffService;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;
import net.tfminecraft.simplefactions.war.battle.persistence.BattlePersistenceService;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandManager;

/**
 * Staff battle tools: watch, info, restart, abort, end, hold, lives and vehicles on {@code /battle}, and
 * forcekick, toggleopen and forcevehicle on {@code /warband}. Callers have already checked staff access.
 */
public final class BattleStaffCommands {
	static final String RESTART_RISK = "puts every soldier back at their spawn and resets lives, casualties,"
			+ " capture points and the battle timer. Dropped items and broken vehicles stay.";
	static final String ABORT_RISK = "stops the battle with no winner and no casualties. It stays on hold"
			+ " until staff start it again. Mercenary pay already charged for it stays charged.";
	static final String END_RISK = "ends the battle now. In a campaign battle the casualties so far count;"
			+ " a named winner wins the battle, and with no winner voting reopens.";
	static final String RELEASE_RISK = "its start time has passed, so releasing the hold starts the battle"
			+ " within a minute and teleports its soldiers.";

	private BattleStaffCommands() {}

	/** Handles a {@code /battle} staff subcommand; false when {@code args} is not one of them. */
	public static boolean battle(Player player, String[] rawArgs) {
		String sub = rawArgs[0].toLowerCase(Locale.ROOT);
		String risk = switch (sub) {
			case "restart" -> RESTART_RISK;
			case "abort" -> ABORT_RISK;
			case "end" -> END_RISK;
			case "watch", "info", "hold", "lives", "vehicles" -> null;
			default -> "";
		};
		if ("".equals(risk)) {
			return false;
		}
		if (sub.equals("watch") && rawArgs.length == 2 && rawArgs[1].equalsIgnoreCase("off")) {
			BattleWatchService.stop(player).send(player);
			return true;
		}
		String[] args = StaffConfirm.strip(rawArgs);
		Battle battle = args.length >= 2 ? BattleManager.getByString(args[1]) : null;
		if (battle == null) {
			(args.length < 2 ? usage(sub) : Reply.of("battle.admin.unknown", "id", args[1])).send(player);
			return true;
		}
		if (sub.equals("lives")) {
			risk = livesRisk(battle, args);
		}
		if (sub.equals("end") && args.length >= 3 && !args[2].equalsIgnoreCase("nowinner")
				&& battle.getSideById(args[2]) == null) {
			risk = null;
		}
		if (sub.equals("hold")) {
			risk = args.length == 3 && args[2].equalsIgnoreCase("off") && battle.isStaffHold()
					&& BattleStaffService.startsOnRelease(battle) ? RELEASE_RISK : null;
		}
		// Not running, or a raid that cannot be restarted or stopped: let the tool say so without asking.
		if ((!battle.hasStarted() && !sub.equals("hold"))
				|| (battle.getBattleType() == BattleType.RAID && (sub.equals("restart") || sub.equals("abort")))) {
			risk = null;
		}
		if (StaffConfirm.gate(player, "battle", rawArgs, risk) == null) {
			return true;
		}
		String by = player.getName();
		switch (sub) {
			case "watch" -> BattleWatchService.toggle(player, battle).send(player);
			case "info" -> BattleInfoFormatter.lines(battle, Instant.now()).forEach(line -> line.send(player));
			case "restart" -> BattleStaffService.restart(battle, by).message().send(player);
			case "abort" -> BattleStaffService.abort(battle, by).message().send(player);
			case "end" -> end(battle, args, by).send(player);
			case "hold" -> hold(battle, args, by).send(player);
			case "vehicles" -> vehicles(battle, args, by).send(player);
			default -> lives(battle, args, by).send(player);
		}
		return true;
	}

	/** Taking a side to 0 lives can end the battle on the next check, so it asks first. */
	static String livesRisk(Battle battle, String[] args) {
		if (args.length != 5 || battle.getSideById(args[2]) == null) {
			return null;
		}
		int lives = battle.getSideById(args[2]).getLives();
		String operation = args[3].toLowerCase(Locale.ROOT);
		long amount;
		try {
			amount = Long.parseLong(args[4]);
		} catch (NumberFormatException invalid) {
			return null;
		}
		boolean empties = (operation.equals("set") && amount == 0) || (operation.equals("remove") && amount >= lives);
		return empties ? "leaves " + args[2] + " with no lives. If nobody on that side can still fight,"
				+ " the side loses the battle on the next check." : null;
	}

	private static Reply end(Battle battle, String[] args, String by) {
		String winner = args.length >= 3 && !args[2].equalsIgnoreCase("nowinner") ? args[2] : null;
		return BattleStaffService.end(battle, winner, by).message();
	}

	private static Reply hold(Battle battle, String[] args, String by) {
		if (args.length != 3 || !(args[2].equalsIgnoreCase("on") || args[2].equalsIgnoreCase("off"))) {
			return usage("hold");
		}
		return BattleStaffService.hold(battle, args[2].equalsIgnoreCase("on"), by).message();
	}

	private static Reply vehicles(Battle battle, String[] args, String by) {
		if (args.length != 3 || !(args[2].equalsIgnoreCase("on") || args[2].equalsIgnoreCase("off"))) {
			return usage("vehicles");
		}
		return BattleStaffService.setAllVehiclesUsable(battle, args[2].equalsIgnoreCase("on"), by).message();
	}

	private static Reply lives(Battle battle, String[] args, String by) {
		if (args.length == 4 && args[3].equalsIgnoreCase("auto")) {
			return BattleStaffService.adjustLives(battle, args[2], "auto", 0, by).message();
		}
		if (args.length != 5) {
			return usage("lives");
		}
		int amount;
		try {
			amount = Integer.parseInt(args[4]);
		} catch (NumberFormatException invalid) {
			return Reply.of("battle.admin.amount-not-a-number");
		}
		return BattleStaffService.adjustLives(battle, args[2], args[3], amount, by).message();
	}

	static Reply usage(String sub) {
		return switch (sub) {
			case "end" -> Reply.of("battle.admin.usage-end");
			case "hold" -> Reply.of("battle.admin.usage-hold");
			case "vehicles" -> Reply.of("battle.admin.usage-vehicles");
			case "lives" -> Reply.of("battle.admin.usage-lives");
			case "watch" -> Reply.of("battle.admin.usage-watch");
			default -> Reply.of("battle.admin.usage", "subcommand", sub);
		};
	}

	/**
	 * {@code /warband forcevehicle <warband>} arms a click mode: each vehicle the staff member
	 * right-clicks can then be used by that warband's side in its campaign battle.
	 */
	private static Reply forceVehicle(Player player, String[] args) {
		if (args.length != 2) {
			return Reply.of("warband.admin.usage-forcevehicle");
		}
		if (args[1].equalsIgnoreCase("disable")) {
			return Reply.of(BattleForcedVehicles.disarm(player.getUniqueId())
					? "warband.admin.forcevehicle-off" : "warband.admin.forcevehicle-not-on");
		}
		Warband warband = WarbandManager.getByString(args[1]);
		if (warband == null) {
			return Reply.of("warband.admin.unknown");
		}
		CampaignBattleJoinService.CampaignBattleContext ctx = CampaignBattleJoinService.findCampaignBattleForWarband(warband);
		if (ctx == null) {
			return Reply.of("warband.admin.forcevehicle-no-battle", "warband", warband.getId());
		}
		net.tfminecraft.simplefactions.vehicles.VehicleFactionCommands.clearFactionClickModes(player);
		BattleForcedVehicles.arm(player.getUniqueId(), ctx.battle().getId(), ctx.sideId());
		return Reply.finished(BattleForcedVehicles.armedMessage(ctx.battle(), ctx.sideId()));
	}

	/** Handles {@code /warband forcekick} and staff {@code /warband toggleopen <id>}; false otherwise. */
	public static boolean warband(Player player, String[] rawArgs) {
		String[] args = StaffConfirm.strip(rawArgs);
		if (args.length == 0) {
			return false;
		}
		boolean forcekick = args[0].equalsIgnoreCase("forcekick") && args.length >= 3;
		boolean toggle = args[0].equalsIgnoreCase("toggleopen") && args.length == 2;
		boolean forceVehicle = args[0].equalsIgnoreCase("forcevehicle");
		if (!forcekick && !toggle && !forceVehicle) {
			return false;
		}
		if (!BattlePermissions.isAdmin(player)) {
			Texts.send(player, "common.no-permission");
			return true;
		}
		if (forceVehicle) {
			forceVehicle(player, args).send(player);
			return true;
		}
		Warband warband = WarbandManager.getByString(args[1]);
		if (warband == null) {
			Texts.send(player, "warband.admin.unknown");
			return true;
		}
		if (forcekick) {
			String target = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
			Reply refusal = StaffJoins.kickRefusal(warband, target);
			if (refusal != null) {
				refusal.send(player);
				return true;
			}
			CampaignBattleJoinService.CampaignBattleContext ctx = CampaignBattleJoinService.findCampaignBattleForWarband(warband);
			String risk = ctx != null && ctx.battle().hasStarted() ? "removes them from the running battle " + ctx.battle()
					.getDisplayName() + ". If they were their side's last soldier, that side loses at once." : null;
			if (StaffConfirm.gate(player, "warband", rawArgs, risk) == null) {
				return true;
			}
			StaffJoins.warbandKick(warband, target).send(player);
			return true;
		}
		warband.setLocked(!warband.isLocked());
		BattlePersistenceService.persistWarband(warband);
		Texts.send(player, warband.isLocked() ? "warband.admin.closed" : "warband.admin.opened", "warband", warband.getId());
		return true;
	}
}
