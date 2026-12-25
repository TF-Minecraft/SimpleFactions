package net.tfminecraft.simplefactions.espionage;

import java.util.List;
import java.util.Map;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.income.Cashflow;
import net.tfminecraft.simplefactions.messages.MenuText;

/** Financial estimates are captured with the daily report, never read live in foreign menus. */
public final class IntelligenceLedger {
    private IntelligenceLedger() {}
    public static String key(Guild guild, String metric) { return "Guild:" + guild.getId() + ":" + metric; }

    static void capture(Map<String, Double> values, Guild guild) {
        double income = 0, expenses = 0;
        for (Cashflow flow : Cashflow.values()) {
            double value = guild.getLedger().getIncome(flow);
            values.put(key(guild, "Cashflow:" + flow.name()), value);
            income += Math.max(0, value);
            expenses += Math.max(0, -value);
        }
        values.put(key(guild, "Income total"), income);
        values.put(key(guild, "Expense total"), expenses);
        if (!guild.isBase()) {
            values.put(key(guild, "Dividend rate"), guild.getDividendPercent());
            var dividends = guild.getLedger().getDividendBreakdown();
            values.put(key(guild, "Dividend pool"), dividends.pool());
            values.put(key(guild, "Dividend tax"), dividends.tax());
            values.put(key(guild, "Dividend per member"), dividends.perMember());
        }
    }

    public static String value(IntelligenceReport report, Guild guild, String metric, String units) {
        var range = report == null ? null : report.estimate(key(guild, metric));
        if (range == null) return MenuText.text("menu.unknown");
        boolean bad = range.midpoint() < 0 || metric.equals("Expense total") || metric.equals("Dividend tax");
        return MenuText.text(bad ? "menu.value.bad" : "menu.value.good", "value", range.display() + units);
    }

    public static List<String> summary(IntelligenceReport report, Guild guild) {
        var lore = new java.util.ArrayList<>(MenuText.lines("menu.ledger.about"));
        lore.add("");
        MenuText.add(lore, "menu.ledger.income-header");
        cashflowLines(lore, report, guild, false);
        total(lore, report, guild, "Income total");
        lore.add(""); MenuText.add(lore, "menu.ledger.expenses-header");
        cashflowLines(lore, report, guild, true);
        total(lore, report, guild, "Expense total");
        lore.add(""); MenuText.add(lore, "menu.ledger.net-header");
        total(lore, report, guild, "Income");
        lore.add(""); MenuText.click(lore, "menu.click.inspect-accounts");
        return lore;
    }

    private static void total(List<String> lore, IntelligenceReport report, Guild guild, String metric) {
        MenuText.add(lore, "menu.ledger.total", "total", MenuText.coloured(value(report, guild, metric, "d/day")));
    }

    private static void cashflowLines(List<String> lore, IntelligenceReport report, Guild guild, boolean expenses) {
        if (report == null) return;
        for (Cashflow flow : Cashflow.values()) {
            String metric = "Cashflow:" + flow.name();
            var range = report.estimate(key(guild, metric));
            if (range != null && (expenses ? range.upper() < 0 : range.lower() > 0))
                MenuText.add(lore, "menu.ledger.reported-line", "source", MenuText.coloured(flow.getDisplay()),
                        "amount", MenuText.coloured(value(report, guild, metric, "d/day")));
        }
    }
}
