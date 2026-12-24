package net.tfminecraft.simplefactions.vehicles.registry;


import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.vehicles.registry.VehicleRegistryClaimService;
import net.tfminecraft.simplefactions.vehicles.registry.VehicleRegistryClaimListener;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleSlotGuard.CanBuildResult;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;
import net.tfminecraft.vehicleframework.events.VehiclePreInteractEvent;

@ExtendWith(Said.class)
class VehicleRegistryClaimListenerTest {
    private Path tempDir;

    @BeforeEach
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("sf-claim-listener-");
        Path vehiclesYaml = tempDir.resolve("vehicles.yml");
        Files.writeString(vehiclesYaml, """
            personal-slot-limit: 2
            default-upkeep: 4

            categories:
              ships: {}
              static_emplacements: {}
              aircraft: {}
            """);
        VehiclesConfigLoader.load(vehiclesYaml.toFile());
    }

    @AfterEach
    void tearDown() throws IOException {
        if (tempDir != null) {
            Files.walk(tempDir)
                .sorted(java.util.Comparator.reverseOrder())
                .forEach(path -> path.toFile().delete());
        }
    }

    @Test
    void handleClaimResult_cancelsOnSlotLimit() {
        Player player = mock(Player.class);
        VehiclePreInteractEvent event =
                new VehiclePreInteractEvent(player, null);

        VehicleRegistryClaimListener.handleClaimResult(
                event,
                player,
                "monoplane",
                VehicleRegistryClaimService.ClaimRegisterResult.failSlotLimit(CanBuildResult.TOTAL_LIMIT));

        assertTrue(event.isCancelled());
        Said.refused(player, "§cYou have reached your personal vehicle limit (2).");
    }

    @Test
    void handleClaimResult_allowsRegistered() {
        Player player = mock(Player.class);
        VehiclePreInteractEvent event =
                new VehiclePreInteractEvent(player, null);

        VehicleRegistryClaimListener.handleClaimResult(
                event,
                player,
                "monoplane",
                VehicleRegistryClaimService.ClaimRegisterResult.allowed());

        assertFalse(event.isCancelled());
    }
}
