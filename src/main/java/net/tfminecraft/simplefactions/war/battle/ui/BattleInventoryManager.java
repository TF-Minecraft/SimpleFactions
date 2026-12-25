package net.tfminecraft.simplefactions.war.battle.ui;

import net.tfminecraft.simplefactions.util.LegacyModelData;


import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidWarbandService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.objects.api.ItemAPI;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.loaders.BattleTemplateLoader;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService;
import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService.CampaignBattleContext;
import net.tfminecraft.simplefactions.war.battle.campaign.warband.CampaignWarbandSignupService;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;
import net.tfminecraft.simplefactions.war.battle.enums.DefenderRespawnMode;
import net.tfminecraft.simplefactions.war.battle.military.BattleLivesService;
import net.tfminecraft.simplefactions.war.battle.military.BattleLivesService.SideLivesPreview;
import net.tfminecraft.simplefactions.war.battle.template.BattleTemplate;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleContestSetup;
import net.tfminecraft.simplefactions.war.battle.engine.raid.BattleRaidSetup;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.engine.capture.CapturePoint;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import org.bukkit.Location;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandManager;
import net.tfminecraft.simplefactions.war.battle.template.BattleLocation;
import net.tfminecraft.simplefactions.war.battle.template.ContestArea;
import net.tfminecraft.simplefactions.war.battle.ui.BattleMenuHolder.Kind;
import net.tfminecraft.simplefactions.utils.StaffConfirm;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;


public class BattleInventoryManager {
	public static final String TEMPLATE_NONE_ID = "__none__";
	public static final int SIDE_EDIT_LIVES_SLOT = 16;
	public static final int ALL_VEHICLES_SLOT = 24;
	public static final int RUNNING_LIVES_ALT_SLOT = 21;
	public static final int CONTROL_VICTORY_SLOT = 16;

	private static NamespacedKey templateKey() {
		return new NamespacedKey(SimpleFactions.plugin, "battle_template");
	}

	private static NamespacedKey sideKey() {
		return new NamespacedKey(SimpleFactions.plugin, "battle_side_id");
	}

	private static NamespacedKey pointKey() {
		return new NamespacedKey(SimpleFactions.plugin, "battle_point_id");
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void battleView(Player player, Battle b) {
		Inventory i = SimpleFactions.plugin.getServer().createInventory(new BattleMenuHolder(Kind.BATTLE), 27, MenuText.title("menu.battle.title"));
		populateBattleView(i, b);
		player.openInventory(i);
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void battleList(Player player) {
		openCollection(player, Kind.BATTLE_LIST, MenuText.title("menu.battle.list-title"), false, this::battleItems);
	}

	private List<ItemStack> battleItems() {
		return BattleManager.get().stream().map(this::createBattleItem).toList();
	}

	/** Draws an open battle or warband list again on the page it shows. */
	public void refreshList(Inventory inventory) {
		if (inventory.getHolder(false) instanceof CollectionPage page) page.render();
	}

	public void spawnList(Player player, Battle battle) {
		Map<String, CapturePoint> displayed = new java.util.HashMap<>();
		openCollection(player, Kind.RESPAWN_POINTS, MenuText.title("menu.battle.respawns-title"), false, () -> {
			displayed.clear();
			BattleSide side = battle.getSideByPlayer(player);
			return side == null ? List.of() : battle.getPointManager().getPoints().stream()
					.map(point -> {
						displayed.put(point.getId(), point);
						return createSpawnPointItem(point, side);
					}).toList();
		}).points = displayed;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void warbandList(Player player) {
		openCollection(player, Kind.WARBAND_LIST, MenuText.title("menu.warband.list-title"), false, () -> warbandItems(player));
	}

	private List<ItemStack> warbandItems(Player viewer) {
		return WarbandManager.get().stream()
				.filter(warband -> !CampaignRaidWarbandService.isRaidWarbandHiddenFromPlayer(warband, viewer))
				.map(this::createWarbandItem).toList();
	}

	private CollectionPage openCollection(Player viewer, Kind kind, String title, boolean back, Supplier<List<ItemStack>> items) {
		CollectionPage page = new CollectionPage(viewer, kind, back, items);
		page.inventory = SimpleFactions.plugin.getServer().createInventory(page, 27, title);
		page.render();
		viewer.openInventory(page.inventory);
		return page;
	}

	/** Handles only navigation and unsafe transfers; ordinary entries are routed by the menu's kind. */
	public static boolean handlePageClick(InventoryClickEvent event) {
		Inventory top = event.getView().getTopInventory();
		if (!(top.getHolder(false) instanceof CollectionPage page)) return false;
		if (page.lastNavigation == event) return true;
		if (!page.viewer.equals(event.getWhoClicked().getUniqueId())
				|| event.getRawSlot() < 0 || event.getRawSlot() >= top.getSize()
				|| (event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT)) {
			event.setCancelled(true);
			return true;
		}
		if (page.paginated && (event.getRawSlot() == 24 || event.getRawSlot() == 25)) {
			// Both listeners can see this event, even if rendering shrinks the menu to one page.
			page.lastNavigation = event;
			if (!event.isCancelled()) {
				page.page += event.getRawSlot() == 24 ? -1 : 1;
				page.render();
			}
			event.setCancelled(true);
			return true;
		}
		return false;
	}

	private final class CollectionPage extends BattleMenuHolder {
		private final java.util.UUID viewer;
		private final boolean back;
		private final Supplier<List<ItemStack>> items;
		private Inventory inventory;
		private int page;
		private boolean paginated;
		private InventoryClickEvent lastNavigation;
		private Map<String, CapturePoint> points = Map.of();

		private CollectionPage(Player viewer, Kind kind, boolean back, Supplier<List<ItemStack>> items) {
			super(kind);
			this.viewer = viewer.getUniqueId();
			this.back = back;
			this.items = items;
		}

		@Override
		public Inventory getInventory() {
			return inventory;
		}

		private void render() {
			List<ItemStack> current = items.get();
			paginated = current.size() > (back ? 26 : 27);
			int capacity = paginated ? 24 : (back ? 26 : 27);
			page = Math.max(0, Math.min(page, Math.max(0, (current.size() - 1) / capacity)));
			inventory.clear();
			int start = page * capacity;
			for (int slot = 0; slot < Math.min(capacity, current.size() - start); slot++) {
				inventory.setItem(slot, current.get(start + slot));
			}
			if (paginated) {
				if (page > 0) inventory.setItem(24, pageButton(MenuText.name("menu.previous-page")));
				if (start + capacity < current.size()) inventory.setItem(25, pageButton(MenuText.name("menu.next-page")));
			}
			if (back) inventory.setItem(26, createBackButton());
		}
	}

	@SuppressWarnings("deprecation")
	private static ItemStack pageButton(String label) {
		ItemStack item = new ItemStack(Material.ARROW);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(label);
		item.setItemMeta(meta);
		return item;
	}

	public void updateView(Player player, Battle b, Inventory i) {
		populateBattleView(i, b);
	}

	private void populateBattleView(Inventory i, Battle b) {
		i.setItem(0, createSideButton(b));
		i.setItem(1, createLockButton(b));
		i.setItem(2, createLifeButton(b));
		if (b.getBattleType() == BattleType.SIEGE) {
			i.setItem(3, createContestDurationButton(b));
			i.setItem(8, null);
		} else if (b.getBattleType() == BattleType.RAID) {
			i.setItem(3, createDefenderRespawnModeButton(b));
			if (BattleRaidSetup.getEffectiveDefenderRespawnMode(b) == DefenderRespawnMode.LIVES) {
				i.setItem(8, createDefenderLivesButton(b));
			} else {
				i.setItem(8, null);
			}
		} else {
			if (b.hasStarted()) {
				i.setItem(3, createRunningLivesItem(b));
			} else if (usesCampaignLivesFormula(b)) {
				i.setItem(3, createCampaignLivesSummaryItem(b));
			} else {
				i.setItem(3, createManualSideLivesHintItem(b));
			}
			if (b.isCapturePointsEnabled()) {
				i.setItem(8, createSequentialCaptureButton(b));
			} else {
				i.setItem(8, null);
			}
		}
		if (b.isCapturePointsEnabled()) {
			i.setItem(23, createPointButton(b));
		} else if (b.getBattleType() == BattleType.SIEGE) {
			i.setItem(23, createContestButton(b));
		} else if (b.getBattleType() == BattleType.RAID) {
			i.setItem(23, createRaidTargetButton(b));
		} else {
			i.setItem(23, null);
		}
		i.setItem(4, createGameRuleButton(MenuText.word("menu.battle.friendly-fire"), b.hasFriendlyFire()));
		i.setItem(5, createGameRuleButton(MenuText.word("menu.battle.keep-inventory"), b.hasKeepInventory()));
		i.setItem(6, createGameRuleButton(MenuText.word("menu.battle.teleport"), b.hasTeleport()));
		i.setItem(7, createTemplateButton(b));
		i.setItem(14, createGameRuleButton(MenuText.word("menu.battle.loot"), b.hasLootEnabled()));
		i.setItem(15, createGameRuleButton(MenuText.word("menu.battle.mana-refill"), b.hasManaRefillOnRespawn()));
		i.setItem(CONTROL_VICTORY_SLOT, b.getBattleType() == BattleType.FIELD ? createControlVictoryButton(b) : null);
		if(b.hasStarted()) {
			i.setItem(18, createStopButton(b));
		} else {
			i.setItem(18, createStartButton(b));
		}
		boolean staffControls = b.hasStarted() && b.getBattleType() != BattleType.RAID;
		i.setItem(19, staffControls ? createStaffControlButton(Material.CLOCK, MenuText.name("menu.battle.restart"),
				StaffConfirm.risk(BattleStaffCommands.RESTART_RISK)) : null);
		i.setItem(20, staffControls ? createStaffControlButton(Material.STRUCTURE_VOID, MenuText.name("menu.battle.abort"),
				StaffConfirm.risk(BattleStaffCommands.ABORT_RISK)) : null);
		i.setItem(13, createBattleInfoItem(b));
		i.setItem(RUNNING_LIVES_ALT_SLOT, b.hasStarted() && runningLivesSlot(b) == RUNNING_LIVES_ALT_SLOT
				? createRunningLivesItem(b) : null);
		i.setItem(ALL_VEHICLES_SLOT, b.getWarId() != null ? createAllVehiclesButton(b) : null);
		if (b.getWarId() == null && !b.hasStarted()) {
			i.setItem(22, createDeleteBattleButton(b));
		} else if (b.getWarId() != null && !b.hasStarted()) {
			if (b.isCampaignRaid()) {
				i.setItem(22, createCampaignRaidResetHintItem(b));
			} else {
				i.setItem(22, createCampaignBattleResetHintItem(b));
			}
		} else {
			i.setItem(22, null);
		}
	}

	/** Field battles show the running lives in slot 3; sieges and raids use slot 3 for their own setting. */
	public static int runningLivesSlot(Battle b) {
		return b.getBattleType() == BattleType.SIEGE || b.getBattleType() == BattleType.RAID
				? RUNNING_LIVES_ALT_SLOT : 3;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createRunningLivesItem(Battle b) {
		ItemStack i = new ItemStack(Material.RED_DYE, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.lives"));
		List<String> lore = new ArrayList<>();
		for (BattleSide side : b.getSides()) {
			MenuText.add(lore, "menu.battle.side-lives-of", "side", side.getId(), "lives", side.getLives(), "max", side.getMaxLives());
		}
		lore.add(" ");
		MenuText.click(lore, "menu.battle.click.change-lives");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createAllVehiclesButton(Battle b) {
		boolean on = b.isAllVehiclesUsable();
		ItemStack i = new ItemStack(on ? Material.CHEST_MINECART : Material.MINECART, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(ruleName(MenuText.word("menu.battle.all-vehicles"), on));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.battle.all-vehicles-lore");
		lore.add(" ");
		if (on) MenuText.add(lore, "menu.battle.switch-off");
		else MenuText.add(lore, "menu.battle.switch-on");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createDeleteBattleButton(Battle b) {
		ItemStack i = new ItemStack(Material.TNT, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.delete"));
		List<String> lore = new ArrayList<>();
		MenuText.click(lore, "menu.battle.click.delete-battle");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createCampaignBattleResetHintItem(Battle b) {
		ItemStack i = new ItemStack(Material.BARRIER, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.campaign-battle"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.battle.no-delete");
		if (b.getWarId() != null) {
			MenuText.add(lore, "menu.battle.reset-command", "war", b.getWarId());
		}
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createCampaignRaidResetHintItem(Battle b) {
		ItemStack i = new ItemStack(Material.BARRIER, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.campaign-raid"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.battle.no-delete");
		MenuText.add(lore, "menu.battle.raid-ends");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createBattleInfoItem(Battle b) {
		ItemStack i = new ItemStack(Material.NAME_TAG, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.info", "battle", Texts.name(b.getDisplayName())));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.battle.id", "id", b.getId());
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void contestView(Player player, Battle b) {
		Inventory i = SimpleFactions.plugin.getServer().createInventory(new BattleMenuHolder(Kind.CONTEST), 27, MenuText.title("menu.battle.contest-title"));
		i.setItem(0, createContestCornerItem(MenuText.name("menu.battle.contest-min"), b.getContestArea() != null ? b.getContestArea().getMin() : null));
		i.setItem(1, createContestCornerItem(MenuText.name("menu.battle.contest-max"), b.getContestArea() != null ? b.getContestArea().getMax() : null));
		i.setItem(2, createContestDurationButton(b));
		if (b.hasStarted()) {
			i.setItem(3, createContestHoldItem(b));
		}
		i.setItem(26, createBackButton());
		player.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void raidTargetView(Player player, Battle b) {
		Inventory i = SimpleFactions.plugin.getServer().createInventory(new BattleMenuHolder(Kind.RAID_TARGET), 27, MenuText.title("menu.battle.raid-target-title"));
		i.setItem(0, createRaidTargetLocationItem(b));
		if (b.hasStarted() && !b.getPointManager().getPoints().isEmpty()) {
			i.setItem(1, createPointItem(b.getPointManager().getPoints().get(0), b));
		}
		i.setItem(26, createBackButton());
		player.openInventory(i);
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void sideSelection(Player player, Battle b) {
		openCollection(player, Kind.SIDE_SELECTION, MenuText.title("menu.battle.join-title"), true,
				() -> b.getSides().stream().map(side -> createSideItem(b, side)).toList());
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void sideView(Player player, Battle b) {
		openCollection(player, Kind.SIDES, MenuText.title("menu.battle.sides-title"), true,
				() -> b.getSides().stream().map(side -> createSideItem(b, side)).toList());
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void sideEditView(Player player, Battle b, BattleSide side) {
		Inventory i = SimpleFactions.plugin.getServer().createInventory(new BattleMenuHolder(Kind.SIDE_EDIT), 27, MenuText.title("menu.battle.side-edit-title"));
		populateSideEditView(i, b, side);
		player.openInventory(i);
	}

	public void populateSideEditView(Inventory i, Battle b, BattleSide side) {
		for (int slot = 0; slot < i.getSize(); slot++) {
			i.setItem(slot, null);
		}
		i.setItem(4, createSideItem(b, side));
		i.setItem(10, createSetSpawnButton(side));
		i.setItem(12, createSetJailButton(side));
		if (b.isCapturePointsEnabled()) {
			i.setItem(14, createAddPointButton(side));
		}
		if (b.getWarId() == null && supportsPerSideLives(b) && !b.hasStarted()) {
			i.setItem(SIDE_EDIT_LIVES_SLOT, createSetSideLivesButton(side));
		}
		i.setItem(26, createBackButton());
	}

	public void updateSideEditView(Player player, Battle b, BattleSide side, Inventory inventory) {
		populateSideEditView(inventory, b, side);
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void pointView(Player player, Battle b) {
		Map<String, CapturePoint> displayed = new java.util.HashMap<>();
		openCollection(player, Kind.POINTS, MenuText.title("menu.battle.points-title"), true, () -> {
			displayed.clear();
			return b.getPoints().stream()
					.sorted(Comparator.comparingInt(CapturePoint::getSequenceIndex))
					.map(point -> {
						displayed.put(point.getId(), point);
						return createPointItem(point, b);
					}).toList();
		}).points = displayed;
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void templateView(Player player, Battle b) {
		openCollection(player, Kind.TEMPLATES, MenuText.title("menu.battle.templates-title"), true, () -> {
			List<ItemStack> items = new ArrayList<>();
			items.add(createNoneTemplateItem());
			if (b.getBattleType() != null) {
				BattleTemplateLoader.getAll().entrySet().stream()
						.filter(entry -> entry.getValue().getType() == b.getBattleType())
						.sorted(Map.Entry.comparingByKey())
						.forEach(entry -> items.add(createTemplateItem(entry.getKey())));
			}
			return items;
		});
	}
	/** The displayed letters can be reused after deletion; only the displayed object may be selected. */
	public static CapturePoint selectedPoint(Inventory inventory, ItemStack item, List<CapturePoint> livePoints) {
		if (!(inventory.getHolder(false) instanceof CollectionPage page)) return null;
		CapturePoint point = page.points.get(getPointIdFromItem(item));
		return point != null && livePoints.contains(point) ? point : null;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createControlVictoryButton(Battle b) {
		ItemStack i = createGameRuleButton(MenuText.word("menu.battle.control-victory"), b.isControlVictory());
		ItemMeta meta = i.getItemMeta();
		List<String> lore = new ArrayList<String>();
		if (b.isControlVictory()) {
			MenuText.add(lore, "menu.battle.control-on");
		} else {
			MenuText.add(lore, "menu.battle.control-off");
		}
		if (!Cache.battleControlEnabled) {
			MenuText.add(lore, "menu.battle.control-config");
		}
		if (b.hasStarted()) MenuText.add(lore, "menu.battle.locked-after-start");
		else MenuText.click(lore, "menu.battle.click.toggle");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	public ItemStack createSequentialCaptureButton(Battle b) {
		return createGameRuleButton(MenuText.word("menu.battle.sequential-capture"), b.isSequentialCapture());
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createTemplateButton(Battle b) {
		ItemStack i = new ItemStack(Material.WRITABLE_BOOK, 1);
		ItemMeta meta = i.getItemMeta();
		String templateLabel = b.getTemplateName() != null ? b.getTemplateName() : MenuText.word("menu.none");
		meta.setDisplayName(MenuText.name("menu.battle.template", "template", templateLabel));
		List<String> lore = new ArrayList<String>();
		MenuText.click(lore, "menu.battle.click.change-template");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createNoneTemplateItem() {
		ItemStack i = new ItemStack(Material.BARRIER, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.no-template"));
		List<String> lore = new ArrayList<String>();
		MenuText.add(lore, "menu.battle.no-template-lore");
		meta.setLore(lore);
		meta.getPersistentDataContainer().set(templateKey(), PersistentDataType.STRING, TEMPLATE_NONE_ID);
		i.setItemMeta(meta);
		return i;
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createTemplateItem(String templateId) {
		ItemStack i = new ItemStack(Material.BOOK, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.template-name", "template", templateId));
		List<String> lore = new ArrayList<String>();
		MenuText.add(lore, "menu.battle.template-lore");
		meta.setLore(lore);
		meta.getPersistentDataContainer().set(templateKey(), PersistentDataType.STRING, templateId);
		i.setItemMeta(meta);
		return i;
	}
	public static String getTemplateIdFromItem(ItemStack item) {
		if (item == null || !item.hasItemMeta()) {
			return null;
		}
		return item.getItemMeta().getPersistentDataContainer().get(templateKey(), PersistentDataType.STRING);
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createBackButton() {
		ItemStack i = new ItemStack(Material.BARRIER, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.button("back"));
		i.setItemMeta(meta);
		return i;
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons. This path mutates the existing ItemStack; replacing it would change aliases held by callers.
	@SuppressWarnings("deprecation")
	public ItemStack createSpawnPointItem(CapturePoint point, BattleSide s) {
		ItemStack i = new ItemStack(Material.YELLOW_CONCRETE, 1);
		List<String> lore = new ArrayList<String>();
		if(!point.getController().getId().equals(s.getId())) {
			i.setType(Material.RED_CONCRETE);
			ItemMeta meta = i.getItemMeta();
			meta.setDisplayName(MenuText.name("menu.battle.point-enemy", "point", point.getId()));
			MenuText.add(lore, "menu.battle.enemy-control");
			addPlace(lore, point.getLoc());
			meta.setLore(lore);
			i.setItemMeta(meta);
		} else {
			if(point.getCaptureProgress() >= 50) {
				i.setType(Material.GREEN_CONCRETE);
				ItemMeta meta = i.getItemMeta();
				meta.setDisplayName(MenuText.name("menu.battle.point-friendly", "point", point.getId()));
				MenuText.add(lore, "menu.battle.friendly-control");
				addPlace(lore, point.getLoc());
				meta.setLore(lore);
				i.setItemMeta(meta);
			} else {
				ItemMeta meta = i.getItemMeta();
				meta.setDisplayName(MenuText.name("menu.battle.point-contested", "point", point.getId()));
				MenuText.add(lore, "menu.battle.contested");
				addPlace(lore, point.getLoc());
				meta.setLore(lore);
				i.setItemMeta(meta);
			}
		}
		ItemMeta pointMeta = i.getItemMeta();
		pointMeta.getPersistentDataContainer().set(pointKey(), PersistentDataType.STRING, point.getId());
		i.setItemMeta(pointMeta);
		return i;
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createWarbandItem(Warband w) {
		ItemStack i = new ItemStack(Material.SHIELD, 1);
		ItemMeta meta = i.getItemMeta();
		if(w.isFaction()) LegacyModelData.set(meta, 2);
		else LegacyModelData.set(meta, 1);
		meta.setDisplayName(MenuText.name("menu.warband.name", "warband", Texts.name(w.getName())));
		List<String> lore = new ArrayList<String>();
		if(w.isFaction()) {
			MenuText.add(lore, "menu.warband.faction");
		}
		MenuText.add(lore, "menu.warband.leader", "leader", Texts.name(w.getLeaderDisplayName()));
		lore.add(" ");
		MenuText.add(lore, "menu.warband.soldiers", "soldiers", w.getMemberCount());
		int onlineCount = w.getOnlineMemberCount();
		if (onlineCount > 0) {
			MenuText.add(lore, "menu.warband.online", "soldiers", onlineCount);
		}
		List<String> shownNames = w.getMemberDisplayNamesForLore(5);
		for (String memberName : shownNames) {
			MenuText.add(lore, "menu.warband.member", "member", Texts.name(memberName));
		}
		if (w.getMemberCount() > shownNames.size()) {
			MenuText.add(lore, "menu.warband.more-members", "count", w.getMemberCount() - shownNames.size());
		}
		lore.add(" ");
		if(!w.isFaction()) {
			if(w.isLocked()) {
				MenuText.add(lore, "menu.warband.locked");
			} else {
				MenuText.add(lore, "menu.warband.open");
			}
		} else {
			if (w.getCampaignSideId() != null) {
				MenuText.add(lore, "menu.warband.side", "side", w.getCampaignSideId());
			}
			CampaignBattleContext ctx = CampaignBattleJoinService.findCampaignBattleForWarband(w);
			if (ctx != null) {
				if (ctx.battle().hasStarted()) {
					BattleSide side = ctx.battle().getSideById(ctx.sideId());
					if (side != null) {
						MenuText.add(lore, "menu.battle.lives-count", "lives", side.getLives());
					}
				} else {
					SideLivesPreview preview = BattleLivesService.previewCampaignSideLives(
							ctx.war(), ctx.battle(), ctx.sideId());
					MenuText.add(lore, "menu.warband.side-lives", "lives", preview.sideLives());
					if (preview.slots() > 0) {
						MenuText.add(lore, "menu.warband.pool", "pool", preview.poolLives(), "soldiers", preview.rosterFighters());
					}
					int roster = CampaignBattleJoinService.countSideRoster(ctx.battle(), ctx.sideId());
					int maxRoster = CampaignBattleJoinService.previewSidePoolLives(
							ctx.war(), ctx.battle(), ctx.sideId());
					MenuText.add(lore, "menu.warband.roster", "soldiers", roster, "max", maxRoster);
				}
				if (!CampaignWarbandSignupService.isSignupOpen(ctx.war(), CampaignClock.now())) {
					lore.add(CampaignWarbandSignupService.signupClosedLore(ctx.war(), CampaignClock.now()));
				}
			}
		}
		
		meta.setLore(lore);
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
		meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, w.getId());
		i.setItemMeta(meta);
		return i;
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createBattleItem(Battle b) {
		ItemStack i = new ItemStack(Material.IRON_SWORD, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.name", "battle", Texts.name(b.getDisplayName())));
		meta.getPersistentDataContainer().set(new NamespacedKey(SimpleFactions.plugin, "battle_id"),
				PersistentDataType.STRING, b.getId());
		List<String> lore = new ArrayList<String>();
		MenuText.add(lore, "menu.battle.id", "id", b.getId());
		int rosterCount = 0;
		for (BattleSide side : b.getSides()) {
			if (side != null) {
				rosterCount += side.getAllParticipants();
			}
		}
		MenuText.add(lore, "menu.battle.participants", "count", rosterCount);
		if (b.hasStarted()) {
			for (BattleSide side : b.getSides()) {
				MenuText.add(lore, "menu.battle.lives-of", "side", side.getId(), "lives", side.getLives(), "max", side.getMaxLives());
			}
		} else if (b.isStaffHold()) {
			MenuText.add(lore, "menu.battle.on-hold");
		}
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}
	public ItemStack createSideItem(BattleSide s) {
		return createSideItem(null, s);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createSideItem(Battle battle, BattleSide s) {
		ItemStack i = new ItemStack(Material.EMERALD, 1);
		ItemMeta meta = i.getItemMeta();
		int count = 0;
		List<String> lore = new ArrayList<String>();
		for(Warband w : s.getBands()) {
			MenuText.add(lore, "menu.battle.side-warband", "warband", Texts.name(w.getName()), "soldiers", w.getMemberCount());
			count = count+w.getMemberCount();
		}
		if (battle != null && !battle.hasStarted()) {
			if (usesCampaignLivesFormula(battle)) {
				War war = WarManager.getById(battle.getWarId());
				if (war != null) {
					lore.addAll(formatSideLivesPreviewLore(
							BattleLivesService.previewCampaignSideLives(war, battle, s.getId())));
				}
			} else if (battle.getWarId() == null && supportsPerSideLives(battle)) {
				MenuText.add(lore, "menu.battle.lives-count", "lives", s.getLives());
			}
		}
		if (s.getSpawn() != null) {
			MenuText.add(lore, "menu.battle.spawn", "place", formatLocation(s.getSpawn()));
		}
		if (s.getJail() != null) {
			MenuText.add(lore, "menu.battle.jail", "place", formatLocation(s.getJail()));
		}
		meta.setDisplayName(MenuText.name("menu.battle.side", "side", s.getId(), "soldiers", count));
		meta.setLore(lore);
		meta.getPersistentDataContainer().set(sideKey(), PersistentDataType.STRING, s.getId());
		i.setItemMeta(meta);
		return i;
	}

	public static String getSideIdFromItem(ItemStack item) {
		if (item == null || !item.hasItemMeta()) {
			return null;
		}
		return item.getItemMeta().getPersistentDataContainer().get(sideKey(), PersistentDataType.STRING);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createSetSpawnButton(BattleSide side) {
		ItemStack i = new ItemStack(Material.RED_BED, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.set-spawn"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.battle.uses-location");
		if (side.getSpawn() != null) {
			MenuText.add(lore, "menu.battle.current-place", "place", formatLocation(side.getSpawn()));
		} else {
			MenuText.add(lore, "menu.battle.current-unset");
		}
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createSetJailButton(BattleSide side) {
		ItemStack i = new ItemStack(Material.IRON_BARS, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.set-jail"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.battle.uses-location");
		if (side.getJail() != null) {
			MenuText.add(lore, "menu.battle.current-place", "place", formatLocation(side.getJail()));
		} else {
			MenuText.add(lore, "menu.battle.current-unset");
		}
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createAddPointButton(BattleSide side) {
		ItemStack i = new ItemStack(Material.GRAY_BANNER, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.add-point"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.battle.uses-location");
		MenuText.add(lore, "menu.battle.add-point-lore");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	private static String formatLocation(Location location) {
		return MenuText.word("menu.battle.coordinates", "x", Math.round(location.getX()),
				"y", Math.round(location.getY()), "z", Math.round(location.getZ()));
	}

	private static void addPlace(List<String> lore, Location location) {
		MenuText.add(lore, "menu.battle.place", "place", formatLocation(location));
	}

	private static void addPlace(List<String> lore, BattleLocation location) {
		MenuText.add(lore, "menu.battle.place", "place", MenuText.word("menu.battle.coordinates",
				"x", Math.round(location.getX()), "y", Math.round(location.getY()), "z", Math.round(location.getZ())));
	}
	public ItemStack createPointItem(CapturePoint p) {
		return createPointItem(p, null);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createPointItem(CapturePoint p, Battle b) {
		ItemStack i = new ItemStack(Material.RED_BANNER, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.point", "point", p.getId(),
				"side", p.getController().getId(), "progress", p.getCaptureProgress()));
		List<String> lore = new ArrayList<String>();
		MenuText.add(lore, "menu.battle.point-chain", "number", p.getSequenceIndex() + 1, "point", p.getId());
		addPlace(lore, p.getLoc());
		if (b != null && b.isSequentialCapture()) {
			MenuText.add(lore, "menu.battle.point-order");
		}
		MenuText.click(lore, "menu.battle.click.delete");
		meta.setLore(lore);
		meta.getPersistentDataContainer().set(pointKey(), PersistentDataType.STRING, p.getId());
		i.setItemMeta(meta);
		return i;
	}

	public static String getPointIdFromItem(ItemStack item) {
		if (item == null || !item.hasItemMeta()) {
			return null;
		}
		return item.getItemMeta().getPersistentDataContainer().get(pointKey(), PersistentDataType.STRING);
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createStartButton(Battle b) {
		ItemStack i = new ItemStack(Material.IRON_SWORD, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.start"));
		if(b.hasStarted()) {
			meta.addEnchant(Enchantment.UNBREAKING, 1, false);
			meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
		}
		i.setItemMeta(meta);
		return i;
	}
	@SuppressWarnings("deprecation")
	ItemStack createStaffControlButton(Material material, String name, String effect) {
		ItemStack i = new ItemStack(material, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(name);
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.battle.right-click", "effect", effect);
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createStopButton(Battle b) {
		ItemStack i = new ItemStack(Material.BARRIER, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.end"));
		List<String> lore = new ArrayList<String>();
		MenuText.add(lore, "menu.battle.end-lore");
		if (b.getWarId() != null) {
			MenuText.add(lore, "menu.battle.end-campaign");
		}
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createLifeCount(Battle b) {
		ItemStack i = new ItemStack(Material.RED_DYE, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.lives-total", "lives", b.getLives()));
		List<String> lore = new ArrayList<String>();
		MenuText.add(lore, "menu.battle.lives-total-lore", "lives", b.getLives());
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createCampaignLivesSummaryItem(Battle b) {
		ItemStack i = new ItemStack(Material.RED_DYE, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.campaign-lives"));
		List<String> lore = new ArrayList<>();
		War war = WarManager.getById(b.getWarId());
		if (war == null) {
			MenuText.add(lore, "menu.battle.war-gone");
		} else {
			appendCampaignSideLivesLine(lore, MenuText.word("menu.battle.attacker"), war, b, BattleTemplate.ATTACKER_SIDE);
			appendCampaignSideLivesLine(lore, MenuText.word("menu.battle.defender"), war, b, BattleTemplate.DEFENDER_SIDE);
		}
		lore.add(" ");
		MenuText.add(lore, "menu.battle.campaign-lives-lore");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createManualSideLivesHintItem(Battle b) {
		ItemStack i = new ItemStack(Material.RED_DYE, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.per-side-lives"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.battle.per-side-lives-lore");
		if (supportsPerSideLives(b)) {
			for (BattleSide side : b.getSides()) {
				MenuText.add(lore, "menu.battle.side-start-lives", "side", side.getId(), "lives", side.getLives());
			}
		}
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createSetSideLivesButton(BattleSide side) {
		ItemStack i = new ItemStack(Material.APPLE, 1);
		ItemMeta meta = i.getItemMeta();
		int lives = side.getMaxLives() > 0 ? side.getMaxLives() : side.getLives();
		meta.setDisplayName(MenuText.name("menu.battle.side-lives", "lives", lives));
		List<String> lore = new ArrayList<>();
		MenuText.click(lore, "menu.battle.click.cycle-pool");
		MenuText.add(lore, "menu.battle.side-lives-current", "lives", side.getLives(), "max", lives);
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	private static void appendCampaignSideLivesLine(
			List<String> lore,
			String label,
			War war,
			Battle battle,
			String sideId) {
		SideLivesPreview preview = BattleLivesService.previewCampaignSideLives(war, battle, sideId);
		if (preview.slots() <= 0) {
			MenuText.add(lore, "menu.battle.side-start-lives", "side", label, "lives", 0);
			return;
		}
		MenuText.add(lore, "menu.battle.campaign-side-lives", "side", label, "lives", preview.sideLives(),
				"pool", preview.poolLives(), "soldiers", preview.rosterFighters());
	}

	public static List<String> formatSideLivesPreviewLore(SideLivesPreview preview) {
		List<String> lore = new ArrayList<>();
		if (preview.slots() <= 0) {
			MenuText.add(lore, "menu.battle.lives-none");
			return lore;
		}
		MenuText.add(lore, "menu.battle.lives-count", "lives", preview.sideLives());
		MenuText.add(lore, "menu.battle.lives-pool", "slots", preview.slots(), "pool", preview.poolLives(),
				"soldiers", preview.rosterFighters());
		return lore;
	}

	private static boolean usesCampaignLivesFormula(Battle battle) {
		if (battle == null || battle.getWarId() == null) {
			return false;
		}
		BattleType type = battle.getBattleType();
		return type == BattleType.FIELD || type == BattleType.SIEGE;
	}

	private static boolean supportsPerSideLives(Battle battle) {
		if (battle == null) {
			return false;
		}
		BattleType type = battle.getBattleType();
		return type == BattleType.FIELD || type == BattleType.SIEGE;
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createLifeButton(Battle b) {
		ItemStack i = new ItemStack(Material.GOLDEN_APPLE, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.life-mode"));
		List<String> lore = new ArrayList<String>();
		MenuText.add(lore, "menu.battle.life-mode-lore");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createSideButton(Battle b) {
		ItemStack i = new ItemStack(Material.NETHER_STAR, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.sides", "count", b.getSides().size()));
		i.setItemMeta(meta);
		return i;
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createContestButton(Battle b) {
		ItemStack i = new ItemStack(Material.IRON_BLOCK, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.contest"));
		List<String> lore = new ArrayList<String>();
		if (b.getContestArea() != null && b.getContestArea().isConfigured()) {
			MenuText.add(lore, "menu.battle.configured");
		} else {
			MenuText.add(lore, "menu.battle.not-configured");
		}
		MenuText.click(lore, "menu.battle.click.view-contest");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createContestDurationButton(Battle b) {
		ItemStack i = new ItemStack(Material.CLOCK, 1);
		ItemMeta meta = i.getItemMeta();
		int duration = BattleContestSetup.getEffectiveDurationSeconds(b);
		meta.setDisplayName(MenuText.name("menu.battle.contest-duration", "seconds", duration));
		List<String> lore = new ArrayList<String>();
		if (!b.hasStarted()) {
			MenuText.click(lore, "menu.battle.click.cycle-duration");
		} else {
			MenuText.add(lore, "menu.battle.duration-locked");
		}
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createContestHoldItem(Battle b) {
		ItemStack i = new ItemStack(Material.GOLD_BLOCK, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.contest-hold", "seconds", b.getContestHoldRemainingSeconds()));
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createContestCornerItem(String name, BattleLocation corner) {
		ItemStack i = new ItemStack(Material.STONE_BRICKS, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(name);
		List<String> lore = new ArrayList<String>();
		if (corner == null) {
			MenuText.add(lore, "menu.battle.corner-unset");
		} else {
			addPlace(lore, corner);
		}
		MenuText.click(lore, "menu.battle.click.set-here");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	public static int cycleContestDuration(int current) {
		int[] options = { 60, 120, 180, 240, 300 };
		for (int i = 0; i < options.length; i++) {
			if (options[i] == current) {
				return options[(i + 1) % options.length];
			}
		}
		return 180;
	}

	public static int cycleDefenderLives(int current) {
		int[] options = { 5, 10, 15, 20, 25, 50 };
		for (int i = 0; i < options.length; i++) {
			if (options[i] == current) {
				return options[(i + 1) % options.length];
			}
		}
		return 25;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createDefenderRespawnModeButton(Battle b) {
		DefenderRespawnMode mode = BattleRaidSetup.getEffectiveDefenderRespawnMode(b);
		ItemStack i = new ItemStack(Material.RESPAWN_ANCHOR, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.defender-respawn", "mode", mode == DefenderRespawnMode.INFINITE
				? MenuText.word("menu.battle.respawn-infinite") : MenuText.word("menu.battle.respawn-lives")));
		List<String> lore = new ArrayList<String>();
		MenuText.click(lore, "menu.battle.click.toggle-respawn");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createDefenderLivesButton(Battle b) {
		ItemStack i = new ItemStack(Material.APPLE, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.defender-lives", "lives", BattleRaidSetup.getEffectiveDefenderLives(b)));
		List<String> lore = new ArrayList<String>();
		MenuText.click(lore, "menu.battle.click.cycle-pool");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createRaidTargetButton(Battle b) {
		ItemStack i = new ItemStack(Material.TARGET, 1);
		ItemMeta meta = i.getItemMeta();
		String label = b.getRaidTarget() != null && b.getRaidTarget().getId() != null
				? b.getRaidTarget().getId()
				: MenuText.word("menu.battle.raid-target-unset");
		meta.setDisplayName(MenuText.name("menu.battle.raid-target", "target", label));
		List<String> lore = new ArrayList<String>();
		MenuText.click(lore, "menu.battle.click.view-raid-target");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createRaidTargetLocationItem(Battle b) {
		ItemStack i = new ItemStack(Material.ENDER_PEARL, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.target-location"));
		List<String> lore = new ArrayList<String>();
		if (b.getRaidTarget() != null && b.getRaidTarget().getLocation() != null) {
			addPlace(lore, b.getRaidTarget().getLocation());
		} else {
			MenuText.add(lore, "menu.battle.target-unset");
		}
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createPointButton(Battle b) {
		ItemStack i = new ItemStack(Material.RED_BANNER, 1);
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.battle.points", "count", b.getPoints().size()));
		i.setItemMeta(meta);
		return i;
	}
	private static String ruleName(String rule, boolean on) {
		return on ? MenuText.name("menu.battle.rule-on", "rule", rule) : MenuText.name("menu.battle.rule-off", "rule", rule);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createGameRuleButton(String s, boolean b) {
		if(b) {
			ItemStack i = new ItemStack(Material.LIME_DYE, 1);
			ItemMeta meta = i.getItemMeta();
			meta.setDisplayName(ruleName(s, true));
			i.setItemMeta(meta);
			return i;
		} else {
			ItemStack i = new ItemStack(Material.GRAY_DYE, 1);
			ItemMeta meta = i.getItemMeta();
			meta.setDisplayName(ruleName(s, false));
			i.setItemMeta(meta);
			return i;
		}
		
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	ItemStack createLockButton(Battle b) {
		ItemAPI api = TLibs.getItemAPI();
		ItemStack template = api.getCreator().getItemsAdderItem(
				b.isLocked() ? "mcicons:icon_lock" : "mcicons:icon_unlock");
		ItemStack item = template == null || template.isEmpty()
				? new ItemStack(Material.TRIPWIRE_HOOK) : template.clone();
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(b.isLocked() ? MenuText.name("menu.battle.locked") : MenuText.name("menu.battle.unlocked"));
		meta.setLore(b.isLocked() ? MenuText.lines("menu.battle.locked-lore") : MenuText.lines("menu.battle.unlocked-lore"));
		item.setItemMeta(meta);
		return item;
	}
	
}
