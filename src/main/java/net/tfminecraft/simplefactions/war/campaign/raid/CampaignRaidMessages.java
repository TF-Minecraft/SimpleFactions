package net.tfminecraft.simplefactions.war.campaign.raid;

import net.kyori.adventure.text.Component;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidResults.JoinResult;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidResults.LaunchResult;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidResults.ValidateLaunchResult;
import net.tfminecraft.simplefactions.installation.Installation;
import java.util.Locale;

public final class CampaignRaidMessages {
	public static final Reply NOT_LEADER = Reply.of("raid.not-leader");
	public static final Reply SIDE_QUOTA_SPENT =
			Reply.of("raid.side-quota");
	public static final Reply RAID_IN_PROGRESS = Reply.of("raid.in-progress");
	public static final Reply INVALID_SOURCE = Reply.of("raid.invalid-source");
	public static final Reply INVALID_TARGET = Reply.of("raid.invalid-target");
	public static final Reply KIND_MISMATCH =
			Reply.of("raid.kind-mismatch");
	public static final Reply WAR_INACTIVE = Reply.of("raid.no-war");
	public static final Reply NOT_PARTICIPANT = Reply.of("raid.not-participant");
	public static final Reply INVALID_INPUT = Reply.of("raid.not-launched");
	public static final Reply IN_WARBAND = Reply.of("raid.in-warband");
	public static final Reply OTHER_SIDE = Reply.of("raid.other-side");
	public static final Reply NOT_MUSTER = Reply.of("raid.muster-over");
	public static final Reply NOT_ATTACKER_COALITION = Reply.of("raid.attackers-only");
	public static final Reply RAID_NOT_FOUND = Reply.of("raid.unknown");
	public static final Reply JOINED = Reply.of("raid.joined");
	public static final Reply ALREADY_JOINED = Reply.of("raid.already-joined");
	public static final Reply MOUNTED_ON_VEHICLE = Reply.of("raid.on-vehicle");
	public static final Reply INTRUDER = Reply.of("raid.intruder");

	private CampaignRaidMessages() {}

	/** Raids can still be called during the whole last hour of the window. */
	private static Reply outsideWindow() {
		return Reply.of("raid.outside-window", "from", hour(Cache.warRaidWindowStartHour),
				"to", hour(Cache.warRaidWindowEndHour + 1));
	}

	private static String hour(int hour) {
		return String.format(Locale.ROOT, "%02d:00", hour);
	}

	public static Reply messageForLaunchResult(LaunchResult result) {
		if (result == null) {
			return null;
		}
		return switch (result) {
			case REJECTED_WAR_INACTIVE -> WAR_INACTIVE;
			case REJECTED_NOT_PARTICIPANT -> NOT_PARTICIPANT;
			case REJECTED_OUTSIDE_WINDOW -> outsideWindow();
			case REJECTED_QUOTA_SPENT -> SIDE_QUOTA_SPENT;
			case REJECTED_RAID_IN_PROGRESS -> RAID_IN_PROGRESS;
			case REJECTED_INVALID_INPUT -> INVALID_INPUT;
			case STARTED -> null;
		};
	}

	public static Reply messageForValidateResult(ValidateLaunchResult result) {
		if (result == null) {
			return null;
		}
		return switch (result) {
			case REJECTED_WAR_INACTIVE -> WAR_INACTIVE;
			case REJECTED_NOT_PARTICIPANT -> NOT_PARTICIPANT;
			case REJECTED_OUTSIDE_WINDOW -> outsideWindow();
			case REJECTED_QUOTA_SPENT -> SIDE_QUOTA_SPENT;
			case REJECTED_RAID_IN_PROGRESS -> RAID_IN_PROGRESS;
			case REJECTED_INVALID_SOURCE -> INVALID_SOURCE;
			case REJECTED_INVALID_TARGET -> INVALID_TARGET;
			case REJECTED_KIND_MISMATCH -> KIND_MISMATCH;
			case OK -> null;
		};
	}

	public static Reply buildRaidCalledMessage(Faction launcher, Installation target, String raidJoinId) {
		return Reply.of("raid.called",
				"faction", launcher != null ? Texts.name(launcher.getName()) : Texts.word("raid.called-by-nobody"),
				"target", target != null ? Texts.name(target.getName()) : Texts.word("raid.called-on-nothing"),
				"id", raidJoinId != null ? raidJoinId : "",
				"seconds", net.tfminecraft.simplefactions.Cache.campaignRaidMusterSeconds);
	}

	public static Reply buildRaidStartedMessage(Installation target, String displayName) {
		return Reply.of("raid.started", "raid", raidName(target, displayName, "raid.name-started"));
	}

	public static Reply buildRaidEndedMessage(Installation target, String displayName) {
		return Reply.of("raid.ended", "raid", raidName(target, displayName, "raid.name-ended"));
	}

	public static Reply buildRaidEndedMessage(Installation target) {
		return buildRaidEndedMessage(target, null);
	}

	private static Component raidName(Installation target, String displayName, String targetKey) {
		if (displayName != null && !displayName.isBlank()) {
			return Texts.name(displayName);
		}
		return Component.text(target != null
				? Texts.word(targetKey, "target", Texts.name(target.getName())) : Texts.word("raid.name"));
	}

	public static Reply messageForJoinResult(JoinResult result) {
		if (result == null) {
			return null;
		}
		return switch (result) {
			case REJECTED_RAID_NOT_FOUND -> RAID_NOT_FOUND;
			case REJECTED_NOT_PARTICIPANT -> NOT_PARTICIPANT;
			case REJECTED_NOT_ATTACKER_COALITION -> NOT_ATTACKER_COALITION;
			case REJECTED_NOT_MUSTER -> NOT_MUSTER;
			case REJECTED_IN_WARBAND -> IN_WARBAND;
			case REJECTED_OTHER_SIDE -> OTHER_SIDE;
			case REJECTED_ALREADY_JOINED -> ALREADY_JOINED;
			case REJECTED_MOUNTED_ON_VEHICLE -> MOUNTED_ON_VEHICLE;
			case OK -> null;
		};
	}
}
