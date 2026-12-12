package net.tfminecraft.simplefactions.vehicles.battle;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static net.tfminecraft.simplefactions.vehicles.battle.BattleVehicleEligibilityService.BattleVehicleEligibilityResult.DENIED_UPKEEP_ONLY;

import net.tfminecraft.simplefactions.vehicles.registry.*;
import net.tfminecraft.simplefactions.war.battle.engine.core.*;
import net.tfminecraft.simplefactions.war.battle.template.BattleTemplate;
import net.tfminecraft.vehicleframework.VehicleFramework;
import net.tfminecraft.vehicleframework.managers.VehicleManager;
import net.tfminecraft.vehicleframework.enums.SeatType;
import net.tfminecraft.vehicleframework.vehicles.ActiveVehicle;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AirborneBattleExitTest {
    private final Battle battle = mock(Battle.class);
    private final BattleSide side = mock(BattleSide.class);
    private final Player rider = mock(Player.class);
    private final ActiveVehicle craft = mock(ActiveVehicle.class);
    private final World world = mock(World.class);
    private final Location spawn = mock(Location.class);
    private final Block floor = mock(Block.class);
    private final Block air = mock(Block.class);
    private final PlayerVehicleRegistry registry = new PlayerVehicleRegistry();
    private final AirborneBattleExit exit = new AirborneBattleExit(battle, rider, craft, registry);

    @BeforeEach void setup() {
        when(battle.getId()).thenReturn("raid");
        when(battle.hasStarted()).thenReturn(true);
        when(battle.isCampaignRaid()).thenReturn(true);
        when(battle.getWarId()).thenReturn(1);
        when(battle.getSideByPlayer(rider)).thenReturn(side);
        when(side.getId()).thenReturn(BattleTemplate.DEFENDER_SIDE);
        when(side.getSpawn()).thenReturn(spawn);
        when(rider.isOnline()).thenReturn(true);
        when(rider.getWorld()).thenReturn(world);
        when(rider.getLocation()).thenReturn(spawn);
        when(craft.getUUID()).thenReturn("civilian");
        when(craft.isAirborne()).thenReturn(true);
        when(craft.isPassenger(rider, true)).thenReturn(true);
        registry.register(new PlayerVehicleRecord(null, "civilian", "windrider", OwnershipMode.UPKEEP, null, "red"));
        when(spawn.isWorldLoaded()).thenReturn(true);
        when(spawn.getWorld()).thenReturn(world);
        when(spawn.getX()).thenReturn(0.5);
        when(spawn.getZ()).thenReturn(0.5);
        when(spawn.getY()).thenReturn(64.0);
        when(spawn.getBlockY()).thenReturn(64);
        when(world.getMaxHeight()).thenReturn(320);
        WorldBorder border = mock(WorldBorder.class);
        when(world.getWorldBorder()).thenReturn(border);
        when(border.isInside(spawn)).thenReturn(true);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(air.isEmpty()).thenReturn(true);
        when(world.getBlockAt(0, 64, 0)).thenReturn(air);
        when(world.getBlockAt(0, 65, 0)).thenReturn(air);
        when(world.getBlockAt(0, 63, 0)).thenReturn(floor);
        Material stone = mock(Material.class);
        when(stone.isOccluding()).thenReturn(true);
        when(floor.getType()).thenReturn(stone);
    }

    @ParameterizedTest @ValueSource(booleans = {true, false})
    void safeSpawnMovesOnlyTheDeniedRiderBeforeDismount(boolean pilot) {
        when(craft.isPassenger(rider, SeatType.CAPTAIN)).thenReturn(pilot);
        when(rider.teleport(spawn)).thenReturn(true);
        exit.start(DENIED_UPKEEP_ONLY);
        var order = inOrder(rider, craft);
        order.verify(rider).teleport(spawn);
        order.verify(craft).dismountPassenger(rider, false);
        verify(craft, times(pilot ? 1 : 0)).stabilizeOnPilotDisconnect();
    }

    @Test void redirectedSpawnDoesNotReleaseTheSeat() {
        when(rider.teleport(spawn)).thenReturn(true);
        var elsewhere = mock(Location.class);
        when(elsewhere.getWorld()).thenReturn(world);
        when(elsewhere.distanceSquared(spawn)).thenReturn(25.0);
        when(rider.getLocation()).thenReturn(elsewhere);
        assertFalse(exit.moveDefender(side, DENIED_UPKEEP_ONLY));
        verify(craft, never()).dismountPassenger(any(), anyBoolean());
    }

    @Test void launchArrivalRunsOnceOnlyForAnActualArrival() {
        Battle launch = new Battle("launch");
        Runnable arrival = mock(Runnable.class);
        launch.onLaunchArrival(rider, arrival);
        launch.teleportAtLaunch(rider, spawn);
        verifyNoInteractions(arrival);
        when(rider.teleport(spawn)).thenReturn(true);
        launch.teleportAtLaunch(rider, spawn);
        verifyNoInteractions(arrival);
        launch.onLaunchArrival(rider, arrival);
        launch.teleportAtLaunch(rider, spawn);
        verify(arrival).run();
    }

    @Test void noExtraTeleportForAttackersOrCampaignsOrCancelledMoves() {
        when(side.getId()).thenReturn(BattleTemplate.ATTACKER_SIDE);
        assertFalse(exit.moveDefender(side, DENIED_UPKEEP_ONLY));
        when(side.getId()).thenReturn(BattleTemplate.DEFENDER_SIDE);
        when(battle.isCampaignRaid()).thenReturn(false);
        assertFalse(exit.moveDefender(side, DENIED_UPKEEP_ONLY));
        verify(rider, never()).teleport(any(Location.class));
        when(battle.isCampaignRaid()).thenReturn(true);
        assertFalse(exit.moveDefender(side, DENIED_UPKEEP_ONLY));
        verify(rider).teleport(spawn);
        verify(craft, never()).dismountPassenger(any(), anyBoolean());
    }

    @Test void highDeckLandingUsesOnlyTheClearColumnBelowTheRider() {
        var manager = mock(VehicleManager.class);
        try (var battles = mockStatic(BattleManager.class); var vf = mockStatic(VehicleFramework.class);
                var bukkit = mockStatic(Bukkit.class)) {
            var uid = java.util.UUID.randomUUID();
            when(world.getUID()).thenReturn(uid);
            bukkit.when(() -> Bukkit.getWorld(uid)).thenReturn(world);
            when(world.getWorldBorder().isInside(any(Location.class))).thenReturn(true);
            Material empty = mock(Material.class);
            when(air.getType()).thenReturn(empty);
            battles.when(() -> BattleManager.getByString("raid")).thenReturn(battle);
            vf.when(VehicleFramework::getVehicleManager).thenReturn(manager);
            when(manager.getByPassenger(rider)).thenReturn(craft);
            when(craft.isAirborne()).thenReturn(false);
            when(craft.getLocation()).thenReturn(spawn);
            Location deck = mock(Location.class);
            when(deck.getWorld()).thenReturn(world);
            when(deck.getBlockY()).thenReturn(68);
            when(deck.clone()).thenReturn(new Location(world, 0.5, 68, 0.5));
            when(rider.getLocation()).thenReturn(deck, spawn, spawn);
            when(world.getBlockAt(any(Location.class))).thenReturn(air);
            for (int y = 66; y <= 69; y++) when(world.getBlockAt(0, y, 0)).thenReturn(air);
            when(rider.teleport(any(Location.class))).thenReturn(true);
            assertFalse(exit.pending(side, false));
            verify(rider).teleport(new Location(world, 0.5, 64, 0.5));
            verify(craft).dismountPassenger(rider, false);
        }
    }

    @Test void normalLaunchReleasesSeatEvenOnNonOccludingTerrain() {
        var manager = mock(VehicleManager.class);
        try (var battles = mockStatic(BattleManager.class); var vf = mockStatic(VehicleFramework.class)) {
            battles.when(() -> BattleManager.getByString("raid")).thenReturn(battle);
            vf.when(VehicleFramework::getVehicleManager).thenReturn(manager);
            when(manager.getByPassenger(rider)).thenReturn(craft);
            when(floor.getType()).thenReturn(Material.GLASS);
            assertFalse(exit.pending(side, true));
            verify(craft).dismountPassenger(rider, false);
        }
    }

    @Test void unsafeMissingOrUnloadedSpawnWaitsForSafeLandingAndRechecksPermission() {
        when(side.getSpawn()).thenReturn(null);
        assertFalse(exit.moveDefender(side, DENIED_UPKEEP_ONLY));
        when(side.getSpawn()).thenReturn(spawn);
        when(world.isChunkLoaded(0, 0)).thenReturn(false);
        assertFalse(exit.moveDefender(side, DENIED_UPKEEP_ONLY));
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.getBlockAt(0, 65, 0)).thenReturn(floor);
        assertFalse(exit.moveDefender(side, DENIED_UPKEEP_ONLY));
        verify(rider, never()).teleport(any(Location.class));
        var manager = mock(VehicleManager.class);
        try (var battles = mockStatic(BattleManager.class); var vf = mockStatic(VehicleFramework.class)) {
            battles.when(() -> BattleManager.getByString("raid")).thenReturn(battle);
            vf.when(VehicleFramework::getVehicleManager).thenReturn(manager);
            when(manager.getByPassenger(rider)).thenReturn(craft);
            assertTrue(exit.pending(side, false));
            when(craft.isAirborne()).thenReturn(false);
            assertTrue(exit.pending(side, false));
            when(world.getBlockAt(0, 65, 0)).thenReturn(air);
            when(battle.isAllVehiclesUsable()).thenReturn(true);
            var allowed = new AirborneBattleExit(battle, rider, craft, new PlayerVehicleRegistry());
            assertFalse(allowed.pending(side, false));
            when(rider.isOnline()).thenReturn(false);
            assertFalse(exit.pending(side, false));
            when(rider.isOnline()).thenReturn(true);
            when(battle.hasStarted()).thenReturn(false);
            assertFalse(exit.pending(side, false));
            when(battle.hasStarted()).thenReturn(true);
            when(battle.getSideByPlayer(rider)).thenReturn(null);
            assertFalse(exit.pending(side, false));
            when(battle.getSideByPlayer(rider)).thenReturn(side);
            when(manager.getByPassenger(rider)).thenReturn(null);
            assertFalse(exit.pending(side, false));
            verify(craft, never()).dismountPassenger(any(), anyBoolean());
            when(manager.getByPassenger(rider)).thenReturn(craft);
            assertFalse(exit.pending(side, false));
            verify(craft).dismountPassenger(rider, false);
        }
    }
}
