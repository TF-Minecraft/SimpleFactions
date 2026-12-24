package net.tfminecraft.simplefactions.government.movement.admin;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.utils.Permissions;
import net.tfminecraft.simplefactions.messages.Texts;

public class MovementCommandManager implements CommandExecutor {
	public static final String CMD = "movement";

	@Override
	public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
		if (!(sender instanceof Player player)) {
			return true;
		}
		if (!Permissions.isAdmin(player)) {
			Texts.send(player, "common.no-permission");
			return true;
		}
		if (args.length < 1 || !args[0].equalsIgnoreCase("admin")) {
			MovementAdminService.USAGE.send(player);
			return true;
		}
		if (args.length < 2) {
			MovementAdminService.USAGE.send(player);
			return true;
		}
		String sub = args[1].toLowerCase(java.util.Locale.ROOT);
		return switch (sub) {
			case "list" -> {
				for (Reply line : MovementAdminService.listLines()) {
					line.send(player);
				}
				yield true;
			}
			case "join" -> handleMutate(player, true, args);
			case "leave" -> handleMutate(player, false, args);
			case "demands" -> handleDemands(player, args, 2);
			case "target" -> handleTarget(player, args);
			default -> {
				if (args.length >= 4 && args[2].equalsIgnoreCase("demands")) {
					yield handleDemands(player, args, 1);
				}
				MovementAdminService.USAGE.send(player);
				yield true;
			}
		};
	}

	private boolean handleDemands(Player player, String[] args, int idIndex) {
		if (args.length < 4) {
			MovementAdminService.DEMANDS_USAGE.send(player);
			return true;
		}
		String movementId = args[idIndex];
		String outcome = args[3];
		MovementAdminService.Result result = MovementAdminService.demands(movementId, outcome);
		result.message().send(player);
		return true;
	}

	private boolean handleTarget(Player player, String[] args) {
		if (args.length < 5) {
			MovementAdminService.TARGET_USAGE.send(player);
			return true;
		}
		MovementAdminService.Result result = MovementAdminService.target(args[2], args[3], tail(args, 4));
		result.message().send(player);
		return true;
	}

	private boolean handleMutate(Player player, boolean joining, String[] args) {
		Reply usage = joining ? MovementAdminService.JOIN_USAGE : MovementAdminService.LEAVE_USAGE;
		if (args.length < 4) {
			usage.send(player);
			return true;
		}
		String movementId = args[2];
		String slot = args[3].toLowerCase(java.util.Locale.ROOT);
		MovementAdminService.Result result;
		if (slot.equals("backer")) {
			if (args.length < 5) {
				usage.send(player);
				return true;
			}
			result = joining
					? MovementAdminService.joinBacker(movementId, args[4])
					: MovementAdminService.leaveBacker(movementId, args[4]);
		} else if (slot.equals("supporter")) {
			if (args.length < 6) {
				usage.send(player);
				return true;
			}
			result = joining
					? MovementAdminService.joinSupporter(movementId, args[4], tail(args, 5))
					: MovementAdminService.leaveSupporter(movementId, args[4], tail(args, 5));
		} else if (slot.equals("cause")) {
			if (args.length < 7) {
				usage.send(player);
				return true;
			}
			result = joining
					? MovementAdminService.joinCause(movementId, args[4], args[5], tail(args, 6))
					: MovementAdminService.leaveCause(movementId, args[4], args[5], tail(args, 6));
		} else {
			usage.send(player);
			return true;
		}
		result.message().send(player);
		return true;
	}

	/** The rest of the arguments, so character names may contain spaces. */
	private static String tail(String[] args, int from) {
		return String.join(" ", java.util.Arrays.copyOfRange(args, from, args.length));
	}
}
