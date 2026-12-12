package net.tfminecraft.simplefactions.guild.income;

import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.economy.TreasuryActions;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.objects.Bank;
import net.tfminecraft.simplefactions.utils.BankAmount;

/**
 * Transfers denar from a faction's main bank to one of its member guilds and records
 * the deposit in the receiving guild's ledger history.
 */
public final class FactionGuildDonation {

    private FactionGuildDonation() {
    }

    public static boolean donate(Player actor, Guild mainGuild, Guild targetGuild, double amount) {
        if (actor == null || mainGuild == null || targetGuild == null) return false;
        if (!mainGuild.isBase() || targetGuild.isBase()) return false;
        if (mainGuild.getFaction() == null || mainGuild.getFaction() != targetGuild.getFaction()) return false;
        if (BankAmount.parse(Double.toString(amount)) == null) return false;
        Bank fromBank = mainGuild.getBank();
        Bank toBank = targetGuild.getBank();
        if (fromBank == null || toBank == null || targetGuild.getLedger() == null) return false;
        if (fromBank.getWealth() < amount) return false;
        return TreasuryActions.donateToGuild(actor, mainGuild, targetGuild, amount);
    }
}
