package net.tfminecraft.simplefactions.vehicles;



import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.vehicles.VehicleFactionCommands.VehicleTabCompletions;
import net.tfminecraft.simplefactions.vehicles.maintenance.VehicleMaintenanceMessages;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(Said.class)
class VehicleTabCompletionsTest {
    @Test
    void subcommands_listsTransferAndMaintenance() {
        List<String> completions = VehicleTabCompletions.subcommands("");
        assertTrue(completions.contains("transfer"));
        assertTrue(completions.contains("take"));
        assertTrue(completions.contains("give"));
        assertTrue(completions.contains("maintenance"));
        assertTrue(completions.contains("disable"));
        assertEquals(List.of("disable"), VehicleTabCompletions.subcommands("di"));
    }

    @Test
    void subcommands_filtersPrefix() {
        List<String> completions = VehicleTabCompletions.subcommands("tr");
        assertEquals(List.of("transfer"), completions);
    }

    @Test
    void maintenanceActions_pay() {
        assertEquals(List.of("pay"), VehicleTabCompletions.maintenanceActions(""));
        assertEquals(List.of("pay"), VehicleTabCompletions.maintenanceActions("p"));
        assertTrue(VehicleTabCompletions.maintenanceActions("x").isEmpty());
    }

    @Test
    void playerFacingMaintenanceCopy_hasNoEmDash() {
        assertFalse(Said.text(VehicleMaintenanceMessages.repairBlocked()).contains("—"));
        assertFalse(Said.text(VehicleMaintenanceMessages.payArmed()).contains("—"));
        assertFalse(Said.text(VehicleMaintenanceMessages.vehicleUsage()).contains("—"));
    }
}
