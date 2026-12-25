package net.tfminecraft.simplefactions.enums;

import net.tfminecraft.simplefactions.messages.MenuText;

public enum Region {

    OUR_TERRITORY("menu.region.our-territory"),
    THEIR_TERRITORY("menu.region.their-territory"),
    FOREIGN_TERRITORY("menu.region.foreign-territory"),
    WILDERNESS("menu.region.wilderness"),
    VASSAL_TERRITORY("menu.region.vassal-territory");

    private final String key;

    Region(String key) {
        this.key = key;
    }

    public String getDisplay() {
        return MenuText.word(key);
    }
}
