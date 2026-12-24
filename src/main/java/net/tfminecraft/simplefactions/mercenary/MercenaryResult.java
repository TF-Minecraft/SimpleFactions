package net.tfminecraft.simplefactions.mercenary;

import net.tfminecraft.simplefactions.messages.Reply;

/**
 * Outcome of a mercenary company action, carrying the message the command and
 * the GUI both show so refusals read the same in either place.
 */
public record MercenaryResult(boolean ok, Reply message) {
    public static MercenaryResult ok(Reply message) {
        return new MercenaryResult(true, message);
    }

    /** For checks whose success nobody is told. */
    public static MercenaryResult allowed() {
        return new MercenaryResult(true, null);
    }

    public static MercenaryResult deny(Reply reason) {
        return new MercenaryResult(false, reason);
    }
}
