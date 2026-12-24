package net.tfminecraft.simplefactions.managers;

import net.tfminecraft.simplefactions.identity.Members;

import java.util.List;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.utils.DisplayNameGate;
import net.tfminecraft.simplefactions.utils.DisplayNameGate.NameOperation;
import net.tfminecraft.simplefactions.utils.Permissions;
import net.tfminecraft.simplefactions.mercenary.MercenaryResult;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompanies;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompany;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompanyService;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryInvites;
import net.tfminecraft.simplefactions.mercenary.contract.ContractBook;
import net.tfminecraft.simplefactions.mercenary.contract.ContractHandler;
import net.tfminecraft.simplefactions.mercenary.contract.ContractTerms;
import net.tfminecraft.simplefactions.mercenary.contract.MercenaryMarket;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.diplomacy.coalition.CoalitionService;

public final class MercenaryCommandManager implements CommandExecutor {
    public static final String CMD = "company";
    /** The hiring side of the same feature, so both live in one executor. */
    public static final String MARKET_CMD = "mercenaries";
    private static final List<Reply> HELP = List.of(
            Reply.of("company.help.found"),
            Reply.of("company.help.invite"),
            Reply.of("company.help.accept"),
            Reply.of("company.help.decline"),
            Reply.of("company.help.kick"),
            Reply.of("company.help.expand"),
            Reply.of("company.help.draft"),
            Reply.of("company.help.offer"),
            Reply.of("company.help.contracts"),
            Reply.of("company.help.market"),
            Reply.of("company.help.market-list"),
            Reply.of("company.help.hire"));

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        boolean market = command.getName().equalsIgnoreCase(MARKET_CMD);
        if (!market && !command.getName().equalsIgnoreCase(CMD)) {
            return false;
        }
        if (!(sender instanceof Player p)) {
            Texts.send(sender, "common.players-only");
            return true;
        }
        if (market) {
            return market(p, args);
        }
        if (args.length == 0) {
            usage(p);
            return true;
        }
        String sub = args[0].toLowerCase();
        switch (sub) {
            case "found" -> found(p, args);
            case "invite" -> {
                if (args.length < 2) {
                    Texts.send(p, "company.usage.invite");
                    return true;
                }
                MercenaryInvites.invite(p, rest(args));
            }
            case "accept" -> MercenaryInvites.accept(p);
            case "decline" -> MercenaryInvites.decline(p);
            case "kick" -> {
                if (args.length < 2) {
                    Texts.send(p, "company.usage.kick");
                    return true;
                }
                kick(p, rest(args));
            }
            case "expand" -> report(p, MercenaryCompanyService.expand(leaderGuild(p), Members.key(p)));
            case "draft" -> draft(p);
            case "offer" -> {
                if (args.length < 2) {
                    Texts.send(p, "company.usage.offer");
                    return true;
                }
                offer(p, String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)));
            }
            case "contracts" -> contracts(p);
            case "admin" -> admin(p, args);
            default -> usage(p);
        }
        return true;
    }

    private void found(Player p, String[] args) {
        if (args.length < 2) {
            Texts.send(p, "company.usage.found");
            return;
        }
        String name = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
        if (DisplayNameGate.check(p, NameOperation.COMPANY_FOUND, name)
                == DisplayNameGate.Result.NEEDS_CONFIRM) {
            return;
        }
        Guild guild = leaderGuild(p);
        MercenaryResult check = MercenaryCompanyService.canFound(guild, Members.key(p), name);
        if (!check.ok()) {
            report(p, check);
            return;
        }
        // Founding spends guild money, so the charge happens on the confirm button.
        FactionManager.getInv().confirmCompanyFoundView(p, guild, name);
    }

    /** Typed names may be character names with spaces. */
    private static String rest(String[] args) {
        return String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
    }

    /** Matches the typed name against the roster; an unknown name is refused by name. */
    private void kick(Player p, String input) {
        MercenaryCompany company = company(p);
        String member = company == null ? null : Members.find(company.getEnlisted(), input);
        report(p, MercenaryCompanyService.kick(leaderGuild(p), Members.key(p), member == null ? input : member));
    }

    /** {@code /mercenaries} opens the hiring hall; {@code list} prints it in chat. */
    private boolean market(Player p, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("list")) {
            List<MercenaryCompany> listing = MercenaryMarket.listing();
            if (listing.isEmpty()) {
                Texts.send(p, "company.market.none");
                return true;
            }
            Texts.send(p, "company.market.heading");
            for (MercenaryCompany company : listing) {
                Texts.send(p, "company.market.line", "company", Texts.name(company.getName()),
                        "reputation", Texts.name(company.getReputationString()),
                        "free", MercenaryMarket.availableToday(company), "slots", company.getSlots(),
                        "settlement", Texts.name(MercenaryMarket.homeSettlement(company)));
            }
            return true;
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("hire")) {
            String name = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
            MercenaryCompany company = MercenaryMarket.byName(name);
            if (company == null) {
                Texts.send(p, "company.market.unknown");
                return true;
            }
            report(p, MercenaryMarket.canSign(company, p));
            return true;
        }
        FactionManager.getInv().mercenaryMarketList(p);
        return true;
    }

    /** Hands out stage 1 of the negotiation book. */
    private void draft(Player p) {
        MercenaryCompany company = company(p);
        if (company == null || !company.isLeader(Members.key(p))) {
            Texts.send(p, "company.contract.draft-not-leader");
            return;
        }
        for (ItemStack leftover : p.getInventory().addItem(ContractBook.draftBook(company)).values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), leftover);
        }
        Texts.send(p, "company.contract.draft-written");
    }

    /**
     * Turns the reviewed book in hand into a live offer for a named faction. The
     * faction is chosen here rather than in the book because the terms are the
     * company's price list, and the same price list may be offered to anyone.
     */
    private void offer(Player p, String factionName) {
        MercenaryCompany company = company(p);
        if (company == null || !company.isLeader(Members.key(p))) {
            Texts.send(p, "company.contract.publish-not-leader");
            return;
        }
        ItemStack held = p.getInventory().getItemInMainHand();
        if (held == null || !(held.getItemMeta() instanceof BookMeta meta)
                || !Integer.valueOf(ContractBook.STAGE_REVIEW).equals(ContractBook.stage(meta))
                || !company.getGuild().getId().equalsIgnoreCase(ContractBook.companyGuildId(meta))) {
            Texts.send(p, "company.contract.hold-book");
            return;
        }
        Long expiry = ContractBook.expiry(meta);
        if (expiry == null || expiry <= System.currentTimeMillis()) {
            Texts.send(p, "company.contract.expired");
            return;
        }
        ContractTerms terms = ContractBook.parseTerms(meta);
        if (terms == null) {
            Texts.send(p, "company.contract.unreadable");
            return;
        }
        if (!ContractBook.matchesSnapshot(meta)) {
            Texts.send(p, "company.contract.tampered");
            return;
        }
        Faction hirer = resolveFaction(factionName);
        if (hirer == null) {
            CoalitionService.NO_FACTION.send(p);
            return;
        }
        ContractHandler.Offer offer = company.getContractHandler().offer(hirer, terms);
        report(p, offer.result());
        if (!offer.ok()) return;
        p.getInventory().setItemInMainHand(ContractBook.agreementBook(offer.contract()));
        Texts.send(p, "company.contract.give-book", "faction", Texts.name(hirer.getName()));
    }

    private void contracts(Player p) {
        Guild guild = leaderGuild(p);
        if (guild == null || guild.getCompany() == null) {
            Texts.send(p, "company.not-in-one");
            return;
        }
        FactionManager.getInv().contractListView(p, guild);
    }

    private void admin(Player p, String[] args) {
        if (!Permissions.isAdmin(p)) {
            Texts.send(p, "common.no-permission");
            return;
        }
        if (args.length >= 2 && args[1].equalsIgnoreCase("add")) {
            if (args.length < 4) {
                Texts.send(p, "company.admin.usage-add");
                return;
            }
            MercenaryCompany company = resolveCompany(args[2]);
            if (company == null) Texts.send(p, "company.admin.unknown");
            else StaffJoins.company(company, String.join(" ", java.util.Arrays.copyOfRange(args, 3, args.length))).send(p);
            return;
        }
        if (args.length < 3) {
            Texts.send(p, "company.admin.usage");
            return;
        }
        boolean give;
        if (args[1].equalsIgnoreCase("give")) {
            give = true;
        } else if (args[1].equalsIgnoreCase("take")) {
            give = false;
        } else {
            Texts.send(p, "company.admin.usage-slots");
            return;
        }
        MercenaryCompany company = resolveCompany(args[2]);
        if (company == null) {
            Texts.send(p, "company.admin.unknown");
            return;
        }
        int amount = 1;
        if (args.length >= 4) {
            try {
                amount = Integer.parseInt(args[3]);
            } catch (NumberFormatException e) {
                Texts.send(p, "command.admin.amount-not-whole");
                return;
            }
            if (amount <= 0) {
                Texts.send(p, "command.admin.amount-not-whole");
                return;
            }
        }
        report(p, company.adminAdjustSlots(give ? amount : -amount));
    }

    /** Players type the display name; ids are only ever seen by the database. */
    static Faction resolveFaction(String nameOrId) {
        Faction byId = FactionManager.getByString(nameOrId);
        if (byId != null) return byId;
        for (Faction f : FactionManager.factions) {
            if (f.getName() != null && (f.getName().equalsIgnoreCase(nameOrId)
                    || org.bukkit.ChatColor.stripColor(f.getName()).equalsIgnoreCase(nameOrId))) return f;
        }
        return null;
    }

    private static MercenaryCompany resolveCompany(String nameOrId) {
        MercenaryCompany company = MercenaryCompanies.findByName(nameOrId);
        if (company != null) {
            return company;
        }
        Guild guild = FactionManager.getGuildByString(nameOrId);
        return guild == null ? null : guild.getCompany();
    }

    private static MercenaryCompany company(Player p) {
        Guild guild = leaderGuild(p);
        return guild == null ? null : guild.getCompany();
    }

    private static Guild leaderGuild(Player p) {
        Guild guild = FactionManager.getGuildByLeader(Members.key(p));
        return guild != null ? guild : FactionManager.getGuildByMember(Members.key(p));
    }

    private static void report(Player p, MercenaryResult result) {
        result.message().send(p);
    }

    private static void usage(Player p) {
        HELP.forEach(line -> line.send(p));
    }
}
