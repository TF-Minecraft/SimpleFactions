package net.tfminecraft.simplefactions.war.stats;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.war.battle.ui.BattlePermissions;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;

/**
 * The {@code /battle stats} menu: your record over every battle, your battles, one
 * battle's report with your ranks, and wars. Built only when opened, from the
 * in-memory summaries plus one record file for a battle report.
 */
public final class BattleStatsMenu implements Listener {
	static final int SIZE = 54;
	static final int FIRST_LIST_SLOT = 9;
	static final int PER_PAGE = 36;
	static final int BACK_SLOT = 45;
	static final int NEXT_SLOT = 53;

	/** Marks a stats menu and maps its slots to what a click does. */
	public static final class Holder implements InventoryHolder {
		final Map<Integer, Consumer<Player>> actions = new HashMap<>();
		private Inventory inventory;

		@Override
		public Inventory getInventory() {
			return inventory;
		}
	}

	@EventHandler
	public void onClick(InventoryClickEvent event) {
		if (!(event.getView().getTopInventory().getHolder(false) instanceof Holder holder)) {
			return;
		}
		event.setCancelled(true);
		Consumer<Player> action = holder.actions.get(event.getRawSlot());
		if (action != null && (event.getClick() == ClickType.LEFT || event.getClick() == ClickType.RIGHT)
				&& event.getWhoClicked() instanceof Player player) {
			action.accept(player);
		}
	}

	@EventHandler
	public void onDrag(InventoryDragEvent event) {
		if (event.getView().getTopInventory().getHolder(false) instanceof Holder) {
			event.setCancelled(true);
		}
	}

	/** A player without a character (e.g. a menu left open across a switch) sees nothing. */
	private static boolean noViewer(Player viewer, String key, boolean staff) {
		if (key != null || staff) {
			return false;
		}
		viewer.closeInventory();
		Texts.send(viewer, "battle.stats.no-character");
		return true;
	}

	/** Your record over all battles and the list of battles (all battles for staff). */
	static void home(Player viewer, int page) {
		String key = Members.key(viewer);
		boolean staff = BattlePermissions.isAdmin(viewer);
		if (noViewer(viewer, key, staff)) return;
		List<BattleStatsArchive.Summary> battles = BattleStatsArchive.list(staff ? null : key);
		Holder holder = new Holder();
		Inventory inventory = create(holder,
				staff ? MenuText.title("menu.stats.all-title") : MenuText.title("menu.stats.title"));
		inventory.setItem(4, record(key));
		set(holder, 8, item(Material.FILLED_MAP, MenuText.name("menu.stats.wars"), MenuText.lines("menu.stats.wars-lore")), p -> wars(p, 1));
		int pages = Math.max(1, (battles.size() + PER_PAGE - 1) / PER_PAGE);
		int shown = Math.max(1, Math.min(page, pages));
		List<BattleStatsArchive.Summary> slice = battles.subList((shown - 1) * PER_PAGE, Math.min(battles.size(), shown * PER_PAGE));
		for (int i = 0; i < slice.size(); i++) {
			BattleStatsArchive.Summary summary = slice.get(i);
			set(holder, FIRST_LIST_SLOT + i, battleItem(summary, key), p -> openBattle(p, summary.id(), shown));
		}
		if (battles.isEmpty()) {
			inventory.setItem(22, item(Material.PAPER, MenuText.name("menu.stats.no-battles"), MenuText.lines("menu.stats.no-battles-lore")));
		}
		if (shown > 1) {
			set(holder, BACK_SLOT, item(Material.ARROW, MenuText.name("menu.previous-page"), List.of()), p -> home(p, shown - 1));
		}
		if (shown < pages) {
			set(holder, NEXT_SLOT, item(Material.ARROW, MenuText.name("menu.next-page"),
					MenuText.lines("menu.stats.page", "page", shown + 1, "pages", pages)), p -> home(p, shown + 1));
		}
		viewer.openInventory(inventory);
	}

	/** One battle: what happened, each side, and your numbers with where you ranked. */
	static void battle(Player viewer, BattleRecord record, int backPage) {
		String key = Members.key(viewer);
		Holder holder = new Holder();
		Inventory inventory = create(holder, MenuText.title("menu.stats.battle-title"));
		List<String> info = new ArrayList<>();
		MenuText.add(info, "menu.stats.kind", "kind", BattleStatsView.kind(record), "duration", BattleStatsView.duration(record.endedAt - record.startedAt));
		MenuText.add(info, "menu.stats.date", "date", BattleStatsView.DATE.format(Instant.ofEpochMilli(record.endedAt)));
		if (record.warName != null) MenuText.add(info, "menu.stats.in-war", "war", Texts.name(record.warName));
		if (record.winner == null) MenuText.add(info, "menu.stats.no-winner-reason", "reason", BattleStatsView.reason(record.endReason));
		else MenuText.add(info, "menu.stats.winner", "side", record.winner, "reason", BattleStatsView.reason(record.endReason));
		inventory.setItem(4, item(Material.BOOK, MenuText.name("menu.stats.battle-name", "battle", Texts.name(record.name)), info));
		int[] sideSlots = sideSlots(record.sides.size());
		for (int i = 0; i < sideSlots.length; i++) {
			BattleRecord.SideRecord side = record.sides.get(i);
			inventory.setItem(sideSlots[i], sideItem(record, side));
		}
		FighterStats own = key == null ? null : record.fighter(key);
		if (own != null) {
			inventory.setItem(31, ownItem(record.fighters, own, MenuText.name("menu.stats.you",
					"character", Texts.name(own.name), "side", own.side, "class", BattleStatsView.classSuffix(own))));
		}
		if (BattlePermissions.isAdmin(viewer)) {
			List<String> shares = new ArrayList<>(BattleStatsView.classShares(record));
			MenuText.add(shares, "menu.stats.click-table");
			set(holder, 40, item(Material.WRITABLE_BOOK, MenuText.name("menu.stats.staff-table"), shares), p -> {
				p.closeInventory();
				BattleStatsView.fighterTable(p, record);
			});
		}
		set(holder, BACK_SLOT, item(Material.ARROW, MenuText.button("back"), List.of()), p -> home(p, backPage));
		viewer.openInventory(inventory);
	}

	/** Wars you fought battles in (every war for staff). */
	static void wars(Player viewer, int page) {
		String key = Members.key(viewer);
		boolean staff = BattlePermissions.isAdmin(viewer);
		if (noViewer(viewer, key, staff)) return;
		Map<String, List<BattleStatsArchive.Summary>> wars = new LinkedHashMap<>();
		for (BattleStatsArchive.Summary summary : BattleStatsArchive.list(staff ? null : key)) {
			if (summary.warKey() != null) {
				wars.computeIfAbsent(summary.warKey(), k -> new ArrayList<>()).add(summary);
			}
		}
		Holder holder = new Holder();
		Inventory inventory = create(holder, MenuText.title("menu.stats.wars-title"));
		List<Map.Entry<String, List<BattleStatsArchive.Summary>>> list = new ArrayList<>(wars.entrySet());
		int pages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
		int shown = Math.max(1, Math.min(page, pages));
		List<Map.Entry<String, List<BattleStatsArchive.Summary>>> slice =
				list.subList((shown - 1) * PER_PAGE, Math.min(list.size(), shown * PER_PAGE));
		for (int i = 0; i < slice.size(); i++) {
			Map.Entry<String, List<BattleStatsArchive.Summary>> war = slice.get(i);
			List<BattleStatsArchive.Summary> battles = war.getValue();
			set(holder, FIRST_LIST_SLOT + i, item(Material.FILLED_MAP,
					MenuText.name("menu.stats.war-name", "war", Texts.name(battles.get(0).warName())),
					MenuText.lines("menu.stats.war-lore", "battles", battles.size())), p -> war(p, war.getKey()));
		}
		if (list.isEmpty()) {
			inventory.setItem(22, item(Material.PAPER, MenuText.name("menu.stats.no-war-battles"), List.of()));
		}
		if (shown < pages) {
			set(holder, NEXT_SLOT, item(Material.ARROW, MenuText.name("menu.next-page"), List.of()), p -> wars(p, shown + 1));
		}
		set(holder, BACK_SLOT, item(Material.ARROW, MenuText.button("back"), List.of()), p -> home(p, 1));
		viewer.openInventory(inventory);
	}

	/** One war: its battles, wins per side and your totals with where you ranked. */
	static void war(Player viewer, String warKey) {
		String key = Members.key(viewer);
		boolean staff = BattlePermissions.isAdmin(viewer);
		if (noViewer(viewer, key, staff)) return;
		boolean fought = false;
		for (BattleStatsArchive.Summary summary : BattleStatsArchive.list(staff ? null : key)) {
			fought |= warKey.equalsIgnoreCase(summary.warKey());
		}
		// Totals and ranks cover every battle of the war, not only the ones this viewer fought in.
		List<BattleStatsArchive.Summary> battles = new ArrayList<>();
		for (BattleStatsArchive.Summary summary : BattleStatsArchive.list(null)) {
			if (warKey.equalsIgnoreCase(summary.warKey())) {
				battles.add(summary);
			}
		}
		if (!fought) {
			Texts.send(viewer, "battle.stats.unknown-war");
			return;
		}
		Holder holder = new Holder();
		Inventory inventory = create(holder, MenuText.title("menu.stats.war-title"));
		Map<Winner, Integer> wins = new LinkedHashMap<>();
		Map<String, FighterStats> totals = new LinkedHashMap<>();
		for (BattleStatsArchive.Summary battle : battles) {
			if (battle.winner() != null) wins.merge(Winner.of(battle), 1, Integer::sum);
			for (FighterStats f : battle.fighters().values()) {
				add(totals.computeIfAbsent(f.key, k -> new FighterStats()), f);
			}
		}
		List<String> info = new ArrayList<>();
		MenuText.add(info, "menu.stats.battles", "battles", battles.size());
		wins.forEach((winner, count) -> MenuText.add(info, "menu.stats.wins", "side", winner.label(), "battles", count));
		inventory.setItem(4, item(Material.FILLED_MAP, MenuText.name("menu.stats.war-name", "war", Texts.name(battles.get(0).warName())), info));
		FighterStats own = key == null ? null : totals.get(key);
		if (own != null) {
			inventory.setItem(13, ownItem(new ArrayList<>(totals.values()), own, MenuText.name("menu.stats.you-in-war")));
		}
		for (int i = 0; i < Math.min(battles.size(), 27); i++) {
			BattleStatsArchive.Summary summary = battles.get(i);
			if (staff || summary.fighters().containsKey(key)) {
				set(holder, 18 + i, battleItem(summary, key), p -> openBattle(p, summary.id(), 1));
			} else {
				List<String> lore = winner(summary);
				MenuText.add(lore, "menu.stats.not-there");
				inventory.setItem(18 + i, item(Material.PAPER,
						MenuText.name("menu.stats.other-battle", "battle", Texts.name(summary.name())), lore));
			}
		}
		set(holder, BACK_SLOT, item(Material.ARROW, MenuText.button("back"), List.of()), p -> wars(p, 1));
		viewer.openInventory(inventory);
	}

	/** Battle sides can swap between battles, so a war counts wins by the war's attackers and defenders. */
	record Winner(boolean ofWar, String name) {
		static Winner of(BattleStatsArchive.Summary battle) {
			String role = battle.winnerRole();
			return role == null ? new Winner(false, battle.winner())
					: new Winner(true, "ATTACKER".equals(role) ? "menu.stats.war-attackers" : "menu.stats.war-defenders");
		}

		String label() {
			return ofWar ? MenuText.word(name) : name;
		}
	}

	private static void openBattle(Player viewer, String id, int backPage) {
		BattleRecord record = BattleStatsArchive.get(id);
		// The menus only offer battles the viewer fought (all for staff); this is the safety net.
		boolean closed = record != null && !BattlePermissions.isAdmin(viewer) && record.fighter(Members.key(viewer)) == null;
		if (record == null || closed) {
			if (closed) Texts.send(viewer, "battle.stats.not-yours");
			else Texts.send(viewer, "battle.stats.unreadable");
			return;
		}
		battle(viewer, record, backPage);
	}

	/** Totals over every battle the character fought in. */
	private static ItemStack record(String key) {
		FighterStats sum = new FighterStats();
		int battles = 0;
		int won = 0;
		int lost = 0;
		for (BattleStatsArchive.Summary summary : BattleStatsArchive.list(key)) {
			FighterStats own = key == null ? null : summary.fighters().get(key);
			if (own == null) continue;
			battles++;
			if (summary.winner() != null && summary.winner().equalsIgnoreCase(own.side)) won++;
			else if (summary.winner() != null) lost++;
			add(sum, own);
		}
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.stats.record-battles", "battles", battles, "won", won, "lost", lost, "rest", battles - won - lost);
		lore.addAll(lines(sum));
		return item(Material.NETHER_STAR, MenuText.name("menu.stats.record"), lore);
	}

	private static ItemStack battleItem(BattleStatsArchive.Summary summary, String key) {
		FighterStats own = key == null ? null : summary.fighters().get(key);
		Material icon = own == null || summary.winner() == null ? Material.STONE_SWORD
				: summary.winner().equalsIgnoreCase(own.side) ? Material.GOLDEN_SWORD : Material.IRON_SWORD;
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.stats.date", "date", BattleStatsView.DATE.format(Instant.ofEpochMilli(summary.endedAt())));
		if (summary.warName() != null) MenuText.add(lore, "menu.stats.in-war", "war", Texts.name(summary.warName()));
		lore.addAll(winner(summary));
		if (own != null) {
			MenuText.add(lore, "menu.stats.battle-own", "kills", own.kills, "assists", own.assists, "deaths", own.deaths,
					"damage", BattleStatsView.round(own.damage), "healing", BattleStatsView.round(own.healing),
					"cc", BattleStatsView.round(own.cc));
		}
		MenuText.add(lore, "menu.stats.click-report");
		return item(icon, MenuText.name("menu.stats.battle-name", "battle", Texts.name(summary.name())), lore);
	}

	private static List<String> winner(BattleStatsArchive.Summary summary) {
		return summary.winner() == null ? MenuText.lines("menu.stats.no-winner")
				: MenuText.lines("menu.stats.won-by", "side", summary.winner());
	}

	private static ItemStack sideItem(BattleRecord record, BattleRecord.SideRecord side) {
		FighterStats sum = new FighterStats();
		int fighters = 0;
		java.util.TreeSet<String> factions = new java.util.TreeSet<>();
		for (FighterStats f : record.fighters) {
			if (side.id.equalsIgnoreCase(f.side)) {
				fighters++;
				add(sum, f);
				if (f.faction != null) factions.add(f.faction);
			}
		}
		List<String> lore = new ArrayList<>();
		if (factions.isEmpty()) MenuText.add(lore, "menu.stats.fighters", "fighters", fighters);
		else MenuText.add(lore, "menu.stats.fighters-of", "fighters", fighters, "factions", Component.join(
				JoinConfiguration.separator(Component.text(", ")), factions.stream().map(Texts::name).toList()));
		if (side.maxLives > 0) MenuText.add(lore, "menu.stats.lives-left", "lives", side.lives, "max", side.maxLives);
		MenuText.add(lore, "menu.stats.side-totals", "kills", sum.kills, "deaths", sum.deaths,
				"damage", BattleStatsView.round(sum.damage), "healing", BattleStatsView.round(sum.healing),
				"cc", BattleStatsView.round(sum.cc));
		boolean winner = side.id.equalsIgnoreCase(record.winner);
		Material banner = side.id.equalsIgnoreCase("attacker") ? Material.RED_BANNER
				: side.id.equalsIgnoreCase("defender") ? Material.BLUE_BANNER : Material.WHITE_BANNER;
		return item(banner, winner ? MenuText.name("menu.stats.side-won", "side", side.id)
				: MenuText.name("menu.stats.side", "side", side.id), lore);
	}

	/** Your numbers, each ranked among everyone in the same list. */
	private static ItemStack ownItem(List<FighterStats> all, FighterStats own, String title) {
		int of = all.size();
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.stats.own",
				"kills", own.kills, "kills-rank", rank(all, own, f -> f.kills, of),
				"assists", own.assists, "assists-rank", rank(all, own, f -> f.assists, of), "deaths", own.deaths,
				"damage", BattleStatsView.round(own.damage), "damage-rank", rank(all, own, f -> f.damage, of),
				"damage-taken", BattleStatsView.round(own.damageTaken),
				"healing", BattleStatsView.round(own.healing), "healing-rank", rank(all, own, f -> f.healing, of),
				"self-healing", BattleStatsView.round(own.selfHealing),
				"cc", BattleStatsView.round(own.cc), "cc-rank", rank(all, own, f -> f.cc, of),
				"cc-taken", BattleStatsView.round(own.ccTaken),
				"friendly-damage", BattleStatsView.round(own.friendlyDamage),
				"friendly-cc", BattleStatsView.round(own.friendlyCc), "team-kills", own.teamKills);
		return item(Material.PLAYER_HEAD, title, lore);
	}

	private static String rank(List<FighterStats> all, FighterStats own,
			java.util.function.ToDoubleFunction<FighterStats> value, int of) {
		return MenuText.word("menu.stats.rank", "rank", BattleStatsView.rank(all, own, value), "fighters", of);
	}

	private static List<String> lines(FighterStats sum) {
		return MenuText.lines("menu.stats.totals", "kills", sum.kills, "assists", sum.assists, "deaths", sum.deaths,
				"damage", BattleStatsView.round(sum.damage), "healing", BattleStatsView.round(sum.healing),
				"cc", BattleStatsView.round(sum.cc), "team-kills", sum.teamKills,
				"friendly-damage", BattleStatsView.round(sum.friendlyDamage));
	}

	private static void add(FighterStats sum, FighterStats f) {
		sum.key = f.key;
		sum.name = f.name;
		sum.kills += f.kills;
		sum.assists += f.assists;
		sum.deaths += f.deaths;
		sum.teamKills += f.teamKills;
		sum.damage += f.damage;
		sum.damageTaken += f.damageTaken;
		sum.friendlyDamage += f.friendlyDamage;
		sum.healing += f.healing;
		sum.selfHealing += f.selfHealing;
		sum.cc += f.cc;
		sum.ccTaken += f.ccTaken;
		sum.friendlyCc += f.friendlyCc;
	}

	/** Two sides sit left and right of your item; more sides fill the row. */
	static int[] sideSlots(int sides) {
		if (sides == 2) return new int[] {20, 24};
		int[] slots = new int[Math.min(sides, 7)];
		for (int i = 0; i < slots.length; i++) slots[i] = 19 + i;
		return slots;
	}

	private static Inventory create(Holder holder, String title) {
		Inventory inventory = Bukkit.createInventory(holder, SIZE, title);
		holder.inventory = inventory;
		return inventory;
	}

	private static void set(Holder holder, int slot, ItemStack item, Consumer<Player> action) {
		holder.inventory.setItem(slot, item);
		holder.actions.put(slot, action);
	}

	// Keep the existing legacy text representation used by the plugin's other menus.
	@SuppressWarnings("deprecation")
	private static ItemStack item(Material material, String name, List<String> lore) {
		ItemStack item = new ItemStack(material);
		ItemMeta meta = item.getItemMeta();
		if (meta != null) {
			meta.setDisplayName(name);
			meta.setLore(lore);
			item.setItemMeta(meta);
		}
		return item;
	}
}
