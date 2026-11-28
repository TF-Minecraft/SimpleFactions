package net.tfminecraft.simplefactions.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.installation.InstallationTransferService;
import net.tfminecraft.simplefactions.loaders.TitleLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.managers.RequestManager;
import net.tfminecraft.simplefactions.managers.TitleManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.handler.ProvinceHandler;
import net.tfminecraft.simplefactions.objects.request.CedeRequest;
import net.tfminecraft.simplefactions.objects.request.Request;
import net.tfminecraft.simplefactions.tiers.CountyLand;
import net.tfminecraft.simplefactions.tiers.Title;
import net.tfminecraft.simplefactions.war.civilwar.wartime.CivilWarBorderLock;

class CedeServiceTest {
	private MockedStatic<FactionManager> factions;
	private MockedStatic<RelationManager> relations;
	private MockedStatic<RequestManager> requests;
	private MockedStatic<Members> members;
	private MockedStatic<CivilWarBorderLock> lock;
	private MockedStatic<TitleManager> titles;
	private MockedStatic<TitleLoader> titleLoader;
	private MockedStatic<CountyLand> county;
	private MockedStatic<InstallationTransferService> transfer;
	private MapSystem map;
	private Faction vassal;
	private Faction overlord;
	private ProvinceHandler vassalLand;
	private ProvinceHandler overlordLand;
	private Player vassalLeader;
	private Player overlordLeader;

	@BeforeEach
	void setUp() {
		factions = mockStatic(FactionManager.class);
		relations = mockStatic(RelationManager.class);
		requests = mockStatic(RequestManager.class);
		members = mockStatic(Members.class);
		lock = mockStatic(CivilWarBorderLock.class);
		titles = mockStatic(TitleManager.class);
		titleLoader = mockStatic(TitleLoader.class);
		county = mockStatic(CountyLand.class);
		transfer = mockStatic(InstallationTransferService.class);
		map = mock(MapSystem.class);
		factions.when(FactionManager::getMap).thenReturn(map);

		vassal = faction("march", "March", "vassal-key", List.of(1, 5, 6));
		overlord = faction("crown", "Crown", "crown-key", List.of(9));
		vassalLand = vassal.getProvinceHandler();
		overlordLand = overlord.getProvinceHandler();
		when(vassal.getCapital()).thenReturn(1);
		when(vassal.ownsProvince(5)).thenReturn(true);
		when(vassal.ownsProvince(1)).thenReturn(true);
		when(overlord.getPrestige()).thenReturn(100.0);
		relations.when(() -> RelationManager.getOverlord(vassal)).thenReturn("crown");
		relations.when(() -> RelationManager.isOverlord(vassal, overlord)).thenReturn(true);
		titles.when(() -> TitleManager.getClaimCost(overlord)).thenReturn(10.0);
		county.when(CountyLand::claimCap).thenReturn(4);
		when(overlordLand.previewLegalProvinces(List.of(9, 5))).thenReturn(Set.of(9, 5));
		when(vassalLand.previewLegalProvinces(List.of(1, 6))).thenReturn(Set.of(1, 6));
		vassalLeader = mock(Player.class);
		overlordLeader = mock(Player.class);
		members.when(() -> Members.player("crown-key")).thenReturn(overlordLeader);
		members.when(() -> Members.key(overlordLeader)).thenReturn("crown-key");
		factions.when(() -> FactionManager.getByLeader("crown-key")).thenReturn(overlord);
		factions.when(() -> FactionManager.getByString("crown")).thenReturn(overlord);
		factions.when(() -> FactionManager.getByString("march")).thenReturn(vassal);
	}

	@AfterEach
	void tearDown() {
		transfer.close();
		county.close();
		titleLoader.close();
		titles.close();
		lock.close();
		members.close();
		requests.close();
		relations.close();
		factions.close();
	}

	@Test
	void aConnectedProvinceThatLeavesTheVassalWholeCanBeCeded() {
		assertNull(CedeService.problem(vassal, overlord, 5));
	}

	@Test
	void onlyAVassalCanCedeAndOnlyToItsOverlord() {
		assertEquals(CedeService.NOT_A_VASSAL, CedeService.problem(vassal, null, 5));
		relations.when(() -> RelationManager.isOverlord(vassal, overlord)).thenReturn(false);
		assertEquals(CedeService.NOT_A_VASSAL, CedeService.problem(vassal, overlord, 5));
	}

	@Test
	void theVassalMustOwnTheProvinceAndKeepItsCapital() {
		assertEquals("§cMarch §cdoes not own this province!", CedeService.problem(vassal, overlord, 0));
		assertEquals("§cMarch §cdoes not own this province!", CedeService.problem(vassal, overlord, 7));
		assertEquals("§cA capital cannot be ceded.", CedeService.problem(vassal, overlord, 1));
	}

	@Test
	void aCivilWarOnEitherSideFreezesTheBorders() {
		lock.when(() -> CivilWarBorderLock.isLocked(overlord)).thenReturn(true);
		assertEquals("§cBorders are frozen by a civil war; land cannot change hands.",
				CedeService.problem(vassal, overlord, 5));
		lock.when(() -> CivilWarBorderLock.isLocked(vassal)).thenReturn(true);
		assertEquals("§cBorders are frozen by a civil war; land cannot change hands.",
				CedeService.problem(vassal, overlord, 5));
	}

	@Test
	void theOverlordNeedsThePrestigeAndCountyRoomOfAClaim() {
		when(overlord.getPrestige()).thenReturn(4.0);
		assertEquals("§cCrown §cneeds at least §f10.0§c prestige to hold another province §7(currently 4.0)",
				CedeService.problem(vassal, overlord, 5));

		when(overlord.getPrestige()).thenReturn(100.0);
		county.when(() -> CountyLand.mustFormCounty(overlord)).thenReturn(true);
		assertEquals("§cCrown §chas 4 connected untitled provinces and must form a county first!",
				CedeService.problem(vassal, overlord, 5));

		titleLoader.when(() -> TitleLoader.getByProvince(5)).thenReturn(mock(Title.class));
		assertNull(CedeService.problem(vassal, overlord, 5));
	}

	@Test
	void theVassalMayNotCedeAProvinceThatDissolvesATitleInItsRealm() {
		Title county = mock(Title.class);
		when(county.getName()).thenReturn("Eastmarch");
		titleLoader.when(() -> TitleLoader.getByProvince(5)).thenReturn(county);
		assertNull(CedeService.problem(vassal, overlord, 5));

		// The realm's titles include a subject's, which the same check can dissolve.
		titles.when(() -> TitleManager.getProvinces(vassal)).thenReturn(new ArrayList<>(List.of(1, 5, 6)));
		titles.when(() -> TitleManager.getTitles(vassal)).thenReturn(List.of(county));
		when(county.canBeHeld(vassal, List.of(1, 6), List.of(county))).thenReturn(true);
		assertNull(CedeService.problem(vassal, overlord, 5));

		when(county.canBeHeld(vassal, List.of(1, 6), List.of(county))).thenReturn(false);
		assertEquals("§cCeding province 5 §cwould cost March §cthe title Eastmarch§c.",
				CedeService.problem(vassal, overlord, 5));
	}

	@Test
	void theProvinceMustConnectToTheOverlordsRealm() {
		when(overlordLand.previewLegalProvinces(List.of(9, 5))).thenReturn(Set.of(9));
		assertEquals("§cProvince 5 §cdoes not connect to Crown§c's realm.", CedeService.problem(vassal, overlord, 5));
	}

	@Test
	void theVassalMayNotCutItsOwnLandOffFromItsCapital() {
		when(vassalLand.previewLegalProvinces(List.of(1, 6))).thenReturn(Set.of(1));
		assertEquals("§cCeding province 5 §cwould cut provinces [6] §coff from March§c's capital.",
				CedeService.problem(vassal, overlord, 5));
	}

	@Test
	void aRefusedOfferNeverReachesTheOverlord() {
		CedeService.request(vassalLeader, vassal, 1);
		verify(vassalLeader).sendMessage("§cA capital cannot be ceded.");
		requests.verify(() -> RequestManager.addRequest(any(), any(), any()), never());
	}

	@Test
	void theOverlordsLeaderMustBeOnlineAndFree() {
		members.when(() -> Members.player("crown-key")).thenReturn(null);
		CedeService.request(vassalLeader, vassal, 5);
		verify(vassalLeader).sendMessage("§cThe leader of Crown §cis not online");

		members.when(() -> Members.player("crown-key")).thenReturn(overlordLeader);
		requests.when(() -> RequestManager.hasRequest(overlordLeader)).thenReturn(true);
		CedeService.request(vassalLeader, vassal, 5);
		verify(vassalLeader).sendMessage("§cThe target is already considering another request.");
		verify(overlordLeader, never()).sendMessage(anyString());
		requests.verify(() -> RequestManager.addRequest(any(), any(), any()), never());
	}

	@Test
	void anOfferAsksTheOverlordsLeader() {
		CedeService.request(vassalLeader, vassal, 5);

		verify(overlordLeader).sendMessage("March §7offers to cede province §f5 §7to you");
		verify(overlordLeader).sendMessage("§7Type §a/faction accept §7to accept");
		verify(vassalLeader).sendMessage("§aOffered province 5 §ato Crown");
		ArgumentCaptor<Request> offer = ArgumentCaptor.forClass(Request.class);
		requests.verify(() -> RequestManager.addRequest(eq(vassalLeader), eq(overlordLeader), offer.capture()));
		CedeRequest cede = (CedeRequest) offer.getValue();
		assertSame(vassal, cede.getVassal());
		assertSame(overlord, cede.getOverlord());
		assertEquals(5, cede.getProvince());
	}

	@Test
	void acceptingIgnoresOtherRequests() {
		requests.when(() -> RequestManager.getRequest(overlordLeader)).thenReturn(mock(Request.class));
		CedeService.accept(overlordLeader);
		verify(overlordLeader, never()).sendMessage(anyString());
	}

	@Test
	void anOfferGoesStaleWhenTheLeaderOrEitherFactionChanges() {
		offer();
		factions.when(() -> FactionManager.getByString("march")).thenReturn(null);
		CedeService.accept(overlordLeader);
		factions.when(() -> FactionManager.getByString("march")).thenReturn(vassal);
		factions.when(() -> FactionManager.getByString("crown")).thenReturn(mock(Faction.class));
		CedeService.accept(overlordLeader);
		factions.when(() -> FactionManager.getByString("crown")).thenReturn(overlord);
		factions.when(() -> FactionManager.getByLeader("crown-key")).thenReturn(null);
		CedeService.accept(overlordLeader);

		verify(overlordLeader, org.mockito.Mockito.times(3)).sendMessage(CedeService.NO_LONGER_VALID);
		verify(map, never()).unclaim(any(), any(), anyInt());
	}

	@Test
	void acceptingRechecksTheRules() {
		offer();
		when(vassal.ownsProvince(5)).thenReturn(false);

		CedeService.accept(overlordLeader);

		verify(overlordLeader).sendMessage("§cMarch §cdoes not own this province!");
		verify(overlord, never()).addProvince(anyInt());
	}

	@Test
	void acceptingMovesTheProvinceToTheOverlordBeforeTheVassalLetsGo() {
		offer();
		members.when(() -> Members.player("vassal-key")).thenReturn(vassalLeader);

		CedeService.accept(overlordLeader);

		transfer.verify(() -> InstallationTransferService.transfer(vassal, overlord, 5));
		InOrder order = inOrder(overlord, map);
		order.verify(overlord).addProvince(5);
		order.verify(map).unclaim(null, vassal, 5);
		verify(overlordLeader).sendMessage("§aProvince 5 §ais now part of Crown");
		verify(vassalLeader).sendMessage("Crown §aaccepted province 5");

		members.when(() -> Members.player("vassal-key")).thenReturn(null);
		CedeService.accept(overlordLeader);
		verify(overlord, org.mockito.Mockito.times(2)).addProvince(5);
	}

	private void offer() {
		CedeRequest request = new CedeRequest(vassal, overlord, 5);
		requests.when(() -> RequestManager.getRequest(overlordLeader)).thenReturn(request);
	}

	private static Faction faction(String id, String name, String leader, List<Integer> provinces) {
		Faction faction = mock(Faction.class);
		ProvinceHandler land = mock(ProvinceHandler.class);
		when(faction.getId()).thenReturn(id);
		when(faction.getName()).thenReturn(name);
		when(faction.getLeader()).thenReturn(leader);
		when(faction.getProvinces()).thenReturn(new ArrayList<>(provinces));
		when(faction.getProvinceHandler()).thenReturn(land);
		return faction;
	}
}
