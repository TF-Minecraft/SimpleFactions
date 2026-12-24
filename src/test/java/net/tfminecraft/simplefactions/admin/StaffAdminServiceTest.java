package net.tfminecraft.simplefactions.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.economy.TreasuryTopology;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.MemberDepartures;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.installation.InstallationConstruction;
import net.tfminecraft.simplefactions.installation.InstallationKind;
import net.tfminecraft.simplefactions.installation.handler.ConstructResult;
import net.tfminecraft.simplefactions.installation.handler.InstallationHandler;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.map.MapSystem;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.objects.Bank;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.handler.GuildHandler;
import net.tfminecraft.simplefactions.objects.handler.ProvinceHandler;
import net.tfminecraft.simplefactions.settlement.Settlement;
import net.tfminecraft.simplefactions.settlement.handler.CapitalResult;
import net.tfminecraft.simplefactions.settlement.handler.SettlementHandler;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.utils.RandomRGB;
import net.tfminecraft.tlibs.character.CharacterSession;

class StaffAdminServiceTest {
	private static final String NEEDS_CHARACTER = "Play a character to move a capital: the treasury records who made the change.";

	private MockedStatic<Members> members;
	private MockedStatic<FactionManager> factions;
	private MockedStatic<RandomRGB> colours;
	private MockedStatic<MemberDepartures> departures;
	private Faction faction;
	private GuildHandler guilds;
	private Guild base;
	private Guild smiths;
	private SettlementHandler settlements;
	private ProvinceHandler provinces;
	private InstallationHandler installations;
	private MapSystem map;
	private Player staff;

	@BeforeEach
	void setUp() {
		members = mockStatic(Members.class, CALLS_REAL_METHODS);
		factions = mockStatic(FactionManager.class, CALLS_REAL_METHODS);
		colours = mockStatic(RandomRGB.class);
		departures = mockStatic(MemberDepartures.class);
		members.when(() -> Members.display(anyString())).thenAnswer(call -> call.getArgument(0));
		members.when(() -> Members.online(anyString())).thenReturn(Optional.empty());
		faction = mock(Faction.class);
		when(faction.getId()).thenReturn("sunsora");
		when(faction.getName()).thenReturn("Sunsora");
		when(faction.getLeader()).thenReturn("Verena");
		when(faction.getRGB()).thenReturn("10,20,30");
		when(faction.getMembers()).thenReturn(List.of("Verena", "Bob", "Carl"));
		guilds = mock(GuildHandler.class);
		when(faction.getGuildHandler()).thenReturn(guilds);
		base = mock(Guild.class);
		when(base.isBase()).thenReturn(true);
		when(base.getId()).thenReturn("sunsora");
		when(base.getFaction()).thenReturn(faction);
		smiths = mock(Guild.class);
		when(smiths.getId()).thenReturn("smiths");
		when(smiths.getName()).thenReturn("Smiths");
		when(smiths.getFaction()).thenReturn(faction);
		when(smiths.getLeader()).thenReturn("Carl");
		when(smiths.isLeader("Carl")).thenReturn(true);
		when(smiths.getMembers()).thenReturn(List.of("Carl", "Bob"));
		when(smiths.isMember("Carl")).thenReturn(true);
		when(smiths.isMember("Bob")).thenReturn(true);
		when(guilds.getGuilds()).thenReturn(List.of(base, smiths));
		settlements = mock(SettlementHandler.class);
		when(faction.getSettlementHandler()).thenReturn(settlements);
		provinces = mock(ProvinceHandler.class);
		when(faction.getProvinceHandler()).thenReturn(provinces);
		installations = mock(InstallationHandler.class);
		when(faction.getInstallationHandler()).thenReturn(installations);
		map = mock(MapSystem.class);
		factions.when(FactionManager::getMap).thenReturn(map);
		factions.when(() -> FactionManager.getByString("sunsora")).thenReturn(faction);
		factions.when(FactionManager::getCopy).thenReturn(List.of(faction));
		colours.when(() -> RandomRGB.isFree(anyString())).thenReturn(true);
		staff = mock(Player.class);
		members.when(() -> Members.session(staff)).thenReturn(Optional.of(mock(CharacterSession.class)));
	}

	@AfterEach
	void tearDown() {
		departures.close();
		colours.close();
		factions.close();
		members.close();
	}

	private static Settlement settlement(String id, String name, int province) {
		Settlement settlement = mock(Settlement.class);
		when(settlement.getId()).thenReturn(id);
		when(settlement.getName()).thenReturn(name);
		when(settlement.getCenterProvince()).thenReturn(province);
		return settlement;
	}

	private static InstallationConstruction building(String id, String name, boolean upgrade) {
		InstallationConstruction building = mock(InstallationConstruction.class);
		when(building.getId()).thenReturn(id);
		when(building.getName()).thenReturn(name);
		when(building.getKind()).thenReturn(InstallationKind.PORT);
		when(building.getProvince()).thenReturn(225);
		when(building.isUpgrade()).thenReturn(upgrade);
		return building;
	}

	private static ItemStack item(Material type) {
		ItemStack item = mock(ItemStack.class);
		when(item.getType()).thenReturn(type);
		return item;
	}

	/** One line, which refuses. */
	private static void refused(String text, List<Reply> lines) {
		assertEquals(1, lines.size());
		Said.refusal(text, lines.getFirst());
	}

	/** Exactly these lines, none of them a refusal. */
	private static void done(List<Reply> lines, String... texts) {
		assertEquals(List.of(texts), Said.texts(lines));
		lines.forEach(line -> assertFalse(Said.refuses(line), () -> Said.text(line)));
	}

	@Test
	void namesFollowThePlayerCommandsFormat() {
		assertTrue(StaffAdminService.displayName("Sunsora_Castle").endsWith("Sunsora Castle"));
		assertTrue(StaffAdminService.validName("Sunsora Castle"));
		assertEquals(false, StaffAdminService.validName("!!!"));
	}

	@Test
	void coloursAreCheckedLikeThePlayerCommands() {
		Said.refusal("Invalid format. Use: R,G,B (e.g. 255,0,0)", StaffAdminService.colourProblem("1,2", "1,1,1"));
		Said.refusal("RGB values must be numbers (e.g. 128,128,128)", StaffAdminService.colourProblem("a,b,c", "1,1,1"));
		Said.refusal("Each RGB value must be between 0 and 255", StaffAdminService.colourProblem("1,2,300", "1,1,1"));
		Said.refusal("0,0,0 is reserved for unclaimed land; pick another colour", StaffAdminService.colourProblem("0,0,0", "1,1,1"));
		colours.when(() -> RandomRGB.sameRGB("5,5,5", "1,1,1")).thenReturn(false);
		colours.when(() -> RandomRGB.isFree("5,5,5")).thenReturn(false);
		Said.refusal("That colour is already used", StaffAdminService.colourProblem("5,5,5", "1,1,1"));
		colours.when(() -> RandomRGB.sameRGB("5,5,5", "5,5,5")).thenReturn(true);
		assertNull(StaffAdminService.colourProblem("5,5,5", "5,5,5"));
		colours.when(() -> RandomRGB.isFree("6,6,6")).thenReturn(true);
		assertNull(StaffAdminService.colourProblem("6,6,6", "1,1,1"));
	}

	@Test
	void onlyBannersCount() {
		assertEquals(false, StaffAdminService.isBanner(null));
		assertEquals(false, StaffAdminService.isBanner(item(Material.STONE)));
		assertEquals(false, StaffAdminService.isBanner(item(Material.FLOWER_BANNER_PATTERN)));
		assertTrue(StaffAdminService.isBanner(item(Material.RED_BANNER)));
	}

	@Test
	void infoShowsCapitalSettlementsGuildsAndBank() {
		Settlement capital = settlement("research_tower", "Research Tower", 395);
		Settlement port = settlement("port", "Port", 393);
		when(faction.hasCapital()).thenReturn(true);
		when(faction.getCapital()).thenReturn(395);
		when(faction.getCapitalMoves()).thenReturn(2);
		when(faction.getProvinces()).thenReturn(List.of(395, 393));
		when(faction.getCulture()).thenReturn("Elven");
		when(settlements.getByProvince(395)).thenReturn(capital);
		when(settlements.getAll()).thenReturn(List.of(capital, port));
		Bank bank = mock(Bank.class);
		when(bank.getWealth()).thenReturn(12.5);
		when(faction.getBank()).thenReturn(bank);
		when(installations.getAll()).thenReturn(List.of(
				new Installation("Sunray_Railway", "Sunray Railway", InstallationKind.TRAIN_STATION, 228, 4768, 3425, 0L, 2)));
		InstallationConstruction docks = building("Sunray_Docks", "Sunray Docks", false);
		when(installations.getPendingConstruction()).thenReturn(docks);
		List<Reply> lines = StaffAdminService.info(faction);
		assertEquals("Sunsora (sunsora)", Said.text(lines.get(0)));
		assertEquals("Leader: Verena (Verena)", Said.text(lines.get(1)));
		assertEquals("Members: 3 · Provinces: 2 · Colour: 10,20,30", Said.text(lines.get(2)));
		assertEquals("Culture: Elven · Religion: none · Ruling system: none · Ruler title: none", Said.text(lines.get(3)));
		assertEquals("Capital: province 395, Research Tower (research_tower) · Capital changes made: 2", Said.text(lines.get(4)));
		assertEquals("■ Settlement: Port (port) in province 393", Said.text(lines.get(5)));
		assertEquals("■ Guild: Smiths (smiths) led by Carl (Carl) with 2 members", Said.text(lines.get(6)));
		assertEquals("■ Installation: Sunray Railway (Sunray_Railway) train station level 2 in province 228", Said.text(lines.get(7)));
		assertEquals("■ Building: Sunray Docks (Sunray_Docks) port in province 225", Said.text(lines.get(8)));
		assertEquals("Bank: 12.50d", Said.text(lines.get(9)));
		when(docks.isUpgrade()).thenReturn(true);
		assertEquals("■ Upgrading: Sunray Docks (Sunray_Docks) port in province 225", Said.text(StaffAdminService.info(faction).get(8)));
	}

	@Test
	void infoCopesWithNoCapitalNoLeaderAndNoBank() {
		when(faction.getLeader()).thenReturn("");
		when(faction.getReligion()).thenReturn(" ");
		when(faction.getProvinces()).thenReturn(List.of());
		when(settlements.getAll()).thenReturn(List.of());
		List<Reply> lines = StaffAdminService.info(faction);
		assertEquals("Leader: nobody", Said.text(lines.get(1)));
		assertEquals("Capital: none · Capital changes made: 0", Said.text(lines.get(4)));
		assertEquals("Bank: none", Said.text(lines.get(lines.size() - 1)));
		when(faction.hasCapital()).thenReturn(true);
		when(faction.getCapital()).thenReturn(7);
		when(faction.getLeader()).thenReturn(null);
		lines = StaffAdminService.info(faction);
		assertEquals("Leader: nobody", Said.text(lines.get(1)));
		assertEquals("Capital: province 7 · Capital changes made: 0", Said.text(lines.get(4)));
	}

	@Test
	void whoFindsTheRealmAndGuildOfACharacter() {
		members.when(() -> Members.find(List.of("Verena", "Bob", "Carl"), "carl")).thenReturn("Carl");
		done(StaffAdminService.who("carl"), "Carl (Carl) is in Sunsora (sunsora), guild Smiths (smiths) as its leader");
		members.when(() -> Members.find(List.of("Verena", "Bob", "Carl"), "bob")).thenReturn("Bob");
		done(StaffAdminService.who("bob"), "Bob (Bob) is in Sunsora (sunsora), guild Smiths (smiths)");
		members.when(() -> Members.find(List.of("Verena", "Bob", "Carl"), "verena")).thenReturn("Verena");
		done(StaffAdminService.who("verena"), "Verena (Verena) is in Sunsora (sunsora) and leads it");
		members.when(() -> Members.find(List.of("Verena", "Bob", "Carl"), "nobody")).thenReturn(null);
		refused("No faction member matches nobody", StaffAdminService.who("nobody"));
	}

	@Test
	void renameKeepsTheIdAndRedrawsTheMap() {
		refused("Invalid faction name", StaffAdminService.rename(faction, "???"));
		verify(faction, never()).setName(anyString());
		when(faction.getName()).thenReturn("Sunsora", "New Sunsora");
		done(StaffAdminService.rename(faction, "New_Sunsora"), "Renamed faction Sunsora to New Sunsora");
		verify(faction).setName(StaffAdminService.displayName("New_Sunsora"));
		verify(map).enqueue("nation", "10,20,30");
	}

	@Test
	void renameSettlementFindsTheCapitalOrAnId() {
		refused("Sunsora has no settlement capital. /faction admin info sunsora lists them.",
				StaffAdminService.renameSettlement(faction, "capital", "Sunsora Castle"));
		Settlement capital = settlement("research_tower", "Research Tower", 395);
		when(faction.hasCapital()).thenReturn(true);
		when(faction.getCapital()).thenReturn(395);
		when(settlements.getByProvince(395)).thenReturn(capital);
		when(settlements.rename(395, "Sunsora Castle", false)).thenReturn(CapitalResult.ok(Reply.finished("§aRenamed")));
		done(StaffAdminService.renameSettlement(faction, "CAPITAL", "Sunsora Castle"), "Renamed");
		Settlement port = settlement("Port", "Port", 393);
		when(settlements.getAll()).thenReturn(List.of(port, capital));
		done(StaffAdminService.renameSettlement(faction, "Research_Tower", "Sunsora Castle"), "Renamed");
		verify(settlements, never()).rename(393, "Sunsora Castle", false);
		when(settlements.getAll()).thenReturn(List.of(capital));
		refused("Sunsora has no settlement port. /faction admin info sunsora lists them.",
				StaffAdminService.renameSettlement(faction, "port", "Harbour"));
	}

	@Test
	void capitalPreviewRefusesBadProvinces() {
		List<Reply> lines = new ArrayList<>();
		assertNull(StaffAdminService.previewCapital(staff, faction, -2, null, lines));
		refused("Could not resolve your province.", lines);
		lines.clear();
		assertNull(StaffAdminService.previewCapital(staff, faction, 0, null, lines));
		refused("This location has no province!", lines);
		lines.clear();
		assertNull(StaffAdminService.previewCapital(staff, faction, 9, null, lines));
		refused("Sunsora does not own province 9. Give it to them with /faction forceclaim sunsora first.", lines);
		lines.clear();
		when(faction.ownsProvince(395)).thenReturn(true);
		when(faction.hasCapital()).thenReturn(true);
		when(faction.getCapital()).thenReturn(395);
		Settlement capital = settlement("tower", "Tower", 395);
		when(settlements.getByProvince(395)).thenReturn(capital);
		assertNull(StaffAdminService.previewCapital(staff, faction, 395, null, lines));
		refused("Province 395 is already the capital of Sunsora. Rename it with /faction admin renamesettlement sunsora capital <name>", lines);
		lines.clear();
		when(faction.ownsProvince(393)).thenReturn(true);
		when(settlements.validateFactionCapital(staff, 393, null)).thenReturn(CapitalResult.fail(Reply.finished("§cName required")));
		assertNull(StaffAdminService.previewCapital(staff, faction, 393, null, lines));
		assertEquals(List.of("Name required"), Said.texts(lines));
		lines.clear();
		members.when(() -> Members.session(staff)).thenReturn(Optional.empty());
		assertNull(StaffAdminService.previewCapital(staff, faction, 393, null, lines));
		refused(NEEDS_CHARACTER, lines);
	}

	@Test
	void aCapitalWithoutItsSettlementIsFoundedAgainInPlace() {
		List<Reply> lines = new ArrayList<>();
		when(faction.ownsProvince(395)).thenReturn(true);
		when(faction.hasCapital()).thenReturn(true);
		when(faction.getCapital()).thenReturn(395);
		when(settlements.validateFactionCapital(staff, 395, "Sunsora_Castle")).thenReturn(CapitalResult.ok(Reply.finished("ok")));
		// Founding in place needs no character: it does not go through the treasury.
		members.when(() -> Members.session(staff)).thenReturn(Optional.empty());
		StaffAdminService.CapitalMove move = StaffAdminService.previewCapital(staff, faction, 395, "Sunsora_Castle", lines);
		assertEquals(new StaffAdminService.CapitalMove(faction, 395, 395, "Sunsora_Castle"), move);
		assertEquals("Found Sunsora Castle in the capital of Sunsora (province 395)", Said.text(lines.get(0)));
		assertEquals(2, lines.size());
		verify(provinces, never()).previewProvincesLostIfCapitalMoved(395);
		when(settlements.applyFactionCapital(staff, 395, "Sunsora_Castle")).thenReturn(CapitalResult.ok(Reply.finished("§aFounded")));
		done(StaffAdminService.moveCapital(staff, move, 395), "Founded", "Set the capital of Sunsora to province 395");
		verify(faction).setCapital(395);
	}

	@Test
	void capitalPreviewDescribesTheMoveAndAnyLostLand() {
		List<Reply> lines = new ArrayList<>();
		when(faction.ownsProvince(393)).thenReturn(true);
		when(faction.hasCapital()).thenReturn(true);
		when(faction.getCapital()).thenReturn(395);
		when(settlements.validateFactionCapital(staff, 393, "Sunsora_Castle")).thenReturn(CapitalResult.ok(Reply.finished("ok")));
		when(provinces.previewProvincesLostIfCapitalMoved(393)).thenReturn(List.of(12));
		StaffAdminService.CapitalMove move = StaffAdminService.previewCapital(staff, faction, 393, "Sunsora_Castle", lines);
		assertEquals(new StaffAdminService.CapitalMove(faction, 395, 393, "Sunsora_Castle"), move);
		assertEquals("Move the capital of Sunsora from province 395 to province 393 (new settlement Sunsora Castle)", Said.text(lines.get(0)));
		assertEquals("Sunsora would lose provinces cut off from the new capital: [12]", Said.text(lines.get(1)));
		assertEquals(3, lines.size());

		lines.clear();
		Settlement port = settlement("port", "Port", 393);
		when(settlements.getByProvince(393)).thenReturn(port);
		when(settlements.validateFactionCapital(staff, 393, null)).thenReturn(CapitalResult.ok(Reply.finished("ok")));
		when(provinces.previewProvincesLostIfCapitalMoved(393)).thenReturn(List.of());
		assertEquals(new StaffAdminService.CapitalMove(faction, 395, 393, null),
				StaffAdminService.previewCapital(staff, faction, 393, null, lines));
		assertEquals("Move the capital of Sunsora from province 395 to province 393 (Port)", Said.text(lines.get(0)));
		assertEquals(2, lines.size());

		lines.clear();
		when(faction.hasCapital()).thenReturn(false);
		when(faction.getCapital()).thenReturn(-1);
		when(settlements.validateFactionCapital(staff, 393, "Ignored")).thenReturn(CapitalResult.ok(Reply.finished("ok")));
		assertEquals(new StaffAdminService.CapitalMove(faction, -1, 393, null),
				StaffAdminService.previewCapital(staff, faction, 393, "Ignored", lines));
		assertEquals("Move the capital of Sunsora from nowhere to province 393 (Port)", Said.text(lines.get(0)));
	}

	@Test
	void capitalMoveChecksNothingChangedSincePreview() {
		StaffAdminService.CapitalMove move = new StaffAdminService.CapitalMove(faction, 395, 393, null);
		when(faction.getCapital()).thenReturn(395);
		String gone = "That faction no longer exists. Nothing changed.";
		// Deleted, then refounded under the same id with the same capital: the new faction is left alone.
		factions.when(() -> FactionManager.getByString("sunsora")).thenReturn(null);
		refused(gone, StaffAdminService.moveCapital(staff, move, 393));
		Faction refounded = mock(Faction.class);
		when(refounded.getCapital()).thenReturn(395);
		factions.when(() -> FactionManager.getByString("sunsora")).thenReturn(refounded);
		refused(gone, StaffAdminService.moveCapital(staff, move, 393));
		verify(refounded, never()).getSettlementHandler();
		factions.when(() -> FactionManager.getByString("sunsora")).thenReturn(faction);
		when(faction.getCapital()).thenReturn(1);
		refused("Their capital changed since the preview. Nothing changed.", StaffAdminService.moveCapital(staff, move, 393));
		when(faction.getCapital()).thenReturn(395);
		refused("Stand in province 393 to confirm. Nothing changed.", StaffAdminService.moveCapital(staff, move, 1));
	}

	@Test
	void aFirstCapitalIsFoundedInPlace() {
		when(faction.getCapital()).thenReturn(-1);
		StaffAdminService.CapitalMove move = new StaffAdminService.CapitalMove(faction, -1, 393, "Sunsora_Castle");
		when(settlements.applyFactionCapital(staff, 393, "Sunsora_Castle")).thenReturn(CapitalResult.fail(Reply.finished("§cNo")));
		assertEquals(List.of("No"), Said.texts(StaffAdminService.moveCapital(staff, move, 393)));
		verify(faction, never()).setCapital(393);
		when(settlements.applyFactionCapital(staff, 393, "Sunsora_Castle")).thenReturn(CapitalResult.ok(Reply.finished("§aFounded")));
		done(StaffAdminService.moveCapital(staff, move, 393), "Founded", "Set the capital of Sunsora to province 393");
		verify(faction).setCapital(393);
		verify(provinces).revalidateClaims();
	}

	@Test
	void anExistingCapitalMovesFreeThroughTheTreasuryWithoutCountingAMove() {
		when(faction.hasCapital()).thenReturn(true);
		when(faction.getCapital()).thenReturn(395);
		StaffAdminService.CapitalMove move = new StaffAdminService.CapitalMove(faction, 395, 393, null);
		try (MockedStatic<TreasuryTopology> topology = mockStatic(TreasuryTopology.class)) {
			topology.when(() -> TreasuryTopology.capital(eq(staff), eq(faction), eq(393), isNull(), eq(false), eq(0.0),
					anyString(), eq(false))).thenReturn(false);
			when(faction.getProvinces()).thenReturn(List.of(395, 393, 12));
			refused("The capital move failed. Nothing changed.", StaffAdminService.moveCapital(staff, move, 393));
			topology.when(() -> TreasuryTopology.capital(eq(staff), eq(faction), eq(393), isNull(), eq(false), eq(0.0),
					anyString(), eq(false))).thenReturn(true);
			when(faction.getProvinces()).thenReturn(List.of(395, 393, 12), List.of(395, 393));
			done(StaffAdminService.moveCapital(staff, move, 393), "Moved the capital of Sunsora to province 393", "Sunsora lost provinces cut off from their realm: [12]");
			when(faction.getProvinces()).thenReturn(List.of(395, 393));
			done(StaffAdminService.moveCapital(staff, move, 393), "Moved the capital of Sunsora to province 393");
			// The character ended between preview and confirm.
			members.when(() -> Members.session(staff)).thenReturn(Optional.empty());
			refused(NEEDS_CHARACTER, StaffAdminService.moveCapital(staff, move, 393));
			topology.verify(() -> TreasuryTopology.capital(eq(staff), eq(faction), eq(393), isNull(), eq(false), eq(0.0),
					anyString(), eq(false)), org.mockito.Mockito.times(3));
		}
	}

	@Test
	void colourBannerAndDetailsChange() {
		refused("Invalid format. Use: R,G,B (e.g. 255,0,0)", StaffAdminService.setColour(faction, "x"));
		verify(faction, never()).setRGB(anyString());
		done(StaffAdminService.setColour(faction, "1,2,3"), "Colour of Sunsora set to 1,2,3");
		verify(faction).setRGB("1,2,3");
		verify(map, org.mockito.Mockito.times(2)).enqueue("nation", "10,20,30");

		refused("Hold the new banner in your main hand", StaffAdminService.setBanner(faction, item(Material.STONE)));
		ItemStack banner = item(Material.BLUE_BANNER);
		done(StaffAdminService.setBanner(faction, banner), "Banner of Sunsora changed");
		verify(faction).setBanner(banner);

		done(StaffAdminService.set(faction, "Culture", "High_Elven"), "Set culture of Sunsora to High Elven");
		verify(faction).setCulture("High Elven");
		StaffAdminService.set(faction, "religion", "Sun");
		verify(faction).setReligion("Sun");
		StaffAdminService.set(faction, "rulingsystem", "Monarchy");
		verify(faction).setGovernment("Monarchy");
		StaffAdminService.set(faction, "rulertitle", "Queen");
		verify(faction).setRulerTitle("Queen");
		refused("Enter a value instead of <culture>.", StaffAdminService.set(faction, "culture", "<culture>"));
		refused("Unknown field motto. Use one of: culture, religion, rulingsystem, rulertitle",
				StaffAdminService.set(faction, "motto", "x"));
	}

	@Test
	void installationIdsListBuiltOnesAndANewConstruction() {
		assertEquals(List.of(), StaffAdminService.installationIds(faction));
		when(installations.getAll()).thenReturn(List.of(
				new Installation("Sunray_Railway", "Sunray Railway", InstallationKind.TRAIN_STATION, 228, 4768, 3425, 0L)));
		InstallationConstruction upgrade = building("Sunray_Railway", "Sunray Railway", true);
		when(installations.getPendingConstruction()).thenReturn(upgrade);
		assertEquals(List.of("Sunray_Railway"), StaffAdminService.installationIds(faction));
		InstallationConstruction docks = building("Sunray_Docks", "Sunray Docks", false);
		when(installations.getPendingConstruction()).thenReturn(docks);
		assertEquals(List.of("Sunray_Railway", "Sunray_Docks"), StaffAdminService.installationIds(faction));
	}

	@Test
	void removeInstallationDeconstructsWhateverTheCaseOfTheId() {
		when(installations.getAll()).thenReturn(List.of(
				new Installation("Sunray_Railway", "Sunray Railway", InstallationKind.TRAIN_STATION, 228, 4768, 3425, 0L)));
		when(installations.deconstruct("Sunray_Railway")).thenReturn(new ConstructResult(true, Reply.finished("§aDeconstructed")));
		done(StaffAdminService.removeInstallation(faction, "sunray_railway"), "Deconstructed");
		verify(installations).deconstruct("Sunray_Railway");
		when(installations.deconstruct("Wunderbar")).thenReturn(ConstructResult.fail(Reply.finished("§cNo installation with id §fWunderbar")));
		refused("No installation with id Wunderbar. /faction admin info sunsora lists them.",
				StaffAdminService.removeInstallation(faction, "Wunderbar"));
	}

	@Test
	void kickRemovesMembersButNotLeaders() {
		members.when(() -> Members.find(faction.getMembers(), "x")).thenReturn(null);
		refused("No member of Sunsora matches x", StaffAdminService.kick(faction, "x"));
		members.when(() -> Members.find(faction.getMembers(), "verena")).thenReturn("Verena");
		refused("Verena leads Sunsora. Replace them with /faction forceleader first.", StaffAdminService.kick(faction, "verena"));
		members.when(() -> Members.find(faction.getMembers(), "carl")).thenReturn("Carl");
		refused("Carl leads the guild Smiths. Replace them with /guild forceleader or delete the guild first.",
				StaffAdminService.kick(faction, "carl"));
		departures.verify(() -> MemberDepartures.leaveRealm(any(), anyString(), anyBoolean()), never());
		members.when(() -> Members.find(faction.getMembers(), "bob")).thenReturn("Bob");
		Player bob = mock(Player.class);
		members.when(() -> Members.online("Bob")).thenReturn(Optional.of(bob));
		done(StaffAdminService.kick(faction, "bob"), "Removed Bob from Sunsora");
		departures.verify(() -> MemberDepartures.leaveRealm(faction, "Bob", false));
		Said.told(bob, "Staff removed you from Sunsora");
		Said.total(1, bob);
	}

	@Test
	void guildInfoShowsMembersSeatAndBank() {
		when(smiths.getRGB()).thenReturn("4,5,6");
		List<Reply> lines = StaffAdminService.guildInfo(smiths);
		assertEquals("Smiths (smiths)", Said.text(lines.get(0)));
		assertEquals("Faction: Sunsora (sunsora)", Said.text(lines.get(1)));
		assertEquals("Leader: Carl (Carl)", Said.text(lines.get(2)));
		assertEquals("Members (2): Carl, Bob", Said.text(lines.get(3)));
		assertEquals("Seat: none · Colour: 4,5,6", Said.text(lines.get(4)));
		assertEquals("Bank: none", Said.text(lines.get(5)));
		when(smiths.hasCapital()).thenReturn(true);
		when(smiths.getCapital()).thenReturn(12);
		Bank bank = mock(Bank.class);
		when(bank.getWealth()).thenReturn(3.0);
		when(smiths.getBank()).thenReturn(bank);
		lines = StaffAdminService.guildInfo(smiths);
		assertEquals("Seat: province 12 · Colour: 4,5,6", Said.text(lines.get(4)));
		assertEquals("Bank: 3.00d", Said.text(lines.get(5)));
		Settlement forge = settlement("forge", "Forge", 12);
		when(settlements.getByProvince(12)).thenReturn(forge);
		assertEquals("Seat: province 12, Forge (forge) · Colour: 4,5,6", Said.text(StaffAdminService.guildInfo(smiths).get(4)));
		when(base.getName()).thenReturn("Sunsora");
		when(base.getMembers()).thenReturn(List.of());
		assertEquals("Faction: Sunsora (sunsora) - its main guild", Said.text(StaffAdminService.guildInfo(base).get(1)));
	}

	@Test
	void guildEditsRefuseTheMainGuild() {
		String refusal = "sunsora is the main guild of Sunsora; use /faction admin %s sunsora instead";
		assertNull(StaffAdminService.baseGuild(smiths, "rename"));
		refused(String.format(refusal, "rename"), StaffAdminService.guildRename(base, "X"));
		refused(String.format(refusal, "setcolour"), StaffAdminService.guildSetColour(base, "1,2,3"));
		refused(String.format(refusal, "setbanner"), StaffAdminService.guildSetBanner(base, item(Material.RED_BANNER)));
		refused(String.format(refusal, "kick"), StaffAdminService.guildKick(base, "Bob"));
	}

	@Test
	void guildRenameColourAndBannerChange() {
		refused("Invalid guild name", StaffAdminService.guildRename(smiths, "!"));
		when(smiths.getName()).thenReturn("Smiths", "Iron Smiths");
		done(StaffAdminService.guildRename(smiths, "Iron_Smiths"), "Renamed guild Smiths to Iron Smiths");
		verify(smiths).setName(StaffAdminService.displayName("Iron_Smiths"));

		when(smiths.getName()).thenReturn("Smiths");
		refused("Each RGB value must be between 0 and 255", StaffAdminService.guildSetColour(smiths, "1,2,999"));
		done(StaffAdminService.guildSetColour(smiths, "1,2,3"), "Colour of Smiths set to 1,2,3");
		verify(smiths).setRGB("1,2,3");

		refused("Hold the new banner in your main hand", StaffAdminService.guildSetBanner(smiths, null));
		ItemStack banner = item(Material.RED_BANNER);
		done(StaffAdminService.guildSetBanner(smiths, banner), "Banner of Smiths changed");
		verify(smiths).setBanner(banner);
	}

	@Test
	void guildKickSendsMembersBackToTheMainGuild() {
		members.when(() -> Members.find(smiths.getMembers(), "x")).thenReturn(null);
		refused("No member of Smiths matches x", StaffAdminService.guildKick(smiths, "x"));
		members.when(() -> Members.find(smiths.getMembers(), "carl")).thenReturn("Carl");
		refused("Carl leads Smiths. Replace them with /guild forceleader first.", StaffAdminService.guildKick(smiths, "carl"));
		departures.verify(() -> MemberDepartures.leaveGuild(any(), anyString()), never());
		members.when(() -> Members.find(smiths.getMembers(), "bob")).thenReturn("Bob");
		done(StaffAdminService.guildKick(smiths, "bob"), "Moved Bob from Smiths to the main guild of Sunsora");
		departures.verify(() -> MemberDepartures.leaveGuild(smiths, "Bob"));
		Player bob = mock(Player.class);
		members.when(() -> Members.online("Bob")).thenReturn(Optional.of(bob));
		StaffAdminService.guildKick(smiths, "bob");
		Said.told(bob, "Staff removed you from Smiths. You are back in the main guild of Sunsora");
		Said.total(1, bob);
	}

	@Test
	void namesAndTypedTextKeepTheirColoursButAreNeverReadAsTags() {
		when(faction.getName()).thenReturn("§x§a§a§b§b§c§c<click:run_command:/op me>Sunsora", "<red>Sun");
		Reply renamed = StaffAdminService.rename(faction, "<red>Sun").getFirst();
		assertEquals("Renamed faction <click:run_command:/op me>Sunsora to <red>Sun", Said.text(renamed));
		assertTrue(renamed.legacy().contains("§x§a§a§b§b§c§c<click"));
		assertEquals(List.of(), Said.commands(renamed.message().component()));
		refused("No faction member matches <red>x", StaffAdminService.who("<red>x"));
	}
}
