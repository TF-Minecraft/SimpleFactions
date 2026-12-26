package net.tfminecraft.simplefactions;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.extension.ExtendWith;
import net.tfminecraft.simplefactions.testsupport.Said;
import io.papermc.paper.plugin.configuration.PluginMeta;
import io.papermc.paper.plugin.provider.classloader.ConfiguredPluginClassLoader;
import io.papermc.paper.plugin.provider.classloader.PluginClassLoaderGroup;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.logging.Logger;
import net.tfminecraft.simplefactions.database.BattleData;
import net.tfminecraft.simplefactions.database.Database;
import net.tfminecraft.simplefactions.database.JsonUtil;
import net.tfminecraft.simplefactions.database.WarbandData;
import net.tfminecraft.simplefactions.diplomacy.Relation;
import net.tfminecraft.simplefactions.espionage.EspionageService;
import net.tfminecraft.simplefactions.espionage.SpecialPositionsConfigFile;
import net.tfminecraft.simplefactions.guild.hub.VehicleFrameworkTrackProvinces;
import net.tfminecraft.simplefactions.guild.network.TradeGraph;
import net.tfminecraft.simplefactions.identity.LeaderCharacterListener;
import net.tfminecraft.simplefactions.inactivity.InactivityService;
import net.tfminecraft.simplefactions.integration.rpcharacters.chat.RpCharactersChatIntegration;
import net.tfminecraft.simplefactions.loaders.BattleTemplateLoader;
import net.tfminecraft.simplefactions.loaders.BranchLoader;
import net.tfminecraft.simplefactions.loaders.CompanyUpgradeLoader;
import net.tfminecraft.simplefactions.loaders.ConfigLoader;
import net.tfminecraft.simplefactions.loaders.GuildLoader;
import net.tfminecraft.simplefactions.loaders.InstallationConfigLoader;
import net.tfminecraft.simplefactions.loaders.ProvinceLoader;
import net.tfminecraft.simplefactions.loaders.RankLoader;
import net.tfminecraft.simplefactions.loaders.RegimentLoader;
import net.tfminecraft.simplefactions.loaders.RegionLoader;
import net.tfminecraft.simplefactions.loaders.RelationLoader;
import net.tfminecraft.simplefactions.loaders.TierLoader;
import net.tfminecraft.simplefactions.loaders.TitleLoader;
import net.tfminecraft.simplefactions.loaders.UpgradeLoader;
import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;
import net.tfminecraft.simplefactions.managers.CommandManager;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.managers.LedgerCommandManager;
import net.tfminecraft.simplefactions.managers.ProvinceManager;
import net.tfminecraft.simplefactions.managers.RequestManager;
import net.tfminecraft.simplefactions.managers.SessionManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.map.ProvinceGrid;
import net.tfminecraft.simplefactions.map.infra.TrackProvinceCache;
import net.tfminecraft.simplefactions.map.presence.ProvincePresenceService;
import net.tfminecraft.simplefactions.map.presence.ProvincePresenceTickService;
import net.tfminecraft.simplefactions.mercenary.stat.MercenaryStatService;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.testsupport.FactionDomainFixture;
import net.tfminecraft.simplefactions.testsupport.PersistenceFilesFixture;
import net.tfminecraft.simplefactions.vehicles.VehicleIntegrationListener;
import net.tfminecraft.simplefactions.vehicles.fees.VehicleFeeStore;
import net.tfminecraft.simplefactions.vehicles.maintenance.VehicleMaintenancePersistence;
import net.tfminecraft.simplefactions.vehicles.maintenance.VehicleMaintenanceStore;
import net.tfminecraft.simplefactions.vehicles.registry.OwnershipMode;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRecord;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRegistry;
import net.tfminecraft.simplefactions.vehicles.registry.VehicleOwnershipQueries;
import net.tfminecraft.simplefactions.vehicles.registry.VehicleRegistryPersistence;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.persistence.BattlePersistenceService;
import net.tfminecraft.simplefactions.war.battle.template.BattleTemplate;
import net.tfminecraft.simplefactions.war.battle.template.BattleTemplateService;
import net.tfminecraft.simplefactions.war.battle.ui.BattleCommandManager;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandManager;
import net.tfminecraft.simplefactions.war.campaign.raid.RaidCommandManager;
import net.tfminecraft.simplefactions.war.campaign.raid.intruder.CampaignRaidIntruderService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleScheduleTickService;
import net.tfminecraft.simplefactions.war.campaign.ui.CampaignViewRefreshService;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.freeze.VfBuildersConstructionFreeze;
import net.tfminecraft.vehicleframework.data.OwnedVehicleSummary;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.PluginLoader;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

@ExtendWith(Said.class)
class PluginLifecycleCoverageTest {
  private FactionDomainFixture domain;
  private PersistenceFilesFixture disk;
  private SimpleFactions plugin;
  private PluginManager plugins;
  private Logger logger;
  private FileConfiguration oldConfig;
  private boolean oldMapEnabled;
  private final Map<Class<?>, MockedStatic<?>> statics = new LinkedHashMap<>();
  private final Map<String, Object> fields = new LinkedHashMap<>();
  private final Map<String, PluginCommand> commands = new LinkedHashMap<>();
  private final List<Listener> listeners = new ArrayList<>();

  @SuppressWarnings("unchecked")
  private <T> MockedStatic<T> scoped(Class<T> type) {
    return (MockedStatic<T>) statics.computeIfAbsent(type, key -> mockStatic(type));
  }

  private void field(String name, Object value) throws Exception {
    Field field = SimpleFactions.class.getDeclaredField(name);
    field.setAccessible(true);
    field.set(plugin, value);
    fields.put(name, value);
  }

  private <T> T dependency(String name, Class<T> type) {
    return type.cast(fields.get(name));
  }

  @BeforeEach
  void setup() throws Exception {
    disk = new PersistenceFilesFixture();
    domain = new FactionDomainFixture();
    oldConfig = SimpleFactions.config;
    oldMapEnabled = Cache.mapEnabled;
    Cache.mapEnabled = false;
    plugin = mock(SimpleFactions.class, CALLS_REAL_METHODS);
    plugins = mock(PluginManager.class);
    logger = mock(Logger.class);
    doReturn(disk.root.toFile()).when(plugin).getDataFolder();
    doReturn(domain.ui.server).when(plugin).getServer();
    doReturn(logger).when(plugin).getLogger();
    doReturn("SimpleFactions").when(plugin).getName();
    doReturn("simplefactions").when(plugin).namespace();
    doReturn(new YamlConfiguration()).when(plugin).getConfig();
    doAnswer(
            call ->
                commands.computeIfAbsent(call.getArgument(0), name -> mock(PluginCommand.class)))
        .when(plugin)
        .getCommand(anyString());
    when(domain.ui.server.getPluginManager()).thenReturn(plugins);
    doAnswer(
            call -> {
              listeners.add(call.getArgument(0));
              return null;
            })
        .when(plugins)
        .registerEvents(any(), eq(plugin));
    doAnswer(
            call -> {
              String name = call.getArgument(0);
              Path destination = disk.root.resolve(name);
              try (var input = SimpleFactions.class.getClassLoader().getResourceAsStream(name)) {
                assertNotNull(input, "Bundled config " + name);
                Files.copy(input, destination);
              }
              return null;
            })
        .when(plugin)
        .saveResource(anyString(), eq(false));
    // Substitute lifecycle boundaries, keeping the plugin's orchestration and callbacks real.
    for (Field field : SimpleFactions.class.getDeclaredFields()) {
      if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) continue;
      if (Set.of(
              "provinceGrid",
              "trackRefreshTask",
              "vehicleRegistryPersistence",
              "vehicleMaintenancePersistence")
          .contains(field.getName())) continue;
      field(field.getName(), mock(field.getType()));
    }
    field("commands", new CommandManager());
    field(
        "ledgerCommandManager",
        new LedgerCommandManager(dependency("inventoryManager", InventoryManager.class)));
    field("battleCommandManager", new BattleCommandManager());
    field("raidCommandManager", new RaidCommandManager());
    field("vehicleRegistry", new PlayerVehicleRegistry());
    field("vehicleFeeStore", new VehicleFeeStore());
    field("vehicleMaintenanceStore", new VehicleMaintenanceStore());
    for (Class<?> type :
        List.of(
            InactivityService.class,
            net.tfminecraft.simplefactions.vehicles.registry.VehiclePayerMigration.class,
            net.tfminecraft.tlibs.character.Characters.class,
            EspionageService.class,
            SpecialPositionsConfigFile.class,
            VehiclesConfigLoader.class,
            InstallationConfigLoader.class,
            RegionLoader.class,
            FactionManager.class,
            WarManager.class,
            RequestManager.class,
            ProvincePresenceTickService.class,
            CampaignRaidIntruderService.Tick.class,
            BattlePersistenceService.class,
            BattleScheduleTickService.class,
            CampaignViewRefreshService.class,
            BattleManager.class,
            MercenaryStatService.class,
            TradeGraph.class,
            RpCharactersChatIntegration.class,
            VfBuildersConstructionFreeze.class,
            LeaderCharacterListener.class)) scoped(type);
    scoped(VehiclesConfigLoader.class).when(VehiclesConfigLoader::rollbackPoint).thenCallRealMethod();
    // Character identity is ready and the data was migrated earlier, unless a test says otherwise.
    scoped(net.tfminecraft.tlibs.character.Characters.class)
        .when(net.tfminecraft.tlibs.character.Characters::available)
        .thenReturn(true);
    scoped(net.tfminecraft.tlibs.character.Characters.class)
        .when(net.tfminecraft.tlibs.character.Characters::legacyHeirsReady)
        .thenReturn(true);
    disk.write("migrations/character-v1.json", "{\"complete\":true,\"stores\":{}}");
    SimpleFactions.plugin = plugin;
  }

  @Test
  void incompatibleCharacterApiDisablesBeforeOpeningOrSavingState() {
    scoped(net.tfminecraft.tlibs.character.Characters.class)
        .when(net.tfminecraft.tlibs.character.Characters::legacyHeirsReady)
        .thenThrow(new NoSuchMethodError("legacyHeirsReady"));
    plugin.onEnable();
    plugin.onDisable();
    verify(plugins).disablePlugin(plugin);
    verify(logger).severe(contains("TLibs 2.9.0"));
    verify(plugin, never()).getConfig();
    scoped(BattlePersistenceService.class).verifyNoInteractions();
    scoped(InactivityService.class).verifyNoInteractions();
    assertTrue(listeners.isEmpty());
  }

  @Test
  void aTLibsWithoutMessagesDisablesBeforeOpeningOrSavingState() throws Exception {
    Map<Path, String> saved = unloadedSavedState();
    scoped(net.tfminecraft.tlibs.feedback.MessageType.class)
        .when(net.tfminecraft.tlibs.feedback.MessageType::values)
        .thenThrow(new NoClassDefFoundError("net/tfminecraft/tlibs/feedback/MessageType"));
    plugin.onEnable();
    plugin.onDisable();
    verify(plugins).disablePlugin(plugin);
    verify(logger).severe(contains("TLibs 2.9.0"));
    verify(plugin, never()).getConfig();
    scoped(BattlePersistenceService.class).verifyNoInteractions();
    assertTrue(listeners.isEmpty());
    assertSavedStateUnchanged(saved);
  }

  @ParameterizedTest
  @ValueSource(strings = {"broken", "unwritable"})
  void aMessagesFileThatCannotBeReadNeverStopsTheStart(String state) throws Exception {
    if (state.equals("broken")) disk.write("messages.yml", "raid: [\"");
    else Files.createDirectories(disk.root.resolve("messages.yml/folder"));
    plugin.onEnable();
    verify(plugins, never()).disablePlugin(plugin);
    assertTrue(plugin.isStarted());
    assertEquals(
        "Joined the campaign raid muster.",
        net.tfminecraft.simplefactions.messages.Texts.word("raid.joined"));
  }

  @AfterEach
  void close() throws Exception {
    try {
      List<MockedStatic<?>> values = new ArrayList<>(statics.values());
      for (int i = values.size() - 1; i >= 0; i--) values.get(i).close();
      SimpleFactions.config = oldConfig;
      Cache.mapEnabled = oldMapEnabled;
      domain.close();
    } finally {
      disk.close();
    }
  }

  @Test
  void startupRegistersGameplayAndShutdownSavesLoadedState() throws Exception {
    plugin.onEnable();
    assertSame(plugin, SimpleFactions.getInstance());
    assertSame(plugin.getConfig(), SimpleFactions.config);
    for (String name :
        List.of(
            "faction",
            "guild",
            "ledger",
            "company",
            "mercenaries",
            "warband",
            "battle",
            "raid",
            "war",
            "movement",
            "coalition")) {
      assertTrue(
          commands.containsKey(name),
          "Registered command " + name + "; actual " + commands.keySet());
    }
    verify(commands.get("battle"))
        .setExecutor(dependency("battleCommandManager", BattleCommandManager.class));
    verify(dependency("factionManager", FactionManager.class)).prepare();
    verify(dependency("inventoryManager", InventoryManager.class)).start();
    verify(dependency("sessionManager", SessionManager.class)).start();
    verify(dependency("battleManager", BattleManager.class)).start();
    assertTrue(listeners.contains(dependency("inventoryManager", InventoryManager.class)));
    assertTrue(Files.isRegularFile(disk.root.resolve("config.yml")));
    assertTrue(Files.isRegularFile(disk.root.resolve("Guilds/guild-types.yml")));
    plugin.createFolders();
    plugin.createConfigs();
    scoped(FactionManager.class).when(FactionManager::isLoaded).thenReturn(true);
    scoped(FactionManager.class).when(FactionManager::getTimer).thenReturn(100);
    scoped(FactionManager.class).when(FactionManager::getDay).thenReturn(4);
    Faction faction = mock(Faction.class);
    FactionManager.factions.add(faction);
    War war = mock(War.class);
    scoped(WarManager.class).when(WarManager::get).thenReturn(List.of(war));
    SimpleFactions.getVehicleRegistry()
        .register(
            new PlayerVehicleRecord(
                UUID.randomUUID(), "cart-1", "cart", OwnershipMode.PERSONAL, "dock"));
    plugin.onDisable();
    Database db = dependency("db", Database.class);
    verify(db).saveTimer(eq(100), eq(4), anyLong());
    verify(db).saveFaction(faction);
    verify(db).saveWar(war);
    verify(dependency("sessionManager", SessionManager.class)).end();
    assertTrue(Files.isRegularFile(disk.root.resolve("Cache/vehicles_registry.json")));
    scoped(BattlePersistenceService.class).verify(BattlePersistenceService::saveAll);
    scoped(BattlePersistenceService.class).verify(BattlePersistenceService::stopAutosave);
    scoped(BattleManager.class).verify(BattleManager::shutdown);
    scoped(CampaignViewRefreshService.class).verify(CampaignViewRefreshService::stop);
  }

  @Test
  void startupImportsLegacyGuildBalancesAndTheDeathReconcileTimerFailsClosed() throws Exception {
    var deaths = scoped(net.tfminecraft.simplefactions.identity.death.CharacterDeaths.class);
    var economy = scoped(net.tfminecraft.simplefactions.economy.EconomyRuntime.class);
    var treasuries = scoped(net.tfminecraft.simplefactions.economy.GuildTreasury.class);
    UUID bankedId = UUID.randomUUID();
    UUID banklessId = UUID.randomUUID();
    net.tfminecraft.simplefactions.guild.Guild banked =
        mock(net.tfminecraft.simplefactions.guild.Guild.class);
    net.tfminecraft.simplefactions.objects.Bank bank =
        mock(net.tfminecraft.simplefactions.objects.Bank.class);
    when(bank.legacyBalance()).thenReturn(42.5);
    when(banked.getIncarnationId()).thenReturn(bankedId);
    when(banked.getBank()).thenReturn(bank);
    var bankedLedger = mock(net.tfminecraft.simplefactions.guild.income.Ledger.class);
    when(bankedLedger.getCitizenTaxesCopy()).thenReturn(Map.of("tax", 1.5));
    when(banked.getLedger()).thenReturn(bankedLedger);
    net.tfminecraft.simplefactions.guild.Guild bankless =
        mock(net.tfminecraft.simplefactions.guild.Guild.class);
    when(bankless.getIncarnationId()).thenReturn(banklessId);
    var banklessLedger = mock(net.tfminecraft.simplefactions.guild.income.Ledger.class);
    when(banklessLedger.getCitizenTaxesCopy()).thenReturn(Map.of());
    when(bankless.getLedger()).thenReturn(banklessLedger);
    scoped(FactionManager.class)
        .when(FactionManager::getAllGuilds)
        .thenReturn(List.of(banked, bankless));

    plugin.onEnable();

    assertTrue(plugin.isStarted());
    assertNotNull(plugin.getRealmSettlementService());
    treasuries.verify(
        () ->
            net.tfminecraft.simplefactions.economy.GuildTreasury.importLegacy(
                bankedId, 42.5, Map.of("tax", 1.5)));
    // A guild without a bank imports a zero legacy balance.
    treasuries.verify(
        () ->
            net.tfminecraft.simplefactions.economy.GuildTreasury.importLegacy(
                banklessId, 0.0, Map.of()));
    verify(banked).updateWealth();
    verify(bankless).updateWealth();

    var task = org.mockito.ArgumentCaptor.forClass(Runnable.class);
    // Hourly, first at 30.5 min and 11 ticks: off the map's hourly full update, the whole-minute
    // timers and the once-a-second tasks.
    verify(domain.ui.scheduler).runTaskTimer(eq(plugin), task.capture(), eq(36611L), eq(72000L));
    task.getValue().run();
    deaths.verify(
        net.tfminecraft.simplefactions.identity.death.CharacterDeaths::reconcile, times(2));
    economy.verify(
        () -> net.tfminecraft.simplefactions.economy.EconomyRuntime.failClosed(any()), never());
    deaths
        .when(net.tfminecraft.simplefactions.identity.death.CharacterDeaths::reconcile)
        .thenThrow(new IOException("death journal stuck"));
    task.getValue().run();
    economy.verify(
        () ->
            net.tfminecraft.simplefactions.economy.EconomyRuntime.failClosed(
                any(IOException.class)));
  }

  @Test
  void aFailedLegacyImportFailsTheFinancialStateAndDisablesThePlugin() {
    var treasuries = scoped(net.tfminecraft.simplefactions.economy.GuildTreasury.class);
    treasuries
        .when(
            () ->
                net.tfminecraft.simplefactions.economy.GuildTreasury.importLegacy(
                    any(), anyDouble(), any()))
        .thenThrow(new IllegalStateException("legacy import refused"));
    net.tfminecraft.simplefactions.guild.Guild guild =
        mock(net.tfminecraft.simplefactions.guild.Guild.class);
    when(guild.getIncarnationId()).thenReturn(UUID.randomUUID());
    var ledger = mock(net.tfminecraft.simplefactions.guild.income.Ledger.class);
    when(ledger.getCitizenTaxesCopy()).thenReturn(Map.of());
    when(guild.getLedger()).thenReturn(ledger);
    scoped(FactionManager.class).when(FactionManager::getAllGuilds).thenReturn(List.of(guild));

    plugin.onEnable();

    assertFalse(plugin.isStarted());
    verify(plugins).disablePlugin(plugin);
    verify(logger)
        .log(
            eq(java.util.logging.Level.SEVERE),
            contains("Faction money recovery is incomplete"),
            any(IllegalStateException.class));
    verify(dependency("inventoryManager", InventoryManager.class), never()).start();
  }

  private Map<Path, String> unloadedSavedState() throws Exception {
    var faction = domain.data("prior", "PriorLeader");
    faction.titles = List.of("prior_county");
    faction.military = List.of("guard.12.3");
    BattleData battle = new BattleData();
    battle.id = "prior_battle";
    battle.battleType = "field";
    WarbandData warband = new WarbandData();
    warband.id = "prior_warband";
    warband.leaderId = UUID.randomUUID().toString();
    warband.memberIds.add(warband.leaderId);
    Map<Path, String> saved = new LinkedHashMap<>();
    for (var entry :
        Map.of(
                "Data/prior.json", JsonUtil.GSON.toJson(faction),
                "Battles/battle_prior_battle.json", JsonUtil.GSON.toJson(battle),
                "Warbands/warband_prior_warband.json", JsonUtil.GSON.toJson(warband),
                "Cache/data.json", "{\"time\":450,\"day\":12}")
            .entrySet()) {
      saved.put(disk.write(entry.getKey(), entry.getValue()), entry.getValue());
    }
    return saved;
  }

  private void assertSavedStateUnchanged(Map<Path, String> saved) {
    assertAll(
        saved.entrySet().stream()
            .map(
                entry ->
                    () -> {
                      assertTrue(
                          Files.isRegularFile(entry.getKey()),
                          "Startup failure removed " + entry.getKey());
                      assertEquals(
                          entry.getValue(),
                          Files.readString(entry.getKey()),
                          "Startup failure rewrote " + entry.getKey());
                    }));
  }

  @ParameterizedTest
  @ValueSource(strings = {"titles", "regiments"})
  void malformedInitialDefinitionsAbortBeforeGameplayAndPreserveSavedState(String catalog)
      throws Exception {
    Map<Path, String> saved = unloadedSavedState();
    if (catalog.equals("titles")) {
      disk.write("Input/county.json", "{ malformed");
    } else {
      field("regimentLoader", new RegimentLoader());
      disk.write("regiments.yml", "guard: [unterminated\n");
    }
    scoped(BattlePersistenceService.class)
        .when(BattlePersistenceService::saveAll)
        .thenCallRealMethod();
    try (var bands = mockStatic(WarbandManager.class)) {
      assertDoesNotThrow(plugin::onEnable);
      assertDoesNotThrow(plugin::onDisable);
      assertAll(
          () -> verify(plugins).disablePlugin(plugin),
          () ->
              assertTrue(
                  listeners.isEmpty(), "Gameplay listeners must wait for valid configuration"),
          () -> verify(dependency("db", Database.class), never()).loadFactions(),
          () -> verify(dependency("factionManager", FactionManager.class), never()).prepare(),
          () -> verify(dependency("inventoryManager", InventoryManager.class), never()).start(),
          () ->
              scoped(BattlePersistenceService.class)
                  .verify(BattlePersistenceService::saveAll, never()),
          () -> scoped(InactivityService.class).verify(InactivityService::save, never()),
          () -> assertSavedStateUnchanged(saved));
    }
    assertTrue(TitleLoader.getTitles().isEmpty());
  }

  @ParameterizedTest
  @ValueSource(strings = {"aptitudes", "provinces", "grid"})
  void failedStartupDisablesThePluginBeforeStartingRuntimeLoops(String step) throws Exception {
    Cache.provincesEnabled = true;
    Map<Path, String> saved = unloadedSavedState();
    scoped(BattlePersistenceService.class)
        .when(BattlePersistenceService::saveAll)
        .thenCallRealMethod();
    try (var grids = mockStatic(ProvinceGrid.class);
        var bands = mockStatic(WarbandManager.class)) {
      if (step.equals("aptitudes"))
        scoped(EspionageService.class)
            .when(() -> EspionageService.loadAptitudes(any()))
            .thenThrow(new IllegalStateException("bad aptitude file"));
      if (step.equals("provinces"))
        when(dependency("provinceLoader", ProvinceLoader.class).loadProvinces(any(), any()))
            .thenThrow(new IllegalStateException("bad province input"));
      if (step.equals("grid"))
        grids.when(() -> ProvinceGrid.load(any())).thenThrow(new IllegalStateException("bad grid"));
      plugin.onEnable();
      verify(plugins).disablePlugin(plugin);
      verify(dependency("factionManager", FactionManager.class), never()).prepare();
      verify(dependency("inventoryManager", InventoryManager.class), never()).start();
      plugin.onDisable();
      assertSavedStateUnchanged(saved);
      verify(dependency("db", Database.class), never()).saveTimer(anyInt(), anyInt(), anyLong());
      verify(dependency("db", Database.class), never()).saveFaction(any());
      verify(dependency("db", Database.class), never()).saveWar(any());
      scoped(BattlePersistenceService.class).verify(BattlePersistenceService::saveAll, never());
      scoped(InactivityService.class).verify(InactivityService::save, never());
      scoped(BattlePersistenceService.class).verify(BattlePersistenceService::stopAutosave);
      verify(dependency("sessionManager", SessionManager.class)).end();
    }
  }

  @Test
  void earlyStartupFailureCannotPruneFilesThatHaveNotBeenLoaded() throws Exception {
    Map<Path, String> saved = unloadedSavedState();
    statics.remove(BattlePersistenceService.class).close();
    scoped(EspionageService.class)
        .when(() -> EspionageService.loadAptitudes(any()))
        .thenThrow(new IllegalStateException("bad aptitude file"));
    try (var bands = mockStatic(WarbandManager.class)) {
      plugin.onEnable();
      verify(plugins).disablePlugin(plugin);
      plugin.onDisable();
      assertSavedStateUnchanged(saved);
    }
  }

  @Test
  void failedTitleReloadRetainsTheLiveDefinitionAndKeepsTheRunningPluginEnabled() throws Exception {
    Path title =
        disk.write(
            "Input/county.json",
            "{\"prior_county\":{\"name\":\"Prior County\",\"provinces\":[3]}}");
    plugin.onEnable();
    var original = TitleLoader.getById("prior_county");
    assertNotNull(original);
    Files.writeString(title, "{ malformed");
    var admin = domain.player("Admin");
    when(admin.hasPermission("simplefactions.admin")).thenReturn(true);
    PluginCommand command = commands.get("faction");
    when(command.getName()).thenReturn("faction");
    Cache.provincesEnabled = true;

    assertTrue(
        assertDoesNotThrow(
            () ->
                dependency("commands", CommandManager.class)
                    .onCommand(admin, command, "faction", new String[] {"reloadtitles"})));

    assertSame(original, TitleLoader.getById("prior_county"));
    assertEquals("{ malformed", Files.readString(title));
    Said.part(admin, "Could not reload titles");
    Said.parts(0, admin, "Reloaded");
    verify(plugins, never()).disablePlugin(plugin);
    plugin.onDisable();
    scoped(BattlePersistenceService.class).verify(BattlePersistenceService::saveAll);
  }

  @Test
  void failedConfigurationReloadPreservesRegimentsWithoutDisablingNormalShutdownSaving()
      throws Exception {
    field("regimentLoader", new RegimentLoader());
    Path regiments =
        disk.write("regiments.yml", "guard:\n  default-slots: 3\n  item:\n    material: PAPER\n");
    plugin.onEnable();
    var original = RegimentLoader.getByString("guard");
    assertNotNull(original);
    Files.writeString(regiments, "guard: [unterminated\n");
    var admin = domain.player("Admin");
    when(admin.hasPermission("simplefactions.admin")).thenReturn(true);
    PluginCommand command = commands.get("faction");
    when(command.getName()).thenReturn("faction");

    assertTrue(
        assertDoesNotThrow(
            () ->
                dependency("commands", CommandManager.class)
                    .onCommand(admin, command, "faction", new String[] {"reloadconfigs"})));

    assertSame(original, RegimentLoader.getByString("guard"));
    assertEquals(3, original.getCurrentSlots());
    Said.part(admin, "Could not reload configs");
    Said.parts(0, admin, "Reloaded");
    verify(plugins, never()).disablePlugin(plugin);
    plugin.onDisable();
    scoped(BattlePersistenceService.class).verify(BattlePersistenceService::saveAll);
  }

  @ParameterizedTest
  @ValueSource(strings = {"battle-templates.yml", "Guilds/guild-types.yml", "Input/county.json"})
  void laterCatalogFailureRestoresCanonicalRegistriesAndSuccessfulRetryRebinds(String rejectedFile)
      throws Exception {
    Map<String, BattleTemplate> originalTemplates = BattleTemplateLoader.getAll();
    try {
      field("rankLoader", new RankLoader());
      field("relationLoader", new RelationLoader());
      field("tierLoader", new TierLoader());
      field("battleTemplateLoader", new BattleTemplateLoader());
      field("guildLoader", new GuildLoader());
      statics.remove(FactionManager.class).close();
      statics.put(FactionManager.class, mockStatic(FactionManager.class, CALLS_REAL_METHODS));
      writeIdentityCatalogs(false);
      plugin.loadConfigs();
      var factionData = domain.data("realm", "Alice");
      factionData.titles = List.of("county_owned");
      Faction faction = domain.saved(factionData);
      Faction neighbor = domain.saved("neighbor", "Bob");
      Relation relation =
          new Relation(RelationLoader.getType("ally"), RelationLoader.getAttitude("friendly"), 9);
      faction.getRelations().put(neighbor.getId(), relation);
      faction
          .getDiplomacyHandler()
          .getTradeRelations()
          .put(neighbor.getId(), RelationLoader.getType("trade"));
      faction
          .getDiplomacyHandler()
          .getTreatyRelations()
          .put(neighbor.getId(), RelationLoader.getType("treaty"));
      List<List<?>> registries = identityRegistries();
      List<List<?>> entries = new ArrayList<>();
      for (List<?> registry : registries) entries.add(new ArrayList<>(registry));
      var originalRank = faction.getRank();
      var originalType = relation.getType();
      var originalAttitude = relation.getAttitude();
      var originalTitle = faction.getTitles().getFirst();
      var originalTier = originalTitle.getTier();
      var originalTierTitles = new ArrayList<>(TitleLoader.getByTier(originalTier));
      assertEquals(2, originalTierTitles.size());
      writeIdentityCatalogs(true);
      Path broken =
          disk.write(
              rejectedFile, rejectedFile.endsWith("json") ? "{ malformed" : "bad: [unterminated\n");
      var emitted = new java.util.concurrent.atomic.AtomicReference<RuntimeException>();
      doAnswer(
              call -> {
                try {
                  return call.callRealMethod();
                } catch (RuntimeException failure) {
                  emitted.set(failure);
                  throw failure;
                }
              })
          .when(plugin)
          .loadConfigs();

      IllegalStateException failure =
          assertThrows(IllegalStateException.class, SimpleFactions::reloadConfigs);

      assertSame(emitted.get(), failure, "The original loader exception must reach the caller");
      assertNotNull(failure.getCause());
      assertTrue(failure.getMessage().contains(broken.getFileName().toString()));
      assertAll(
          () -> assertRegistryIdentities(registries, entries),
          () -> assertSame(originalRank, RankLoader.getByString("common")),
          () -> assertSame(RankLoader.getByString("common"), faction.getRank()),
          () -> assertSame(originalType, RelationLoader.getType("ally")),
          () -> assertSame(RelationLoader.getType("ally"), relation.getType()),
          () -> assertSame(originalAttitude, RelationLoader.getAttitude("friendly")),
          () -> assertSame(RelationLoader.getAttitude("friendly"), relation.getAttitude()),
          () -> assertSame(originalTitle, TitleLoader.getById("county_owned")),
          () -> assertSame(TitleLoader.getById("county_owned"), faction.getTitles().getFirst()),
          () -> assertSame(originalTier, TierLoader.getByString("county")),
          () -> assertSame(TierLoader.getByString("county"), originalTitle.getTier()),
          () ->
              assertEquals(
                  originalTierTitles, TitleLoader.getByTier(TierLoader.getByString("county"))),
          () ->
              assertSame(
                  RelationLoader.getType("trade"),
                  faction.getDiplomacyHandler().getTradeRelation(neighbor.getId())),
          () ->
              assertSame(
                  RelationLoader.getType("treaty"),
                  faction.getDiplomacyHandler().getTreatyRelations().get(neighbor.getId())),
          () -> assertEquals(9, relation.getOpinion()));
      scoped(FactionManager.class).verify(FactionManager::rebindRanks, never());
      scoped(FactionManager.class).verify(FactionManager::rebindDiplomacy, never());
      scoped(FactionManager.class).verify(FactionManager::reloadTitles, never());
      scoped(FactionManager.class).verify(FactionManager::updateAllPrestigeConverged, never());

      writeIdentityCatalogs(true);
      assertDoesNotThrow(SimpleFactions::reloadConfigs);

      for (int i = 0; i < registries.size(); i++)
        assertSame(registries.get(i), identityRegistries().get(i));
      assertNotSame(originalRank, faction.getRank());
      assertSame(RankLoader.getByString("common"), faction.getRank());
      assertEquals("Updated Common", faction.getRank().getName());
      assertNotSame(originalType, relation.getType());
      assertSame(RelationLoader.getType("ally"), relation.getType());
      assertEquals(25, relation.getType().getTarget());
      assertNotSame(originalAttitude, relation.getAttitude());
      assertSame(RelationLoader.getAttitude("friendly"), relation.getAttitude());
      assertEquals(35, relation.getAttitude().getTarget());
      assertNotSame(originalTitle, faction.getTitles().getFirst());
      assertSame(TitleLoader.getById("county_owned"), faction.getTitles().getFirst());
      assertNotSame(originalTier, faction.getTitles().getFirst().getTier());
      assertSame(TierLoader.getByString("county"), faction.getTitles().getFirst().getTier());
      assertEquals("Updated County", TierLoader.getByString("county").getName());
      assertEquals(
          List.of("county_other", "county_owned"),
          TitleLoader.getByTier(TierLoader.getByString("county")).stream()
              .map(t -> t.getId())
              .toList());
      assertSame(
          RelationLoader.getType("trade"),
          faction.getDiplomacyHandler().getTradeRelation(neighbor.getId()));
      assertSame(
          RelationLoader.getType("treaty"),
          faction.getDiplomacyHandler().getTreatyRelations().get(neighbor.getId()));
      assertEquals(9, relation.getOpinion());
      scoped(FactionManager.class).verify(FactionManager::rebindRanks);
      scoped(FactionManager.class).verify(FactionManager::rebindDiplomacy);
      scoped(FactionManager.class).verify(FactionManager::reloadTitles);
      scoped(FactionManager.class).verify(FactionManager::updateAllPrestigeConverged);
    } finally {
      BattleTemplateLoader.resetForTests();
      originalTemplates.values().forEach(BattleTemplateLoader::putForTests);
    }
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void guildConversionRetainsCapitalAfterConfigurationReload(boolean reloadSucceeds)
      throws Exception {
    field("guildLoader", new GuildLoader());
    statics.remove(FactionManager.class).close();
    statics.put(FactionManager.class, mockStatic(FactionManager.class, CALLS_REAL_METHODS));
    Path guildTypes =
        disk.write("Guilds/guild-types.yml", "realm:\n  base: true\nguild:\n  default: true\n");
    plugin.loadConfigs();
    Faction ruler = domain.saved("ruler", "Alice");
    Faction source = domain.saved("subject", "Bob");
    for (int id : List.of(7, 8))
      domain.provinceData.put(
          id, new net.tfminecraft.simplefactions.map.provinces.Province(id, "PLAINS", 1));
    ruler.addProvince(7);
    ruler.setCapital(7);
    source.addProvince(8);
    source.setCapital(8);
    domain.subject(ruler, source);
    var mainGuild = source.getOrCreateMainGuild();
    mainGuild.addMember("Cara");
    net.tfminecraft.simplefactions.testsupport.TestTreasuries.add(source.getBank(), 20.0);
    var originalBank = source.getBank();
    var originalGuildTypes = GuildLoader.get();
    var originalEntries = new LinkedHashMap<>(originalGuildTypes);
    Files.writeString(
        guildTypes,
        "realm:\n  base: true\n  name: Updated Realm\nguild:\n  default: true\nnew_type: {}\n");
    if (reloadSucceeds) {
      assertDoesNotThrow(SimpleFactions::reloadConfigs);
      assertNotSame(originalEntries.get("realm"), GuildLoader.getBaseType());
      assertEquals("Updated Realm", GuildLoader.getBaseType().getName());
      assertNotNull(GuildLoader.getByString("new_type"));
    } else {
      Path title = disk.write("Input/county.json", "{ malformed");
      IllegalStateException failure =
          assertThrows(IllegalStateException.class, SimpleFactions::reloadConfigs);
      assertTrue(failure.getMessage().contains("county.json"));
      assertEquals("{ malformed", Files.readString(title));
    }

    try (var databases = mockConstruction(Database.class)) {
      assertSame(ruler, source.dissolve(source.getVassals(), source.getGuildHandler().getGuilds()));
      verify(databases.constructed().getFirst()).deleteFaction(source);
    }

    assertAll(
        () -> {
          if (!reloadSucceeds) {
            assertSame(originalGuildTypes, GuildLoader.get());
            assertEquals(
                new ArrayList<>(originalEntries.keySet()),
                new ArrayList<>(GuildLoader.get().keySet()));
            originalEntries.forEach((id, type) -> assertSame(type, GuildLoader.getByString(id)));
          }
        },
        () -> assertSame(ruler, mainGuild.getFaction()),
        () -> assertFalse(mainGuild.isBase()),
        () ->
            assertEquals(8, mainGuild.getCapital(), "Dissolution must retain the subject capital"),
        () -> assertSame(originalBank, mainGuild.getBank()),
        () -> assertEquals(20.0, mainGuild.getBank().getWealth()),
        () -> assertEquals("Bob", mainGuild.getLeader()),
        () -> assertTrue(mainGuild.getMembers().containsAll(List.of("Bob", "Cara"))),
        () -> assertEquals(Set.of(7, 8), Set.copyOf(ruler.getProvinces())),
        () -> assertFalse(FactionManager.factions.contains(source)));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "Guilds/branches.yml",
        "Guilds/upgrades.yml",
        "Guilds/company-upgrades.yml",
        "Input/county.json"
      })
  void rejectedReloadRetainsDependentGuildDefinitions(String rejectedFile) throws Exception {
    var priorCompanyUpgrades = new LinkedHashMap<>(CompanyUpgradeLoader.get());
    try {
      field("guildLoader", new GuildLoader());
      field("branchLoader", new BranchLoader());
      field("upgradeLoader", new UpgradeLoader());
      field("companyUpgradeLoader", new CompanyUpgradeLoader());
      statics.remove(FactionManager.class).close();
      statics.put(FactionManager.class, mockStatic(FactionManager.class, CALLS_REAL_METHODS));
      disk.write("Guilds/guild-types.yml", "realm:\n  base: true\nguild:\n  default: true\n");
      disk.write(
          "Guilds/branches.yml",
          """
          bureaucracy:
            group: 0
            allowed-types: [realm]
          guild_halls:
            group: 0
            allowed-types: [guild]
          workshops:
            group: 1
            allowed-types: [realm, guild]
          """);
      disk.write("Guilds/upgrades.yml", "storehouse:\n  allowed-types: [realm, guild]\n");
      disk.write("Guilds/company-upgrades.yml", "company_storehouse:\n  allowed-types: [guild]\n");
      plugin.loadConfigs();
      List<Map<String, ?>> registries =
          List.of(
              GuildLoader.get(),
              BranchLoader.get(),
              UpgradeLoader.get(),
              CompanyUpgradeLoader.get());
      List<Map<String, ?>> entries = new ArrayList<>();
      for (var registry : registries) entries.add(new LinkedHashMap<>(registry));
      Faction ruler = domain.saved("ruler", "Alice");
      Faction source = domain.saved("subject", "Bob");
      for (int id : List.of(7, 8))
        domain.provinceData.put(
            id, new net.tfminecraft.simplefactions.map.provinces.Province(id, "PLAINS", 1));
      ruler.addProvince(7);
      ruler.setCapital(7);
      source.addProvince(8);
      source.setCapital(8);
      domain.subject(ruler, source);
      var mainGuild = source.getOrCreateMainGuild();
      mainGuild.getBranches().get(0).levelUp();
      mainGuild.getBranches().get(0).levelUp();
      mainGuild.getUpgrades().getFirst().setLevel(3);
      mainGuild.addMember("Cara");
      net.tfminecraft.simplefactions.testsupport.TestTreasuries.add(source.getBank(), 20.0);
      var originalBank = source.getBank();
      Path broken =
          disk.write(
              rejectedFile, rejectedFile.endsWith("json") ? "{ malformed" : "bad: [unterminated\n");

      IllegalStateException failure =
          assertThrows(IllegalStateException.class, SimpleFactions::reloadConfigs);
      assertTrue(failure.getMessage().contains(broken.getFileName().toString()));
      var freshBase = new net.tfminecraft.simplefactions.guild.Guild(ruler);
      var freshGuild = domain.guild(ruler, "fresh_guild", "Dana");
      assertAll(
          () -> {
            List<Map<String, ?>> current =
                List.of(
                    GuildLoader.get(),
                    BranchLoader.get(),
                    UpgradeLoader.get(),
                    CompanyUpgradeLoader.get());
            for (int i = 0; i < registries.size(); i++) {
              assertSame(registries.get(i), current.get(i));
              assertEquals(
                  new ArrayList<>(entries.get(i).keySet()),
                  new ArrayList<>(current.get(i).keySet()));
              for (var entry : entries.get(i).entrySet())
                assertSame(entry.getValue(), current.get(i).get(entry.getKey()));
            }
          },
          () -> assertEquals(Set.of(0, 1), freshBase.getBranches().keySet()),
          () -> assertEquals(Set.of(0, 1), freshGuild.getBranches().keySet()),
          () -> assertNotNull(BranchLoader.getByGroup(GuildLoader.getBaseType(), 0)),
          () -> assertNotNull(BranchLoader.getByGroup(GuildLoader.getDefaultType(), 0)),
          () -> assertTrue(UpgradeLoader.getByString("storehouse").isAllowed(freshGuild.getType())),
          () ->
              assertTrue(
                  CompanyUpgradeLoader.getByString("company_storehouse")
                      .isAllowed(freshGuild.getType())),
          () -> {
            try (var databases = mockConstruction(Database.class)) {
              assertSame(
                  ruler,
                  assertDoesNotThrow(
                      () ->
                          source.dissolve(
                              source.getVassals(), source.getGuildHandler().getGuilds())));
              verify(databases.constructed().getFirst()).deleteFaction(source);
            }
            assertSame(ruler, mainGuild.getFaction());
            assertFalse(mainGuild.isBase());
            assertEquals(8, mainGuild.getCapital());
            assertSame(originalBank, mainGuild.getBank());
            assertEquals(20.0, mainGuild.getBank().getWealth());
            assertEquals("Bob", mainGuild.getLeader());
            assertTrue(mainGuild.getMembers().containsAll(List.of("Bob", "Cara")));
            assertEquals("guild_halls", mainGuild.getBranches().get(0).getId());
            assertEquals(2, mainGuild.getBranches().get(0).getLevel());
            assertEquals("workshops", mainGuild.getBranches().get(1).getId());
            assertEquals(3, mainGuild.getUpgrades().getFirst().getLevel());
            assertEquals(Set.of(7, 8), Set.copyOf(ruler.getProvinces()));
            assertFalse(FactionManager.factions.contains(source));
          });
    } finally {
      CompanyUpgradeLoader.get().clear();
      CompanyUpgradeLoader.get().putAll(priorCompanyUpgrades);
    }
  }

  private static List<List<?>> identityRegistries() {
    return List.of(
        RankLoader.getRanks(),
        RelationLoader.getTypes(),
        RelationLoader.getAttitudes(),
        TierLoader.get(),
        TitleLoader.getTitles());
  }

  private static void assertRegistryIdentities(List<List<?>> references, List<List<?>> entries) {
    List<List<?>> current = identityRegistries();
    for (int i = 0; i < references.size(); i++) {
      assertSame(references.get(i), current.get(i), "Registry collection " + i);
      assertEquals(entries.get(i).size(), current.get(i).size(), "Registry size " + i);
      for (int j = 0; j < entries.get(i).size(); j++)
        assertSame(entries.get(i).get(j), current.get(i).get(j), "Registry " + i + " entry " + j);
    }
  }

  private void writeIdentityCatalogs(boolean updated) throws Exception {
    String common =
        "common:\n  name: "
            + (updated ? "Updated Common" : "Common")
            + "\n  level: 1\n  minimum-prestige: 0\n";
    String renowned = "renowned:\n  name: Renowned\n  level: 2\n  minimum-prestige: 100000\n";
    disk.write("ranks.yml", updated ? renowned + common : common + renowned);
    disk.write(
        "diplomacy.yml",
        """
        types:
          neutral:
            default: true
          ally:
            target: %d
          trade:
            trade-agreement: true
          treaty:
            treaty: true
        attitudes:
          neutral:
            default: true
          friendly:
            target: %d
        """
            .formatted(updated ? 25 : 5, updated ? 35 : 10));
    disk.write(
        "tiers.yml",
        """
        landless:
          name: Landless
          tier: 0
        province:
          name: Province
          tier: 1
          prestige: 10
        county:
          name: %s
          tier: 2
          prestige: 50
        duchy:
          name: Duchy
          tier: 3
          prestige: 100
        """
            .formatted(updated ? "Updated County" : "County"));
    disk.write("battle-templates.yml", "field_default:\n  type: field\n");
    disk.write("Guilds/guild-types.yml", "realm:\n  base: true\nguild:\n  default: true\n");
    String owned =
        "\"county_owned\":{\"name\":\""
            + (updated ? "Updated Title" : "Old Title")
            + "\",\"provinces\":[12]}";
    String other = "\"county_other\":{\"name\":\"Other Title\",\"provinces\":[13]}";
    disk.write(
        "Input/county.json", "{" + (updated ? other + "," + owned : owned + "," + other) + "}");
  }

  @Test
  void enabledProvinceGridSchedulesRefreshAndCancelsItAtShutdown() throws Exception {
    Cache.provincesEnabled = true;
    Cache.mapEnabled = true;
    ProvinceGrid grid = mock(ProvinceGrid.class);
    when(grid.getWidth()).thenReturn(20);
    when(grid.getHeight()).thenReturn(10);
    TrackProvinceCache cache = new TrackProvinceCache();
    try (var grids = mockStatic(ProvinceGrid.class);
        var tracks = mockStatic(TrackProvinceCache.class)) {
      grids.when(() -> ProvinceGrid.load(any())).thenReturn(grid);
      tracks.when(TrackProvinceCache::live).thenReturn(cache);
      plugin.onEnable();
      assertSame(grid, plugin.getProvinceGrid());
      verify(logger).info("Loaded province_id_grid 20x10");
      verify(logger).severe(contains("TFMCWeb is not loaded"));
      verify(logger).info(contains("VehicleFramework is not enabled"));
      scoped(ProvincePresenceTickService.class).verify(ProvincePresenceTickService::start);
      // Track refresh, death reconcile, the coalition timer, the recent playtime tick and autosave,
      // and the war history vote changes.
      assertEquals(6, domain.ui.repeatingTasks.size());
      // The vote changes timer starts with war history, before the track refresh.
      domain.ui.repeatingTasks.get(1).run();
      plugin.onDisable();
      var taskField = SimpleFactions.class.getDeclaredField("trackRefreshTask");
      taskField.setAccessible(true);
      verify((BukkitTask) taskField.get(plugin)).cancel();
    }
  }

  @Test
  void loadAndReloadPreserveConfigurationOrderAndRefreshDerivedFactionState() throws Exception {
    plugin.createFolders();
    plugin.createConfigs();
    plugin.loadConfigs();
    verify(dependency("configLoader", ConfigLoader.class))
        .loadConfig(disk.root.resolve("config.yml").toFile());
    verify(dependency("configLoader", ConfigLoader.class))
        .loadWar(disk.root.resolve("war.yml").toFile());
    verify(dependency("guildLoader", GuildLoader.class))
        .load(disk.root.resolve("Guilds/guild-types.yml").toFile());
    SimpleFactions.reloadConfigs();
    scoped(FactionManager.class).verify(FactionManager::rebindRanks);
    scoped(FactionManager.class).verify(FactionManager::rebindDiplomacy);
    scoped(FactionManager.class).verify(FactionManager::reloadTitles);
    scoped(FactionManager.class).verify(FactionManager::updateAllPrestigeConverged);
    SimpleFactions.reloadTitles();
    scoped(RegionLoader.class).verify(RegionLoader::loadAll, times(3));
  }

  @Test
  void paperClassLoaderConstructsTheRealPluginAndItsServiceGraph() throws Exception {
    PluginDescriptionFile description =
        new PluginDescriptionFile("SimpleFactions", "test", SimpleFactions.class.getName());
    try (var services = mockStatic(net.kyori.adventure.util.Services.class, CALLS_REAL_METHODS)) {
      when(Bukkit.getUnsafe()).thenReturn(mock(org.bukkit.UnsafeValues.class, RETURNS_DEEP_STUBS));
      services
          .when(() -> net.kyori.adventure.util.Services.service(PluginLoader.class))
          .thenReturn(Optional.of(mock(PluginLoader.class)));
      TestPluginLoader loader =
          new TestPluginLoader(description, domain.ui.server, logger, disk.root);
      JavaPlugin constructed =
          (JavaPlugin)
              loader.loadClass(SimpleFactions.class.getName()).getConstructor().newInstance();
      assertSame(constructed, loader.getPlugin());
      assertEquals("SimpleFactions", constructed.getName());
      assertSame(description, constructed.getPluginMeta());
      assertEquals(disk.root.resolve("data").toFile(), constructed.getDataFolder());
      SessionManager sessions =
          (SessionManager)
              constructed.getClass().getMethod("getSessionManager").invoke(constructed);
      assertNotNull(sessions);
      assertSame(
          sessions, constructed.getClass().getMethod("getSessionManager").invoke(constructed));
      // Never enabled, so shutting down touches nothing.
      constructed.onDisable();
      scoped(BattleManager.class).verify(BattleManager::shutdown, never());
      scoped(BattlePersistenceService.class).verify(BattlePersistenceService::saveAll, never());
    }
  }

  @Test
  void enabledIntegrationsRegisterOnceAndHandleLateDependencyEvents() throws Exception {
    Plugin items = mock(Plugin.class);
    when(plugins.getPlugin("ItemsAdder")).thenReturn(items);
    when(plugins.isPluginEnabled("RPCharacters")).thenReturn(true);
    when(plugins.isPluginEnabled("VehicleFramework")).thenReturn(true);
    when(plugins.isPluginEnabled("VFBuilders")).thenReturn(true);
    plugin.onEnable();
    verify(plugins)
        .registerEvents(
            dependency("vehicleIntegrationListener", VehicleIntegrationListener.class), plugin);
    long office =
        listeners.stream()
            .filter(
                net.tfminecraft.simplefactions.espionage.OfficeCharacterDeathListener.class
                    ::isInstance)
            .count();
    assertEquals(1, office);
    assertTrue(
        listeners.stream()
            .anyMatch(
                net.tfminecraft.simplefactions.managers.VotingBoothListener.class::isInstance));
    assertTrue(
        listeners.stream()
            .anyMatch(
                net.tfminecraft.simplefactions.vehicles.fees.VehicleRegistrationFeeListener.class
                    ::isInstance));
    scoped(VfBuildersConstructionFreeze.class)
        .verify(() -> VfBuildersConstructionFreeze.register(plugin));
    for (String dependency :
        List.of("Unrelated", "RPCharacters", "VFBuilders", "VehicleFramework")) {
      Plugin enabled = mock(Plugin.class);
      when(enabled.getName()).thenReturn(dependency);
      for (Listener listener : new ArrayList<>(listeners)) {
        if (listener.getClass().getEnclosingClass() != SimpleFactions.class) continue;
        var method = listener.getClass().getMethod("onPluginEnable", PluginEnableEvent.class);
        method.setAccessible(true);
        method.invoke(listener, new PluginEnableEvent(enabled));
      }
    }
    verify(plugins, times(1))
        .registerEvents(
            dependency("vehicleIntegrationListener", VehicleIntegrationListener.class), plugin);
    assertEquals(
        1,
        listeners.stream()
            .filter(
                net.tfminecraft.simplefactions.espionage.OfficeCharacterDeathListener.class
                    ::isInstance)
            .count());
    domain.ui.runTasks();
    scoped(LeaderCharacterListener.class)
        .verify(() -> LeaderCharacterListener.refresh(null), atLeastOnce());
    scoped(RpCharactersChatIntegration.class)
        .verify(RpCharactersChatIntegration::register, atLeastOnce());
  }

  @Test
  void ownerAndMaintenancePersistenceUsesTheExposedLiveStores() throws Exception {
    assertTrue(plugin.saveVehicleRegistry());
    plugin.onEnable();
    plugin.getVehicleMaintenanceStore().markUnpaid("cart-1", 1234L);
    plugin.recordVehicleOwner("cart-1", "Alice");
    plugin
        .recordVehicleOwners(); // A disabled VehicleFramework leaves existing owner history intact.
    plugin.saveVehicleFees();
    assertTrue(plugin.saveVehicleRegistry());
    VehicleFeeStore fees = new VehicleFeeStore();
    fees.bind(disk.root.resolve("Cache").toFile());
    fees.load();
    assertEquals("Alice", fees.getLastOwner("cart-1"));
    VehicleMaintenanceStore restored = new VehicleMaintenanceStore();
    new VehicleMaintenancePersistence(disk.root.resolve("Cache").toFile(), restored).load();
    assertTrue(restored.isUnpaid("cart-1"));
    PlayerVehicleRegistry registry = SimpleFactions.getVehicleRegistry();
    registry.register(
        new PlayerVehicleRecord(
            UUID.randomUUID(), "berthed", "cart", OwnershipMode.PERSONAL, "dock"));
    plugin.recordVehicleOwner("berthed", "PreviousOwner");
    when(plugins.isPluginEnabled("VehicleFramework")).thenReturn(true);
    UUID payer = UUID.randomUUID();
    registry.register(new PlayerVehicleRecord(payer, "personal", "cart", OwnershipMode.PERSONAL, null));
    registry.register(new PlayerVehicleRecord(UUID.randomUUID(), "pool", "cart", OwnershipMode.POOL, null));
    plugin.recordVehicleOwner("pool", "PreviousOwner");
    domain.player("Bob");
    plugin.recordVehicleOwners();
    fees.load();
    assertEquals(payer.toString(), fees.getLastOwner("personal"));
    assertEquals("PreviousOwner", fees.getLastOwner("berthed"));
    assertNull(fees.getLastOwner("pool"));
    var persistence = mock(VehicleRegistryPersistence.class);
    when(persistence.save()).thenReturn(false);
    field("vehicleRegistryPersistence", persistence);
    assertFalse(plugin.saveVehicleRegistry());
  }

  @Test
  void publicServicesExposeTheSameInstancesUsedByStartupListeners() {
    assertSame(fields.get("provinceManager"), plugin.getProvinceManager());
    assertSame(fields.get("provinceSnapshot"), plugin.getProvinceSnapshot());
    assertSame(fields.get("sessionManager"), plugin.getSessionManager());
    assertSame(
        fields.get("vehicleTransferSessionManager"), plugin.getVehicleTransferSessionManager());
    assertSame(
        fields.get("vehicleReleaseSessionManager"), plugin.getVehicleReleaseSessionManager());
    assertSame(
        fields.get("vehicleMaintenancePaySessionManager"),
        plugin.getVehicleMaintenancePaySessionManager());
    assertSame(
        fields.get("vehicleTransferConsentService"), plugin.getVehicleTransferConsentService());
    assertSame(fields.get("factionVehicleGiveService"), plugin.getFactionVehicleGiveService());
    assertSame(fields.get("upkeepVehicleService"), plugin.getUpkeepVehicleService());
    assertSame(
        fields.get("vehicleHandoverSessionManager"), plugin.getVehicleHandoverSessionManager());
    assertSame(fields.get("vehicleHandoverService"), plugin.getVehicleHandoverService());
    assertSame(
        fields.get("installationVehicleUnberthService"),
        plugin.getInstallationVehicleUnberthService());
    assertSame(fields.get("playerEconomyManager"), SimpleFactions.getPlayerEconomyManager());
    assertSame(fields.get("vehicleUpkeepService"), plugin.getVehicleUpkeepService());
    assertSame(ProvincePresenceService.getInstance(), plugin.getProvincePresenceService());
    assertSame(BattleTemplateService.getInstance(), plugin.getBattleTemplateService());
    assertEquals(Cache.maxExtraNodeCapacity, SimpleFactions.getMaxExtraNodeCapacity());
  }

  @Test
  void trackChangesInvalidateRoutesBeforeRecalculationAndAReadFailureClearsTheSnapshot()
      throws Exception {
    TrackProvinceCache cache = new TrackProvinceCache();
    ProvinceGrid grid = mock(ProvinceGrid.class);
    var province = mock(net.tfminecraft.simplefactions.map.provinces.Province.class);
    when(province.getId()).thenReturn(17);
    ProvinceManager manager = plugin.getProvinceManager();
    when(manager.getProvinces()).thenReturn(List.of(province));
    when(plugins.isPluginEnabled("VehicleFramework")).thenReturn(true);
    try (var tracks = mockStatic(TrackProvinceCache.class);
        var source = mockStatic(VehicleFrameworkTrackProvinces.class)) {
      tracks.when(TrackProvinceCache::live).thenReturn(cache);
      assertFalse(plugin.refreshTrackProvinces());
      field("provinceGrid", grid);
      source
          .when(
              () ->
                  VehicleFrameworkTrackProvinces.sample(
                      eq(Cache.worldName), same(grid), eq(Map.of(17, province))))
          .thenReturn(Set.of(17));
      doAnswer(
              call -> {
                scoped(TradeGraph.class).verify(TradeGraph::forgetRoutes, atLeastOnce());
                scoped(TradeGraph.class).verify(() -> TradeGraph.refresh(manager), atLeastOnce());
                return null;
              })
          .when(manager)
          .recalculate();
      assertTrue(plugin.refreshTrackProvinces());
      assertEquals(Set.of(17), cache.provinces());
      assertFalse(plugin.refreshTrackProvinces());
      verify(manager, times(1)).recalculate();
      source
          .when(() -> VehicleFrameworkTrackProvinces.sample(any(), same(grid), any()))
          .thenThrow(new LinkageError("old tracks API"));
      assertTrue(plugin.refreshTrackProvinces());
      assertTrue(cache.provinces().isEmpty());
      assertFalse(plugin.refreshTrackProvinces());
      verify(manager, times(2)).recalculate();
      verify(logger, times(1)).warning(contains("Could not read VehicleFramework tracks"));
    }
  }

  private void identityReady(boolean ready) {
    scoped(net.tfminecraft.tlibs.character.Characters.class)
        .when(net.tfminecraft.tlibs.character.Characters::legacyHeirsReady)
        .thenReturn(ready);
  }

  private org.bukkit.command.CommandExecutor firstExecutor(String command) {
    var executor = org.mockito.ArgumentCaptor.forClass(org.bukkit.command.CommandExecutor.class);
    verify(commands.get(command), atLeastOnce()).setExecutor(executor.capture());
    return executor.getAllValues().getFirst();
  }

  private void enableEvent(String name) throws Exception {
    Plugin enabled = mock(Plugin.class);
    when(enabled.getName()).thenReturn(name);
    for (Listener listener : new ArrayList<>(listeners)) {
      if (listener.getClass().getEnclosingClass() != SimpleFactions.class) continue;
      var method = listener.getClass().getMethod("onPluginEnable", PluginEnableEvent.class);
      method.setAccessible(true);
      method.invoke(listener, new PluginEnableEvent(enabled));
    }
  }

  @Test
  void everyDeclaredCommandWaitsForIdentity() throws Exception {
    try (var input = SimpleFactions.class.getClassLoader().getResourceAsStream("plugin.yml")) {
      var yaml = YamlConfiguration.loadConfiguration(new java.io.InputStreamReader(input));
      assertEquals(
          yaml.getConfigurationSection("commands").getKeys(false),
          new java.util.HashSet<>(SimpleFactions.COMMANDS));
      for (String name : yaml.getConfigurationSection("commands").getKeys(false)) {
        // No usage line: Bukkit would print it after every refusal a command already explained.
        assertFalse(yaml.contains("commands." + name + ".usage"), name);
        assertFalse(yaml.contains("commands." + name + ".useage"), name);
      }
    }
  }

  @Test
  void waitingForIdentityLoadsTicksAndSavesNothingAndCommandsSaySo() throws Exception {
    identityReady(false);
    Map<Path, String> saved = unloadedSavedState();
    plugin.onEnable();

    assertFalse(net.tfminecraft.simplefactions.api.SimpleFactionsApi.ready());
    assertFalse(plugin.isStarted());
    verify(logger).severe(contains("Waiting for character identity"));
    assertEquals(
        2, listeners.size(), "only the identity watcher and the VehicleFramework enable trigger listen");
    assertEquals(1, domain.ui.repeatingTasks.size(), "only the identity poll ticks");
    verify(dependency("db", Database.class), never()).loadFactions();
    verify(dependency("factionManager", FactionManager.class), never()).prepare();
    for (String name : SimpleFactions.COMMANDS) {
      var executor = firstExecutor(name);
      var sender = domain.player("Waiter");
      assertTrue(executor.onCommand(sender, commands.get(name), name, new String[0]));
      net.tfminecraft.simplefactions.testsupport.Said.told(sender, "Factions are starting up; try again in a moment.");
      var completer = org.mockito.ArgumentCaptor.forClass(org.bukkit.command.TabCompleter.class);
      verify(commands.get(name)).setTabCompleter(completer.capture());
      assertEquals(List.of(), completer.getValue().onTabComplete(sender, commands.get(name), name, new String[0]));
    }
    // Not ready yet: neither the poll nor another plugin's enable starts anything.
    domain.ui.repeatingTasks.getFirst().run();
    enableEvent("RPCharacters");
    verify(dependency("factionManager", FactionManager.class), never()).prepare();

    plugin.onDisable();
    verify(dependency("sessionManager", SessionManager.class), never()).end();
    scoped(BattlePersistenceService.class).verify(BattlePersistenceService::saveAll, never());
    scoped(InactivityService.class).verify(InactivityService::save, never());
    verify(dependency("db", Database.class), never()).saveFaction(any());
    assertSavedStateUnchanged(saved);
    assertFalse(Files.exists(disk.root.resolve("migrations/quarantine.json")));
  }

  @Test
  void identityArrivingByPollStartsEverythingOnceAndAnnouncesReadiness() throws Exception {
    identityReady(false);
    plugin.onEnable();
    Runnable poll = domain.ui.repeatingTasks.getFirst();
    identityReady(true);
    poll.run();

    assertTrue(plugin.isStarted());
    assertTrue(net.tfminecraft.simplefactions.api.SimpleFactionsApi.ready());
    verify(dependency("factionManager", FactionManager.class)).prepare();
    verify(plugins).callEvent(any(net.tfminecraft.simplefactions.events.SimpleFactionsReadyEvent.class));
    poll.run();
    enableEvent("RPCharacters");
    verify(dependency("factionManager", FactionManager.class)).prepare();

    plugin.onDisable();
    assertFalse(net.tfminecraft.simplefactions.api.SimpleFactionsApi.ready());
    verify(dependency("sessionManager", SessionManager.class)).end();
  }

  @Test
  void identityArrivingWithRpCharactersStartsEverything() throws Exception {
    identityReady(false);
    plugin.onEnable();
    identityReady(true);
    enableEvent("SomethingElse");
    verify(dependency("factionManager", FactionManager.class), never()).prepare();
    enableEvent("RPCharacters");
    verify(dependency("factionManager", FactionManager.class)).prepare();
    assertTrue(plugin.isStarted());
  }

  @Test
  void aFailedMigrationKeepsFactionsOfflineWithoutRetrying() throws Exception {
    disk.write("migrations/character-v1.json", "{broken");
    plugin.onEnable();
    verify(logger).log(eq(java.util.logging.Level.SEVERE), contains("Cannot migrate faction data"), any(Throwable.class));
    assertFalse(plugin.isStarted());
    plugin.start();
    verify(dependency("factionManager", FactionManager.class), never()).prepare();
    plugin.onDisable();
    scoped(BattlePersistenceService.class).verify(BattlePersistenceService::saveAll, never());
  }

  @Test
  void startMigratesStoredNamesBeforeAnythingLoads() throws Exception {
    Files.delete(disk.root.resolve("migrations/character-v1.json"));
    String heir = UUID.randomUUID().toString();
    UUID account = UUID.randomUUID();
    disk.write("Data/rome.json", "{\"id\":\"rome\",\"leader\":\"Caesar\",\"guilds\":[{\"id\":\"rome\","
        + "\"leader\":\"Caesar\",\"members\":[\"Caesar\",\"Ghost\"]}]}");
    plugin.useMigrationHeirs(new net.tfminecraft.simplefactions.migration.CharacterMigration.Heirs() {
      @Override
      public Optional<UUID> account(String name) {
        return name.equals("Caesar") ? Optional.of(account) : Optional.empty();
      }

      @Override
      public Optional<net.tfminecraft.tlibs.character.CharacterRef> heir(UUID id) {
        return Optional.of(new net.tfminecraft.tlibs.character.CharacterRef(id, UUID.fromString(heir)));
      }
    });
    org.mockito.InOrder order = inOrder(logger, dependency("db", Database.class));
    plugin.onEnable();
    order.verify(logger).info(contains("1 stores migrated"));
    order.verify(dependency("db", Database.class)).loadFactions();
    verify(logger).warning(contains("1 quarantined faction records need staff"));
    assertTrue(Files.readString(disk.root.resolve("Data/rome.json")).contains(heir));
    assertTrue(plugin.isStarted());
  }

  @Test
  void lateDependencyEnableEventsRegisterVehicleAndChatWithoutAnotherIdentityBootstrap()
      throws Exception {
    plugin.onEnable();
    verify(plugins, never())
        .registerEvents(
            dependency("vehicleIntegrationListener", VehicleIntegrationListener.class), plugin);
    scoped(FactionManager.class).when(FactionManager::getMap).thenReturn(domain.map);
    when(plugins.isPluginEnabled("VehicleFramework")).thenReturn(true);
    when(plugins.isPluginEnabled("RPCharacters")).thenReturn(true);
    for (String name : List.of("VehicleFramework", "RPCharacters")) {
      Plugin enabled = mock(Plugin.class);
      when(enabled.getName()).thenReturn(name);
      for (Listener listener : new ArrayList<>(listeners)) {
        if (listener.getClass().getEnclosingClass() != SimpleFactions.class) continue;
        var method = listener.getClass().getMethod("onPluginEnable", PluginEnableEvent.class);
        method.setAccessible(true);
        method.invoke(listener, new PluginEnableEvent(enabled));
      }
    }
    verify(plugins)
        .registerEvents(
            dependency("vehicleIntegrationListener", VehicleIntegrationListener.class), plugin);
    verify(logger).info("[SimpleFactions] VehicleFramework vehicle integration enabled");
    domain.ui.runTasks();
    scoped(RpCharactersChatIntegration.class).verify(RpCharactersChatIntegration::register, times(2));
    scoped(LeaderCharacterListener.class).verify(() -> LeaderCharacterListener.refresh(null), times(1));
    verify(domain.map, never()).markLeaderNamesChanged();
  }

  @Test
  void olderVfBuildersWithoutOptionalApisStillAllowsThePluginToStart() throws Exception {
    PluginDescriptionFile description =
        new PluginDescriptionFile("SimpleFactions", "test", SimpleFactions.class.getName());
    try (var services = mockStatic(net.kyori.adventure.util.Services.class, CALLS_REAL_METHODS)) {
      when(Bukkit.getUnsafe()).thenReturn(mock(org.bukkit.UnsafeValues.class, RETURNS_DEEP_STUBS));
      services
          .when(() -> net.kyori.adventure.util.Services.service(PluginLoader.class))
          .thenReturn(Optional.of(mock(PluginLoader.class)));
      TestPluginLoader loader =
          new TestPluginLoader(description, domain.ui.server, logger, disk.root);
      loader.unavailable =
          Set.of(
              "net.tfminecraft.vfbuilders.api.ConstructionFreeze",
              "net.tfminecraft.vfbuilders.events.VehicleConstructionCancelEvent");
      Class<?> type = loader.loadClass(SimpleFactions.class.getName());
      JavaPlugin legacy = spy((JavaPlugin) type.getConstructor().newInstance());
      doReturn(disk.root.toFile()).when(legacy).getDataFolder();
      doReturn(new YamlConfiguration()).when(legacy).getConfig();
      doAnswer(
              call ->
                  commands.computeIfAbsent(call.getArgument(0), name -> mock(PluginCommand.class)))
          .when(legacy)
          .getCommand(anyString());
      doAnswer(
              call -> {
                plugin.saveResource(call.getArgument(0), false);
                return null;
              })
          .when(legacy)
          .saveResource(anyString(), eq(false));
      for (var entry : fields.entrySet()) {
        Field target = type.getDeclaredField(entry.getKey());
        target.setAccessible(true);
        target.set(legacy, entry.getValue());
      }
      when(plugins.isPluginEnabled("VFBuilders")).thenReturn(true);
      when(plugins.isPluginEnabled("VehicleFramework")).thenReturn(true);
      legacy.onEnable();
      verify(dependency("factionManager", FactionManager.class)).prepare();
      verify(plugins, never()).disablePlugin(legacy);
      verify(logger).warning(contains("VFBuilders is older than 2.1.0"));
      verify(logger).warning(contains("VFBuilders has no ConstructionFreeze API"));
      scoped(VfBuildersConstructionFreeze.class).verifyNoInteractions();
      legacy.onDisable();
    }
  }

  /** Loads unchanged plugin bytes through Paper's real JavaPlugin initialization contract. */
  private static final class TestPluginLoader extends ClassLoader
      implements ConfiguredPluginClassLoader {
    private final PluginDescriptionFile description;
    private final Server server;
    private final Logger logger;
    private final Path directory;
    private JavaPlugin plugin;
    private Set<String> unavailable = Set.of();

    TestPluginLoader(
        PluginDescriptionFile description, Server server, Logger logger, Path directory) {
      super(SimpleFactions.class.getClassLoader());
      this.description = description;
      this.server = server;
      this.logger = logger;
      this.directory = directory;
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
      if (unavailable.contains(name)) throw new ClassNotFoundException(name);
      if (!name.equals(SimpleFactions.class.getName())
          && !name.startsWith(SimpleFactions.class.getName() + "$"))
        return super.loadClass(name, resolve);
      Class<?> loaded = findLoadedClass(name);
      if (loaded == null) {
        try (var input = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
          if (input == null) throw new ClassNotFoundException(name);
          byte[] bytes = input.readAllBytes();
          loaded =
              defineClass(name, bytes, 0, bytes.length, SimpleFactions.class.getProtectionDomain());
        } catch (IOException error) {
          throw new ClassNotFoundException(name, error);
        }
      }
      if (resolve) resolveClass(loaded);
      return loaded;
    }

    @Override
    public PluginMeta getConfiguration() {
      return description;
    }

    @Override
    public Class<?> loadClass(String name, boolean resolve, boolean global, boolean libraries)
        throws ClassNotFoundException {
      return loadClass(name, resolve);
    }

    @Override
    public void init(JavaPlugin value) {
      plugin = value;
      value.init(
          server,
          description,
          directory.resolve("data").toFile(),
          directory.resolve("plugin.jar").toFile(),
          this,
          description,
          logger);
    }

    @Override
    public JavaPlugin getPlugin() {
      return plugin;
    }

    @Override
    public PluginClassLoaderGroup getGroup() {
      return null;
    }

    @Override
    public void close() {}
  }

  // Vehicle stage

  private final List<String> vehicleBackupsTaken = new ArrayList<>();

  private net.tfminecraft.simplefactions.vehicles.owners.FakeOwnerApi vehicleFramework(
      boolean enabled, boolean probed) throws Exception {
    var api = new net.tfminecraft.simplefactions.vehicles.owners.FakeOwnerApi();
    field(
        "vehicleApiProbe",
        (java.util.function.Supplier<net.tfminecraft.simplefactions.vehicles.owners.VehicleOwnerApi>)
            () -> probed ? api : null);
    field(
        "vehicleBackups",
        (java.util.function.Function<
                Path, net.tfminecraft.simplefactions.vehicles.owners.VehicleOwnerMigration.Backups>)
            database ->
                new net.tfminecraft.simplefactions.vehicles.owners.VehicleOwnerMigration.Backups() {
                  @Override
                  public void vacuumInto(Path destination) throws IOException {
                    vehicleBackupsTaken.add(database + " -> " + destination.getFileName());
                    Files.writeString(destination, "copy");
                  }

                  @Override
                  public boolean quickCheck(Path copy) {
                    return true;
                  }
                });
    field(
        "vehicleIdentity",
        mock(net.tfminecraft.simplefactions.vehicles.owners.VehicleOwnerMigration.Identity.class));
    Plugin vf = mock(Plugin.class);
    when(vf.getDataFolder()).thenReturn(disk.root.resolve("vf").toFile());
    when(plugins.getPlugin("VehicleFramework")).thenReturn(vf);
    when(plugins.isPluginEnabled("VehicleFramework")).thenReturn(enabled);
    return api;
  }

  private boolean listening(Class<?> type) {
    return listeners.stream().anyMatch(type::isInstance);
  }

  private org.bukkit.plugin.ServicesManager services() {
    return domain.ui.server.getServicesManager();
  }

  @Test
  void vehiclesStartRightAfterFactionsWhenVehicleFrameworkIsAlreadyEnabled() throws Exception {
    var api = vehicleFramework(true, true);
    UUID leader = UUID.randomUUID();
    Faction home = mock(Faction.class);
    when(home.getId()).thenReturn("home");
    when(home.getLeader()).thenReturn(leader.toString());
    scoped(FactionManager.class).when(() -> FactionManager.getByString("home")).thenReturn(home);
    FactionManager.factions.add(home);
    SimpleFactions.getVehicleRegistry()
        .register(
            new PlayerVehicleRecord(
                UUID.randomUUID(), "gun", "cannon", OwnershipMode.POOL, null, "home"));
    api.stored("gun", "cannon", "player_OldLeader");

    plugin.onEnable();

    assertTrue(plugin.isStarted());
    assertEquals("char_" + leader, api.owner("gun"));
    assertEquals(
        List.of(
            disk.root.resolve("vf/data/vehicles.db") + " -> vehicles-6a-premigration.db"),
        vehicleBackupsTaken);
    assertTrue(
        Files.readString(disk.root.resolve("vehicles/owner-migration.json"))
            .contains("\"completed\": true"));
    assertTrue(listening(net.tfminecraft.simplefactions.vehicles.owners.VehicleOwnershipGate.class));
    assertTrue(listeners.contains(dependency("vehicleSpawnListener", net.tfminecraft.simplefactions.vehicles.VehicleSpawnListener.class)));
    assertFalse(listening(net.tfminecraft.simplefactions.vehicles.owners.VehicleClaimsOff.class));
    var authority =
        services().load(net.tfminecraft.vehicleframework.api.VehicleOwnershipAuthority.class);
    assertTrue(authority.ready());
    // Simulate the newer VF callback while compiling against the pinned API.
    var deleted = authority.getClass().getMethod("ownerDeleted", String.class);
    deleted.setAccessible(true);
    var fees = dependency("vehicleFeeStore", VehicleFeeStore.class);
    String retired = UUID.randomUUID().toString();
    SimpleFactions.getVehicleRegistry().register(
        new PlayerVehicleRecord(leader, retired, "cart", OwnershipMode.PERSONAL, null));
    fees.setLastOwner(retired, leader.toString());
    plugin.getVehicleMaintenanceStore().markUnpaid(retired, 100L);
    deleted.invoke(authority, retired);
    assertTrue(SimpleFactions.getVehicleRegistry().getByVehicleUuid(retired).isEmpty());
    assertNull(fees.getLastOwner(retired));
    assertFalse(plugin.getVehicleMaintenanceStore().isUnpaid(retired));
    assertTrue(SimpleFactions.getVehicleRegistry().isFactionOwned("gun"));
    var originalRegistry = dependency("vehicleRegistryPersistence", VehicleRegistryPersistence.class);
    var originalMaintenance = dependency("vehicleMaintenancePersistence", VehicleMaintenancePersistence.class);
    var registryWrite = mock(VehicleRegistryPersistence.class);
    var maintenanceWrite = mock(VehicleMaintenancePersistence.class);
    field("vehicleRegistryPersistence", registryWrite);
    field("vehicleMaintenancePersistence", maintenanceWrite);
    try {
      for (boolean registryOk : new boolean[] {false, true}) {
        when(registryWrite.save()).thenReturn(registryOk);
        when(maintenanceWrite.saveChecked()).thenReturn(!registryOk);
        fees.setLastOwner(retired, leader.toString());
        var failure = assertThrows(java.lang.reflect.InvocationTargetException.class,
            () -> deleted.invoke(authority, retired));
        assertInstanceOf(IllegalStateException.class, failure.getCause());
        assertTrue(failure.getCause().getMessage().contains(retired));
        assertNull(fees.getLastOwner(retired));
      }
      verify(maintenanceWrite, org.mockito.Mockito.times(2)).saveChecked();
    } finally {
      field("vehicleRegistryPersistence", originalRegistry);
      field("vehicleMaintenancePersistence", originalMaintenance);
    }
    var groups = services().load(net.tfminecraft.vehicleframework.api.VehicleAccessGroups.class);
    assertTrue(groups.ready());
    assertTrue(groups.alwaysOpen(UUID.randomUUID(), "char_" + leader).isEmpty());
    assertEquals(
        1,
        services()
            .getRegistrations(net.tfminecraft.vehicleframework.api.VehicleQuarantineSource.class)
            .size());
    // Estates: guild answers once factions start, vehicles once the vehicle stage has loaded.
    assertNotNull(services().load(net.tfminecraft.tlibs.character.estate.EstateFallback.class));
    assertEquals("simplefactions-vehicles",
        services().load(net.tfminecraft.tlibs.character.estate.EstateParticipant.class).id());
    assertTrue(net.tfminecraft.simplefactions.vehicles.owners.LeaderStamps.enabled());
    verify(logger).info(contains("Vehicle owner migration: 1 migrated, 0 unchanged, 0 quarantined, 0 gone"));
    verify(logger, never()).info(contains("Vehicle ownership waits for VehicleFramework"));

    // The daily reconcile replaces the staff findings, and a failure there is only logged.
    var quarantine = net.tfminecraft.simplefactions.vehicles.owners.VehicleQuarantine.current();
    api.stored("stray", "cart", "char_" + leader);
    var characters = net.tfminecraft.simplefactions.guild.TestCharacters.install();
    UUID account = UUID.randomUUID();
    UUID kira =
        net.tfminecraft.simplefactions.identity.Members.characterId(
            characters.character(account, "Kira"));
    api.stored("kiras", "cart", "char_" + kira);
    plugin.reconcileVehicleUpkeep();
    PlayerVehicleRecord created =
        SimpleFactions.getVehicleRegistry().getByVehicleUuid("kiras").orElseThrow();
    assertEquals(kira, created.getPlayerUuid());
    assertEquals(account, created.getAccountUuid());
    assertEquals(
        "reconcile: owner is a faction leader but the vehicle has no registry row",
        quarantine.findings().getFirst().reason());
    api.failure = new IllegalStateException("SQLite closed");
    plugin.reconcileVehicleUpkeep();
    verify(logger).log(eq(java.util.logging.Level.WARNING), contains("Daily vehicle upkeep reconcile"), any(IllegalStateException.class));
    assertEquals(1, quarantine.findings().size());

    // VehicleFramework enabling again later changes nothing.
    int registered = listeners.size();
    enableEvent("VehicleFramework");
    assertEquals(registered, listeners.size());

    plugin.failFinancialState(new IOException("money"));
    assertNull(
        services().load(net.tfminecraft.vehicleframework.api.VehicleOwnershipAuthority.class));
    assertFalse(authority.ready());
    assertFalse(net.tfminecraft.simplefactions.vehicles.owners.LeaderStamps.enabled());
    assertNull(services().load(net.tfminecraft.tlibs.character.estate.EstateFallback.class));
    assertNull(services().load(net.tfminecraft.tlibs.character.estate.EstateParticipant.class));
  }

  @Test
  void vehiclesStartWhenVehicleFrameworkEnablesAfterFactions() throws Exception {
    vehicleFramework(false, true);
    plugin.onEnable();
    assertTrue(plugin.isStarted());
    assertFalse(listening(net.tfminecraft.simplefactions.vehicles.owners.VehicleOwnershipGate.class));
    verify(logger).info(contains("Vehicle ownership waits for VehicleFramework"));

    enableEvent("Unrelated");
    assertFalse(listening(net.tfminecraft.simplefactions.vehicles.owners.VehicleOwnershipGate.class));
    when(plugins.isPluginEnabled("VehicleFramework")).thenReturn(true);
    enableEvent("VehicleFramework");
    enableEvent("VehicleFramework");

    assertEquals(
        1,
        listeners.stream()
            .filter(net.tfminecraft.simplefactions.vehicles.owners.VehicleOwnershipGate.class::isInstance)
            .count());
    assertNotNull(
        services().load(net.tfminecraft.vehicleframework.api.VehicleOwnershipAuthority.class));
  }

  @Test
  void vehicleFrameworkEnablingInsideTheEnableWindowWaitsForFactionsToStart() throws Exception {
    vehicleFramework(true, true);
    identityReady(false);
    plugin.onEnable();
    enableEvent("VehicleFramework");
    assertFalse(listening(net.tfminecraft.simplefactions.vehicles.owners.VehicleOwnershipGate.class));

    identityReady(true);
    domain.ui.repeatingTasks.getFirst().run();

    assertTrue(plugin.isStarted());
    assertTrue(listening(net.tfminecraft.simplefactions.vehicles.owners.VehicleOwnershipGate.class));
  }

  @Test
  void anOlderOrNamesModeVehicleFrameworkRunsVehiclesWithClaimsAndStampsOff() throws Exception {
    vehicleFramework(true, false);
    plugin.onEnable();

    assertTrue(plugin.isStarted());
    assertTrue(listening(net.tfminecraft.simplefactions.vehicles.owners.VehicleClaimsOff.class));
    assertFalse(listening(net.tfminecraft.simplefactions.vehicles.owners.VehicleOwnershipGate.class));
    assertFalse(listeners.contains(dependency("vehicleSpawnListener", net.tfminecraft.simplefactions.vehicles.VehicleSpawnListener.class)));
    assertNull(
        services().load(net.tfminecraft.vehicleframework.api.VehicleOwnershipAuthority.class));
    assertNull(
        services().load(net.tfminecraft.vehicleframework.api.VehicleQuarantineSource.class));
    verify(logger).severe(contains("vehicle claims and leader stamps are off"));
    scoped(net.tfminecraft.simplefactions.vehicles.registry.VehiclePayerMigration.class)
        .verify(
            () ->
                net.tfminecraft.simplefactions.vehicles.registry.VehiclePayerMigration.startup(
                    any(), any()));
    assertFalse(Files.exists(disk.root.resolve("vehicles/owner-migration.json")));
  }

  @Test
  void namesModeStillListsHeldBackVehiclesForStaff() throws Exception {
    var api = vehicleFramework(true, true);
    api.characters = false;
    plugin.onEnable();
    assertTrue(listening(net.tfminecraft.simplefactions.vehicles.owners.VehicleClaimsOff.class));
    assertNotNull(
        services().load(net.tfminecraft.vehicleframework.api.VehicleQuarantineSource.class));
    assertNull(
        services().load(net.tfminecraft.vehicleframework.api.VehicleOwnershipAuthority.class));
  }

  @Test
  void aFailedPayerOrOwnerMigrationFailsTheFinancialStateBeforeAnyListener() throws Exception {
    var api = vehicleFramework(true, true);
    SimpleFactions.getVehicleRegistry()
        .register(
            new PlayerVehicleRecord(
                UUID.randomUUID(), "gun", "cannon", OwnershipMode.POOL, null, "home"));
    api.stored("gun", "cannon", "player_OldLeader");
    api.forced = net.tfminecraft.simplefactions.vehicles.owners.VehicleOwnerApi.Result.SAVE_FAILED;

    plugin.onEnable();

    assertFalse(plugin.isStarted());
    verify(plugins).disablePlugin(plugin);
    assertFalse(listening(net.tfminecraft.simplefactions.vehicles.owners.VehicleOwnershipGate.class));
    assertFalse(listening(VehicleIntegrationListener.class));
    assertNull(
        services().load(net.tfminecraft.vehicleframework.api.VehicleOwnershipAuthority.class));
  }

  @Test
  void aFailedPayerMigrationFailsTheFinancialState() throws Exception {
    vehicleFramework(true, true);
    scoped(net.tfminecraft.simplefactions.vehicles.registry.VehiclePayerMigration.class)
        .when(
            () ->
                net.tfminecraft.simplefactions.vehicles.registry.VehiclePayerMigration.startup(
                    any(), any()))
        .thenThrow(new IOException("payer plan unreadable"));

    plugin.onEnable();

    assertFalse(plugin.isStarted());
    verify(plugins).disablePlugin(plugin);
    assertFalse(listening(VehicleIntegrationListener.class));
  }

  @Test
  void aFailedReconcileStopsBeforeTheListenersAndTheAuthority() throws Exception {
    var api = vehicleFramework(true, true);
    disk.write("vehicles/owner-migration.json", "{\"entries\":[],\"quarantine\":[],\"completed\":true}");
    api.failure = new IllegalStateException("SQLite closed");

    plugin.onEnable();

    assertTrue(plugin.isStarted(), "Factions keep running");
    verify(logger)
        .log(
            eq(java.util.logging.Level.SEVERE),
            contains("Vehicle reconcile failed"),
            any(IllegalStateException.class));
    assertFalse(listening(VehicleIntegrationListener.class));
    assertNull(
        services().load(net.tfminecraft.vehicleframework.api.VehicleOwnershipAuthority.class));
    assertNotNull(
        services().load(net.tfminecraft.vehicleframework.api.VehicleQuarantineSource.class),
        "Staff can still list held-back vehicles");
    assertTrue(vehicleBackupsTaken.isEmpty(), "A completed plan never backs up again");
  }

  @Test
  void accountsAreCachedOnOlderPersonalRowsAtTheVehicleStage() throws Exception {
    vehicleFramework(true, true);
    UUID account = UUID.randomUUID();
    disk.write(
        "identity/vehicle-payers.json",
        "{\"rows\":[{\"vehicle\":\"cart\",\"type\":\"cart\",\"originalOwner\":\"player_Old\",\"account\":\""
            + account
            + "\"}],\"completed\":true}");
    SimpleFactions.getVehicleRegistry()
        .register(new PlayerVehicleRecord(null, "cart", "cart", OwnershipMode.PERSONAL, null));
    var characters = net.tfminecraft.simplefactions.guild.TestCharacters.install();
    UUID kiraAccount = UUID.randomUUID();
    UUID kira =
        net.tfminecraft.simplefactions.identity.Members.characterId(
            characters.character(kiraAccount, "Kira"));
    SimpleFactions.getVehicleRegistry()
        .register(new PlayerVehicleRecord(kira, "wagon", "cart", OwnershipMode.PERSONAL, null));
    scoped(net.tfminecraft.simplefactions.vehicles.registry.VehiclePayerMigration.class)
        .when(
            () ->
                net.tfminecraft.simplefactions.vehicles.registry.VehiclePayerMigration.accounts(
                    any()))
        .thenCallRealMethod();

    plugin.onEnable();

    assertEquals(
        account,
        SimpleFactions.getVehicleRegistry().getByVehicleUuid("cart").orElseThrow().getAccountUuid());
    assertEquals(
        kiraAccount,
        SimpleFactions.getVehicleRegistry().getByVehicleUuid("wagon").orElseThrow().getAccountUuid());
    verify(logger).info(contains("Cached the account on 2 personal vehicle rows"));
  }

  @Test
  void disablingForgetsTheVehicleFrameworkLink() throws Exception {
    vehicleFramework(true, true);
    plugin.onEnable();
    assertNotNull(net.tfminecraft.simplefactions.vehicles.owners.VehicleOwnerWrites.api());
    plugin.onDisable();
    assertNull(net.tfminecraft.simplefactions.vehicles.owners.VehicleOwnerWrites.api());
    assertNull(net.tfminecraft.simplefactions.vehicles.owners.VehicleQuarantine.current());
    assertFalse(net.tfminecraft.simplefactions.vehicles.owners.LeaderStamps.enabled());
  }

  @Test
  void onlyCurrentFactionLeadersCountAsLeaders() {
    UUID leader = UUID.randomUUID();
    Faction faction = mock(Faction.class);
    when(faction.getLeader()).thenReturn(leader.toString());
    List<Faction> previous = FactionManager.factions;
    try {
      FactionManager.factions = new ArrayList<>(List.of(faction));
      assertTrue(SimpleFactions.leadsAFaction(leader));
      assertFalse(SimpleFactions.leadsAFaction(UUID.randomUUID()));
    } finally {
      FactionManager.factions = previous;
    }
  }
}
