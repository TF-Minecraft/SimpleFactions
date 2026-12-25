package net.tfminecraft.simplefactions.government.proposal;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.identity.Members;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.Material;
import java.util.ArrayList;
import java.util.List;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.utils.EconomicImpact;
import net.tfminecraft.simplefactions.utils.EconomicImpactService;
import net.tfminecraft.simplefactions.laws.CanHaveLaw;
import net.tfminecraft.simplefactions.laws.LawGroup;

import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.resolution.CouncilPeaceQueries;
import net.tfminecraft.simplefactions.government.Government;
import net.tfminecraft.simplefactions.government.movement.Action;
import net.tfminecraft.simplefactions.government.movement.PoliticalAction;
import net.tfminecraft.simplefactions.government.movement.cause.Cause;
import net.tfminecraft.simplefactions.laws.Law;

public class Proposal {
    private Government gov;
    private String proposer;

    private Law law;
    private TaxLawChange tax;
    private FeeChange fee;
    private PoliticalAction action;
    private String target;

    public Proposal(String proposer, Government gov) {
        this.gov = gov;
        this.proposer = proposer;
    }

    public String getProposer() {
        return proposer;
    }

    public void apply(Cause cause) {
        if (isLawProposal()) {
            // The group may have been switched by a coup, war or movement since this was proposed.
            // Movements (cause != null) override the lock.
            if (cause == null && CanHaveLaw.lockReason(gov.getFaction(), law, System.currentTimeMillis()) != null) {
                return;
            }
            LawGroup group = gov.getFaction().getLawHandler().getGroup(law.getGroup());
            gov.getFaction().applyLaw(law, group);
        } else if (isTaxProposal()) {
            TaxTarget target = tax.getTarget();
            gov.getFaction().getTaxHandler().setTaxRate(target, tax.getId(), tax.getNewTax());
        } else if (isFeeProposal()) {
            gov.getFaction().getVehicleFeeHandler().setRate(fee.getKind(), fee.getVehicleTypeId(), fee.getNewRate());
        } else if (isPoliticalActionProposal()) {
            gov.getFaction().applyPoliticalAction(cause, this);
        }
    }

    public void tick() {
        //checking if target is still valid
        if(hasTarget()) {
            if (!checkTarget()) {
                target = null;
            }
        }
    }

    public boolean checkTarget() {
        if (!needsTarget()) return true;
        if (target == null) return false;
        // For CHANGE_LEADER, target must be a current member of the faction
        if (isPoliticalActionProposal() && action.getAction() == Action.CHANGE_LEADER) {
            Faction faction = gov.getFaction();
            return faction != null && faction.canBecomeLeader(target);
        }
        return CouncilPeaceQueries.isValidTarget(gov.getFaction(), target);
    }

    public boolean hasTarget() {
        return target != null;
    }

    public String getTarget() {
        return target;
    }

    public void setTarget(String target) {
        this.target = target;
    }

    public boolean needsTarget() {
        if (!isPoliticalActionProposal()) {
            return false;
        }
        Action kind = action.getAction();
        return kind == Action.CHANGE_LEADER || CouncilPeaceQueries.isWarEndAction(kind);
    }

    public boolean isLawProposal() {
        return law != null;
    }
    public Law getLaw() {
        return law;
    }
    public void setLawProposal(Law law) {
        this.law = law;
    }
    public boolean isTaxProposal() {
        return tax != null;
    }
    public TaxLawChange getTaxChange() {
        return tax;
    }
    public void setTaxProposal(TaxLawChange tax) {
        this.tax = tax;
    }
    public boolean isFeeProposal() {
        return fee != null;
    }
    public FeeChange getFeeChange() {
        return fee;
    }
    public void setFeeProposal(FeeChange fee) {
        this.fee = fee;
    }
    public boolean isPoliticalActionProposal() {
        return action != null;
    }
    public PoliticalAction getPoliticalAction() {
        if(action == null) {
            if(isLawProposal()) {
                return new PoliticalAction(Action.LAW_CHANGE);
            } else if(isTaxProposal() || isFeeProposal()) {
                // Vehicle fees are taxes as far as movements and civil wars are concerned.
                return new PoliticalAction(Action.TAX_CHANGE);
            }
        }
        return action;
    }
    public void setPoliticalActionProposal(PoliticalAction action) {
        this.action = action;
    }

    public boolean affectsEconomy() {
        if (isLawProposal()) {
            return law.affectsEconomy();
        } else if (isTaxProposal()) {
            return true;
        } else if (isPoliticalActionProposal()) {
            return false;
        }
        return false;
    }

    public ItemStack getAsBook() {
        return getAsBook(null);
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack getAsBook(Player p) {
        ItemStack item = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta meta = (BookMeta) item.getItemMeta();

        String title = isLawProposal() ? "Law Proposal" : isTaxProposal() ? "Tax Proposal"
                : isFeeProposal() ? "Fee Proposal" : "Political Action Proposal";
        if (title.length() > 32) title = title.substring(0, 32);
        meta.setTitle(title);
        meta.setAuthor(Members.display(proposer));

        Faction f = gov != null ? gov.getFaction() : null;

        // First page: basic info
        List<String> first = new ArrayList<>();
        MenuText.addToPage(first, isLawProposal() ? "menu.proposal.law-name" : isTaxProposal() ? "menu.proposal.tax-name"
                : isFeeProposal() ? "menu.proposal.fee-name" : "menu.proposal.political-action-name");
        first.add("");
        MenuText.addToPage(first, "menu.proposal.by", "member", Texts.name(Members.display(proposer)));

        if (isLawProposal() && law != null) {
            LawGroup group = f != null ? f.getLawHandler().getGroup(law.getGroup()) : null;
            String groupName = group != null ? group.getName() : (law.getGroup() != null ? law.getGroup() : "unknown");
            MenuText.addToPage(first, "menu.proposal.group", "group", MenuText.coloured(groupName));
            if (group != null && group.getCurrent() != null) {
                MenuText.addToPage(first, "menu.proposal.law", "old", MenuText.coloured(group.getCurrent().getName()),
                        "new", MenuText.coloured(law.getName()));
            } else {
                MenuText.addToPage(first, "menu.proposal.law-only", "law", MenuText.coloured(law.getName()));
            }
        } else if (isTaxProposal() && tax != null) {
            TaxTarget target = tax.getTarget();
            String name = target != null ? target.getDisplayName() : MenuText.word("menu.unknown");
            String type = null;
            if (target == TaxTarget.GUILD_ID) {
                name = tax.getId() != null ? tax.getId() : name;
            } else if (target == TaxTarget.VASSAL_ID) {
                name = tax.getId() != null ? tax.getId() : name;
                type = "menu.proposal.vassal";
            } else if (target == TaxTarget.TARIFF_ID) {
                name = tax.getId() != null ? tax.getId() : name;
                type = "menu.proposal.tariff";
            }

            String oldRate = "";
            if (f != null) {
                if (target == TaxTarget.GUILD_ID || target == TaxTarget.VASSAL_ID || target == TaxTarget.TARIFF_ID) {
                    double rate = f.getTaxRate(target, tax.getId(), false);
                    if (rate == -1.0) oldRate = String.valueOf(f.getTaxRate(target, null, false));
                    else oldRate = String.valueOf(rate);
                } else {
                    oldRate = String.valueOf(f.getTaxRate(target, null, false));
                }
            }

            if (type == null) MenuText.addToPage(first, "menu.proposal.target", "target", name);
            else MenuText.addToPage(first, "menu.proposal.target-type", "target", name, "type", MenuText.word(type));
            MenuText.addToPage(first, "menu.proposal.change", "old", oldRate, "new", tax.getNewTax());
            if (f != null && (target == TaxTarget.GUILD_ID || target == TaxTarget.VASSAL_ID || target == TaxTarget.TARIFF_ID)) {
                double baseRate = f.getTaxRate(target, null, false);
                MenuText.addToPage(first, "menu.proposal.base-rate", "rate", baseRate);
            }
        } else if (isFeeProposal()) {
            FeeProposalText.addToPage(first, f, fee);
        } else if(isPoliticalActionProposal()) {
            Action action = getPoliticalAction().getAction();
            MenuText.addToPage(first, "menu.proposal.action", "action", action.getDisplay());
            switch(action) {
                case CHANGE_LEADER:
                if (hasTarget()) MenuText.addToPage(first, "menu.proposal.leader", "leader", Texts.name(Members.display(target)));
                else MenuText.addToPage(first, "menu.proposal.no-leader");
                    break;
                case WHITE_PEACE:
                case SURRENDER:
                addWarTarget(first);
                    break;
                case DISSOLVE:
                MenuText.addToPage(first, "menu.proposal.dissolve");
                    break;
                case INDEPENDENCE:
                MenuText.addToPage(first, "menu.proposal.independence");
                    break;
                case USURP:
                MenuText.addToPage(first, "menu.proposal.usurp");
                    break;
                case NATIONHOOD:
                MenuText.addToPage(first, "menu.proposal.nationhood");
                    break;
                case SNAP_ELECTIONS:
                MenuText.addToPage(first, "menu.proposal.snap-elections");
                    break;
                //handled outside or none
                case TAX_CHANGE:
                case LAW_CHANGE:
                case NONE:
                default:
                    break;
            }
        }

        // Second page: economic impact (if available)
        List<String> econ = new ArrayList<>();
        if (affectsEconomy() && p != null && f != null) {
            if (isLawProposal() && law != null) {
                LawGroup group = f.getLawHandler().getGroup(law.getGroup());
                EconomicImpact.applyEconomicChange(econ, p, f, group, law, true, meta, true);
            } else if (isTaxProposal() && tax != null) {
                TaxTarget target = tax.getTarget();
                if (target == TaxTarget.TARIFFS || target == TaxTarget.TARIFF_ID) {
                    EconomicImpact.applyTariffImpact(econ, p, f, tax.getId(), tax.getNewTax(), true, meta, true);
                } else {
                    EconomicImpact.applyTaxImpact(econ, p, f, target, tax.getId(), tax.getNewTax(), true, meta, true);
                }
            }
        } else if (affectsEconomy()) {
            MenuText.addToPage(econ, "menu.proposal.no-preview");
        }

        List<String> pages = new ArrayList<>();
        pages.add(String.join("\n", first));
        if (!econ.isEmpty()) pages.add(String.join("\n", econ));

        meta.setPages(pages);
        item.setItemMeta(meta);
        EconomicImpactService.bindBook(item.getItemMeta(), item);
        return item;
    }

    private void addWarTarget(List<String> page) {
        War war = hasTarget() ? CouncilPeaceQueries.warFromTarget(target) : null;
        if (war != null) MenuText.addToPage(page, "menu.proposal.war", "war", Texts.name(war.getName()));
        else MenuText.addToPage(page, hasTarget() ? "menu.proposal.invalid-war" : "menu.proposal.no-war");
    }
}
