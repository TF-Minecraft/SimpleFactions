package net.tfminecraft.simplefactions.installation;

import net.tfminecraft.simplefactions.messages.MenuText;

public enum InstallationKind {
    FORT("fort", "installation.kind.fort"),
    PORT("port", "installation.kind.port"),
    AIRPORT("airport", "installation.kind.airport"),
    TRAIN_STATION("train_station", "installation.kind.train-station");

    private final String commandName;
    private final String nameKey;

    InstallationKind(String commandName, String nameKey) {
        this.commandName = commandName;
        this.nameKey = nameKey;
    }

    public String getCommandName() {
        return commandName;
    }

    public String getDisplayName() {
        return MenuText.word(nameKey);
    }

    public static InstallationKind fromCommand(String raw) {
        if (raw == null) {
            return null;
        }
        String key = raw.trim().toLowerCase();
        for (InstallationKind kind : values()) {
            if (kind.commandName.equals(key)) {
                return kind;
            }
        }
        return null;
    }
}
