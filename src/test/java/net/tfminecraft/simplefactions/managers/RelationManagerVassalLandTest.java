package net.tfminecraft.simplefactions.managers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.loaders.RelationLoader;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.handler.ProvinceHandler;
import net.tfminecraft.simplefactions.testsupport.FactionDomainFixture;

/** When a vassal leaves, its former liege keeps only the land that still connects without it. */
class RelationManagerVassalLandTest {
	private FactionDomainFixture domain;
	private Faction crown;
	private Faction march;
	private Map<Faction, ProvinceHandler.Connection> lieges;

	@BeforeEach
	void setUp() {
		domain = new FactionDomainFixture();
		crown = domain.saved("crown", "CrownLeader");
		march = domain.saved("march", "MarchLeader");
		domain.subject(crown, march);
		lieges = Map.of(crown, new ProvinceHandler.Connection(Set.of(1), Set.of()));
	}

	@AfterEach
	void tearDown() {
		domain.close();
	}

	@Test
	void endingVassalageFromEitherSideRechecksTheFormerLiege() {
		try (MockedStatic<ProvinceHandler> land = mockStatic(ProvinceHandler.class)) {
			land.when(() -> ProvinceHandler.liegeConnections(march)).thenReturn(lieges);
			assertTrue(RelationManager.endVassalage(march, crown, false));
			domain.subject(crown, march);
			assertTrue(RelationManager.endVassalage(crown, march, false));
			land.verify(() -> ProvinceHandler.dropCutOff(lieges), org.mockito.Mockito.times(2));
		}
	}

	@Test
	void changingAVassalageIntoAnotherRelationRechecksTheFormerLiege() {
		try (MockedStatic<ProvinceHandler> land = mockStatic(ProvinceHandler.class)) {
			land.when(() -> ProvinceHandler.liegeConnections(march)).thenReturn(lieges);
			assertTrue(RelationManager.setRelationForced(RelationLoader.getDefaultType(), crown, march));
			land.verify(() -> ProvinceHandler.dropCutOff(lieges));
		}
	}

	@Test
	void aTransferredSubjectPrunesItsFormerLiegesOnlyUnderItsNewLiege() {
		Faction duchy = domain.saved("duchy", "DuchyLeader");
		java.util.List<String> lieges = new java.util.ArrayList<>();
		try (MockedStatic<ProvinceHandler> land = mockStatic(ProvinceHandler.class)) {
			land.when(() -> ProvinceHandler.liegeConnections(march)).thenReturn(this.lieges);
			land.when(() -> ProvinceHandler.dropCutOff(this.lieges))
					.thenAnswer(call -> lieges.add(RelationManager.getOverlord(march)));
			RelationManager.transferSubject(march, duchy);
			land.verify(() -> ProvinceHandler.liegeConnections(march));
		}
		assertEquals(java.util.List.of("duchy"), lieges);
	}

	@Test
	void otherRelationsNeverLookAtLand() {
		Faction stranger = domain.saved("stranger", "StrangerLeader");
		try (MockedStatic<ProvinceHandler> land = mockStatic(ProvinceHandler.class)) {
			assertTrue(RelationManager.setRelationForced(RelationLoader.getDefaultType(), stranger, crown));
			land.verify(() -> ProvinceHandler.liegeConnections(any()), never());
		}
	}
}
