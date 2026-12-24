package net.tfminecraft.simplefactions.installation.handler;

import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.messages.Reply;

public class ConstructResult {
    private final boolean success;
    private final Reply message;
    private final Installation installation;

    public ConstructResult(boolean success, Reply message) {
        this(success, message, null);
    }

    public ConstructResult(boolean success, Reply message, Installation installation) {
        this.success = success;
        this.message = message;
        this.installation = installation;
    }

    public boolean isSuccess() {
        return success;
    }

    public Reply getMessage() {
        return message;
    }

    public Installation getInstallation() {
        return installation;
    }

    public static ConstructResult fail(Reply message) {
        return new ConstructResult(false, message);
    }

    public static ConstructResult ok(Reply message) {
        return new ConstructResult(true, message);
    }

    public static ConstructResult ok(Reply message, Installation installation) {
        return new ConstructResult(true, message, installation);
    }
}
