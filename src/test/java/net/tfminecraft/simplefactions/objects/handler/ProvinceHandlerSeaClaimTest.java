package net.tfminecraft.simplefactions.objects.handler;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.enums.Terrain;
import net.tfminecraft.simplefactions.managers.ProvinceManager;
import net.tfminecraft.simplefactions.map.provinces.Province;
import net.tfminecraft.simplefactions.objects.Faction;

class ProvinceHandlerSeaClaimTest {
	private ProvinceManager provinceManager;
	private MockedStatic<SimpleFactions> pluginStatic;

	@BeforeEach
	void setUp() {
		provinceManager = new ProvinceManager();
		pluginStatic = mockStatic(SimpleFactions.class);
		SimpleFactions plugin = mock(SimpleFactions.class);
		pluginStatic.when(SimpleFactions::getInstance).thenReturn(plugin);
		when(plugin.getProvinceManager()).thenReturn(provinceManager);
	}

	@AfterEach
	void tearDown() {
		pluginStatic.close();
	}

	@Test
	void capitalCanClaimAcrossOneSeaTile() {
		Province capital = land(1);
		Province sea = sea(2);
		Province target = land(3);
		link(capital, sea);
		link(sea, target);
		load(capital, sea, target);

		ProvinceHandler handler = handler(1, 1);

		assertTrue(handler.canClaim(3, false));
	}

	@Test
	void landConnectedCoastCanClaimAcrossOneSeaTile() {
		Province capital = land(1);
		Province coast = land(2);
		Province sea = sea(3);
		Province target = land(4);
		link(capital, coast);
		link(coast, sea);
		link(sea, target);
		load(capital, coast, sea, target);

		ProvinceHandler handler = handler(1, 1, 2);

		assertTrue(handler.canClaim(4, false));
		assertNull(handler.getClaimDeniedReason(4, false));
	}

	@Test
	void seaCrossingCanFollowMultipleTiles() {
		Province capital = land(1);
		Province coast = land(2);
		Province nearSea = sea(3);
		Province farSea = sea(4);
		Province target = land(5);
		link(capital, coast);
		link(coast, nearSea);
		link(nearSea, farSea);
		link(farSea, target);
		load(capital, coast, nearSea, farSea, target);

		ProvinceHandler handler = handler(1, 1, 2);

		assertTrue(handler.canClaim(5, false));
		assertNull(handler.getClaimDeniedReason(5, false));
	}

	@Test
	void disconnectedHoldingCannotCrossSea() {
		Province capital = land(1);
		Province inland = land(2);
		Province holding = land(5);
		Province sea = sea(6);
		Province target = land(7);
		link(capital, inland);
		link(holding, sea);
		link(sea, target);
		load(capital, inland, holding, sea, target);

		ProvinceHandler handler = handler(1, 1, 2, 5);

		assertFalse(handler.canClaim(7, false));
	}

	@Test
	void waterBridgeStillWorksFromAnyOwnedProvince() {
		Province capital = land(1);
		Province coast = land(2);
		Province water = new Province(3, Terrain.WATER.name(), 0);
		Province target = land(4);
		link(capital, coast);
		link(coast, water);
		link(water, target);
		load(capital, coast, water, target);

		ProvinceHandler handler = handler(1, 1, 2);

		assertTrue(handler.canClaim(4, false));
	}

	@Test
	void noCapitalCannotCrossSea() {
		Province owned = land(1);
		Province sea = sea(2);
		Province target = land(3);
		link(owned, sea);
		link(sea, target);
		load(owned, sea, target);

		ProvinceHandler handler = handler(-1, 1);

		assertFalse(handler.canClaim(3, false));
	}

	@Test
	void seaRouteCannotCrossUnownedLand() {
		Province capital = land(1);
		Province nearSea = sea(2);
		Province barrier = land(3);
		Province farSea = sea(4);
		Province target = land(5);
		link(capital, nearSea);
		link(nearSea, barrier);
		link(barrier, farSea);
		link(farSea, target);
		load(capital, nearSea, barrier, farSea, target);

		ProvinceHandler handler = handler(1, 1);
		assertFalse(handler.canClaim(5, false));
		assertNotNull(handler.getClaimDeniedReason(5, false));
	}

	@Test
	void cyclicSeaRouteThroughWaterKeepsOverseasClaimsLegal() {
		Province capital = land(1);
		Province nearSea = sea(2);
		Province water = new Province(3, Terrain.WATER.name(), 0);
		Province farSea = sea(4);
		Province coast = land(5);
		Province inland = land(6);
		Province loop = sea(7);
		link(capital, nearSea);
		link(nearSea, water);
		link(water, farSea);
		link(nearSea, loop);
		link(loop, water);
		link(farSea, coast);
		link(coast, inland);
		load(capital, nearSea, water, farSea, coast, inland, loop);

		ProvinceHandler handler = handler(1, 1);
		assertTrue(handler.canClaim(5, false));
		ProvinceHandler owned = handler(1, 1, 5, 6);
		org.junit.jupiter.api.Assertions.assertEquals(java.util.Set.of(1, 5, 6),
				owned.previewLegalProvinces(List.of(1, 5, 6)));
	}

	@Test
	void canClaimAnyAcceptsTargetsBorderingByLandOrSea() {
		Province capital = land(1);
		Province neighbour = land(2);
		Province sea = sea(3);
		Province overseas = land(4);
		Province far = land(5);
		link(capital, neighbour);
		link(capital, sea);
		link(sea, overseas);
		link(overseas, far);
		load(capital, neighbour, sea, overseas, far);

		ProvinceHandler handler = handler(1, 1);

		assertTrue(handler.canClaimAny(List.of(5, 2)));
		assertTrue(handler.canClaimAny(List.of(5, 4)));
		assertFalse(handler.canClaimAny(List.of(5)));
	}

	@Test
	void canClaimAnyMatchesCanClaimForEveryTarget() {
		Province capital = land(1);
		Province inland = land(2);
		Province holding = land(5);
		Province sea = sea(6);
		Province target = land(7);
		link(capital, inland);
		link(holding, sea);
		link(sea, target);
		load(capital, inland, holding, sea, target);

		ProvinceHandler handler = handler(1, 1, 2, 5);

		for (int id : List.of(1, 2, 5, 7)) {
			org.junit.jupiter.api.Assertions.assertEquals(handler.canClaim(id, true),
					handler.canClaimAny(List.of(id)), "province " + id);
		}
	}

	@Test
	void canClaimAnyAcceptsASeaProvinceTheRealmCanSailTo() {
		Province capital = land(1);
		Province nearSea = sea(2);
		Province midSea = sea(3);
		Province farSea = sea(4);
		link(capital, nearSea);
		link(nearSea, midSea);
		link(midSea, farSea);
		load(capital, nearSea, midSea, farSea);

		ProvinceHandler handler = handler(1, 1);

		assertTrue(handler.canClaim(4, true));
		assertTrue(handler.canClaimAny(List.of(4)));
	}

	@Test
	void anOverseasHoldingDoesNotStartASecondCrossing() {
		// 5 was reached over the capital's sea 2; the sea 4 behind it touches only 5 and 7.
		Province capital = land(1);
		Province nearSea = sea(2);
		Province holding = land(5);
		Province farSea = sea(4);
		Province target = land(7);
		link(capital, nearSea);
		link(nearSea, holding);
		link(holding, farSea);
		link(farSea, target);
		load(capital, nearSea, holding, farSea, target);

		ProvinceHandler handler = handler(1, 1, 5);

		assertFalse(handler.canClaim(7, false));
		assertFalse(handler.canClaim(7, true));
		assertFalse(handler.canClaimAny(List.of(7)));
	}

	@Test
	void seaModeWithoutASeatedCapitalSailsFromOwnedLand() {
		Province owned = land(1);
		Province nearSea = sea(2);
		Province farSea = sea(3);
		Province target = land(4);
		link(owned, nearSea);
		link(nearSea, farSea);
		link(farSea, target);
		load(owned, nearSea, farSea, target);

		ProvinceHandler handler = handler(-1, 1);

		assertFalse(handler.canClaim(4, false));
		assertTrue(handler.canClaim(4, true));
		assertNull(handler.getClaimDeniedReason(4, true));
	}

	@Test
	void canClaimAnyReachesNothingWithoutLand() {
		Province target = land(1);
		load(target);

		assertFalse(handler(-1).canClaimAny(List.of(1)));
	}

	private ProvinceHandler handler(int capital, int... owned) {
		Faction faction = mock(Faction.class);
		List<Integer> provinces = new java.util.ArrayList<>();
		for (int id : owned) {
			provinces.add(id);
		}
		return new ProvinceHandler(faction, capital, provinces);
	}

	private Province land(int id) {
		return new Province(id, Terrain.PLAINS.name(), 50);
	}

	private Province sea(int id) {
		return new Province(id, Terrain.SEA.name(), 0);
	}

	private void link(Province a, Province b) {
		a.addNeighbour(b.getId());
		b.addNeighbour(a.getId());
	}

	private void load(Province... provinces) {
		Map<Integer, Province> map = new HashMap<>();
		for (Province province : provinces) {
			map.put(province.getId(), province);
		}
		provinceManager.start(map);
	}
}
