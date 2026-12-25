package net.tfminecraft.simplefactions.war.battle.ui;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.LinkedHashSet;
import java.util.Set;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.core.Side;
import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService;
import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService.CampaignBattleContext;
import net.tfminecraft.simplefactions.war.battle.campaign.warband.CampaignWarbandSignupService;
import net.tfminecraft.simplefactions.war.battle.military.BattleLivesService;
import net.tfminecraft.simplefactions.war.battle.military.BattleLivesService.SideLivesPreview;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidWarbandService;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import java.time.Instant;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryType;
import net.tfminecraft.simplefactions.loaders.BattleTemplateLoader;
import net.tfminecraft.simplefactions.testsupport.GuiTestFixture;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.war.battle.engine.capture.CapturePoint;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleFactory;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;
import net.tfminecraft.simplefactions.war.battle.enums.DefenderRespawnMode;
import net.tfminecraft.simplefactions.war.battle.template.BattleLocation;
import net.tfminecraft.simplefactions.war.battle.template.BattleTemplate;
import net.tfminecraft.simplefactions.war.battle.template.CapturePointDefinition;
import net.tfminecraft.simplefactions.war.battle.template.ContestArea;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandManager;
import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.objects.api.ItemAPI;
import net.tfminecraft.simplefactions.war.battle.ui.BattleMenuHolder.Kind;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarFlag;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

class BattleInventoryCoverageTest {
  private GuiTestFixture ui;
  private Player alice;
  private BattleInventoryManager menus;
  private List<Battle> previousBattles;
  private List<Warband> previousBands;
  private Map<Player, Battle> previousEditors;
  private Map<Player, String> previousSideEditors;
  private Map<String, BattleTemplate> previousTemplates;
  private final Map<String, Player> online = new LinkedHashMap<>();
  private MockedStatic<TLibs> tlibs;
  private ItemAPI items;

  @BeforeEach
  void setup() {
    ui = new GuiTestFixture();
    previousBattles = new ArrayList<>(BattleManager.get());
    previousBands = new ArrayList<>(WarbandManager.get());
    previousTemplates = BattleTemplateLoader.getAll();
    previousEditors = new LinkedHashMap<>(BattleManager.currentBattle);
    previousSideEditors = new LinkedHashMap<>(BattleManager.currentSideEdit);
    BattleManager.currentBattle.clear();
    BattleManager.currentSideEdit.clear();
    BattleManager.get().clear();
    WarbandManager.get().clear();
    BattleTemplateLoader.resetForTests();
    when(ui.world.getName()).thenReturn("world");
    when(Bukkit.getWorld("world")).thenReturn(ui.world);
    when(Bukkit.getOnlinePlayers()).thenAnswer(call -> online.values());
    when(Bukkit.getPlayerExact(anyString())).thenAnswer(call -> online.get(call.getArgument(0)));
    when(Bukkit.getPlayer(any(UUID.class))).thenAnswer(call -> online.values().stream()
        .filter(player -> player.getUniqueId().equals(call.getArgument(0))).findFirst().orElse(null));
    when(Bukkit.createBossBar(anyString(), any(BarColor.class), any(BarStyle.class), any(BarFlag[].class)))
        .thenAnswer(call -> mock(BossBar.class));
    tlibs = mockStatic(TLibs.class);
    items = mock(ItemAPI.class, RETURNS_DEEP_STUBS);
    tlibs.when(TLibs::getItemAPI).thenReturn(items);
    when(items.getCreator().getItemsAdderItem(anyString())).thenAnswer(call -> new ItemStack(Material.PAPER));
    alice = player("Alice");
    when(alice.hasPermission("warbands.admin")).thenReturn(true);
    menus = new BattleInventoryManager();
  }

  @AfterEach
  void cleanup() {
    tlibs.close();
    BattleManager.get().clear();
    BattleManager.get().addAll(previousBattles);
    WarbandManager.get().clear();
    WarbandManager.get().addAll(previousBands);
    BattleTemplateLoader.resetForTests();
    previousTemplates.values().forEach(BattleTemplateLoader::putForTests);
    BattleManager.currentBattle.clear();
    BattleManager.currentBattle.putAll(previousEditors);
    BattleManager.currentSideEdit.clear();
    BattleManager.currentSideEdit.putAll(previousSideEditors);
    ui.close();
  }

  private Kind menu() {
    return BattleMenuHolder.kindOf(alice.getOpenInventory().getTopInventory());
  }

  private Player player(String name) {
    Player player = ui.player(name);
    online.put(name, player);
    return player;
  }

  private Battle battle(String id, BattleType type) {
    Battle battle = BattleFactory.createBlank(type, id);
    BattleManager.addBattle(battle);
    return battle;
  }

  private Inventory top() {
    return alice.getOpenInventory().getTopInventory();
  }

  private String name(ItemStack item) {
    assertNotNull(item);
    return org.bukkit.ChatColor.stripColor(item.getItemMeta().getDisplayName());
  }

  private void lore(ItemStack item, String expected) {
    assertNotNull(item);
    assertTrue(item.getItemMeta().getLore().stream().anyMatch(line -> org.bukkit.ChatColor.stripColor(line).contains(expected)), () -> item.getItemMeta().getLore().toString());
  }

  private CapturePoint point(Battle battle, String id, int sequence, int progress) {
    CapturePoint point = new CapturePoint(id, new Location(ui.world, sequence + 0.6, 64.2, 7.8), battle.getSides().getFirst(), progress);
    point.setSequenceIndex(sequence);
    battle.addPoint(point);
    return point;
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void missingLockIconStillRendersAnOperableBattleMenu(boolean locked) {
    Battle battle = battle("front", BattleType.FIELD);
    battle.setLocked(locked);
    when(items.getCreator().getItemsAdderItem(anyString())).thenReturn(null);
    assertDoesNotThrow(() -> menus.battleView(alice, battle));
    ItemStack button = top().getItem(1);
    assertNotNull(button);
    assertFalse(button.isEmpty());
    assertEquals(locked ? "Locked" : "Unlocked", name(button));
    lore(button, locked ? "cannot join" : "can join");
  }

  @Test
  void anEmptyCustomLockIconUsesAVisibleFallback() {
    Battle battle = battle("front", BattleType.FIELD);
    ItemStack empty = new ItemStack(Material.AIR);
    when(items.getCreator().getItemsAdderItem(anyString())).thenReturn(empty);
    assertDoesNotThrow(() -> menus.battleView(alice, battle));
    assertFalse(top().getItem(1).isEmpty());
    assertEquals("Locked", name(top().getItem(1)));
  }

  @Test
  void battleListStaysWithinItsInventoryWhenManyCampaignBattlesExist() {
    for (int index = 0; index < 80; index++) {
      Battle battle = battle("battle-" + index, BattleType.FIELD);
      battle.setWarId(index + 1);
    }
    assertDoesNotThrow(() -> menus.battleList(alice));
    assertEquals(27, top().getSize());
    assertEquals("battle-0", name(top().getItem(0)));
    assertEquals("Next Page", name(top().getItem(25)));
    Set<String> names = collectPages();
    assertEquals(80, names.size());
    assertTrue(names.contains("battle-79"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"side-selection", "side-view", "points", "spawns"})
  void largeBattleCollectionsCannotOverwriteNavigationOrExceedMenuCapacity(String screen) {
    Battle battle = battle("front", BattleType.FIELD);
    Warband band = new Warband("scouts", alice);
    battle.getSides().getFirst().addBand(band);
    for (int index = 0; index < 35; index++) {
      battle.addSide(new BattleSide("side-" + index, battle.getLifeType(), 10));
      point(battle, "point-" + index, index, 100);
    }
    battle.getPointManager().setPoints(battle.getPoints());
    assertDoesNotThrow(() -> {
      switch (screen) {
        case "side-selection" -> menus.sideSelection(alice, battle);
        case "side-view" -> menus.sideView(alice, battle);
        case "points" -> menus.pointView(alice, battle);
        case "spawns" -> menus.spawnList(alice, battle);
        default -> fail();
      }
    });
    assertEquals(27, top().getSize());
    assertNotNull(top().getItem(0));
    if (!screen.equals("spawns")) assertEquals("Back", name(top().getItem(26)));
    Set<String> names = collectPages();
    assertEquals(screen.startsWith("side") ? 37 : 35, names.size());
    assertTrue(names.stream().anyMatch(label -> label.contains(screen.startsWith("side") ? "side-34" : "point-34")));
  }

  @Test
  void fieldBattleMenuReflectsMutableRulesAndClearsObsoleteControlsOnRefresh() {
    Battle battle = battle("front", BattleType.FIELD);
    battle.setDisplayName("Northern Front");
    battle.setTemplateName("plains");
    battle.setLocked(false);
    battle.setSequentialCapture(true);
    battle.setFriendlyFire(false);
    battle.setKeepInventory(true);
    battle.setLootEnabled(false);
    battle.setTeleport(true);
    menus.battleView(alice, battle);
    Inventory inventory = top();
    assertEquals(Kind.BATTLE, menu());
    assertEquals("Sides: 2", name(inventory.getItem(0)));
    assertEquals("Unlocked", name(inventory.getItem(1)));
    assertEquals("Life Mode: Collective", name(inventory.getItem(2)));
    assertEquals("Per-side lives", name(inventory.getItem(3)));
    assertEquals("Friendly Fire: Off", name(inventory.getItem(4)));
    assertEquals("Keep Inventory: On", name(inventory.getItem(5)));
    assertEquals("TP on start: On", name(inventory.getItem(6)));
    assertEquals("Template: plains", name(inventory.getItem(7)));
    assertEquals("Sequential capture: On", name(inventory.getItem(8)));
    assertEquals("Battle: Northern Front", name(inventory.getItem(13)));
    lore(inventory.getItem(13), "Id: front");
    assertEquals("Battle Loot: Off", name(inventory.getItem(14)));
    assertEquals("Mana Refill on Respawn: Off", name(inventory.getItem(15)));
    battle.setManaRefillOnRespawn(true);
    menus.updateView(alice, battle, inventory);
    assertEquals("Mana Refill on Respawn: On", name(inventory.getItem(15)));
    battle.setManaRefillOnRespawn(false);
    menus.updateView(alice, battle, inventory);
    assertEquals("Control victory: On", name(inventory.getItem(16)));
    lore(inventory.getItem(16), "enemy builds control that wins the battle");
    lore(inventory.getItem(16), "Click to toggle");
    battle.setControlVictory(false);
    boolean configControl = net.tfminecraft.simplefactions.Cache.battleControlEnabled;
    net.tfminecraft.simplefactions.Cache.battleControlEnabled = false;
    try {
      menus.updateView(alice, battle, inventory);
    } finally {
      net.tfminecraft.simplefactions.Cache.battleControlEnabled = configControl;
    }
    assertEquals("Control victory: Off", name(inventory.getItem(16)));
    lore(inventory.getItem(16), "Lives only: the battle ends when a side");
    lore(inventory.getItem(16), "Off for every battle in config.yml");
    battle.setControlVictory(true);
    menus.updateView(alice, battle, inventory);
    assertEquals("Start Battle", name(inventory.getItem(18)));
    assertEquals("Delete battle", name(inventory.getItem(22)));
    assertEquals("Capture Points: 0", name(inventory.getItem(23)));
    battle.setStarted(true);
    battle.setLocked(true);
    battle.setCapturePointsEnabled(false);
    menus.updateView(alice, battle, inventory);
    lore(inventory.getItem(16), "Locked after start");
    assertSame(inventory, top());
    assertEquals("Locked", name(inventory.getItem(1)));
    assertEquals("End Battle", name(inventory.getItem(18)));
    lore(inventory.getItem(18), "Right-click to end the battle now");
    assertEquals("Restart Battle", name(inventory.getItem(19)));
    lore(inventory.getItem(19), "Right-click: " + BattleStaffCommands.RESTART_RISK.plain());
    assertEquals("Stop Battle (no result)", name(inventory.getItem(20)));
    assertNull(inventory.getItem(8));
    assertNull(inventory.getItem(22));
    assertNull(inventory.getItem(23));
    battle.setWarId(9);
    lore(menus.createStopButton(battle), "Casualties so far count and voting reopens.");
    battle.setBattleType(BattleType.RAID);
    menus.updateView(alice, battle, inventory);
    assertNull(inventory.getItem(19));
    assertNull(inventory.getItem(20));
  }
  @ParameterizedTest
  @ValueSource(strings = {"warbands", "templates"})
  void largeWarbandAndTemplateListsOfferNavigationInsteadOfHidingEntries(String screen) {
    for (int index = 0; index < 35; index++) {
      WarbandManager.addWarband(new Warband("band-" + index, alice));
      YamlConfiguration config = new YamlConfiguration();
      config.set("type", "field");
      BattleTemplateLoader.putForTests(new BattleTemplate("template-" + index, config));
    }
    if (screen.equals("warbands")) menus.warbandList(alice);
    else menus.templateView(alice, battle("front", BattleType.FIELD));
    assertEquals("Next Page", name(top().getItem(25)));
    if (screen.equals("templates")) assertEquals("Back", name(top().getItem(26)));
    assertEquals(screen.equals("templates") ? 36 : 35, collectPages().size());
  }

  private Set<String> collectPages() {
    Set<String> result = new LinkedHashSet<>();
    for (int page = 0; page < 10; page++) {
      for (int slot = 0; slot < 24; slot++) {
        ItemStack item = top().getItem(slot);
        if (item != null) assertTrue(result.add(name(item)), "duplicate page entry");
      }
      if (top().getItem(25) == null) return result;
      assertEquals("Next Page", name(top().getItem(25)));
      assertTrue(BattleInventoryManager.handlePageClick(ui.click(alice, 25)));
    }
    throw new AssertionError("pagination did not terminate");
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void navigationRunsOnceForEitherListenerOrderAndBackStillRoutesToItsParent(boolean warbandFirst) {
    for (int index = 0; index < 55; index++) battle("front-" + index, BattleType.FIELD);
    menus.battleList(alice);
    Inventory inventory = top();
    assertSame(inventory, inventory.getHolder().getInventory());
    BattleManager battleListener = new BattleManager();
    WarbandManager warbandListener = new WarbandManager();
    InventoryClickEvent next = ui.click(alice, 25);
    if (warbandFirst) { warbandListener.invenClick(next); battleListener.invenClick(next); }
    else { battleListener.invenClick(next); warbandListener.invenClick(next); }
    assertTrue(next.isCancelled());
    assertEquals("front-24", name(top().getItem(0)));
    InventoryClickEvent previous = ui.click(alice, 24);
    if (warbandFirst) { warbandListener.invenClick(previous); battleListener.invenClick(previous); }
    else { battleListener.invenClick(previous); warbandListener.invenClick(previous); }
    assertEquals("front-0", name(top().getItem(0)));
    Battle selected = BattleManager.get().getFirst();
    InventoryClickEvent entry = ui.click(alice, 0);
    if (warbandFirst) { warbandListener.invenClick(entry); battleListener.invenClick(entry); }
    else { battleListener.invenClick(entry); warbandListener.invenClick(entry); }
    assertEquals(Kind.SIDE_SELECTION, menu());
    assertSame(selected, BattleManager.currentBattle.get(alice));
    InventoryClickEvent back = ui.click(alice, 26);
    if (warbandFirst) { warbandListener.invenClick(back); battleListener.invenClick(back); }
    else { battleListener.invenClick(back); warbandListener.invenClick(back); }
    assertEquals(Kind.BATTLE_LIST, menu());
  }

  @Test
  void refreshingAnOpenListPreservesItsPageAndClampsAfterEntriesDisappear() {
    for (int index = 0; index < 55; index++) battle("front-" + index, BattleType.FIELD);
    menus.battleList(alice);
    assertTrue(BattleInventoryManager.handlePageClick(ui.click(alice, 25)));
    menus.refreshList(top());
    assertEquals("front-24", name(top().getItem(0)));
    BattleManager.get().subList(1, 55).clear();
    menus.refreshList(top());
    assertEquals("front-0", name(top().getItem(0)));
    assertNull(top().getItem(24));
    assertNull(top().getItem(25));
    BattleManager.get().clear();
    menus.refreshList(top());
    assertNull(top().getItem(0));
  }

  @Test
  void shrinkingToOnePageDuringNavigationCannotTurnTheSecondListenerIntoAnEntryClick() {
    for (int index = 0; index < 35; index++) WarbandManager.addWarband(new Warband("band-" + index, player("Leader" + index)));
    menus.warbandList(alice);
    WarbandManager.get().subList(26, 35).clear();
    InventoryClickEvent event = ui.click(alice, 25);
    new BattleManager().invenClick(event);
    new WarbandManager().invenClick(event);
    assertTrue(event.isCancelled());
    assertEquals("band-25", name(top().getItem(25)));
    Said.nothing(alice);
    assertNull(WarbandManager.getByPlayer(alice));
  }

  @Test
  void pagesBlockInventoryTransfersAndForeignViewersWithoutTreatingOrdinaryEntriesAsNavigation() {
    for (int index = 0; index < 35; index++) battle("front-" + index, BattleType.FIELD);
    menus.battleList(alice);
    InventoryClickEvent bottom = ui.click(alice, 27);
    assertTrue(BattleInventoryManager.handlePageClick(bottom));
    assertTrue(bottom.isCancelled());
    InventoryClickEvent outside = ui.click(alice, -999);
    assertTrue(BattleInventoryManager.handlePageClick(outside));
    assertTrue(outside.isCancelled());
    InventoryClickEvent shift = new InventoryClickEvent(alice.getOpenInventory(), InventoryType.SlotType.CONTAINER,
        25, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
    assertTrue(BattleInventoryManager.handlePageClick(shift));
    assertTrue(shift.isCancelled());
    assertEquals("front-0", name(top().getItem(0)));
    Player bob = player("Bob");
    bob.openInventory(top());
    assertTrue(BattleInventoryManager.handlePageClick(ui.click(bob, 25)));
    assertEquals("front-0", name(top().getItem(0)));
    InventoryClickEvent normal = ui.click(alice, 0);
    assertFalse(BattleInventoryManager.handlePageClick(normal));
    assertFalse(normal.isCancelled());
    normal.setCancelled(true);
    assertFalse(BattleInventoryManager.handlePageClick(normal));
    menus.battleView(alice, BattleManager.get().getFirst());
    assertFalse(BattleInventoryManager.handlePageClick(ui.click(alice, 0)));
  }

  @Test
  void smallListsKeepAllOriginalSlotsAndARefreshClearsRemovedEntries() {
    for (int index = 0; index < 27; index++) battle("front-" + index, BattleType.FIELD);
    menus.battleList(alice);
    assertEquals("front-26", name(top().getItem(26)));
    assertFalse(BattleInventoryManager.handlePageClick(ui.click(alice, 25)));
    BattleManager.get().subList(2, 27).clear();
    menus.refreshList(top());
    assertEquals("front-1", name(top().getItem(1)));
    assertNull(top().getItem(2));
    Inventory other = ui.inventory(null, 9, "external list");
    other.setItem(8, new ItemStack(Material.DIRT));
    menus.refreshList(other);
    assertEquals(Material.DIRT, other.getItem(8).getType(), "a refresh leaves every other inventory alone");
    Warband band = new Warband("scouts", alice);
    WarbandManager.addWarband(band);
    menus.warbandList(alice);
    assertEquals("scouts", name(top().getItem(0)));
    assertNull(top().getItem(1));
    WarbandManager.get().clear();
    menus.refreshList(top());
    assertNull(top().getItem(0));
  }

  @Test
  void customLockTemplatesAreClonedAndOnlyTheSelectedVariantIsRequested() {
    ItemStack template = new ItemStack(Material.PAPER);
    var original = template.getItemMeta();
    original.setDisplayName("Original");
    template.setItemMeta(original);
    when(items.getCreator().getItemsAdderItem("mcicons:icon_lock")).thenReturn(template);
    Battle battle = battle("front", BattleType.FIELD);
    ItemStack button = menus.createLockButton(battle);
    assertNotSame(template, button);
    assertEquals("Locked", name(button));
    assertEquals("Original", name(template));
    verify(items.getCreator(), never()).getItemsAdderItem("mcicons:icon_unlock");
  }

  @Test
  void sideMenusDisplayStableIdentitiesRosterLocationsAndEditableManualLives() {
    Battle battle = battle("front", BattleType.FIELD);
    BattleSide side = battle.getSides().getFirst();
    Warband band = new Warband("scouts", alice);
    band.addPlayer(player("Bob"));
    side.addBand(band);
    ItemStack basic = menus.createSideItem(side);
    assertEquals("attacker: 2", name(basic));
    assertEquals("attacker", BattleInventoryManager.getSideIdFromItem(basic));
    lore(basic, "scouts: 2");
    menus.sideEditView(alice, battle, side);
    Inventory inventory = top();
    assertEquals(Kind.SIDE_EDIT, menu());
    lore(inventory.getItem(10), "Current: not set");
    lore(inventory.getItem(12), "Current: not set");
    assertEquals("Add capture point", name(inventory.getItem(14)));
    lore(inventory.getItem(14), "Auto-names");
    assertEquals("Side lives: 25", name(inventory.getItem(16)));
    assertEquals("Back", name(inventory.getItem(26)));
    side.setSpawn(new Location(ui.world, 2.8, 64.1, 7.8));
    side.setJail(new Location(ui.world, -3.8, 60.1, 1.4));
    side.setLives(13);
    menus.updateSideEditView(alice, battle, side, inventory);
    lore(inventory.getItem(4), "Spawn: x3, y64, z8");
    lore(inventory.getItem(4), "Jail: x-4, y60, z1");
    lore(inventory.getItem(10), "Current: x3, y64, z8");
    lore(inventory.getItem(12), "Current: x-4, y60, z1");
    lore(inventory.getItem(16), "Current: 13/13");
    battle.setStarted(true);
    battle.setCapturePointsEnabled(false);
    menus.updateSideEditView(alice, battle, side, inventory);
    assertNull(inventory.getItem(14));
    assertNull(inventory.getItem(16));
    battle.setStarted(false);
    battle.setWarId(12);
    menus.updateSideEditView(alice, battle, side, inventory);
    assertNull(inventory.getItem(16));
    assertEquals("Battle: front", name(menus.createBattleInfoItem(battle)));
    lore(menus.createBattleItem(battle), "Participants: 2");
    battle.setStaffHold(true);
    lore(menus.createBattleItem(battle), "On hold by staff");
    battle.setStarted(true);
    lore(menus.createBattleItem(battle), battle.getSides().getFirst().getId() + " lives: ");
  }

  @ParameterizedTest
  @CsvSource({"attacker,100,GREEN_CONCRETE,87d65c,Friendly Control", "attacker,49,YELLOW_CONCRETE,d6cf69,Contested", "defender,100,RED_CONCRETE,e8706a,Enemy Control"})
  void spawnItemsCommunicateControlAndTheRespawnThreshold(String controller, int progress, Material material, String color, String status) {
    Battle battle = battle("front", BattleType.FIELD);
    CapturePoint point = point(battle, "A", 0, progress);
    point.setController(battle.getSideById(controller));
    ItemStack item = menus.createSpawnPointItem(point, battle.getSideById("attacker"));
    assertEquals(material, item.getType());
    assertEquals("A", name(item));
    String colour = "§x" + color.replaceAll("(.)", "§$1");
    assertEquals(colour + "A", item.getItemMeta().getDisplayName().replaceAll("(?i)" + colour, colour));
    assertTrue(item.getItemMeta().getLore().getFirst().toLowerCase().startsWith(colour), "who holds a point is told by its colour");
    lore(item, status);
    lore(item, "x1, y64, z8");
  }

  @Test
  void pointViewSortsByChainAndUsesPersistentIdsIndependentOfDisplayText() {
    Battle battle = battle("front", BattleType.FIELD);
    CapturePoint second = point(battle, "B", 1, 72);
    point(battle, "A", 0, 100);
    menus.pointView(alice, battle);
    assertEquals("A", BattleInventoryManager.getPointIdFromItem(top().getItem(0)));
    assertEquals("B", BattleInventoryManager.getPointIdFromItem(top().getItem(1)));
    assertEquals("Back", name(top().getItem(26)));
    ItemStack item = menus.createPointItem(second);
    assertEquals("B: attacker (72%)", name(item));
    lore(item, "Chain #2 (B)");
    lore(item, "x2, y64, z8");
    lore(item, "Click to delete");
    battle.setSequentialCapture(true);
    lore(menus.createPointItem(second, battle), "Order synced defender to attacker spawns");
    for (ItemStack missing : java.util.Arrays.asList(null, mock(ItemStack.class), new ItemStack(Material.STONE))) {
      assertNull(BattleInventoryManager.getPointIdFromItem(missing));
      assertNull(BattleInventoryManager.getSideIdFromItem(missing));
      assertNull(BattleInventoryManager.getTemplateIdFromItem(missing));
    }
  }

  @Test
  void templateSelectionIncludesOnlyMatchingTypesAndKeepsBaseResetIdentity() {
    YamlConfiguration field = new YamlConfiguration();
    field.set("type", "field");
    YamlConfiguration siege = new YamlConfiguration();
    siege.set("type", "siege");
    BattleTemplateLoader.putForTests(new BattleTemplate("plain", field));
    BattleTemplateLoader.putForTests(new BattleTemplate("castle", siege));
    Battle battle = battle("front", BattleType.FIELD);
    menus.templateView(alice, battle);
    assertEquals(BattleInventoryManager.TEMPLATE_NONE_ID, BattleInventoryManager.getTemplateIdFromItem(top().getItem(0)));
    lore(top().getItem(0), "Reset battle layout");
    assertEquals("plain", BattleInventoryManager.getTemplateIdFromItem(top().getItem(1)));
    lore(top().getItem(1), "Wipes current battle layout");
    assertNull(top().getItem(2));
    battle.setBattleType(null);
    menus.templateView(alice, battle);
    assertEquals(BattleInventoryManager.TEMPLATE_NONE_ID, BattleInventoryManager.getTemplateIdFromItem(top().getItem(0)));
    assertNull(top().getItem(1));
    assertEquals("Template: None", name(menus.createTemplateButton(battle)));
  }

  @Test
  void siegeMenusExposeUnsetAndConfiguredCornersAndLockDurationAfterStart() {
    Battle battle = battle("siege", BattleType.SIEGE);
    battle.setContestDurationSeconds(123);
    menus.battleView(alice, battle);
    assertEquals("Contest duration: 123s", name(top().getItem(3)));
    assertNull(top().getItem(8));
    lore(top().getItem(23), "Not configured");
    menus.contestView(alice, battle);
    lore(top().getItem(0), "Not set");
    lore(top().getItem(1), "Not set");
    lore(top().getItem(2), "Click to cycle");
    assertNull(top().getItem(3));
    assertEquals("Back", name(top().getItem(26)));
    ContestArea area = new ContestArea();
    area.setMin(new BattleLocation("world", 1.6, 60, -1.6, 0, 0));
    area.setMax(new BattleLocation("world", 10, 70, 20, 0, 0));
    battle.setContestArea(area);
    lore(menus.createContestButton(battle), "Configured");
    battle.setStarted(true);
    battle.setContestHoldRemainingSeconds(47);
    menus.contestView(alice, battle);
    lore(top().getItem(0), "x2, y60, z-2");
    lore(top().getItem(1), "x10, y70, z20");
    lore(top().getItem(2), "Duration locked after start");
    assertEquals("Hold remaining: 47s", name(top().getItem(3)));
    battle.setContestArea(new ContestArea());
    lore(menus.createContestButton(battle), "Not configured");
  }

  @Test
  void raidMenusToggleLimitedRespawnsAndShowTheLiveTargetOnlyAfterStart() {
    Battle battle = battle("raid", BattleType.RAID);
    battle.setDefenderRespawnMode(DefenderRespawnMode.INFINITE);
    menus.battleView(alice, battle);
    assertEquals("Defender respawn: infinite", name(top().getItem(3)));
    assertNull(top().getItem(8));
    assertEquals("Raid Target: unset", name(top().getItem(23)));
    menus.raidTargetView(alice, battle);
    lore(top().getItem(0), "Not set");
    assertNull(top().getItem(1));
    battle.setDefenderRespawnMode(DefenderRespawnMode.LIVES);
    battle.setDefenderLives(19);
    battle.setRaidTarget(new CapturePointDefinition("gate", new BattleLocation("world", 4.2, 50.5, -2.2, 0, 0)));
    menus.battleView(alice, battle);
    assertEquals("Defender respawn: lives", name(top().getItem(3)));
    assertEquals("Defender lives: 19", name(top().getItem(8)));
    assertEquals("Raid Target: gate", name(top().getItem(23)));
    battle.setStarted(true);
    menus.raidTargetView(alice, battle);
    assertNull(top().getItem(1));
    CapturePoint point = point(battle, "gate", 0, 80);
    battle.getPointManager().setPoints(List.of(point));
    menus.raidTargetView(alice, battle);
    lore(top().getItem(0), "x4, y51, z-2");
    assertEquals("gate", BattleInventoryManager.getPointIdFromItem(top().getItem(1)));
    assertEquals("Back", name(top().getItem(26)));
  }

  @Test
  void campaignSummaryShowsCommitmentsAndProvidesSafeResetInstructions() {
    Battle battle = battle("front", BattleType.FIELD);
    battle.setWarId(12);
    War war = mock(War.class);
    SideLivesPreview attacker = new SideLivesPreview(3, 30, 7, 23, 0);
    SideLivesPreview defender = new SideLivesPreview(0, 0, 2, 0, 0);
    try (MockedStatic<WarManager> wars = mockStatic(WarManager.class);
         MockedStatic<BattleLivesService> lives = mockStatic(BattleLivesService.class)) {
      menus.battleView(alice, battle);
      lore(top().getItem(3), "War not found");
      assertEquals("Campaign battle", name(top().getItem(22)));
      lore(top().getItem(22), "/war admin schedule 12 battledelete");
      wars.when(() -> WarManager.getById(12)).thenReturn(war);
      lives.when(() -> BattleLivesService.previewCampaignSideLives(war, battle, "attacker")).thenReturn(attacker);
      lives.when(() -> BattleLivesService.previewCampaignSideLives(war, battle, "defender")).thenReturn(defender);
      menus.updateView(alice, battle, top());
      lore(top().getItem(3), "Attacker: 23 (30 - 7)");
      lore(top().getItem(3), "Defender: 0");
      menus.sideView(alice, battle);
      lore(top().getItem(0), "Lives: 23");
      lore(top().getItem(0), "Slots 3");
      lore(top().getItem(1), "no regiments can fight");
      battle.setCampaignRaid(true);
      menus.battleView(alice, battle);
      assertEquals("Campaign raid", name(top().getItem(22)));
      lore(top().getItem(22), "timer expires");
      lore(top().getItem(22), "admin teardown");
    }
    battle.setWarId(null);
    assertEquals(1, menus.createCampaignBattleResetHintItem(battle).getItemMeta().getLore().size());
  }

  @Test
  void manualWarbandItemsShowOnlineRosterOverflowAndCurrentJoiningPolicy() {
    Warband band = new Warband("scouts", alice);
    for (int index = 0; index < 6; index++) band.addPlayer(player("Member" + index));
    ItemStack item = menus.createWarbandItem(band);
    assertEquals("scouts", name(item));
    assertEquals(1, item.getItemMeta().getCustomModelData());
    lore(item, "Leader: Alice");
    lore(item, "Soldiers: 7");
    lore(item, "Online: 7");
    lore(item, "and 2 more");
    lore(item, "Locked");
    assertEquals("scouts", item.getItemMeta().getPersistentDataContainer().get(
        new org.bukkit.NamespacedKey(net.tfminecraft.simplefactions.SimpleFactions.plugin, "id"),
        org.bukkit.persistence.PersistentDataType.STRING));
    band.setLocked(false);
    lore(menus.createWarbandItem(band), "Open");
  }

  @Test
  void campaignWarbandItemsShowPendingLeaderSignupPreviewAndRunningLives() {
    Side side = mock(Side.class);
    Faction faction = mock(Faction.class);
    when(side.getLeader()).thenReturn(faction);
    when(faction.getName()).thenReturn("North");
    Warband band = Warband.createRaidShell("north", side, "attacker");
    Battle battle = battle("front", BattleType.FIELD);
    War war = mock(War.class);
    try (MockedStatic<CampaignBattleJoinService> campaigns = mockStatic(CampaignBattleJoinService.class);
         MockedStatic<CampaignWarbandSignupService> signup = mockStatic(CampaignWarbandSignupService.class);
         MockedStatic<BattleLivesService> lives = mockStatic(BattleLivesService.class)) {
      ItemStack pending = menus.createWarbandItem(band);
      assertEquals("The North Host", name(pending));
      assertEquals(2, pending.getItemMeta().getCustomModelData());
      lore(pending, "Soldiers: 0");
      assertTrue(pending.getItemMeta().getLore().stream().noneMatch(line -> line.contains("Online:")));
      campaigns.when(() -> CampaignBattleJoinService.findCampaignBattleForWarband(band))
          .thenReturn(new CampaignBattleContext(battle, "attacker", war));
      campaigns.when(() -> CampaignBattleJoinService.countSideRoster(battle, "attacker")).thenReturn(7);
      campaigns.when(() -> CampaignBattleJoinService.previewSidePoolLives(war, battle, "attacker")).thenReturn(30);
      lives.when(() -> BattleLivesService.previewCampaignSideLives(war, battle, "attacker"))
          .thenReturn(new SideLivesPreview(3, 30, 7, 23, 0));
      signup.when(() -> CampaignWarbandSignupService.signupClosedLore(eq(war), any(Instant.class)))
          .thenReturn("Signup opens at 20:00");
      ItemStack preview = menus.createWarbandItem(band);
      lore(preview, "Side lives: 23");
      lore(preview, "Pool 30");
      lore(preview, "Soldiers: 7/30");
      lore(preview, "Signup opens at 20:00");
      signup.when(() -> CampaignWarbandSignupService.isSignupOpen(eq(war), any(Instant.class))).thenReturn(true);
      lives.when(() -> BattleLivesService.previewCampaignSideLives(war, battle, "attacker"))
          .thenReturn(new SideLivesPreview(0, 0, 0, 0, 0));
      assertTrue(menus.createWarbandItem(band).getItemMeta().getLore().stream().noneMatch(line -> line.contains("Signup opens")));
      battle.setStarted(true);
      battle.getSideById("attacker").setLives(11);
      lore(menus.createWarbandItem(band), "Lives: 11");
      battle.clearSides();
      assertTrue(menus.createWarbandItem(band).getItemMeta().getLore().stream().noneMatch(line -> line.contains("Lives:")));
    }
  }

  @Test
  void hiddenRaidWarbandsAreFilteredForTheViewerAndRefreshUsesThatSameViewer() {
    Warband visible = new Warband("visible", alice);
    Warband hidden = new Warband("hidden", player("Bob"));
    WarbandManager.addWarband(hidden);
    WarbandManager.addWarband(visible);
    try (MockedStatic<CampaignRaidWarbandService> visibility = mockStatic(CampaignRaidWarbandService.class)) {
      visibility.when(() -> CampaignRaidWarbandService.isRaidWarbandHiddenFromPlayer(hidden, alice)).thenReturn(true);
      menus.warbandList(alice);
      assertEquals("visible", name(top().getItem(0)));
      assertNull(top().getItem(1));
      menus.refreshList(top());
      assertEquals("visible", name(top().getItem(0)));
      assertNull(top().getItem(1));
    }
  }

  @Test
  void explicitHelperButtonsPreserveLegacyIndicatorsAndNullBattleHints() {
    Battle battle = battle("front", BattleType.FIELD);
    battle.setLives(17);
    ItemStack life = menus.createLifeCount(battle);
    assertEquals("Lives: 17", name(life));
    lore(life, "Each side has 17 respawns");
    battle.setStarted(true);
    ItemStack started = menus.createStartButton(battle);
    assertTrue(started.getItemMeta().hasEnchant(Enchantment.UNBREAKING));
    assertTrue(started.getItemMeta().hasItemFlag(ItemFlag.HIDE_ENCHANTS));
    assertEquals("Per-side lives", name(menus.createManualSideLivesHintItem(null)));
    battle.setBattleType(BattleType.RAID);
    assertEquals(1, menus.createManualSideLivesHintItem(battle).getItemMeta().getLore().size());
  }

  @ParameterizedTest
  @CsvSource({"60,120", "120,180", "180,240", "240,300", "300,60", "77,180"})
  void durationCycleHasAStableWrapAndFallback(int current, int expected) {
    assertEquals(expected, BattleInventoryManager.cycleContestDuration(current));
  }

  @ParameterizedTest
  @CsvSource({"5,10", "10,15", "15,20", "20,25", "25,50", "50,5", "77,25"})
  void defenderLivesCycleHasAStableWrapAndFallback(int current, int expected) {
    assertEquals(expected, BattleInventoryManager.cycleDefenderLives(current));
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void ordinaryWarbandEntriesStillRunExactlyOnceInEitherListenerOrder(boolean warbandFirst) {
    WarbandManager.addWarband(new Warband("mine", alice));
    for (int index = 0; index < 35; index++) WarbandManager.addWarband(new Warband("other-" + index, player("Leader" + index)));
    menus.warbandList(alice);
    InventoryClickEvent event = ui.click(alice, 0);
    BattleManager battleListener = new BattleManager();
    WarbandManager warbandListener = new WarbandManager();
    if (warbandFirst) { warbandListener.invenClick(event); battleListener.invenClick(event); }
    else { battleListener.invenClick(event); warbandListener.invenClick(event); }
    assertTrue(event.isCancelled());
    Said.refused(alice, "Already in this warband, use /warband leave to leave it");
    assertEquals(Kind.WARBAND_LIST, menu());
  }

  @Test
  void paginatedSideEditingStillChecksTheCurrentBattleStartedStateAndRoutesBack() {
    Battle battle = battle("front", BattleType.FIELD);
    for (int index = 0; index < 35; index++) battle.addSide(new BattleSide("extra-" + index, battle.getLifeType(), 5));
    BattleManager.currentBattle.put(alice, battle);
    menus.sideView(alice, battle);
    BattleManager listener = new BattleManager();
    listener.invenClick(ui.click(alice, 25));
    assertEquals("extra-22", BattleInventoryManager.getSideIdFromItem(top().getItem(0)));
    battle.setStarted(true);
    listener.invenClick(ui.click(alice, 0));
    Said.refused(alice, "Cannot edit a battle while it has started");
    assertFalse(BattleManager.currentSideEdit.containsKey(alice));
    listener.invenClick(ui.click(alice, 26));
    assertEquals(Kind.BATTLE, menu());
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void removedMembersCannotUseARespawnMenuOpenedOrPagedAfterTheyLeave(boolean alreadyOpen) {
    Battle battle = battle("front", BattleType.FIELD);
    Warband band = new Warband("scouts", player("Bob"));
    band.addPlayer(alice);
    battle.getSides().getFirst().addBand(band);
    WarbandManager.addWarband(band);
    for (int index = 0; index < 35; index++) point(battle, "point-" + index, index, 100);
    battle.getPointManager().setPoints(battle.getPoints());
    if (alreadyOpen) menus.spawnList(alice, battle);
    band.removePlayer(alice);
    assertNull(battle.getSideByPlayer(alice));
    if (alreadyOpen) assertDoesNotThrow(() -> new BattleManager().invenClick(ui.click(alice, 25)));
    else assertDoesNotThrow(() -> menus.spawnList(alice, battle));
    assertTrue(java.util.Arrays.stream(top().getContents()).filter(java.util.Objects::nonNull)
        .noneMatch(item -> item.getType() == Material.GREEN_CONCRETE));
    verify(alice, never()).teleport(any(Location.class));
  }


  /** Names are saved with their colours. */
  @Test
  void namesKeepTheirOwnColoursInBattleMenus() {
    Battle battle = battle("front", BattleType.FIELD);
    battle.setDisplayName("§x§1§1§2§2§3§3Northern Front");
    Side side = mock(Side.class);
    Faction faction = mock(Faction.class);
    when(side.getLeader()).thenReturn(faction);
    when(faction.getName()).thenReturn("§x§4§4§5§5§6§6North");
    Warband host = Warband.createRaidShell("north", side, "attacker");
    battle.getSides().getFirst().addBand(host);
    assertTrue(menus.createBattleItem(battle).getItemMeta().getDisplayName().contains("§x§1§1§2§2§3§3Northern Front"));
    assertTrue(menus.createBattleInfoItem(battle).getItemMeta().getDisplayName().contains("§x§1§1§2§2§3§3Northern Front"));
    assertTrue(menus.createWarbandItem(host).getItemMeta().getDisplayName().contains("§x§4§4§5§5§6§6North"));
    assertTrue(menus.createSideItem(battle.getSides().getFirst()).getItemMeta().getLore().getFirst().contains("§x§4§4§5§5§6§6North"));
  }

  /** An owner may call every title and button the same: menus are told by holder, buttons by tag or slot. */
  @ParameterizedTest
  @ValueSource(strings = {"pages", "warband entry", "refresh", "refresh warbands", "side editing", "respawns"})
  void clicksDoNotDependOnWhatTheTextsSay(String flow, @org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) {
    try (var own = net.tfminecraft.simplefactions.messages.OwnTexts.renamedMenus(folder)) {
      switch (flow) {
        case "pages" -> {
          for (int index = 0; index < 35; index++) battle("front-" + index, BattleType.FIELD);
          menus.battleList(alice);
          new BattleManager().invenClick(ui.click(alice, 25));
          assertEquals("front-24", tag("battle_id", 0));
          new BattleManager().invenClick(ui.click(alice, 24));
          assertEquals("front-0", tag("battle_id", 0));
          new BattleManager().invenClick(ui.click(alice, 0));
          assertEquals(Kind.SIDE_SELECTION, menu());
          new BattleManager().invenClick(ui.click(alice, 26));
          assertEquals(Kind.BATTLE_LIST, menu());
        }
        case "warband entry" -> ordinaryWarbandEntriesStillRunExactlyOnceInEitherListenerOrder(true);
        case "refresh" -> {
          for (int index = 0; index < 35; index++) battle("front-" + index, BattleType.FIELD);
          menus.battleList(alice);
          new BattleManager().invenClick(ui.click(alice, 25));
          menus.refreshList(top());
          assertEquals("front-24", tag("battle_id", 0));
        }
        case "refresh warbands" -> {
          menus.warbandList(alice);
          WarbandManager.addWarband(new Warband("late", alice));
          menus.refreshList(top());
          assertEquals("late", tag("id", 0));
        }
        case "side editing" -> paginatedSideEditingStillChecksTheCurrentBattleStartedStateAndRoutesBack();
        case "respawns" -> removedMembersCannotUseARespawnMenuOpenedOrPagedAfterTheyLeave(true);
        default -> fail(flow);
      }
    }
  }

  private String tag(String key, int slot) {
    return ui.data(top().getItem(slot), key);
  }
}
