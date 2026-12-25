package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.war.wounds.WarWounds;
import net.tfminecraft.simplefactions.war.freeze.PreparationFreeze;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.army.ExpandResult;
import net.tfminecraft.simplefactions.army.LevyEntry;
import net.tfminecraft.simplefactions.army.Military;
import net.tfminecraft.simplefactions.army.MilitaryExpansion;
import net.tfminecraft.simplefactions.army.Regiment;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompany;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.vehicles.maintenance.VehicleMaintenanceStore;
import net.tfminecraft.simplefactions.vehicles.pool.FactionVehiclePoolLore;
import net.tfminecraft.simplefactions.vehicles.pool.FactionVehiclePoolService;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRecord;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRegistry;
import net.tfminecraft.simplefactions.enums.FactionModifiers;
import net.tfminecraft.simplefactions.keys.Keys;
import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.objects.api.ItemAPI;
import net.tfminecraft.tlibs.utils.TimeFormatter;

public class MilitaryCreator {
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createMilitarySummary(Faction f) {
		Military m = f.getMilitary();
		ItemStack i = new ItemStack(Material.IRON_SWORD, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.military.name", "faction", Texts.name(f.getName())));
		List<String> lore = new ArrayList<String>();
		MenuText.add(lore, "menu.military.soldiers", "offense", m.getManpower(true), "defense", m.getManpower(false));
		if(m.getRawTotalUpkeep() != m.getTotalUpkeep()) MenuText.add(lore, "menu.military.upkeep-from", "upkeep", Formatter.formatMoney(m.getTotalUpkeep()),
				"base", Formatter.formatMoney(m.getRawTotalUpkeep()));
		else MenuText.add(lore, "menu.military.upkeep", "upkeep", Formatter.formatMoney(m.getTotalUpkeep()));
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createQueueItem(MilitaryExpansion e, int x, Faction f) {
		ItemStack i = e.getRegiment().getIcon().clone();
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.military.expanding", "regiment", MenuText.coloured(e.getRegiment().getName())));
		List<String> lore = new ArrayList<String>();
		if(x == 0) {
			MenuText.add(lore, "menu.upgrade.time-left", "time", TimeFormatter.formatTime(e.getTimeLeft()));
			String frozen = PreparationFreeze.frozenLore(PreparationFreeze.freeze(f, net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock.now()));
			if(frozen != null) lore.add(frozen);
		} else {
			MenuText.add(lore, "menu.upgrade.queued");
		}
		MenuText.click(lore, "menu.click.cancel");
		meta.setLore(lore);
		meta.getPersistentDataContainer().set(
				Keys.QUEUE_CANCEL,
				PersistentDataType.STRING,
				QueueCancelPayload.military(f.getId(), x));
		i.setItemMeta(meta);
		return i;
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createRegimentIcon(Faction f, Regiment r) {
		ItemStack i = r.getIcon().clone();
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(r.getName());
		List<String> lore = new ArrayList<String>();
		
		if(!r.isLevy()) {
			if(r.getFreeSlots() > 0) {
				MenuText.add(lore, "menu.military.slots-free", "slots", r.getCurrentSlots(), "free", r.getFreeSlots());
			} else {
				MenuText.add(lore, "menu.military.slots", "slots", r.getCurrentSlots());
			}
			int wounded = WarWounds.woundedSlots(f, r);
			if(wounded > 0) {
				MenuText.add(lore, "menu.military.wounded", "wounded", wounded);
			}
			if(r.sentToOverlord() > 0) {
				MenuText.add(lore, "menu.military.sent-as-levies", "levies", r.sentToOverlord());
			}
			double mod = 1.0 + f.getModifier(FactionModifiers.MILITARY_UPKEEP).getAmount()/100.0;
			MenuText.add(lore, "menu.military.current-upkeep", "upkeep", Formatter.formatMoney(r.getTotalUpkeep(wounded)*mod),
					"each", Formatter.formatMoney(r.getUpkeep()*mod));
		} else {
			int total = 0;
			for(LevyEntry e : r.getEntries()) {
				total += e.getAmount();
			}
			MenuText.add(lore, "menu.report.levies", "slots", total);
			if(total > 0) {
				lore.add(" ");
				MenuText.add(lore, "menu.military.contributors-header");
				int c = 0;
				for(LevyEntry e : r.getEntries()) {
					if(c == 10) break;
					MenuText.add(lore, "menu.military.contributor", "faction", Texts.name(e.getFrom().getName()), "levies", e.getAmount());
					c++;
				}
				if(r.getEntries().size()-10 > 0) {
					MenuText.add(lore, "menu.military.more-contributors", "factions", r.getEntries().size()-10);
				}
			}
		}
		if(r.getDescription().size() > 0) {
			lore.add(" ");
			for(String s : r.getDescription()) {
				lore.add(s);
			}
		}
		ExpandResult expand = f.getMilitary().canExpand(r);
		if (!expand.allowed()) {
			lore.add(" ");
			MenuText.add(lore, "menu.military.blocked", "reason", expand.reason().plain());
		}
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createCompanyRegimentIcon(MercenaryCompany company) {
		Regiment r = company.getRegiment();
		ItemStack i = r.getIcon().clone();
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.company.name", "company", Texts.name(company.getName())));
		List<String> lore = new ArrayList<String>();
		MenuText.add(lore, "menu.military.company-soldiers", "soldiers", company.getFilledSlots(), "slots", company.getSlots());
		MenuText.add(lore, "menu.military.company-note");
		lore.add(" ");
		MenuText.add(lore, "menu.military.company-lore");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createRegimentIncreaseButton(Faction f, Regiment r) {
		ItemAPI api = TLibs.getItemAPI();
		ExpandResult expand = f.getMilitary().canExpand(r);
		ItemStack i = api.getCreator().getItemsAdderItem("mcicons:icon_up_blue");
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name(expand.allowed() ? "menu.military.increase" : "menu.military.increase-blocked",
				"regiment", MenuText.coloured(r.getName())));
		List<String> lore = new ArrayList<String>();
		MenuText.add(lore, "menu.upgrade.time", "time", TimeFormatter.formatTime(r.getExpansionTime()));
		if (!expand.allowed()) {
			lore.add(" ");
			MenuText.add(lore, expand.reason());
		}
		meta.setLore(lore);
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
		meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, f.getId());
		key = new NamespacedKey(SimpleFactions.plugin, "regiment");
		meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, r.getId());
		key = new NamespacedKey(SimpleFactions.plugin, "type");
		meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, "increase");
		i.setItemMeta(meta);
		return i;
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createRegimentDecreaseButton(Faction f, Regiment r) {
		ItemAPI api = TLibs.getItemAPI();
		ItemStack i = api.getCreator().getItemsAdderItem("mcicons:icon_down_blue");
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.military.decrease", "regiment", MenuText.coloured(r.getName())));
		List<String> lore = new ArrayList<String>();
		MenuText.add(lore, "menu.military.decrease-lore");
		meta.setLore(lore);
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
		meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, f.getId());
		key = new NamespacedKey(SimpleFactions.plugin, "regiment");
		meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, r.getId());
		key = new NamespacedKey(SimpleFactions.plugin, "type");
		meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, "decrease");
		i.setItemMeta(meta);
		return i;
	}

	@SuppressWarnings("deprecation")
	public ItemStack createVehiclePoolIcon(Faction f) {
		ItemStack item = IconGetter.getIconOrDefault("vehicle_pool", Material.MINECART);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.vehicle-pool.name"));
		PlayerVehicleRegistry registry = SimpleFactions.plugin == null
				? null
				: SimpleFactions.getVehicleRegistry();
		List<PlayerVehicleRecord> pool = registry == null || f == null
				? List.of()
				: registry.getPoolVehicles(f.getId());
		Set<String> unpaid = Set.of();
		SimpleFactions plugin = SimpleFactions.getInstance();
		if (plugin != null) {
			VehicleMaintenanceStore store = plugin.getVehicleMaintenanceStore();
			if (store != null) {
				unpaid = store.unpaidUuids();
			}
		}
		meta.setLore(FactionVehiclePoolLore.lines(
				pool,
				FactionVehiclePoolService.artillerySlots(f),
				unpaid));
		item.setItemMeta(meta);
		return item;
	}
}
