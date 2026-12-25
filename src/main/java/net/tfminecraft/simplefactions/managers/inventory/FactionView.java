package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.identity.Members;

import net.tfminecraft.simplefactions.espionage.EspionageService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

import org.bukkit.NamespacedKey;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.diplomacy.coalition.Coalition;
import net.tfminecraft.simplefactions.diplomacy.coalition.CoalitionService;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.holder.SFInventoryHolder;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.rest.BannerFetcher;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.government.stability.ReadMemos;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.utils.FactionRanker;
import net.tfminecraft.simplefactions.enums.MenuItemType;
import net.tfminecraft.simplefactions.enums.RankType;
import net.tfminecraft.simplefactions.enums.SFGUI;

public class FactionView {
	public InventoryManager inv;
	
	public FactionCreator creator = new FactionCreator();
	public GuildCreator guildCreator = new GuildCreator();
	
	FactionRanker r = new FactionRanker();
	FactionListItems listItems = new FactionListItems(FactionListItems.MAX_AGE_NANOS, System::nanoTime);
	public static HashMap<Player, RankType> currentRanking = new HashMap<>();
	public static HashMap<Player, Integer> currentPage = new HashMap<>();

	private static final int INVENTORY_SIZE = 54;

	private static final List<Integer> RESERVED_SLOTS = List.of(
		8,   // Rank toggle
		17, 26, 35, 44, // Right-side column
		45,  // Previous page
		53   // Next page
	);

	private static final int PREV_PAGE_SLOT = 45;
	private static final int NEXT_PAGE_SLOT = 53;
	
	public FactionView(InventoryManager inv) {
		this.inv = inv;
	}
	
	public void factionList(Player player) {
		factionList(player, null);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void factionList(Player player, Inventory inv) {
		currentRanking.putIfAbsent(player, RankType.PRESTIGE);
		currentPage.putIfAbsent(player, 0);
		boolean open = inv == null;
		if(open) inv = SimpleFactions.plugin.getServer()
				.createInventory(new SFInventoryHolder(null, SFGUI.FACTION_LIST), INVENTORY_SIZE, MenuText.title("menu.faction.list-title"));
		populateFactionList(inv, player);
		if(open) player.openInventory(inv);
	}

	public void populateFactionList(Inventory inv, Player player) {
		populateFactionList(inv, player, false);
	}

	/** The periodic redraw of an open list, which may reuse rows built in the last few seconds. */
	public void refreshFactionList(Inventory inv, Player player) {
		populateFactionList(inv, player, true);
	}

	public void forgetListItems(UUID viewer) {
		listItems.forget(viewer);
	}

	private void populateFactionList(Inventory inv, Player player, boolean refresh) {
		currentRanking.putIfAbsent(player, RankType.PRESTIGE);
		currentPage.putIfAbsent(player, 0);
		int page = currentPage.get(player);

		List<Faction> factions = r.getVisibleRankedList(player, currentRanking.get(player));

		List<Integer> usableSlots = new ArrayList<>();
		for (int i = 0; i < INVENTORY_SIZE; i++) {
			if (!RESERVED_SLOTS.contains(i)) {
				usableSlots.add(i);
			}
		}

		inv.clear();
		int factionsPerPage = usableSlots.size();
		int startIndex = page * factionsPerPage;
		int endIndex = Math.min(startIndex + factionsPerPage, factions.size());

		FactionListItems.Drawing rows = listItems.begin(player, refresh);
		for (int i = startIndex; i < endIndex; i++) {
			Faction f = factions.get(i);
			int slot = usableSlots.get(i - startIndex);
			inv.setItem(slot, rows.item(f, EspionageService.canViewExact(player, f), () -> creator.createListItem(player, f)));
		}
		rows.end();

		inv.setItem(8, DefaultCreator.createRankButton(currentRanking.get(player)));

		if (page > 0) {
			inv.setItem(PREV_PAGE_SLOT, DefaultCreator.createPreviousPageButton());
		}
		if (endIndex < factions.size()) {
			inv.setItem(NEXT_PAGE_SLOT, DefaultCreator.createNextPageButton());
		}
	}

	public void factionView(Player player, Faction f) {
		factionView(player, f, null);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void factionView(Player player, Faction f, Inventory i) {
		boolean open = i == null;
		if(open) i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.FACTION_VIEW), 54, MenuText.title("menu.faction.view-title"));
		if (!EspionageService.canViewExact(player, f)) {
			EspionageView.foreign(i, player, f, inv);
			// Coalitions are public, so even a foreign view shows them.
			i.setItem(22, CoalitionView.factionItem(f));
			if (open) player.openInventory(i);
			return;
		}
		// The items read the faction's and guilds' incomes and stability, each asking treasuries
		// again; the render only reads, so one answer per treasury and one report per faction hold.
		Inventory view = i;
		ReadMemos.during(() -> paintExact(player, f, view));
		if(open) player.openInventory(i);
	}

	private void paintExact(Player player, Faction f, Inventory i) {
		i.clear();
		i.setItem(20, EspionageService.isOwn(player, f) ? EspionageView.positionButton() : EspionageView.foreignPositionsItem(player, f));
		if(f.getMembers().contains(Members.key(player))) i.setItem(1, creator.createMenuItem(player, f, MenuItemType.BANNER_GET));
		i.setItem(10, creator.createMenuItem(player, f, MenuItemType.BANNER));
		if(Members.is(player, f.getLeader())) i.setItem(19, creator.createMenuItem(player, f, MenuItemType.BANNER_RANDOM));
		i.setItem(11, creator.createMenuItem(player, f, MenuItemType.GOVERNMENT));
		i.setItem(12, creator.createMenuItem(player, f, MenuItemType.WEALTH));
		i.setItem(13, creator.createMenuItem(player, f, MenuItemType.PRESTIGE));
		i.setItem(14, creator.createMenuItem(player, f, MenuItemType.MEMBERS));
		i.setItem(23, creator.createMenuItem(player, f, MenuItemType.GUILDS));
		i.setItem(15, guildCreator.createLedgerItem(player, f.getOrCreateMainGuild()));
		i.setItem(16, creator.createMenuItem(player, f, MenuItemType.MODIFIERS));
		i.setItem(25, creator.createMenuItem(player, f, MenuItemType.TAX));
		i.setItem(28, creator.createMenuItem(player, f, MenuItemType.LAWS));
		i.setItem(29, creator.createMenuItem(player, f, MenuItemType.MILITARY));
		if(f.canDissolve() && f.isLeader(Members.key(player))) i.setItem(30, creator.createDissolveItem(f));
		i.setItem(31, creator.createMenuItem(player, f, MenuItemType.DIPLOMACY));
		i.setItem(32, creator.createMenuItem(player, f, MenuItemType.INSTALLATIONS));
		i.setItem(33, creator.createMenuItem(player, f, MenuItemType.TIER));
		i.setItem(34, creator.createMenuItem(player, f, MenuItemType.TITLES));
		i.setItem(22, CoalitionView.factionItem(f));
		i.setItem(53, this.inv.createBackButton(SFGUI.FACTION_VIEW));
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void factionGuildsView(Player player, Faction f, Inventory i) {
		boolean open = i == null;
		int page = 0;
		if (i != null && i.getHolder(false) instanceof SFInventoryHolder existing) {
			page = existing.getPage();
		}
		if (open) {
			i = SimpleFactions.plugin.getServer().createInventory(
					new SFInventoryHolder(f.getId(), SFGUI.FACTION_GUILDS, page),
					INVENTORY_SIZE,
					MenuText.title("menu.faction.guilds-title"));
		}
		populateFactionGuilds(i, player, f, page);
		if (open) {
			player.openInventory(i);
		}
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void factionGuildsView(Player player, Faction f, int page) {
		Inventory i = SimpleFactions.plugin.getServer().createInventory(
				new SFInventoryHolder(f.getId(), SFGUI.FACTION_GUILDS, page),
				INVENTORY_SIZE,
				MenuText.title("menu.faction.guilds-title"));
		populateFactionGuilds(i, player, f, page);
		player.openInventory(i);
	}

	public void populateFactionGuilds(Inventory inv, Player player, Faction f, int page) {
		// Each row reads a guild's net income, asking treasuries again; the list only reads.
		ReadMemos.during(() -> paintFactionGuilds(inv, player, f, page));
	}

	private void paintFactionGuilds(Inventory inv, Player player, Faction f, int page) {
		List<Guild> guilds = new ArrayList<>(f.getGuildHandler().getGuilds());
		List<Integer> usableSlots = new ArrayList<>();
		for (int i = 0; i < INVENTORY_SIZE; i++) {
			if (!RESERVED_SLOTS.contains(i)) {
				usableSlots.add(i);
			}
		}
		inv.clear();
		int perPage = usableSlots.size();
		int start = page * perPage;
		int end = Math.min(start + perPage, guilds.size());
		for (int i = start; i < end; i++) {
			inv.setItem(usableSlots.get(i - start), guildCreator.createListItem(player, guilds.get(i)));
		}
		if (page > 0) {
			inv.setItem(PREV_PAGE_SLOT, DefaultCreator.createPreviousPageButton());
		}
		if (end < guilds.size()) {
			inv.setItem(NEXT_PAGE_SLOT, DefaultCreator.createNextPageButton());
		}
		inv.setItem(8, this.inv.createBackButton(SFGUI.FACTION_GUILDS));
	}

	// Keep blocking the legacy hotbar action when integrations or older API snapshots emit it.
	@SuppressWarnings("removal")
	public void clickPreventions(InventoryClickEvent e, Inventory inventory, Player p) {
		if(!(inventory != null && inventory.getHolder(false) instanceof SFInventoryHolder)) return;
		if (e.getClickedInventory() == null) return;

		if (e.getView().getTopInventory().equals(e.getClickedInventory())) {
			e.setCancelled(true);
		}
		if (e.getAction() == InventoryAction.HOTBAR_SWAP
			|| e.getAction() == InventoryAction.HOTBAR_MOVE_AND_READD) {
			e.setCancelled(true);
			return;
		}
		if (e.getClick().isShiftClick()) {
			e.setCancelled(true);
		}
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void click(InventoryClickEvent e, Inventory inventory, Player p) {
		clickPreventions(e, inventory, p);
		if(inventory.getHolder(false) instanceof SFInventoryHolder list && list.getType() == SFGUI.FACTION_LIST) {
			e.setCancelled(true);
			// Next page
			if (e.getSlot() == NEXT_PAGE_SLOT) {
				currentPage.put(p, currentPage.getOrDefault(p, 0) + 1);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				factionList(p);
				return;
			}

			// Previous page
			if (e.getSlot() == PREV_PAGE_SLOT) {
				currentPage.put(p, Math.max(0, currentPage.getOrDefault(p, 0) - 1));
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				factionList(p);
				return;
			}
			if(e.getSlot() == 8) {
				RankType ranking = currentRanking.getOrDefault(p, RankType.PRESTIGE);
				currentRanking.put(p, ranking == RankType.PRESTIGE ? RankType.WEALTH
						: ranking == RankType.WEALTH ? RankType.MEMBERS : RankType.PRESTIGE);
				currentPage.put(p, 0);
				factionList(p);
				return;
			} else{
				ItemStack i = e.getCurrentItem();
				if(i == null) return;
				ItemMeta m = i.getItemMeta();
				NamespacedKey id = new NamespacedKey(SimpleFactions.plugin, "id");
				String factionId = m.getPersistentDataContainer().get(id, PersistentDataType.STRING);
				if(factionId == null) return;
				Faction f = FactionManager.getByString(factionId);
				if(f != null) {
					factionView(p, f);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				}
			}
		} else if(inventory.getHolder(false) instanceof SFInventoryHolder view && view.getType() == SFGUI.FACTION_VIEW) {
			e.setCancelled(true);
			if (!(inventory.getHolder(false) instanceof SFInventoryHolder holder)) return;
			Faction viewed = FactionManager.getByString(holder.getId());
			if (viewed == null) return;
			if (e.getSlot() == 22) {
				Coalition coalition = CoalitionService.of(viewed);
				if (coalition == null && !CoalitionService.targeting(viewed).isEmpty()) {
					coalition = CoalitionService.targeting(viewed).get(0);
				}
				if (coalition != null) inv.coalitionView.menu(p, coalition);
				return;
			}
			if (!EspionageService.canViewExact(p, viewed)
					&& e.getSlot() != 23 && e.getSlot() != 31 && e.getSlot() != 53 && e.getSlot() != 15 && e.getSlot() != 20) {
                switch (e.getSlot()) {
                    case 11 -> inv.governmentView(p, viewed, null);
                    case 25 -> inv.taxView(p, viewed);
                    case 28 -> inv.lawView(p, viewed, null);
                    case 29 -> inv.militaryView(null, p, viewed, true);
                    case 32 -> inv.installationsView(null, p, viewed, true);
                    default -> { }
                }
                return;
            }
			if (e.getSlot() == 20) {
				EspionageView.positions(p, viewed, inv);
				return;
			}
			if(e.getSlot() == 28) {
				ItemStack item = e.getCurrentItem();
				ItemMeta m = item.getItemMeta();
				NamespacedKey id = new NamespacedKey(SimpleFactions.plugin, "id");
				String factionId = m.getPersistentDataContainer().get(id, PersistentDataType.STRING);
				if(factionId == null) return;
				Faction f = FactionManager.getByString(factionId);
				if(f != null) {
					inv.lawView(p, f, null);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				}
			} else if(e.getSlot() == 15) {
				if(!(inventory.getHolder(false) instanceof SFInventoryHolder)) return;
				Faction f = FactionManager.getByString(((SFInventoryHolder) inventory.getHolder(false)).getId());
				if(f == null) return;
				inv.ledgerView(p, f.getOrCreateMainGuild(), null);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			} else if(e.getSlot() == 29) {
				ItemStack item = e.getCurrentItem();
				ItemMeta m = item.getItemMeta();
				NamespacedKey id = new NamespacedKey(SimpleFactions.plugin, "id");
				String factionId = m.getPersistentDataContainer().get(id, PersistentDataType.STRING);
				if(factionId == null) return;
				Faction f = FactionManager.getByString(factionId);
				if(f != null) {
					inv.militaryView(null, p, f, true);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				}
			} else if(e.getSlot() == 30) {
				ItemStack item = e.getCurrentItem();
				ItemMeta m = item.getItemMeta();
				NamespacedKey id = new NamespacedKey(SimpleFactions.plugin, "id");
				String factionId = m.getPersistentDataContainer().get(id, PersistentDataType.STRING);
				if(factionId == null) return;
				Faction f = FactionManager.getByString(factionId);
				if(f != null) {
					inv.confirming.put(p, f);
					inv.confirmView(p, f, "dissolve", "true");
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					return;
				}
			} else if(e.getSlot() == 31) {
				ItemStack item = e.getCurrentItem();
				ItemMeta m = item.getItemMeta();
				NamespacedKey id = new NamespacedKey(SimpleFactions.plugin, "id");
				String factionId = m.getPersistentDataContainer().get(id, PersistentDataType.STRING);
				if(factionId == null) return;
				Faction f = FactionManager.getByString(factionId);
				if(f != null) {
					inv.diplomacyListView(null, p, f, true);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				}
			} else if(e.getSlot() == 32) {
				ItemStack item = e.getCurrentItem();
				ItemMeta m = item.getItemMeta();
				NamespacedKey id = new NamespacedKey(SimpleFactions.plugin, "id");
				String factionId = m.getPersistentDataContainer().get(id, PersistentDataType.STRING);
				if(factionId == null) return;
				Faction f = FactionManager.getByString(factionId);
				if(f != null) {
					inv.installationsView(null, p, f, true);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				}
			} else if(e.getSlot() == 11) {
				ItemStack item = e.getCurrentItem();
				ItemMeta m = item.getItemMeta();
				NamespacedKey id = new NamespacedKey(SimpleFactions.plugin, "id");
				String factionId = m.getPersistentDataContainer().get(id, PersistentDataType.STRING);
				if(factionId == null) return;
				Faction f = FactionManager.getByString(factionId);
				if(f != null) {
					inv.governmentView(p, f, null);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				}
			} else if(e.getSlot() == 33) {
				ItemStack item = e.getCurrentItem();
				ItemMeta m = item.getItemMeta();
				NamespacedKey id = new NamespacedKey(SimpleFactions.plugin, "id");
				String factionId = m.getPersistentDataContainer().get(id, PersistentDataType.STRING);
				if(factionId == null) return;
				Faction f = FactionManager.getByString(factionId);
				if(f != null && Members.is(p, f.getLeader())) {
					inv.tierView(null, p, f, true);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				}
			} else if(e.getSlot() == 34) {
				ItemStack item = e.getCurrentItem();
				ItemMeta m = item.getItemMeta();
				NamespacedKey id = new NamespacedKey(SimpleFactions.plugin, "id");
				String factionId = m.getPersistentDataContainer().get(id, PersistentDataType.STRING);
				if(factionId == null) return;
				Faction f = FactionManager.getByString(factionId);
				if(f != null) {
					Faction pf = FactionManager.getByLeader(Members.key(p));
					if(pf == null) return;
					String overlord = RelationManager.getOverlord(f);
					if(Members.is(p, f.getLeader()) || (overlord != null && overlord.equalsIgnoreCase(pf.getId()))) {
						inv.titleView(null, p, f, true);
						p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					}
				}
			} else if(e.getSlot() == 19) {
				if(!(inventory.getHolder(false) instanceof SFInventoryHolder)) return;
				SFInventoryHolder h = (SFInventoryHolder) inventory.getHolder(false);
				Faction f = FactionManager.getByString(h.getId());
				if(!f.isLeader(Members.key(p))) return;
				BannerFetcher.fetch("faction:" + f.getId(), patterns -> {
					if (FactionManager.getByString(f.getId()) != f || !f.isLeader(Members.key(p))) return;
					if (patterns == null) {
						if (p.isOnline()) Texts.send(p, "menu.no-banner");
						return;
					}
					f.setBannerPatterns(patterns);
					BannerFetcher.refreshOpenView(p, SFGUI.FACTION_VIEW, f.getId(),
							() -> creator.createMenuItem(p, f, MenuItemType.BANNER));
					if (p.isOnline()) p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				});
			} else if(e.getSlot() == 1) {
				if(!(inventory.getHolder(false) instanceof SFInventoryHolder)) return;
				SFInventoryHolder h = (SFInventoryHolder) inventory.getHolder(false);
				Faction f = FactionManager.getByString(h.getId());
				if (f == null || !f.isMember(Members.key(p))) return;
				ItemStack i = new ItemStack(f.getBanner());
				p.getInventory().addItem(i);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			} else if(e.getSlot() == 25) {
				if(!(inventory.getHolder(false) instanceof SFInventoryHolder)) return;
				SFInventoryHolder h = (SFInventoryHolder) inventory.getHolder(false);
				Faction f = FactionManager.getByString(h.getId());
				inv.taxView(p, f);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			} else if(e.getSlot() == 23) {
				ItemStack item = e.getCurrentItem();
				if (item == null || !item.hasItemMeta()) return;
				ItemMeta m = item.getItemMeta();
				NamespacedKey id = new NamespacedKey(SimpleFactions.plugin, "id");
				String factionId = m.getPersistentDataContainer().get(id, PersistentDataType.STRING);
				if(factionId == null) return;
				Faction f = FactionManager.getByString(factionId);
				if(f != null) {
					factionGuildsView(p, f, null);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				}
			}
		} else if (inventory.getHolder(false) instanceof SFInventoryHolder holder
				&& holder.getType() == SFGUI.FACTION_GUILDS) {
			e.setCancelled(true);
			Faction f = FactionManager.getByString(holder.getId());
			if (f == null) {
				return;
			}
			if (e.getSlot() == NEXT_PAGE_SLOT) {
				factionGuildsView(p, f, holder.getPage() + 1);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				return;
			}
			if (e.getSlot() == PREV_PAGE_SLOT) {
				factionGuildsView(p, f, Math.max(0, holder.getPage() - 1));
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				return;
			}
			ItemStack item = e.getCurrentItem();
			if (item == null || !item.hasItemMeta()) {
				return;
			}
			String id = item.getItemMeta()
					.getPersistentDataContainer()
					.get(new NamespacedKey(SimpleFactions.plugin, "id"), PersistentDataType.STRING);
			if (id == null) {
				return;
			}
			Guild guild = FactionManager.getGuildByString(id);
			if (guild != null) {
				inv.guildView.guildView(p, guild, true);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			}
		}
	}
}
