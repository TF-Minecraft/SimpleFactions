package net.tfminecraft.simplefactions.messages;

import java.util.function.LongSupplier;

import net.kyori.adventure.text.Component;
import net.tfminecraft.tlibs.feedback.Message;

/**
 * A text that is put on screen again and again, such as a boss bar title. It is only built when its values change, and
 * every 10 seconds so that a changed wording shows up. Not for use from several threads.
 */
public final class LiveText {
	private static final long KEEP_NANOS = 10_000_000_000L;

	private final LongSupplier clock;
	private Reply shown;
	private long builtAt;
	private Message message;
	private Component component;
	private String legacy;

	public LiveText() {
		this(System::nanoTime);
	}

	LiveText(LongSupplier clock) {
		this.clock = clock;
	}

	/** The text with section codes. */
	public String legacy(Reply reply) {
		refresh(reply);
		if (legacy == null) legacy = message.legacy();
		return legacy;
	}

	public Component component(Reply reply) {
		refresh(reply);
		if (component == null) component = message.component();
		return component;
	}

	private void refresh(Reply reply) {
		long now = clock.getAsLong();
		if (message != null && reply.equals(shown) && now - builtAt < KEEP_NANOS) return;
		message = reply.message();
		component = null;
		legacy = null;
		shown = reply;
		builtAt = now;
	}
}
