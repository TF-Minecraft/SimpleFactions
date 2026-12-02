package net.tfminecraft.simplefactions.inactivity;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.identity.Members;

/**
 * Inactivity is counted per Minecraft account, not per character: a member stays active while
 * its player is on with any character. The time comes from the server's own last-seen record,
 * so it is right from the first run, with no history of our own needed.
 */
public final class AccountActivity {
	public static final int UNKNOWN = -1;
	private static final long DAY = 24L * 60L * 60L * 1000L;

	/** Last time the account was on the server in epoch millis, 0 when never; replaced in tests. */
	static Function<UUID, Long> lastSeen = AccountActivity::serverLastSeen;
	/** Whether the account is on the server right now; replaced in tests. */
	static Predicate<UUID> online = id -> Bukkit.getServer() != null && Bukkit.getPlayer(id) != null;
	/** The account that plays a member's character; replaced in tests. */
	static Function<String, Optional<UUID>> accounts = Members::accountId;
	/** Every character key an account has; replaced in tests. */
	static Function<UUID, List<String>> characterKeys = AccountActivity::serverCharacterKeys;

	private AccountActivity() {}

	/** The account that plays a member's character, or empty when unknown. */
	public static Optional<UUID> account(String member) {
		return member == null ? Optional.empty() : accounts.apply(member);
	}

	/** The character being played and every other character of the same account. */
	public static Set<String> accountKeys(Player player, String current) {
		Set<String> keys = new LinkedHashSet<>();
		keys.add(current);
		UUID account = player.getUniqueId();
		if (account != null) keys.addAll(characterKeys.apply(account));
		return keys;
	}

	/** Whole days since the member's account was last on, 0 while it is on; {@link #UNKNOWN} when unknown. */
	public static int daysOffline(String member, long now) {
		return daysOffline(member, now, new HashMap<>());
	}

	/** As {@link #daysOffline(String, long)}, reading each account once per {@code seen} map. */
	public static int daysOffline(String member, long now, Map<UUID, Integer> seen) {
		if (!InactivityRules.isTrackedMember(member)) return UNKNOWN;
		UUID account = account(member).orElse(null);
		if (account == null) return UNKNOWN;
		return seen.computeIfAbsent(account, id -> accountDays(id, now));
	}

	private static int accountDays(UUID account, long now) {
		if (online.test(account)) return 0;
		Long last = lastSeen.apply(account);
		if (last == null || last <= 0) return UNKNOWN;
		return (int) Math.max(0, (now - last) / DAY);
	}

	private static long serverLastSeen(UUID account) {
		if (Bukkit.getServer() == null) return 0;
		org.bukkit.OfflinePlayer player = Bukkit.getOfflinePlayer(account);
		return player == null ? 0 : player.getLastSeen();
	}

	private static List<String> serverCharacterKeys(UUID account) {
		return Members.characters(account).map(list -> list.stream().filter(info -> info != null && info.ref() != null).map(info -> Members.key(info.ref())).toList()).orElse(List.of());
	}

	public static void resetForTests() {
		characterKeys = AccountActivity::serverCharacterKeys;
		lastSeen = AccountActivity::serverLastSeen;
		online = id -> Bukkit.getServer() != null && Bukkit.getPlayer(id) != null;
		accounts = Members::accountId;
	}
}
