package net.tfminecraft.simplefactions.enums;

import net.tfminecraft.simplefactions.messages.MenuText;

public enum GuildModifier {

    TRADE_POWER("menu.modifier.trade-power", true),
    TRADE_UPKEEP("menu.modifier.trade-upkeep", false),
    PRODUCTION("menu.modifier.production", true),
    TRADE_CARRY("menu.modifier.trade-carry", true),
    DIPLOMATIC_CAPACITY("menu.modifier.diplomatic-capacity", true),
    ADMIN_POWER("menu.modifier.admin-power", true),
    ADMIN_POWER_GAIN("menu.modifier.admin-power-gain", true),
    AUTO_DEALER_TABLES("menu.modifier.auto-dealer-tables", true),
    MAX_HEALTH("menu.modifier.max-health", true),
    MAX_MANA("menu.modifier.max-mana", true),
    MANA_REGEN("menu.modifier.mana-regen", true),
    PRESTIGE("menu.modifier.prestige", true),
    PRESTIGE_BONUS("menu.modifier.prestige-bonus", true);

    private final String key;
    private final boolean positive;

    GuildModifier(String key, boolean positive) {
        this.key = key;
        this.positive = positive;
    }

    public String getName() {
        return MenuText.text(key);
    }

    public boolean isPositive() {
        return positive;
    }

    public boolean scalesWithInactivity() {
        return positive;
    }
}
