package net.tfminecraft.simplefactions.war.battle.warband;

import net.tfminecraft.simplefactions.identity.Members;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.war.battle.campaign.warband.CampaignWarbandSignupService;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.ui.BattleInventoryManager;
import net.tfminecraft.simplefactions.war.battle.ui.BattleMenuHolder;
import net.tfminecraft.simplefactions.war.battle.persistence.BattlePersistenceService;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandVehicleRules;

public class WarbandManager implements Listener {
	private static List<Warband> bands = new ArrayList<>();
	private static final BattleInventoryManager inventoryManager = new BattleInventoryManager();

	public static void resetForTests() {
		bands.clear();
	}

	public static Warband getByString(String s) {
		for (Warband w : bands) {
			if (w.getId().equalsIgnoreCase(s)) return w;
		}
		return null;
	}

	public static Warband getByPlayer(Player p) {
		for (Warband w : bands) {
			if (w.hasMember(p)) return w;
		}
		return null;
	}

	public static Warband getByMemberId(java.util.UUID memberId) {
		for (Warband w : bands) {
			if (w.hasMember(memberId)) return w;
		}
		return null;
	}

	public static Warband getByLeader(Player p) {
		for (Warband w : bands) {
			if (w.isLeader(p)) return w;
		}
		return null;
	}

	public static List<Warband> get() {
		return bands;
	}

	public static void addWarband(Warband w) {
		bands.add(w);
	}

	public static void deleteWarband(Warband w) {
		bands.remove(w);
	}

	private Warband getWarbandByItem(ItemStack item) {
		ItemMeta m = item.getItemMeta();
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
		String id = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
		if (id != null) {
			return getByString(id);
		}
		return null;
	}

	public void start() {
		Bukkit.getLogger().info("[SimpleFactions] Starting Warband Manager");
		new BukkitRunnable() {
			public void run() {
				for (Warband w : bands) {
					List<Player> online = w.getOnlineMembers();
					if (online.isEmpty()) continue;
					friendIcon(online);
					allyIcon(online);
				}
				refreshOpenWarbandLists();
			}
		}.runTaskTimer(SimpleFactions.plugin, 0L, 20L);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	private void refreshOpenWarbandLists() {
		for (Player player : Bukkit.getOnlinePlayers()) {
			Inventory top = player.getOpenInventory().getTopInventory();
			if (BattleMenuHolder.kindOf(top) == BattleMenuHolder.Kind.WARBAND_LIST) {
				inventoryManager.refreshList(top);
			}
		}
	}

	private void friendIcon(List<Player> list) {
		for (Player p : list) {
			for (Player t : list) {
				WarbandMarkers.show(p, t, WarbandMarkers.FRIEND);
			}
		}
	}

	private void allyIcon(List<Player> list) {
		Battle b = BattleManager.getBattleByPlayer(list.get(0));
		if (b == null) return;
		for (BattleSide s : b.getSides()) {
			if (!s.hasPlayer(list.get(0))) continue;
			for (Player p : list) {
				for (Warband w : s.getBands()) {
					if (w.hasMember(p)) continue;
					for (Player t : w.getOnlineMembers()) {
						WarbandMarkers.show(p, t, WarbandMarkers.ALLY);
					}
				}
			}
		}
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	@EventHandler
	public void invenClick(InventoryClickEvent e) {
		if (BattleInventoryManager.handlePageClick(e)) return;
		Player p = (Player) e.getWhoClicked();
		if (BattleMenuHolder.kindOf(e.getView().getTopInventory()) == BattleMenuHolder.Kind.WARBAND_LIST) {
			e.setCancelled(true);
			if (e.getCurrentItem() == null) return;
			ItemStack warbandItem = e.getCurrentItem();
			Warband w = getWarbandByItem(warbandItem);
			if (w == null) return;
			if (w.hasMember(p)) {
				Texts.send(p, "warband.join.already-in-this");
				p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
			} else if (WarbandManager.getByMemberId(p.getUniqueId()) != null) {
				Texts.send(p, "warband.join.already-in-one");
				p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				refreshOpenWarbandLists();
				return;
			} else if (w.isFaction()) {
				Faction f = FactionManager.getByMember(Members.key(p));
				if (f == null) {
					Texts.send(p, "warband.join.no-faction");
					refreshOpenWarbandLists();
					return;
				}
				Reply signupError = CampaignWarbandSignupService.signup(p, w, f);
				if (signupError != null) {
					signupError.send(p);
					p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					refreshOpenWarbandLists();
					return;
				}
				Texts.send(p, "warband.joined", "warband", w.getId());
				p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			} else if (w.isLocked()) {
				if (w.isInvited(p)) {
					Reply vehicleError = WarbandVehicleRules.joinBlockedReason(p);
					if (vehicleError != null) {
						vehicleError.send(p);
						p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
						return;
					}
					w.addPlayer(p);
					Texts.send(p, "warband.joined", "warband", w.getId());
					p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				} else {
					Texts.send(p, "warband.join.invite-only");
					p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				}
			} else {
				Reply vehicleError = WarbandVehicleRules.joinBlockedReason(p);
				if (vehicleError != null) {
					vehicleError.send(p);
					p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					return;
				}
				w.addPlayer(p);
				Texts.send(p, "warband.joined", "warband", w.getId());
				p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			}
			BattlePersistenceService.persistWarband(w);
			refreshOpenWarbandLists();
		}
	}
}
