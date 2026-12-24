package net.tfminecraft.simplefactions.war.declare;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;

import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.SimpleFactions;

/**
 * Collects a war declare code from chat, on the {@code RelocationPrompt} pattern:
 * a pending map, a cancelled chat message, and a timeout that gives up quietly.
 * There is no anvil or sign input anywhere in the plugin, so chat is the only way
 * to take free text from a player mid-GUI.
 */
public class DeclareCodePrompt implements Listener {

	private static final long PROMPT_TIMEOUT_TICKS = 20L * 60;

	private static final Map<Player, Pending> pending = new ConcurrentHashMap<>();

	private static class Pending {
		private final WarDeclareRequest request;
		private final String attackerId;
		private final String defenderId;
		private final AtomicBoolean submitted = new AtomicBoolean();

		private Pending(WarDeclareRequest request) {
			this.request = request;
			this.attackerId = request.getAttacker().getId();
			this.defenderId = request.getDefender().getId();
		}
	}

	/** Asks the leader for the code that staff handed them, once they confirm a declaration. */
	public static void begin(Player player, WarDeclareRequest request) {
		if (player == null || request == null) {
			return;
		}
		player.closeInventory();
		Pending state = new Pending(request);
		pending.put(player, state);
		WarDeclareCodeService.clearSession(player);
		Texts.send(player, "war.code.ask");
		Texts.send(player, "war.code.ask-help");
		new BukkitRunnable() {
			@Override
			public void run() {
				if (!state.submitted.get() && pending.remove(player, state) && player.isOnline()) {
					Texts.send(player, "war.code.timed-out");
				}
			}
		}.runTaskLater(SimpleFactions.getInstance(), PROMPT_TIMEOUT_TICKS);
	}

	// Retain Bukkit chat-event ordering and String message semantics for existing integrations.
	@SuppressWarnings("deprecation")
	@EventHandler
	public void onPlayerChat(AsyncPlayerChatEvent event) {
		Player player = event.getPlayer();
		Pending state = pending.get(player);
		if (state == null || !state.submitted.compareAndSet(false, true)) {
			return;
		}

		event.setCancelled(true);
		String code = event.getMessage().trim();
		if (code.isBlank()) {
			if (pending.remove(player, state)) {
				Texts.send(player, "war.code.required");
			}
			return;
		}
		if (code.equalsIgnoreCase("cancel")) {
			if (pending.remove(player, state)) {
				Texts.send(player, "war.code.cancelled");
			}
			return;
		}

		Texts.send(player, "war.code.checking");
		check(player, state, code);
	}

	/**
	 * The gateway call is blocking HTTP, so it runs async and hops back before it
	 * touches a faction or a GUI, following {@code MapSystem.updateMap}.
	 */
	private void check(Player player, Pending state, String code) {
		SimpleFactions plugin = SimpleFactions.getInstance();
		// A hung backend must not leave the leader staring at nothing, so the giving-up
		// message is scheduled up front and the late reply is dropped if it fires.
		new BukkitRunnable() {
			@Override
			public void run() {
				if (!pending.remove(player, state)) {
					return;
				}
				if (player.isOnline()) {
					Texts.send(player, "war.code.no-answer");
				}
			}
		}.runTaskLater(plugin, 20L * Math.max(1, Cache.warDeclareCodeTimeoutSeconds));

		Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
			WarDeclareCodeService.Result result = WarDeclareCodeService.validate(
					code, state.attackerId, state.defenderId);
			Bukkit.getScheduler().runTask(plugin, () -> {
				if (!pending.remove(player, state)) {
					return;
				}
				apply(player, state, code, result);
			});
		});
	}

	private void apply(
			Player player,
			Pending state,
			String code,
			WarDeclareCodeService.Result result) {
		if (!player.isOnline()) {
			return;
		}
		if (!result.ok) {
			result.error.send(player);
			player.playSound(player, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
			return;
		}

		Faction attacker = FactionManager.getByString(state.attackerId);
		Faction defender = FactionManager.getByString(state.defenderId);
		if (attacker == null || defender == null) {
			Texts.send(player, "war.code.faction-gone");
			return;
		}

		WarDeclareCodeService.openSession(player, new WarDeclareCodeService.Session(
				code, state.attackerId, state.defenderId));
		Texts.send(player, "war.code.accepted");
		player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
		FactionManager.getInv().confirmWarDeclareView(player, state.request);
	}

	@EventHandler
	public void onPlayerQuit(PlayerQuitEvent event) {
		pending.remove(event.getPlayer());
		WarDeclareCodeService.clearSession(event.getPlayer());
	}
}
