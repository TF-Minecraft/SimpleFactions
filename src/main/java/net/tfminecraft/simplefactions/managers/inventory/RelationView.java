package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.war.declare.WarValidationResult;
import net.tfminecraft.simplefactions.war.declare.WarGoalValidator;
import net.tfminecraft.simplefactions.identity.Members;

import java.util.List;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.diplomacy.Attitude;
import net.tfminecraft.simplefactions.diplomacy.DiplomacyAccess;
import net.tfminecraft.simplefactions.diplomacy.DiplomacyQueries;
import net.tfminecraft.simplefactions.diplomacy.DiplomacyQueries.DiplomacyListEntry;
import net.tfminecraft.simplefactions.diplomacy.Relation;
import net.tfminecraft.simplefactions.diplomacy.RelationType;
import net.tfminecraft.simplefactions.loaders.RelationLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.managers.holder.SFInventoryHolder;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.tiers.Tier;
import net.tfminecraft.simplefactions.enums.SFGUI;
import net.tfminecraft.simplefactions.messages.Reply;

public class RelationView {
	public InventoryManager inv;
	public RelationCreator creator = new RelationCreator();

	private static final int LIST_SIZE = 54;
	private static final int LIST_CONTENT_SLOTS = 45;
	private static final int LIST_PREV_SLOT = 45;
	private static final int LIST_NEXT_SLOT = 52;
	private static final int LIST_BACK_SLOT = 53;
	
	public RelationView(InventoryManager inv) {
		this.inv = inv;
	}

	public void diplomacyListView(Inventory i, Player player, Faction f, boolean open) {
		int page = 0;
		if (!open && i != null && i.getHolder(false) instanceof SFInventoryHolder holder) {
			page = Math.max(0, holder.getPage());
		}
		diplomacyListView(i, player, f, open, page);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void diplomacyListView(Inventory i, Player player, Faction f, boolean open, int page) {
		if (page < 0) {
			page = 0;
		}
		if (open) {
			i = SimpleFactions.plugin.getServer().createInventory(
					new SFInventoryHolder(f.getId(), SFGUI.DIPLOMACY_LIST, page), LIST_SIZE, MenuText.title("menu.diplomacy.list-title"));
		}
		fillDiplomacyList(i, player, f, page);
		if (open) {
			player.openInventory(i);
		}
	}

	private void fillDiplomacyList(Inventory i, Player player, Faction f, int page) {
		i.clear();
		boolean own = f.getMembers() != null && f.getMembers().contains(Members.key(player));
		List<DiplomacyListEntry> entries = own
				? DiplomacyQueries.ownDirectory(f)
				: DiplomacyQueries.foreignList(f);
		if (entries.isEmpty()) {
			i.setItem(0, creator.createNoOfficialRelationsItem());
		} else {
			int start = page * LIST_CONTENT_SLOTS;
			int end = Math.min(start + LIST_CONTENT_SLOTS, entries.size());
			for (int index = start; index < end; index++) {
				DiplomacyListEntry entry = entries.get(index);
				int slot = index - start;
				if (entry.isSeparator()) {
					i.setItem(slot, creator.createDiplomacySeparatorItem());
				} else {
					i.setItem(slot, creator.createDiplomacyListFactionItem(f, entry.getFaction(), own));
				}
			}
			if (page > 0) {
				i.setItem(LIST_PREV_SLOT, DefaultCreator.createPreviousPageButton());
			}
			if (end < entries.size()) {
				i.setItem(LIST_NEXT_SLOT, DefaultCreator.createNextPageButton());
			}
		}
		i.setItem(LIST_BACK_SLOT, inv.createBackButton(SFGUI.DIPLOMACY_LIST));
	}

	private void handleDiplomacyListClick(InventoryClickEvent e, Inventory inventory, Player p, SFInventoryHolder holder) {
		Faction viewed = FactionManager.getByString(holder.getId());
		if (viewed == null) {
			return;
		}
		int page = Math.max(0, holder.getPage());
		boolean own = viewed.getMembers() != null && viewed.getMembers().contains(Members.key(p));
		int slot = e.getSlot();
		if (slot == LIST_PREV_SLOT && page > 0) {
			p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			diplomacyListView(null, p, viewed, true, page - 1);
			return;
		}
		if (slot == LIST_NEXT_SLOT) {
			List<DiplomacyListEntry> entries = own
					? DiplomacyQueries.ownDirectory(viewed)
					: DiplomacyQueries.foreignList(viewed);
			if ((page + 1) * LIST_CONTENT_SLOTS < entries.size()) {
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				diplomacyListView(null, p, viewed, true, page + 1);
			}
			return;
		}
		if (!own) {
			return;
		}
		ItemStack item = e.getCurrentItem();
		NamespacedKey id = new NamespacedKey(SimpleFactions.plugin, "id");
		String factionId = item.getItemMeta().getPersistentDataContainer().get(id, PersistentDataType.STRING);
		if (factionId == null) {
			return;
		}
		Faction target = FactionManager.getByString(factionId);
		if (target == null) {
			return;
		}
		p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
		diplomacyView(null, p, target, true);
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void diplomacyView(Inventory i, Player player, Faction f, boolean open) {
		if(open) {
			i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.DIPLOMACY_VIEW), 54, MenuText.title("menu.diplomacy.view-title"));
		}
		if(!f.getMembers().contains(Members.key(player)) && FactionManager.getByMember(Members.key(player)) != null) {
			Faction pf = FactionManager.getByMember(Members.key(player));
			Relation r = pf.getRelation(f.getId());
			i.setItem(21, creator.createRelationItem(f, pf));
			RelationType trade = pf.getDiplomacyHandler().getTradeRelation(f.getId());
			if(trade != null) {
				i.setItem(20, creator.createTradeAgreementTypeItem(player, trade, f, pf, false));
			} else {
				i.setItem(20, creator.createNoTradeAgreementItem());
			}
			RelationType treaty = pf.getDiplomacyHandler().getTreatyRelation(f.getId());
			if(treaty != null) {
				i.setItem(22, creator.createTreatyTypeItem(player, treaty, f, pf, false));
			} else {
				i.setItem(22, creator.createNoTreatyItem());
			}
			i.setItem(12, creator.createRelationTypeItem(r.getType(), f, pf, false));
			i.setItem(24, creator.createWarButton(f, pf));
			i.setItem(23, creator.createWarReparationsItem(pf, f));
			i.setItem(30, creator.createAttitudeItem(r.getAttitude(), pf, f, false));
			
		}
		i.setItem(53, inv.createBackButton(SFGUI.DIPLOMACY_VIEW));
		if(open) player.openInventory(i);
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void attitudeView(Inventory i, Player player, Faction f, boolean open) {
		Faction origin = FactionManager.getByMember(Members.key(player));
		if (open && !requireDiplomacyAuthority(player, origin)) {
			return;
		}
		if(open) {
			i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.ATTITUDE_VIEW), 27, MenuText.title("menu.diplomacy.attitude-title"));
		}
		for(int x = 0; x<RelationLoader.getAttitudes().size(); x++) {
			int slot = x+10;
			i.setItem(slot, creator.createAttitudeItem(RelationLoader.getAttitudes().get(x), origin, f, true));
		}
		i.setItem(26, inv.createBackButton(SFGUI.ATTITUDE_VIEW));
		if(open) player.openInventory(i);
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void relationView(Inventory i, Player player, Faction f, boolean open) {
		Faction origin = FactionManager.getByMember(Members.key(player));
		if (open && !requireDiplomacyAuthority(player, origin)) {
			return;
		}
		if(open) {
			i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.RELATION_VIEW), 27, MenuText.title("menu.diplomacy.relation-title"));
		}
		int slot = 9;
		for(int x = 0; x<RelationLoader.getTypes().size(); x++) {
			RelationType t = RelationLoader.getTypes().get(x);
			if(!t.isSettable()) continue;
			if(t.isTradeAgreement()) continue;
			if(t.isTreaty()) continue;
			i.setItem(slot, creator.createRelationTypeItem(RelationLoader.getTypes().get(x), f, origin, true));
			slot++;
		}
		i.setItem(26, inv.createBackButton(SFGUI.RELATION_VIEW));
		if(open) player.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void tradeAgreementView(Inventory i, Player player, Faction f, boolean open) {
		Faction origin = FactionManager.getByMember(Members.key(player));
		if (open && !requireDiplomacyAuthority(player, origin)) {
			return;
		}
		if(open) {
			i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.TRADE_AGREEMENT_VIEW), 27, MenuText.title("menu.diplomacy.trade-title"));
		}
		int slot = 9;
		for(int x = 0; x<RelationLoader.getTypes().size(); x++) {
			RelationType t = RelationLoader.getTypes().get(x);
			if(!t.isSettable()) continue;
			if(!t.isTradeAgreement()) continue;
			i.setItem(slot, creator.createTradeAgreementTypeItem(player, RelationLoader.getTypes().get(x), f, origin, true));
			slot++;
		}
		i.setItem(26, inv.createBackButton(SFGUI.TRADE_AGREEMENT_VIEW));
		if(open) player.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void treatyView(Inventory i, Player player, Faction f, boolean open) {
		Faction origin = FactionManager.getByMember(Members.key(player));
		if (open && !requireDiplomacyAuthority(player, origin)) {
			return;
		}
		if(open) {
			i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.TREATY_VIEW), 27, MenuText.title("menu.diplomacy.treaty-title"));
		}
		int slot = 9;
		for(int x = 0; x<RelationLoader.getTypes().size(); x++) {
			RelationType t = RelationLoader.getTypes().get(x);
			if(!t.isSettable()) continue;
			if(!t.isTreaty()) continue;
			i.setItem(slot, creator.createTreatyTypeItem(player, t, f, origin, true));
			slot++;
		}
		i.setItem(26, inv.createBackButton(SFGUI.TREATY_VIEW));
		if(open) player.openInventory(i);
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void click(InventoryClickEvent e, Inventory inventory, Player p) {
		ItemStack item = e.getCurrentItem();
        if (item == null) return;
        
        SFInventoryHolder holder = (SFInventoryHolder) inventory.getHolder(false);
        if (holder == null) return;
        
        e.setCancelled(true);
        
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        
		SFGUI gui = holder.getType();
		if (gui == SFGUI.DIPLOMACY_LIST) {
			handleDiplomacyListClick(e, inventory, p, holder);
			return;
		}
		if(gui == SFGUI.DIPLOMACY_VIEW) {
			e.setCancelled(true);
			if(!(inventory.getHolder(false) instanceof SFInventoryHolder)) return;
			SFInventoryHolder h = (SFInventoryHolder) inventory.getHolder(false);
			Faction f = FactionManager.getByString(h.getId());
			if(!h.getType().equals(SFGUI.DIPLOMACY_VIEW)) return;
			Faction origin = FactionManager.getByMember(Members.key(p));
			if(f == null || origin == null) return;
			if(e.getSlot() == 30 || e.getSlot() == 12 || e.getSlot() == 20 || e.getSlot() == 22) {
				if (origin.getId().equalsIgnoreCase(f.getId())) return;
				if (!requireDiplomacyAuthority(p, origin)) return;
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				if (e.getSlot() == 30) {
					attitudeView(null, p, f, true);
				} else if (e.getSlot() == 12) {
					relationView(null, p, f, true);
				} else if (e.getSlot() == 20) {
					tradeAgreementView(null, p, f, true);
				} else {
					treatyView(null, p, f, true);
				}
			} else if(e.getSlot() == 24) {
				Faction attacker = FactionManager.getByLeader(Members.key(p));
				if (attacker == null) return;
				if (WarManager.exists(attacker, f)) {
					Texts.send(p, "menu.diplomacy.already-at-war");
					return;
				}
				// Refuse a truce up front rather than after the goal is picked.
				WarValidationResult truce = WarGoalValidator.validateTruce(attacker, f);
				if (!truce.isValid()) {
					truce.getMessage().send(p);
					return;
				}
				if(attacker.getRelation(f.getId()).getOpinion() > Cache.warDeclareOpinionThreshold) {
					Texts.send(p, "menu.diplomacy.opinion-too-high");
					return;
				}
				// Leaders browse the goals freely; the staff code is asked for at confirm.
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				inv.openDeclareWarGoalPicker(p, attacker, f);
			}
			
		} else if(gui == SFGUI.ATTITUDE_VIEW) {
			e.setCancelled(true);
			if(!(inventory.getHolder(false) instanceof SFInventoryHolder)) return;
			SFInventoryHolder h = (SFInventoryHolder) inventory.getHolder(false);
			Faction f = FactionManager.getByString(h.getId());
			if(!h.getType().equals(SFGUI.ATTITUDE_VIEW)) return;
			Faction origin = FactionManager.getByMember(Members.key(p));
			if(f == null || origin == null || origin.getId().equalsIgnoreCase(f.getId())) return;
			if (!requireDiplomacyAuthority(p, origin)) return;
			String attitudeId = meta.getPersistentDataContainer().get(new NamespacedKey(SimpleFactions.plugin, "id"), PersistentDataType.STRING);
			Attitude a = RelationLoader.getAttitude(attitudeId);
			if(a == null) return;
			if (!RelationManager.setAttitude(p, a, f, origin)) {
				p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				return;
			}
			p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			diplomacyView(null, p, f, true);
		} else if(gui == SFGUI.RELATION_VIEW) {
			e.setCancelled(true);
			if(e.getCurrentItem().getType().equals(Material.BARRIER)) return;
			if(!(inventory.getHolder(false) instanceof SFInventoryHolder)) return;
			SFInventoryHolder h = (SFInventoryHolder) inventory.getHolder(false);
			Faction f = FactionManager.getByString(h.getId());
			if(!h.getType().equals(SFGUI.RELATION_VIEW)) return;
			NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
			String rid = e.getCurrentItem().getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
			Faction origin = FactionManager.getByMember(Members.key(p));
			
			RelationType r = RelationLoader.getType(rid);
			if(f == null || origin == null || r == null || origin.getId().equalsIgnoreCase(f.getId())) return;
			if (!requireDiplomacyAuthority(p, origin)) return;
			p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			
			if(origin.getRelation(f.getId()).getType().hasLock()) {
				Texts.send(p, "menu.diplomacy.bound", "faction", Texts.name(f.getName()));
				return;
			}
			if(r.isVassalage()) {
				if(!origin.canHaveVassals()) {
					Texts.send(p, "relation.no-vassals");
					return;
				}
				Tier ot = origin.getTier();
				Tier tt = f.getTier();
				if(ot.getTier() < tt.getTier()) {
					Texts.send(p, "menu.diplomacy.tier-too-low");
					return;
				}
			}

			if(RelationManager.atLimit(origin, r)) {
				Texts.send(p, "relation.limit");
				return;
			}

			Reply wartime = RelationManager.wartimeBlock(r, f, origin);
			if(wartime != null) {
				wartime.send(p);
				return;
			}

			RelationType currentRelation = origin.getRelation(f.getId()).getType();
			if(RelationManager.actorLacksCapacity(origin, f, r, currentRelation) || RelationManager.partnerLacksRelationCapacity(origin, f, r)) {
				if(RelationManager.actorLacksCapacity(origin, f, r, currentRelation))
					Texts.send(p, "menu.diplomacy.we-lack");
				if(RelationManager.partnerLacksRelationCapacity(origin, f, r))
					Texts.send(p, "menu.diplomacy.they-lack");
				return;
			}
			
			RelationManager.setRelation(p, r, f, origin, true);
			
			diplomacyView(null, p, f, true);
		} else if(gui.equals(SFGUI.TRADE_AGREEMENT_VIEW)) {
			e.setCancelled(true);
			if(e.getCurrentItem().getType().equals(Material.BARRIER)) return;
			Faction f = FactionManager.getByString(holder.getId());
			NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
			String rid = e.getCurrentItem().getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
			Faction origin = FactionManager.getByMember(Members.key(p));
			
			RelationType r = RelationLoader.getType(rid);
			if(f == null || origin == null || r == null || origin.getId().equalsIgnoreCase(f.getId())) return;
			if (!requireDiplomacyAuthority(p, origin)) return;
			p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			RelationType current = origin.getDiplomacyHandler().getTradeRelation(f.getId());
			RelationType theirCurrent = f.getDiplomacyHandler().getTradeRelation(origin.getId());
			if(current != null && current.hasLock()) {
				Texts.send(p, "menu.diplomacy.bound", "faction", Texts.name(f.getName()));
				return;
			}
			if(current != null && current.equals(r)) {
				RelationManager.endTradeRelation(p, f, origin);
				diplomacyView(null, p, f, true);
				return;
			}

			if(RelationManager.actorLacksCapacity(origin, f, r, current) || RelationManager.partnerLacksOverlayCapacity(origin, f, r, theirCurrent)) {
				if(RelationManager.actorLacksCapacity(origin, f, r, current))
					Texts.send(p, "menu.diplomacy.we-lack");
				if(RelationManager.partnerLacksOverlayCapacity(origin, f, r, theirCurrent))
					Texts.send(p, "menu.diplomacy.they-lack");
				return;
			}
			
			RelationManager.setTradeRelation(p, r, f, origin, true);
			
			diplomacyView(null, p, f, true);
		} else if(gui.equals(SFGUI.TREATY_VIEW)) {
			e.setCancelled(true);
			if(e.getCurrentItem().getType().equals(Material.BARRIER)) return;
			Faction f = FactionManager.getByString(holder.getId());
			NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
			String rid = e.getCurrentItem().getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
			Faction origin = FactionManager.getByMember(Members.key(p));
			
			RelationType r = RelationLoader.getType(rid);
			if(f == null || origin == null || r == null || origin.getId().equalsIgnoreCase(f.getId())) return;
			if (!requireDiplomacyAuthority(p, origin)) return;
			p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			RelationType current = origin.getDiplomacyHandler().getTreatyRelation(f.getId());
			RelationType theirCurrent = f.getDiplomacyHandler().getTreatyRelation(origin.getId());
			if(current != null && current.hasLock()) {
				Texts.send(p, "menu.diplomacy.bound", "faction", Texts.name(f.getName()));
				return;
			}

			if(!r.isClearTreaty() && (RelationManager.actorLacksCapacity(origin, f, r, current) || RelationManager.partnerLacksOverlayCapacity(origin, f, r, theirCurrent))) {
				if(RelationManager.actorLacksCapacity(origin, f, r, current))
					Texts.send(p, "menu.diplomacy.we-lack");
				if(RelationManager.partnerLacksOverlayCapacity(origin, f, r, theirCurrent))
					Texts.send(p, "menu.diplomacy.they-lack");
				return;
			}
			
			RelationManager.setTreatyRelation(p, r, f, origin, true);
			
			diplomacyView(null, p, f, true);
		}
	}

	private boolean requireDiplomacyAuthority(Player p, Faction origin) {
		if (DiplomacyAccess.canManage(p, origin)) {
			return true;
		}
		Texts.send(p, "relation.not-leader");
		p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
		return false;
	}
}
