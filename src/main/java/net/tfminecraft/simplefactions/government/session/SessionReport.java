package net.tfminecraft.simplefactions.government.session;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.government.proposal.Proposal;
import net.tfminecraft.simplefactions.government.proposal.FeeChange;
import net.tfminecraft.simplefactions.government.proposal.TaxLawChange;
import net.tfminecraft.simplefactions.government.proposal.TaxTarget;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.laws.Law;
import net.tfminecraft.simplefactions.laws.LawGroup;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.guild.Guild;

public class SessionReport {
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private static class ProposalResult {
        Proposal proposal;
        VoteResult result;
        int yay, nay, abstain;

        ProposalResult(Proposal proposal, VoteResult result, int yay, int nay, int abstain) {
            this.proposal = proposal;
            this.result = result;
            this.yay = yay;
            this.nay = nay;
            this.abstain = abstain;
        }
    }

    private List<ProposalResult> results = new ArrayList<>();
    private String leaderName;
    private Faction faction;

    public SessionReport(String leaderName, Faction faction) {
        this.leaderName = leaderName;
        this.faction = faction;
    }

    public void addResult(Proposal proposal, VoteResult result, int yay, int nay, int abstain) {
        results.add(new ProposalResult(proposal, result, yay, nay, abstain));
    }

    private static String plainName(String text) {
        return text == null ? "" : PLAIN.serialize(MenuText.coloured(text));
    }

    // Keep the book's own name and title; pages use Adventure components from shipped texts.
    @SuppressWarnings("deprecation")
    public ItemStack generateReportBook() {
        ItemStack item = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta meta = (BookMeta) item.getItemMeta();

        // Format date: dd/mm/yyyy
        Calendar cal = Calendar.getInstance();
        int day = cal.get(Calendar.DAY_OF_MONTH);
        int month = cal.get(Calendar.MONTH) + 1;
        String dateStr = String.format("%02d/%02d/" + Cache.baseYear, day, month);
        meta.setDisplayName(StringFormatter.formatHex("#68ab6fCouncil Session #819483" + dateStr)); // style-ok: keep book's own name and title
        meta.setTitle(StringFormatter.formatHex("#68ab6fCouncil Session #819483" + dateStr)); // style-ok: keep book's own name and title
        meta.setAuthor(faction.getRulerTitle() + " " + leaderName);

        int passed = 0, failed = 0, tied = 0;
        for (ProposalResult pr : results) {
            if (pr.result == VoteResult.PASSED) passed++;
            else if (pr.result == VoteResult.FAILED) failed++;
            else if (pr.result == VoteResult.TIE) tied++;
        }

        List<Component> pages = new ArrayList<>();
        pages.add(Texts.shippedLight("session.report.title-page",
                "date", dateStr, "total", results.size(),
                "passed", passed, "failed", failed, "tied", tied));

        int proposalNum = 1;
        String unknown = Texts.shipped("session.report.unknown");
        for (ProposalResult pr : results) {
            String outcomeKey = pr.result == VoteResult.PASSED ? "session.report.outcome-passed"
                    : pr.result == VoteResult.FAILED ? "session.report.outcome-failed"
                    : "session.report.outcome-tied";
            Component heading = Texts.shippedLight("session.report.proposal-heading",
                    "number", proposalNum, "outcome", Texts.shippedLight(outcomeKey));

            Component body = null;
            if (pr.proposal.isLawProposal()) {
                Law law = pr.proposal.getLaw();
                LawGroup group = faction.getLawHandler().getGroup(law.getGroup());
                String groupName = group != null ? group.getName() : law.getGroup();
                String oldLaw = group != null && group.getCurrent() != null ? group.getCurrent().getName() : unknown;
                String newLaw = law.getName();
                body = Texts.shippedLight("session.report.law",
                        "group", plainName(groupName), "old", plainName(oldLaw), "new", plainName(newLaw));
            } else if (pr.proposal.isTaxProposal()) {
                TaxLawChange taxChange = pr.proposal.getTaxChange();
                TaxTarget target = taxChange.getTarget();
                String name = target != null ? target.getReportName() : unknown;
                if (target == TaxTarget.GUILD_ID) {
                    Guild guild = FactionManager.getGuildByString(taxChange.getId());
                    name = guild != null ? guild.getName() : taxChange.getId();
                } else if (target == TaxTarget.VASSAL_ID || target == TaxTarget.TARIFF_ID) {
                    Faction targetFaction = FactionManager.getByString(taxChange.getId());
                    name = targetFaction != null ? targetFaction.getName() : taxChange.getId();
                }
                double oldRate = faction.getTaxRate(target, taxChange.getId(), false);
                body = Texts.shippedLight("session.report.tax",
                        "target", plainName(name), "old", String.format("%.0f", oldRate), "new", taxChange.getNewTax());
            } else if (pr.proposal.isFeeProposal()) {
                FeeChange fee = pr.proposal.getFeeChange();
                double oldRate = faction.getVehicleFeeHandler().getRate(fee.getKind(), fee.getVehicleTypeId());
                String vehicle = fee.isGeneral() ? Texts.shipped("session.report.all-vehicles") : plainName(fee.getVehicleTypeId());
                body = Texts.shippedLight("session.report.fee",
                        "fee", plainName(fee.getKind().getReportName()), "vehicle", vehicle,
                        "old", fee.getKind().reportRate(oldRate), "new", fee.getKind().reportRate(fee.getNewRate()));
            }

            Component votes = Texts.shippedLight("session.report.votes",
                    "yay", pr.yay, "nay", pr.nay, "abstain", pr.abstain);
            Component gap = Component.text("\n\n");
            pages.add(body != null
                    ? Component.textOfChildren(heading, gap, body, gap, votes)
                    : Component.textOfChildren(heading, gap, votes));
            proposalNum++;
        }

        meta.pages(pages);
        item.setItemMeta(meta);
        return item;
    }
}
