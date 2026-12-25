package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.managers.FactionManager;

final class LedgerDayCountdown {
    private LedgerDayCountdown() {}

    // Snapshot when the item is built; no scheduled refresh or income projection.
    static String loreLine() {
        // Round up so the final partial minute does not read as an already-due reset.
        int minutes = (FactionManager.getSecondsUntilNewDay() + 59) / 60;
        return MenuText.text("menu.ledger.new-day", "time", minutes / 60 + "h " + minutes % 60 + "m");
    }
}
