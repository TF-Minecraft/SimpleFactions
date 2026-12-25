package net.tfminecraft.simplefactions.player.income;

import net.tfminecraft.simplefactions.messages.MenuText;

public enum PlayerCashflow {
    EARNINGS("menu.player-cashflow.earnings"),
    CITIZEN_TAX("menu.player-cashflow.citizen-tax"),
    DIVIDEND_PAYOUT("menu.player-cashflow.dividend-payout"),
    WAGES("menu.player-cashflow.wages"),
    VEHICLE_UPKEEP("menu.player-cashflow.vehicle-upkeep"),
    VEHICLE_TAX("menu.player-cashflow.vehicle-tax"),
    VEHICLE_FEES("menu.player-cashflow.vehicle-fees");

    private final String key;

    PlayerCashflow(String key) {
        this.key = key;
    }

    public String getDisplay() {
        return MenuText.text(key);
    }

    public boolean isIncome() {
        return this == EARNINGS || this == DIVIDEND_PAYOUT || this == WAGES;
    }
}
