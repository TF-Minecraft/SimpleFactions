package net.tfminecraft.simplefactions.utils;

import java.util.List;
import java.util.Map;

import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.ItemMeta;

import net.tfminecraft.simplefactions.army.Regiment;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.objects.Bracket;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.FactionModifier;
import net.tfminecraft.simplefactions.enums.Brackets;
import net.tfminecraft.simplefactions.enums.Region;
import net.tfminecraft.simplefactions.enums.Rules;
import net.tfminecraft.simplefactions.enums.Scope;
import net.tfminecraft.simplefactions.government.movement.Action;
import net.tfminecraft.simplefactions.government.proposal.FeeProposalText;
import net.tfminecraft.simplefactions.government.proposal.Proposal;
import net.tfminecraft.simplefactions.government.proposal.TaxLawChange;
import net.tfminecraft.simplefactions.government.proposal.TaxTarget;
import net.tfminecraft.simplefactions.laws.Law;
import net.tfminecraft.simplefactions.laws.LawEffect;
import net.tfminecraft.simplefactions.laws.LawGroup;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;

public class LoreWriter {

    public static void applyProposalLore(Proposal proposal, List<String> lore, Player p, Faction f, ItemMeta meta) {
        if(proposal.isLawProposal()) {
            Law law = proposal.getLaw();
            LawGroup group = f.getLawHandler().getGroup(law.getGroup());
            MenuText.add(lore, "menu.proposal.group", "group", MenuText.coloured(group.getName()));
            MenuText.add(lore, "menu.proposal.law", "old", MenuText.coloured(group.getCurrent().getName()),
                    "new", MenuText.coloured(law.getName()));
            // ---- Economic preview ----
            if (law.affectsEconomy()) {
                EconomicImpact.applyEconomicChange(lore, p, f, group, law, false, meta, false);
            }
        } else if(proposal.isTaxProposal()) {
            TaxLawChange taxChange = proposal.getTaxChange();
            TaxTarget target = taxChange.getTarget();
            String name = "";
            String type = "";
            if(target == TaxTarget.GUILD_ID) {
                Guild guild = FactionManager.getGuildByString(taxChange.getId());
                if (guild == null) {
                    unavailableTaxTarget(lore, taxChange.getId());
                    return;
                }
                name = guild.getName();
                type = guild.getType().getName();
            } else if(target == TaxTarget.VASSAL_ID || target == TaxTarget.TARIFF_ID) {
                Faction targetFaction = FactionManager.getByString(taxChange.getId());
                if (targetFaction == null) {
                    unavailableTaxTarget(lore, taxChange.getId());
                    return;
                }
                name = targetFaction.getName();
                type = target == TaxTarget.VASSAL_ID ? MenuText.text("menu.proposal.vassal") : MenuText.text("menu.proposal.tariff");
            } else {
                name = target.getDisplayName();
            }
            // getTaxRate already falls back to the general rate when no override exists.
            String oldRate = String.valueOf(f.getTaxRate(target, taxChange.getId(), false));
            double baseRate = f.getTaxRate(target, null, false);
            if (type.isEmpty()) MenuText.add(lore, "menu.proposal.target", "target", Texts.name(name));
            else MenuText.add(lore, "menu.proposal.target-type", "target", Texts.name(name), "type", MenuText.coloured(type));
            MenuText.add(lore, "menu.proposal.change", "old", oldRate, "new", taxChange.getNewTax());
            if(target == TaxTarget.GUILD_ID || target == TaxTarget.VASSAL_ID || target == TaxTarget.TARIFF_ID) {
                MenuText.add(lore, "menu.proposal.base-rate", "rate", baseRate);
            }
            if(target == TaxTarget.TARIFFS || target == TaxTarget.TARIFF_ID) {
                EconomicImpact.applyTariffImpact(lore, p, f, taxChange.getId(), taxChange.getNewTax(), false, meta, false);
            } else {
                EconomicImpact.applyTaxImpact(lore, p, f, target, taxChange.getId(), taxChange.getNewTax(), false, meta, false);
            }
        } else if(proposal.isFeeProposal()) {
            lore.addAll(FeeProposalText.lines(f, proposal.getFeeChange()));
        } else if(proposal.isPoliticalActionProposal()) {
            Action action = proposal.getPoliticalAction().getAction();
            MenuText.add(lore, "menu.proposal.action", "action", MenuText.coloured(action.getDisplay()));
            switch(action) {
                case CHANGE_LEADER:
                    if (proposal.hasTarget()) MenuText.add(lore, "menu.proposal.leader", "leader", Texts.name(Members.display(proposal.getTarget())));
                    else MenuText.add(lore, "menu.proposal.no-leader");
                    break;
                case WHITE_PEACE:
                    MenuText.add(lore, "menu.proposal.white-peace");
                    break;
                case SURRENDER:
                    MenuText.add(lore, "menu.proposal.surrender");
                    break;
                case DISSOLVE:
                    MenuText.add(lore, "menu.proposal.dissolve");
                    break;
                case INDEPENDENCE:
                    MenuText.add(lore, "menu.proposal.independence");
                    break;
                case USURP:
                    MenuText.add(lore, "menu.proposal.usurp");
                    break;
                case NATIONHOOD:
                    MenuText.add(lore, "menu.proposal.nationhood");
                    break;
                case SNAP_ELECTIONS:
                    MenuText.add(lore, "menu.proposal.snap-elections");
                    break;
                //handled outside or none
                case TAX_CHANGE:
                case LAW_CHANGE:
                case NONE:
                default:
                    break;
            }
        }
    }

    private static void unavailableTaxTarget(List<String> lore, String id) {
        MenuText.add(lore, "menu.proposal.target-gone", "id", id);
    }

    public static void writeEffect(Scope scope, LawEffect effect, List<String> lore) {
        writeEffect(scope, effect, lore, false);
    }

    /** What a law does for one scope; the size of the council is only shown where laws are compared. */
    public static void writeEffect(Scope scope, LawEffect effect, List<String> lore, boolean councilSize) {
        boolean factionScope = scope == Scope.FACTION;
        // Scope header
        if (!factionScope) {
            MenuText.add(lore, "menu.law-effect.scope", "scope", scope.getDisplay());
        }

        String indent = factionScope ? "  " : "    ";

        if (councilSize && effect.affectsCouncilSize()) {
            MenuText.add(lore, "menu.law-effect.council-size", "indent", indent, "size", effect.getCouncilSize());
        }

        // ---- Rules ----
        if (effect.hasRules()) {
            for (Map.Entry<Rules, Boolean> ruleEntry : effect.getRules().entrySet()) {

                Rules rule = ruleEntry.getKey();
                boolean value = ruleEntry.getValue();

                MenuText.add(lore, value ? "menu.law-effect.allowed" : "menu.law-effect.not-allowed", "indent", indent, "rule", rule.getDisplay());
            }
        }

        // ---- Brackets ----
        if (effect.hasBrackets()) {
            for (Map.Entry<Brackets, Bracket> bracketEntry
                    : effect.getBrackets().entrySet()) {

                Brackets type = bracketEntry.getKey();
                Bracket bracket = bracketEntry.getValue();

                MenuText.add(lore, "menu.law-effect.bracket", "indent", indent, "tax", type.getDisplay(),
                        "range", MenuText.coloured(bracket.getString()));
            }
        }

        // ---- Regiments ----
        if (effect.hasRegiments()) {
            for (Map.Entry<Regiment, Integer> regimentEntry
                    : effect.getRegiments().entrySet()) {

                Regiment reg = regimentEntry.getKey();
                int amount = regimentEntry.getValue();

                MenuText.add(lore, "menu.law-effect.free-regiments", "indent", indent,
                        "regiment", MenuText.coloured(reg.getName()), "amount", amount);
            }
        }

        // ---- Global modifiers ----
        if (effect.hasGlobalModifiers()) {
            for (FactionModifier mod : effect.getGlobalModifiers()) {
                effect(lore, indent, mod.getString());
            }
        }

        // ---- Region modifiers ----
        if (effect.hasRegionModifiers()) {
            for (Map.Entry<Region, List<FactionModifier>> regionEntry
                    : effect.getRegionModifiers().entrySet()) {

                Region region = regionEntry.getKey();

                MenuText.add(lore, "menu.law-effect.region", "indent", indent, "region", region.getDisplay());

                for (FactionModifier mod : regionEntry.getValue()) {
                    effect(lore, indent + "  ", mod.getString(null, region));
                }
            }
        }
    }

    private static void effect(List<String> lore, String indent, String text) {
        MenuText.add(lore, "menu.law-effect.modifier", "indent", indent, "effect", MenuText.coloured(text));
    }
}
