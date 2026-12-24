package net.tfminecraft.simplefactions.vehicles.maintenance;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;

import org.bukkit.command.Command;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.managers.CommandManager;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.utils.TabCompletion;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleTransferSessionManager;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleReleaseSessionManager;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleTransferSessionManager.VehicleTransferSession;
import net.tfminecraft.simplefactions.vehicles.maintenance.VehicleMaintenancePayService.PaymentSource;
import net.tfminecraft.vehicleframework.events.VehiclePreInteractEvent;

@ExtendWith(Said.class)
class VehicleMaintenanceBankCommandTest {
    @Test
    void ordinaryPlayerCanArmBankPayment() {
        Player player = mock(Player.class);
        UUID payer = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(payer);
        when(player.getName()).thenReturn("OrdinaryPlayer");
        Command command = mock(Command.class);
        when(command.getName()).thenReturn("faction");
        SimpleFactions plugin = mock(SimpleFactions.class);
        var sessions = new VehicleMaintenancePaySessionManager();
        var transfers = new VehicleTransferSessionManager();
        transfers.put(payer, new VehicleTransferSession("port", System.currentTimeMillis() + 60_000));
        when(plugin.getVehicleMaintenancePaySessionManager()).thenReturn(sessions);
        when(plugin.getVehicleTransferSessionManager()).thenReturn(transfers);
        when(plugin.getVehicleReleaseSessionManager()).thenReturn(new VehicleReleaseSessionManager());
        when(plugin.getVehicleHandoverSessionManager()).thenReturn(
                new net.tfminecraft.simplefactions.vehicles.handover.VehicleHandoverSessionManager());

        try (MockedStatic<SimpleFactions> sf = mockStatic(SimpleFactions.class);
                MockedStatic<FactionManager> factions = mockStatic(FactionManager.class)) {
            sf.when(SimpleFactions::getInstance).thenReturn(plugin);
            var commands = new CommandManager();
            assertTrue(commands.onCommand(player, command, "faction",
                    new String[] {"vehicle", "maintenance", "pay", "bank"}));
            assertEquals(PaymentSource.BANK, sessions.get(payer).getPaymentSource());
            assertNull(transfers.get(payer));
            factions.verifyNoInteractions();
            Said.told(player, VehicleMaintenanceMessages.payArmed(PaymentSource.BANK));
        }
    }

    @Test
    void ordinaryPlayerStillCannotArmLegacyPouchPayment() {
        Player player = mock(Player.class);
        when(player.getName()).thenReturn("OrdinaryPlayer");
        try (MockedStatic<FactionManager> factions = mockStatic(FactionManager.class)) {
            net.tfminecraft.simplefactions.vehicles.VehicleFactionCommands.armMaintenancePay(player);
            Said.told(player, VehicleMaintenanceMessages.notLeader());
        }
    }

    @Test
    void bankPaymentAppearsInTabCompletionForOrdinaryPlayer() {
        Player player = mock(Player.class);
        Command command = mock(Command.class);
        when(command.getName()).thenReturn("faction");
        try (MockedStatic<FactionManager> factions = mockStatic(FactionManager.class)) {
            List<String> rootCompletions = new TabCompletion().onTabComplete(
                    player, command, "faction", new String[] {"v"});
            assertTrue(rootCompletions.contains("vehicle"));
            assertFalse(rootCompletions.contains("transfervehicle"));
            assertEquals(List.of("bank"), new TabCompletion().onTabComplete(player, command, "faction",
                    new String[] {"vehicle", "maintenance", "pay", "b"}));
        }
    }

    @Test
    void wrongPayFormatShowsUsageWithoutArming() {
        Player player = mock(Player.class);
        UUID payer = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(payer);
        when(player.getName()).thenReturn("OrdinaryPlayer");
        Command command = mock(Command.class);
        when(command.getName()).thenReturn("faction");
        SimpleFactions plugin = mock(SimpleFactions.class);
        var sessions = new VehicleMaintenancePaySessionManager();
        when(plugin.getVehicleMaintenancePaySessionManager()).thenReturn(sessions);

        try (MockedStatic<SimpleFactions> sf = mockStatic(SimpleFactions.class);
                MockedStatic<FactionManager> factions = mockStatic(FactionManager.class)) {
            sf.when(SimpleFactions::getInstance).thenReturn(plugin);
            var commands = new CommandManager();
            for (String[] args : List.of(
                    new String[] {"vehicle", "maintenance", "pay", "bnak"},
                    new String[] {"vehicle", "maintenance", "pay", "100", "bnak"})) {
                assertTrue(commands.onCommand(player, command, "faction", args));
            }
            Said.times(2, player, VehicleMaintenanceMessages.payUsage());
            assertNull(sessions.get(payer));
        }
    }

    @Test
    void usageMessagesSpellOutBankWithoutBrackets() {
        for (Reply usage : List.of(
                VehicleMaintenanceMessages.payUsage(), VehicleMaintenanceMessages.vehicleUsage())) {
            assertTrue(Said.text(usage).contains("/faction vehicle maintenance pay bank"), Said.text(usage));
            assertFalse(Said.text(usage).contains("[bank]"), Said.text(usage));
        }
    }

    @Test
    void expiredBankSessionCannotCharge() {
        Player player = mock(Player.class);
        UUID payer = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(payer);
        var sessions = new VehicleMaintenancePaySessionManager();
        sessions.put(payer, new VehicleMaintenancePaySessionManager.VehicleMaintenancePaySession(0, PaymentSource.BANK));
        var service = mock(VehicleMaintenancePayService.class);
        var click = new VehiclePreInteractEvent(player, null);
        new VehicleMaintenancePayListener(sessions, service).onVehiclePreInteract(click);
        assertFalse(click.isCancelled());
        assertNull(sessions.get(payer));
        verifyNoInteractions(service);
    }

    @Test
    void failedPaymentDisarmsSessionSoLaterClicksReachTheVehicle() {
        Player player = mock(Player.class);
        UUID payer = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(payer);
        when(player.getName()).thenReturn("Payer");
        var sessions = new VehicleMaintenancePaySessionManager();
        var session = new VehicleMaintenancePaySessionManager.VehicleMaintenancePaySession(
                System.currentTimeMillis() + 60_000, PaymentSource.BANK, net.tfminecraft.simplefactions.identity.Members.session(player).orElseThrow());
        sessions.put(payer, session);
        var service = mock(VehicleMaintenancePayService.class);
        when(service.tryPay(session.getOperationId(), session.getCharacter().ref(), "vehicle-uuid", "cog", PaymentSource.BANK))
                .thenReturn(VehicleMaintenancePayService.VehicleMaintenancePayResult.NOT_UNPAID);
        var listener = new VehicleMaintenancePayListener(sessions, service);

        listener.pay(player, session, "vehicle-uuid", "cog");
        Said.told(player, VehicleMaintenanceMessages.notUnpaid());
        assertNull(sessions.get(payer));

        var nextClick = new VehiclePreInteractEvent(player, null);
        listener.onVehiclePreInteract(nextClick);
        assertFalse(nextClick.isCancelled());
        verify(service, times(1)).tryPay(any(), any(), any(), any(), any());
    }
}
