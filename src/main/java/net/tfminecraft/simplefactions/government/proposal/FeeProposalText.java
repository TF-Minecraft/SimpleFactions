package net.tfminecraft.simplefactions.government.proposal;

import java.util.ArrayList;
import java.util.List;

import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.handler.VehicleFeeHandler;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages;

/** The lines that describe a fee proposal in books and menus. */
public final class FeeProposalText {
    private FeeProposalText() {}

    /** Takes each line as a text and its values. */
    private interface Lines {
        void add(String key, Object... values);
    }

    public static String target(FeeChange fee) {
        return fee.isGeneral() ? MenuText.word("menu.proposal.all-vehicles") : VehicleFindMessages.typeName(fee.getVehicleTypeId());
    }

    public static List<String> lines(Faction f, FeeChange fee) {
        List<String> lore = new ArrayList<>();
        write(f, fee, (key, values) -> MenuText.add(lore, key, values));
        return lore;
    }

    /** {@link #lines} for a book, which has a light background. */
    static void addToPage(List<String> page, Faction f, FeeChange fee) {
        write(f, fee, (key, values) -> MenuText.addToPage(page, key, values));
    }

    private static void write(Faction f, FeeChange fee, Lines lines) {
        FeeKind kind = fee.getKind();
        lines.add("menu.proposal.fee", "fee", kind.getDisplayName());
        lines.add("menu.proposal.vehicle", "vehicle", target(fee));
        if (f == null) {
            lines.add("menu.proposal.fee-new", "new", kind.formatRate(fee.getNewRate()));
            return;
        }
        VehicleFeeHandler handler = f.getVehicleFeeHandler();
        lines.add("menu.proposal.fee-change", "old", kind.formatRate(handler.getRate(kind, fee.getVehicleTypeId())),
                "new", kind.formatRate(fee.getNewRate()));
        if (!fee.isGeneral()) lines.add("menu.proposal.general-rate", "rate", kind.formatRate(handler.getRate(kind)));
    }
}
