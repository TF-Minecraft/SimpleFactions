package net.tfminecraft.simplefactions.government.movement;

import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.civilwar.CivilWarCopy;

public final class MovementJoinCopy {
	private MovementJoinCopy() {}

	/** What the joiner is told, or the same reason naming them, for the movement's leader and for staff. */
	public static Reply pick(boolean staff, Reply player, Reply staffLine) {
		return staff ? staffLine : player;
	}

	public static String factionId(Faction faction) {
		if (faction == null || faction.getId() == null) {
			return "?";
		}
		return faction.getId();
	}

	public static String guildId(Guild guild) {
		if (guild == null || guild.getId() == null) {
			return "?";
		}
		return guild.getId();
	}

	public static Reply citizenMustBeMember(boolean staff, String member, Faction host) {
		return pick(
				staff,
				Reply.of("movement.join.citizen-must-be-member"),
				Reply.of("movement.join.citizen-must-be-member-named", "player", Members.display(member), "faction", factionId(host)));
	}

	public static Reply citizenAlreadySupportingOther(boolean staff, String member, Faction host) {
		return pick(
				staff,
				Reply.of("movement.join.citizen-already-supporting-other"),
				Reply.of("movement.join.citizen-already-supporting-other-named", "player", Members.display(member), "faction", factionId(host)));
	}

	public static Reply oneProvinceHostGuild(boolean staff, Guild guild) {
		return pick(
				staff,
				CivilWarCopy.ONE_PROVINCE_HOST_GUILD,
				Reply.of("movement.join.one-province-host-guild-named", "guild", guildId(guild)));
	}

	public static Reply guildMustBelong(boolean staff, Guild guild, Faction host) {
		return pick(
				staff,
				Reply.of("movement.join.guild-must-belong"),
				Reply.of("movement.join.guild-must-belong-named", "guild", guildId(guild), "faction", factionId(host)));
	}

	public static Reply guildCannotBeBase(boolean staff, Guild guild) {
		return pick(
				staff,
				Reply.of("movement.join.guild-cannot-be-base"),
				Reply.of("movement.join.guild-cannot-be-base-named", "guild", guildId(guild)));
	}

	public static Reply guildLeaderless(boolean staff, Guild guild) {
		return pick(
				staff,
				Reply.of("movement.join.guild-leaderless"),
				Reply.of("movement.join.guild-leaderless-named", "guild", guildId(guild)));
	}

	public static Reply guildSupportStance(boolean staff, Guild guild, Faction host) {
		return pick(
				staff,
				Reply.of("movement.join.guild-support-stance"),
				Reply.of("movement.join.guild-support-stance-named", "guild", guildId(guild), "faction", factionId(host)));
	}

	public static Reply guildMemberInOtherMovement(boolean staff, Guild guild, Faction host) {
		return pick(
				staff,
				Reply.of("movement.join.guild-member-in-other-movement"),
				Reply.of("movement.join.guild-member-in-other-movement-named", "guild", guildId(guild), "faction", factionId(host)));
	}

	public static Reply notVassalSupporter(boolean staff, Faction joining, Faction host) {
		return pick(
				staff,
				Reply.of("movement.join.not-vassal-supporter"),
				Reply.of("movement.join.not-vassal-supporter-named", "joiner", factionId(joining), "faction", factionId(host)));
	}

	public static Reply factionSupportStance(boolean staff, Faction joining, Faction host) {
		return pick(
				staff,
				Reply.of("movement.join.faction-support-stance"),
				Reply.of("movement.join.faction-support-stance-named", "joiner", factionId(joining), "faction", factionId(host)));
	}

	public static Reply factionMemberInOtherMovement(boolean staff, Faction joining, Faction host) {
		return pick(
				staff,
				Reply.of("movement.join.faction-member-in-other-movement"),
				Reply.of("movement.join.faction-member-in-other-movement-named", "joiner", factionId(joining), "faction", factionId(host)));
	}

	public static Reply backerSameRealm(boolean staff, Faction joining, Faction host) {
		return pick(
				staff,
				Reply.of("movement.join.backer-same-realm"),
				Reply.of("movement.join.backer-same-realm-named", "joiner", factionId(joining), "faction", factionId(host)));
	}

	public static Reply backerOwnFaction(boolean staff, Faction host) {
		return pick(
				staff,
				Reply.of("movement.join.backer-own-faction"),
				Reply.of("movement.join.backer-own-faction-named", "faction", factionId(host)));
	}

	public static Reply backerAlreadyBackingOther(boolean staff, Faction joining, Faction host) {
		return pick(
				staff,
				Reply.of("movement.join.backer-already-backing-other"),
				Reply.of("movement.join.backer-already-backing-other-named", "joiner", factionId(joining), "faction", factionId(host)));
	}

	public static Reply causeCitizenMustBeMember(boolean staff, String member, Faction host) {
		return pick(
				staff,
				Reply.of("movement.join.cause-citizen-must-be-member"),
				Reply.of("movement.join.cause-citizen-must-be-member-named", "player", Members.display(member), "faction", factionId(host)));
	}

	public static Reply causeCitizensNotAllowed(boolean staff, String member) {
		return pick(
				staff,
				Reply.of("movement.join.cause-citizens-not-allowed"),
				Reply.of("movement.join.cause-citizens-not-allowed-named", "player", Members.display(member)));
	}

	public static Reply alreadyCauseMember(boolean staff, String member) {
		return pick(
				staff,
				Reply.of("movement.join.already-cause-member"),
				Reply.of("movement.join.already-cause-member-named", "player", Members.display(member)));
	}

	public static Reply causeGuildsNotAllowed(boolean staff, Guild guild) {
		return pick(
				staff,
				Reply.of("movement.join.cause-guilds-not-allowed"),
				Reply.of("movement.join.cause-guilds-not-allowed-named", "guild", guildId(guild)));
	}

	public static Reply causeGuildBase(boolean staff, Guild guild) {
		return pick(
				staff,
				Reply.of("movement.join.cause-guild-base"),
				Reply.of("movement.join.cause-guild-base-named", "guild", guildId(guild)));
	}

	public static Reply causeGuildWrongFaction(boolean staff, Guild guild, Faction host) {
		return pick(
				staff,
				Reply.of("movement.join.cause-guild-wrong-faction"),
				Reply.of("movement.join.cause-guild-wrong-faction-named", "guild", guildId(guild), "faction", factionId(host)));
	}

	public static Reply causeGuildSupportStance(boolean staff, Guild guild, Faction host) {
		return pick(
				staff,
				Reply.of("movement.join.cause-guild-support-stance"),
				Reply.of("movement.join.cause-guild-support-stance-named", "guild", guildId(guild), "faction", factionId(host)));
	}

	public static Reply causeGuildLeaderAlreadyMember(boolean staff, Guild guild) {
		return pick(
				staff,
				Reply.of("movement.join.cause-guild-leader-already-member"),
				Reply.of("movement.join.cause-guild-leader-already-member-named", "guild", guildId(guild)));
	}

	public static Reply causeFactionsNotAllowed(boolean staff, Faction joining) {
		return pick(
				staff,
				Reply.of("movement.join.cause-factions-not-allowed"),
				Reply.of("movement.join.cause-factions-not-allowed-named", "joiner", factionId(joining)));
	}

	public static Reply causeOwnFaction(boolean staff, Faction host) {
		return pick(
				staff,
				Reply.of("movement.join.cause-own-faction"),
				Reply.of("movement.join.cause-own-faction-named", "faction", factionId(host)));
	}

	public static Reply causeNotVassal(boolean staff, Faction joining, Faction host) {
		return pick(
				staff,
				Reply.of("movement.join.cause-not-vassal"),
				Reply.of("movement.join.cause-not-vassal-named", "joiner", factionId(joining), "faction", factionId(host)));
	}

	public static Reply causeFactionSupportStance(boolean staff, Faction joining, Faction host) {
		return pick(
				staff,
				Reply.of("movement.join.cause-faction-support-stance"),
				Reply.of("movement.join.cause-faction-support-stance-named", "joiner", factionId(joining), "faction", factionId(host)));
	}

	public static Reply causeFactionLeaderAlreadyMember(boolean staff, Faction joining) {
		return pick(
				staff,
				Reply.of("movement.join.cause-faction-leader-already-member"),
				Reply.of("movement.join.cause-faction-leader-already-member-named", "joiner", factionId(joining)));
	}

	public static Reply unknownJoinType() {
		return Reply.of("movement.join.unknown-type");
	}
}
