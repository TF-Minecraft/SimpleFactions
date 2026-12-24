package net.tfminecraft.simplefactions.diplomacy.coalition;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.managers.LogManager;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.declare.WarDeclareCodeService;

/**
 * Takes the staff code that makes a coalition offensive from chat, the same way
 * {@code DeclareCodePrompt} takes a war code. The code is spent off the main thread,
 * and the coalition changes back on it.
 */
public class CoalitionCodePrompt implements Listener {
	private static final long PROMPT_TIMEOUT_TICKS = 20L * 60;

	private static final Map<Player, Pending> pending = new ConcurrentHashMap<>();

	static final class Pending {
		final String coalitionId;
		final String leaderId;
		final String targetId;
		final AtomicBoolean submitted = new AtomicBoolean();

		Pending(String coalitionId, String leaderId, String targetId) {
			this.coalitionId = coalitionId;
			this.leaderId = leaderId;
			this.targetId = targetId;
		}
	}

	public static void begin(Player player, Faction leader) {
		if (!CoalitionSettings.enabled) {
			CoalitionService.DISABLED.send(player);
			return;
		}
		Coalition coalition = CoalitionService.of(leader);
		if (coalition == null || !coalition.isLeader(leader.getId())) {
			CoalitionService.NOT_LEADER.send(player);
			return;
		}
		if (coalition.isOffensive()) {
			Texts.send(player, "coalition.code.already-offensive");
			return;
		}
		if (CoalitionService.targetLost(coalition)) {
			Texts.send(player, "coalition.code.no-target");
			return;
		}
		Pending state = new Pending(coalition.getId(), leader.getId(), coalition.getTargetId());
		pending.put(player, state);
		Texts.send(player, "coalition.code.ask");
		Texts.send(player, "coalition.code.ask-help");
		new BukkitRunnable() {
			@Override
			public void run() {
				if (!state.submitted.get() && pending.remove(player, state) && player.isOnline()) {
					Texts.send(player, "coalition.code.timed-out");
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
		pending.remove(player, state);
		String code = event.getMessage().trim();
		if (code.isEmpty() || code.equalsIgnoreCase("cancel")) {
			Texts.send(player, "coalition.code.cancelled");
			return;
		}
		Texts.send(player, "coalition.code.checking");
		SimpleFactions plugin = SimpleFactions.getInstance();
		Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
			// Check the kind before spending: a war code typed here must stay usable.
			WarDeclareCodeService.Result checked = WarDeclareCodeService.validate(
					code, state.leaderId, state.targetId, WarDeclareCodeService.Kind.COALITION_OFFENSIVE);
			WarDeclareCodeService.Result result = checked.ok
					? WarDeclareCodeService.redeemCoalition(code, state.leaderId, state.targetId)
					: checked;
			Bukkit.getScheduler().runTask(plugin, () -> apply(player, state, result));
		});
	}

	static void apply(Player player, Pending state, WarDeclareCodeService.Result result) {
		if (!result.ok) {
			if (player.isOnline()) result.error.send(player);
			return;
		}
		Coalition coalition = CoalitionRegistry.get(state.coalitionId);
		if (coalition == null || !coalition.isLeader(state.leaderId) || !coalition.isTarget(state.targetId)) {
			// The code is spent, so this is for staff to sort out.
			LogManager.war("COALITION_CODE_UNUSED coalition=%s leader=%s target=%s",
					state.coalitionId, state.leaderId, state.targetId);
			if (player.isOnline()) {
				Texts.send(player, "coalition.code.outdated");
			}
			return;
		}
		LogManager.war("COALITION_CODE coalition=%s leader=%s target=%s",
				state.coalitionId, state.leaderId, state.targetId);
		CoalitionService.setOffensive(coalition, true);
	}

	@EventHandler
	public void onPlayerQuit(PlayerQuitEvent event) {
		pending.remove(event.getPlayer());
	}
}
