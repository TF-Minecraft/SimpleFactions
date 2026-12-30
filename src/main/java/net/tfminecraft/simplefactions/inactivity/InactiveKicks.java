package net.tfminecraft.simplefactions.inactivity;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.database.Database;
import net.tfminecraft.simplefactions.database.JsonUtil;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.HeldRealms;
import net.tfminecraft.simplefactions.guild.LeaderlessGuilds;
import net.tfminecraft.simplefactions.guild.MemberDepartures;
import net.tfminecraft.simplefactions.identity.LeaderCharacterListener;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.utils.FactionCleanup;
import net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepGuildChanges;
import net.tfminecraft.simplefactions.war.civilwar.wartime.CivilWarBorderLock;
import net.tfminecraft.tlibs.character.CharacterInfo;

/**
 * Hourly: a member whose player has not been on with any character for
 * {@link InactivityRules#DAYS_UNTIL_KICKED} days leaves their realm. What they carry stays theirs.
 * A guild left with nobody in it disbands and its treasury is gone. A realm left with nobody
 * closes, once it is at peace; until then it keeps its members. A guild or realm whose leader
 * leaves passes to the first member still there, or an elective realm holds an election. When only
 * guild leaders are still there, one of them takes the realm and their guild's seat opens.
 * Realms in a civil war are left alone until it ends.
 */
public final class InactiveKicks {
	private static final File FILE = new File("plugins/SimpleFactions/Cache", "inactivity-kicks.json");
	/** Notices not yet on disk, kept for the next pass. Server thread. */
	private static final Map<String, List<String>> pending = new HashMap<>();
	/** Whether a member is alive; replaced in tests. */
	static Predicate<String> alive = key -> Members.info(key).map(CharacterInfo::alive).orElse(false);

	private InactiveKicks() {}

	/** What players are told when they come back, by account. */
	public static final class Saved {
		public Map<String, List<String>> notices = new HashMap<>();
	}

	public static void run(long now, Path dataFolder) {
		try {
			FactionCleanup.syncAccounts(FactionManager.factions, now);
		} catch (RuntimeException error) {
			log(Level.SEVERE, "Could not bring offline days up to date", error);
		}
		if (!Cache.inactivityKicksEnabled) return;
		Map<UUID, Integer> seen = new HashMap<>();
		Map<String, List<String>> notices = new HashMap<>();
		for (Faction faction : new ArrayList<>(FactionManager.factions)) {
			try {
				kick(faction, now, dataFolder, seen, notices);
			} catch (RuntimeException error) {
				log(Level.SEVERE, "Inactivity kicks failed for " + faction.getId(), error);
			}
		}
		if (!notices.isEmpty() || !pending.isEmpty()) addNotices(notices);
	}

	private static void kick(Faction faction, long now, Path dataFolder, Map<UUID, Integer> seen,
			Map<String, List<String>> notices) {
		if (faction == null || faction.getGuildHandler() == null) return;
		if (HeldRealms.isHeld(faction) || HeldRealms.isClosing(faction)) return;
		Set<String> members = new LinkedHashSet<>(faction.getMembers());
		// A realm already empty closes too; this also retries a closure whose first save failed.
		if (members.isEmpty()) {
			if (!WarManager.isAtWar(faction)) HeldRealms.closeAbandoned(faction, now, dataFolder);
			return;
		}
		Set<String> leaving = new LinkedHashSet<>();
		for (String member : members) {
			int days = AccountActivity.daysOffline(member, now, seen);
			if (days != AccountActivity.UNKNOWN && days >= InactivityRules.DAYS_UNTIL_KICKED) leaving.add(member);
		}
		if (leaving.isEmpty() || CivilWarBorderLock.isLocked(faction)) return;
		boolean closing = leaving.containsAll(members);
		if (closing && WarManager.isAtWar(faction)) return;
		String realmName = faction.getName();

		// Successors are chosen before anyone leaves, from the members who stay.
		Map<Guild, String> guildSuccessors = new HashMap<>();
		List<Guild> emptied = new ArrayList<>();
		List<Guild> unled = new ArrayList<>();
		for (Guild guild : faction.getGuildHandler().getGuilds()) {
			if (guild == null || guild.isBase() || guild.getMembers().isEmpty()) continue;
			if (leaving.containsAll(guild.getMembers())) {
				emptied.add(guild);
			} else if (leaving.contains(guild.getLeader())) {
				String next = firstStaying(guild.getMembers(), leaving, Set.of());
				if (next != null) guildSuccessors.put(guild, next);
				else unled.add(guild);
			}
		}
		String realmLeader = faction.getLeader();
		boolean replaceRealmLeader = !closing && realmLeader != null && leaving.contains(realmLeader);
		boolean elective = replaceRealmLeader && faction.getGovernment().hasLeaderElections();
		String realmSuccessor = null;
		List<Guild> vacated = List.of();
		if (replaceRealmLeader && !elective) {
			Set<String> guildLeaders = new LinkedHashSet<>(guildSuccessors.values());
			for (Guild guild : faction.getGuildHandler().getGuilds()) {
				if (guild != null && !guild.isBase()) guildLeaders.add(guild.getLeader());
			}
			realmSuccessor = firstStaying(faction.getOrCreateMainGuild().getMembers(), leaving, guildLeaders);
			if (realmSuccessor == null) realmSuccessor = firstStaying(members, leaving, guildLeaders);
			if (realmSuccessor == null) {
				// Everyone left leads a guild. A realm leader cannot also lead one, so theirs opens.
				realmSuccessor = firstStaying(members, leaving, Set.of());
				if (realmSuccessor != null) vacated = openSeats(faction, realmSuccessor, guildSuccessors);
			}
		}

		for (String member : leaving) {
			MemberDepartures.leaveRealm(faction, member, false);
			AccountActivity.account(member).ifPresent(account -> notices.computeIfAbsent(account.toString(), id -> new ArrayList<>())
					.add(Texts.get("faction.inactive.removed", "player", Members.display(member),
							"faction", Texts.name(realmName), "days", InactivityRules.DAYS_UNTIL_KICKED).legacy()));
			log(Level.INFO, "Removed " + Members.display(member) + " (" + member + ") from " + faction.getId()
					+ ": their account was away for " + InactivityRules.DAYS_UNTIL_KICKED + "+ days", null);
		}
		if (closing) {
			for (Guild guild : faction.getGuildHandler().getGuilds()) {
				if (guild != null && guild.getCompany() != null) guild.getCompany().disband();
			}
			HeldRealms.closeAbandoned(faction, now, dataFolder);
			return;
		}

		for (Map.Entry<Guild, String> entry : guildSuccessors.entrySet()) {
			entry.getKey().setLeader(entry.getValue());
			LeaderCharacterListener.refresh(entry.getValue());
			log(Level.INFO, Members.display(entry.getValue()) + " now leads " + entry.getKey().getId()
					+ " after its leader was removed for inactivity", null);
		}
		// Nobody alive is left to lead it: the realm leader appoints one, as after a death.
		for (Guild guild : unled) guild.markLeaderless(guild.getLeader(), now);
		if (elective) {
			faction.succeedDeadLeader(realmLeader, "");
			faction.getGovernment().beginDeathElection(now);
		} else if (replaceRealmLeader) {
			if (realmSuccessor == null) {
				faction.succeedDeadLeader(realmLeader, "");
			} else {
				Guild previous = faction.getGuildHandler().getGuildByMember(realmSuccessor);
				if (previous != null && !previous.isBase()) previous.kick(realmSuccessor);
				faction.getOrCreateMainGuild().addMember(realmSuccessor);
				faction.setLeader(realmSuccessor);
				for (Guild guild : vacated) {
					guild.kick(realmSuccessor);
					guild.forgetDeparted(realmSuccessor);
					guild.markLeaderless(realmSuccessor, now);
				}
				LeaderCharacterListener.refresh(realmSuccessor);
				log(Level.INFO, Members.display(realmSuccessor) + " now leads " + faction.getId()
						+ " after its leader was removed for inactivity", null);
			}
		}
		for (Guild guild : emptied) {
			if (guild.getCompany() != null) guild.getCompany().disband();
			LeaderlessGuilds.withdrawFromMovements(guild).stream().filter(other -> other != faction).forEach(InactiveKicks::save);
			UpkeepGuildChanges.disbanded(guild);
			faction.getGuildHandler().removeGuild(guild.getId());
			log(Level.INFO, "Disbanded " + guild.getId() + " (" + guild.getIncarnation() + ") in " + faction.getId()
					+ ": every member was away; its treasury of " + (guild.getBank() == null ? 0 : guild.getBank().getWealth()) + " is gone", null);
		}
		faction.updatePrestige();
		save(faction);
	}

	/** The guilds {@code member} leads or was about to inherit, which they give up for the realm. */
	private static List<Guild> openSeats(Faction faction, String member, Map<Guild, String> guildSuccessors) {
		List<Guild> seats = new ArrayList<>();
		for (Guild guild : faction.getGuildHandler().getGuilds()) {
			if (guild == null || guild.isBase()) continue;
			if (!member.equals(guildSuccessors.getOrDefault(guild, guild.getLeader()))) continue;
			guildSuccessors.remove(guild);
			seats.add(guild);
		}
		return seats;
	}

	/** The first member in {@code order} who stays, is alive and is not in {@code taken}. */
	private static String firstStaying(Iterable<String> order, Set<String> leaving, Set<String> taken) {
		for (String member : order) {
			if (member == null || leaving.contains(member) || taken.contains(member)) continue;
			if (alive.test(member)) return member;
		}
		return null;
	}

	/** Tells a player which of their characters were removed while they were away, once. The saved lines are finished texts. */
	public static void tellReturning(Player player) {
		if (player == null) return;
		String account = player.getUniqueId().toString();
		Saved saved = read();
		if (saved == null) return;
		List<String> lines = saved.notices.remove(account);
		if (lines == null || lines.isEmpty()) return;
		if (!write(saved)) return;
		for (String line : lines) player.sendMessage(line);
	}

	private static void addNotices(Map<String, List<String>> added) {
		added.forEach((account, lines) -> pending.computeIfAbsent(account, id -> new ArrayList<>()).addAll(lines));
		Saved saved = read();
		if (saved == null) return;
		pending.forEach((account, lines) -> saved.notices.computeIfAbsent(account, id -> new ArrayList<>()).addAll(lines));
		if (write(saved)) pending.clear();
	}

	private static Saved read() {
		try {
			if (!FILE.exists()) return new Saved();
			Saved saved = JsonUtil.readJson(FILE, Saved.class);
			if (saved == null) return new Saved();
			if (saved.notices == null) saved.notices = new HashMap<>();
			return saved;
		} catch (IOException | RuntimeException error) {
			log(Level.WARNING, "Could not read inactivity notices", error);
			return null;
		}
	}

	private static boolean write(Saved saved) {
		try {
			File parent = FILE.getParentFile();
			if (parent != null && !parent.exists()) parent.mkdirs();
			JsonUtil.writeJsonAtomic(FILE, saved);
			return true;
		} catch (IOException error) {
			log(Level.WARNING, "Could not save inactivity notices", error);
			return false;
		}
	}

	private static void save(Faction faction) {
		if (new Database().saveFactionDurably(faction)) return;
		log(Level.WARNING, "Could not save " + faction.getId() + " after inactivity kicks; it is saved again on shutdown", null);
	}

	public static void resetForTests() {
		pending.clear();
		Cache.inactivityKicksEnabled = true;
		alive = key -> Members.info(key).map(CharacterInfo::alive).orElse(false);
	}

	private static void log(Level level, String message, Throwable error) {
		Logger logger = Logger.getLogger("SimpleFactions");
		if (error == null) logger.log(level, message);
		else logger.log(level, message, error);
	}
}
