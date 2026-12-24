package net.tfminecraft.simplefactions.war.declare;

import net.tfminecraft.simplefactions.messages.Reply;

public final class WarValidationResult {
	private static final WarValidationResult OK = new WarValidationResult(true, null);

	private final boolean valid;
	private final Reply message;

	private WarValidationResult(boolean valid, Reply message) {
		this.valid = valid;
		this.message = message;
	}

	public static WarValidationResult ok() {
		return OK;
	}

	public static WarValidationResult fail(Reply message) {
		return new WarValidationResult(false, message);
	}

	public boolean isValid() {
		return valid;
	}

	public Reply getMessage() {
		return message;
	}
}
