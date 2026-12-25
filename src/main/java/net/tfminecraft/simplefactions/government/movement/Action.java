package net.tfminecraft.simplefactions.government.movement;

import net.tfminecraft.simplefactions.messages.MenuText;

public enum Action {
    CHANGE_LEADER("menu.action.change-leader"),
    NATIONHOOD("menu.action.nationhood"),
    INDEPENDENCE("menu.action.independence"),
    USURP("menu.action.usurp"),
    SNAP_ELECTIONS("menu.action.snap-elections"),
    DISSOLVE("menu.action.dissolve"),
    WHITE_PEACE("menu.action.white-peace"),
    SURRENDER("menu.action.surrender"),
    TAX_CHANGE("menu.action.tax-change"),
    LAW_CHANGE("menu.action.law-change"),
    NONE("menu.action.do-nothing");

    private final String key;

    Action(String key) {
        this.key = key;
    }

    public String getDisplay() {
        return MenuText.word(key);
    }
}
