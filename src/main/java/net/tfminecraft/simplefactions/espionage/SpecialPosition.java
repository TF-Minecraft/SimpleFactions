package net.tfminecraft.simplefactions.espionage;

import net.tfminecraft.simplefactions.messages.MenuText;

/** Offices are independent of membership, guild leadership, and council seats. */
public enum SpecialPosition {
    SPYMASTER("Spymaster", "menu.espionage.office.spymaster");

    /** How saved unrest names the office; never changes. */
    private final String saved;
    private final String label;
    SpecialPosition(String saved, String label) { this.saved = saved; this.label = label; }
    public String saved() { return saved; }
    public String label() { return MenuText.word(label); }
    /** The label of an office that a report saved. */
    static String labelOf(String saved) {
        for (var office : values()) if (office.saved.equals(saved)) return office.label();
        return saved;
    }
}
