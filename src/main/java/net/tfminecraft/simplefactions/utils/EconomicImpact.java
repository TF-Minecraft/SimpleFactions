package net.tfminecraft.simplefactions.utils;

import net.tfminecraft.simplefactions.identity.Members;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.ItemMeta;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.diplomacy.RelationType;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.income.EconomicPreview;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.government.proposal.TaxTarget;
import net.tfminecraft.simplefactions.laws.Law;
import net.tfminecraft.simplefactions.laws.LawGroup;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;

public class EconomicImpact {
    public static void applyEconomicChange(List<String> lore, Player p, Faction f, LawGroup group, Law law) {
        applyEconomicChange(lore, p, f, group, law, false, null, false);
    }

    public static void applyEconomicChange(List<String> lore, Player p, Faction f, LawGroup group, Law law, boolean shortForm) {
        applyEconomicChange(lore, p, f, group, law, shortForm, null, false);
    }

    public static void applyEconomicChange(
            List<String> lore, Player p, Faction f, LawGroup group, Law law,
            boolean shortForm, ItemMeta meta, boolean book) {
        Guild us = viewer(p);
        if (us == null) {
            return;
        }
        if (defer(lore, p, us, shortForm, meta, book, prepared -> EconomicPreview.law(prepared, f, group, law))) {
            return;
        }
        write(lore, SimpleFactions.getInstance().getProvinceManager().previewLawIncomeExact(f, group, law), us, shortForm);
    }

    public static void applyTaxImpact(List<String> lore, Player p, Faction f, TaxTarget target, String id, double rate) {
        applyTaxImpact(lore, p, f, target, id, rate, false, null, false);
    }

    public static void applyTaxImpact(List<String> lore, Player p, Faction f, TaxTarget target, String id, double rate, boolean shortForm) {
        applyTaxImpact(lore, p, f, target, id, rate, shortForm, null, false);
    }

    public static void applyTaxImpact(
            List<String> lore, Player p, Faction f, TaxTarget target, String id, double rate,
            boolean shortForm, ItemMeta meta, boolean book) {
        Guild us = viewer(p);
        if (us == null) {
            return;
        }
        if (defer(lore, p, us, shortForm, meta, book, prepared -> EconomicPreview.tax(f, target, id, rate))) {
            return;
        }
        write(lore, f.getTaxHandler().getTaxChangeEffects(target, id, rate), us, shortForm);
    }

    public static void applyTariffImpact(List<String> lore, Player p, Faction f, String targetId, double newTariffRate) {
        applyTariffImpact(lore, p, f, targetId, newTariffRate, false, null, false);
    }

    public static void applyTariffImpact(List<String> lore, Player p, Faction f, String targetId, double newTariffRate, boolean shortForm) {
        applyTariffImpact(lore, p, f, targetId, newTariffRate, shortForm, null, false);
    }

    public static void applyTariffImpact(
            List<String> lore, Player p, Faction f, String targetId, double newTariffRate,
            boolean shortForm, ItemMeta meta, boolean book) {
        Guild us = viewer(p);
        if (us == null) {
            return;
        }
        if (defer(lore, p, us, shortForm, meta, book,
                prepared -> EconomicPreview.copyOf(prepared).previewTariffRateChange(f, targetId, newTariffRate))) {
            return;
        }
        write(lore, SimpleFactions.getInstance().getProvinceManager().previewTariffRateChange(f, targetId, newTariffRate), us, shortForm);
    }

    public static void applyFavourRepressChange(List<String> lore, Player p, Faction f, Guild g, boolean favour) {
        applyFavourRepressChange(lore, p, f, g, favour, false, null, false);
    }

    public static void applyFavourRepressChange(List<String> lore, Player p, Faction f, Guild g, boolean favour, boolean shortForm) {
        applyFavourRepressChange(lore, p, f, g, favour, shortForm, null, false);
    }

    public static void applyFavourRepressChange(
            List<String> lore, Player p, Faction f, Guild g, boolean favour,
            boolean shortForm, ItemMeta meta, boolean book) {
        Guild us = viewer(p);
        if (us == null) {
            return;
        }
        if (defer(lore, p, us, shortForm, meta, book, prepared -> EconomicPreview.favour(prepared, g, favour))) {
            return;
        }
        write(lore, SimpleFactions.getInstance().getProvinceManager().previewFavourRepressIncomeExact(f, g, favour), us, shortForm);
    }

    public static void applyTradeAgreementChange(List<String> lore, Player p, Faction origin, Faction target, RelationType agreement) {
        applyTradeAgreementChange(lore, p, origin, target, agreement, false, null, false);
    }

    public static void applyTradeAgreementChange(
            List<String> lore, Player p, Faction origin, Faction target, RelationType agreement, boolean shortForm) {
        applyTradeAgreementChange(lore, p, origin, target, agreement, shortForm, null, false);
    }

    public static void applyTradeAgreementChange(
            List<String> lore, Player p, Faction origin, Faction target, RelationType agreement,
            boolean shortForm, ItemMeta meta, boolean book) {
        Guild us = viewer(p);
        if (us == null) {
            return;
        }
        if (defer(lore, p, us, shortForm, meta, book,
                prepared -> EconomicPreview.trade(prepared, origin, target, agreement))) {
            return;
        }
        write(lore, SimpleFactions.getInstance().getProvinceManager()
                .previewTradeAgreementIncomeExact(origin, target, agreement), us, shortForm);
    }

    private static Guild viewer(Player player) {
        if (player == null) {
            return null;
        }
        return FactionManager.getGuildByMember(Members.key(player));
    }

    private static boolean defer(
            List<String> lore,
            Player player,
            Guild viewer,
            boolean shortForm,
            ItemMeta meta,
            boolean book,
            EconomicImpactService.Calculator calculator) {
        if (meta == null || SimpleFactions.plugin == null || !SimpleFactions.plugin.isEnabled()) {
            return false;
        }
        int from = lore.size();
        if (shortForm) MenuText.addToPage(lore, "menu.impact.calculating");
        else MenuText.add(lore, "menu.impact.calculating");
        EconomicImpactService.enqueue(player, meta, viewer, shortForm, book, from, lore.size(), calculator);
        return true;
    }

    static List<String> unavailable(boolean book) {
        List<String> lore = new ArrayList<>();
        if (book) MenuText.addToPage(lore, "menu.impact.unavailable");
        else MenuText.add(lore, "menu.impact.unavailable");
        return lore;
    }

    /** The short form is the page of a book: other wording, and the colours for a light background. */
    static void write(List<String> lore, Map<Guild, Double> deltas, Guild us, boolean shortForm) {
        if (shortForm) MenuText.addToPage(lore, "menu.impact.book.header");
        else MenuText.add(lore, "menu.impact.header");

        // ---- Our guild first ----
        Double ourDelta = deltas.get(us);
        if (ourDelta != null && Math.abs(ourDelta) > 0) {
            boolean gain = ourDelta > 0;
            Object[] values = {"guild", Texts.name(us.getName()), "amount", String.format("%.2f", ourDelta)};
            if (shortForm) MenuText.addToPage(lore, gain ? "menu.impact.book.gain" : "menu.impact.book.loss", values);
            else MenuText.add(lore, gain ? "menu.impact.own-gain" : "menu.impact.own-loss", values);
        }
        lore.add("");
        if (shortForm) MenuText.addToPage(lore, "menu.impact.book.others-header");
        else MenuText.add(lore, "menu.impact.others-header");
        // ---- Other most impacted guilds ----
        deltas.entrySet().stream()
            .filter(e -> !e.getKey().equals(us))
            .filter(e -> Math.abs(e.getValue()) > 0)
            .sorted((a, b) ->
                Double.compare(Math.abs(b.getValue()), Math.abs(a.getValue()))
            )
            .limit(5)
            .forEach(e -> {
                boolean gain = e.getValue() > 0;
                String amount = String.format("%.2f", e.getValue());
                if (shortForm) MenuText.addToPage(lore, gain ? "menu.impact.book.gain" : "menu.impact.book.loss",
                        "guild", Texts.name(e.getKey().getName()), "amount", amount);
                else MenuText.add(lore, gain ? "menu.impact.gain" : "menu.impact.loss",
                        "guild", Texts.name(e.getKey().getName()), "faction", Texts.name(e.getKey().getFaction().getName()), "amount", amount);
            });

        if (deltas.values().stream().allMatch(v -> Math.abs(v) == 0)) {
            if (shortForm) MenuText.addToPage(lore, "menu.impact.book.no-change");
            else MenuText.add(lore, "menu.impact.no-change");
        }
    }
}
