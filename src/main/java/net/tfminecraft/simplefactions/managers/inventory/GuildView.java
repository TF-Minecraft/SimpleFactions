package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.government.stability.ReadMemos;
import net.tfminecraft.simplefactions.identity.Members;

import net.tfminecraft.simplefactions.espionage.EspionageService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.economy.FrozenReads;
import net.tfminecraft.simplefactions.guild.branch.Branch;
import net.tfminecraft.simplefactions.guild.income.BranchIncomePreview;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.upgrade.Upgrade;
import net.tfminecraft.simplefactions.guild.upgrade.UpgradeExpansion;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.RelocationPrompt;
import net.tfminecraft.simplefactions.managers.holder.SFInventoryHolder;
import net.tfminecraft.simplefactions.map.provinces.Province;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.managers.ProvinceManager;
import net.tfminecraft.simplefactions.rest.BannerFetcher;
import net.tfminecraft.simplefactions.rest.RestServer;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.utils.FactionRanker;
import net.tfminecraft.simplefactions.enums.MenuItemType;
import net.tfminecraft.simplefactions.enums.RankType;
import net.tfminecraft.simplefactions.enums.SFGUI;
import net.tfminecraft.simplefactions.government.StabilityModifier;
import net.tfminecraft.simplefactions.keys.Keys;

public class GuildView {
	public InventoryManager inv;
	
	public GuildCreator creator = new GuildCreator();
	private ProvinceManager manager;

	private record SharedPreview(ProvinceManager manager, BranchIncomePreview.Prepared prepared, long at) {}
	private static final long PREVIEW_TTL_MS = 30_000;
	private static final long RECALC_DELAY_TICKS = 20;
	private SharedPreview preview;
	/** Reads of the flood this paint started or installed, for a preview copy made in the same paint. */
	private FrozenReads floodReads;
	/** Replaced by tests that outlast a preview. */
	java.util.function.LongSupplier clock = System::currentTimeMillis;
	private org.bukkit.scheduler.BukkitTask pendingRecalc;
	private long recalcRuns;
	/** The run whose background flood is in flight, or 0. */
	private long floodingRun;
	private ProvinceManager.BackgroundFlood flooding;
	private final java.util.Set<String> pendingRepaint = new java.util.HashSet<>();

	public static HashMap<Player, RankType> currentRanking = new HashMap<>();
	public static HashMap<Player, Integer> currentPage = new HashMap<>();

	private static final int INVENTORY_SIZE = 54;

	private static final List<Integer> RESERVED_SLOTS = List.of(
		8, 17, 26, 35, 44,
		45, // prev page
		53  // next page
	);

	private static final int PREV_PAGE_SLOT = 45;
	private static final int NEXT_PAGE_SLOT = 53;

	/** Mercenary company entry. Slot 13 of the guild view already holds the trade breakdown. */
	public static final int COMPANY_SLOT = 19;
	/** Daily gift to the realm. Same column as dividends. Realm guilds do not have one. */
	public static final int DONATION_SLOT = 8;
	public static final int BANNER_RANDOM_SLOT = 28;
	public static final int HOST_FACTION_SLOT = 37;

	
    private static final org.bukkit.NamespacedKey TREASURY_ID = new org.bukkit.NamespacedKey("simplefactions", "treasury-operation");
    private static final org.bukkit.NamespacedKey TREASURY_ACTOR = new org.bukkit.NamespacedKey("simplefactions", "treasury-actor");
    private static final org.bukkit.NamespacedKey TREASURY_GUILD = new org.bukkit.NamespacedKey("simplefactions", "treasury-guild");
    private static final org.bukkit.NamespacedKey TREASURY_LEVEL = new org.bukkit.NamespacedKey("simplefactions", "treasury-level");

    ItemStack treasuryButton(Player player, Guild guild, Branch branch, ItemStack item) {
        var session = Members.session(player).orElse(null);
        if (session == null) return item;
        var meta = item.getItemMeta();
        var data = meta.getPersistentDataContainer();
        data.set(TREASURY_ID, PersistentDataType.STRING, net.tfminecraft.simplefactions.economy.TreasuryActions.newId());
        data.set(TREASURY_ACTOR, PersistentDataType.STRING, net.tfminecraft.simplefactions.database.JsonUtil.GSON.toJson(session));
        data.set(TREASURY_GUILD, PersistentDataType.STRING, guild.getIncarnationId().toString());
        data.set(TREASURY_LEVEL, PersistentDataType.INTEGER, branch.getLevel());
        item.setItemMeta(meta);
        return item;
    }

	public GuildView(InventoryManager inv) {
        this.inv = inv;
    }

	public void setProvinceManager(ProvinceManager manager) {
		this.manager = manager;
	}

	/** Branch rows and their up/down buttons. Income estimates arrive from one background run. */
	private void paintBranches(Player player, Guild guild, Inventory i) {
		boolean leader = guild.isLeader(player);
		BranchIncomePreview.Prepared tradePreview = guild.hasCapital() && leader ? tradePreview() : null;
		List<BranchIncomePreviewService.Request> estimates = new ArrayList<>();
		int group = 0;
		while(group < 10) {
			Branch b = guild.getBranch(group);
			group++;
			if (b == null) continue;
			i.setItem(group+28, creator.createBranchItem(player, guild, b));
			if(leader) {
				int upgradeSlot = group + 19;
				int downgradeSlot = group + 37;
				i.setItem(upgradeSlot, treasuryButton(player, guild, b, creator.createBranchUpgradeItem(player, guild, b)));
				i.setItem(downgradeSlot, treasuryButton(player, guild, b, creator.createBranchDowngradeItem(player, guild, b)));
				estimates.add(new BranchIncomePreviewService.Request(upgradeSlot, b, 1));
				if (b.getLevel() > 0) {
					estimates.add(new BranchIncomePreviewService.Request(downgradeSlot, b, -1));
				}
			}
		}
		if (tradePreview != null) {
			BranchIncomePreviewService.schedule(player, i, tradePreview, guild, estimates);
		}
	}

	/** Province copy shared by branch previews until the next full recalculation, or for a short while. */
	private BranchIncomePreview.Prepared tradePreview() {
		long now = clock.getAsLong();
		if (preview == null || preview.manager() != manager || now - preview.at() > PREVIEW_TTL_MS
				|| !BranchIncomePreview.current(preview.prepared())) {
			// Reads a flood took stand in for a second capture while they are still fresh; the copy
			// ages from when they were taken.
			preview = floodReads == null || now - floodReads.capturedAt() > PREVIEW_TTL_MS
					? new SharedPreview(manager, BranchIncomePreview.prepare(manager), now)
					: new SharedPreview(manager, BranchIncomePreview.prepare(manager, floodReads), floodReads.capturedAt());
		}
		return preview.prepared();
	}

	/**
	 * One full recalculation after branch clicks settle. Each click restarts the wait, so a run of
	 * clicks costs one flood, then menus showing those guilds repaint with the settled trade.
	 */
	private void recalculateAfterClicks(Guild guild) {
		pendingRepaint.add(guild.getId());
		if (pendingRecalc != null) pendingRecalc.cancel();
		// The flood under way is superseded; its adopt would be skipped anyway.
		if (flooding != null) flooding.cancel();
		flooding = null;
		long run = ++recalcRuns;
		pendingRecalc = org.bukkit.Bukkit.getScheduler().runTaskLater(SimpleFactions.plugin, () -> {
			if (run != recalcRuns) return;
			pendingRecalc = null;
			floodInBackground(run, true);
		}, RECALC_DELAY_TICKS);
	}

	/**
	 * One full recalculation off the server thread for a menu just opened, then menus showing the
	 * guild repaint. Joins a recalculation that is already waiting or running.
	 *
	 * @return the reads of the flood started now, or null when none was
	 */
	private FrozenReads refreshInBackground(Guild guild) {
		pendingRepaint.add(guild.getId());
		if (pendingRecalc != null || (floodingRun != 0 && floodingRun == recalcRuns)) return null;
		floodInBackground(++recalcRuns, true);
		return flooding == null ? null : flooding.reads();
	}

	/**
	 * Floods a copy off the server thread and installs it. When live data was rewritten meanwhile,
	 * floods once more; after that, or if the background run fails, floods on the server thread.
	 */
	private void floodInBackground(long run, boolean retry) {
		ProvinceManager live = manager;
		ProvinceManager.BackgroundFlood flood;
		try {
			flood = live.prepareBackgroundFlood();
		} catch (RuntimeException e) {
			SimpleFactions.plugin.getLogger().log(java.util.logging.Level.WARNING,
					"Could not copy trade for a background recalculation; recalculating on the server thread", e);
			floodingRun = 0;
			flooding = null;
			live.recalculate();
			repaintAfterRecalc(null);
			return;
		}
		floodingRun = run;
		flooding = flood;
		org.bukkit.Bukkit.getScheduler().runTaskAsynchronously(SimpleFactions.plugin, () -> {
			boolean ran;
			try {
				flood.run();
				ran = true;
			} catch (RuntimeException e) {
				SimpleFactions.plugin.getLogger().log(java.util.logging.Level.WARNING,
						"Background trade recalculation failed; recalculating on the server thread", e);
				ran = false;
			}
			boolean finished = ran;
			if (!SimpleFactions.plugin.isEnabled()) return;
			org.bukkit.Bukkit.getScheduler().runTask(SimpleFactions.plugin, () -> {
				// A newer click has its own flood coming; it repaints these guilds too.
				if (run != recalcRuns) return;
				floodingRun = 0;
				flooding = null;
				if (live != manager) return;
				if (!finished || !live.adopt(flood)) {
					if (finished && retry) {
						floodInBackground(run, false);
						return;
					}
					live.recalculate();
					repaintAfterRecalc(null);
					return;
				}
				repaintAfterRecalc(flood.reads());
			});
		});
	}

	/** {@code reads} are those the installed trade was computed from, or null to capture them again. */
	private void repaintAfterRecalc(FrozenReads reads) {
		java.util.Set<String> guilds = new java.util.HashSet<>(pendingRepaint);
		pendingRepaint.clear();
		preview = null;
		paintWith(reads, () -> repaint(guilds));
	}

	private void paintWith(FrozenReads reads, Runnable paint) {
		FrozenReads outer = floodReads;
		floodReads = reads;
		try {
			paint.run();
		} finally {
			floodReads = outer;
		}
	}

	private void repaint(java.util.Set<String> guilds) {
		for (Player viewer : org.bukkit.Bukkit.getOnlinePlayers()) {
			Inventory top = viewer.getOpenInventory().getTopInventory();
			if (!(top.getHolder(false) instanceof SFInventoryHolder holder) || holder.getType() != SFGUI.GUILD_VIEW) continue;
			if (!guilds.contains(holder.getId())) continue;
			Guild shown = FactionManager.getGuildByString(holder.getId());
			if (shown != null) guildView(viewer, shown, top, false);
		}
	}

	public void guildList(Player p) {
		guildList(p, null);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void guildList(Player p, Inventory inv) {
		currentRanking.putIfAbsent(p, RankType.WEALTH);
		currentPage.putIfAbsent(p, 0);
		boolean open = inv == null;
		if(open) inv = SimpleFactions.plugin.getServer()
				.createInventory(new SFInventoryHolder(null, SFGUI.GUILD_LIST), INVENTORY_SIZE, MenuText.title("menu.guild.list-title"));
		populateGuildList(inv, p);
		if(open) p.openInventory(inv);
	}

	public void populateGuildList(Inventory inv, Player p) {
		// Ranking reads every guild's net income, each asking treasuries again; the list only reads.
		withReadMemos(() -> paintGuildList(inv, p));
	}

	private void paintGuildList(Inventory inv, Player p) {
		currentRanking.putIfAbsent(p, RankType.WEALTH);
		currentPage.putIfAbsent(p, 0);
		int page = currentPage.get(p);

		List<Guild> guilds = new FactionRanker().getVisibleRankedGuildList(p, currentRanking.get(p));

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
			Guild g = guilds.get(i);
			inv.setItem(usableSlots.get(i - start), creator.createListItem(p, g));
		}

		inv.setItem(8, DefaultCreator.createRankButton(currentRanking.get(p)));
		if (page > 0) inv.setItem(PREV_PAGE_SLOT, DefaultCreator.createPreviousPageButton());
		if (end < guilds.size()) inv.setItem(NEXT_PAGE_SLOT, DefaultCreator.createNextPageButton());
	}

	public void ledgerView(Player player, Guild guild, Inventory i) {
		ledgerView(player, guild, i, false);
	}

	/**
	 * The summary of every income and expense line sits on top, with money received by source
	 * below it. A realm treasury lists every source; any other guild only receives deposits.
	 * {@code fromGuildView} is kept in the holder flag so Back returns to the menu the ledger
	 * was opened from.
	 */
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void ledgerView(Player player, Guild guild, Inventory i, boolean fromGuildView) {
		if (!EspionageService.canViewExact(player, guild.getFaction())) { EspionageView.foreignLedger(player, guild, inv); return; }
		boolean open = i == null;
		int size = guild.isBase() ? 36 : 27;
		if(i == null) i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(guild.getId(), SFGUI.LEDGER_VIEW, 0, fromGuildView), size, MenuText.title("menu.ledger.title", "guild", guild.getName()));
		i.clear();
		i.setItem(4, creator.createLedgerItem(player, guild));
		if(guild.isBase()) {
			placeCentred(i, 9, List.of(
					creator.createLedgerCitizensItem(guild),
					creator.createLedgerGuildsItem(guild),
					creator.createLedgerVassalsItem(guild),
					creator.createLedgerTributesItem(guild),
					creator.createLedgerTariffsItem(guild),
					creator.createLedgerDepositsItem(guild)));
		} else {
			i.setItem(13, creator.createLedgerDepositsItem(guild));
		}
		i.setItem(i.getSize() - 5, inv.createBackButton(SFGUI.LEDGER_VIEW));
		if(open) player.openInventory(i);
	}

	private static void placeCentred(Inventory i, int rowStart, List<ItemStack> items) {
		int slot = rowStart + (9 - items.size()) / 2;
		for (ItemStack item : items) i.setItem(slot++, item);
	}


	public void guildView(Player player, Guild guild) {
		guildView(player, guild, false);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void guildView(Player player, Guild guild, boolean fromFaction) {
		Inventory i = SimpleFactions.plugin.getServer().createInventory(
				new SFInventoryHolder(guild.getId(), SFGUI.GUILD_VIEW, 0, fromFaction),
				54,
				MenuText.title("menu.guild.view-title"));
		player.openInventory(i);
		guildView(player, guild, i);
	}

    public void guildView(Player player, Guild guild, Inventory i) {
        guildView(player, guild, i, true);
    }

    /**
     * {@code refreshIdleTrade} false skips the background recalculation a guild with no income gets
     * on every open; for repaints after one, so a guild that earns nothing does not refresh forever.
     */
    public void guildView(Player player, Guild guild, Inventory i, boolean refreshIdleTrade) {
		if (!EspionageService.canViewExact(player, guild.getFaction())) {
            EspionageView.guild(i, player, guild, inv);
            return;
        }
		if(manager == null) setProvinceManager(SimpleFactions.getInstance().getProvinceManager());
		// Trade a guild with no income may be stale, and movement power, civil war and pillage
		// read it too. Refresh it off the server thread; the menus repaint when it lands.
		boolean idle = refreshIdleTrade && guild.hasCapital() && guild.getTradeBreakdown().getIncome() == 0;
		FrozenReads reads = idle ? refreshInBackground(guild) : floodReads;
		if(guild.hasCapital()) manager.getIncome(guild);
		manager.recalculateIfNeeded();
		// The menu only reads, but its items ask every guild's net income (the trade breakdown
		// ranks all guilds), and each answer read treasuries from SQLite many times over: about
		// 185 ms per redraw on Dev. One answer per treasury and one stability report per faction
		// hold for one render, as for the chronicle export.
		paintWith(reads, () -> withReadMemos(() -> render(player, guild, i)));
	}

	private static void withReadMemos(Runnable reads) {
		ReadMemos.during(reads);
	}

	private void render(Player player, Guild guild, Inventory i) {
		i.clear();
		if(guild.isMember(player)) i.setItem(1, creator.createMenuItem(player, guild, MenuItemType.BANNER_GET));
		i.setItem(10, creator.createMenuItem(player, guild, MenuItemType.BANNER));
		if(guild.isLeader(player) && !guild.isBase()) i.setItem(BANNER_RANDOM_SLOT, creator.createMenuItem(player, guild, MenuItemType.BANNER_RANDOM));
		i.setItem(11, creator.createMenuItem(player, guild, MenuItemType.LEADER));
		i.setItem(12, creator.createMenuItem(player, guild, MenuItemType.WEALTH));
		i.setItem(15, creator.createMenuItem(player, guild, MenuItemType.MEMBERS));
		if(guild.hasUpgrades()) i.setItem(16, creator.createUpgradesItem(player, guild));
		i.setItem(25, creator.createLoansItem(player, guild));
		Faction target = FactionManager.getMap().getRelocationTarget(player);
		if(target != null && Cache.provincesEnabled) {
			i.setItem(34, creator.createRelocateItem(player, target, guild));
		}
		if(guild.getFaction().isLeader(Members.key(player)) && !guild.isBase()) {
			if(guild.hasCapital()) {
				i.setItem(43, creator.createElevationItem(player, guild));
			}
			i.setItem(34, creator.createEvictionItem(player, guild));
		}
		paintBranches(player, guild, i);
		i.setItem(13, creator.createMenuItem(player, guild, MenuItemType.TRADE_BREAKDOWN));
		i.setItem(14, creator.createLedgerItem(player, guild));
		if (!guild.isBase()) {
			i.setItem(17, creator.createDividendItem(player, guild));
			i.setItem(DONATION_SLOT, creator.createDonationItem(player, guild));
		}
		i.setItem(HOST_FACTION_SLOT, creator.createHostFactionItem(guild));
		i.setItem(COMPANY_SLOT, inv.companyView.creator.createCompanyEntryItem(guild));
		i.setItem(53, inv.createBackButton(SFGUI.GUILD_VIEW));
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void upgradeView(Player player, Guild guild) {
		Inventory i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(guild.getId(), SFGUI.UPGRADE_VIEW), 54, MenuText.title("menu.upgrade.title"));
		upgradeView(player, guild, i);
		player.openInventory(i);
	}

	public void upgradeView(Player player, Guild guild, Inventory i) {
		if (!EspionageService.canViewExact(player, guild.getFaction())) { ReportedMenus.upgrades(i, player, guild, inv); return; }
		i.clear();
		List<Upgrade> upgrades = guild.getUpgrades();
		
		int index = 9;
		for (Upgrade upgrade : upgrades) {
			if (index > 17) break;
			i.setItem(index, creator.createUpgradeItem(player, guild, upgrade));
			
			if (guild.isLeader(player)) {
				i.setItem(index - 9, creator.createUpgradeUpgradeItem(player, guild, upgrade));
				i.setItem(index + 9, creator.createUpgradeDowngradeItem(player, guild, upgrade));
			}
			
			index++;
		}
		
		// Display upgrade queue (3 items at slots 39-41)
		int queueIndex = 0;
		for (var queueItem : guild.getUpgradeQueue()) {
			if (queueIndex >= 3) break;
			i.setItem(39 + queueIndex, creator.createUpgradeQueueItem(queueItem, queueIndex, guild));
			queueIndex++;
		}
		
		i.setItem(53, inv.createBackButton(SFGUI.UPGRADE_VIEW));
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void click(InventoryClickEvent e, Inventory inventory, Player p) {
		if(!(inventory.getHolder(false) instanceof SFInventoryHolder)) return;
		SFInventoryHolder h = (SFInventoryHolder) inventory.getHolder(false);
		if (h.getType() == SFGUI.GUILD_LIST) {
			e.setCancelled(true);

			// Next page
			if (e.getSlot() == NEXT_PAGE_SLOT) {
				currentPage.put(p, currentPage.getOrDefault(p, 0) + 1);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				guildList(p);
				return;
			}

			// Previous page
			if (e.getSlot() == PREV_PAGE_SLOT) {
				currentPage.put(p, Math.max(0, currentPage.getOrDefault(p, 0) - 1));
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				guildList(p);
				return;
			}

			// Rank toggle
			if (e.getSlot() == 8) {
				RankType r = currentRanking.get(p);
				switch (r) {
					case WEALTH -> currentRanking.put(p, RankType.MEMBERS);
					case MEMBERS -> currentRanking.put(p, RankType.TRADE_POWER);
					case TRADE_POWER -> currentRanking.put(p, RankType.INCOME);
					default -> currentRanking.put(p, RankType.WEALTH);
				}
				currentPage.put(p, 0);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				guildList(p);
				return;
			}

			// Open guild
			ItemStack item = e.getCurrentItem();
			if (item == null || !item.hasItemMeta()) return;

			String id = item.getItemMeta()
				.getPersistentDataContainer()
				.get(new NamespacedKey(SimpleFactions.plugin, "id"),
					PersistentDataType.STRING);

			if (id == null) return;

			Guild guild = FactionManager.getGuildByString(id);
			if (guild != null) {
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				guildView(p, guild);
			}
		}
		if(h.getType() == SFGUI.GUILD_VIEW) {
			e.setCancelled(true);
			Guild guild = FactionManager.getGuildByString(h.getId());
			if (guild == null) {
				return;
			}
			if (!EspionageService.canViewExact(p, guild.getFaction())
					&& e.getSlot() != HOST_FACTION_SLOT && e.getSlot() != 53 && e.getSlot() != 14) {
                if (e.getSlot() == 16) upgradeView(p, guild);
                if (e.getSlot() == COMPANY_SLOT) inv.companyView.companyView(p, guild);
                if (e.getSlot() == 25) inv.loanView.loanMainView(p, guild);
                return;
            }
			if (e.getSlot() == 14) { ledgerView(p, guild, null, true); return; }
			if (e.getSlot() == HOST_FACTION_SLOT) {
				Faction faction = guild.getFaction();
				if (faction != null) {
					inv.factionView(p, faction);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				}
				return;
			}
			if(e.getSlot() == BANNER_RANDOM_SLOT) {
				if(!guild.isLeader(p) || guild.isBase()) {
					Texts.send(p, "guild.look.banner-not-leader");
					return;
				}
				BannerFetcher.fetch("guild:" + guild.getId(), patterns -> {
					if(FactionManager.getGuildByString(guild.getId()) != guild || !guild.isLeader(p) || guild.isBase()) return;
					if (patterns == null) {
						if (p.isOnline()) Texts.send(p, "menu.no-banner");
						return;
					}
					guild.setBannerPatterns(patterns);
					BannerFetcher.refreshOpenView(p, SFGUI.GUILD_VIEW, guild.getId(),
							() -> creator.createMenuItem(p, guild, MenuItemType.BANNER));
					if (p.isOnline()) p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				});
			} else if(e.getSlot() == 1) {
				if(!guild.isMember(p)) return;
				ItemStack i = new ItemStack(guild.getBanner());
				p.getInventory().addItem(i);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			} else if(e.getSlot() == 16) {
				if(!guild.isLeader(p)) return;
				upgradeView(p, guild);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				return;
			} else if(e.getSlot() == 34) {
				if(guild.isLeader(p)) {
					if(guild.isBase()) return;
					if(!Cache.requireProvinces(p)) {
						return;
					}
					Faction target = FactionManager.getMap().getRelocationTarget(p);
					if(target == null)  return;
					int province = RestServer.getProvince(p);
					Province prov = SimpleFactions.getInstance().getProvinceManager().get(province);
					if(prov == null || !prov.isValid() || prov.isSea()) return;
					double cost = guild.getRelocationCost(province);
					if(guild.getBank() == null || !Double.isFinite(cost) || cost < 0 || guild.getBank().getWealth() < cost) {
						Texts.send(p, "guild.relocate.cannot-afford");
						p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
						return;
					}
					if(!target.getId().equalsIgnoreCase(guild.getFaction().getId())) {
						if(RelocationPrompt.begin(p, guild, target, province, true, cost)) {
							return;
						}
						FactionManager.requestRelocation(p, guild, target, province, null);
					} else {
						if(RelocationPrompt.begin(p, guild, target, province, false, cost)) {
							return;
						}
						if(!RelocationPrompt.completeIntraFactionRelocate(
								p, guild, target, province, null, cost)) {
							return;
						}
					}
					guildView(p, guild, inventory);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				} else if(guild.getFaction().isLeader(Members.key(p))) {
					if(!guild.canBeEvicted(p)) {
						p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 1f);
						return;
					}
					Faction originalHost = guild.getFaction();
					double cost = guild.getEvictionCost();
					if(originalHost.getGovernment().getPower() < cost) {
						Texts.send(p, "menu.evict.too-poor");
						p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 1f);
						return;
					}
					StabilityModifier modifier = new StabilityModifier("Evicted Guild", -guild.getStabilityEffect(), 1); // stability effect lasts 6 hours
					originalHost.getGovernment().addStabilityModifier(modifier);
					guild.toLandless(false);
					originalHost.getGovernment().spendPower(cost);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					p.closeInventory();
				}
				return;
			} else if(e.getSlot() == 43) {
				if(!guild.getFaction().isLeader(Members.key(p))) return;
				if(!guild.canBeElevated(p)) {
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 1f);
					return;
				}
				double cost = guild.getElevationCost();
				if(guild.getFaction().getGovernment().getPower() < cost) {
					Texts.send(p, "guild.elevate.too-poor");
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 1f);
					return;
				}
				guild.getFaction().getGovernment().spendPower(cost);
				FactionManager.requestElevation(p, guild);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				p.closeInventory();
				return;
			} else if(e.getSlot() == COMPANY_SLOT) {
				if(guild.getCompany() == null) {
					Texts.send(p, "menu.guild.found-company");
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 1f);
					return;
				}
				inv.companyView(p, guild);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				return;
			} else if(e.getSlot() == 25) {
				inv.loanMainView(p, guild);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				return;
			} else if(e.getSlot() == 17) {
				if (guild.isBase() || !guild.isLeader(p)) {
					return;
				}
				inv.setChangingDividend(p, guild);
				return;
			} else if(e.getSlot() == DONATION_SLOT) {
				if (guild.isBase() || !guild.isLeader(p)) {
					return;
				}
				inv.setChangingDonation(p, guild);
				return;
			}
			ItemStack item = e.getCurrentItem();
			ItemMeta meta = item.getItemMeta();
			String data = meta.getPersistentDataContainer().get(Keys.BRANCH_ID, PersistentDataType.STRING);
			if(data != null ) {
				Boolean upgrade = meta.getPersistentDataContainer().get(Keys.BOOLEAN_FLAG, PersistentDataType.BOOLEAN);
				if(upgrade == null) return;
				if(!guild.isLeader(p)) return;
				Branch b = guild.getBranch(data);
				if(b == null) return;
				if (guild.getBank() == null) {
					Texts.send(p, "menu.branch.no-bank");
					return;
				}
                String operation = meta.getPersistentDataContainer().get(TREASURY_ID, PersistentDataType.STRING);
                String captured = meta.getPersistentDataContainer().get(TREASURY_ACTOR, PersistentDataType.STRING);
                String incarnation = meta.getPersistentDataContainer().get(TREASURY_GUILD, PersistentDataType.STRING);
                Integer level = meta.getPersistentDataContainer().get(TREASURY_LEVEL, PersistentDataType.INTEGER);
                if (operation == null || captured == null || level == null || !guild.getIncarnationId().toString().equals(incarnation)) return;
                var session = net.tfminecraft.simplefactions.database.JsonUtil.GSON.fromJson(captured, net.tfminecraft.tlibs.character.CharacterSession.class);
                if (!Members.isCurrent(session) || !session.ref().ownerId().equals(p.getUniqueId())) return;
                Boolean resumed = net.tfminecraft.simplefactions.economy.TreasuryActions.resume(operation, p);
                if (resumed != null) return;
                if (b.getLevel() != level || !net.tfminecraft.simplefactions.economy.TreasuryActions.branch(p, guild, b, upgrade, operation)) return;
                p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
                Texts.send(p, upgrade ? "menu.branch.upgraded" : "menu.branch.downgraded", "branch", MenuText.coloured(b.getName()), "level", b.getLevel());
				// Refresh prestige after the final branch and bank state has been applied.
				if (!upgrade && guild.getFaction() != null) {
					guild.getFaction().updatePrestige();
				}
				// The full flood waits for the clicks to settle; repaint only what the click changed.
				withReadMemos(() -> {
					inventory.setItem(12, creator.createMenuItem(p, guild, MenuItemType.WEALTH));
					inventory.setItem(14, creator.createLedgerItem(p, guild));
					paintBranches(p, guild, inventory);
				});
				recalculateAfterClicks(guild);
			}
		}
		if(h.getType() == SFGUI.UPGRADE_VIEW) {
			e.setCancelled(true);
			Guild guild = FactionManager.getGuildByString(h.getId());
			if (guild == null) return;
			
			ItemStack item = e.getCurrentItem();
			if(item == null || !item.hasItemMeta()) return;
			
			ItemMeta meta = item.getItemMeta();
			String queuePayload = meta.getPersistentDataContainer().get(Keys.QUEUE_CANCEL, PersistentDataType.STRING);
			if (queuePayload != null) {
				if (!guild.isLeader(p)) return;
				inv.openQueueCancelConfirm(p, guild.getFaction(), queuePayload,
						MenuText.name("menu.upgrade.cancel"));
				return;
			}
			String data = meta.getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
			if(data != null) {
				Boolean upgrade = meta.getPersistentDataContainer().get(Keys.BOOLEAN_FLAG, PersistentDataType.BOOLEAN);
				if(upgrade == null) return;
				if(!guild.isLeader(p)) return;
				
				Upgrade u = guild.getUpgrade(data);
				if(u == null) return;
				
				if(!upgrade) {
					// Downgrade logic
					if(u.getLevel() == 0) return;
					u.levelDown();
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					Texts.send(p, "menu.upgrade.downgraded", "upgrade", MenuText.coloured(u.getName()), "level", u.getLevel());
				} else {
					// Upgrade logic - queue the upgrade
					if(guild.getUpgradeQueue().size() == 3) {
						Texts.send(p, "menu.upgrade.queue-full");
						p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
						return;
					}
					Reply frozen = u.isWarRelated()
							? net.tfminecraft.simplefactions.war.freeze.PreparationFreeze.block(guild.getFaction(), Reply.of("war.freeze.war-upgrades"))
							: null;
					if(frozen != null) {
						frozen.send(p);
						p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
						return;
					}
					guild.enqueueUpgrade(u);
					Texts.send(p, "menu.upgrade.upgrade-queued", "upgrade", MenuText.coloured(u.getName()));
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				}
				upgradeView(p, guild, inventory);
			}
		}
	}
}
