package net.tfminecraft.simplefactions.managers;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.messages.Texts;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;
import net.tfminecraft.simplefactions.vehicles.maintenance.VehicleMaintenanceMessages;
import net.tfminecraft.tlibs.character.CharacterInfo;
import net.tfminecraft.tlibs.character.CharacterRef;
import net.tfminecraft.tlibs.character.CharacterStatus;
import java.util.HashMap;
import java.util.List;
import java.util.stream.Stream;
import net.tfminecraft.denareconomy.DenarEconomy;
import net.tfminecraft.denareconomy.data.Account;
import net.tfminecraft.denareconomy.data.PlayerData;
import net.tfminecraft.denareconomy.managers.MoneyManager;
import net.tfminecraft.denareconomy.managers.PlayerManager;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.army.ExpandResult;
import net.tfminecraft.simplefactions.army.Military;
import net.tfminecraft.simplefactions.army.Regiment;
import net.tfminecraft.simplefactions.database.Database;
import net.tfminecraft.simplefactions.diplomacy.Relation;
import net.tfminecraft.simplefactions.diplomacy.RelationType;
import net.tfminecraft.simplefactions.enums.Rules;
import net.tfminecraft.simplefactions.enums.Stance;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.espionage.EspionageCommands;
import net.tfminecraft.simplefactions.events.FactionCreateEvent;
import net.tfminecraft.simplefactions.events.FactionDeleteEvent;
import net.tfminecraft.simplefactions.government.Government;
import net.tfminecraft.simplefactions.government.election.Election;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.income.GuildBankGrant;
import net.tfminecraft.simplefactions.guild.loans.Loan;
import net.tfminecraft.simplefactions.guild.network.TradeGraphCommand;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.installation.InstallationConstruction;
import net.tfminecraft.simplefactions.installation.InstallationKind;
import net.tfminecraft.simplefactions.installation.handler.ConstructResult;
import net.tfminecraft.simplefactions.installation.handler.InstallationHandler;
import net.tfminecraft.simplefactions.laws.Law;
import net.tfminecraft.simplefactions.laws.LawGroup;
import net.tfminecraft.simplefactions.loaders.LawLoader;
import net.tfminecraft.simplefactions.loaders.RelationLoader;
import net.tfminecraft.simplefactions.loaders.TitleLoader;
import net.tfminecraft.simplefactions.managers.holder.ConfirmHolder;
import net.tfminecraft.simplefactions.managers.inventory.InstallationView;
import net.tfminecraft.simplefactions.map.AdminLandService;
import net.tfminecraft.simplefactions.map.CedeService;
import net.tfminecraft.simplefactions.map.MapSystem;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.objects.Bank;
import net.tfminecraft.simplefactions.objects.BankPlacementValidator;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.Modifier;
import net.tfminecraft.simplefactions.objects.handler.GuildHandler;
import net.tfminecraft.simplefactions.objects.handler.LawHandler;
import net.tfminecraft.simplefactions.rest.RestServer;
import net.tfminecraft.simplefactions.settlement.handler.CapitalResult;
import net.tfminecraft.simplefactions.settlement.handler.SettlementHandler;
import net.tfminecraft.simplefactions.testsupport.GuiTestFixture;
import net.tfminecraft.simplefactions.tiers.Title;
import net.tfminecraft.simplefactions.tiers.admin.TitleAdminCommand;
import net.tfminecraft.simplefactions.utils.DisplayNameGate;
import net.tfminecraft.simplefactions.utils.DisplayNameGate.NameOperation;
import net.tfminecraft.simplefactions.utils.Permissions;
import net.tfminecraft.simplefactions.utils.RandomRGB;
import net.tfminecraft.simplefactions.vehicles.VehicleFactionCommands;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages;
import net.tfminecraft.simplefactions.vehicles.maintenance.VehicleMaintenancePayService.PaymentSource;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

@SuppressWarnings("deprecation")
@ExtendWith(Said.class)
class CommandManagerCoverageTest {
  private GuiTestFixture gui;
  private MockedStatic<FactionManager> factions;
  private CommandManager commands;
  private InventoryManager registered;
  private Player player;
  private Faction faction;
  private InstallationHandler installations;
  private boolean previousProvinces;
  private List<Faction> previousFactions;
  private List<Bank> previousBanks;
  private Government government;
  private Guild guild;
  private GuildHandler guilds;
  private MapSystem map;

  @BeforeEach
  void setUp() {
    previousProvinces = Cache.provincesEnabled;
    previousFactions = FactionManager.factions;
    previousBanks = BankManager.banks;
    FactionManager.factions = new ArrayList<>();
    BankManager.banks = new ArrayList<>();
    Cache.provincesEnabled = true;
    gui = new GuiTestFixture();
    player = gui.player("Leader");
    faction = mock(Faction.class);
    installations = mock(InstallationHandler.class);
    when(faction.getId()).thenReturn("realm");
    when(faction.getLeader()).thenReturn("Leader");
    when(faction.getName()).thenReturn("Realm");
    when(faction.getMembers()).thenReturn(new ArrayList<>(List.of("Leader", "Alice")));
    government = mock(Government.class);
    when(faction.getGovernment()).thenReturn(government);
    when(faction.getEspionage()).thenReturn(mock(net.tfminecraft.simplefactions.espionage.EspionageState.class));
    guild = mock(Guild.class, RETURNS_DEEP_STUBS);
    when(guild.getId()).thenReturn("merchants");
    when(guild.getIncarnationId()).thenReturn(java.util.UUID.randomUUID());
    when(guild.getName()).thenReturn("Merchants");
    when(guild.getLeader()).thenReturn("Leader");
    when(guild.getFaction()).thenReturn(faction);
    when(guild.getMembers()).thenReturn(new ArrayList<>(List.of("Leader", "Alice")));
    when(guild.isLeader(player)).thenReturn(true);
    when(guild.getBank()).thenReturn(null);
    when(faction.getOrCreateMainGuild()).thenReturn(guild);
    guilds = mock(GuildHandler.class);
    when(faction.getGuildHandler()).thenReturn(guilds);
    map = mock(MapSystem.class);
    when(faction.getInstallationHandler()).thenReturn(installations);
    when(installations.getById("fort")).thenReturn(mock(Installation.class));
    when(installations.deconstruct("fort")).thenReturn(ConstructResult.ok(Reply.finished("Removed fort")));
    when(installations.upgrade("fort")).thenReturn(ConstructResult.ok(Reply.finished("Upgrade queued")));
    registered = new InventoryManager();
    registered.installationView = mock(InstallationView.class);
    factions = mockStatic(FactionManager.class);
    factions.when(() -> FactionManager.getByLeader("Leader")).thenReturn(faction);
    // SimpleFactions.onEnable publishes the InventoryManager registered as its event listener here.
    factions.when(FactionManager::getInv).thenReturn(registered);
    factions.when(FactionManager::getMap).thenReturn(map);
    factions.when(() -> FactionManager.getByString("realm")).thenReturn(faction);
    factions.when(() -> FactionManager.getGuildByString("merchants")).thenReturn(guild);
    commands = new CommandManager();
  }

  @AfterEach
  void close() {
    try {
      if (factions != null) factions.close();
    } finally {
      try {
        if (gui != null) gui.close();
      } finally {
        Cache.provincesEnabled = previousProvinces;
        FactionManager.factions = previousFactions;
        BankManager.banks = previousBanks;
      }
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"deconstruct", "upgrade"})
  void installationCommandConfirmationIsHandledByTheRegisteredListener(String action) {
    assertTrue(run("faction", action, "fort"));
    assertInstanceOf(ConfirmHolder.class, player.getOpenInventory().getTopInventory().getHolder());
    registered.clickButton(gui.click(player, 11));
    if (action.equals("deconstruct")) verify(installations).deconstruct("fort");
    else verify(installations).upgrade("fort");
    verify(registered.installationView).installationsView(null, player, faction, true);
  }

  @ParameterizedTest
  @CsvSource({
    "addprestigemodifier,bad",
    "addprestigemodifier,NaN",
    "addprestigemodifier,Infinity",
    "addprestigemodifier,-Infinity",
    "setpower,bad",
    "setpower,NaN",
    "setpower,Infinity",
    "setpower,-Infinity"
  })
  void administrativeNumericInputCannotCrashOrStoreNonFiniteValues(String action, String amount) {
    when(player.hasPermission(Permissions.Permission_Admin)).thenReturn(true);
    factions.when(() -> FactionManager.getByString("realm")).thenReturn(faction);
    Government government = mock(Government.class);
    when(faction.getGovernment()).thenReturn(government);
    if (action.equals("setpower")) run("faction", action, "realm", amount);
    else run("faction", action, "realm", "festival", amount);
    verify(faction, never()).addPersistentPrestigeModifier(any());
    verify(government, never()).setPower(anyDouble());
    Said.part(player, "number");
  }

  @ParameterizedTest
  @ValueSource(strings = {"faction", "guild"})
  void missingSubcommandHasUsageAndConsoleCannotRunPlayerCommands(String name) {
    assertTrue(run(name));
    Said.part(player, "command format");
    CommandSender console = mock(CommandSender.class);
    assertFalse(run(console, name, "create", "Realm"));
    verifyNoInteractions(console);
  }

  @Test
  void unknownCommandExplainsTheFormat() {
    assertFalse(run("unrelated", "unknown"));
    Said.part(player, "command format");
  }

  static Stream<String> administrativeCommands() {
    return Stream.of(
        "addprestigemodifier realm type 1",
        "forcedelete realm",
        "forceupgrade realm fort",
        "forceconstruct realm fort Citadel",
        "forceregiment realm give guards 1",
        "forceleader realm Alice",
        "forcejoin realm Bob",
        "forcewithdraw realm 1",
        "refresh",
        "delbank realm",
        "startelection realm",
        "endelection realm",
        "getglobalwealth",
        "queueallnations",
        "fullregen i_love_tfmc",
        "reloadtitles",
        "reloadconfigs",
        "destroytitle crown",
        "granttitle realm crown",
        "transfersubject realm other",
        "setrelation realm other alliance",
        "settreaty realm other trade",
        "setpower realm 1",
        "setlaw realm levy low",
        "setstance merchants support",
        "usurp realm other",
        "provincecap");
  }

  @ParameterizedTest
  @MethodSource("administrativeCommands")
  void staffCommandsRefusePlayersWithoutPermission(String command) {
    assertTrue(run("faction", command.split(" ")));
    Said.part(player, "do not have access");
    verify(faction, never()).setLeader(anyString());
    verify(government, never()).setPower(anyDouble());
    verifyNoInteractions(map);
  }

  @ParameterizedTest
  @ValueSource(strings = {"dummyLeader", "dummify"})
  void guildStaffCommandsRequirePermissionAndAnExistingMembership(String action) {
    assertTrue(run("guild", action));
    Said.part(player, "do not have access");
    admin();
    assertTrue(run("guild", action));
    Said.refused(player, "You are not in a guild");
    guildLeader();
    assertTrue(run("guild", action));
    if (action.equals("dummify")) verify(guild).dummify(player);
    else verify(guild).dummyLeader(player);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "forceupgrade realm fort",
        "forceconstruct realm fort Citadel",
        "queueallnations",
        "fullregen i_love_tfmc",
        "reloadtitles",
        "destroytitle crown",
        "granttitle realm crown",
        "usurp realm other",
        "provincecap",
        "claim",
        "unclaim",
        "cede",
        "construct fort Citadel",
        "deconstruct fort",
        "upgrade fort",
        "setcapital"
      })
  void provinceCommandsRefuseDisabledProvinceIntegration(String command) {
    admin();
    Cache.provincesEnabled = false;
    assertTrue(run("faction", command.split(" ")));
    Said.part(player, "disabled");
    verifyNoInteractions(map);
  }

  @ParameterizedTest
  @ValueSource(strings = {"forceleader realm Alice", "forcejoin realm Bob"})
  void staffCannotTakeOnARealmWhoseClosureHasBegun(String command) {
    admin();
    Guild main = mock(Guild.class);
    when(guilds.getGuild("realm")).thenReturn(main);
    when(main.getClosingSince()).thenReturn(5L);
    assertTrue(run("faction", command.split(" ")));
    Said.told(player, net.tfminecraft.simplefactions.guild.HeldRealms.CLOSING);
    verify(faction, never()).setLeader(anyString());
    verify(faction, never()).addMember(anyString());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "forceupgrade missing fort",
        "forceconstruct missing fort Citadel",
        "forceregiment missing give guards",
        "forceleader missing Alice",
        "forcejoin missing Alice",
        "forcewithdraw missing 1",
        "forcedelete missing",
        "delbank missing",
        "startelection missing",
        "endelection missing",
        "addprestigemodifier missing type 1"
      })
  void administrativeActionsReportMissingFaction(String command) {
    admin();
    assertTrue(run("faction", command.split(" ")));
    Said.refused(player, "No faction by the id missing");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "forceupgrade",
        "forceupgrade realm",
        "forceconstruct",
        "forceconstruct realm",
        "forceregiment",
        "forceregiment realm give",
        "forceregiment realm dance guards"
      })
  void incompleteStaffConstructionAndRegimentCommandsDescribeUsage(String command) {
    admin();
    assertTrue(run("faction", command.split(" ")));
    Said.part(player, "Usage:");
    verify(installations, never()).upgradeInstant(anyString());
  }

  @ParameterizedTest
  @ValueSource(strings = {"construct", "forceconstruct"})
  void constructionChecksKindNameLocationAndPreservesANameWithSpaces(String action) {
    admin();
    boolean forced = action.startsWith("force");
    assertTrue(
        run(
            "faction",
            forced ? new String[] {action, "realm", "unknown"} : new String[] {action, "unknown"}));
    Said.part(player, "Unknown installation type");
    assertTrue(
        run(
            "faction",
            forced ? new String[] {action, "realm", "fort"} : new String[] {action, "fort"}));
    Said.part(player, "Name required");
    String[] valid =
        forced
            ? new String[] {action, "realm", "fort", "North", "Gate"}
            : new String[] {action, "fort", "North", "Gate"};
    try (MockedStatic<RestServer> rest = mockStatic(RestServer.class)) {
      rest.when(() -> RestServer.getProvince(player)).thenReturn(-2);
      assertTrue(run("faction", valid));
      Said.part(player, "Could not resolve your province.");
      rest.when(() -> RestServer.getProvince(player)).thenReturn(0);
      assertTrue(run("faction", valid));
      Said.refused(player, "This location has no province.");
      rest.when(() -> RestServer.getProvince(player)).thenReturn(7);
      ConstructResult result = ConstructResult.ok(Reply.finished("Construction complete"));
      when(installations.constructInstant(
              eq(InstallationKind.FORT), eq("North Gate"), eq(7), anyInt(), anyInt()))
          .thenReturn(result);
      when(installations.construct(
              eq(InstallationKind.FORT), eq("North Gate"), eq(7), anyInt(), anyInt()))
          .thenReturn(result);
      assertTrue(run("faction", valid));
      if (forced)
        verify(installations)
            .constructInstant(
                InstallationKind.FORT,
                "North Gate",
                7,
                player.getLocation().getBlockX(),
                player.getLocation().getBlockZ());
      else
        verify(installations)
            .construct(
                InstallationKind.FORT,
                "North Gate",
                7,
                player.getLocation().getBlockX(),
                player.getLocation().getBlockZ());
      Said.told(player, "Construction complete");
      verify(player).playSound(player, Sound.BLOCK_ANVIL_USE, 1f, 1f);
    }
  }

  @Test
  void forcedUpgradeReturnsTheDomainFailureWithoutClaimingSuccess() {
    admin();
    when(installations.upgradeInstant("fort")).thenReturn(ConstructResult.fail(Reply.finished("Maximum level")));
    assertTrue(run("faction", "forceupgrade", "realm", "fort"));
    verify(installations).upgradeInstant("fort");
    Said.told(player, "Maximum level");
  }

  @ParameterizedTest
  @CsvSource({"give,1,1,Added", "give,3,3,Added", "take,2,-2,Removed"})
  void regimentAdjustmentsUseSignedAmountsAndHumanReadableNames(
      String action, int amount, int delta, String verb) {
    admin();
    Military military = mock(Military.class);
    when(faction.getMilitary()).thenReturn(military);
    when(military.adminAdjustSlots("guards", delta)).thenReturn(ExpandResult.ok());
    Regiment regiment = mock(Regiment.class);
    when(regiment.getName()).thenReturn("Royal Guards");
    when(military.getRegiment("guards")).thenReturn(regiment);
    assertTrue(
        run("faction", "forceregiment", "realm", action, "guards", Integer.toString(amount)));
    verify(military).adminAdjustSlots("guards", delta);
    Said.told(player, verb + " " + amount + " " + (amount == 1 ? "slot" : "slots")
        + (action.equals("give") ? " to " : " from ") + "Royal Guards");
  }

  @ParameterizedTest
  @ValueSource(strings = {"bad", "0", "-1", "1.5", "2147483648"})
  void regimentAmountsMustBePositiveIntegers(String amount) {
    admin();
    assertTrue(run("faction", "forceregiment", "realm", "give", "guards", amount));
    Said.part(player, "positive whole number");
    verify(faction, never()).getMilitary();
  }

  @Test
  void regimentDefaultIsOneAndDomainDenialsArePreserved() {
    admin();
    Military military = mock(Military.class);
    when(faction.getMilitary()).thenReturn(military);
    when(military.adminAdjustSlots("guards", 1))
        .thenReturn(ExpandResult.deny(Reply.of("regiment.levy")));
    assertTrue(run("faction", "forceregiment", "realm", "give", "guards"));
    Said.refused(player, "Levies cannot be adjusted by admins.");
    when(military.adminAdjustSlots("guards", 1)).thenReturn(ExpandResult.ok());
    assertTrue(run("faction", "forceregiment", "realm", "give", "guards"));
    Said.told(player, "Added 1 slot to guards");
  }

  @Test
  void finitePrestigeAndPowerValuesUpdateTheRequestedDomainObjects() {
    admin();
    assertTrue(run("faction", "addprestigemodifier", "realm", "festival", "2.5"));
    ArgumentCaptor<Modifier> modifier = ArgumentCaptor.forClass(Modifier.class);
    verify(faction).addPersistentPrestigeModifier(modifier.capture());
    assertEquals("festival", modifier.getValue().getType());
    assertEquals(2.5, modifier.getValue().getAmount());
    assertTrue(modifier.getValue().isPersistent());
    verify(faction).updatePrestige();
    assertTrue(run("faction", "setpower", "realm", "4.25"));
    verify(government).setPower(4.25);
  }

  @ParameterizedTest
  @ValueSource(strings = {"accept", "decline"})
  void pendingRequestsAreRequiredBeforeTheyCanBeResolved(String action) {
    try (MockedStatic<RequestManager> requests = mockStatic(RequestManager.class)) {
      assertTrue(run("faction", action));
      Said.part(player, "no requests");
      requests.when(() -> RequestManager.hasRequest(player)).thenReturn(true);
      assertTrue(run("faction", action));
      if (action.equals("accept")) requests.verify(() -> RequestManager.accept(player));
      else requests.verify(() -> RequestManager.decline(player));
    }
  }

  @Test
  void missingFactionJoinReportsTheMissingIdWithoutConsumingAnInvite() {
    assertTrue(run("faction", "join", "missing"));
    Said.part(player, "No faction");
    verify(faction, never()).consumeInvite(anyString());
  }

  @ParameterizedTest
  @ValueSource(strings = {"setrulertitle", "setrulingsystem", "setculture", "setreligion"})
  void leaderIdentityCommandsConvertUnderscoresAndRefuseOutsiders(String action) {
    assertTrue(run("faction", action, "High_King"));
    switch (action) {
      case "setrulertitle" -> verify(faction).setRulerTitle("High King");
      case "setrulingsystem" -> verify(faction).setGovernment("High King");
      case "setculture" -> verify(faction).setCulture("High King");
      case "setreligion" -> verify(faction).setReligion("High King");
    }
    factions.when(() -> FactionManager.getByLeader("Leader")).thenReturn(null);
    assertTrue(run("faction", action, "Other"));
    Said.part(player, "must be the leader");
  }

  @ParameterizedTest
  @ValueSource(strings = {"culture", "religion"})
  void oldTabHintsCannotBeSavedAsFactionIdentity(String field) {
    assertTrue(run("faction", "set" + field, "<" + field.toUpperCase() + ">"));
    verify(faction, never()).setCulture(anyString());
    verify(faction, never()).setReligion(anyString());
    Said.part(player, "name instead");
  }

  private void admin() {
    when(player.hasPermission(Permissions.Permission_Admin)).thenReturn(true);
  }

  @ParameterizedTest
  @ValueSource(strings = {"NaN", "Infinity", "-Infinity", "0.005"})
  void forcedWithdrawalRejectsInvalidMonetaryAmounts(String amount) {
    admin();
    Bank bank = mock(Bank.class);
    when(faction.getBank()).thenReturn(bank);
    when(bank.getWealth()).thenReturn(100.0);
    try (MockedStatic<DenarEconomy> economy = mockStatic(DenarEconomy.class)) {
      var money = mock(MoneyManager.class);
      economy.when(DenarEconomy::getMoneyManager).thenReturn(money);
      when(money.amountToItems(anyDouble())).thenReturn(List.of());
      run("faction", "forcewithdraw", "realm", amount);
      verify(bank, never()).withdraw(anyDouble());
      verify(money, never()).amountToItems(anyDouble());
      Said.refused(player, "Enter a positive amount in whole cents, such as 10 or 2.50");
    }
  }

  @Test
  void forcedWithdrawalReportsAMissingBank() {
    admin();
    assertTrue(run("faction", "forcewithdraw", "realm", "10"));
    Said.part(player, "bank");
  }

  @Test
  void forcedWithdrawalDropsPhysicalCoinsThatCannotFitInTheInventoryExactlyOnce() {
    admin();
    Bank bank = mock(Bank.class);
    when(faction.getBank()).thenReturn(bank);
    when(bank.getWealth()).thenReturn(100.0);
    var coin = new ItemStack(Material.GOLD_NUGGET, 10);
    when(player.getWorld()).thenReturn(gui.world);
    when(gui.world.getUID()).thenReturn(java.util.UUID.randomUUID());
    net.tfminecraft.simplefactions.testsupport.TestTreasuries.set(net.tfminecraft.denareconomy.api.Denars.guild(guild.getIncarnationId()), 10000);
    for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
      player.getInventory().setItem(slot, new ItemStack(Material.STONE, 64));
    }
    try (MockedStatic<DenarEconomy> economy = mockStatic(DenarEconomy.class, CALLS_REAL_METHODS)) {
      var money = mock(MoneyManager.class);
      economy.when(DenarEconomy::getMoneyManager).thenReturn(money);
      when(money.amountToItems(10.0)).thenReturn(List.of(coin));
      assertTrue(run("faction", "forcewithdraw", "realm", "10"));
      assertEquals(9000, net.tfminecraft.denareconomy.api.Denars.balance(net.tfminecraft.denareconomy.api.Denars.guild(guild.getIncarnationId())));
      verify(player.getInventory()).addItem(any(ItemStack.class));
      ArgumentCaptor<ItemStack> dropped = ArgumentCaptor.forClass(ItemStack.class);
      verify(gui.world).dropItemNaturally(eq(player.getLocation()), dropped.capture());
      assertEquals(Material.GOLD_NUGGET, dropped.getValue().getType());
      assertEquals(10, dropped.getValue().getAmount());
      for (ItemStack held : player.getInventory().getContents()) {
        assertEquals(Material.STONE, held.getType());
        assertEquals(64, held.getAmount());
      }
    }
  }

  @ParameterizedTest
  @CsvSource({"faction,deposit", "faction,withdraw", "guild,deposit", "guild,withdraw"})
  void bankTransfersValidateMembershipLocationAmountAndFunds(String name, String action) {
    boolean deposit = action.equals("deposit");
    factions.when(() -> FactionManager.getByLeader("Leader")).thenReturn(null);
    assertTrue(run(name, action, "10"));
    Said.part(player, "need to be");
    member();
    factions.when(() -> FactionManager.getByLeader("Leader")).thenReturn(faction);
    guildLeader();
    assertFalse(run(name, action, "10"));
    Said.part(player, "not established a bank");
    Bank bank = mock(Bank.class);
    when(faction.getBank()).thenReturn(bank);
    when(guild.getBank()).thenReturn(bank);
    Chunk here = mock(Chunk.class);
    Location location = mock(Location.class);
    when(location.getChunk()).thenReturn(here);
    when(player.getLocation()).thenReturn(location);
    assertFalse(run(name, action, "10"));
    Said.part(player, "must be at your");
    when(bank.getChunk()).thenReturn(here);
    assertFalse(run(name, action, "bad"));
    Said.part(player, "whole cents");
    try (var treasury = mockStatic(net.tfminecraft.simplefactions.economy.TreasuryActions.class)) {
      treasury.when(() -> net.tfminecraft.simplefactions.economy.TreasuryActions.pouch(player)).thenReturn(0d);
      assertFalse(run(name, action, "10"));
      Said.part(player, "Not enough funds");
      when(bank.getWealth()).thenReturn(100.0);
      treasury.when(() -> net.tfminecraft.simplefactions.economy.TreasuryActions.pouch(player)).thenReturn(100d);
      treasury.when(() -> net.tfminecraft.simplefactions.economy.TreasuryActions.bank(player, guild, 10.25, deposit)).thenReturn(true);
      assertTrue(run(name, action, "10.25"));
      treasury.verify(() -> net.tfminecraft.simplefactions.economy.TreasuryActions.bank(player, guild, 10.25, deposit));
      String holder = name.equals("guild") ? "Guild" : "Faction";
      List<String> told = Said.all(player);
      assertEquals(List.of("============[Bank Report]==============", (deposit ? "Deposited" : "Withdrew") + ": 10.25d",
          "New " + holder + " Balance: 100.0d", "New Pouch Balance: 100.0d", "====================================="),
          told.subList(told.size() - 5, told.size()));
      verify(player).playSound(player, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1f);
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"faction", "guild"})
  void bankPlacementHonoursDomainPlacementRulesAndMovesOrCreatesTheBank(String name) {
    member();
    guildLeader();
    Chunk chunk = mock(Chunk.class);
    Location location = mock(Location.class);
    when(location.getChunk()).thenReturn(chunk);
    when(player.getLocation()).thenReturn(location);
    try (MockedStatic<BankPlacementValidator> placement =
        mockStatic(BankPlacementValidator.class)) {
      placement
          .when(() -> BankPlacementValidator.failureReasonForFaction(faction, location))
          .thenReturn(Reply.finished("Outside your capital"));
      placement
          .when(() -> BankPlacementValidator.failureReasonForGuild(guild, location))
          .thenReturn(Reply.finished("Outside your capital"));
      assertTrue(run(name, "setbank"));
      Said.told(player, "Outside your capital");
      placement.reset();
      try (MockedConstruction<Bank> banks = mockConstruction(Bank.class)) {
        assertTrue(run(name, "setbank"));
        assertEquals(1, banks.constructed().size());
        if (name.equals("faction")) verify(faction).setBank(banks.constructed().getFirst());
        else verify(guild).setBank(banks.constructed().getFirst());
      }
      Bank existing = mock(Bank.class);
      when(faction.getBank()).thenReturn(existing);
      when(guild.getBank()).thenReturn(existing);
      assertTrue(run(name, "setbank"));
      verify(existing).setChunk(chunk);
      Said.worked(player, "Bank moved");
    }
  }

  @Test
  void validForcedWithdrawalPaysPhysicalCoinsAndNotifiesOnlineMembers() {
    admin();
    Bank bank = mock(Bank.class);
    when(faction.getBank()).thenReturn(bank);
    when(bank.getWealth()).thenReturn(100.0);
    when(gui.world.getUID()).thenReturn(java.util.UUID.randomUUID());
    when(player.getWorld()).thenReturn(gui.world);
    net.tfminecraft.simplefactions.testsupport.TestTreasuries.set(net.tfminecraft.denareconomy.api.Denars.guild(guild.getIncarnationId()), 10000);
    Player alice = gui.player("Alice");
    when(alice.isOnline()).thenReturn(true);
    when(Bukkit.getPlayer("Alice")).thenReturn(alice);
    try (MockedStatic<DenarEconomy> economy = mockStatic(DenarEconomy.class, CALLS_REAL_METHODS)) {
      var money = mock(MoneyManager.class);
      economy.when(DenarEconomy::getMoneyManager).thenReturn(money);
      var coin = new ItemStack(Material.GOLD_NUGGET, 10);
      when(money.amountToItems(10.0)).thenReturn(List.of(coin));
      assertTrue(run("faction", "forcewithdraw", "realm", "10"));
      assertEquals(9000, net.tfminecraft.denareconomy.api.Denars.balance(net.tfminecraft.denareconomy.api.Denars.guild(guild.getIncarnationId())));
      verify(player.getInventory()).addItem(any(ItemStack.class));
      Said.part(alice, "withdrawn from the faction by admins");
      assertTrue(run("faction", "forcewithdraw", "realm", "101"));
      Said.part(player, "enough wealth");
      assertFalse(run("faction", "forcewithdraw", "realm", "-1"));
      assertEquals(9000, net.tfminecraft.denareconomy.api.Denars.balance(net.tfminecraft.denareconomy.api.Denars.guild(guild.getIncarnationId())));
    }
  }

  @Test
  void administrativeMaintenanceRepairsMembershipAndDeletesBanksWithoutOtherChanges() {
    admin();
    List<String> members = new ArrayList<>(List.of("Alice"));
    when(faction.getMembers()).thenReturn(members);
    FactionManager.factions.add(faction);
    assertTrue(run("faction", "refresh"));
    assertEquals(List.of("Alice", "Leader"), members);
    assertTrue(run("faction", "refresh"));
    assertEquals(2, members.size());
    Bank bank = mock(Bank.class);
    when(faction.getBank()).thenReturn(bank);
    BankManager.banks.add(bank);
    assertTrue(run("faction", "delbank", "realm"));
    assertTrue(BankManager.banks.isEmpty());
    verify(faction).setBank(null);
    assertTrue(run("faction", "provincecap"));
    verify(faction).provinceCap();
  }

  @Test
  void mapRegenerationAndReloadCommandsUseTheirDedicatedServices() {
    admin();
    assertTrue(run("faction", "queueallnations"));
    verify(map).queueAllNations();
    assertTrue(run("faction", "fullregen", "wrong"));
    verify(map, never()).fullRegen();
    Said.part(player, "incorrect passcode");
    assertTrue(run("faction", "fullregen", "i_love_tfmc"));
    verify(map).fullRegen();
    try (MockedStatic<SimpleFactions> plugin = mockStatic(SimpleFactions.class)) {
      assertTrue(run("faction", "reloadtitles"));
      plugin.verify(SimpleFactions::reloadTitles);
      assertTrue(run("faction", "reloadconfigs"));
      plugin.verify(SimpleFactions::reloadConfigs);
      Said.told(player, "Reloaded configs!");
      Said.parts(0, player, "could not be used");
      try (MockedStatic<Texts> texts = mockStatic(Texts.class, CALLS_REAL_METHODS)) {
        texts.when(Texts::hasProblems).thenReturn(true);
        assertTrue(run("faction", "reloadconfigs"));
      }
      Said.part(player, "Some texts in messages.yml could not be used. Check the server log.");
    }
  }

  @Test
  void globalWealthReportCombinesAndLabelsTheSeparateBalances() {
    admin();
    factions.when(FactionManager::getGlobalWealth).thenReturn(100.0);
    factions.when(FactionManager::getPouchWealth).thenReturn(20.0);
    factions.when(FactionManager::getBankWealth).thenReturn(5.0);
    factions.when(FactionManager::getGlobalNodeWealth).thenReturn(25.0);
    assertTrue(run("faction", "getglobalwealth"));
    String rule = "======================================";
    assertEquals(List.of(rule, "Global Wealth: 125.0d", "Taken up by Nodes: 25.0d", "Liquid Faction Capital: 0.0d",
        "Liquid Guild Capital: 0.0d", "Guild Expansions: 0.0d", "Personal Pouches: 20.0d", "Personal Banks: 5.0d",
        "Node Percentage: 20% of global wealth", "Daily Total Guild Income: 0.0d/day", rule), Said.all(player));
  }

  @ParameterizedTest
  @ValueSource(strings = {"startelection", "endelection"})
  void electionCommandsRespectStateAndNotifyOnlyFactionMembers(String action) {
    admin();
    Election election = mock(Election.class);
    when(government.getElection()).thenReturn(election);
    Player alice = gui.player("Alice"), outsider = gui.player("Visitor");
    online(alice, outsider);
    if (action.equals("startelection")) {
      assertTrue(run("faction", action, "realm"));
      Said.part(player, "does not have elections");
      when(government.hasElections()).thenReturn(true);
      when(election.isActive()).thenReturn(true);
      assertTrue(run("faction", action, "realm"));
      Said.part(player, "already active");
      when(election.isActive()).thenReturn(false);
      assertTrue(run("faction", action, "realm"));
      verify(election).start();
      Said.part(alice, "Election Started");
    } else {
      assertTrue(run("faction", action, "realm"));
      Said.part(player, "No active election");
      when(election.isActive()).thenReturn(true);
      assertTrue(run("faction", action, "realm"));
      verify(election).end();
      Said.part(alice, "Election Ended");
    }
    verify(outsider, never()).sendMessage(anyString());
    Said.nothing(outsider);
  }

  private void member() {
    factions.when(() -> FactionManager.getByMember("Leader")).thenReturn(faction);
  }

  @ParameterizedTest
  @ValueSource(strings = {"faction", "guild"})
  void renamingRequiresLeadershipAndAcceptsOnlyConfirmedDisplayNames(String name) {
    factions.when(() -> FactionManager.getByLeader("Leader")).thenReturn(null);
    assertTrue(run(name, "rename", "New_Realm"));
    Said.part(player, "must be the leader");
    factions.when(() -> FactionManager.getByLeader("Leader")).thenReturn(faction);
    guildLeader();
    NameOperation operation =
        name.equals("faction") ? NameOperation.FACTION_RENAME : NameOperation.GUILD_RENAME;
    try (MockedStatic<DisplayNameGate> names = mockStatic(DisplayNameGate.class)) {
      names
          .when(() -> DisplayNameGate.check(player, operation, "New_Realm"))
          .thenReturn(DisplayNameGate.Result.NEEDS_CONFIRM);
      assertTrue(run(name, "rename", "New_Realm"));
      verify(faction, never()).setName(anyString());
      verify(guild, never()).setName(anyString());
      names
          .when(() -> DisplayNameGate.check(player, operation, "New_Realm"))
          .thenReturn(DisplayNameGate.Result.OK);
      assertTrue(run(name, "rename", "New_Realm"));
      if (name.equals("faction")) {
        verify(faction)
            .setName(argThat((String value) -> "New Realm".equals(ChatColor.stripColor(value))));
        verify(map).enqueue(eq("nation"), nullable(String.class));
      } else
        verify(guild)
            .setName(argThat((String value) -> "New Realm".equals(ChatColor.stripColor(value))));
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"faction", "guild"})
  void bannerCommandsCopyOneBannerWithoutChangingTheHeldStack(String name) {
    guildLeader();
    var stone = new ItemStack(Material.STONE);
    when(player.getInventory().getItemInMainHand()).thenReturn(stone);
    assertTrue(run(name, "setbanner"));
    Said.part(player, "Hold a banner in your main hand.");
    var held = new ItemStack(Material.WHITE_BANNER, 12);
    when(player.getInventory().getItemInMainHand()).thenReturn(held);
    assertTrue(run(name, "setbanner"));
    ArgumentCaptor<ItemStack> banner = ArgumentCaptor.forClass(ItemStack.class);
    if (name.equals("faction")) verify(faction).setBanner(banner.capture());
    else verify(guild).setBanner(banner.capture());
    assertNotSame(held, banner.getValue());
    assertEquals(1, banner.getValue().getAmount());
    assertEquals(12, held.getAmount());
  }

  @ParameterizedTest
  @CsvSource({"setbanner,unused", "setcolour,'1,2,3'"})
  void baseGuildAppearanceIsChangedThroughTheFactionCommands(String action, String value) {
    guildLeader();
    when(guild.isBase()).thenReturn(true);
    assertTrue(
        run(
            "guild",
            action.equals("setbanner") ? new String[] {action} : new String[] {action, value}));
    Said.part(player, "base guild");
    verify(guild, never()).setRGB(anyString());
    verify(guild, never()).setBanner(any());
  }

  @ParameterizedTest
  @CsvSource({
    "faction,1,Invalid format",
    "guild,1,Invalid format",
    "faction,2,must be numbers",
    "guild,2,must be numbers",
    "faction,3,between 0 and 255",
    "guild,3,between 0 and 255",
    "faction,4,reserved for unclaimed land",
    "guild,4,reserved for unclaimed land"
  })
  void invalidColoursHaveSpecificValidationMessages(String name, int code, String message) {
    guildLeader();
    factions.when(() -> FactionManager.validateRGB("invalid")).thenReturn(code);
    assertTrue(run(name, "setcolour", "invalid"));
    Said.part(player, message);
    verify(guild, never()).setRGB(anyString());
    verify(faction, never()).setRGB(anyString());
  }

  @Test
  void validColoursQueueBothFactionMapStatesAndRespectGuildColourUniqueness() {
    guildLeader();
    when(faction.getRGB()).thenReturn("1,1,1", "2,2,2");
    assertTrue(run("faction", "setcolour", "2,2,2"));
    verify(faction).setRGB("2,2,2");
    verify(map).enqueue("nation", "1,1,1");
    verify(map).enqueue("nation", "2,2,2");
    try (MockedStatic<RandomRGB> colours = mockStatic(RandomRGB.class)) {
      assertTrue(run("faction", "setcolour", "3,3,3"));
      Said.part(player, "already used");
      verify(faction, never()).setRGB("3,3,3");
      Said.clear();
      assertTrue(run("guild", "setcolour", "2,2,2"));
      Said.part(player, "already used");
      colours.when(() -> RandomRGB.isFree("2,2,2")).thenReturn(true);
      assertTrue(run("guild", "setcolour", "2,2,2"));
      verify(guild).setRGB("2,2,2");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"faction", "guild"})
  void leavingRequiresMembershipAndNonLeadership(String name) {
    factions.when(() -> FactionManager.getByLeader("Leader")).thenReturn(null);
    assertTrue(run(name, "leave"));
    Said.part(player, "not in a");
    member();
    guildLeader();
    factions.when(() -> FactionManager.getByLeader("Leader")).thenReturn(faction);
    assertTrue(run(name, "leave"));
    Said.part(player, "cannot abandon");
    factions.when(() -> FactionManager.getByLeader("Leader")).thenReturn(null);
    factions.when(() -> FactionManager.getGuildByLeader("Leader")).thenReturn(null);
    if (name.equals("faction")) {
      when(faction.isInGuild("Leader")).thenReturn(true);
      assertTrue(run(name, "leave"));
      Said.part(player, "Use /guild leave first");
      when(faction.isInGuild("Leader")).thenReturn(false);
    } else {
      when(guild.isBase()).thenReturn(true);
      assertTrue(run(name, "leave"));
      Said.part(player, "Use /faction leave");
      verify(guild, never()).kick("Leader");
      when(guild.isBase()).thenReturn(false);
      when(guild.getFaction()).thenReturn(faction);
    }
    assertTrue(run(name, "leave"));
    if (name.equals("faction")) {
      verify(faction).forceRemoveMember("Leader");
      // A departure drops the rights only members hold.
      verify(government).removeRights("Leader");
      verify(faction).updatePrestige();
    } else {
      verify(guild).kick("Leader");
      verify(guild).forgetDeparted("Leader");
      verify(faction).addMember("Leader");
    }
    Said.part(player, "Left ");
  }

  @ParameterizedTest
  @ValueSource(strings = {"faction", "guild"})
  void joiningConsumesAnInvitationBeforeAddingAndNotifyingMembers(String name) {
    String id = name.equals("faction") ? "realm" : "merchants";
    factions.when(() -> FactionManager.canJoinGuild(player)).thenReturn(true);
    assertTrue(run(name, "join", id));
    Said.part(player, "need to be invited");
    verify(faction, never()).addMember(anyString());
    verify(guild, never()).addMember(anyString());
    when(faction.consumeInvite("Leader")).thenReturn(true);
    when(guild.consumeInvite("Leader")).thenReturn(true);
    Guild previous = mock(Guild.class);
    when(previous.getFaction()).thenReturn(faction);
    factions.when(() -> FactionManager.getGuildByMember("Leader")).thenReturn(previous);
    Player alice = gui.player("Alice"), outsider = gui.player("Visitor");
    online(alice, outsider);
    assertTrue(run(name, "join", id));
    if (name.equals("faction")) verify(faction).addMember("Leader");
    else {
      verify(previous).kick("Leader");
      verify(guild).addMember("Leader");
    }
    verify(faction).updatePrestige();
    if (name.equals("faction")) Said.told(alice, "Leader joined the faction!");
    else Said.told(alice, "Leader joined the guild Merchants!");
    verify(outsider, never()).sendMessage(anyString());
    Said.nothing(outsider);
  }

  @Test
  void joiningDoesNotAnnounceTheJoinToTheJoiner() {
    factions.when(() -> FactionManager.canJoinGuild(player)).thenReturn(true);
    when(guild.consumeInvite("Leader")).thenReturn(true);
    online(player);
    assertTrue(run("guild", "join", "merchants"));
    Said.worked(player, "Joined Merchants");
    Said.total(1, player);
  }

  @ParameterizedTest
  @ValueSource(strings = {"faction", "guild"})
  void joinWithoutAnIdAcceptsTheOnlyPendingInvite(String name) {
    FactionManager.factions.add(faction);
    when(guilds.getGuilds()).thenReturn(List.of(guild));
    factions.when(() -> FactionManager.canJoinGuild(player)).thenReturn(true);
    assertTrue(run(name, "join"));
    Said.refused(player, "You have no " + name + " invites");
    when(faction.isInvited("Leader")).thenReturn(true);
    when(guild.isInvited("Leader")).thenReturn(true);
    when(faction.consumeInvite("Leader")).thenReturn(true);
    when(guild.consumeInvite("Leader")).thenReturn(true);
    assertTrue(run(name, "join"));
    if (name.equals("faction")) verify(faction).addMember("Leader");
    else verify(guild).addMember("Leader");
  }

  @ParameterizedTest
  @ValueSource(strings = {"faction", "guild"})
  void joinWithoutAnIdListsSeveralInvitesWithButtons(String name) {
    Faction second = mock(Faction.class);
    when(second.getId()).thenReturn("north");
    when(second.getName()).thenReturn("North");
    when(second.isInvited("Leader")).thenReturn(true);
    when(second.getGuildHandler()).thenReturn(guilds);
    Guild other = mock(Guild.class);
    when(other.getId()).thenReturn("smiths");
    when(other.getName()).thenReturn("Smiths");
    when(other.isInvited("Leader")).thenReturn(true);
    FactionManager.factions.addAll(List.of(faction, second));
    when(guilds.getGuilds()).thenReturn(List.of(guild, other));
    when(faction.isInvited("Leader")).thenReturn(true);
    when(guild.isInvited("Leader")).thenReturn(true);
    assertTrue(run(name, "join"));
    Said.part(player, "invites:");
    List<String> commands = Said.messages(player).stream()
        .flatMap(row -> Said.commands(row.component()).stream()).toList();
    String first = name.equals("faction") ? "realm" : "merchants";
    assertTrue(commands.contains("/" + name + " join " + first));
    assertTrue(commands.contains("/" + name + " decline " + first));
    verify(faction, never()).addMember(anyString());
    verify(guild, never()).addMember(anyString());
  }

  @ParameterizedTest
  @ValueSource(strings = {"faction", "guild"})
  void decliningRemovesTheInviteAndTellsAnOnlineLeader(String name) {
    String id = name.equals("faction") ? "realm" : "merchants";
    String shown = name.equals("faction") ? "Realm" : "Merchants";
    assertTrue(run(name, "decline", id));
    Said.refused(player, "You have no invite from that " + name);
    assertTrue(run(name, "decline", "missing"));
    Said.times(2, player, "You have no invite from that " + name);
    Player alice = gui.player("Alice");
    when(faction.getLeader()).thenReturn("Alice");
    when(guild.getLeader()).thenReturn("Alice");
    when(Bukkit.getPlayerExact("Alice")).thenReturn(alice);
    when(faction.consumeInvite("Leader")).thenReturn(true);
    when(guild.consumeInvite("Leader")).thenReturn(true);
    assertTrue(run(name, "decline", id));
    Said.told(player, "Declined the invite to " + shown);
    Said.told(alice, "Leader declined your invite to " + shown);
    verify(faction, never()).addMember(anyString());
    verify(guild, never()).addMember(anyString());
  }

  @Test
  void forceJoinPutsACharacterInAGuildForAdminsOnly() {
    try (MockedStatic<StaffJoins> joins = mockStatic(StaffJoins.class)) {
      joins.when(() -> StaffJoins.guild(guild, "Big Bob")).thenReturn(Reply.finished("joined"));
      assertTrue(run("guild", "forcejoin", "merchants", "Big", "Bob"));
      Said.part(player, "do not have access");
      admin();
      assertTrue(run("guild", "forcejoin", "missing", "Bob"));
      Said.refused(player, "No guild by the id missing");
      assertTrue(run("guild", "forcejoin", "merchants", "Big", "Bob"));
      Said.told(player, "joined");
    }
  }

  @Test
  void forceLeaderHandsAGuildToAnExistingMemberForAdminsOnly() {
    assertTrue(run("guild", "forceleader", "merchants", "alice"));
    Said.part(player, "do not have access");
    admin();
    assertTrue(run("guild", "forceleader", "missing", "alice"));
    Said.refused(player, "No guild by the id missing");
    when(guild.isBase()).thenReturn(true);
    assertTrue(run("guild", "forceleader", "merchants", "alice"));
    Said.part(player, "use /faction forceleader");
    when(guild.isBase()).thenReturn(false);
    assertTrue(run("guild", "forceleader", "merchants", "Visitor"));
    Said.refused(player, "Player is not in the guild");
    when(guild.isLeader("Leader")).thenReturn(true);
    assertTrue(run("guild", "forceleader", "merchants", "leader"));
    Said.refused(player, "Player is already the leader");
    verify(guild, never()).setLeader(anyString());
    Player alice = gui.player("Alice"), outsider = gui.player("Visitor");
    when(guild.isMember("Alice")).thenReturn(true);
    online(player, alice, outsider);
    assertTrue(run("guild", "forceleader", "merchants", "alice"));
    verify(guild).setLeader("Alice");
    Said.told(player, "Alice now leads Merchants");
    Said.told(alice, "Alice is the new guild leader!");
    Said.times(0, player, "Alice is the new guild leader!");
    verify(outsider, never()).sendMessage(anyString());
    Said.nothing(outsider);
  }

  @Test
  void joiningRefusesExistingMembershipOrGuildLeadership() {
    member();
    assertTrue(run("faction", "join", "realm"));
    Said.part(player, "Already in a faction");
    guildLeader();
    assertTrue(run("guild", "join", "merchants"));
    Said.part(player, "leader of a guild");
    factions.when(() -> FactionManager.getGuildByLeader("Leader")).thenReturn(null);
    assertTrue(run("guild", "join", "merchants"));
    Said.part(player, "already in a guild");
    verify(faction, never()).consumeInvite(anyString());
    verify(guild, never()).consumeInvite(anyString());
  }

  @Test
  void factionKickProtectsLeadersGuildMembersAndNonMembers() {
    assertTrue(run("faction", "kick", "Alice"));
    Said.part(player, "need to have a faction");
    member();
    when(faction.getLeader()).thenReturn("Ruler");
    assertTrue(run("faction", "kick", "Alice"));
    Said.part(player, "Only the leader");
    when(faction.getLeader()).thenReturn("Leader");
    assertTrue(run("faction", "kick", "Leader"));
    Said.part(player, "cannot dismiss the leader");
    assertTrue(run("faction", "kick", "Visitor"));
    Said.part(player, "not a member");
    Guild smiths = mock(Guild.class);
    when(smiths.getName()).thenReturn("Smiths");
    when(smiths.isLeader("Alice")).thenReturn(true);
    when(guilds.getGuilds()).thenReturn(List.of(smiths));
    when(faction.isInGuild("Alice")).thenReturn(true);
    assertTrue(run("faction", "kick", "Alice"));
    Said.part(player, "evict the whole guild");
    verify(faction, never()).forceRemoveMember(anyString());
    when(guilds.getGuilds()).thenReturn(List.of());
    when(faction.isInGuild("Alice")).thenReturn(false);
    Player alice = gui.player("Alice"), visitor = gui.player("Visitor");
    online(alice, visitor);
    assertTrue(run("faction", "kick", "Alice"));
    verify(faction).forceRemoveMember("Alice");
    verify(government).removeRights("Alice");
    Said.part(alice, "kicked you");
    verify(visitor, never()).sendMessage(anyString());
    Said.nothing(visitor);
  }

  @Test
  void upkeepOnlyVehicleCommandsGoToTheirOwnHandler() {
    try (MockedStatic<net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepVehicleCommands> upkeep =
        mockStatic(net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepVehicleCommands.class, CALLS_REAL_METHODS)) {
      upkeep
          .when(() -> net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepVehicleCommands.handle(any(), anyString(), any()))
          .thenReturn(true);
      assertTrue(run("guild", "vehicle", "upkeep"));
      assertTrue(run("faction", "vehicle", "transfer", "upkeep"));
      upkeep.verify(() -> net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepVehicleCommands.handle(
          player, "guild", new String[] {"vehicle", "upkeep"}));
      upkeep.verify(() -> net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepVehicleCommands.handle(
          player, "faction", new String[] {"vehicle", "transfer", "upkeep"}));
    }
  }

  @Test
  void factionKickRemovesAGuildMemberAndTellsTheirGuildLeader() {
    member();
    Guild smiths = mock(Guild.class);
    when(smiths.getName()).thenReturn("Smiths");
    when(smiths.isMember("Alice")).thenReturn(true);
    when(smiths.getLeader()).thenReturn("Bob");
    Guild base = mock(Guild.class);
    when(base.isBase()).thenReturn(true);
    when(guilds.getGuilds()).thenReturn(List.of(base, smiths));
    when(faction.isInGuild("Alice")).thenReturn(true);
    Player alice = gui.player("Alice"), bob = gui.player("Bob");
    online(alice, bob);
    assertTrue(run("faction", "kick", "Alice"));
    verify(faction).forceRemoveMember("Alice");
    verify(government).removeRights("Alice");
    Said.part(alice, "kicked you");
    Said.part(bob, "from your guild Smiths");
  }

  @ParameterizedTest
  @ValueSource(strings = {"setleader", "forceleader"})
  void factionLeaderChangesCheckEligibilityAndNotifyFactionMembers(String action) {
    if (action.equals("forceleader")) admin();
    else {
      assertTrue(run("faction", action, "Alice"));
      Said.part(player, "need to have a faction");
      member();
      when(faction.getLeader()).thenReturn("Ruler");
      assertTrue(run("faction", action, "Alice"));
      Said.part(player, "Only the leader");
      when(faction.getLeader()).thenReturn("Leader");
      when(government.hasLeaderElections()).thenReturn(true);
      assertTrue(run("faction", action, "Alice"));
      Said.part(player, "democracy");
      when(government.hasLeaderElections()).thenReturn(false);
    }
    String[] leader =
        action.equals("forceleader")
            ? new String[] {action, "realm", "Leader"}
            : new String[] {action, "Leader"};
    assertTrue(run("faction", leader));
    Said.part(player, "already the leader");
    String[] missing =
        action.equals("forceleader")
            ? new String[] {action, "realm", "Visitor"}
            : new String[] {action, "Visitor"};
    assertTrue(run("faction", missing));
    Said.part(player, "not in the faction");
    String[] eligible =
        action.equals("forceleader")
            ? new String[] {action, "realm", "Alice"}
            : new String[] {action, "Alice"};
    assertTrue(run("faction", eligible));
    Said.part(player, "not eligible");
    when(faction.canBecomeLeader("Alice")).thenReturn(true);
    Player alice = gui.player("Alice"), visitor = gui.player("Visitor");
    online(alice, visitor);
    assertTrue(run("faction", eligible));
    verify(faction).setLeader("Alice");
    Said.part(alice, "Alice is the new faction leader");
    verify(visitor, never()).sendMessage(anyString());
    Said.nothing(visitor);
  }

  @Test
  void guildLeaderChangesCheckMembershipAndNotifyOnlyGuildMembers() {
    assertTrue(run("guild", "setleader", "Alice"));
    Said.part(player, "need to have a guild");
    guildLeader();
    when(guild.getLeader()).thenReturn("Other");
    assertTrue(run("guild", "setleader", "Alice"));
    Said.part(player, "Only the leader");
    when(guild.getLeader()).thenReturn("Leader");
    assertTrue(run("guild", "setleader", "Visitor"));
    Said.part(player, "not in the guild");
    when(guild.isMember("Leader")).thenReturn(true);
    assertTrue(run("guild", "setleader", "Leader"));
    Said.part(player, "already the leader");
    when(guild.isMember("Alice")).thenReturn(true);
    Player alice = gui.player("Alice"), visitor = gui.player("Visitor");
    online(alice, visitor);
    assertTrue(run("guild", "setleader", "Alice"));
    verify(guild).setLeader("Alice");
    Said.part(alice, "new guild leader");
    verify(visitor, never()).sendMessage(anyString());
    Said.nothing(visitor);
  }

  @Test
  void administrativeJoinRefusesExistingMembershipAndNotifiesAfterAdding() {
    admin();
    assertTrue(run("faction", "forcejoin", "realm", "Nobody"));
    Said.part(player, "No living character matches Nobody");
    Player alice = gui.player("Alice"), bob = gui.player("Bob"), visitor = gui.player("Visitor");
    online(alice, bob, visitor);
    assertTrue(run("faction", "forcejoin", "realm", "Alice"));
    Said.part(player, "already in the faction");
    Faction other = mock(Faction.class);
    factions.when(() -> FactionManager.getByMember("Bob")).thenReturn(other);
    assertTrue(run("faction", "forcejoin", "realm", "Bob"));
    Said.part(player, "already in a faction");
    factions.when(() -> FactionManager.getByMember("Bob")).thenReturn(null);
    assertTrue(run("faction", "forcejoin", "realm", "Bob"));
    verify(faction).addMember("Bob");
    Said.part(alice, "Bob joined");
    verify(visitor, never()).sendMessage(anyString());
    Said.nothing(visitor);
  }

  private void guildLeader() {
    factions.when(() -> FactionManager.getGuildByMember("Leader")).thenReturn(guild);
    factions.when(() -> FactionManager.getGuildByLeader("Leader")).thenReturn(guild);
  }

  @Test
  void titleGrantsAndDestructionValidateExistenceAndOwnership() {
    admin();
    Title title = mock(Title.class);
    when(title.getId()).thenReturn("crown");
    when(title.getName()).thenReturn("The Crown");
    try (MockedStatic<TitleLoader> titles = mockStatic(TitleLoader.class);
        MockedStatic<TitleManager> ownership = mockStatic(TitleManager.class)) {
      assertFalse(run("faction", "granttitle", "missing", "crown"));
      Said.refused(player, "No faction by the id missing");
      assertFalse(run("faction", "granttitle", "realm", "crown"));
      assertFalse(run("faction", "destroytitle", "crown"));
      Said.times(2, player, "No title by that id");
      titles.when(() -> TitleLoader.getById("crown")).thenReturn(title);
      assertFalse(run("faction", "destroytitle", "crown"));
      Said.refused(player, "No faction owns that title");
      assertTrue(run("faction", "granttitle", "realm", "crown"));
      verify(faction).addTitle(title);
      ownership.when(() -> TitleManager.getOwner(title)).thenReturn(faction);
      assertFalse(run("faction", "granttitle", "realm", "crown"));
      Said.part(player, "already owns that title");
      assertTrue(run("faction", "destroytitle", "crown"));
      verify(faction).removeTitle(title);
    }
  }

  @Test
  void subjectTransferRejectsMissingFactionsLoopsAndInvalidVassalOwnership() {
    admin();
    Faction other = mock(Faction.class);
    when(other.getId()).thenReturn("other");
    when(other.getName()).thenReturn("Other");
    try (MockedStatic<RelationManager> relations = mockStatic(RelationManager.class)) {
      assertFalse(run("faction", "transfersubject", "missing", "other"));
      Said.refused(player, "No faction by the id missing");
      assertFalse(run("faction", "transfersubject", "realm", "other"));
      Said.refused(player, "No faction by the id other");
      factions.when(() -> FactionManager.getByString("other")).thenReturn(other);
      assertFalse(run("faction", "transfersubject", "realm", "other"));
      Said.part(player, "not a subject");
      relations.when(() -> RelationManager.getOverlord(faction)).thenReturn("other");
      assertFalse(run("faction", "transfersubject", "realm", "other"));
      Said.part(player, "already a subject");
      relations.when(() -> RelationManager.getOverlord(faction)).thenReturn("former");
      relations.when(() -> RelationManager.isOnOverlordPath(other, faction)).thenReturn(true);
      assertFalse(run("faction", "transfersubject", "realm", "other"));
      Said.part(player, "cause a loop");
      relations.when(() -> RelationManager.isOnOverlordPath(other, faction)).thenReturn(false);
      assertFalse(run("faction", "transfersubject", "realm", "other"));
      Said.part(player, "cannot have vassals");
      when(other.canHaveVassals()).thenReturn(true);
      assertTrue(run("faction", "transfersubject", "realm", "other"));
      relations.verify(() -> RelationManager.transferSubject(faction, other));
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"setrelation", "settreaty"})
  void diplomaticCommandsDistinguishRelationsTreatiesAndTrade(String action) {
    admin();
    Faction other = mock(Faction.class);
    RelationType type = mock(RelationType.class);
    when(type.getName()).thenReturn("Agreement");
    try (MockedStatic<RelationLoader> types = mockStatic(RelationLoader.class);
        MockedStatic<RelationManager> relations = mockStatic(RelationManager.class)) {
      assertFalse(run("faction", action, "missing", "other", "agreement"));
      Said.refused(player, "No faction by the id missing");
      assertFalse(run("faction", action, "realm", "other", "agreement"));
      Said.refused(player, "No faction by the id other");
      factions.when(() -> FactionManager.getByString("other")).thenReturn(other);
      assertFalse(run("faction", action, "realm", "other", "agreement"));
      Said.part(player, "with the id agreement");
      types.when(() -> RelationLoader.getType("agreement")).thenReturn(type);
      if (action.equals("setrelation")) {
        when(type.isTradeAgreement()).thenReturn(true);
        assertFalse(run("faction", action, "realm", "other", "agreement"));
        Said.part(player, "Use /faction settreaty");
        when(type.isTradeAgreement()).thenReturn(false);
        assertTrue(run("faction", action, "realm", "other", "agreement"));
        relations.verify(() -> RelationManager.setRelation(player, type, other, faction, false));
      } else {
        assertFalse(run("faction", action, "realm", "other", "agreement"));
        when(type.isTreaty()).thenReturn(true);
        assertTrue(run("faction", action, "realm", "other", "agreement"));
        relations.verify(() -> RelationManager.setTreatyRelationForced(type, other, faction));
        when(type.isTreaty()).thenReturn(false);
        when(type.isTradeAgreement()).thenReturn(true);
        assertTrue(run("faction", action, "realm", "other", "agreement"));
        relations.verify(() -> RelationManager.setTradeRelationForced(type, other, faction));
      }
    }
  }

  @Test
  void lawChangeValidatesTheTemplateAndFactionGroupBeforeApplying() {
    admin();
    var handler = mock(LawHandler.class);
    when(faction.getLawHandler()).thenReturn(handler);
    var template = mock(LawGroup.class);
    when(template.getId()).thenReturn("levy");
    var chosen = mock(Law.class);
    when(chosen.getId()).thenReturn("low");
    var owned = mock(LawGroup.class);
    try (MockedStatic<LawLoader> laws = mockStatic(LawLoader.class)) {
      assertFalse(run("faction", "setlaw", "missing", "levy", "low"));
      Said.part(player, "No faction");
      assertFalse(run("faction", "setlaw", "realm", "levy", "low"));
      Said.part(player, "No law group");
      laws.when(() -> LawLoader.getByString("levy")).thenReturn(template);
      assertFalse(run("faction", "setlaw", "realm", "levy", "low"));
      Said.part(player, "No law low");
      when(template.getLaw("low")).thenReturn(chosen);
      assertFalse(run("faction", "setlaw", "realm", "levy", "low"));
      Said.part(player, "has no group");
      when(handler.getGroup("levy")).thenReturn(owned);
      assertTrue(run("faction", "setlaw", "realm", "levy", "low"));
      verify(faction).applyLaw(chosen, owned);
    }
  }

  @Test
  void staffStanceUpdatesResolveFactionMainGuildsAndPersistOnlyValidStances() {
    admin();
    assertFalse(run("faction", "setstance", "missing", "support"));
    Said.part(player, "No guild or faction");
    assertFalse(run("faction", "setstance", "merchants", "unknown"));
    Said.part(player, "oppose, neutral, or support");
    try (MockedConstruction<Database> databases = mockConstruction(Database.class)) {
      assertTrue(run("faction", "setstance", "realm", "SUPPORT"));
      verify(guild).setStance(Stance.SUPPORT);
      assertEquals(1, databases.constructed().size());
      verify(databases.constructed().getFirst()).saveFaction(faction);
    }
  }

  @Test
  void usurpChecksBothFactionsAndReportsSuccessfulTransfers() {
    admin();
    assertFalse(run("faction", "usurp", "missing", "realm"));
    Said.part(player, "No faction by the id missing");
    assertFalse(run("faction", "usurp", "realm", "other"));
    Said.part(player, "No faction by the id other");
    Faction other = mock(Faction.class);
    factions.when(() -> FactionManager.getByString("other")).thenReturn(other);
    assertTrue(run("faction", "usurp", "realm", "other"));
    Title title = mock(Title.class);
    when(title.getName()).thenReturn("Crown");
    factions.when(() -> FactionManager.usurp(player, faction, other)).thenReturn(title);
    assertTrue(run("faction", "usurp", "realm", "other"));
    Said.part(player, "usurped Crown");
  }

  @Test
  void commandDispatchDelegatesConsoleCapableAndEspionageCommandsWithTheirArguments() {
    CommandSender console = mock(CommandSender.class);
    try (MockedStatic<TradeGraphCommand> trade = mockStatic(TradeGraphCommand.class);
        MockedStatic<EspionageCommands> espionage = mockStatic(EspionageCommands.class);
        MockedStatic<TitleAdminCommand> titles = mockStatic(TitleAdminCommand.class)) {
      String[] graph = {"tradegraph", "status"};
      trade.when(() -> TradeGraphCommand.handle(console, graph)).thenReturn(true);
      assertTrue(run(console, "faction", graph));
      trade.verify(() -> TradeGraphCommand.handle(console, graph));
      String[] reload = {"reloadespionage"};
      espionage.when(() -> EspionageCommands.reload(console, reload)).thenReturn(true);
      assertTrue(run(console, "faction", reload));
      espionage.verify(() -> EspionageCommands.reload(console, reload));
      String[] edit = {TitleAdminCommand.SUBCOMMAND, "list"};
      titles.when(() -> TitleAdminCommand.handle(console, edit)).thenReturn(true);
      assertTrue(run(console, "faction", edit));
      titles.verify(() -> TitleAdminCommand.handle(console, edit));
      String[] positions = {"positions"};
      espionage.when(() -> EspionageCommands.matches("positions")).thenReturn(true);
      espionage.when(() -> EspionageCommands.handle(player, positions)).thenReturn(true);
      assertTrue(run("faction", positions));
      espionage.verify(() -> EspionageCommands.handle(player, positions));
    }
  }

  private void online(Player... players) {
    when(Bukkit.getOnlinePlayers()).thenAnswer(call -> List.of(players));
  }

  @ParameterizedTest
  @ValueSource(strings = {"faction", "guild"})
  void menuCommandsRouteToThePlayersOwnDomainAndListToTheOverview(String name) {
    assertTrue(run(name, "menu"));
    Said.part(player, "not in a");
    member();
    guildLeader();
    try (MockedConstruction<InventoryManager> menus = mockConstruction(InventoryManager.class)) {
      assertTrue(run(name, "menu"));
      assertTrue(run(name, "list"));
      assertEquals(2, menus.constructed().size());
      if (name.equals("faction")) {
        verify(menus.constructed().get(0)).factionView(player, faction);
        verify(menus.constructed().get(1)).factionList(player);
      } else {
        verify(menus.constructed().get(0)).guildView(player, guild);
        verify(menus.constructed().get(1)).guildList(player);
      }
    }
  }

  @Test
  void guildCreationRejectsConflictingMembershipOrAnUnconfirmedName() {
    assertTrue(run("guild", "create", "New_Guild"));
    Said.part(player, "need to be in a faction");
    member();
    when(faction.isInGuild("Leader")).thenReturn(true);
    assertTrue(run("guild", "create", "New_Guild"));
    Said.part(player, "already in a guild");
    when(faction.isInGuild("Leader")).thenReturn(false);
    assertTrue(run("guild", "create", "New_Guild"));
    Said.part(player, "leader of the faction");
    when(faction.getLeader()).thenReturn("Other");
    factions.when(() -> FactionManager.guildExists("New_Guild")).thenReturn(true);
    assertTrue(run("guild", "create", "New_Guild"));
    Said.part(player, "guild already exists");
    factions.when(() -> FactionManager.guildExists("New_Guild")).thenReturn(false);
    try (MockedStatic<DisplayNameGate> names = mockStatic(DisplayNameGate.class);
        MockedConstruction<Guild> created = mockConstruction(Guild.class)) {
      names
          .when(() -> DisplayNameGate.check(player, NameOperation.GUILD_CREATE, "New_Guild"))
          .thenReturn(DisplayNameGate.Result.NEEDS_CONFIRM);
      assertTrue(run("guild", "create", "New_Guild"));
      assertTrue(created.constructed().isEmpty());
      names
          .when(() -> DisplayNameGate.check(player, NameOperation.GUILD_CREATE, "New_Guild"))
          .thenReturn(DisplayNameGate.Result.OK);
      assertTrue(run("guild", "create", "New_Guild"));
      assertEquals(1, created.constructed().size());
      verify(guilds).addGuild(created.constructed().getFirst());
    }
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void factionCreationHonoursNameConfirmationAndTheCreateEvent(boolean cancelled) {
    member();
    assertTrue(run("faction", "create", "New_Realm"));
    Said.part(player, "already have a faction");
    factions.when(() -> FactionManager.getByMember("Leader")).thenReturn(null);
    PluginManager plugins = mock(PluginManager.class);
    when(Bukkit.getPluginManager()).thenReturn(plugins);
    doAnswer(
            call -> {
              ((FactionCreateEvent) call.getArgument(0)).setCancelled(cancelled);
              return null;
            })
        .when(plugins)
        .callEvent(any());
    try (MockedStatic<DisplayNameGate> names = mockStatic(DisplayNameGate.class);
        MockedConstruction<Faction> created = mockConstruction(Faction.class)) {
      names
          .when(() -> DisplayNameGate.check(player, NameOperation.FACTION_CREATE, "New_Realm"))
          .thenReturn(DisplayNameGate.Result.NEEDS_CONFIRM);
      assertTrue(run("faction", "create", "New_Realm"));
      assertTrue(created.constructed().isEmpty());
      names
          .when(() -> DisplayNameGate.check(player, NameOperation.FACTION_CREATE, "New_Realm"))
          .thenReturn(DisplayNameGate.Result.OK);
      assertTrue(run("faction", "create", "New_Realm"));
      assertEquals(1, created.constructed().size());
      Faction result = created.constructed().getFirst();
      factions.verify(() -> FactionManager.addFaction(result), cancelled ? never() : times(1));
      ArgumentCaptor<Event> event = ArgumentCaptor.forClass(Event.class);
      verify(plugins).callEvent(event.capture());
      assertSame(result, ((FactionCreateEvent) event.getValue()).getFaction());
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"delete", "forcedelete"})
  void factionDeletionHonoursCancellationAndRemovesTheBankOnlyAfterApproval(String action) {
    admin();
    Bank bank = mock(Bank.class);
    when(faction.getBank()).thenReturn(bank);
    BankManager.banks.add(bank);
    Faction other = mock(Faction.class);
    HashMap<String, Relation> relations = new HashMap<>();
    relations.put("realm", mock(Relation.class));
    when(other.getRelations()).thenReturn(relations);
    FactionManager.factions.add(other);
    PluginManager plugins = mock(PluginManager.class);
    when(Bukkit.getPluginManager()).thenReturn(plugins);
    doAnswer(
            call -> {
              ((FactionDeleteEvent) call.getArgument(0)).setCancelled(true);
              return null;
            })
        .when(plugins)
        .callEvent(any());
    assertTrue(run("faction", action, "realm"));
    factions.verify(() -> FactionManager.deleteFaction(faction), never());
    assertEquals(List.of(bank), BankManager.banks);
    assertTrue(relations.containsKey("realm"));
    doNothing().when(plugins).callEvent(any());
    assertTrue(run("faction", action, "realm"));
    factions.verify(() -> FactionManager.deleteFaction(faction));
    assertTrue(BankManager.banks.isEmpty());
    if (action.equals("delete")) assertFalse(relations.containsKey("realm"));
    Said.part(player, "deleted!");
  }

  @Test
  void factionDeletionRequiresMembershipLeadershipAndSettledFinances() {
    assertTrue(run("faction", "delete", "missing"));
    Said.part(player, "does not exist");
    when(faction.getMembers()).thenReturn(List.of());
    assertTrue(run("faction", "delete", "realm"));
    Said.part(player, "not part of");
    when(faction.getMembers()).thenReturn(List.of("Leader"));
    when(guild.isBankrupt()).thenReturn(true);
    assertTrue(run("faction", "delete", "realm"));
    Said.part(player, "bankruptcy");
    when(guild.isBankrupt()).thenReturn(false);
    var loan = mock(Loan.class);
    when(guild.getLoanHandler().getLoansTaken()).thenReturn(List.of(loan));
    assertTrue(run("faction", "delete", "realm"));
    Said.part(player, "active loans");
    when(guild.getLoanHandler().getLoansTaken()).thenReturn(List.of());
    when(faction.getLeader()).thenReturn("Other");
    assertTrue(run("faction", "delete", "realm"));
    Said.part(player, "Only the faction leader");
    when(faction.getLeader()).thenReturn("Leader");
    Bank bank = mock(Bank.class);
    when(faction.getBank()).thenReturn(bank);
    when(bank.getWealth()).thenReturn(1.0);
    assertTrue(run("faction", "delete", "realm"));
    Said.part(player, "forfeit this balance");
    Said.part(player, "/faction delete realm confirm");
    factions.verify(() -> FactionManager.deleteFaction(any()), never());
  }

  @Test
  void claimsRequireAnExistingCapitalAndUnclaimsResolveAnAuthorizedFaction() {
    member();
    assertTrue(run("faction", "claim"));
    Said.part(player, "claim your first province");
    when(faction.getProvinces()).thenReturn(List.of(1));
    try (MockedStatic<RestServer> rest = mockStatic(RestServer.class)) {
      rest.when(() -> RestServer.getProvince(player)).thenReturn(-2);
      assertTrue(run("faction", "claim"));
      assertTrue(run("faction", "unclaim"));
      Said.parts(2, player, "Could not resolve your province.");
      rest.when(() -> RestServer.getProvince(player)).thenReturn(7);
      assertTrue(run("faction", "claim"));
      verify(map).claim(player, faction, 7, false);
      assertTrue(run("faction", "unclaim"));
      verify(map).unclaim(player, faction, 7);
      assertTrue(run("faction", "unclaim", "realm"));
      Said.part(player, "do not have access");
      admin();
      assertTrue(run("faction", "unclaim", "missing"));
      Said.part(player, "No faction by the id missing");
      assertTrue(run("faction", "unclaim", "realm"));
      verify(map, times(2)).unclaim(player, faction, 7);
    }
  }

  @Test
  void cedingNeedsAFactionLeaderAndAResolvedProvince() {
    try (MockedStatic<RestServer> rest = mockStatic(RestServer.class);
        MockedStatic<CedeService> cede = mockStatic(CedeService.class)) {
      factions.when(() -> FactionManager.getByLeader("Leader")).thenReturn(null);
      assertTrue(run("faction", "cede"));
      Said.refused(player, "You need to be a faction leader to cede land");
      factions.when(() -> FactionManager.getByLeader("Leader")).thenReturn(faction);
      rest.when(() -> RestServer.getProvince(player)).thenReturn(-2);
      assertTrue(run("faction", "cede"));
      Said.part(player, "Could not resolve your province.");
      cede.verifyNoInteractions();
      rest.when(() -> RestServer.getProvince(player)).thenReturn(7);
      assertTrue(run("faction", "cede"));
      cede.verify(() -> CedeService.request(player, faction, 7));
    }
  }

  @Test
  void forceClaimAndForceRemoveCapitalAreAdminOnlyAndResolveTheirTargets() {
    try (MockedStatic<RestServer> rest = mockStatic(RestServer.class);
        MockedStatic<AdminLandService> land = mockStatic(AdminLandService.class)) {
      land.when(() -> AdminLandService.forceClaim(faction, 7)).thenReturn(List.of(Reply.finished("Gave province 7")));
      land.when(() -> AdminLandService.forceRemoveCapital(guild)).thenReturn(List.of(Reply.finished("Removed the capital")));
      Cache.provincesEnabled = false;
      assertTrue(run("faction", "forceclaim", "realm"));
      assertTrue(run("guild", "forceremovecapital", "merchants"));
      Cache.provincesEnabled = true;
      assertTrue(run("faction", "forceclaim", "realm"));
      assertTrue(run("guild", "forceremovecapital", "merchants"));
      Said.parts(2, player, "do not have access");
      admin();
      assertTrue(run("faction", "forceclaim", "missing"));
      Said.part(player, "No faction by the id missing");
      assertTrue(run("guild", "forceremovecapital", "missing"));
      Said.part(player, "No guild by the id missing");
      rest.when(() -> RestServer.getProvince(player)).thenReturn(-2);
      assertTrue(run("faction", "forceclaim", "realm"));
      Said.part(player, "Could not resolve your province.");
      rest.when(() -> RestServer.getProvince(player)).thenReturn(7);
      assertTrue(run("faction", "forceclaim", "realm"));
      Said.told(player, "Gave province 7");
      assertTrue(run("guild", "forceremovecapital", "merchants"));
      Said.told(player, "Removed the capital");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"faction", "guild"})
  void capitalsValidateLocationNameOwnershipAndDomainRules(String name) {
    guildLeader();
    var settlements = mock(SettlementHandler.class);
    when(faction.getSettlementHandler()).thenReturn(settlements);
    try (MockedStatic<RestServer> rest = mockStatic(RestServer.class);
        MockedStatic<DisplayNameGate> names = mockStatic(DisplayNameGate.class)) {
      rest.when(() -> RestServer.getProvince(player)).thenReturn(-2);
      assertTrue(run(name, "setcapital"));
      Said.part(player, "Could not resolve your province.");
      rest.when(() -> RestServer.getProvince(player)).thenReturn(0);
      assertTrue(run(name, "setcapital"));
      Said.part(player, "no province");
      rest.when(() -> RestServer.getProvince(player)).thenReturn(7);
      when(settlements.requiresFoundingName(7)).thenReturn(true);
      if (name.equals("faction")) {
        assertTrue(run(name, "setcapital"));
        Said.part(player, "Name required");
      }
      names
          .when(() -> DisplayNameGate.check(player, NameOperation.SETTLEMENT_FOUND, "Capital"))
          .thenReturn(DisplayNameGate.Result.NEEDS_CONFIRM);
      assertTrue(run(name, "setcapital", "Capital"));
      verify(map, never()).claimForCapital(any(), any(), anyInt(), anyBoolean());
      names
          .when(() -> DisplayNameGate.check(player, NameOperation.SETTLEMENT_FOUND, "Capital"))
          .thenReturn(DisplayNameGate.Result.OK);
      Faction foreign = mock(Faction.class);
      when(foreign.getId()).thenReturn("foreign");
      factions.when(() -> FactionManager.getByProvince(7)).thenReturn(foreign);
      assertTrue(run(name, "setcapital", "Capital"));
      Said.part(player, "owned by another faction");
      factions.when(() -> FactionManager.getByProvince(7)).thenReturn(null);
      when(faction.getProvinces()).thenReturn(List.of(1));
      assertTrue(run(name, "setcapital", "Capital"));
      Said.part(player, "doesn't own this province");
      when(faction.getProvinces()).thenReturn(List.of());
      assertTrue(run(name, "setcapital", "Capital"));
      verify(map).claimForCapital(player, faction, 7, true);
      when(faction.ownsProvince(7)).thenReturn(true);
      var denied = CapitalResult.fail(Reply.finished("Settlement unavailable"));
      when(settlements.validateFactionCapital(player, 7, "Capital")).thenReturn(denied);
      when(settlements.resolveGuildCapital(player, guild, 7, "Capital")).thenReturn(denied);
      assertTrue(run(name, "setcapital", "Capital"));
      Said.told(player, "Settlement unavailable");
      var success = CapitalResult.ok(Reply.finished("Capital founded"));
      when(settlements.validateFactionCapital(player, 7, "Capital")).thenReturn(success);
      when(settlements.resolveGuildCapital(player, guild, 7, "Capital")).thenReturn(success);
      try (MockedStatic<CapitalMovePrompt> prompt = mockStatic(CapitalMovePrompt.class)) {
        assertTrue(run(name, "setcapital", "Capital"));
        if (name.equals("faction"))
          prompt.verify(
              () -> CapitalMovePrompt.applyFactionCapitalMove(player, faction, 7, "Capital"));
        else {
          verify(guild).setCapital(7);
          verify(player).playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        }
      }
    }
  }

  @Test
  void anExistingCapitalIsRenamedOrMovedThroughTheConfirmationPrompt() {
    var settlements = mock(SettlementHandler.class);
    when(faction.getSettlementHandler()).thenReturn(settlements);
    when(faction.ownsProvince(7)).thenReturn(true);
    when(faction.hasCapital()).thenReturn(true);
    when(faction.getCapital()).thenReturn(7);
    when(settlements.validateFactionCapital(eq(player), eq(7), nullable(String.class)))
        .thenReturn(CapitalResult.ok(Reply.finished("valid")));
    try (MockedStatic<RestServer> rest = mockStatic(RestServer.class);
        MockedStatic<DisplayNameGate> names = mockStatic(DisplayNameGate.class);
        MockedStatic<CapitalMovePrompt> prompt = mockStatic(CapitalMovePrompt.class)) {
      rest.when(() -> RestServer.getProvince(player)).thenReturn(7);
      assertTrue(run("faction", "setcapital"));
      Said.part(player, "already set here");
      when(settlements.rename(7, "Capital", true)).thenReturn(CapitalResult.fail(Reply.finished("Duplicate name")));
      assertTrue(run("faction", "setcapital", "Capital"));
      Said.told(player, "Duplicate name");
      when(settlements.rename(7, "Capital", true)).thenReturn(CapitalResult.ok(Reply.finished("Renamed")));
      assertTrue(run("faction", "setcapital", "Capital"));
      prompt.verify(() -> CapitalMovePrompt.begin(player, faction, 7, "Capital", true));
      when(faction.getCapital()).thenReturn(1);
      assertTrue(run("faction", "setcapital", "Capital"));
      prompt.verify(() -> CapitalMovePrompt.begin(player, faction, 7, "Capital", false));
    }
  }

  @Test
  void aGuildLeaderRenamesTheirCapitalInPlace() {
    guildLeader();
    var settlements = mock(SettlementHandler.class);
    when(faction.getSettlementHandler()).thenReturn(settlements);
    when(guild.getCapital()).thenReturn(7);
    try (MockedStatic<RestServer> rest = mockStatic(RestServer.class);
        MockedStatic<DisplayNameGate> names = mockStatic(DisplayNameGate.class)) {
      rest.when(() -> RestServer.getProvince(player)).thenReturn(7);
      names
          .when(() -> DisplayNameGate.check(player, NameOperation.SETTLEMENT_FOUND, "Vardsmeer"))
          .thenReturn(DisplayNameGate.Result.NEEDS_CONFIRM);
      assertTrue(run("guild", "setcapital", "Vardsmeer"));
      verify(settlements, never()).renameGuildCapital(any(), anyInt(), any(), anyBoolean());
      names
          .when(() -> DisplayNameGate.check(player, NameOperation.SETTLEMENT_FOUND, "Vardsmeer"))
          .thenReturn(DisplayNameGate.Result.OK);
      when(settlements.renameGuildCapital(guild, 7, "Vardsmeer", false))
          .thenReturn(CapitalResult.fail(Reply.finished("Shared")));
      assertTrue(run("guild", "setcapital", "Vardsmeer"));
      Said.told(player, "Shared");
      verify(player, never()).playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
      when(settlements.renameGuildCapital(guild, 7, "Vardsmeer", false))
          .thenReturn(CapitalResult.ok(Reply.finished("Renamed")));
      assertTrue(run("guild", "setcapital", "Vardsmeer"));
      Said.told(player, "Renamed");
      verify(player).playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
      verify(map, never()).claimForCapital(any(), any(), anyInt(), anyBoolean());
      verify(guild, never()).setCapital(anyInt());
    }
  }

  private boolean run(CommandSender sender, String commandName, String... args) {
    Command command = mock(Command.class);
    when(command.getName()).thenReturn(commandName);
    return commands.onCommand(sender, command, commandName, args);
  }

  @Test
  void administratorGuildBankGrantsValidateTheGuildAmountAndLedger() {
    CommandSender console = mock(CommandSender.class);
    assertTrue(run(console, "faction", "addguildbank", "merchants", "10"));
    Said.part(console, "do not have access");
    when(console.hasPermission(Permissions.Permission_Admin)).thenReturn(true);
    assertTrue(run(console, "faction", "addguildbank"));
    Said.part(console, "Usage:");
    assertTrue(run(console, "faction", "addguildbank", "missing", "10"));
    Said.part(console, "No guild by the id missing");
    assertTrue(run(console, "faction", "addguildbank", "merchants", "NaN"));
    Said.parts(2, console, "Usage:");
    assertTrue(run(console, "faction", "addguildbank", "merchants", "10"));
    Said.part(console, "does not have a bank");
    Bank bank = mock(Bank.class);
    when(guild.getBank()).thenReturn(bank);
    when(bank.getWealth()).thenReturn(10.0);
    try (MockedStatic<GuildBankGrant> grant = mockStatic(GuildBankGrant.class)) {
      assertTrue(run(console, "faction", "addguildbank", "merchants", "10"));
      Said.parts(2, console, "does not have a bank");
    }
    try (var treasury = mockStatic(net.tfminecraft.simplefactions.economy.TreasuryActions.class)) {
      treasury.when(() -> net.tfminecraft.simplefactions.economy.TreasuryActions.grant(guild, 10.0)).thenReturn(true);
      assertTrue(run(console, "faction", "addguildbank", "merchants", "10"));
      treasury.verify(() -> net.tfminecraft.simplefactions.economy.TreasuryActions.grant(guild, 10.0));
      Said.part(console, "New balance:");
    }
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "vehicle transfer fort",
        "vehicle transfer",
        "transfervehicle fort",
        "transfervehicle",
        "vehicle take",
        "vehicle give Alice",
        "vehicle give",
        "vehicle handover Alice",
        "vehicle handover",
        "vehicle maintenance pay",
        "vehicle maintenance pay bank",
        "vehicle disable",
        "vehicle cancel"
      })
  void vehicleCommandsRouteEachActionAndOptionalTarget(String command) {
    String[] args = command.split(" ");
    try (MockedStatic<VehicleFactionCommands> vehicles = mockStatic(VehicleFactionCommands.class)) {
      assertTrue(run("faction", args));
      if (command.endsWith("disable") || command.endsWith("cancel"))
        vehicles.verify(() -> VehicleFactionCommands.disarm(player));
      else if (command.contains("transfer"))
        vehicles.verify(
            () ->
                VehicleFactionCommands.armTransfer(
                    player, command.endsWith("fort") ? "fort" : null));
      else if (command.endsWith("take"))
        vehicles.verify(() -> VehicleFactionCommands.armTake(player));
      else if (command.contains("give"))
        vehicles.verify(
            () ->
                VehicleFactionCommands.armGive(player, command.endsWith("Alice") ? "Alice" : null));
      else if (command.contains("handover"))
        vehicles.verify(
            () ->
                VehicleFactionCommands.armHandover(
                    player, command.endsWith("Alice") ? "Alice" : null));
      else
        vehicles.verify(
            () ->
                VehicleFactionCommands.armMaintenancePay(
                    player, command.endsWith("bank") ? PaymentSource.BANK : PaymentSource.POUCH));
    }
  }

  @Test
  void vehicleUsageAndFindingValidateTheLeaderAndInstallation() {
    assertTrue(run("faction", "vehicle"));
    Said.told(player, VehicleMaintenanceMessages.vehicleUsage());
    assertTrue(run("faction", "vehicle", "maintenance"));
    Said.told(player, VehicleMaintenanceMessages.payUsage());
    factions.when(() -> FactionManager.getByLeader("Leader")).thenReturn(null);
    assertTrue(run("faction", "findvehicles", "fort"));
    Said.told(player, VehicleFindMessages.notLeader());
    try (MockedStatic<VehicleFindMessages> finds = mockStatic(VehicleFindMessages.class)) {
      finds.when(VehicleFindMessages::notLeader).thenCallRealMethod();
      assertTrue(run("faction", "findvehicles", "personal"));
      finds.verify(() -> VehicleFindMessages.sendPersonalVehicles(player));
      assertTrue(run("faction", "findvehicles", "pool"));
      finds.verify(() -> VehicleFindMessages.sendPoolVehicles(any(), any()), never());

    }

    factions.when(() -> FactionManager.getByLeader("Leader")).thenReturn(faction);
    assertTrue(run("faction", "findvehicles"));
    Said.told(player, VehicleFindMessages.usage());
    try (MockedStatic<VehicleFindMessages> finds = mockStatic(VehicleFindMessages.class)) {
      finds.when(VehicleFindMessages::unknownInstallation).thenCallRealMethod();
      finds
          .when(() -> VehicleFindMessages.resolveInstallation(installations, "missing"))
          .thenCallRealMethod();
      finds
          .when(() -> VehicleFindMessages.resolveInstallation(installations, "fort"))
          .thenCallRealMethod();
      assertTrue(run("faction", "findvehicles", "PeRsOnAl"));
      finds.verify(() -> VehicleFindMessages.sendPersonalVehicles(player));
      assertTrue(run("faction", "findvehicles", "PoOl"));
      finds.verify(() -> VehicleFindMessages.sendPoolVehicles(player, faction.getId()));
      assertTrue(run("faction", "findvehicles", "missing"));
      Said.told(player, VehicleFindMessages.unknownInstallation());
      Installation fort = installations.getById("fort");
      assertTrue(run("faction", "findvehicles", "fort"));
      finds.verify(() -> VehicleFindMessages.sendInstallationVehicles(player, fort));
      assertTrue(run("faction", "findvehicles", "INSTALLATION:fort"));
      finds.verify(() -> VehicleFindMessages.sendInstallationVehicles(player, fort), times(2));
    }
  }

  @Test
  void guildCapitalIsUnavailableWhenProvincesAreDisabled() {
    Cache.provincesEnabled = false;
    assertTrue(run("guild", "setcapital"));
    Said.refused(player, "Provinces are disabled on this server");
    verify(guild, never()).setCapital(anyInt());
  }

  @Test
  void installationMenusAndUnknownIdsPreserveThePendingConfirmation() {
    assertTrue(run("faction", "construct"));
    Said.part(player, "Usage:");
    assertTrue(run("faction", "deconstruct"));
    verify(registered.installationView).installationsView(null, player, faction, true);
    assertTrue(run("faction", "deconstruct", "missing"));
    Said.part(player, "No installation with id");
    assertTrue(run("faction", "upgrade"));
    Said.part(player, "upgrade <installation id>");
    assertTrue(run("faction", "upgrade", "missing"));
    Said.parts(2, player, "No installation with id");
    var construction = mock(InstallationConstruction.class);
    when(construction.getId()).thenReturn("pending");
    when(installations.getPendingConstruction()).thenReturn(construction);
    assertTrue(run("faction", "deconstruct", "pending"));
    assertSame(faction, registered.confirming.get(player));
    assertInstanceOf(ConfirmHolder.class, player.getOpenInventory().getTopInventory().getHolder());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "claim",
        "unclaim",
        "construct fort Capital",
        "deconstruct fort",
        "upgrade fort",
        "setbank",
        "setbanner",
        "setcapital",
        "setcolour 1,2,3"
      })
  void factionLeadershipIsRequiredForTerritoryAndAppearanceActions(String command) {
    factions.when(() -> FactionManager.getByLeader("Leader")).thenReturn(null);
    assertTrue(run("faction", command.split(" ")));
    Said.part(player, "leader");
    verifyNoInteractions(map);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "setbank",
        "setbanner",
        "setcapital",
        "setcolour 1,2,3",
        "invite Alice",
        "kick Alice"
      })
  void guildLeadershipIsRequiredForGuildManagement(String command) {
    assertTrue(run("guild", command.split(" ")));
    Said.part(player, "leader");
    verify(guild, never()).setBank(any());
    verify(guild, never()).setBanner(any());
  }

  @Test
  void unclaimRejectsExtraArgumentsWithoutPassingANullFactionToTheMap() {
    try (MockedStatic<RestServer> rest = mockStatic(RestServer.class)) {
      rest.when(() -> RestServer.getProvince(player)).thenReturn(7);
      assertFalse(run("faction", "unclaim", "realm", "extra"));
      verifyNoInteractions(map);
      Said.part(player, "command format");
    }
  }

  @Test
  void settingPowerForAMissingFactionReportsTheId() {
    admin();
    assertFalse(run("faction", "setpower", "missing", "2.5"));
    Said.refused(player, "No faction by the id missing");
  }

  @Test
  void aPlayerWithoutACharacterIsAStrangerToEveryCommand() {
    Player stranger = gui.player("Stranger");
    when(stranger.getName()).thenReturn(null);
    Command guildCommand = mock(Command.class);
    when(guildCommand.getName()).thenReturn("guild");
    assertTrue(commands.onCommand(stranger, guildCommand, "guild", new String[] {"menu"}));
    assertTrue(commands.onCommand(stranger, guildCommand, "guild", new String[] {"join", "merchants"}));
    Said.times(2, stranger, CommandManager.NO_CHARACTER);
    verify(guild, never()).consumeInvite(any());
  }

  @Test
  void staffWithoutACharacterCannotFoundARealm() {
    Player staff = gui.player("Staff");
    when(staff.getName()).thenReturn(null);
    when(staff.hasPermission(Permissions.Permission_Admin)).thenReturn(true);
    Command factionCommand = mock(Command.class);
    when(factionCommand.getName()).thenReturn("faction");
    try (MockedStatic<DisplayNameGate> names = mockStatic(DisplayNameGate.class);
        MockedConstruction<Faction> created = mockConstruction(Faction.class)) {
      names.when(() -> DisplayNameGate.check(any(), any(), anyString())).thenReturn(DisplayNameGate.Result.OK);
      assertTrue(commands.onCommand(staff, factionCommand, "faction", new String[] {"create", "New_Realm"}));
      assertTrue(created.constructed().isEmpty());
    }
    Said.told(staff, CommandManager.NO_CHARACTER);
  }

  @ParameterizedTest
  @ValueSource(strings = {"faction", "guild"})
  void invitingAPlayerWithoutACharacterIsRefused(String name) {
    if (name.equals("guild")) guildLeader();
    else member();
    Player alice = gui.player("Alice");
    when(alice.getName()).thenReturn(null);
    try (MockedStatic<Members> characters = mockStatic(Members.class, CALLS_REAL_METHODS)) {
      characters.when(() -> Members.resolveOnline(player, "Alice")).thenReturn(alice);
      assertTrue(run(name, "invite", "Alice"));
    }
    Said.refused(player, "That player has not chosen a character yet");
    verify(faction, never()).invite(any());
    verify(guild, never()).invite(any());
  }

  @Test
  void quarantineCommandsAreRoutedBeforeAnyPlayerCheck() {
    CommandSender console = mock(CommandSender.class);
    when(console.hasPermission(Permissions.Permission_Admin)).thenReturn(true);
    try (MockedStatic<net.tfminecraft.simplefactions.migration.QuarantineCommands> quarantine =
        mockStatic(net.tfminecraft.simplefactions.migration.QuarantineCommands.class, CALLS_REAL_METHODS)) {
      quarantine
          .when(() -> net.tfminecraft.simplefactions.migration.QuarantineCommands.handle(eq(console), any()))
          .thenReturn(true);
      assertTrue(run(console, "faction", "admin", "quarantine", "list"));
      quarantine.verify(() -> net.tfminecraft.simplefactions.migration.QuarantineCommands.handle(eq(console), any()));
    }
  }

  @Test
  void multiWordCharacterNamesAreJoined() {
    assertEquals("Ada Lovelace", CommandManager.rest(new String[] {"kick", "Ada", "Lovelace"}, 1));
    assertEquals("", CommandManager.rest(new String[] {"kick"}, 1));
  }

  private boolean run(String commandName, String... args) {
    Command command = mock(Command.class);
    when(command.getName()).thenReturn(commandName);
    return commands.onCommand(player, command, commandName, args);
  }

  @Test
  void factionInvitationsRequireLeadershipCapacityAndAnUnalignedInvitee() {
    assertTrue(run("faction", "invite", "Lady", "Alice"));
    Said.part(player, "need to have a faction");
    member();
    when(faction.getLeader()).thenReturn("Other");
    assertTrue(run("faction", "invite", "Lady", "Alice"));
    Said.part(player, "Only the leader");
    when(faction.getLeader()).thenReturn("Leader");
    int oldMaximum = Cache.maxMembers;
    try (MockedStatic<Members> characters = mockStatic(Members.class, CALLS_REAL_METHODS)) {
      assertTrue(run("faction", "invite", "Lady", "Alice"));
      verify(faction, never()).invite(anyString());
      Player alice = gui.player("Alice");
      characters.when(() -> Members.resolveOnline(player, "Lady Alice")).thenReturn(alice);
      when(faction.isMember("Alice")).thenReturn(true);
      assertTrue(run("faction", "invite", "Lady", "Alice"));
      Said.part(player, "already a member");
      when(faction.isMember("Alice")).thenReturn(false);
      Faction other = mock(Faction.class);
      factions.when(() -> FactionManager.getByMember("Alice")).thenReturn(other);
      assertTrue(run("faction", "invite", "Lady", "Alice"));
      Said.part(player, "member of another faction");
      factions.when(() -> FactionManager.getByMember("Alice")).thenReturn(null);
      Cache.maxMembers = 2;
      assertTrue(run("faction", "invite", "Lady", "Alice"));
      Said.part(player, "maximum amount");
      Cache.maxMembers = 3;
      assertTrue(run("faction", "invite", "Lady", "Alice"));
      verify(faction).invite("Alice");
      Said.told(alice, "Leader invited you to Realm");
      Said.told(alice, "[Accept]  [Decline]");
      assertEquals(
          List.of("/faction join realm", "/faction decline realm"), Said.commands(Said.messages(alice).get(1).component()));
    } finally {
      Cache.maxMembers = oldMaximum;
    }
  }

  @Test
  void guildInvitationsRejectSelfDuplicatesAndProtectedMemberships() {
    guildLeader();
    when(guild.isLeader(player)).thenReturn(false);
    assertTrue(run("guild", "invite", "Lady", "Alice"));
    Said.part(player, "Only the guild leader");
    when(guild.isLeader(player)).thenReturn(true);
    when(guild.isBase()).thenReturn(true);
    assertTrue(run("guild", "invite", "Lady", "Alice"));
    Said.part(player, "use /faction invite");
    when(guild.isBase()).thenReturn(false);
    try (MockedStatic<Members> characters = mockStatic(Members.class, CALLS_REAL_METHODS)) {
      assertTrue(run("guild", "invite", "Lady", "Alice"));
      verify(guild, never()).invite(anyString());
      characters.when(() -> Members.resolveOnline(player, "Lady Alice")).thenReturn(player);
      assertTrue(run("guild", "invite", "Lady", "Alice"));
      Said.part(player, "Cannot invite yourself");
      Player alice = gui.player("Alice");
      characters.when(() -> Members.resolveOnline(player, "Lady Alice")).thenReturn(alice);
      when(guild.isInvited("Alice")).thenReturn(true);
      assertTrue(run("guild", "invite", "Lady", "Alice"));
      Said.part(player, "already invited");
      when(guild.isInvited("Alice")).thenReturn(false);
      when(guild.isMember("Alice")).thenReturn(true);
      assertTrue(run("guild", "invite", "Lady", "Alice"));
      Said.part(player, "already a member");
      when(guild.isMember("Alice")).thenReturn(false);
      Guild other = mock(Guild.class);
      Faction foreign = mock(Faction.class);
      when(other.getFaction()).thenReturn(foreign);
      factions.when(() -> FactionManager.getGuildByMember("Alice")).thenReturn(other);
      assertTrue(run("guild", "invite", "Lady", "Alice"));
      Said.part(player, "in another faction");
      when(other.getFaction()).thenReturn(faction);
      assertTrue(run("guild", "invite", "Lady", "Alice"));
      Said.part(player, "in the same faction");
      when(other.isBase()).thenReturn(true);
      when(other.isLeader("Alice")).thenReturn(true);
      assertTrue(run("guild", "invite", "Lady", "Alice"));
      Said.part(player, "leader of the faction, cannot invite");
      when(other.isLeader("Alice")).thenReturn(false);
      assertTrue(run("guild", "invite", "Lady", "Alice"));
      verify(guild).invite("Alice");
      Said.worked(player, "Invited Alice");
      Said.told(alice, "Leader invited you to the guild Merchants");
      Said.told(alice, "[Accept]  [Decline]");
      assertEquals(
          List.of("/guild join merchants", "/guild decline merchants"),
          Said.commands(Said.messages(alice).get(1).component()));
    }
  }

  @Test
  void closedBordersBlockOutsideGuildInvitesButAllowTheFactionLeader() {
    guildLeader();
    when(faction.hasFactionRule(Rules.CLOSED_BORDERS)).thenReturn(true);
    Player alice = gui.player("Alice");
    try (MockedStatic<Members> characters = mockStatic(Members.class, CALLS_REAL_METHODS)) {
      characters.when(() -> Members.resolveOnline(player, "Alice")).thenReturn(alice);
      assertTrue(run("guild", "invite", "Alice"));
      Said.part(player, "closed borders");
      verify(guild, never()).invite("Alice");
      when(faction.isLeader("Leader")).thenReturn(true);
      assertTrue(run("guild", "invite", "Alice"));
      verify(guild).invite("Alice");
    }
  }

  @Test
  void guildAppointAndLeadAreHandledByLeaderlessGuilds() {
    try (MockedStatic<net.tfminecraft.simplefactions.guild.LeaderlessGuilds> leaderless =
        mockStatic(net.tfminecraft.simplefactions.guild.LeaderlessGuilds.class)) {
      leaderless.when(() -> net.tfminecraft.simplefactions.guild.LeaderlessGuilds.handles(anyString(), any()))
          .thenCallRealMethod();
      leaderless.when(() -> net.tfminecraft.simplefactions.guild.LeaderlessGuilds.handle(eq(player), any()))
          .thenReturn(true);
      assertTrue(run("guild", "appoint", "smiths", "Alice"));
      assertTrue(run("guild", "lead", "smiths"));
      leaderless.verify(() -> net.tfminecraft.simplefactions.guild.LeaderlessGuilds.handle(eq(player), any()),
          times(2));
    }
  }

  @Test
  void forceLeaderFillsALeaderlessGuildWithALivingRealmMember() {
    admin();
    when(guild.isBase()).thenReturn(false);
    when(guild.isLeaderless()).thenReturn(true);
    when(guild.getFaction()).thenReturn(faction);
    when(faction.getMembers()).thenReturn(new ArrayList<>(List.of("Leader", "Alice", "Ghost")));
    when(faction.getName()).thenReturn("Realm");
    when(guild.getName()).thenReturn("Merchants");
    CharacterInfo alive = new CharacterInfo(new CharacterRef(UUID.randomUUID(), UUID.randomUUID()), "Alice",
        CharacterStatus.ALIVE, null, java.util.Set.of(), 0, null);
    try (MockedStatic<Members> members = mockStatic(Members.class, CALLS_REAL_METHODS);
        MockedStatic<net.tfminecraft.simplefactions.guild.LeaderlessGuilds> leaderless =
            mockStatic(net.tfminecraft.simplefactions.guild.LeaderlessGuilds.class)) {
      members.when(() -> Members.info("Alice")).thenReturn(Optional.of(alive));
      members.when(() -> Members.display("Alice")).thenReturn("Alice");
      leaderless.when(() -> net.tfminecraft.simplefactions.guild.LeaderlessGuilds.handles(anyString(), any()))
          .thenReturn(false);
      assertTrue(run("guild", "forceleader", "merchants", "Ghost"));
      Said.refused(player, "No living member of Realm by that name");
      assertTrue(run("guild", "forceleader", "merchants", "Nobody"));
      Said.times(2, player, "No living member of Realm by that name");
      factions.when(() -> FactionManager.getGuildByLeader("Alice")).thenReturn(guild);
      assertTrue(run("guild", "forceleader", "merchants", "Alice"));
      Said.refused(player, "Alice already leads a guild");
      factions.when(() -> FactionManager.getGuildByLeader("Alice")).thenReturn(null);
      leaderless.when(() -> net.tfminecraft.simplefactions.guild.LeaderlessGuilds.fill(guild, "Alice")).thenReturn(Reply.finished("Not saved"));
      assertTrue(run("guild", "forceleader", "merchants", "Alice"));
      Said.told(player, "Not saved");
      leaderless.when(() -> net.tfminecraft.simplefactions.guild.LeaderlessGuilds.fill(guild, "Alice")).thenReturn(null);
      assertTrue(run("guild", "forceleader", "merchants", "Alice"));
      Said.told(player, "Alice now leads Merchants");
    }
  }
}
