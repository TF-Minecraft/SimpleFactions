package net.tfminecraft.simplefactions.war.battle.ui;

import java.util.Locale;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import net.tfminecraft.simplefactions.utils.Permissions;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.events.BattleEndedEvent;
import net.tfminecraft.simplefactions.war.battle.events.BattleStartedEvent;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.kyori.adventure.text.Component;
import net.tfminecraft.tlibs.feedback.Message;

/** Tells online staff when battles start and end, and what other staff did to them. */
public final class BattleStaffNotices implements Listener {

	/** Sends a line to every online staff member except {@code exceptName} (the one who acted). */
	public static void toStaff(Reply reply, String exceptName) {
		Message message = reply.message();
		for (Player player : Bukkit.getOnlinePlayers()) {
			if (isStaff(player) && !player.getName().equalsIgnoreCase(exceptName)) {
				message.send(player);
			}
		}
	}

	static boolean isStaff(Player player) {
		return Permissions.isAdmin(player) || BattlePermissions.isAdmin(player);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onStarted(BattleStartedEvent event) {
		String id = event.getBattleId();
		toStaff(Reply.of("battle.admin.notice-started", "battle", name(id), "type", type(event), "id", id), null);
	}

	// Lowest so the campaign result, which deletes the battle, has not run yet and the name is known.
	@EventHandler(priority = EventPriority.LOWEST)
	public void onEnded(BattleEndedEvent event) {
		String id = event.getBattleId();
		BattleWatchService.clearBattle(id);
		Object casualties = casualties(event.getSideCasualties());
		toStaff(event.hasWinner()
				? Reply.of("battle.admin.notice-won", "battle", name(id), "side", event.getWinningSideId(),
						"casualties", casualties)
				: Reply.of("battle.admin.notice-no-winner", "battle", name(id), "casualties", casualties), null);
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent event) {
		if (BattleWatchService.watching(event.getPlayer().getUniqueId()) != null) {
			BattleWatchService.stop(event.getPlayer());
		}
	}

	private static Component name(String battleId) {
		Battle battle = BattleManager.getByString(battleId);
		return Texts.name(battle == null ? battleId : battle.getDisplayName());
	}

	private static String type(BattleStartedEvent event) {
		return event.getBattleType() == null ? "battle" : event.getBattleType().name().toLowerCase(Locale.ROOT);
	}

	private static Object casualties(Map<String, Integer> sideCasualties) {
		if (sideCasualties == null || sideCasualties.isEmpty()) {
			return "";
		}
		java.util.List<String> parts = new java.util.ArrayList<>();
		sideCasualties.forEach((side, count) -> parts.add(side + " " + count));
		return Reply.of("battle.admin.notice-casualties", "casualties", String.join(", ", parts));
	}
}
