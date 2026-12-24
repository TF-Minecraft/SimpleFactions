package net.tfminecraft.simplefactions.inactivity;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import net.kyori.adventure.text.Component;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.database.Database;
import net.tfminecraft.simplefactions.database.JsonUtil;
import net.tfminecraft.simplefactions.economy.FrozenReads;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.inactivity.DecayClock.Event;
import net.tfminecraft.simplefactions.managers.BackgroundRecalculation;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.TitleManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.utils.FactionCleanup;
import net.tfminecraft.simplefactions.war.civilwar.wartime.CivilWarBorderLock;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.messages.Texts;

/**
 * Tracks guild output penalties and faction prestige penalties, and sheds land
 * from an inactive faction that holds more provinces than its prestige covers.
 */
public final class InactivityService {
	private static final File FILE = new File("plugins/SimpleFactions/Cache", "inactivity.json");

	// Concurrent: background trade floods read a guild's output factor off the server thread.
	private static final Map<String, DecayClock> guildClocks = new java.util.concurrent.ConcurrentHashMap<>();
	private static final Map<String, DecayClock> factionClocks = new java.util.concurrent.ConcurrentHashMap<>();
	private static long earliestDue = Long.MAX_VALUE;
	private static boolean loaded;
	private static boolean saveBlocked;

	private InactivityService() {}

	public static final class SavedClock {
		public int percent;
		public long nextAt;
	}

	public static final class SavedState {
		public Map<String, SavedClock> guilds = new HashMap<>();
		public Map<String, SavedClock> factions = new HashMap<>();
	}

	public static void load() {
		Map<String, DecayClock> nextGuilds = new HashMap<>();
		Map<String, DecayClock> nextFactions = new HashMap<>();
		try {
			if (FILE.exists()) {
				SavedState state = JsonUtil.readJson(FILE, SavedState.class);
				if (state == null) throw new IOException("Inactivity timer file contains no state");
				readInto(state.guilds, nextGuilds);
				readInto(state.factions, nextFactions);
			}
		} catch (IOException | RuntimeException ex) {
			// Preserve both the last good snapshot and the unreadable source until an explicit reload succeeds.
			loaded = true;
			saveBlocked = true;
			log(Level.WARNING, "Could not read inactivity timers", ex);
			return;
		}
		guildClocks.clear();
		guildClocks.putAll(nextGuilds);
		factionClocks.clear();
		factionClocks.putAll(nextFactions);
		loaded = true;
		saveBlocked = false;
		recomputeEarliest();
	}

	public static void save() {
		if (!loaded || saveBlocked) return;
		try {
			File parent = FILE.getParentFile();
			if (parent != null && !parent.exists()) parent.mkdirs();
			SavedState state = new SavedState();
			writeFrom(guildClocks, state.guilds);
			writeFrom(factionClocks, state.factions);
			JsonUtil.writeJsonAtomic(FILE, state);
		} catch (IOException ex) {
			log(Level.WARNING, "Could not save inactivity timers", ex);
		}
	}

	public static double outputFactor(Guild guild) {
		if (guild == null) return 1.0;
		return InactivityRules.outputFactor(guildPercent(guild.getId()));
	}

	public static int guildPercent(Guild guild) {
		if (guild == null) return 0;
		return guildPercent(guild.getId());
	}

	public static int prestigePercent(Faction faction) {
		if (faction == null || faction.getId() == null) return 0;
		ensureLoaded();
		DecayClock clock = factionClocks.get(faction.getId());
		return clock == null ? 0 : clock.getPercent();
	}

	public static boolean isMemberInactive(String name) {
		if (!InactivityRules.isTrackedMember(name)) return false;
		// Async income previews: TLibs refuses the online lookup off the server thread, and the
		// day counts change on it, so they read the set captured with the preview copy.
		Set<String> frozen = FrozenReads.inactiveMembers();
		if (frozen != null) return frozen.contains(name);
		// The day count is a map read; only a member already past the threshold needs the online lookup.
		if (!InactivityRules.isInactive(FactionCleanup.daysOffline(name))) return false;
		return !isOnline(name);
	}

	/**
	 * Every tracked member inactive right now: past the offline threshold and not playing.
	 * Server thread only. One pass over the day counts, and one character lookup per online
	 * player instead of one per member past the threshold.
	 */
	public static Set<String> captureInactiveMembers() {
		List<String> away = FactionCleanup.membersOffline(InactivityRules::isInactive);
		if (away.isEmpty()) return Set.of();
		Set<String> online = onlineMemberKeys();
		Set<String> inactive = new HashSet<>();
		for (String member : away) {
			if (InactivityRules.isTrackedMember(member) && !online.contains(member)) inactive.add(member);
		}
		return inactive;
	}

	/** The character keys being played now, which is what {@link Members#isOnline} checks per key. */
	private static Set<String> onlineMemberKeys() {
		if (Bukkit.getServer() == null) return Set.of();
		Set<String> keys = new HashSet<>();
		for (Player player : Bukkit.getOnlinePlayers()) {
			String key = Members.key(player);
			if (key != null) keys.add(key);
		}
		return keys;
	}

	/** The members who still count. Inactive members stay in their guild but add nothing to counts. */
	public static List<String> activeOnly(java.util.Collection<String> members) {
		List<String> active = new ArrayList<>();
		if (members == null) return active;
		for (String member : members) {
			if (!isMemberInactive(member)) active.add(member);
		}
		return active;
	}

	public static boolean isFullyInactive(List<String> members) {
		int tracked = 0;
		int inactive = 0;
		if (members == null) return false;
		for (String member : members) {
			if (!InactivityRules.isTrackedMember(member)) continue;
			tracked++;
			if (isMemberInactive(member)) inactive++;
		}
		return InactivityRules.isFullyInactive(tracked, inactive);
	}

	public static void onLogin(Player player) {
		if (player == null) return;
		ensureLoaded();
		String name = Members.key(player);
		if (name == null) return;
		InactiveKicks.tellReturning(player);
		// Inactivity is per account: coming on with one character makes all of its characters active.
		Set<String> keys = AccountActivity.accountKeys(player, name);
		Set<String> returning = new java.util.LinkedHashSet<>();
		for (String key : keys) {
			if (InactivityRules.isInactive(FactionCleanup.daysOffline(key))) returning.add(key);
		}
		FactionCleanup.ping(keys);
		if (returning.isEmpty()) return;

		boolean outputCleared = false;
		boolean anyCleared = false;
		Component cleared = Component.empty();
		for (String key : returning) {
			Faction faction = FactionManager.getByMember(key);
			if (faction == null) continue;
			Guild guild = faction.getGuild(key);
			boolean guildCleared = guild != null && clearClock(guildClocks, guild.getId());
			boolean prestigeCleared = clearClock(factionClocks, faction.getId());
			// The returning member counts toward prestige again, with or without a penalty to clear.
			faction.updatePrestige();
			outputCleared |= guildCleared;
			anyCleared |= guildCleared || prestigeCleared;
			if (guildCleared) cleared = cleared.append(Texts.part("faction.inactive.output-cleared", "guild", Texts.name(guild.getName())));
			if (prestigeCleared) cleared = cleared.append(Texts.part("faction.inactive.prestige-cleared", "faction", Texts.name(faction.getName())));
		}
		if (anyCleared) {
			recomputeEarliest();
			save();
			if (outputCleared) refreshEconomy();
		}
		Texts.send(player, "faction.inactive.active-again", "cleared", cleared);
	}

	/** Start the four-hour wait for groups that just became fully inactive. */
	public static void armAll(List<Faction> factions, long now) {
		ensureLoaded();
		if (factions == null) return;
		boolean changed = false;
		for (Faction faction : factions) {
			if (faction == null) continue;
			if (syncClock(factionClocks, faction.getId(), isFullyInactive(faction.getMembers()), now)) {
				changed = true;
			}
			if (faction.getGuildHandler() == null) continue;
			for (Guild guild : faction.getGuildHandler().getGuilds()) {
				if (guild == null) continue;
				if (syncClock(guildClocks, guild.getId(), isFullyInactive(guild.getMembers()), now)) {
					changed = true;
				}
			}
		}
		if (changed) {
			recomputeEarliest();
			save();
		}
	}

	public static void tickIfDue(List<Faction> factions) {
		ensureLoaded();
		long now = System.currentTimeMillis();
		if (now < earliestDue) return;
		tick(factions, now);
	}

	static void tick(List<Faction> factions, long now) {
		if (factions == null) return;
		boolean outputChanged = false;
		boolean dirty = false;
		for (Faction faction : new ArrayList<>(factions)) {
			if (faction == null) continue;
			try {
				if (faction.getGuildHandler() != null) {
					for (Guild guild : faction.getGuildHandler().getGuilds()) {
						if (guild == null) continue;
						Event event = advance(guildClocks, guild.getId(), isFullyInactive(guild.getMembers()), now);
						if (event == Event.NONE) continue;
						dirty = true;
						if (event == Event.STEPPED) {
							outputChanged = true;
							log(Level.INFO, guild.getName() + " inactivity output is now -" + guildPercent(guild.getId()) + "%", null);
						} else if (event == Event.CLEARED) {
							outputChanged = true;
						}
					}
				}
				Event factionEvent = advance(factionClocks, faction.getId(), isFullyInactive(faction.getMembers()), now);
				if (factionEvent == Event.CLEARED) {
					dirty = true;
					faction.updatePrestige();
				} else if (factionEvent == Event.STEPPED) {
					dirty = true;
					faction.updatePrestige();
					log(Level.INFO, faction.getName() + " inactivity prestige is now -" + prestigePercent(faction) + "%", null);
					if (loseProvinceIfNeeded(faction)) outputChanged = true;
				} else if (factionEvent == Event.ARMED) {
					dirty = true;
				}
			} catch (RuntimeException ex) {
				log(Level.SEVERE, "Inactivity tick failed for " + faction.getId(), ex);
			}
		}
		recomputeEarliest();
		if (dirty) save();
		if (outputChanged) refreshEconomy();
	}

	private static boolean loseProvinceIfNeeded(Faction faction) {
		if (faction.getProvinces() == null || faction.getProvinces().isEmpty()) return false;
		if (CivilWarBorderLock.isLocked(faction)) return false;
		double prestige = faction.getPrestige() == null ? 0 : faction.getPrestige();
		boolean overCap = TitleManager.overProvinceCap(faction);
		if (!InactivityRules.hasTooManyProvinces(prestige, faction.getProvinces().size(), Cache.provinceCost, overCap)) {
			return false;
		}
		Integer provinceId = InactivityRules.nextProvinceToLose(new ArrayList<>(faction.getProvinces()), faction.getCapital());
		if (provinceId == null) return false;
		dropProvince(faction, provinceId);
		log(Level.INFO, faction.getName() + " lost province " + provinceId + " to inactivity", null);
		return true;
	}

	private static void dropProvince(Faction faction, int provinceId) {
		if (faction.getGuildHandler() != null) {
			for (Guild guild : faction.getGuildHandler().getGuilds()) {
				if (guild != null && !guild.isBase() && guild.getCapital() == provinceId) {
					guild.setCapital(-1, false);
				}
			}
		}
		if (faction.getCapital() == provinceId) {
			faction.setCapital(-1, true, false);
		}
		faction.removeProvince(provinceId, true);
		if (FactionManager.getMap() != null && faction.getRGB() != null) {
			FactionManager.getMap().enqueue("nation", faction.getRGB());
		}
		faction.updateTier();
		faction.updatePrestige();
		new Database().saveFaction(faction);
	}

	private static Event advance(Map<String, DecayClock> clocks, String id, boolean fullyInactive, long now) {
		if (id == null) return Event.NONE;
		DecayClock clock = clocks.get(id);
		if (clock == null) {
			if (!fullyInactive) return Event.NONE;
			clock = new DecayClock();
			clocks.put(id, clock);
		}
		Event event = clock.tick(now, fullyInactive);
		if (!clock.isSet()) clocks.remove(id);
		return event;
	}

	/** @return true when the stored clock changed */
	private static boolean syncClock(Map<String, DecayClock> clocks, String id, boolean fullyInactive, long now) {
		if (id == null) return false;
		DecayClock clock = clocks.get(id);
		if (!fullyInactive) {
			if (clock == null || !clock.isSet()) return false;
			clocks.remove(id);
			return true;
		}
		if (clock == null) {
			clock = new DecayClock();
			clocks.put(id, clock);
		}
		return clock.arm(now);
	}

	private static boolean clearClock(Map<String, DecayClock> clocks, String id) {
		if (id == null) return false;
		DecayClock clock = clocks.remove(id);
		return clock != null && clock.isSet();
	}

	private static int guildPercent(String id) {
		// The clock maps are concurrent and refuse a null key; an unnamed guild has no clock.
		if (id == null) return 0;
		ensureLoaded();
		DecayClock clock = guildClocks.get(id);
		return clock == null ? 0 : clock.getPercent();
	}

	private static void ensureLoaded() {
		if (!loaded) load();
	}

	private static void recomputeEarliest() {
		long earliest = Long.MAX_VALUE;
		earliest = earliestOf(guildClocks, earliest);
		earliest = earliestOf(factionClocks, earliest);
		earliestDue = earliest;
	}

	private static long earliestOf(Map<String, DecayClock> clocks, long earliest) {
		for (DecayClock clock : clocks.values()) {
			if (clock.getNextAt() > 0 && clock.getNextAt() < earliest) earliest = clock.getNextAt();
		}
		return earliest;
	}

	private static void readInto(Map<String, SavedClock> saved, Map<String, DecayClock> clocks) {
		if (saved == null) return;
		for (Map.Entry<String, SavedClock> entry : saved.entrySet()) {
			SavedClock data = entry.getValue();
			if (entry.getKey() == null || data == null) continue;
			DecayClock clock = new DecayClock(data.percent, data.nextAt);
			if (clock.isSet()) clocks.put(entry.getKey(), clock);
		}
	}

	private static void writeFrom(Map<String, DecayClock> clocks, Map<String, SavedClock> saved) {
		for (Map.Entry<String, DecayClock> entry : clocks.entrySet()) {
			DecayClock clock = entry.getValue();
			if (clock == null || !clock.isSet()) continue;
			SavedClock data = new SavedClock();
			data.percent = clock.getPercent();
			data.nextAt = clock.getNextAt();
			saved.put(entry.getKey(), data);
		}
	}

	private static boolean isOnline(String member) {
		return Bukkit.getServer() != null && Members.isOnline(member);
	}

	private static void refreshEconomy() {
		try {
			SimpleFactions plugin = SimpleFactions.getInstance();
			if (plugin == null || plugin.getProvinceManager() == null) return;
			// Off the server thread, like the guild menu's flood; it falls back to recalculating here.
			plugin.getProvinceManager().markDirty();
			BackgroundRecalculation.request(plugin, plugin.getProvinceManager());
		} catch (RuntimeException ex) {
			log(Level.WARNING, "Could not refresh guild output after an inactivity change", ex);
		}
	}

	private static void log(Level level, String message, Throwable error) {
		SimpleFactions plugin = SimpleFactions.getInstance();
		if (plugin != null && plugin.getLogger() != null) {
			if (error == null) plugin.getLogger().log(level, message);
			else plugin.getLogger().log(level, message, error);
			return;
		}
		if (error == null) java.util.logging.Logger.getLogger(InactivityService.class.getName()).log(level, message);
		else java.util.logging.Logger.getLogger(InactivityService.class.getName()).log(level, message, error);
	}
}
