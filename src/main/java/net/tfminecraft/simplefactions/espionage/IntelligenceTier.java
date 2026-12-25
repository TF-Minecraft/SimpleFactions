package net.tfminecraft.simplefactions.espionage;

import java.util.Locale;
import net.tfminecraft.simplefactions.messages.MenuText;

/** Stable identifiers for saved reports and configurable disclosure rules. */
public enum IntelligenceTier {
    UNKNOWN("Botched report", "menu.espionage.tier.unknown"), RUMOURS("Rumours", "menu.espionage.tier.rumours"),
    BROAD("Broad estimates", "menu.espionage.tier.broad"), RELIABLE("Reliable estimates", "menu.espionage.tier.reliable"),
    DETAILED("Detailed estimates", "menu.espionage.tier.detailed");

    /** How older reports saved the tier; never changes. */
    private final String saved;
    private final String label;
    IntelligenceTier(String saved, String label) { this.saved = saved; this.label = label; }
    public String saved() { return saved; }
    public String label() { return MenuText.word(label); }
    public String key() { return name().toLowerCase(Locale.ROOT); }
    public static IntelligenceTier parse(String value) {
        for (var tier : values())
            if (tier.name().equalsIgnoreCase(value) || tier.saved.equalsIgnoreCase(value)) return tier;
        return UNKNOWN; // Invalid or legacy Hidden values never disclose information.
    }
}
