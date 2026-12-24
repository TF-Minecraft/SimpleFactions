package net.tfminecraft.simplefactions.messages;

import java.time.Duration;
import java.util.Arrays;
import java.util.logging.Level;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.tlibs.feedback.Arg;
import net.tfminecraft.tlibs.feedback.Message;
import net.tfminecraft.tlibs.feedback.MessageType;
import net.tfminecraft.tlibs.feedback.PluginMessages;

/**
 * The plugin's wording, from {@code messages.yml}, which also says what type each message is. Until {@link #load} it
 * is the copy in the jar.
 *
 * <p>Placeholders are passed as name and value in turn. A {@link Component} or {@link Message} value keeps its
 * colours, anything else is inserted as plain text.
 */
public final class Texts {
	private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

	private static final PluginMessages SHIPPED = PluginMessages.bundled(SimpleFactions.class);
	private static volatile PluginMessages messages = SHIPPED;
	private static Plugin owner;

	private Texts() {
	}

	/**
	 * Reads the server's file. A broken file keeps the texts there were, and a failure leaves the jar's: the wording
	 * never decides whether the plugin starts.
	 */
	public static synchronized void load(Plugin plugin) {
		try {
			if (plugin == owner) {
				messages.reload();
				return;
			}
			messages = PluginMessages.load(plugin);
			owner = plugin;
		} catch (RuntimeException failure) {
			plugin.getLogger().log(Level.WARNING, "Could not load messages.yml; using the texts there were", failure);
		}
	}

	/** Back to the copy in the jar; for tests. */
	static synchronized void unload() {
		messages = SHIPPED;
		owner = null;
	}

	/** Whether the server's file is broken or holds texts that cannot be used; the log lists them. */
	public static boolean hasProblems() {
		return !messages.problems().isEmpty();
	}

	public static Message get(String key, Object... values) {
		return messages.get(key, MessageType.INFO, args(values));
	}

	public static void send(CommandSender to, String key, Object... values) {
		get(key, values).send(to);
	}

	/** A part of another text. */
	public static Component part(String key, Object... values) {
		return get(key, values).component();
	}

	/** Only the characters, for a word that goes into another text and takes its colour. */
	public static String word(String key, Object... values) {
		return get(key, values).plain();
	}

	/** The jar's wording without colours, whatever the server's file says; for logs. */
	public static String shipped(String key, Object... values) {
		return SHIPPED.get(key, MessageType.INFO, args(values)).plain();
	}

	/** Whether a message would show nothing. */
	public static boolean isBlank(Message message) {
		return message.isEmpty() || message.plain().isBlank();
	}

	/** Shows a title for this many ticks; nothing when both lines are blank. */
	public static void title(Player player, Component title, Component subtitle, int in, int stay, int out) {
		if (title.equals(Component.empty()) && subtitle.equals(Component.empty())) return;
		player.showTitle(Title.title(title, subtitle, Title.Times.times(ticks(in), ticks(stay), ticks(out))));
	}

	private static Duration ticks(int ticks) {
		return Duration.ofMillis(ticks * 50L);
	}

	/** A name that may hold section colour codes, such as a faction's: only those colours are kept. */
	public static Component name(String coloured) {
		return coloured == null ? Component.empty() : LEGACY.deserialize(coloured.replaceAll("§{2,}", "§"));
	}

	private static Arg[] args(Object... values) {
		if (values.length % 2 != 0) {
			throw new IllegalArgumentException("A placeholder has no value: " + Arrays.toString(values));
		}
		Arg[] args = new Arg[values.length / 2];
		for (int i = 0; i < args.length; i++) {
			String name = (String) values[2 * i];
			Object value = values[2 * i + 1];
			args[i] = value instanceof Component part ? Arg.component(name, part)
					: value instanceof Message part ? Arg.component(name, part.component())
					: Arg.text(name, value);
		}
		return args;
	}
}
