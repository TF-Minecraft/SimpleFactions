package net.tfminecraft.simplefactions.war.civilwar;


import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.war.civilwar.wartime.CivilWarBorderLock;
import net.tfminecraft.simplefactions.war.civilwar.wartime.CivilWarSeaPortGate;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.army.Military;
import net.tfminecraft.simplefactions.army.Regiment;
import net.tfminecraft.simplefactions.diplomacy.Relation;
import net.tfminecraft.simplefactions.diplomacy.DiplomacyHandler;
import net.tfminecraft.simplefactions.diplomacy.RelationType;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.loaders.RelationLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.map.MapSystem;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.handler.GuildHandler;
import net.tfminecraft.simplefactions.objects.handler.LawHandler;
import net.tfminecraft.simplefactions.laws.Law;
import net.tfminecraft.simplefactions.laws.LawGroup;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.enums.WarGoalType;
import net.tfminecraft.simplefactions.war.truce.TruceService;
import net.tfminecraft.simplefactions.enums.Member;
import net.tfminecraft.simplefactions.government.Government;
import net.tfminecraft.simplefactions.government.movement.Action;
import net.tfminecraft.simplefactions.government.movement.Movement;
import net.tfminecraft.simplefactions.government.movement.Pool;
import net.tfminecraft.simplefactions.government.movement.cause.Cause;
import net.tfminecraft.simplefactions.government.proposal.Proposal;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.installation.InstallationKind;
import net.tfminecraft.simplefactions.installation.handler.InstallationHandler;

class CivilWarStartServiceTest {

	@Test
	void unmappableFirstCause_doesNotFreeze() {
		Movement movement = baseMovement(Action.DISSOLVE, Member.GUILD_LEADER);
		when(movement.isFrozen()).thenReturn(false);

		Reply error = CivilWarStartService.start(movement);

		assertEquals(CivilWarCopy.UNMAPPABLE_CAUSE, error);
		verify(movement, never()).setFrozen(true);
	}

	@Test
	void recentCivilWar_refusesToStartAnother() {
		Movement movement = baseMovement(Action.CHANGE_LEADER, Member.GUILD_LEADER);
		TruceService.recordCivilWarCooldown("host", Instant.now().plus(Duration.ofDays(4)).plusSeconds(60), 3);

		Reply error = CivilWarStartService.start(movement);

		assertEquals(CivilWarCopy.cooldown("4d 0h"), error);
		Said.refusal("This faction fought a civil war too recently. It can start another in 4d 0h.", error);
		verify(movement, never()).setFrozen(true);
	}

	@Test
	void staffMayStartACivilWarDuringTheCooldown() {
		Movement movement = baseMovement(Action.DISSOLVE, Member.GUILD_LEADER);
		TruceService.recordCivilWarCooldown("host", Instant.now().plus(Duration.ofDays(4)), 3);

		assertEquals(CivilWarCopy.UNMAPPABLE_CAUSE, CivilWarStartService.start(movement, true));
		assertNotEquals(CivilWarCopy.UNMAPPABLE_CAUSE, CivilWarStartService.start(movement, false));
		assertNotNull(CivilWarStartService.cooldownError(movement.getFaction()));
	}

	@Test
	void whitePeaceCause_isNotUnmappable() {
		Movement movement = baseMovement(Action.WHITE_PEACE, Member.GUILD_LEADER);
		Reply error = CivilWarStartService.start(movement);
		assertNotEquals(CivilWarCopy.UNMAPPABLE_CAUSE, error);
	}

	@Test
	void surrenderCause_isNotUnmappable() {
		Movement movement = baseMovement(Action.SURRENDER, Member.GUILD_LEADER);
		Reply error = CivilWarStartService.start(movement);
		assertNotEquals(CivilWarCopy.UNMAPPABLE_CAUSE, error);
	}

	@Test
	void navyRefuse_doesNotFreeze() {
		Movement movement = baseMovement(Action.CHANGE_LEADER, Member.MEMBER);
		Faction host = movement.getFaction();
		when(host.getProvinces()).thenReturn(new ArrayList<>(List.of(1, 2)));
		when(host.getCapital()).thenReturn(1);
		GuildHandler handler = mock(GuildHandler.class);
		when(host.getGuildHandler()).thenReturn(handler);
		when(handler.getGuilds()).thenReturn(List.of());
		when(movement.getAllSupportingGuilds()).thenReturn(List.of());
		when(movement.getAllSupportingFactions()).thenReturn(List.of());

		try (MockedStatic<CivilWarSeaPortGate> gate = mockStatic(CivilWarSeaPortGate.class)) {
			gate.when(() -> CivilWarSeaPortGate.rebelsWouldHaveRequiredPort(eq(host), any()))
					.thenReturn(false);
			Reply error = CivilWarStartService.start(movement);
			assertEquals(CivilWarCopy.NO_PORT_ON_SEA, error);
			verify(movement, never()).setFrozen(true);
		}
	}

	@Test
	void hostGuildRebels_createsTempFactionAndDoesNotEndMovement() {
		Movement movement = baseMovement(Action.CHANGE_LEADER, Member.GUILD_LEADER);
		Faction host = movement.getFaction();
		Government government = host.getGovernment();
		when(host.getProvinces()).thenReturn(new ArrayList<>(List.of(1, 2)));
		when(host.getCapital()).thenReturn(1);
		GuildHandler hostGuilds = mock(GuildHandler.class);
		when(host.getGuildHandler()).thenReturn(hostGuilds);
		Guild rebelGuild = mock(Guild.class);
		when(rebelGuild.getId()).thenReturn("guild-a");
		when(rebelGuild.isBase()).thenReturn(false);
		when(rebelGuild.getFaction()).thenReturn(host);
		when(rebelGuild.isMember("Alice")).thenReturn(true);
		when(rebelGuild.hasCapital()).thenReturn(false);
		when(hostGuilds.getGuilds()).thenReturn(List.of(rebelGuild));
		when(movement.getAllSupportingGuilds()).thenReturn(List.of(rebelGuild));
		when(movement.getAllSupportingFactions()).thenReturn(List.of());
		when(movement.getLeader()).thenReturn("Alice");
		when(movement.getId()).thenReturn("mov-1");
		when(movement.getSupporters()).thenReturn(new Pool());
		Cause cause = movement.getCauses().get(0);
		Proposal proposal = cause.getProposal();
		when(proposal.hasTarget()).thenReturn(false);

		Faction rebels = mock(Faction.class);
		when(rebels.getSettlementHandler()).thenReturn(new net.tfminecraft.simplefactions.settlement.handler.SettlementHandler(rebels));
		when(rebels.getId()).thenReturn("host_rebels");
		InstallationHandler hostHandler = new InstallationHandler(host);
		InstallationHandler rebelHandler = new InstallationHandler(rebels);
		when(host.getInstallationHandler()).thenReturn(hostHandler);
		when(rebels.getInstallationHandler()).thenReturn(rebelHandler);
		when(rebels.getOrCreateMainGuild()).thenReturn(mock(Guild.class));
		stubRebelVassalage(rebels);
		hostHandler.acceptTransferred(new Installation("port-1", "Harbour", InstallationKind.PORT, 2, 0, 0, 1L));

		War war = mock(War.class);
		when(war.getMovementId()).thenReturn("mov-1");

		try (MockedStatic<CivilWarSeaPortGate> gate = mockStatic(CivilWarSeaPortGate.class);
				MockedStatic<CivilWarTempRebelFactory> factory = mockStatic(CivilWarTempRebelFactory.class);
				MockedStatic<WarManager> wars = mockStatic(WarManager.class);
				MockedStatic<RelationManager> relations = mockStatic(RelationManager.class);
				MockedStatic<net.tfminecraft.simplefactions.loaders.GuildLoader> guildLoader =
						mockStatic(net.tfminecraft.simplefactions.loaders.GuildLoader.class)) {
			guildLoader.when(net.tfminecraft.simplefactions.loaders.GuildLoader::getBaseType).thenReturn(null);
			gate.when(() -> CivilWarSeaPortGate.rebelsWouldHaveRequiredPort(eq(host), any()))
					.thenReturn(true);
			factory.when(() -> CivilWarTempRebelFactory.createFromMainGuild(eq(host), eq(rebelGuild), eq("Alice")))
					.thenReturn(new Guild.RebelNation(rebels, "Gaba Gaba"));
			wars.when(() -> WarManager.startCivilWar(
					eq(rebels),
					eq(host),
					eq(WarGoalType.OVERTHROW),
					eq("mov-1"),
					any(),
					any(),
					any())).thenReturn(war);

			Reply error = CivilWarStartService.start(movement);

			assertNull(error);
			verify(movement).setFrozen(true);
			verify(government, never()).endMovement(any());
			assertNull(hostHandler.getById("port-1"));
			assertEquals("port-1", rebelHandler.getById("port-1").getId());
			verify(host).removeProvince(2, false);
			verify(rebels).addProvince(2);
		}
	}

	@Test
	void hostGuildRebels_foldsDirectVassalUnderTempRebels_skipsNestedExtraMain() {
		Movement movement = baseMovement(Action.CHANGE_LEADER, Member.GUILD_LEADER);
		Faction host = movement.getFaction();
		when(host.getProvinces()).thenReturn(new ArrayList<>(List.of(1, 2)));
		when(host.getCapital()).thenReturn(1);
		GuildHandler hostGuilds = mock(GuildHandler.class);
		when(host.getGuildHandler()).thenReturn(hostGuilds);
		Guild rebelGuild = mock(Guild.class);
		when(rebelGuild.getId()).thenReturn("guild-a");
		when(rebelGuild.isBase()).thenReturn(false);
		when(rebelGuild.getFaction()).thenReturn(host);
		when(rebelGuild.isMember("Alice")).thenReturn(true);
		when(rebelGuild.hasCapital()).thenReturn(false);
		when(hostGuilds.getGuilds()).thenReturn(List.of(rebelGuild));
		when(movement.getAllSupportingGuilds()).thenReturn(List.of(rebelGuild));
		when(movement.getLeader()).thenReturn("Alice");
		when(movement.getId()).thenReturn("mov-fold");
		when(movement.getSupporters()).thenReturn(new Pool());
		Cause cause = movement.getCauses().get(0);
		Proposal proposal = cause.getProposal();
		when(proposal.hasTarget()).thenReturn(false);

		Faction vassal = mock(Faction.class);
		when(vassal.getId()).thenReturn("vassal");
		when(vassal.getDiplomacyHandler()).thenReturn(new DiplomacyHandler(vassal));
		Faction nested = mock(Faction.class);
		when(nested.getId()).thenReturn("nested");
		Relation vassalRelation = relation("vassal_type", true, false);
		RelationType vassalType = vassalRelation.getType();
		when(host.getRelation("vassal")).thenReturn(vassalRelation);
		when(movement.getAllSupportingFactions()).thenReturn(List.of(vassal, nested));

		Faction rebels = mock(Faction.class);
		when(rebels.getSettlementHandler()).thenReturn(new net.tfminecraft.simplefactions.settlement.handler.SettlementHandler(rebels));
		when(rebels.getId()).thenReturn("host_rebels");
		InstallationHandler hostHandler = new InstallationHandler(host);
		InstallationHandler rebelHandler = new InstallationHandler(rebels);
		when(host.getInstallationHandler()).thenReturn(hostHandler);
		when(rebels.getInstallationHandler()).thenReturn(rebelHandler);
		when(rebels.getOrCreateMainGuild()).thenReturn(mock(Guild.class));
		stubRebelVassalage(rebels);
		hostHandler.acceptTransferred(new Installation("port-1", "Harbour", InstallationKind.PORT, 2, 0, 0, 1L));

		War war = mock(War.class);
		when(war.getMovementId()).thenReturn("mov-fold");

		try (MockedStatic<CivilWarSeaPortGate> gate = mockStatic(CivilWarSeaPortGate.class);
				MockedStatic<CivilWarTempRebelFactory> factory = mockStatic(CivilWarTempRebelFactory.class);
				MockedStatic<WarManager> wars = mockStatic(WarManager.class);
				MockedStatic<RelationManager> relations = mockStatic(RelationManager.class);
				MockedStatic<FactionManager> factions = mockStatic(FactionManager.class);
				MockedStatic<RelationLoader> types = mockStatic(RelationLoader.class);
				MockedStatic<net.tfminecraft.simplefactions.loaders.GuildLoader> guildLoader =
						mockStatic(net.tfminecraft.simplefactions.loaders.GuildLoader.class)) {
			guildLoader.when(net.tfminecraft.simplefactions.loaders.GuildLoader::getBaseType).thenReturn(null);
			gate.when(() -> CivilWarSeaPortGate.rebelsWouldHaveRequiredPort(eq(host), any()))
					.thenReturn(true);
			factory.when(() -> CivilWarTempRebelFactory.createFromMainGuild(eq(host), eq(rebelGuild), eq("Alice")))
					.thenReturn(new Guild.RebelNation(rebels, "Gaba Gaba"));
			relations.when(() -> RelationManager.getOverlord(vassal)).thenReturn("host");
			relations.when(() -> RelationManager.getOverlord(nested)).thenReturn("vassal");
			relations.when(() -> RelationManager.endVassalage(eq(vassal), eq(host), eq(false))).thenReturn(true);
			factions.when(FactionManager::getMap).thenReturn(mock(MapSystem.class));
			factions.when(() -> FactionManager.getByString("vassal")).thenReturn(vassal);
			factions.when(() -> FactionManager.getByString("host_rebels")).thenReturn(rebels);
			types.when(() -> RelationLoader.getType("vassal_type")).thenReturn(vassalType);
			@SuppressWarnings("unchecked")
			ArgumentCaptor<List<Faction>> extras = ArgumentCaptor.forClass(List.class);
			wars.when(() -> WarManager.startCivilWar(
					eq(rebels),
					eq(host),
					eq(WarGoalType.OVERTHROW),
					eq("mov-fold"),
					extras.capture(),
					any(),
					any())).thenReturn(war);

			Reply error = CivilWarStartService.start(movement);

			assertNull(error);
			relations.verify(() -> RelationManager.setRelationForced(
					eq(vassalType),
					eq(vassal),
					eq(rebels)));
			relations.verify(() -> RelationManager.endVassalage(eq(nested), any(), anyBoolean()), never());
			assertEquals(List.of(vassal), extras.getValue());
		}
	}

	@Test
	void pureVassal_noTempFactionNoHostLandMoved() {
		Movement movement = baseMovement(Action.CHANGE_LEADER, Member.VASSAL_LEADER);
		Faction host = movement.getFaction();
		when(host.getProvinces()).thenReturn(new ArrayList<>(List.of(1, 2, 3)));
		when(movement.getAllSupportingGuilds()).thenReturn(List.of());
		Faction vassal = mock(Faction.class);
		when(vassal.getId()).thenReturn("vassal");
		when(vassal.getDiplomacyHandler()).thenReturn(new DiplomacyHandler(vassal));
		Relation vassalRelation = relation("vassal_type", true, false);
		when(host.getRelation("vassal")).thenReturn(vassalRelation);
		Relation overlordRelation = relation("overlord", false, true);
		when(vassal.getRelation("host")).thenReturn(overlordRelation);
		when(movement.getAllSupportingFactions()).thenReturn(List.of(vassal));
		when(movement.getLeader()).thenReturn("Alice");
		when(movement.getId()).thenReturn("mov-2");
		when(movement.getSupporters()).thenReturn(new Pool());

		War war = mock(War.class);
		when(war.getMovementId()).thenReturn("mov-2");

		try (MockedStatic<WarManager> wars = mockStatic(WarManager.class);
				MockedStatic<RelationManager> relations = mockStatic(RelationManager.class);
				MockedStatic<FactionManager> factions = mockStatic(FactionManager.class);
				MockedStatic<CivilWarTempRebelFactory> factory = mockStatic(CivilWarTempRebelFactory.class)) {
			factions.when(() -> FactionManager.getByMember("Alice")).thenReturn(vassal);
			relations.when(() -> RelationManager.getOverlord(vassal)).thenReturn("host");
			ArgumentCaptor<CivilWarSnapshot> snapshot = ArgumentCaptor.forClass(CivilWarSnapshot.class);
			wars.when(() -> WarManager.startCivilWar(
					eq(vassal),
					eq(host),
					eq(WarGoalType.OVERTHROW),
					eq("mov-2"),
					any(),
					any(),
					snapshot.capture())).thenReturn(war);
			relations.when(() -> RelationManager.endVassalage(eq(vassal), eq(host), eq(false))).thenReturn(true);

			Reply error = CivilWarStartService.start(movement);

			assertNull(error);
			verify(movement).setFrozen(true);
			factory.verifyNoInteractions();
			verify(host, never()).removeProvince(anyInt(), anyBoolean());
			verify(host, never()).addProvince(anyInt());
			assertEquals("vassal_type", snapshot.getValue().getWartimeVassalEnds().get(0).relationTypeId());
		}
	}

	@Test
	void failedStartCivilWar_restoresHostRegimentSlots() {
		Movement movement = baseMovement(Action.CHANGE_LEADER, Member.GUILD_LEADER);
		when(movement.getPower()).thenReturn(50.0);
		Faction host = movement.getFaction();
		Government government = host.getGovernment();
		when(host.getProvinces()).thenReturn(new ArrayList<>(List.of(1, 2)));
		when(host.getCapital()).thenReturn(1);
		GuildHandler hostGuilds = mock(GuildHandler.class);
		when(host.getGuildHandler()).thenReturn(hostGuilds);
		Guild rebelGuild = mock(Guild.class);
		when(rebelGuild.getId()).thenReturn("guild-a");
		when(rebelGuild.isBase()).thenReturn(false);
		when(rebelGuild.getFaction()).thenReturn(host);
		when(rebelGuild.isMember("Alice")).thenReturn(true);
		when(rebelGuild.hasCapital()).thenReturn(false);
		when(hostGuilds.getGuilds()).thenReturn(List.of(rebelGuild));
		when(movement.getAllSupportingGuilds()).thenReturn(List.of(rebelGuild));
		when(movement.getAllSupportingFactions()).thenReturn(List.of());
		when(movement.getLeader()).thenReturn("Alice");
		when(movement.getId()).thenReturn("mov-rollback");
		when(movement.getSupporters()).thenReturn(new Pool());
		Cause cause = movement.getCauses().get(0);
		Proposal proposal = cause.getProposal();
		when(proposal.hasTarget()).thenReturn(false);

		Regiment hostProfessional = mockRegiment("professional", 10);
		Regiment rebelProfessional = mockRegiment("professional", 0);
		attachMilitary(host, List.of(hostProfessional));

		Faction rebels = mock(Faction.class);
		when(rebels.getSettlementHandler()).thenReturn(new net.tfminecraft.simplefactions.settlement.handler.SettlementHandler(rebels));
		when(rebels.getId()).thenReturn("host_rebels");
		attachMilitary(rebels, List.of(rebelProfessional));
		InstallationHandler hostHandler = new InstallationHandler(host);
		InstallationHandler rebelHandler = new InstallationHandler(rebels);
		when(host.getInstallationHandler()).thenReturn(hostHandler);
		when(rebels.getInstallationHandler()).thenReturn(rebelHandler);
		when(rebels.getOrCreateMainGuild()).thenReturn(mock(Guild.class));
		stubRebelVassalage(rebels);

		try (MockedStatic<CivilWarSeaPortGate> gate = mockStatic(CivilWarSeaPortGate.class);
				MockedStatic<CivilWarTempRebelFactory> factory = mockStatic(CivilWarTempRebelFactory.class);
				MockedStatic<WarManager> wars = mockStatic(WarManager.class);
				MockedStatic<FactionManager> factions = mockStatic(FactionManager.class);
				MockedStatic<net.tfminecraft.simplefactions.loaders.GuildLoader> guildLoader =
						mockStatic(net.tfminecraft.simplefactions.loaders.GuildLoader.class)) {
			guildLoader.when(net.tfminecraft.simplefactions.loaders.GuildLoader::getBaseType).thenReturn(null);
			gate.when(() -> CivilWarSeaPortGate.rebelsWouldHaveRequiredPort(eq(host), any()))
					.thenReturn(true);
			factory.when(() -> CivilWarTempRebelFactory.createFromMainGuild(eq(host), eq(rebelGuild), eq("Alice")))
					.thenReturn(new Guild.RebelNation(rebels, "Gaba Gaba"));
			wars.when(() -> WarManager.startCivilWar(
					eq(rebels),
					eq(host),
					eq(WarGoalType.OVERTHROW),
					eq("mov-rollback"),
					any(),
					any(),
					any())).thenReturn(null);
			wars.when(WarManager::getLastDeclareError).thenReturn(Reply.finished("populate failed"));

			Reply error = CivilWarStartService.start(movement);

			assertEquals("populate failed", Said.text(error));
			verify(movement, never()).setFrozen(true);
			verify(government, never()).endMovement(any());
			assertEquals(10, hostProfessional.getCurrentSlots());
			assertEquals(0, rebelProfessional.getCurrentSlots());
		}
	}

	@Test
	void secondCivilWar_doesNotFreeze() {
		Movement movement = baseMovement(Action.CHANGE_LEADER, Member.MEMBER);
		Faction host = movement.getFaction();
		when(host.getProvinces()).thenReturn(new ArrayList<>(List.of(1, 2)));

		try (MockedStatic<CivilWarBorderLock> lock = mockStatic(CivilWarBorderLock.class)) {
			lock.when(() -> CivilWarBorderLock.refuseStart(movement, host))
					.thenReturn(CivilWarCopy.ALREADY_IN_CIVIL_WAR);
			Reply error = CivilWarStartService.start(movement);
			assertEquals(CivilWarCopy.ALREADY_IN_CIVIL_WAR, error);
			verify(movement, never()).setFrozen(true);
		}
	}

	@Test
	void hostAsTransferPayload_doesNotFreeze() {
		Movement movement = baseMovement(Action.CHANGE_LEADER, Member.MEMBER);
		Faction host = movement.getFaction();
		try (MockedStatic<CivilWarBorderLock> lock = mockStatic(CivilWarBorderLock.class)) {
			lock.when(() -> CivilWarBorderLock.refuseStart(movement, host))
					.thenReturn(CivilWarCopy.HOST_IS_WAR_PAYLOAD);
			Reply error = CivilWarStartService.start(movement);
			assertEquals(CivilWarCopy.HOST_IS_WAR_PAYLOAD, error);
			verify(movement, never()).setFrozen(true);
		}
	}

	@Test
	void applyConfiguredVassalage_setsLawFromCacheIds() {
		Faction rebels = mock(Faction.class);
		when(rebels.getSettlementHandler()).thenReturn(new net.tfminecraft.simplefactions.settlement.handler.SettlementHandler(rebels));
		stubRebelVassalage(rebels);
		assertNull(CivilWarStartService.applyConfiguredVassalage(rebels));
		verify(rebels.getLawHandler().getGroup("vassalage")).switchTo(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyLong());
	}

	private static Movement baseMovement(Action action, Member leaderRelation) {
		Movement movement = mock(Movement.class);
		Faction host = mock(Faction.class);
		when(host.getSettlementHandler()).thenReturn(new net.tfminecraft.simplefactions.settlement.handler.SettlementHandler(host));
		Government government = mock(Government.class);
		when(host.getId()).thenReturn("host");
		when(host.getDiplomacyHandler()).thenReturn(new DiplomacyHandler(host));
		when(host.getGovernment()).thenReturn(government);
		when(host.getRelationToFaction("Alice")).thenReturn(leaderRelation);
		when(movement.getFaction()).thenReturn(host);
		when(movement.getLeader()).thenReturn("Alice");
		when(movement.isFrozen()).thenReturn(false);
		when(movement.getForeignBackers()).thenReturn(List.of());
		Cause cause = mock(Cause.class);
		Proposal proposal = mock(Proposal.class);
		when(cause.getAction()).thenReturn(action);
		when(cause.getProposal()).thenReturn(proposal);
		when(cause.getPool()).thenReturn(new Pool());
		when(movement.getCauses()).thenReturn(List.of(cause));
		when(movement.getSupporters()).thenReturn(new Pool());
		when(movement.getAllSupportingGuilds()).thenReturn(List.of());
		when(movement.getAllSupportingFactions()).thenReturn(List.of());
		return movement;
	}

	private static void attachMilitary(Faction faction, List<Regiment> regiments) {
		Military military = mock(Military.class);
		when(military.getRegiments()).thenReturn(regiments);
		when(military.getRegiment(org.mockito.ArgumentMatchers.anyString())).thenAnswer(invocation -> {
			String wanted = invocation.getArgument(0);
			for (Regiment regiment : regiments) {
				if (regiment.getId().equalsIgnoreCase(wanted)) {
					return regiment;
				}
			}
			return null;
		});
		when(faction.getMilitary()).thenReturn(military);
	}

	private static Regiment mockRegiment(String id, int slots) {
		Regiment regiment = mock(Regiment.class);
		when(regiment.getId()).thenReturn(id);
		when(regiment.isLevy()).thenReturn(false);
		AtomicInteger current = new AtomicInteger(slots);
		when(regiment.getCurrentSlots()).thenAnswer(invocation -> current.get());
		doAnswer(invocation -> {
			current.set(invocation.getArgument(0));
			return null;
		}).when(regiment).setCurrentSlots(anyInt());
		return regiment;
	}

	private static Relation relation(String typeId, boolean vassalage, boolean overlord) {
		Relation relation = mock(Relation.class);
		RelationType type = mock(RelationType.class);
		when(type.getId()).thenReturn(typeId);
		when(type.isVassalage()).thenReturn(vassalage);
		when(type.isOverlord()).thenReturn(overlord);
		when(relation.getType()).thenReturn(type);
		return relation;
	}

	private static void stubRebelVassalage(Faction rebels) {
		LawGroup group = mock(LawGroup.class);
		Law law = mock(Law.class);
		when(law.getScopedEffects()).thenReturn(java.util.Map.of());
		when(group.getLaw("inclusive")).thenReturn(law);
		LawHandler handler = mock(LawHandler.class);
		when(handler.getGroup("vassalage")).thenReturn(group);
		when(rebels.getLawHandler()).thenReturn(handler);
	}

	@Test
	void leaderlessGuildsAreNeverRebelGuilds() {
		Faction host = org.mockito.Mockito.mock(Faction.class);
		org.mockito.Mockito.when(host.getId()).thenReturn("host");
		net.tfminecraft.simplefactions.guild.Guild leaderless = org.mockito.Mockito.mock(net.tfminecraft.simplefactions.guild.Guild.class);
		org.mockito.Mockito.when(leaderless.isLeaderless()).thenReturn(true);
		org.mockito.Mockito.when(leaderless.getFaction()).thenReturn(host);
		net.tfminecraft.simplefactions.guild.Guild led = org.mockito.Mockito.mock(net.tfminecraft.simplefactions.guild.Guild.class);
		org.mockito.Mockito.when(led.getFaction()).thenReturn(host);
		net.tfminecraft.simplefactions.government.movement.Movement movement =
				org.mockito.Mockito.mock(net.tfminecraft.simplefactions.government.movement.Movement.class);
		org.mockito.Mockito.when(movement.getAllSupportingGuilds()).thenReturn(java.util.List.of(leaderless, led));
		org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of(led), CivilWarStartService.supportingHostGuilds(movement, host));
	}
}
