package net.tfminecraft.simplefactions.vehicles.berth;


import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleConstructionMessages;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleSlotGuard.CanBuildResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;

@ExtendWith(Said.class)
class VehicleConstructionMessagesTest {
    private Path tempDir;

    @BeforeEach
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("sf-construction-messages-");
        Path vehiclesYaml = tempDir.resolve("vehicles.yml");
        Files.writeString(vehiclesYaml, """
            personal-slot-limit: 3
            default-upkeep: 4

            categories:
              land_vehicles:
                horse_cart:
                  upkeep: 5
                  size: 1
                  per-person: 3
              ships:
                ironclad:
                  upkeep: 20
                  size: 1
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
    void totalLimit_usesLockedCopy() {
        Reply message = VehicleConstructionMessages.forResult(CanBuildResult.TOTAL_LIMIT, "ironclad");
        Said.refusal("§cYou have reached your personal vehicle limit (3).", message);
        assertFalse(Said.text(message).contains("—"));
    }

    @Test
    void perTypeLimit_usesLockedCopy() {
        Reply message = VehicleConstructionMessages.forResult(
                CanBuildResult.PER_TYPE_LIMIT,
                "horse_cart");
        Said.refusal("§cYou already have the maximum number of horse cart vehicles (3).", message);
        assertFalse(Said.text(message).contains("—"));
    }

    @Test
    void unknownType_usesLockedCopy() {
        Reply message = VehicleConstructionMessages.forResult(CanBuildResult.UNKNOWN_TYPE, "unknown");
        Said.refusal("§cThis vehicle type is not registered for faction upkeep.", message);
        assertFalse(Said.text(message).contains("—"));
    }

    @Test
    void ok_returnsNull() {
        assertNull(VehicleConstructionMessages.forResult(CanBuildResult.OK, "ironclad"));
    }

    @Test
    void noEmDash() {
        assertFalse(Said.text(VehicleConstructionMessages.forResult(CanBuildResult.TOTAL_LIMIT, "ironclad")).contains("—"));
        assertFalse(Said.text(VehicleConstructionMessages.forResult(CanBuildResult.PER_TYPE_LIMIT, "horse_cart")).contains("—"));
        assertFalse(Said.text(VehicleConstructionMessages.forResult(CanBuildResult.UNKNOWN_TYPE, "unknown")).contains("—"));
    }

    @Test
    void aReachedLimitIsFollowedByAClickableWayToFindTheVehicles() {
        org.bukkit.entity.Player player = org.mockito.Mockito.mock(org.bukkit.entity.Player.class);
        VehicleConstructionMessages.suggestFindingVehicles(player, CanBuildResult.UNKNOWN_TYPE);
        Said.nothing(player);
        VehicleConstructionMessages.suggestFindingVehicles(player, CanBuildResult.TOTAL_LIMIT);
        Said.told(player, "Lost a vehicle? Use /vf findvehicles to locate it or permanently delete it from anywhere.");
        assertEquals(java.util.List.of("/vf findvehicles"),
                Said.commands(Said.messages(player).getFirst().component()));
    }

    @Test
    void aVehicleNameKeepsItsColoursAndShowsTypedTagsAsText() {
        Reply line = VehicleFindMessages.vehicleLine("§aThe <red>Gull", java.util.Optional.empty());
        assertEquals("■ The <red>Gull - location unknown (stored)", Said.text(line));
        assertTrue(line.message().legacy().contains("§aThe <red>Gull"), line.message().legacy());
    }
}
