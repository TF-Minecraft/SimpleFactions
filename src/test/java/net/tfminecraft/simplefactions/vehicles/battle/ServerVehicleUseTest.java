package net.tfminecraft.simplefactions.vehicles.battle;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.Test;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.extension.ExtendWith;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.vehicles.registry.*;
import net.tfminecraft.simplefactions.war.battle.engine.core.*;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandVehicleRules;
import net.tfminecraft.vehicleframework.vehicles.ActiveVehicle;
import net.tfminecraft.vehicleframework.data.OwnerData;
import net.tfminecraft.vehicleframework.events.ServerVehicleUseEvent;
import java.util.UUID;
import java.util.List;
import java.util.Set;
import net.tfminecraft.vehicleframework.VehicleFramework;
import net.tfminecraft.vehicleframework.managers.VehicleManager;
import net.tfminecraft.simplefactions.war.battle.events.BattleStartedEvent;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;

@ExtendWith(Said.class)
class ServerVehicleUseTest {
    @Test void civilianMusterEndsAtCombatAndCannotReopenOnBrokenRaid() {
        Player player = mock(Player.class);
        ActiveVehicle vehicle = mock(ActiveVehicle.class);
        when(vehicle.getUUID()).thenReturn("cart");
        PlayerVehicleRegistry registry = new PlayerVehicleRegistry();
        registry.register(new PlayerVehicleRecord(null, "cart", "cart", OwnershipMode.UPKEEP, null, "red"));
        Battle battle = mock(Battle.class);
        try (var battles = mockStatic(BattleManager.class); var warbands = mockStatic(WarbandVehicleRules.class)) {
            warbands.when(() -> WarbandVehicleRules.entryGate(player)).thenReturn(WarbandVehicleRules.EntryGate.MUSTER);
            assertTrue(BattleVehicleEligibilityService.check(player, vehicle, registry).isDenied());
            when(vehicle.isCivilian()).thenThrow(new NoSuchMethodError()).thenReturn(true);
            assertTrue(BattleVehicleEligibilityService.check(player, vehicle, registry).isDenied());
            assertFalse(BattleVehicleEligibilityService.check(player, vehicle, registry).isDenied());
            battles.when(() -> BattleManager.getBattleByMemberId(player.getUniqueId())).thenReturn(battle);
            assertFalse(BattleVehicleEligibilityService.check(player, vehicle, registry).isDenied());
            when(battle.hasStarted()).thenReturn(true);
            assertTrue(BattleVehicleEligibilityService.check(player, vehicle, registry).isDenied());
            warbands.when(() -> WarbandVehicleRules.entryGate(player)).thenReturn(WarbandVehicleRules.EntryGate.NONE);
            assertEquals(BattleVehicleEligibilityService.BattleVehicleEligibilityResult.DENIED_UPKEEP_ONLY,
                    BattleVehicleEligibilityService.check(player, vehicle, registry));
            when(battle.hasStarted()).thenReturn(false);
            warbands.when(() -> WarbandVehicleRules.entryGate(player)).thenReturn(WarbandVehicleRules.EntryGate.BLOCKED);
            assertTrue(BattleVehicleEligibilityService.check(player, vehicle, registry).isDenied());
        }
    }

    @Test void battleStartRechecksOnlyDeniedCivilianRidersWithoutRemovingVehicles() {
        var registry = new PlayerVehicleRegistry();
        registry.register(new PlayerVehicleRecord(null, "upkeep", "cart", OwnershipMode.UPKEEP, null, "red"));
        var listener = new BattleVehicleEligibilityService.Listener(registry);
        var manager = mock(VehicleManager.class);
        Player rider = mock(Player.class);
        Player passenger = mock(Player.class);
        Player allowed = mock(Player.class);
        Player military = mock(Player.class);
        var vehicle = mock(ActiveVehicle.class);
        when(vehicle.getUUID()).thenReturn("upkeep");
        when(vehicle.isCivilian()).thenReturn(true);
        var assigned = mock(ActiveVehicle.class);
        when(assigned.isCivilian()).thenReturn(true);
        when(manager.getByPassenger(rider)).thenReturn(vehicle);
        when(manager.getByPassenger(passenger)).thenReturn(vehicle);
        when(manager.getByPassenger(allowed)).thenReturn(assigned);
        var nonCivilian = mock(ActiveVehicle.class);
        when(manager.getByPassenger(military)).thenReturn(nonCivilian);
        var battle = mock(Battle.class);
        when(battle.getWarId()).thenReturn(7);
        when(battle.isAllVehiclesUsable()).thenReturn(true);
        when(battle.getAllParticipants()).thenReturn(List.of(rider, allowed, military));
        var event = new BattleStartedEvent("raid", BattleType.RAID, 7, Set.of());
        try (var battles = mockStatic(BattleManager.class); var vf = mockStatic(VehicleFramework.class)) {
            battles.when(() -> BattleManager.getByString("raid")).thenReturn(battle);
            vf.when(VehicleFramework::getVehicleManager).thenReturn(manager);
            listener.onBattleStarted(event);
            verifyNoInteractions(manager);
            when(battle.hasStarted()).thenReturn(true);
            listener.onBattleStarted(event);
            verify(vehicle).dismountPassenger(rider, false);
            verify(vehicle, never()).dismountPassenger(passenger, false);
            verify(assigned, never()).dismountPassenger(any(), anyBoolean());
            verify(nonCivilian, never()).dismountPassenger(any(), anyBoolean());
            verify(vehicle, never()).remove();
        }
    }

    @Test void optionalRegistration() {
        PluginManager plugins = mock(PluginManager.class);
        Plugin plugin = mock(Plugin.class);
        ServerVehicleUseRegistration.register(plugins, plugin, "absent.Event");
        verifyNoInteractions(plugins);
        ServerVehicleUseRegistration.register(plugins, plugin);
        verify(plugins).registerEvents(any(ServerVehicleUseListener.class), eq(plugin));
        assertThrows(IllegalStateException.class, () -> ServerVehicleUseRegistration.register(
                plugins, plugin, "java.lang.String", "absent.Listener"));
    }

    @Test void serverBattleRulesAndEventAgree() {
        Player player = mock(Player.class);
        UUID account = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(account);
        ActiveVehicle vehicle = mock(ActiveVehicle.class);
        when(vehicle.getUUID()).thenReturn("server-vehicle");
        OwnerData owner = new OwnerData(); owner.setOwner("SeRvEr");
        when(vehicle.getOwnerData()).thenReturn(owner);
        PlayerVehicleRegistry registry = new PlayerVehicleRegistry();
        // Even a stale upkeep row must not deny server vehicle use.
        registry.register(new PlayerVehicleRecord(null, "server-vehicle", "ship", OwnershipMode.UPKEEP, null, "red"));
        Battle battle = mock(Battle.class);
        try (var battles = mockStatic(BattleManager.class); var warbands = mockStatic(WarbandVehicleRules.class)) {
            warbands.when(() -> WarbandVehicleRules.entryGate(player)).thenReturn(WarbandVehicleRules.EntryGate.NONE);
            assertFalse(BattleVehicleEligibilityService.mayUseServer(player, vehicle));
            assertEquals(BattleVehicleEligibilityService.BattleVehicleEligibilityResult.NOT_CAMPAIGN_BATTLE,
                    BattleVehicleEligibilityService.check(player, vehicle, registry));
            battles.when(() -> BattleManager.getBattleByMemberId(account)).thenReturn(battle);
            assertFalse(BattleVehicleEligibilityService.mayUseServer(player, vehicle));
            when(battle.getWarId()).thenReturn(7);
            var denied = BattleVehicleEligibilityService.check(player, vehicle, registry);
            assertEquals(BattleVehicleEligibilityService.BattleVehicleEligibilityResult.DENIED_SERVER_UNASSIGNED, denied);
            assertTrue(denied.isDenied());
            Said.refusal("§cStaff have not assigned this server vehicle to a side in this battle.", BattleVehicleEligibilityService.Messages.forResult(denied));
            ServerVehicleUseListener listener = new ServerVehicleUseListener();
            ServerVehicleUseEvent event = new ServerVehicleUseEvent(player, vehicle);
            listener.onUse(event); assertFalse(event.isAllowed());
            when(battle.isAllVehiclesUsable()).thenReturn(true);
            listener.onUse(event); assertTrue(event.isAllowed());
            when(battle.isAllVehiclesUsable()).thenReturn(false);
            when(battle.getForcedVehicleSide("server-vehicle")).thenReturn("attack");
            assertFalse(BattleVehicleEligibilityService.mayUseServer(player, vehicle));
            BattleSide side = mock(BattleSide.class);
            when(side.getId()).thenReturn("defend");
            when(battle.getSideByMemberId(account)).thenReturn(side);
            assertFalse(BattleVehicleEligibilityService.mayUseServer(player, vehicle));
            when(side.getId()).thenReturn("ATTACK");
            assertTrue(BattleVehicleEligibilityService.mayUseServer(player, vehicle));
            warbands.when(() -> WarbandVehicleRules.blocksVehicleEntry(player)).thenReturn(true);
            warbands.when(() -> WarbandVehicleRules.entryGate(player)).thenReturn(WarbandVehicleRules.EntryGate.MUSTER);
            when(vehicle.isCivilian()).thenReturn(true);
            assertFalse(BattleVehicleEligibilityService.mayUseServer(player, vehicle));
            assertEquals(BattleVehicleEligibilityService.BattleVehicleEligibilityResult.DENIED_PRE_BATTLE_WARBAND,
                    BattleVehicleEligibilityService.check(player, vehicle, registry));
        }
    }
}
