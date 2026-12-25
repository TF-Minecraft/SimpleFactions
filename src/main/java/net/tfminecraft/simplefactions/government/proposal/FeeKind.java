package net.tfminecraft.simplefactions.government.proposal;

import net.tfminecraft.simplefactions.enums.Brackets;
import net.tfminecraft.simplefactions.enums.Rules;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.utils.Formatter;

/**
 * The charges in the vehicle tax law group. Every one is priced off the vehicle's
 * daily upkeep: the tax as a percentage paid each day, the fees as a multiple paid once.
 */
public enum FeeKind {
    VEHICLE_TAX("menu.fee-kind.vehicle-tax", Brackets.VEHICLE_TAX, Rules.VEHICLE_TAX, true),
    REGISTRATION_FEE("menu.fee-kind.registration-fee", Brackets.REGISTRATION_FEE, Rules.REGISTRATION_FEE, false),
    TRANSFER_FEE("menu.fee-kind.transfer-fee", Brackets.TRANSFER_FEE, Rules.TRANSFER_FEE, false);

    private final String key;
    private final Brackets bracket;
    private final Rules rule;
    private final boolean percent;

    FeeKind(String key, Brackets bracket, Rules rule, boolean percent) {
        this.key = key;
        this.bracket = bracket;
        this.rule = rule;
        this.percent = percent;
    }

    public String getDisplayName() {
        return MenuText.word(key);
    }

    /** The name in session reports, which are kept and never change. */
    public String getReportName() {
        return Texts.shipped(key);
    }

    public Brackets getBracket() {
        return bracket;
    }

    public Rules getRule() {
        return rule;
    }

    /** True when the rate is a percentage of upkeep, false when it is a multiple of it. */
    public boolean isPercent() {
        return percent;
    }

    /** The denars charged for a vehicle with this daily upkeep at this rate. */
    public double amount(double rate, double upkeep) {
        if (rate <= 0.0 || upkeep <= 0.0) {
            return 0.0;
        }
        return Formatter.formatDouble(percent ? upkeep * rate / 100.0 : upkeep * rate);
    }

    /** "12.5%" for the tax, "1.5x upkeep" for the fees. */
    public String formatRate(double rate) {
        return MenuText.word(percent ? "menu.fee-kind.rate-percent" : "menu.fee-kind.rate-multiple", "rate", rate);
    }

    /** {@link #formatRate} in session reports, which are kept and never change. */
    public String reportRate(double rate) {
        return percent ? rate + "%" : rate + "x upkeep";
    }

    public static FeeKind fromBracket(Brackets bracket) {
        for (FeeKind kind : values()) {
            if (kind.bracket == bracket) {
                return kind;
            }
        }
        return null;
    }

    public static FeeKind fromRule(Rules rule) {
        for (FeeKind kind : values()) {
            if (kind.rule == rule) {
                return kind;
            }
        }
        return null;
    }
}
