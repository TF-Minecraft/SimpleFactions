package net.tfminecraft.simplefactions.vehicles.berth;


import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRegistry;
import net.tfminecraft.simplefactions.vehicles.registry.PlayerVehicleRecord;
import net.tfminecraft.simplefactions.vehicles.registry.OwnershipMode;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleInstallationLockService;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleTransferMessages;
import net.tfminecraft.simplefactions.vehicles.berth.InstallationVehicleService.CanRegisterResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.loaders.InstallationConfigLoader;
import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.installation.InstallationBounds;
import net.tfminecraft.simplefactions.installation.InstallationKind;

@ExtendWith(Said.class)
class VehicleTransferMessagesTest {
    private Path tempDir;
    private Installation port;

    @BeforeEach
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("sf-transfer-messages-");
        writeVehiclesFixture();
        InstallationConfigLoader.load(writeInstallationsFixture().toFile());
        port = new Installation("port-1", "Harbour", InstallationKind.PORT, 42, 0, 0, 0L);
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
    void notInRegistry_usesLockedCopy() {
        Reply message = VehicleTransferMessages.forResult(
                CanRegisterResult.NOT_IN_REGISTRY,
                port,
                null,
                null);
        Said.refusal("§cThis vehicle must be owned by a player before it can be berthed.", message);
        assertFalse(Said.text(message).contains("—"));
    }

    @Test
    void frozen_explainsTheFreezeOrFallsBackToAPlainRefusal() {
        net.tfminecraft.simplefactions.objects.Faction faction =
                org.mockito.Mockito.mock(net.tfminecraft.simplefactions.objects.Faction.class);
        try (MockedStatic<net.tfminecraft.simplefactions.war.freeze.PreparationFreeze> freeze = mockStatic(
                net.tfminecraft.simplefactions.war.freeze.PreparationFreeze.class, CALLS_REAL_METHODS)) {
            freeze.when(() -> net.tfminecraft.simplefactions.war.freeze.PreparationFreeze.freeze(
                    org.mockito.ArgumentMatchers.eq(faction), org.mockito.ArgumentMatchers.any()))
                    .thenReturn(new net.tfminecraft.simplefactions.war.freeze.PreparationFreeze.Freeze(
                            net.tfminecraft.simplefactions.war.freeze.PreparationFreeze.Reason.BUILDUP, null));

            Said.refusal("§cYour war is in its buildup. No new vehicles can be started until the first battle.", VehicleTransferMessages.forPoolResult(
                            net.tfminecraft.simplefactions.vehicles.pool.FactionVehiclePoolService.CanAddResult.FROZEN,
                            "coal_car", faction));
        }
        Said.refusal("§cYour faction cannot take on vehicles right now.", VehicleTransferMessages.forResult(CanRegisterResult.FROZEN, port, null, "ironclad"));
    }

    @Test
    void commandArmed_includesInstallationName() {
        Reply message = VehicleTransferMessages.commandArmed(port);
        assertEquals("Right-click the vehicle to transfer it to Harbour. (/faction vehicle disable to stop)", Said.text(message));
        assertFalse(Said.text(message).contains("—"));
    }

    @Test
    void berthSuccess_includesInstallationName() {
        Said.success("§aVehicle berthed at Harbour.", VehicleTransferMessages.berthSuccess(port));
    }

    @Test
    void unsupportedCategory_includesCategoryId() {
        Reply message = VehicleTransferMessages.forResult(
                CanRegisterResult.UNSUPPORTED_CATEGORY,
                port,
                null,
                "ironclad");
        Said.refusal("§cThis installation does not support ships vehicles.", message);
    }

    @Test
    void alreadyBerthed_usesLockedCopy() {
        Reply message = VehicleTransferMessages.forResult(
                CanRegisterResult.ALREADY_BERTHED,
                port,
                null,
                null);
        Said.refusal("§cThis vehicle is already berthed at an installation.", message);
        assertFalse(Said.text(message).contains("—"));
    }

    @Test
    void repairLocked_usesLockedCopy() {
        Reply message = VehicleTransferMessages.forResult(
                CanRegisterResult.REPAIR_LOCKED,
                port,
                null,
                null);
        assertEquals(VehicleInstallationLockService.BERTH_BLOCKED, message);
        assertFalse(Said.text(message).contains("—"));
    }

    @Test
    void unknownType_usesLockedCopy() {
        Reply message = VehicleTransferMessages.forResult(
                CanRegisterResult.UNKNOWN_TYPE,
                port,
                null,
                null);
        Said.refusal("§cThis vehicle is not registered for faction upkeep.", message);
        assertFalse(Said.text(message).contains("—"));
    }

    @Test
    void outOfRadius_usesLockedCopy() {
        try (MockedStatic<InstallationBounds> bounds = mockStatic(InstallationBounds.class, CALLS_REAL_METHODS)) {
            bounds.when(() -> InstallationBounds.horizontalDistanceBlocks(0, 0, null))
                    .thenReturn(100.0);

            Reply message = VehicleTransferMessages.forResult(
                    CanRegisterResult.OUT_OF_RADIUS,
                    port,
                    null,
                    null);
            Said.refusal("§cVehicle must be within 80 blocks of Harbour (currently 100.0).", message);
            assertFalse(Said.text(message).contains("—"));
        }
    }

    @Test
    void noCapacity_usesLockedCopy() {
        PlayerVehicleRegistry registry = new PlayerVehicleRegistry();
        for (int i = 0; i < 8; i++) {
            registry.register(new PlayerVehicleRecord(
                    UUID.randomUUID(),
                    "berthed-" + i,
                    "ironclad",
                    OwnershipMode.INSTALLATION,
                    port.getId()));
        }

        try (MockedStatic<SimpleFactions> sf = mockStatic(SimpleFactions.class)) {
            sf.when(SimpleFactions::getVehicleRegistry).thenReturn(registry);

            Reply message = VehicleTransferMessages.forResult(
                    CanRegisterResult.NO_CAPACITY,
                    port,
                    null,
                    "ironclad");
            Said.refusal("§cHarbour has no space for ships (8/8 used).", message);
            assertFalse(Said.text(message).contains("—"));
        }
    }

    @Test
    void notLeader_usesLockedCopy() {
        Reply message = VehicleTransferMessages.notLeader();
        Said.refusal("§cYou need to be a faction leader to transfer vehicles.", message);
        assertFalse(Said.text(message).contains("—"));
    }

    @Test
    void unknownInstallation_usesLockedCopy() {
        Reply message = VehicleTransferMessages.unknownInstallation();
        Said.refusal("§cUnknown installation id.", message);
        assertFalse(Said.text(message).contains("—"));
    }

    @Test
    void consentPrompt_usesLockedCopy() {
        Reply message = VehicleTransferMessages.consentPrompt("Alice", "ironclad", "Harbour");
        assertEquals("Alice wants to berth your ironclad at Harbour. It will become a faction vehicle. Type /faction accept to accept.", Said.text(message));
        assertFalse(Said.text(message).contains("—"));
    }

    @Test
    void ownerOffline_usesLockedCopy() {
        Said.refusal("§cThe vehicle owner must be online to transfer this vehicle.", VehicleTransferMessages.ownerOffline());
    }

    @Test
    void ownerTooFar_usesLockedCopy() {
        Said.refusal("§cThe vehicle owner must be within 20 blocks of the vehicle.", VehicleTransferMessages.ownerTooFar(20));
    }

    @Test
    void consentExpired_usesLockedCopy() {
        Said.refusal("§cVehicle transfer request expired or was cancelled.", VehicleTransferMessages.consentExpired());
    }

    @Test
    void consentSent_usesLockedCopy() {
        Said.success("§aSent vehicle transfer request to Bob.", VehicleTransferMessages.consentSent("Bob"));
    }

    private Path writeInstallationsFixture() throws IOException {
        Path installationsYaml = tempDir.resolve("installations.yml");
        Files.writeString(installationsYaml, """
            consent-proximity-blocks: 20
            transfer-request-timeout-seconds: 60

            fort:
              radius: 80
              daily-upkeep: 50
              construction-time: 10
              slots:
                static_emplacements: 8
            port:
              radius: 80
              daily-upkeep: 20
              construction-time: 10
              slots:
                ships: 8
            airport:
              radius: 80
              daily-upkeep: 35
              construction-time: 10
              slots:
                aircraft: 10
            """);
        return installationsYaml;
    }

    private void writeVehiclesFixture() throws IOException {
        Path vehiclesYaml = tempDir.resolve("vehicles.yml");
        Files.writeString(vehiclesYaml, """
            personal-slot-limit: 1

            categories:
              ships:
                ironclad:
                  upkeep: 20
                  size: 1
              static_emplacements: {}
              aircraft: {}
            """);
        VehiclesConfigLoader.load(vehiclesYaml.toFile());
    }
}
