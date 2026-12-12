package net.tfminecraft.simplefactions.guild;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.database.Database;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.tlibs.character.CharacterInfo;

/**
 * Allows a faction leader to assign an existing faction member (online or offline)
 * into a guild belonging to their own faction.
 */
public final class GuildAssignments {

    private GuildAssignments() {
    }

    public static boolean handles(String command, String[] args) {
        return command.equalsIgnoreCase("faction") && args.length >= 1 && args[0].equalsIgnoreCase("assign");
    }

    public static boolean handle(Player p, String[] args) {
        if (args.length < 3) {
            p.sendMessage("§cUsage: §e/faction assign <guild id> <member>");
            return true;
        }
        String own = Members.key(p);
        Faction faction = FactionManager.getByLeader(own);
        if (faction == null) {
            p.sendMessage("§cOnly a faction leader can assign members to guilds");
            return true;
        }
        if (HeldRealms.isClosing(faction)) {
            p.sendMessage(HeldRealms.CLOSING);
            return true;
        }
        String guildId = Formatter.formatId(args[1]);
        final Guild guild = FactionManager.getGuildByString(guildId);
        if (guild == null) {
            p.sendMessage("§cNo guild by the id " + args[1]);
            return true;
        }
        if (guild.getFaction() != faction) {
            p.sendMessage("§c" + guild.getName() + " §cis not a guild in your faction");
            return true;
        }

        String memberInput = rest(args, 2);
        String target = Members.find(faction.getMembers(), memberInput);
        if (target == null) {
            p.sendMessage("§c" + memberInput + " is not a member of " + faction.getName());
            return true;
        }
        if (!Members.info(target).map(CharacterInfo::alive).orElse(false)) {
            p.sendMessage("§c" + Members.display(target) + " is not alive");
            return true;
        }
        if (faction.isLeader(target)) {
            p.sendMessage("§cThe faction leader cannot be assigned to a guild");
            return true;
        }
        Guild led = FactionManager.getGuildByLeader(target);
        if (led != null && led != guild) {
            p.sendMessage("§c" + Members.display(target) + " §cleads " + led.getName()
                    + " §cand cannot be moved to another guild");
            return true;
        }
        if (guild.isMember(target)) {
            p.sendMessage("§c" + Members.display(target) + " §cis already in " + guild.getName());
            return true;
        }

        Guild previous = FactionManager.getGuildByMember(target);
        String failure = move(faction, previous, guild, target);
        if (failure != null) {
            p.sendMessage(failure);
            return true;
        }

        String targetDisplay = Members.display(target);
        String leaderName = Members.name(p);
        p.sendMessage("§aAssigned " + targetDisplay + " §ato " + guild.getName());
        Members.online(target).ifPresent(online ->
                online.sendMessage("§a" + leaderName + " assigned you to " + guild.getName()));
        String targetGuildLeader = guild.getLeader();
        if (targetGuildLeader != null && !targetGuildLeader.isBlank()
                && !targetGuildLeader.equals(own) && !targetGuildLeader.equals(target)) {
            Members.online(targetGuildLeader).ifPresent(online ->
                    online.sendMessage("§a" + leaderName + " assigned " + targetDisplay + " §ato " + guild.getName()));
        }
        if (previous != null && previous != guild && !previous.isBase()) {
            String prevLeader = previous.getLeader();
            if (prevLeader != null && !prevLeader.isBlank()
                    && !prevLeader.equals(own) && !prevLeader.equals(target)
                    && !prevLeader.equals(targetGuildLeader)) {
                Members.online(prevLeader).ifPresent(online ->
                        online.sendMessage("§e" + leaderName + " moved " + targetDisplay
                                + " §efrom " + previous.getName() + " §eto " + guild.getName()));
            }
        }
        return true;
    }

    /**
     * Moves {@code target} from {@code previous} into {@code guild} and saves {@code faction} durably.
     * Returns {@code null} on success, or an error message if saving failed and the change was rolled back.
     */
    static String move(Faction faction, Guild previous, Guild guild, String target) {
        int index = previous == null ? -1 : previous.getMembers().indexOf(target);
        boolean hadDestInvite = guild.isInvited(target);
        boolean hadPrevInvite = previous != null && previous != guild && previous.isInvited(target);
        boolean hadPrevDividend = previous != null && previous != guild && previous.getDividendEligibleSnapshot().contains(target);
        boolean hadPrevOffer = previous != null && previous != guild && target.equals(previous.getLeaderOffer());
        if (previous != null && previous != guild) {
            previous.kick(target);
            previous.forgetDeparted(target);
        }
        guild.addMember(target);
        if (!save(faction)) {
            guild.kick(target);
            if (hadDestInvite) guild.invite(target);
            if (previous != null && previous != guild) {
                if (index >= 0 && !previous.isMember(target)) {
                    previous.getMembers().add(Math.min(index, previous.getMembers().size()), target);
                }
                if (hadPrevInvite) previous.invite(target);
                if (hadPrevDividend) previous.restoreDividendEligible(target);
                if (hadPrevOffer) previous.offerLeadership(target);
            }
            return "§cCould not save " + faction.getName() + "§c; nothing was changed";
        }
        faction.updatePrestige();
        return null;
    }

    /** Candidates in {@code faction} eligible to be assigned into {@code guild}. */
    public static List<String> candidates(Faction faction, Guild guild) {
        List<String> names = new ArrayList<>();
        if (faction == null || guild == null || guild.getFaction() != faction) return names;
        for (String member : faction.getMembers()) {
            if (faction.isLeader(member)) continue;
            if (guild.isMember(member)) continue;
            if (!Members.info(member).map(CharacterInfo::alive).orElse(false)) continue;
            Guild led = FactionManager.getGuildByLeader(member);
            if (led != null && led != guild) continue;
            names.add(Members.display(member));
        }
        return names;
    }

    private static boolean save(Faction faction) {
        try {
            return new Database().saveFactionDurably(faction);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static String rest(String[] args, int from) {
        StringJoiner joiner = new StringJoiner(" ");
        for (int i = from; i < args.length; i++) {
            joiner.add(args[i]);
        }
        return joiner.toString();
    }
}
