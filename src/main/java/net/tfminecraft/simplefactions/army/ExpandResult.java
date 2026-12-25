package net.tfminecraft.simplefactions.army;

import net.tfminecraft.simplefactions.messages.Reply;

/** Whether a regiment can grow, and why not. */
public record ExpandResult(boolean allowed, Reply reason) {

	public static ExpandResult ok() {
		return new ExpandResult(true, null);
	}

	public static ExpandResult deny(Reply reason) {
		return new ExpandResult(false, reason);
	}
}
