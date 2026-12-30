package net.tfminecraft.simplefactions.guild;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.database.Database;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.tlibs.character.CharacterInfo;

/**
 * Guilds whose leader died or left with nobody to succeed them. The realm leader offers the seat to a
 * living member of the realm with {@code /guild appoint <guild> <name>}; it is theirs once they
 * accept with {@code /guild lead <guild>}. A guild left with no members and no leader closes
 * after {@link #CLOSE_AFTER}.
 */
public final class LeaderlessGuilds {
    public static final Duration CLOSE_AFTER = Duration.ofDays(30);
    private static final String GUILD = "guild";
    private static final Reply NOT_SAVED = Reply.of("guild.appoint.not-saved");
    static final Reply UNCERTAIN = Reply.of("guild.appoint.uncertain");
    /** Guilds closed in memory whose realm has not been saved yet, by incarnation, with their realm's id. */
    private static final Map<UUID, String> unsavedClosures = new ConcurrentHashMap<>();

    private LeaderlessGuilds() {}

    public static boolean handles(String command, String[] args) {
        if (!command.equalsIgnoreCase(GUILD) || args.length == 0) return false;
        if (args[0].equalsIgnoreCase("appoint")) return true;
        return args[0].equalsIgnoreCase("lead") && args.length == 2;
    }

    public static boolean handle(Player p, String[] args) {
        if (args[0].equalsIgnoreCase("lead")) {
            accept(p, args[1]);
        } else if (args.length < 3) {
            Texts.send(p, "guild.appoint.usage");
        } else {
            appoint(p, args[1], String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length)));
        }
        return true;
    }

    /** "Name (dead)" in grey for an empty seat whose leader died, "Name (left)" if they live, else null. */
    public static String deadLeaderLabel(Guild guild) {
        if (!guild.isLeaderless() && !guild.isHeld() || guild.getDeadLeader() == null) return null;
        return "§7" + Members.display(guild.getDeadLeader()) + lastLeaderSuffix(guild.getDeadLeader());
    }

    /** What follows an empty seat's last leader: they died, or were removed for inactivity or took the realm. */
    public static String lastLeaderSuffix(String key) {
        return lives(key) ? " (left)" : " (dead)";
    }

    private static boolean lives(String key) {
        return Members.info(key).map(CharacterInfo::alive).orElse(false);
    }

    /** Leaderless guilds of the realm this character leads. */
    public static List<Guild> appointable(String key) {
        List<Guild> guilds = new ArrayList<>();
        if (key == null) return guilds;
        for (Faction faction : FactionManager.factions) {
            if (faction == null || !faction.isLeader(key)) continue;
            for (Guild guild : faction.getGuildHandler().getGuilds()) {
                if (guild != null && guild.isLeaderless()) guilds.add(guild);
            }
        }
        return guilds;
    }

    /** The leaderless guild that has offered its seat to this character, or null. */
    public static Guild offeredTo(String key) {
        if (key == null) return null;
        for (Faction faction : FactionManager.factions) {
            if (faction == null) continue;
            for (Guild guild : faction.getGuildHandler().getGuilds()) {
                if (guild != null && guild.isLeaderless() && key.equals(guild.getLeaderOffer())) return guild;
            }
        }
        return null;
    }

    static void appoint(Player p, String guildId, String name) {
        String own = Members.key(p);
        Guild guild = FactionManager.getGuildByString(guildId);
        if (guild == null) {
            Texts.send(p, "guild.unknown-id", "id", guildId);
            return;
        }
        Faction faction = guild.getFaction();
        if (!faction.isLeader(own)) {
            Texts.send(p, "guild.appoint.not-leader", "faction", Texts.name(faction.getName()));
            return;
        }
        if (!guild.isLeaderless()) {
            Texts.send(p, "guild.appoint.has-leader", "guild", Texts.name(guild.getName()));
            return;
        }
        String target = Members.find(faction.getMembers(), name);
        if (target == null) {
            Texts.send(p, "guild.not-a-member", "player", name, "faction", Texts.name(faction.getName()));
            return;
        }
        if (!Members.info(target).map(CharacterInfo::alive).orElse(false)) {
            Texts.send(p, "guild.not-alive", "player", Members.display(target));
            return;
        }
        if (FactionManager.getGuildByLeader(target) != null) {
            Texts.send(p, "guild.appoint.leads-other", "player", Members.display(target));
            return;
        }
        String previousOffer = guild.getLeaderOffer();
        guild.offerLeadership(target);
        if (!save(faction)) {
            guild.offerLeadership(previousOffer);
            undo(faction).send(p);
            return;
        }
        Texts.send(p, "guild.appoint.offered", "guild", Texts.name(guild.getName()), "player", Members.display(target));
        Members.online(target).ifPresent(online -> sendOffer(online, guild));
    }

    static void accept(Player p, String guildId) {
        String own = Members.key(p);
        Guild guild = FactionManager.getGuildByString(guildId);
        if (guild == null || !guild.isLeaderless() || own == null || !own.equals(guild.getLeaderOffer())) {
            Texts.send(p, "guild.appoint.no-offer");
            return;
        }
        Faction faction = guild.getFaction();
        if (Members.find(faction.getMembers(), own) == null) {
            Texts.send(p, "guild.appoint.left-faction", "faction", Texts.name(faction.getName()));
            return;
        }
        if (FactionManager.getGuildByLeader(own) != null) {
            Texts.send(p, "guild.appoint.you-lead-other");
            return;
        }
        Reply failure = fill(guild, own);
        if (failure != null) {
            failure.send(p);
            return;
        }
        Texts.send(p, "guild.appoint.accepted-yours", "guild", Texts.name(guild.getName()));
        Reply announcement = Reply.of("guild.appoint.announced", "player", Members.name(p), "guild", Texts.name(guild.getName()));
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online != p && faction.isMember(online)) announcement.send(online);
        }
    }

    /** Clears the offer when its character turns it down; false when there was none. */
    public static boolean decline(Player p, Guild guild) {
        String own = Members.key(p);
        if (!guild.isLeaderless() || own == null || !own.equals(guild.getLeaderOffer())) return false;
        guild.withdrawLeaderOffer();
        if (!save(guild.getFaction())) {
            guild.offerLeadership(own);
            undo(guild.getFaction()).send(p);
            return true;
        }
        Texts.send(p, "guild.appoint.declined-yours", "guild", Texts.name(guild.getName()));
        Members.online(guild.getFaction().getLeader()).ifPresent(leader -> Texts.send(leader,
                "guild.appoint.declined", "player", Members.name(p), "guild", Texts.name(guild.getName())));
        return true;
    }

    /** Reminds a character of an offer waiting for them, and a realm leader of seats to fill. */
    public static void remind(Player p) {
        String own = Members.key(p);
        Guild offered = offeredTo(own);
        if (offered != null) sendOffer(p, offered);
        for (Guild guild : appointable(own)) {
            if (lives(guild.getDeadLeader())) {
                Texts.send(p, "guild.appoint.reminder-left", "guild", Texts.name(guild.getName()), "id", guild.getId());
                continue;
            }
            Texts.send(p, "guild.appoint.reminder", "guild", Texts.name(guild.getName()),
                    "dead", Texts.name(deadLeaderLabel(guild)), "id", guild.getId());
        }
    }

    /**
     * Makes {@code member}, a living member of the guild's realm, its leader and saves the realm.
     * Null when saved; otherwise the change is undone and the message to show is returned.
     */
    public static Reply fill(Guild guild, String member) {
        Faction faction = guild.getFaction();
        String deadLeader = guild.getDeadLeader();
        long since = guild.getLeaderlessSince();
        long empty = guild.getEmptySince();
        String offer = guild.getLeaderOffer();
        Guild previous = FactionManager.getGuildByMember(member);
        int index = previous == null ? -1 : previous.getMembers().indexOf(member);
        if (previous != null && previous != guild) previous.kick(member);
        guild.addMember(member);
        guild.setLeader(member);
        if (!save(faction)) {
            guild.kick(member);
            guild.restoreLeaderless(deadLeader, since, empty, offer);
            if (previous != null && index >= 0) previous.getMembers().add(Math.min(index, previous.getMembers().size()), member);
            return undo(faction);
        }
        net.tfminecraft.simplefactions.identity.LeaderCharacterListener.refresh(member);
        faction.updatePrestige();
        return null;
    }

    /**
     * Whether staff may seat this member in a realm nobody leads; a guild leader may be the only one left.
     * One who is away too long would be removed again by the next inactivity check.
     */
    public static boolean maySeatVacantRealm(Faction faction, String member) {
        return (faction.getLeader() == null || faction.getLeader().isBlank()) && lives(member)
                && !net.tfminecraft.simplefactions.inactivity.InactivityService.isMemberInactive(member);
    }

    /**
     * Seats a member as leader of their realm. A realm leader leads no other guild, so the guild
     * they led stays open for the leader they appoint.
     */
    public static void seatRealmLeader(Faction faction, String member, long now) {
        for (Guild guild : faction.getGuildHandler().getGuilds()) {
            if (guild == null || guild.isBase()) continue;
            boolean led = guild.isLeader(member);
            guild.kick(member);
            if (!led) continue;
            guild.forgetDeparted(member);
            guild.markLeaderless(member, now);
        }
        faction.getOrCreateMainGuild().addMember(member);
        faction.setLeader(member);
    }

    /**
     * A guild without a leader backs no movement: it leaves every movement and cause it supported,
     * so no political outcome or civil war turns it into a realm. Returns the realms whose
     * movements changed.
     */
    public static java.util.Set<Faction> withdrawFromMovements(Guild guild) {
        java.util.Set<Faction> changed = new java.util.LinkedHashSet<>();
        for (Faction faction : new ArrayList<>(FactionManager.factions)) {
            if (faction == null || faction.getGovernment() == null) continue;
            for (var movement : faction.getGovernment().getMovements()) {
                if (movement.getSupporters().getGuilds().contains(guild)) {
                    movement.leave(guild, null);
                    changed.add(faction);
                }
                for (var cause : movement.getCauses()) {
                    if (!cause.getPool().getGuilds().contains(guild)) continue;
                    movement.leave(guild, cause);
                    changed.add(faction);
                }
            }
        }
        return changed;
    }

    /** Estates wait while a closed guild's removal is not on disk: a restart would bring it back. */
    public static boolean closing(UUID incarnation) {
        return incarnation != null && unsavedClosures.containsKey(incarnation);
    }

    /** Hourly: removes leaderless guilds that have had no members for {@link #CLOSE_AFTER}. */
    public static void closeExpired(long now) {
        for (String id : new java.util.HashSet<>(unsavedClosures.values())) {
            Faction faction = FactionManager.getByString(id);
            if (faction == null || save(faction)) unsavedClosures.values().removeIf(id::equals);
        }
        for (Faction faction : new ArrayList<>(FactionManager.factions)) {
            if (faction == null) continue;
            boolean changed = false;
            List<UUID> closed = new ArrayList<>();
            for (Guild guild : new ArrayList<>(faction.getGuildHandler().getGuilds())) {
                if (guild == null || !guild.isLeaderless()) continue;
                for (Faction other : withdrawFromMovements(guild)) {
                    if (other == faction) changed = true;
                    else save(other);
                }
                changed |= guild.trackEmpty(now);
                if (!guild.getMembers().isEmpty() || now - guild.getEmptySince() < CLOSE_AFTER.toMillis()) continue;
                net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepGuildChanges.disbanded(guild);
                faction.getGuildHandler().removeGuild(guild.getId());
                closed.add(guild.getIncarnationId());
                Logger.getLogger("SimpleFactions").info("Closed " + guild.getName() + " (" + guild.getIncarnation()
                        + "): no leader was appointed within " + CLOSE_AFTER.toDays() + " days");
                changed = true;
            }
            if (changed && !save(faction)) closed.forEach(incarnation -> unsavedClosures.put(incarnation, faction.getId()));
        }
    }

    private static void sendOffer(Player p, Guild guild) {
        Texts.send(p, "guild.appoint.offer", "faction", Texts.name(guild.getFaction().getName()), "guild", Texts.name(guild.getName()));
        Texts.send(p, "guild.appoint.offer-buttons", "id", guild.getId());
    }

    /**
     * A failed save may still have replaced the file before its directory sync failed, so the
     * undone state is saved again; the message says whether that worked.
     */
    private static Reply undo(Faction faction) {
        if (save(faction)) return NOT_SAVED;
        Logger.getLogger("SimpleFactions").severe("Could not save " + faction.getId()
                + " after undoing a guild leadership change; its file may hold the change. Check it before restarting.");
        return UNCERTAIN;
    }

    public static void resetForTests() {
        unsavedClosures.clear();
    }

    private static boolean save(Faction faction) {
        if (new Database().saveFactionDurably(faction)) return true;
        Logger.getLogger("SimpleFactions").warning("Could not save " + faction.getId() + " after a guild leadership change");
        return false;
    }
}
