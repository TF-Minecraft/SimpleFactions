package net.tfminecraft.simplefactions.enums;

import net.tfminecraft.simplefactions.messages.MenuText;

public enum Scope {

    FACTION("menu.scope.faction"),
    VASSALS("menu.scope.vassals"),
    THEIR_GUILDS("menu.scope.their-guilds"),
    FAVOURED_VASSALS("menu.scope.favoured-vassals"),
    REPRESSED_VASSALS("menu.scope.repressed-vassals"),
    FAVOURED_GUILDS("menu.scope.favoured-guilds"),
    REPRESSED_GUILDS("menu.scope.repressed-guilds"),
    DOMESTIC_GUILDS("menu.scope.domestic-guilds"),
    FOREIGN_GUILDS("menu.scope.foreign-guilds"),
    VASSAL_GUILDS("menu.scope.vassal-guilds"),
    OVERLORD_GUILDS("menu.scope.overlord-guilds");

    private final String key;

    Scope(String key) {
        this.key = key;
    }

    public String getDisplay() {
        return MenuText.word(key);
    }
}
