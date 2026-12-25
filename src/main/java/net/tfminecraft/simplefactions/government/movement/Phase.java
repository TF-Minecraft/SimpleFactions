package net.tfminecraft.simplefactions.government.movement;

import net.tfminecraft.simplefactions.messages.MenuText;

public enum Phase {
    GATHERING("menu.movement.phases.gathering", 20, 0),
    PRESSURING("menu.movement.phases.pressuring", 40, 1),
    AGITATED("menu.movement.phases.agitated", 75, 2),
    REBELLIOUS("menu.movement.phases.rebellious", 100, 3);

    private final String key;
    private final int maxOrganization;
    private final int index;

    Phase(String key, int maxOrganization, int index) {
        this.key = key;
        this.maxOrganization = maxOrganization;
        this.index = index;
    }

    public String getDisplayName() {
        return MenuText.text(key);
    }

    public int getMaxOrganization() {
        return maxOrganization;
    }

    public int getIndex() {
        return index;
    }
}
