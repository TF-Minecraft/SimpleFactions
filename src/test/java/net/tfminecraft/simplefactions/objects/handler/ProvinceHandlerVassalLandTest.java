package net.tfminecraft.simplefactions.objects.handler;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.enums.Terrain;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.installation.handler.InstallationHandler;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.ProvinceManager;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.map.MapSystem;
import net.tfminecraft.simplefactions.map.provinces.Province;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.settlement.handler.SettlementHandler;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.war.civilwar.wartime.CivilWarBorderLock;

/** A vassal's land connects its overlord's realm: claims may border it and the claim check runs through it. */
class ProvinceHandlerVassalLandTest {

	private ProvinceManager manager;
	private SimpleFactions plugin;
	private Faction overlord;
	private Faction vassal;
	private final List<Integer> vassalProvinces = new ArrayList<>();
	private MockedStatic<SimpleFactions> pluginStatic;
	private MockedStatic<FactionManager> factionsStatic;
	private MockedStatic<RelationManager> relationsStatic;
	private MockedStatic<CivilWarBorderLock> lockStatic;

	@BeforeEach
	void setUp() {
		manager = new ProvinceManager();
		plugin = mock(SimpleFactions.class);
		pluginStatic = mockStatic(SimpleFactions.class);
		pluginStatic.when(SimpleFactions::getInstance).thenReturn(plugin);
		when(plugin.getProvinceManager()).thenReturn(manager);
		factionsStatic = mockStatic(FactionManager.class);
		factionsStatic.when(FactionManager::getMap).thenReturn(mock(MapSystem.class));
		relationsStatic = mockStatic(RelationManager.class);
		lockStatic = mockStatic(CivilWarBorderLock.class);
		overlord = faction("crown");
		vassal = faction("march");
		when(vassal.getProvinces()).thenReturn(vassalProvinces);
		relationsStatic.when(() -> RelationManager.getSubjects(overlord)).thenReturn(List.of(vassal));
	}

	@AfterEach
	void tearDown() {
		lockStatic.close();
		relationsStatic.close();
		factionsStatic.close();
		pluginStatic.close();
	}

	@Test
	void anOverlordMayClaimNextToItsVassalsConnectedLand() {
		load(Map.of(1, Terrain.PLAINS, 2, Terrain.PLAINS, 3, Terrain.PLAINS));
		link(1, 2); link(2, 3);
		vassalProvinces.add(2);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1));

		assertTrue(handler.canClaim(3, false));
		assertNull(handler.getClaimDeniedReason(3, false));
	}

	@Test
	void withoutTheVassalTheSameProvinceIsOutOfReach() {
		load(Map.of(1, Terrain.PLAINS, 2, Terrain.PLAINS, 3, Terrain.PLAINS));
		link(1, 2); link(2, 3);
		relationsStatic.when(() -> RelationManager.getSubjects(overlord)).thenReturn(List.of());
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1));

		assertFalse(handler.canClaim(3, false));
		Said.refusal("This province does not border your realm or your vassals' land.", handler.getClaimDeniedReason(3, false));
	}

	@Test
	void vassalLandAwayFromTheOverlordsCapitalAnchorsClaimsToo() {
		load(Map.of(1, Terrain.PLAINS, 5, Terrain.PLAINS, 6, Terrain.PLAINS));
		link(5, 6);
		vassalProvinces.add(5);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1));

		assertTrue(handler.canClaim(6, false));
		assertNull(handler.getClaimDeniedReason(6, false));
	}

	@Test
	void ownLandJoinedOnlyToADistantVassalStaysClaimed() {
		load(Map.of(1, Terrain.PLAINS, 5, Terrain.PLAINS, 6, Terrain.PLAINS, 7, Terrain.PLAINS));
		link(5, 6);
		vassalProvinces.add(5);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1, 6, 7));

		handler.revalidateClaims();

		assertEquals(List.of(1, 6), handler.getProvinces());
		assertEquals(Set.of(1, 6), handler.previewLegalProvinces(List.of(1, 6)));
	}

	@Test
	void aLandlockedOverlordCannotSailFromADistantVassalsCapital() {
		// 1 is inland; the vassal's capital 5 and its island 7 share the sea 20, which also touches 8.
		load(Map.of(1, Terrain.PLAINS, 5, Terrain.PLAINS, 7, Terrain.PLAINS, 8, Terrain.PLAINS,
				20, Terrain.SEA));
		link(5, 20); link(7, 20); link(8, 20);
		vassalProvinces.add(5);
		vassalProvinces.add(7);
		when(vassal.getCapital()).thenReturn(5);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1));

		assertFalse(handler.canClaim(8, false));
		assertFalse(handler.canClaim(8, true));
		assertFalse(handler.canClaimAny(List.of(8)));
		Said.refusal("This province must be connected to your realm by land or by sea.", handler.getClaimDeniedReason(8, true));
	}

	@Test
	void ownLandOverseasFromADistantVassalIsDroppedOnRevalidation() {
		// The overlord took 8 by sailing from its vassal's coast 5, which does not touch its capital 1.
		load(Map.of(1, Terrain.PLAINS, 5, Terrain.PLAINS, 8, Terrain.PLAINS, 9, Terrain.PLAINS,
				20, Terrain.SEA));
		link(5, 20); link(8, 20); link(8, 9);
		vassalProvinces.add(5);
		when(vassal.getCapital()).thenReturn(5);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1, 8, 9));

		assertEquals(Set.of(1), handler.previewLegalProvinces(List.of(1, 8, 9)));
		handler.revalidateClaims();

		assertEquals(List.of(1), handler.getProvinces());
	}

	@Test
	void vassalLandJoinedToTheCapitalByLandOpensTheSea() {
		// The vassal's coast 2 touches the capital 1, so the sea 20 it borders is the realm's sea.
		load(Map.of(1, Terrain.PLAINS, 2, Terrain.PLAINS, 8, Terrain.PLAINS, 20, Terrain.SEA,
				21, Terrain.SEA));
		link(1, 2); link(2, 20); link(20, 21); link(21, 8);
		vassalProvinces.add(2);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1));

		assertTrue(handler.canClaim(8, false));
		assertTrue(handler.canClaimAny(List.of(8)));
		assertEquals(Set.of(1, 8), handler.previewLegalProvinces(List.of(1, 8)));
	}

	@Test
	void aVassalsOverseasLandDoesNotSetSailEvenInSeaMode() {
		load(Map.of(1, Terrain.PLAINS, 5, Terrain.PLAINS, 7, Terrain.PLAINS, 8, Terrain.PLAINS,
				20, Terrain.SEA));
		link(7, 20); link(8, 20);
		vassalProvinces.add(5);
		vassalProvinces.add(7);
		when(vassal.getCapital()).thenReturn(5);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1));

		assertFalse(handler.canClaim(8, false));
		assertFalse(handler.canClaim(8, true));
	}

	@Test
	void aVassalsShoreProvinceStillAnchorsClaimsAlongItByLand() {
		// Once the vassal holds the shore 7, the overlord may claim land next to it.
		load(Map.of(1, Terrain.PLAINS, 7, Terrain.PLAINS, 8, Terrain.PLAINS, 20, Terrain.SEA));
		link(7, 20); link(7, 8);
		vassalProvinces.add(7);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1));

		assertTrue(handler.canClaim(8, false));
	}

	@Test
	void withoutTheVassalItsDistantLandIsOutOfReachAgain() {
		load(Map.of(1, Terrain.PLAINS, 5, Terrain.PLAINS, 6, Terrain.PLAINS, 7, Terrain.PLAINS));
		link(5, 6); link(6, 7);
		vassalProvinces.add(5);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1, 6));
		ProvinceHandler.Connection before = handler.connection();

		assertTrue(handler.canClaim(7, false));
		relationsStatic.when(() -> RelationManager.getSubjects(overlord)).thenReturn(List.of());
		handler.dropCutOffSince(before);

		assertEquals(List.of(1), handler.getProvinces());
		assertFalse(handler.canClaim(6, false));
	}

	@Test
	void aRealmWithoutASeatedCapitalOnlyClaimsFromItsOwnLand() {
		load(Map.of(1, Terrain.PLAINS, 2, Terrain.PLAINS, 3, Terrain.PLAINS));
		link(1, 2); link(2, 3);
		vassalProvinces.add(2);
		ProvinceHandler handler = new ProvinceHandler(overlord, -1, List.of(1));

		assertFalse(handler.canClaim(3, false));
		assertTrue(handler.canClaim(2, false));
	}

	@Test
	void landBeyondAVassalStaysConnectedButThePreviewOnlyListsOwnLand() {
		load(Map.of(1, Terrain.PLAINS, 2, Terrain.PLAINS, 3, Terrain.PLAINS));
		link(1, 2); link(2, 3);
		vassalProvinces.add(2);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1, 3));

		handler.revalidateClaims();

		assertEquals(List.of(1, 3), handler.getProvinces());
		assertEquals(Set.of(1, 3), handler.previewLegalProvinces(List.of(1, 3)));
		assertEquals(new ProvinceHandler.Connection(Set.of(1, 3), Set.of()), handler.connection());
	}

	@Test
	void subVassalsCarryTheConnectionAndALoopOfSubjectsEnds() {
		load(Map.of(1, Terrain.PLAINS, 2, Terrain.PLAINS, 3, Terrain.PLAINS));
		link(1, 2); link(2, 3);
		Faction subVassal = faction("hamlet");
		when(subVassal.getProvinces()).thenReturn(List.of(2));
		relationsStatic.when(() -> RelationManager.getSubjects(vassal)).thenReturn(List.of(subVassal));
		relationsStatic.when(() -> RelationManager.getSubjects(subVassal)).thenReturn(List.of(vassal));
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1, 3));

		handler.revalidateClaims();

		assertEquals(List.of(1, 3), handler.getProvinces());
	}

	@Test
	void aGuildRelocationCheckAlsoRunsThroughVassalLand() {
		load(Map.of(1, Terrain.PLAINS, 2, Terrain.PLAINS, 3, Terrain.PLAINS, 4, Terrain.PLAINS,
				8, Terrain.PLAINS));
		link(1, 2); link(2, 3); link(3, 4);
		vassalProvinces.add(2);
		Guild moving = guild(overlord, "moving", 8);
		when(moving.getFaction()).thenReturn(overlord);
		when(overlord.getCapital()).thenReturn(1);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1, 3, 8));

		assertTrue(handler.canClaim(4, false, moving));
	}

	@Test
	void aGuildRelocationCheckIsAnchoredByADistantVassal() {
		load(Map.of(1, Terrain.PLAINS, 5, Terrain.PLAINS, 6, Terrain.PLAINS, 7, Terrain.PLAINS,
				8, Terrain.PLAINS));
		link(5, 6); link(6, 7);
		vassalProvinces.add(5);
		Guild moving = guild(overlord, "moving", 8);
		when(moving.getFaction()).thenReturn(overlord);
		when(overlord.getCapital()).thenReturn(1);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1, 6, 8));

		assertTrue(handler.canClaim(7, false, moving));
	}

	@Test
	void aRelocationCheckWithoutASeatedCapitalIgnoresVassalAnchors() {
		load(Map.of(1, Terrain.PLAINS, 5, Terrain.PLAINS, 6, Terrain.PLAINS, 9, Terrain.PLAINS));
		link(5, 6);
		vassalProvinces.add(5);
		Guild moving = guild(overlord, "moving", 9);
		when(moving.getFaction()).thenReturn(overlord);
		when(overlord.getCapital()).thenReturn(1);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(9));

		assertFalse(handler.canClaim(6, false, moving));
	}

	@Test
	void aRelocationCheckCannotSailFromADistantVassalsCapital() {
		load(Map.of(1, Terrain.PLAINS, 5, Terrain.PLAINS, 8, Terrain.PLAINS, 9, Terrain.PLAINS,
				20, Terrain.SEA));
		link(5, 20); link(8, 20);
		vassalProvinces.add(5);
		when(vassal.getCapital()).thenReturn(5);
		Guild moving = guild(overlord, "moving", 9);
		when(moving.getFaction()).thenReturn(overlord);
		when(overlord.getCapital()).thenReturn(1);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1, 9));

		assertFalse(handler.canClaim(8, false, moving));
		assertFalse(handler.canClaim(8, true, moving));
	}

	@Test
	void aRelocationCheckSailsFromTheCapitalsCoast() {
		load(Map.of(1, Terrain.PLAINS, 8, Terrain.PLAINS, 9, Terrain.PLAINS, 20, Terrain.SEA,
				21, Terrain.SEA));
		link(1, 20); link(20, 21); link(21, 8);
		Guild moving = guild(overlord, "moving", 9);
		when(moving.getFaction()).thenReturn(overlord);
		when(overlord.getCapital()).thenReturn(1);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1, 9));

		assertTrue(handler.canClaim(8, false, moving));
	}

	@Test
	void aRelocationCheckWithoutASeatedCapitalSailsOnlyInSeaMode() {
		load(Map.of(1, Terrain.PLAINS, 8, Terrain.PLAINS, 9, Terrain.PLAINS, 10, Terrain.PLAINS,
				20, Terrain.SEA));
		link(10, 20); link(20, 8);
		Guild moving = guild(overlord, "moving", 9);
		guild(overlord, "staying", 10);
		when(moving.getFaction()).thenReturn(overlord);
		when(overlord.getCapital()).thenReturn(1);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(9, 10));

		assertFalse(handler.canClaim(8, false, moving));
		assertTrue(handler.canClaim(8, true, moving));
	}

	@Test
	void aGuildCapitalJoinedToVassalLandStaysSeated() {
		// The vassal's capital 5 and its province 7 do not touch; the guild capital 8 touches only 7.
		load(Map.of(1, Terrain.PLAINS, 5, Terrain.PLAINS, 7, Terrain.PLAINS, 8, Terrain.PLAINS));
		link(7, 8);
		vassalProvinces.add(5);
		vassalProvinces.add(7);
		when(vassal.getCapital()).thenReturn(5);
		Guild outpost = guild(overlord, "outpost", 8);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1, 8));

		handler.revalidateClaims();

		assertEquals(List.of(1, 8), handler.getProvinces());
		assertEquals(Set.of(1, 8), handler.previewLegalProvinces(List.of(1, 8)));
		verify(outpost, never()).setCapital(anyInt());
	}

	@Test
	void losingVassalLandDropsOnlyWhatReliedOnIt() {
		load(Map.of(1, Terrain.PLAINS, 2, Terrain.PLAINS, 3, Terrain.PLAINS, 9, Terrain.PLAINS));
		link(1, 2); link(2, 3);
		vassalProvinces.add(2);
		Guild outpost = guild(overlord, "outpost", 3);
		Guild stranded = guild(overlord, "stranded", 9);
		ProvinceHandler handler = new ProvinceHandler(overlord, 1, List.of(1, 3, 9));
		ProvinceHandler.Connection before = handler.connection();

		vassalProvinces.clear();
		handler.dropCutOffSince(before);

		assertEquals(List.of(1, 9), handler.getProvinces());
		verify(outpost).setCapital(-1);
		verify(stranded, never()).setCapital(anyInt());
	}

	@Test
	void liegeConnectionsFollowTheChainOfOverlordsOnce() {
		load(Map.of(1, Terrain.PLAINS));
		Faction emperor = faction("empire");
		ProvinceHandler crown = new ProvinceHandler(overlord, 1, List.of(1));
		ProvinceHandler empire = new ProvinceHandler(emperor, -1, List.of());
		when(overlord.getProvinceHandler()).thenReturn(crown);
		when(emperor.getProvinceHandler()).thenReturn(empire);
		overlordOf(vassal, overlord);
		overlordOf(overlord, emperor);
		overlordOf(emperor, overlord);

		Map<Faction, ProvinceHandler.Connection> lieges = ProvinceHandler.liegeConnections(vassal);

		assertEquals(List.of(overlord, emperor), new ArrayList<>(lieges.keySet()));
		assertEquals(Set.of(1), lieges.get(overlord).provinces());

		overlordOf(emperor, vassal);
		assertEquals(List.of(overlord, emperor), new ArrayList<>(ProvinceHandler.liegeConnections(vassal).keySet()));
	}

	@Test
	void liegeConnectionsNeedAFactionAndALoadedMap() {
		assertTrue(ProvinceHandler.liegeConnections(null).isEmpty());
		when(plugin.getProvinceManager()).thenReturn(null);
		assertTrue(ProvinceHandler.liegeConnections(vassal).isEmpty());
		pluginStatic.when(SimpleFactions::getInstance).thenReturn(null);
		assertTrue(ProvinceHandler.liegeConnections(vassal).isEmpty());
	}

	@Test
	void aLiegeInACivilWarKeepsItsFrozenBorders() {
		load(Map.of(1, Terrain.PLAINS, 2, Terrain.PLAINS, 3, Terrain.PLAINS));
		link(1, 2); link(2, 3);
		vassalProvinces.add(2);
		ProvinceHandler crown = new ProvinceHandler(overlord, 1, List.of(1, 3));
		when(overlord.getProvinceHandler()).thenReturn(crown);
		Map<Faction, ProvinceHandler.Connection> lieges = Map.of(overlord, crown.connection());
		vassalProvinces.clear();

		lockStatic.when(() -> CivilWarBorderLock.isLocked(overlord)).thenReturn(true);
		ProvinceHandler.dropCutOff(lieges);
		assertEquals(List.of(1, 3), crown.getProvinces());

		lockStatic.when(() -> CivilWarBorderLock.isLocked(overlord)).thenReturn(false);
		ProvinceHandler.dropCutOff(lieges);
		assertEquals(List.of(1), crown.getProvinces());
	}

	private void overlordOf(Faction subject, Faction liege) {
		String id = liege.getId();
		relationsStatic.when(() -> RelationManager.getOverlord(subject)).thenReturn(id);
		factionsStatic.when(() -> FactionManager.getByString(id)).thenReturn(liege);
	}

	private Faction faction(String id) {
		Faction faction = mock(Faction.class);
		when(faction.getId()).thenReturn(id);
		when(faction.getGuildHandler()).thenReturn(new GuildHandler(faction));
		when(faction.getSettlementHandler()).thenReturn(mock(SettlementHandler.class));
		when(faction.getInstallationHandler()).thenReturn(mock(InstallationHandler.class));
		when(faction.getRGB()).thenReturn("1,2,3");
		return faction;
	}

	private Guild guild(Faction owner, String id, int capital) {
		Guild guild = mock(Guild.class);
		when(guild.getId()).thenReturn(id);
		when(guild.hasCapital()).thenReturn(true);
		when(guild.getCapital()).thenReturn(capital);
		owner.getGuildHandler().addGuild(guild);
		return guild;
	}

	private void load(Map<Integer, Terrain> terrain) {
		Map<Integer, Province> provinces = new HashMap<>();
		terrain.forEach((id, type) -> provinces.put(id, new Province(id, type.name(), 50)));
		manager.start(provinces);
	}

	private void link(int a, int b) {
		manager.get(a).addNeighbour(b);
		manager.get(b).addNeighbour(a);
	}
}
