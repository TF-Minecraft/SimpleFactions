package net.tfminecraft.simplefactions.vehicles.battle;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.vehicles.VehicleRemovals;
import net.tfminecraft.simplefactions.vehicles.battle.BattleVehicleEligibilityService.BattleVehicleEligibilityResult;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRegistry;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.template.BattleTemplate;
import net.tfminecraft.vehicleframework.VehicleFramework;
import net.tfminecraft.vehicleframework.enums.SeatType;
import net.tfminecraft.vehicleframework.vehicles.ActiveVehicle;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;

/** One transient check per denied airborne rider. Never eject a whole vehicle or change its owner. */
record AirborneBattleExit(Battle battle, Player player, ActiveVehicle vehicle, PlayerVehicleRegistry registry) {
    void start(BattleVehicleEligibilityResult denial) {
        BattleSide side = battle.getSideByPlayer(player);
        if (side == null) return;
        if (moveDefender(side, denial)) return;

        // Campaign players and raid attackers have their own launch teleport, after BattleStartedEvent.
        var round = battle.getStats();
        Runnable arrival = () -> {
            if (battle.getStats() == round) pending(side, true);
        };
        battle.onLaunchArrival(player, arrival);
        Bukkit.getScheduler().runTaskTimer(SimpleFactions.getInstance(), task -> {
            battle.forgetLaunchArrival(player, arrival);
            if (battle.getStats() != round || !pending(side, false)) task.cancel();
        }, 1L, 10L);
    }

    boolean moveDefender(BattleSide side, BattleVehicleEligibilityResult denial) {
        if (!battle.isCampaignRaid() || !BattleTemplate.DEFENDER_SIDE.equals(side.getId())) return false;
        Location spawn = side.getSpawn();
        if (!safe(spawn, 0) || player.getWorld() != spawn.getWorld()) return false;
        boolean pilot = vehicle.isPassenger(player, SeatType.CAPTAIN);
        // Keep the seat until the move succeeds. A cancelled teleport must not drop the rider.
        if (!player.teleport(spawn) || !Battle.arrivedAt(player, spawn) || !safe(player.getLocation(), 0)) return false;
        if (pilot) vehicle.stabilizeOnPilotDisconnect();
        finish(denial);
        return true;
    }

    boolean pending(BattleSide side, boolean arrived) {
        if (!player.isOnline() || player.isDead() || !battle.hasStarted()
                || BattleManager.getByString(battle.getId()) != battle || battle.getSideByPlayer(player) != side
                || vehicle.isDestroyed() || VehicleRemovals.isServer(vehicle)
                || VehicleFramework.getVehicleManager() == null
                || VehicleFramework.getVehicleManager().getByPassenger(player) != vehicle) return false;
        var result = BattleVehicleEligibilityService.checkBattle(player, vehicle, registry, battle);
        if (!result.isDenied()) return false;
        if (!arrived) {
            if (vehicle.isAirborne() || !landedSafely()) return true;
        } else if (vehicle.isAirborne() && vehicle.isPassenger(player, SeatType.CAPTAIN)) {
            vehicle.stabilizeOnPilotDisconnect();
        }
        finish(result);
        return false;
    }

    private boolean landedSafely() {
        Location feet = player.getLocation();
        if (safe(feet, 2)) return true;
        // A high deck can be several blocks above the ground. Follow the clear column under
        // the rider down to the landed craft's base, never through an obstacle or into a cave.
        Location base = vehicle.getLocation();
        if (base == null || base.getWorld() != feet.getWorld()) return false;
        Location point = feet.clone();
        while (point.getBlockY() > base.getBlockY() && point.getBlock().isEmpty()) {
            point.setY(point.getBlockY() - 1);
            if (safe(point, 0)) {
                return player.teleport(point) && Battle.arrivedAt(player, point) && safe(player.getLocation(), 0);
            }
        }
        return false;
    }

    private void finish(BattleVehicleEligibilityResult result) {
        if (vehicle.isPassenger(player, true)) vehicle.dismountPassenger(player, false);
        player.sendMessage(BattleVehicleEligibilityService.Messages.forResult(result));
    }

    /** Require clear body space and a full, non-hazardous floor. Never load a chunk to look. */
    static boolean safe(Location at, int maxDrop) {
        if (at == null || !at.isWorldLoaded()) return false;
        World world = at.getWorld();
        if (!Double.isFinite(at.getX()) || !Double.isFinite(at.getY()) || !Double.isFinite(at.getZ())
                || Math.abs(at.getX()) > 30000000 || Math.abs(at.getZ()) > 30000000) return false;
        int y = at.getBlockY();
        if (y <= world.getMinHeight() || y >= world.getMaxHeight() - 2 || !world.getWorldBorder().isInside(at))
            return false;
        int top = (int) Math.floor(at.getY() + 1.8);
        for (int x = (int) Math.floor(at.getX() - 0.3); x <= Math.floor(at.getX() + 0.3); x++) {
            for (int z = (int) Math.floor(at.getZ() - 0.3); z <= Math.floor(at.getZ() + 0.3); z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                for (int h = y; h <= top; h++) {
                    if (!world.getBlockAt(x, h, z).isEmpty()) return false;
                }
                int floor = y - 1;
                while (floor > world.getMinHeight() && y - 1 - floor < maxDrop
                        && world.getBlockAt(x, floor, z).isEmpty()) floor--;
                Material type = world.getBlockAt(x, floor, z).getType();
                if (type == Material.MAGMA_BLOCK || !type.isOccluding()) return false;
            }
        }
        return true;
    }
}
