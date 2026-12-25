package net.tfminecraft.simplefactions.guild.income;

import net.tfminecraft.simplefactions.messages.MenuText;

public enum Cashflow {

    // Taxes – redistribution only
    GUILDS("menu.cashflow.guilds", false, true),
    GUILD_PAYMENTS("menu.cashflow.guilds", false, false),
    DIVIDENDS("menu.cashflow.dividends", false, true),
    DIVIDEND_PAYMENT("menu.cashflow.dividends", false, false),
    DIVIDEND_PAYOUT("menu.cashflow.dividend-payout", false, false),
    VASSALS("menu.cashflow.vassals", false, true),
    CITIZENS("menu.cashflow.citizens", false, true),
    TARIFF_PAYMENTS("menu.cashflow.tariff-payments", false, false),
    TARIFFS("menu.cashflow.tariff-payments", false, true),
    LOAN_PAYMENTS("menu.cashflow.loan-payments", false, false),
    LOANS("menu.cashflow.loan-payments", false, false),
    INTEREST_PAYMENTS("menu.cashflow.interest-payments", false, false),
    INTEREST("menu.cashflow.interest", false, true),
    TRIBUTE_PAYMENTS("menu.cashflow.tribute-payments", false, false),
    TRIBUTES("menu.cashflow.tribute-payments", false, true),
    // Voluntary gift to the realm. Not gross income: the denars were already taxed where they were earned.
    DONATION_PAYMENTS("menu.cashflow.donation-payments", false, false),
    DONATIONS("menu.cashflow.donation-payments", false, false),
    OVERLORD_TAX("menu.cashflow.overlord-tax", false, false),
    WAR_REPARATIONS("menu.cashflow.war-reparations", false, true),
    WAR_REPARATIONS_PAYMENT("menu.cashflow.war-reparations", false, false),

    // Mercenary contracts - absolute denars accrued onto contracts, never a share of income
    MERCENARY_CONTRACT("menu.cashflow.mercenary-contract", false, true),
    MERCENARY_PAYMENTS("menu.cashflow.mercenary-contract", false, false),
    REFUNDS("menu.cashflow.refunds", false, false),
    REFUND_PAYMENTS("menu.cashflow.refunds", false, false),
    WAGE_PAYMENTS("menu.cashflow.wage-payments", false, false),

    // Won off players at guild tables, and already banked by the games plugin when the round
    // ended. Not money creation: it moves denars from players to the guild.
    GAMBLING("menu.cashflow.gambling", false, true),

    // Vehicle tax and fees paid by members from their personal banks, banked as they are
    // charged. Not money creation: it moves denars from players to the faction.
    VEHICLE_FEES("menu.cashflow.vehicle-fees", false, false),

    // Money creation
    TRADE("menu.cashflow.trade", true, true),

    // Money sinks
    TRADE_UPKEEP("menu.cashflow.trade-upkeep", true, false),
    UPGRADES_UPKEEP("menu.cashflow.upgrades-upkeep", true, false),
    PENALTIES("menu.cashflow.penalties", true, false),
    INSTALLATIONS("menu.cashflow.installations", true, false),
    VEHICLE_UPKEEP("menu.cashflow.vehicle-upkeep", true, false),
    MILITARY_UPKEEP("menu.cashflow.military-upkeep", true, false),
    NODES("menu.cashflow.nodes", true, false),
    DONATION_FEE("menu.cashflow.donation-fee", true, false);

    private final String key;
    private final boolean affectsInflation;
    private final boolean grossCounted;

    Cashflow(String key, boolean affectsInflation, boolean grossCounted) {
        this.key = key;
        this.affectsInflation = affectsInflation;
        this.grossCounted = grossCounted;
    }

    public String getDisplay() {
        return MenuText.text(key);
    }

    public boolean affectsInflation() {
        return affectsInflation;
    }

    public boolean isGrossCounted() {
        return grossCounted;
    }
}
