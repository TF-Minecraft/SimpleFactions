package net.tfminecraft.simplefactions.government.proposal;

import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;

public enum TaxTarget {
    CITIZENS("menu.tax.target.citizens"),
    GUILDS("menu.tax.target.guilds"),
    VASSALS("menu.tax.target.vassals"),
    DIVIDENDS("menu.tax.target.dividends"),
    TARIFFS("menu.tax.target.tariffs"),
    TARIFF_ID("menu.tax.target.tariff-specific"),
    GUILD_ID("menu.tax.target.guild-specific"),
    VASSAL_ID("menu.tax.target.vassal-specific");
    //If you expand this you need to change the GUI size

    private final String key;

    TaxTarget(String key) {
        this.key = key;
    }

    public String getDisplayName() {
        return MenuText.word(key);
    }

    /** The name in session reports, which are kept and never change. */
    public String getReportName() {
        return Texts.shipped(key);
    }
}