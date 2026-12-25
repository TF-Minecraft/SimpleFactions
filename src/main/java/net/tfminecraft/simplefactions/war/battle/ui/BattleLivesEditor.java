package net.tfminecraft.simplefactions.war.battle.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleStaffService;
import net.tfminecraft.simplefactions.war.battle.military.BattleCasualtyLedger;
import net.tfminecraft.simplefactions.war.battle.military.BattleCasualtyService;

/**
 * The "Lives Edit" view of a running battle. Staff stage a change for each side (left +5,
 * right -5) and apply them together with a second click on the confirm item. A staged change
 * is kept as a difference, so deaths during the edit are not undone when it is applied.
 */
public final class BattleLivesEditor {
	public static final int FIRST_SIDE_SLOT = 9;
	public static final int CONFIRM_SLOT = 22;
	public static final int BACK_SLOT = 26;
	static final int STEP = 5;

	private static final Map<UUID, Draft> DRAFTS = new HashMap<>();

	private static final class Draft {
		private final String battleId;
		/** The fight the change was staged for; a restart starts a new one. */
		private final java.time.Instant startedAt;
		private final Map<String, Integer> changes = new LinkedHashMap<>();
		private boolean armed;

		private Draft(String battleId, java.time.Instant startedAt) {
			this.battleId = battleId;
			this.startedAt = startedAt;
		}

		private int change(BattleSide side) {
			return changes.getOrDefault(side.getId(), 0);
		}
	}

	private BattleLivesEditor() {}

	public static void open(Player player, Battle battle) {
		Draft draft = new Draft(battle.getId(), battle.getStartedAt());
		DRAFTS.put(player.getUniqueId(), draft);
		Inventory inventory = SimpleFactions.plugin.getServer().createInventory(
				new BattleMenuHolder(BattleMenuHolder.Kind.LIVES), 27, MenuText.title("menu.lives.title"));
		render(inventory, battle, draft);
		player.openInventory(inventory);
	}

	/** Handles a left or right click in the view; true when the editor should return to the battle view. */
	public static boolean click(Player player, Battle battle, int slot, ClickType click, Inventory inventory) {
		Draft draft = DRAFTS.get(player.getUniqueId());
		if (slot == BACK_SLOT || draft == null || !draft.battleId.equalsIgnoreCase(battle.getId())) {
			DRAFTS.remove(player.getUniqueId());
			return true;
		}
		if (!java.util.Objects.equals(draft.startedAt, battle.getStartedAt())) {
			DRAFTS.remove(player.getUniqueId());
			Texts.send(player, "battle.admin.lives-restarted");
			return true;
		}
		if (slot == CONFIRM_SLOT) {
			if (!battle.hasStarted()) {
				DRAFTS.remove(player.getUniqueId());
				Texts.send(player, "battle.admin.lives-not-running");
				return true;
			}
			if (!draft.armed) {
				draft.armed = true;
				render(inventory, battle, draft);
				return false;
			}
			DRAFTS.remove(player.getUniqueId());
			apply(player, battle, draft);
			return true;
		}
		int index = slot - FIRST_SIDE_SLOT;
		if (index < 0 || index >= Math.min(battle.getSides().size(), 9)) {
			return false;
		}
		BattleSide side = battle.getSides().get(index);
		int change = draft.change(side) + (click == ClickType.RIGHT ? -STEP : STEP);
		// Never stage below 0 lives.
		change = Math.max(change, -side.getLives());
		draft.changes.put(side.getId(), change);
		draft.armed = false;
		render(inventory, battle, draft);
		return false;
	}

	private static void apply(Player player, Battle battle, Draft draft) {
		boolean changed = false;
		for (BattleSide side : battle.getSides()) {
			int change = draft.change(side);
			if (change == 0) {
				continue;
			}
			changed = true;
			BattleStaffService.Result result = BattleStaffService.adjustLives(
					battle, side.getId(), "set", newLives(side, change), player.getName());
			result.message().send(player);
		}
		if (!changed) {
			Texts.send(player, "battle.admin.lives-same");
		}
	}

	/** Lives after the staged change, kept between 0 and the largest int. */
	public static int newLives(BattleSide side, int change) {
		return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, (long) side.getLives() + change));
	}

	private static void render(Inventory inventory, Battle battle, Draft draft) {
		for (int slot = 0; slot < inventory.getSize(); slot++) {
			inventory.setItem(slot, null);
		}
		List<BattleSide> sides = battle.getSides();
		for (int index = 0; index < Math.min(sides.size(), 9); index++) {
			inventory.setItem(FIRST_SIDE_SLOT + index, sideItem(sides.get(index), draft.change(sides.get(index))));
		}
		inventory.setItem(CONFIRM_SLOT, confirmItem(battle, draft));
		inventory.setItem(BACK_SLOT, new BattleInventoryManager().createBackButton());
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	private static ItemStack sideItem(BattleSide side, int change) {
		ItemStack item = new ItemStack(Material.TOTEM_OF_UNDYING, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.lives.side", "side", side.getId()));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.lives.now", "lives", side.getLives(), "max", side.getMaxLives());
		if (change == 0) MenuText.add(lore, "menu.lives.same", "lives", newLives(side, change));
		else MenuText.add(lore, "menu.lives.new", "lives", newLives(side, change), "change", (change > 0 ? "+" : "") + change);
		lore.add(" ");
		MenuText.add(lore, "menu.lives.clicks", "step", STEP);
		meta.setLore(lore);
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	private static ItemStack confirmItem(Battle battle, Draft draft) {
		ItemStack item = new ItemStack(draft.armed ? Material.ORANGE_CONCRETE : Material.LIME_CONCRETE, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.lives.apply"));
		List<String> lore = new ArrayList<>();
		for (BattleSide side : battle.getSides()) {
			int change = draft.change(side);
			if (change != 0) {
				MenuText.add(lore, "menu.lives.staged",
						"side", side.getId(), "lives", side.getLives(), "new", newLives(side, change));
			}
		}
		if (lore.isEmpty()) {
			MenuText.add(lore, "menu.lives.nothing-staged");
		}
		lore.add(" ");
		for (String line : wrap(regimentWarning(battle), 40)) {
			MenuText.add(lore, "menu.lives.warning", "line", line);
		}
		lore.add(" ");
		if (draft.armed) MenuText.add(lore, "menu.lives.click-again");
		else MenuText.click(lore, "menu.battle.click.apply");
		meta.setLore(lore);
		item.setItemMeta(meta);
		return item;
	}

	/** What lives do and do not change, with each side's deaths so far. */
	public static String regimentWarning(Battle battle) {
		if (!BattleCasualtyLedger.tracksCasualties(battle)) {
			return MenuText.word("menu.lives.no-regiments");
		}
		Map<String, Integer> casualties = BattleCasualtyLedger.getSideCasualties(battle);
		List<String> deaths = new ArrayList<>();
		for (BattleSide side : battle.getSides()) {
			deaths.add(MenuText.word("menu.lives.deaths", "side", side.getId(),
					"deaths", casualties.getOrDefault(side.getId().toLowerCase(Locale.ROOT), 0)));
		}
		return MenuText.word("menu.lives.regiments", "wounds", BattleCasualtyService.deathsPerRegimentLoss(),
				"deaths", String.join(", ", deaths));
	}

	static List<String> wrap(String text, int width) {
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (!line.isEmpty() && line.length() + 1 + word.length() > width) {
				lines.add(line.toString());
				line.setLength(0);
			}
			if (!line.isEmpty()) {
				line.append(' ');
			}
			line.append(word);
		}
		lines.add(line.toString());
		return lines;
	}
}
