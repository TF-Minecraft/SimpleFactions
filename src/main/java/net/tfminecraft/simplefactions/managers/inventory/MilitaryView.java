package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.identity.Members;

import net.tfminecraft.simplefactions.espionage.EspionageService;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.army.ExpandResult;
import net.tfminecraft.simplefactions.army.Regiment;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.managers.holder.SFInventoryHolder;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompany;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.enums.SFGUI;
import net.tfminecraft.simplefactions.keys.Keys;

public class MilitaryView {
	public InventoryManager inv;
	
	public MilitaryCreator creator = new MilitaryCreator();
	
	public MilitaryView(InventoryManager inv) {
		this.inv = inv;
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void militaryView(Inventory i, Player player, Faction f, boolean open) {
		if (!EspionageService.canViewCovert(player, f)) {
            if (open || i == null) i = ReportedMenus.open(player, f.getId(), SFGUI.MILITARY_VIEW, 54, MenuText.title("menu.military.title"));
            ReportedMenus.military(i, player, f, inv);
            if (open) player.openInventory(i);
            return;
        }
		if(open) {
			i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.MILITARY_VIEW), 54, MenuText.title("menu.military.title"));
		}
		for (int slot = 3; slot <= 8; slot++) {
			i.setItem(slot, new ItemStack(Material.AIR, 1));
		}
		for (int slot = 21; slot <= 26; slot++) {
			i.setItem(slot, new ItemStack(Material.AIR, 1));
		}
		var m = f.getMilitary();
		i.setItem(10, creator.createMilitarySummary(f));
		boolean leader = Members.is(player, f.getLeader());
		for(int x = 0; x<m.getRegiments().size(); x++) {
			int slot = x+12;
			Regiment r = m.getRegiments().get(x);
			i.setItem(slot, creator.createRegimentIcon(f, r));
			if(!r.isLevy() && leader) {
				i.setItem(slot - 9, creator.createRegimentIncreaseButton(f, r));
			}
		}
		int next = 12 + m.getRegiments().size();
		MercenaryCompany company = m.getHomeCompany();
		if(company != null) {
			i.setItem(next, creator.createCompanyRegimentIcon(company));
			next++;
		}
		for (int slot = next; slot <= 44; slot++) {
			i.setItem(slot, new ItemStack(Material.AIR, 1));
		}
		// The clear above wipes the row under the regiments. Downgrade buttons go back on after it.
		if (leader) {
			for (int x = 0; x < m.getRegiments().size(); x++) {
				Regiment r = m.getRegiments().get(x);
				if (r.isLevy() || r.getCurrentSlots() <= 0) continue;
				i.setItem(x + 21, creator.createRegimentDecreaseButton(f, r));
			}
		}
		for(int x = 0; x<3; x++) {
			int slot = x+39;
			if(x <m.getQueue().size()) {
				i.setItem(slot, creator.createQueueItem(m.getQueue().get(x), x, f));
			} else {
				i.setItem(slot, new ItemStack(Material.AIR, 1));
			}
			
		}
		i.setItem(49, creator.createVehiclePoolIcon(f));
		i.setItem(53, inv.createBackButton(SFGUI.MILITARY_VIEW));
		if(open) player.openInventory(i);
	}
	
	public void click(InventoryClickEvent e, Inventory inventory, Player p) {
		e.setCancelled(true);
		ItemStack item = e.getCurrentItem();
		if (item == null || !item.hasItemMeta()) return;
		ItemMeta m = item.getItemMeta();

		String queuePayload = m.getPersistentDataContainer().get(Keys.QUEUE_CANCEL, PersistentDataType.STRING);
		if (queuePayload != null) {
			if (!(inventory.getHolder(false) instanceof SFInventoryHolder holder)) return;
			Faction f = FactionManager.getByString(holder.getId());
			if (f == null || !Members.is(p, f.getLeader())) return;
			inv.openQueueCancelConfirm(p, f, queuePayload, MenuText.name("menu.military.cancel-queued"));
			p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			return;
		}

		var key = new org.bukkit.NamespacedKey(SimpleFactions.plugin, "id");
		String factionId = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
		if(factionId == null) return;
		Faction f = FactionManager.getByString(factionId);
		if(f == null) return;
		
		key = new org.bukkit.NamespacedKey(SimpleFactions.plugin, "regiment");
		String regiment = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
		if(regiment == null) return;
		Regiment r = f.getMilitary().getRegiment(regiment);
		if(r == null) return;
		
		key = new org.bukkit.NamespacedKey(SimpleFactions.plugin, "type");
		String type = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
		if(type == null) return;
		if(!Members.is(p, f.getLeader())) return;
		if(type.contentEquals("increase")) {
			if(f.getMilitary().getQueue().size() == 3) {
				Texts.send(p, "menu.military.queue-full");
				return;
			}
			ExpandResult result = f.getMilitary().canExpand(r);
			if (!result.allowed()) {
				result.reason().send(p);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 1f);
			} else {
				Texts.send(p, "menu.military.queued", "regiment", MenuText.coloured(r.getName()));
				f.getMilitary().enqueue(r);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			}
		} else if(type.contentEquals("decrease")) {
			inv.confirmView(p, f, "regiment", r.getId());
			inv.confirming.put(p, f);
			p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			return;
		}
		militaryView(e.getView().getTopInventory(), p, f, false);
	}
}
