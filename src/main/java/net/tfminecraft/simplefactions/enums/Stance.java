package net.tfminecraft.simplefactions.enums;

import net.tfminecraft.simplefactions.messages.MenuText;

public enum Stance {
    OPPOSE("menu.stance.oppose"),
    NEUTRAL("menu.stance.neutral"),
    SUPPORT("menu.stance.support");

    private final String key;

    private Stance(String key) {
        this.key = key;
    }

    public String getDisplay() {
        return MenuText.name(key);
    }
}
