package net.tfminecraft.simplefactions.war.battle.ui;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;

/**
 * Staff who watch a battle see every side's lives bar without fighting in it. The bars keep
 * them until the battle ends, which removes everyone from its bars.
 */
public final class BattleWatchService {
	private static final Map<UUID, String> WATCHING = new ConcurrentHashMap<>();

	private BattleWatchService() {}

	/** Starts watching {@code battle}, or stops when the player already watches it. */
	public static Reply toggle(Player player, Battle battle) {
		String current = WATCHING.get(player.getUniqueId());
		if (battle.getId().equalsIgnoreCase(current)) {
			return stop(player);
		}
		if (!battle.hasStarted()) {
			return Reply.of("battle.admin.watch-not-running", "battle", Texts.name(battle.getDisplayName()));
		}
		if (battle.getBattleType() == BattleType.RAID) {
			return Reply.of("battle.admin.watch-raid", "id", battle.getId());
		}
		stop(player);
		for (BattleSide side : battle.getSides()) {
			side.addBossBarPlayer(player);
		}
		WATCHING.put(player.getUniqueId(), battle.getId());
		return Reply.of("battle.admin.watching", "battle", Texts.name(battle.getDisplayName()));
	}

	/** Stops watching; quiet when the player watched nothing. */
	public static Reply stop(Player player) {
		String battleId = WATCHING.remove(player.getUniqueId());
		if (battleId == null) {
			return Reply.of("battle.admin.watch-none");
		}
		Battle battle = BattleManager.getByString(battleId);
		if (battle != null && battle.getSideByPlayer(player) == null) {
			for (BattleSide side : battle.getSides()) {
				side.removeBossBarPlayer(player);
			}
		}
		return Reply.of("battle.admin.watch-stopped",
				"battle", Texts.name(battle == null ? battleId : battle.getDisplayName()));
	}

	public static String watching(UUID playerId) {
		return WATCHING.get(playerId);
	}

	/** Forgets everyone watching a battle that ended; its bars already dropped them. */
	public static void clearBattle(String battleId) {
		WATCHING.values().removeIf(id -> id.equalsIgnoreCase(battleId));
	}

	public static void resetForTests() {
		WATCHING.clear();
	}
}
