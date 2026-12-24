package net.tfminecraft.simplefactions.messages;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.bukkit.command.CommandSender;

import net.tfminecraft.tlibs.feedback.Message;

/**
 * A text that is worked out in one place and shown in another, such as why something was refused. It is only a key
 * with its values, so it can be a constant, be compared, and be made on any thread; the wording is read when it is
 * shown. Compare replies, never the text. A reply can be a value of another one.
 */
public record Reply(String key, List<Object> values) {
	/** A value may be null, such as one missing from a save: it is shown as nothing. */
	public static Reply of(String key, Object... values) {
		return new Reply(key, Collections.unmodifiableList(Arrays.asList(values.clone())));
	}

	/** A text with section codes from code that does not use {@code messages.yml} yet, shown as it is. */
	public static Reply finished(String text) {
		return of("common.finished", "text", Texts.name(text));
	}

	public Message message() {
		return Texts.get(key, values.toArray());
	}

	public void send(CommandSender to) {
		message().send(to);
	}

	/** Only the characters, for a text that takes the colour of the one it goes into. */
	public String plain() {
		return message().plain();
	}

	/** With section codes, for code that still passes texts on as strings. */
	public String legacy() {
		return message().legacy();
	}

	/** The jar's wording without colours, for logs. */
	public String shipped() {
		return Texts.shipped(key, values.toArray());
	}
}
