package net.tfminecraft.simplefactions.vehicles.berth;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.war.freeze.PreparationFreeze;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.installation.InstallationOwners;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.vehicles.berth.InstallationVehicleService.CanRegisterResult;
import net.tfminecraft.simplefactions.vehicles.pool.FactionVehiclePoolService;
import net.tfminecraft.simplefactions.vehicles.pool.FactionVehiclePoolService.CanAddResult;
import net.tfminecraft.simplefactions.loaders.InstallationConfigLoader;
import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.installation.InstallationBounds;
import net.tfminecraft.vehicleframework.vehicles.ActiveVehicle;

public final class VehicleTransferMessages {
    private VehicleTransferMessages() {}

    private static final Reply UNKNOWN = Reply.of("vehicle.unknown");
    private static final Reply ALREADY_BERTHED = Reply.of("vehicle.transfer.already-berthed");
    private static final Reply ALREADY_IN_POOL = Reply.of("vehicle.transfer.already-pooled");

    public static Reply forResult(
            CanRegisterResult result,
            Installation installation,
            ActiveVehicle vehicle,
            String vehicleTypeId) {
        if (result == null || installation == null) {
            return null;
        }

        return switch (result) {
            case OK -> berthSuccess(installation);
            case NOT_IN_REGISTRY -> Reply.of("vehicle.transfer.no-owner");
            case ALREADY_BERTHED -> ALREADY_BERTHED;
            case ALREADY_IN_POOL -> ALREADY_IN_POOL;
            case UNKNOWN_TYPE -> UNKNOWN;
            case UNSUPPORTED_CATEGORY -> unsupportedCategory(vehicleTypeId);
            case NO_CAPACITY -> noCapacity(installation, vehicleTypeId);
            case OUT_OF_RADIUS -> outOfRadius(installation, vehicle);
            case REPAIR_LOCKED -> VehicleInstallationLockService.BERTH_BLOCKED;
            case FROZEN -> frozen(FactionManager.getByString(InstallationOwners.ownerIdOf(installation)));
        };
    }

    public static Reply forPoolResult(CanAddResult result, String vehicleTypeId, Faction faction) {
        if (result == null) {
            return null;
        }
        return switch (result) {
            case OK -> poolSuccess();
            case NOT_OWNED -> Reply.of("vehicle.transfer.no-owner-pool");
            case ALREADY_IN_POOL -> ALREADY_IN_POOL;
            case ALREADY_BERTHED -> ALREADY_BERTHED;
            case UNKNOWN_TYPE -> UNKNOWN;
            case MUST_BERTH -> mustBerth();
            case MUST_BERTH_UPKEEP -> mustBerthUpkeep();
            case NO_ARTILLERY_CAPACITY -> noArtilleryCapacity(faction);
            case FROZEN -> frozen(faction);
        };
    }

    /** Ships, aircraft and fort vehicles fight only from a berth; upkeep-only keeps them without fighting. */
    public static Reply mustBerth() {
        return Reply.of("vehicle.transfer.must-berth");
    }

    /** The same refusal for a vehicle that is upkeep-only already. */
    public static Reply mustBerthUpkeep() {
        return Reply.of("vehicle.transfer.must-berth-upkeep");
    }

    private static Reply frozen(Faction faction) {
        Reply refusal = PreparationFreeze.block(faction, PreparationFreeze.VEHICLES);
        return refusal != null ? refusal : Reply.of("vehicle.transfer.frozen");
    }

    public static Reply commandArmed(Installation installation) {
        return Reply.of("vehicle.transfer.armed", "installation", Texts.name(installation.getName()));
    }

    public static Reply poolCommandArmed() {
        return Reply.of("vehicle.transfer.armed-pool");
    }

    public static Reply alreadyBerthedHere(Installation installation) {
        return Reply.of("vehicle.transfer.already-here", "installation", Texts.name(installation.getName()));
    }

    public static Reply clickModeCancelled() {
        return Reply.of("vehicle.click.cancelled");
    }

    public static Reply noClickMode() {
        return Reply.of("vehicle.click.none");
    }

    public static Reply poolSuccess() {
        return Reply.of("vehicle.transfer.pooled");
    }

    public static Reply poolConsentPrompt(String leaderName, String typeId) {
        return Reply.of("vehicle.transfer.asks-pool", "player", leaderName,
                "vehicle", VehicleFindMessages.typeName(typeId));
    }

    public static Reply notLeader() {
        return Reply.of("vehicle.transfer.not-leader");
    }

    public static Reply unknownInstallation() {
        return Reply.of("vehicle.transfer.unknown-installation");
    }

    public static Reply berthSuccess(Installation installation) {
        return Reply.of("vehicle.transfer.berthed", "installation", Texts.name(installation.getName()));
    }

    public static Reply consentPrompt(String leaderName, String typeId, String installationName) {
        return Reply.of("vehicle.transfer.asks", "player", leaderName,
                "vehicle", VehicleFindMessages.typeName(typeId), "installation", Texts.name(installationName));
    }

    public static Reply ownerOffline() {
        return Reply.of("vehicle.transfer.owner-offline");
    }

    public static Reply ownerTooFar(int blocks) {
        return Reply.of("vehicle.transfer.owner-too-far", "blocks", blocks);
    }

    public static Reply saveFailed() {
        return Reply.of("vehicle.transfer.save-failed");
    }

    public static Reply consentExpired() {
        return Reply.of("vehicle.transfer.expired");
    }

    public static Reply consentSent(String ownerName) {
        return Reply.of("vehicle.transfer.sent", "player", ownerName);
    }

    private static Reply noArtilleryCapacity(Faction faction) {
        int slots = FactionVehiclePoolService.artillerySlots(faction);
        int used = 0;
        if (faction != null && SimpleFactions.plugin != null) {
            used = SimpleFactions.getVehicleRegistry()
                    .countPoolCategory(faction.getId(), FactionVehiclePoolService.ARTILLERY_CATEGORY);
        }
        return Reply.of("vehicle.transfer.no-artillery-slot", "used", used, "slots", slots);
    }

    private static Reply unsupportedCategory(String vehicleTypeId) {
        String category = VehiclesConfigLoader.getCategoryId(vehicleTypeId).orElse("vehicle");
        return Reply.of("vehicle.transfer.unsupported", "category", VehicleFindMessages.typeName(category));
    }

    private static Reply noCapacity(Installation installation, String vehicleTypeId) {
        String category = VehiclesConfigLoader.getCategoryId(vehicleTypeId).orElse("vehicle");
        int capacity = InstallationConfigLoader.getCategorySlotCapacity(
                installation.getKind(),
                installation.getLevel(),
                category);
        int used = SimpleFactions.getVehicleRegistry().usedCategorySize(
                net.tfminecraft.simplefactions.installation.InstallationOwners.ownerIdOf(installation),
                installation.getId(),
                category);
        return Reply.of("vehicle.transfer.no-space", "installation", Texts.name(installation.getName()),
                "category", VehicleFindMessages.typeName(category), "used", used, "slots", capacity);
    }

    private static Reply outOfRadius(Installation installation, ActiveVehicle vehicle) {
        int radius = InstallationConfigLoader.getRadius(installation.getKind());
        double distance = InstallationBounds.horizontalDistanceBlocks(
                installation.getCenterX(),
                installation.getCenterZ(),
                vehicle == null ? null : vehicle.getLocation());
        return Reply.of("vehicle.transfer.too-far", "blocks", radius,
                "installation", Texts.name(installation.getName()),
                "distance", InstallationBounds.formatDistance(distance));
    }

    public static Reply ownerChanged() {
        return Reply.of("vehicle.transfer.owner-changed");
    }
}
