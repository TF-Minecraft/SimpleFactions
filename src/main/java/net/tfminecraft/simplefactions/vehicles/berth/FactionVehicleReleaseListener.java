package net.tfminecraft.simplefactions.vehicles.berth;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.identity.Members;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.vehicles.berth.FactionVehicleReleaseService.Outcome;
import net.tfminecraft.simplefactions.vehicles.berth.FactionVehicleReleaseService.Status;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleReleaseSessionManager.Kind;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleReleaseSessionManager.VehicleReleaseSession;
import net.tfminecraft.vehicleframework.events.VehiclePreInteractEvent;
import net.tfminecraft.vehicleframework.vehicles.ActiveVehicle;

public final class FactionVehicleReleaseListener implements Listener {
    private final VehicleReleaseSessionManager sessionManager;
    private final FactionVehicleReleaseService releaseService;
    private final FactionVehicleGiveService giveService;

    public FactionVehicleReleaseListener(
            VehicleReleaseSessionManager sessionManager,
            FactionVehicleReleaseService releaseService,
            FactionVehicleGiveService giveService) {
        this.sessionManager = sessionManager;
        this.releaseService = releaseService;
        this.giveService = giveService;
    }

    @EventHandler
    public void onVehiclePreInteract(VehiclePreInteractEvent event) {
        if (net.tfminecraft.simplefactions.vehicles.VehicleRemovals.isServer(event.getVehicle())) return;
        Player leader = event.getPlayer();
        if (leader == null) {
            return;
        }
        VehicleReleaseSession session = sessionManager.get(leader.getUniqueId());
        if (session == null) {
            return;
        }

        Faction faction = FactionManager.getByLeader(Members.key(leader));
        if (faction == null) {
            sessionManager.clear(leader.getUniqueId());
            FactionVehicleReleaseMessages.notLeader().send(leader);
            event.setCancelled(true);
            return;
        }

        ActiveVehicle vehicle = event.getVehicle();
        if (vehicle == null || vehicle.getUUID() == null) {
            event.setCancelled(true);
            return;
        }

        if (session.getKind() == Kind.GIVE) {
            handleGive(leader, faction, session, vehicle.getUUID(), event);
            return;
        }

        Outcome outcome = releaseService.take(
                faction, Members.session(leader).map(value -> value.ref()).orElse(null), vehicle.getUUID());
        SimpleFactions plugin = SimpleFactions.getInstance();
        if (outcome.status() == Status.OK && plugin != null) {
            plugin.recordVehicleOwner(vehicle.getUUID(), Members.key(leader));
        }
        Reply message = FactionVehicleReleaseMessages.forTake(outcome);
        if (message != null) {
            message.send(leader);
        }
        if (outcome.status() == Status.OK || outcome.status() == Status.IN_BATTLE
                || outcome.status() == Status.NOT_LEADER) {
            sessionManager.clear(leader.getUniqueId());
        }
        event.setCancelled(true);
    }

    private void handleGive(
            Player leader,
            Faction faction,
            VehicleReleaseSession session,
            String vehicleUuid,
            VehiclePreInteractEvent event) {
        Player recipient = Bukkit.getPlayerExact(session.getTargetName());
        if (recipient == null || !recipient.isOnline()
                || (session.getTargetUuid() != null && !session.getTargetUuid().equals(recipient.getUniqueId()))) {
            FactionVehicleReleaseMessages.recipientOffline(session.getTargetName()).send(leader);
            event.setCancelled(true);
            return;
        }

        Outcome outcome = releaseService.evaluateGive(
                faction, Members.key(leader), Members.session(recipient).map(value -> value.ref()).orElse(null),
                vehicleUuid);
        if (outcome.status() != Status.OK) {
            Reply message = FactionVehicleReleaseMessages.forGive(outcome, Members.name(recipient));
            if (message != null) {
                message.send(leader);
            }
            if (outcome.status() == Status.IN_BATTLE || outcome.status() == Status.NOT_LEADER) {
                sessionManager.clear(leader.getUniqueId());
            }
            event.setCancelled(true);
            return;
        }

        giveService.offer(leader, recipient, faction, vehicleUuid, outcome.vehicleTypeId());
        sessionManager.clear(leader.getUniqueId());
        event.setCancelled(true);
    }
}
