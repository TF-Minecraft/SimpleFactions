package net.tfminecraft.simplefactions.vehicles.upkeep;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages;
import net.kyori.adventure.text.Component;
import net.tfminecraft.simplefactions.loaders.VehiclesConfigLoader;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.vehicles.berth.FactionVehicleReleaseMessages;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleTransferMessages;
import net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepHolder.Kind;
import net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepVehicleService.AddResult;
import net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepVehicleService.GiveOutcome;

public final class UpkeepVehicleMessages {
    private UpkeepVehicleMessages() {}

    public static Reply usage(Kind kind) {
        return Reply.of("vehicle.upkeep-only.usage", "command", kind.command());
    }

    public static Reply notLeader(Kind kind) {
        return Reply.of(kind == Kind.FACTION
                ? "vehicle.upkeep-only.not-faction-leader" : "vehicle.upkeep-only.not-guild-leader");
    }

    public static Reply notMember(Kind kind) {
        return Reply.of(kind == Kind.FACTION ? "vehicle.upkeep-only.no-faction" : "vehicle.upkeep-only.no-guild");
    }

    private static Component name(UpkeepHolder holder) {
        return Texts.name(holder.name());
    }

    public static Reply addArmed(UpkeepHolder holder) {
        return Reply.of("vehicle.upkeep-only.add-armed", "holder", name(holder), "command", holder.kind().command());
    }

    public static Reply requestArmed(UpkeepHolder holder) {
        return Reply.of("vehicle.upkeep-only.request-armed",
                "holder", name(holder), "command", holder.kind().command());
    }

    public static Reply giveArmed(UpkeepHolder holder, String member) {
        return Reply.of("vehicle.upkeep-only.give-armed",
                "holder", name(holder), "player", member, "command", holder.kind().command());
    }

    public static Reply notAMemberNamed(UpkeepHolder holder, String input) {
        return Reply.of("vehicle.upkeep-only.no-member", "holder", name(holder), "name", input);
    }

    public static Reply notYourVehicle() {
        return Reply.of("vehicle.upkeep-only.not-your-vehicle");
    }

    public static Reply forAdd(AddResult result, UpkeepHolder holder, int count) {
        return switch (result) {
            case OK -> null;
            case NO_HOLDER -> Reply.of("vehicle.upkeep-only.holder-gone");
            case NOT_FOUND -> Reply.of("vehicle.upkeep-only.not-found");
            case NOT_OWNED -> Reply.of("vehicle.upkeep-only.no-owner");
            case NOT_MEMBER -> Reply.of("vehicle.upkeep-only.owner-not-member", "holder", name(holder));
            case ALREADY_UPKEEP -> Reply.of("vehicle.upkeep-only.already");
            case ALREADY_IN_POOL -> Reply.of("vehicle.upkeep-only.in-pool");
            case ALREADY_BERTHED -> Reply.of("vehicle.upkeep-only.berthed");
            case UNKNOWN_TYPE -> Reply.of("vehicle.upkeep-only.unknown");
            case AT_CAP -> Reply.of("vehicle.upkeep-only.full", "holder", name(holder), "count", count,
                    "cap", holder.cap(), "each", UpkeepHolder.VEHICLES_PER_MEMBER);
        };
    }

    /** Only the words, so they take the colour of the text around them. */
    private static String payer(UpkeepHolder holder) {
        return Texts.word(holder.kind() == Kind.FACTION
                ? "vehicle.upkeep-only.payer-faction" : "vehicle.upkeep-only.payer-guild");
    }

    private static String upkeep(String typeId) {
        return Formatter.formatMoney(VehiclesConfigLoader.getUpkeep(typeId));
    }

    private static String type(String typeId) {
        return VehicleFindMessages.typeName(typeId);
    }

    public static Reply addedForLeader(UpkeepHolder holder, String typeId) {
        return Reply.of("vehicle.upkeep-only.added", "vehicle", type(typeId), "holder", name(holder),
                "upkeep", upkeep(typeId), "payer", payer(holder));
    }

    public static Reply addedForOwner(UpkeepHolder holder, String typeId) {
        return Reply.of("vehicle.upkeep-only.added-yours", "vehicle", type(typeId), "holder", name(holder));
    }

    public static Reply alreadyPending() {
        return Reply.of("vehicle.upkeep-only.pending");
    }

    public static Reply requestSent(UpkeepHolder holder, String typeId, boolean leaderOnline) {
        return leaderOnline
                ? Reply.of("vehicle.upkeep-only.request-sent", "holder", name(holder), "vehicle", type(typeId))
                : Reply.of("vehicle.upkeep-only.request-sent-offline", "holder", name(holder),
                        "vehicle", type(typeId), "command", holder.kind().command());
    }

    public static Reply ownerAsked(String ownerName) {
        return Reply.of("vehicle.upkeep-only.owner-asked", "player", ownerName);
    }

    public static Reply leaderPrompt(UpkeepRequests.Pending pending, String ownerName) {
        return Reply.of("vehicle.upkeep-only.ask-leader", "player", ownerName, "holder", name(pending.holder()),
                "vehicle", type(pending.typeId()), "id", pending.shortId(), "upkeep", upkeep(pending.typeId()),
                "payer", payer(pending.holder()),
                "approve", button("vehicle.upkeep-only.button-approve", pending),
                "deny", button("vehicle.upkeep-only.button-deny", pending));
    }

    public static Reply ownerPrompt(UpkeepRequests.Pending pending, String leaderName) {
        return Reply.of("vehicle.upkeep-only.ask-owner", "player", leaderName, "holder", name(pending.holder()),
                "vehicle", type(pending.typeId()), "id", pending.shortId(),
                "approve", button("vehicle.upkeep-only.button-approve", pending),
                "deny", button("vehicle.upkeep-only.button-deny", pending));
    }

    private static Reply button(String key, UpkeepRequests.Pending pending) {
        return Reply.of(key, "command", pending.holder().kind().command(), "id", pending.vehicle());
    }

    public static Reply noPending() {
        return Reply.of("vehicle.upkeep-only.no-pending");
    }

    public static Reply ambiguous(String id) {
        return Reply.of("vehicle.upkeep-only.ambiguous", "id", id);
    }

    public static Reply notWaitingForYou() {
        return Reply.of("vehicle.upkeep-only.not-waiting");
    }

    public static Reply declined(String who, String typeId) {
        return Reply.of("vehicle.upkeep-only.declined", "player", who, "vehicle", type(typeId));
    }

    public static Reply youDeclined() {
        return Reply.of("vehicle.upkeep-only.declined-yours");
    }

    public static Reply ownerChanged() {
        return VehicleTransferMessages.ownerChanged();
    }

    public static Reply saveFailed() {
        return VehicleTransferMessages.saveFailed();
    }

    public static Reply forGive(GiveOutcome outcome, UpkeepHolder holder, String recipientName) {
        return switch (outcome.status()) {
            case OK -> Reply.of("vehicle.upkeep-only.gave",
                    "vehicle", type(outcome.vehicleTypeId()), "player", recipientName);
            case NOT_LEADER -> notLeader(holder.kind());
            case NOT_UPKEEP_VEHICLE -> Reply.of("vehicle.upkeep-only.not-kept", "holder", name(holder));
            case NOT_MEMBER -> Reply.of("vehicle.upkeep-only.not-member",
                    "player", recipientName, "holder", name(holder));
            case NO_PERSONAL_ROOM -> FactionVehicleReleaseMessages.personalRoom(
                    outcome.slotFailure(), outcome.vehicleTypeId(), recipientName);
            case UNKNOWN_TYPE -> Reply.of("vehicle.upkeep-only.unknown-type");
            case OWNERSHIP_UNAVAILABLE -> FactionVehicleReleaseMessages.ownershipUnavailable();
            case SAVE_FAILED -> saveFailed();
        };
    }

    public static Reply givePrompt(UpkeepHolder holder, String leaderName, String typeId) {
        return Reply.of("vehicle.upkeep-only.ask-give",
                "player", leaderName, "vehicle", type(typeId), "holder", name(holder));
    }

    public static Reply received(UpkeepHolder holder, String leaderName, String typeId) {
        return Reply.of("vehicle.upkeep-only.received",
                "player", leaderName, "vehicle", type(typeId), "holder", name(holder));
    }

    public static Reply header(UpkeepHolder holder, int count) {
        return Reply.of("vehicle.upkeep-only.header", "holder", name(holder), "count", count,
                "cap", holder.cap(), "each", UpkeepHolder.VEHICLES_PER_MEMBER);
    }

    public static Reply overCap() {
        return Reply.of("vehicle.upkeep-only.over-cap");
    }

    public static Reply daily(UpkeepHolder holder, double total) {
        return Reply.of("vehicle.upkeep-only.daily", "total", Formatter.formatMoney(total), "payer", payer(holder));
    }

    public static Reply none() {
        return Reply.of("vehicle.upkeep-only.none");
    }

    /** {@code location} is null for members other than the leader. */
    public static Reply line(String typeId, String shortId, Reply location, boolean unpaid) {
        return Reply.of("vehicle.upkeep-only.line", "vehicle", type(typeId), "id", shortId, "upkeep", upkeep(typeId),
                "unpaid", unpaid ? Reply.of("vehicle.upkeep-only.line-unpaid") : "",
                "place", location == null ? "" : Reply.of("vehicle.upkeep-only.line-place", "location", location));
    }

    public static Reply pendingHeader() {
        return Reply.of("vehicle.upkeep-only.pending-header");
    }

    public static Reply pendingLine(UpkeepRequests.Pending pending, String ownerName) {
        return Reply.of(pending.awaiting() == UpkeepRequests.Awaiting.LEADER
                        ? "vehicle.upkeep-only.waits-for-leader" : "vehicle.upkeep-only.waits-for-owner",
                "vehicle", type(pending.typeId()), "id", pending.shortId(), "player", ownerName);
    }

    public static Reply leaderHelp(Kind kind) {
        return Reply.of("vehicle.upkeep-only.help-leader", "command", kind.command());
    }
}
