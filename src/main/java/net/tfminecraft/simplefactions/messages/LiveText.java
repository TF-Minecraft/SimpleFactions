package net.tfminecraft.simplefactions.messages;

import java.util.function.LongSupplier;

/**
 * A text that is put on screen again and again, such as a boss bar title. It is only built when its values change, and
 * every 10 seconds so that a changed wording shows up. Not for use from several threads.
 */
public final class LiveText {
	private static final long KEEP_NANOS = 10_000_000_000L;

	private final LongSupplier clock;
	private Reply shown;
	private long builtAt;
	private String text;

	public LiveText() {
		this(System::nanoTime);
	}

	LiveText(LongSupplier clock) {
		this.clock = clock;
	}

	/** The text with section codes. */
	public String legacy(Reply reply) {
		long now = clock.getAsLong();
		if (text == null || !reply.equals(shown) || now - builtAt >= KEEP_NANOS) {
			text = reply.legacy();
			shown = reply;
			builtAt = now;
		}
		return text;
	}
}
