package net.tfminecraft.simplefactions.utils;

import java.util.Arrays;
import java.util.Locale;

import org.bukkit.entity.Player;

import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;

/**
 * Staff commands whose effects cannot be undone run only when typed again with {@code confirm}
 * as the last word. Stateless on purpose: nothing to expire, and a restart cannot leave a
 * half-confirmed command behind.
 */
public final class StaffConfirm {
	public static final String WORD = "confirm";

	private StaffConfirm() {}

	public static boolean isConfirmed(String[] args) {
		return args != null && args.length > 0 && WORD.equalsIgnoreCase(args[args.length - 1]);
	}

	/** The arguments without a trailing {@code confirm}. */
	public static String[] strip(String[] args) {
		return isConfirmed(args) ? Arrays.copyOf(args, args.length - 1) : args;
	}

	/** The risk in the server's wording, or in the jar's when the server's file leaves it blank. */
	public static String risk(Reply risk) {
		return Texts.isBlank(risk.message()) ? risk.shipped() : risk.plain();
	}

	/** Tells staff what the command would do and how to run it for real. */
	public static void prompt(Player player, String command, Reply risk) {
		Reply ask = Reply.of("staff.admin.confirm.ask", "risk", risk);
		// Nobody is asked to confirm without the risk in front of them, whatever the server's file leaves out.
		if (Texts.isBlank(risk.message()) || !ask.plain().contains(risk.plain())) ask = Reply.of("common.finished", "text", ask.shipped());
		ask.send(player);
		String full = "/" + command + " " + WORD;
		Texts.send(player, "staff.admin.confirm.run", "command", Texts.part("staff.admin.confirm.command", "command", full)
				.clickEvent(ClickEvent.suggestCommand(full))
				.hoverEvent(HoverEvent.showText(Texts.part("staff.admin.confirm.hover"))));
	}

	/**
	 * Runs the confirm gate for one command. Returns the arguments to execute, or null when the
	 * command was stopped to ask for confirmation.
	 */
	public static String[] gate(Player player, String label, String[] args, Reply risk) {
		String[] stripped = strip(args);
		if (risk == null || isConfirmed(args)) {
			return stripped;
		}
		prompt(player, label.toLowerCase(Locale.ROOT) + " " + String.join(" ", stripped), risk);
		return null;
	}
}
