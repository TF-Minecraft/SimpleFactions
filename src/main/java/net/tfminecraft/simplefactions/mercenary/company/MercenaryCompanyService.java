package net.tfminecraft.simplefactions.mercenary.company;

import net.tfminecraft.simplefactions.war.freeze.PreparationFreeze;
import java.util.Collection;
import java.util.Locale;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.army.Regiment;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.upgrade.Upgrade;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.objects.Bank;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.mercenary.MercenaryResult;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;

/**
 * Every entry point into a mercenary company, so the command layer and the GUI
 * share one set of rules and one set of refusal messages.
 */
public final class MercenaryCompanyService {
    private MercenaryCompanyService() {
    }

    /* =====================================================
     * Formation
     * ===================================================== */

    /**
     * Every formation rule except the debit, so the command can refuse before it
     * shows the cost confirmation. {@link #requestFormation} checks again because
     * the bank or the guild may change while the confirmation is open.
     */
    public static MercenaryResult canFound(Guild guild, String actor, String name) {
        if (guild == null) {
            return MercenaryResult.deny(Reply.of("company.no-guild"));
        }
        if (!isGuildLeader(guild, actor)) {
            return MercenaryResult.deny(Reply.of("company.found.not-leader"));
        }
        if (guild.hasCompany()) {
            return MercenaryResult.deny(Reply.of("company.found.already-have-one"));
        }
        if (guild.isFoundingCompany()) {
            return MercenaryResult.deny(Reply.of("company.found.already-founding"));
        }
        Reply frozen = PreparationFreeze.block(guild.getFaction(), Reply.of("war.freeze.companies"));
        if (frozen != null) {
            return MercenaryResult.deny(frozen);
        }
        if (!MercenaryEligibility.canCreate(actor)) {
            return MercenaryResult.deny(Reply.of("company.found.not-the-sort"));
        }
        if (name == null || name.isBlank()) {
            return MercenaryResult.deny(Reply.of("company.found.no-name"));
        }
        if (MercenaryCompany.cloneMercenaryRegiment() == null) {
            return MercenaryResult.deny(Reply.of("company.not-configured"));
        }
        double cost = Cache.mercenaryFormationCost;
        Bank bank = guild.getBank();
        if (bank == null) {
            return MercenaryResult.deny(Reply.of("company.found.no-bank"));
        }
        if (bank.getWealth() == null || bank.getWealth() < cost) {
            return MercenaryResult.deny(Reply.of("company.found.too-poor", "cost", money(cost)));
        }
        return MercenaryResult.allowed();
    }

    public static MercenaryResult requestFormation(Guild guild, String actor, String name) {
        MercenaryResult check = canFound(guild, actor, name);
        if (!check.ok()) {
            return check;
        }
        Regiment regiment = MercenaryCompany.cloneMercenaryRegiment();
        double cost = Cache.mercenaryFormationCost;
        MercenaryCompany company = new MercenaryCompany(
                guild, displayName(name), regiment, Cache.mercenaryFormationSeconds);
        if (company.isFormed()) company.enlistLeader();
        if (!net.tfminecraft.simplefactions.economy.TreasuryActions.formation(guild, actor, company, cost))
            return MercenaryResult.deny(Reply.of("company.found.not-funded"));
        return MercenaryResult.ok(Reply.of("company.found.started",
                "company", Texts.name(company.getName()), "cost", money(cost),
                "time", hours(Cache.mercenaryFormationSeconds)));
    }

    /** The name as the company will carry it, so the confirmation shows it the same way. */
    public static String displayName(String raw) {
        return StringFormatter.formatHex(Formatter.formatName(raw.trim()));
    }

    /* =====================================================
     * Enlistment
     * ===================================================== */

    public static MercenaryResult canInvite(Guild guild, String actor, String target) {
        if (guild == null || guild.getCompany() == null) {
            return MercenaryResult.deny(Reply.of("company.none"));
        }
        MercenaryCompany company = guild.getCompany();
        if (!company.isLeader(actor)) {
            return MercenaryResult.deny(Reply.of("company.enlist.not-leader"));
        }
        if (company.isForming()) {
            return MercenaryResult.deny(Reply.of("company.still-founding"));
        }
        if (company.isEnlisted(target)) {
            return MercenaryResult.deny(Reply.of("company.enlist.already-yours", "player", Members.display(target)));
        }
        if (!company.hasFreeSlot()) {
            return MercenaryResult.deny(Reply.of("company.enlist.full"));
        }
        return MercenaryResult.allowed();
    }

    public static MercenaryResult canJoin(MercenaryCompany company, String player) {
        return canJoin(company, player, FactionManager.getAllGuilds());
    }

    public static MercenaryResult canJoin(
            MercenaryCompany company, String player, Collection<Guild> guilds) {
        if (company == null) {
            return MercenaryResult.deny(Reply.of("company.gone"));
        }
        if (company.isForming()) {
            return MercenaryResult.deny(Reply.of("company.enlist.still-founding"));
        }
        if (!MercenaryEligibility.canJoin(player)) {
            return MercenaryResult.deny(Reply.of("company.enlist.not-the-sort"));
        }
        MercenaryCompany existing = MercenaryCompanies.findByMember(player, guilds);
        if (existing == company) {
            return MercenaryResult.deny(Reply.of("company.enlist.already-in-this"));
        }
        if (existing != null) {
            return MercenaryResult.deny(Reply.of("company.enlist.already-serve", "company", Texts.name(existing.getName())));
        }
        if (!company.hasFreeSlot()) {
            return MercenaryResult.deny(Reply.of("company.enlist.no-slot"));
        }
        return MercenaryResult.ok(Reply.of("company.enlist.joined", "company", Texts.name(company.getName())));
    }

    public static MercenaryResult join(MercenaryCompany company, String player) {
        return join(company, player, FactionManager.getAllGuilds());
    }

    public static MercenaryResult join(
            MercenaryCompany company, String player, Collection<Guild> guilds) {
        MercenaryResult result = canJoin(company, player, guilds);
        if (!result.ok()) return result;
        company.enlist(player);
        return result;
    }

    public static MercenaryResult kick(Guild guild, String actor, String player) {
        if (guild == null || guild.getCompany() == null) {
            return MercenaryResult.deny(Reply.of("company.none"));
        }
        MercenaryCompany company = guild.getCompany();
        if (!company.isLeader(actor)) {
            return MercenaryResult.deny(Reply.of("company.dismiss.not-leader"));
        }
        if (!company.isEnlisted(player)) {
            return MercenaryResult.deny(Reply.of("company.dismiss.not-yours", "player", Members.display(player)));
        }
        if (company.hasFreeSlot()) {
            return MercenaryResult.deny(Reply.of("company.dismiss.slots-open"));
        }
        company.kick(player);
        return MercenaryResult.ok(Reply.of("company.dismiss.done", "player", Members.display(player)));
    }

    /* =====================================================
     * Slots and upgrades
     * ===================================================== */

    public static MercenaryResult expand(Guild guild, String actor) {
        if (guild == null || guild.getCompany() == null) {
            return MercenaryResult.deny(Reply.of("company.none"));
        }
        MercenaryCompany company = guild.getCompany();
        if (!company.isLeader(actor)) {
            return MercenaryResult.deny(Reply.of("company.slot.expand-not-leader"));
        }
        return company.enqueueExpansion();
    }

    /** Remove one unused slot. A dismissal must create the free slot first. */
    public static MercenaryResult removeSlot(Guild guild, String actor) {
        if (guild == null || guild.getCompany() == null) {
            return MercenaryResult.deny(Reply.of("company.none"));
        }
        MercenaryCompany company = guild.getCompany();
        if (!company.isLeader(actor)) {
            return MercenaryResult.deny(Reply.of("company.slot.remove-not-leader"));
        }
        if (company.isForming()) {
            return MercenaryResult.deny(Reply.of("company.still-founding"));
        }
        if (!company.hasFreeSlot()) {
            return MercenaryResult.deny(Reply.of("company.slot.none-free"));
        }
        company.dropSlot();
        return MercenaryResult.ok(Reply.of("company.slot.removed"));
    }

    public static MercenaryResult upgrade(Guild guild, String actor, String upgradeId) {
        if (guild == null || guild.getCompany() == null) {
            return MercenaryResult.deny(Reply.of("company.none"));
        }
        MercenaryCompany company = guild.getCompany();
        if (!company.isLeader(actor)) {
            return MercenaryResult.deny(Reply.of("company.upgrade.not-leader"));
        }
        Upgrade upgrade = company.getUpgrade(upgradeId);
        if (upgrade == null) {
            return MercenaryResult.deny(Reply.of("company.upgrade.unknown"));
        }
        if (upgrade.isMaxed()) {
            return MercenaryResult.deny(Reply.of("company.upgrade.max-level", "upgrade", Texts.name(upgrade.getName())));
        }
        Reply frozen = PreparationFreeze.block(company, Reply.of("war.freeze.company-upgrades"));
        if (frozen != null) {
            return MercenaryResult.deny(frozen);
        }
        if (!company.enqueueUpgrade(upgrade)) {
            return MercenaryResult.deny(Reply.of("company.upgrade.queue-full"));
        }
        return MercenaryResult.ok(Reply.of("company.upgrade.queued", "upgrade", Texts.name(upgrade.getName())));
    }

    private static boolean isGuildLeader(Guild guild, String player) {
        String leader = guild.getLeader();
        return leader != null && leader.equals(player);
    }

    private static String money(double amount) {
        return String.format(Locale.ROOT, "%.2f", amount);
    }

    private static Reply hours(int seconds) {
        int hours = Math.max(1, seconds / 3600);
        return hours == 1 ? Reply.of("company.found.one-hour") : Reply.of("company.found.hours", "hours", hours);
    }
}
