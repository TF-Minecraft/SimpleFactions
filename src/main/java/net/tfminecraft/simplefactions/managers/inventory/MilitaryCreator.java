package net.tfminecraft.simplefactions.managers.inventory;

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
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;
import net.tfminecraft.tlibs.utils.TimeFormatter;

public class MilitaryCreator {
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createMilitarySummary(Faction f) {
		Military m = f.getMilitary();
		ItemStack i = new ItemStack(Material.IRON_SWORD, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(f.getName()+" §eMilitary");
		List<String> lore = new ArrayList<String>();
		lore.add("§7Total Soldiers: §e"+m.getManpower(true)+"/"+m.getManpower(false)+" §8(Offense/Defense)");
		if(m.getRawTotalUpkeep() != m.getTotalUpkeep()) lore.add("§7Total Upkeep: §e"+Formatter.formatMoney(m.getTotalUpkeep())+"d "+"§8(From §7"+Formatter.formatMoney(m.getRawTotalUpkeep())+"§8)");
		else lore.add("§7Total Upkeep: §e"+Formatter.formatMoney(m.getTotalUpkeep())+"d");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createQueueItem(MilitaryExpansion e, int x, Faction f) {
		ItemStack i = e.getRegiment().getIcon().clone();
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName("§eExpanding "+e.getRegiment().getName());
		List<String> lore = new ArrayList<String>();
		if(x == 0) {
			lore.add("§7Time Left: §e"+TimeFormatter.formatTime(e.getTimeLeft()));
			String frozen = PreparationFreeze.frozenLore(PreparationFreeze.freeze(f, net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock.now()));
			if(frozen != null) lore.add(frozen);
		} else {
			lore.add(StringFormatter.formatHex("#857e59Queued..."));
		}
		lore.add("§cClick to cancel");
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
				lore.add("§7Current Slots: §e"+r.getCurrentSlots()+" §7("+r.getFreeSlots()+" free)");
			} else {
				lore.add("§7Current Slots: §e"+r.getCurrentSlots());
			}
			int wounded = WarWounds.woundedSlots(f, r);
			if(wounded > 0) {
				lore.add("§cWounded: "+wounded+" §7(cannot fight, lost when the war ends)");
			}
			if(r.sentToOverlord() > 0) {
				lore.add(StringFormatter.formatHex("#877e7c("+r.sentToOverlord()+" sent as levies)"));
			}
			double mod = 1.0 + f.getModifier(FactionModifiers.MILITARY_UPKEEP).getAmount()/100.0;
			lore.add("§7Current Upkeep: §e"+Formatter.formatMoney(r.getTotalUpkeep(wounded)*mod)+"d §7("+Formatter.formatMoney(r.getUpkeep()*mod)+"d per slot)");
		} else {
			int total = 0;
			for(LevyEntry e : r.getEntries()) {
				total += e.getAmount();
			}
			lore.add(StringFormatter.formatHex("#d4c9aeTotal Levies: §e"+total));
			if(total > 0) {
				lore.add(" ");
				lore.add(StringFormatter.formatHex("#dbb9b2Contributors:"));
				int c = 0;
				for(LevyEntry e : r.getEntries()) {
					if(c == 10) break;
					lore.add(StringFormatter.formatHex("§7- "+e.getFrom().getName()+"§7: #b5acaa"+e.getAmount()));
					c++;
				}
				if(r.getEntries().size()-10 > 0) {
					lore.add(StringFormatter.formatHex("#877e7c§oAnd "+(r.getEntries().size()-10)+" more..."));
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
			lore.add(StringFormatter.formatHex("#c74d32Blocked"));
			lore.add(StringFormatter.formatHex("#877e7c" + expand.reason().plain()));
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
		meta.setDisplayName(company.getName());
		List<String> lore = new ArrayList<String>();
		lore.add("§7Soldiers: §e"+company.getFilledSlots()+" §7("+company.getSlots()+" slots)");
		lore.add(StringFormatter.formatHex("#877e7cOnly filled slots count toward offense"));
		lore.add(" ");
		lore.add(StringFormatter.formatHex("#a89977The main guild's mercenary company."));
		lore.add(StringFormatter.formatHex("#a89977Slots and upkeep are managed by the company."));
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
		meta.setDisplayName(StringFormatter.formatHex(
				expand.allowed() ? "#baa875Increase "+r.getName() : "#7a706aIncrease "+r.getName()));
		List<String> lore = new ArrayList<String>();
		lore.add("§7Time: §e"+TimeFormatter.formatTime(r.getExpansionTime()));
		if (!expand.allowed()) {
			lore.add(" ");
			lore.add(StringFormatter.formatHex("#c74d32" + expand.reason().plain()));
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
		meta.setDisplayName(StringFormatter.formatHex("#b83232Decrease "+r.getName()));
		List<String> lore = new ArrayList<String>();
		lore.add("§7Decreasing is instantaneous");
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
		meta.setDisplayName("§eVehicle Pool");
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
