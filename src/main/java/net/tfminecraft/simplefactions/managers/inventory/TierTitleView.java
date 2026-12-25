package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.identity.Members;

import java.util.List;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.loaders.TierLoader;
import net.tfminecraft.simplefactions.loaders.TitleLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.managers.TitleManager;
import net.tfminecraft.simplefactions.managers.holder.SFInventoryHolder;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.rest.RestServer;
import net.tfminecraft.simplefactions.tiers.CountyLand;
import net.tfminecraft.simplefactions.tiers.Tier;
import net.tfminecraft.simplefactions.tiers.TitleLand;
import net.tfminecraft.simplefactions.tiers.Title;
import net.tfminecraft.simplefactions.enums.SFGUI;

public class TierTitleView {
	public InventoryManager inv;
	
	public TierTitleCreator creator = new TierTitleCreator();
	
	public TierTitleView(InventoryManager inv) {
		this.inv = inv;                   
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void tierView(Inventory i, Player player, Faction f, boolean open) {
		if(open) {
			i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.TIER_VIEW), 54, MenuText.title("menu.tier.title"));
		}
		if(Members.is(player, f.getLeader())) {
			int slot = 0;
			for(Tier t : TierLoader.get()) {
				i.setItem(slot, creator.createTierItem(f, t, -1));
				if(t.hasAliases()) {
					for(int x = 0; x<t.getAliases().size(); x++) {
						i.setItem(slot+x+1, creator.createTierItem(f, t, x));
					}
				}
				slot +=9;
			}
		}
		i.setItem(53, inv.createBackButton(SFGUI.TIER_VIEW));
		if(open) player.openInventory(i);
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void titleView(Inventory i, Player player, Faction f, boolean open) {
		if(open) {
			i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.TITLE_VIEW), 54, MenuText.title("menu.title.title"));
		}
		Faction pf = FactionManager.getByLeader(Members.key(player));
		String overlord = RelationManager.getOverlord(f);
		if(Members.is(player, f.getLeader())) {
			int slot = 10;
			for(Tier t : TierLoader.get()) {
				if(TitleLoader.getByTier(t).size() > 0) {
					i.setItem(slot, creator.createTierViewItem(f, t, TitleLoader.getByTier(t).size()));
					slot++;
				}
			}
		} else if(pf != null && overlord != null && overlord.equalsIgnoreCase(pf.getId())){
			int slot = 10;
			int added = 0;
			for(Tier t : TierLoader.get()) {
				if(TitleManager.getGrantableTitles(pf, f, t).size() > 0) {
					i.setItem(slot, creator.createTierViewItem(f, t, TitleManager.getGrantableTitles(pf, f, t).size()));
					added++;
					slot++;
				}
			}
			if(added == 0) {
				i.setItem(10, creator.createNoTitleItem());
			}
		} else {
			
		}
		i.setItem(53, inv.createBackButton(SFGUI.TITLE_VIEW));
		if(open) player.openInventory(i);
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void titleTypeView(Inventory i, Player player, Faction f, Tier tier, boolean open, int page) {
		if (page < 0) {
			page = 0;
		}
		if(open) {
			i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.TITLE_TYPE_VIEW, page, false, tier.getId()), 54, MenuText.title("menu.title.type-title", "tier", MenuText.coloured(tier.getName())));
		} else if (i != null && i.getHolder(false) instanceof SFInventoryHolder holder) {
			holder.setPage(page);
		}
		Faction pf = FactionManager.getByLeader(Members.key(player));
		String overlord = RelationManager.getOverlord(f);
		int slot = 0;
		for (int x = 0; x < 53; x++) {
			i.setItem(x, null);
		}
		if(Members.is(player, f.getLeader())) {
			int maxPerPage = 45;
			List<ItemStack> items = creator.getSortedTitleItems(player, f, TitleLoader.getByTier(tier));
			int start = page * maxPerPage;
			int end = Math.min(start + maxPerPage, items.size());

			for (int x = start; x < end; x++) {
				i.setItem(x - start, items.get(x));
				slot++;
			}
			if (page > 0) {
				i.setItem(50, creator.getPageItem("mcicons:icon_back_orange", page-1));
			}
			if (end < items.size()) {
				i.setItem(51, creator.getPageItem("mcicons:icon_next_orange", page+1));
			}
			i.setItem(52, creator.createNewTitleItem(f, tier));
		} else if(pf != null && overlord != null && overlord.equalsIgnoreCase(pf.getId())) {
			for(Title t : TitleManager.getGrantableTitles(pf, f, tier)) {
				i.setItem(slot, creator.createGrantTitleItem(player, f, t));
				slot++;
			}
		}
		i.setItem(53, inv.createBackButton(SFGUI.TITLE_TYPE_VIEW));
		if(open) player.openInventory(i);
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void click(InventoryClickEvent e, Inventory inventory, Player p) {
		ItemStack clicked = e.getCurrentItem();
		if (clicked == null || clicked.getItemMeta() == null) return;
		if(inventory.getHolder(false) instanceof SFInventoryHolder tiers && tiers.getType() == SFGUI.TIER_VIEW) {
			e.setCancelled(true);
			Material type = clicked.getType();
			if(!type.equals(Material.YELLOW_CONCRETE)) return;
			if(!(inventory.getHolder(false) instanceof SFInventoryHolder)) return;
			SFInventoryHolder h = (SFInventoryHolder) inventory.getHolder(false);
			Faction f = FactionManager.getByString(h.getId());
			if (f == null || !f.isLeader(Members.key(p))) return;
			NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "index");
			Integer index = clicked.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
			String tierId = clicked.getItemMeta().getPersistentDataContainer().get(
					new NamespacedKey(SimpleFactions.plugin, "tier"), PersistentDataType.STRING);
			if (!f.getTier().getId().equals(tierId) || index == null
					|| index < -1 || index >= f.getTier().getAliases().size()) return;
			f.getTier().setIndex(index);
			tierView(inventory, p, f, false);
			p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			return;
			
		} else if(inventory.getHolder(false) instanceof SFInventoryHolder titles && titles.getType() == SFGUI.TITLE_VIEW) {
			e.setCancelled(true);
			if(!(inventory.getHolder(false) instanceof SFInventoryHolder)) return;
			SFInventoryHolder h = (SFInventoryHolder) inventory.getHolder(false);
			Faction f = FactionManager.getByString(h.getId());
			if (f == null) return;
			NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
			String s = clicked.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
			Tier t = TierLoader.getByString(s);
			if(t == null) return;
			titleTypeView(null, p, f, t, true, 0);
			p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			return;
			
		} else if(inventory.getHolder(false) instanceof SFInventoryHolder && ((SFInventoryHolder) inventory.getHolder(false)).getType().equals(SFGUI.TITLE_TYPE_VIEW)) {
			e.setCancelled(true);
			Material type = clicked.getType();
			SFInventoryHolder h = (SFInventoryHolder) inventory.getHolder(false);
			Faction f = FactionManager.getByString(h.getId());
			if (f == null) return;
			if(type.equals(Material.WRITABLE_BOOK)) {
				if (!f.isLeader(Members.key(p))) return;
				if (!f.getGovernment().stateReport().status.canFormTitles()) {
					Texts.send(p, "menu.title.unstable", "status", f.getGovernment().stateReport().status.getLabel());
					p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					return;
				}
				NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "tier");
				String tierString = clicked.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
				Tier tier = TierLoader.getByString(tierString);
				if (tier == null || !tier.canForm()) return;
				int needed = creator.getNewTitleCost(f, tier);
				int current = 0;
				Tier lower = TierLoader.getByLevel(tier.getTier()-1);
				if(tier.getId().equalsIgnoreCase("county")) {
					current = CountyLand.countyAt(f, RestServer.getProvince(p)).size();
					if(current == 0) {
						TitleManager.STAND_IN_COUNTY_LAND.send(p);
						return;
					}
					if(current < needed) {
						TitleManager.tooSmallForCounty(current, tier).send(p);
						return;
					}
				} else {
					if(lower == null) return;
					current = TitleLand.pieceAt(f, lower, RestServer.getProvince(p)).titles().size();
					if(current == 0) {
						TitleManager.standInTitles(lower, tier).send(p);
						return;
					}
					if(current < needed) {
						TitleManager.tooFewConnectedTitles(current, lower, tier).send(p);
						return;
					}
				}
				if(RelationManager.getOverlord(f) != null && FactionManager.getByString(RelationManager.getOverlord(f)).getTier().getTier() < tier.getTier()) {
					Texts.send(p, "menu.title.above-liege", "tier", MenuText.coloured(tier.getName()));
					return;
				}
				TitleManager.isFormingTitle.put(p, tier);
				Texts.send(p, "menu.title.ask-name", "tier", MenuText.coloured(tier.getName()));
				p.closeInventory();
				return;
			}
			NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "page");
			Integer page = clicked.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
			if(page != null) {
				Tier tier = TierLoader.getByString(h.getSecondaryId());
				if (tier == null) return;
				titleTypeView(inventory, p, f, tier, false, page);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				// The redraw can leave the clicked slot empty, so it is no longer a title button.
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "id");
			String s = clicked.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
			Title t = TitleLoader.getById(s);
			if(t == null) return;
			key = new NamespacedKey(SimpleFactions.plugin, "type");
			String action = clicked.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
			
			if("claim".equalsIgnoreCase(action)) {
				if(!type.equals(Material.YELLOW_CONCRETE)) return;
				if (!f.isLeader(Members.key(p)) || FactionManager.getTitleOwner(t) != null
						|| !t.canBeCreatedBy(f, TitleManager.getProvinces(f), TitleManager.getTitles(f),
								f.getGovernment().deJureScore())) return;
				if (f.getGovernment() != null && !f.getGovernment().stateReport().status.canFormTitles()) {
					Texts.send(p, "menu.title.unstable", "status", f.getGovernment().stateReport().status.getLabel());
					p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					return;
				}
				String o = RelationManager.getOverlord(f);
				if(o != null) {
					Faction overlord = FactionManager.getByString(o);
					if(overlord != null) {
						if(t.getTier().getTier() > overlord.getTier().getTier()) {
							Texts.send(p, "menu.title.above-overlord");
							p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
							return;
						}
					}
				}		
				
				f.addTitle(t);
				titleTypeView(inventory, p, f, t.getTier(), false, h.getPage());
				Texts.send(p, "menu.title.claimed", "title", Texts.name(t.getName()));
				p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
			} else if("grant".equalsIgnoreCase(action)) {
				if(!type.equals(Material.GREEN_CONCRETE)) return;
				Faction pf = FactionManager.getByLeader(Members.key(p));
				if(pf == null || !pf.getId().equalsIgnoreCase(RelationManager.getOverlord(f))
						|| !TitleManager.getGrantableTitles(pf, f, t.getTier()).contains(t)) return;
				
				f.addTitle(t);
				pf.removeTitle(t);
				if(TitleManager.getGrantableTitles(pf, f, t.getTier()).size() > 0) titleTypeView(inventory, p, f, t.getTier(), false, h.getPage());
				else titleView(null, p, f, true);
				Texts.send(p, "menu.title.granted", "faction", Texts.name(f.getName()), "title", Texts.name(t.getName()));
				p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
			}
			return;
			
		}
	}
}
