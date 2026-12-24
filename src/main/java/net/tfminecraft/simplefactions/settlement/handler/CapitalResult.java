package net.tfminecraft.simplefactions.settlement.handler;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.settlement.Settlement;

public class CapitalResult {
    private final boolean success;
    private final Reply message;
    private final Settlement settlement;

    public CapitalResult(boolean success, Reply message) {
        this(success, message, null);
    }

    public CapitalResult(boolean success, Reply message, Settlement settlement) {
        this.success = success;
        this.message = message;
        this.settlement = settlement;
    }

    public boolean isSuccess() {
        return success;
    }

    public Reply getMessage() {
        return message;
    }

    public Settlement getSettlement() {
        return settlement;
    }

    public static CapitalResult fail(Reply message) {
        return new CapitalResult(false, message);
    }

    public static CapitalResult ok(Reply message) {
        return new CapitalResult(true, message);
    }

    public static CapitalResult ok(Reply message, Settlement settlement) {
        return new CapitalResult(true, message, settlement);
    }
}
