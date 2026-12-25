package net.tfminecraft.simplefactions.enums;

import net.tfminecraft.simplefactions.messages.MenuText;

public enum Brackets {

    CITIZEN_TAX("menu.bracket.citizen-tax"),
    GUILD_TAX("menu.bracket.guild-tax"),
    VASSAL_TAX("menu.bracket.vassal-tax"),
    DIVIDEND_TAX("menu.bracket.dividend-tax"),
    TARIFFS("menu.bracket.tariffs"),
    VEHICLE_TAX("menu.bracket.vehicle-tax"),
    REGISTRATION_FEE("menu.bracket.registration-fee"),
    TRANSFER_FEE("menu.bracket.transfer-fee");

    private final String key;

    Brackets(String key) {
        this.key = key;
    }

    public String getDisplay() {
        return MenuText.word(key);
    }
}

