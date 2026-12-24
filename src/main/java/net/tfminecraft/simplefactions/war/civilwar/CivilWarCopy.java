package net.tfminecraft.simplefactions.war.civilwar;

import net.tfminecraft.simplefactions.messages.Reply;

public final class CivilWarCopy {
	private CivilWarCopy() {}

	public static final Reply COULD_NOT_START = Reply.of("war.civil.could-not-start");
	public static final Reply UNMAPPABLE_CAUSE = Reply.of("war.civil.unmappable-cause");
	public static final Reply LAND_SPLIT_FAILED = Reply.of("war.civil.land-split-failed");
	public static final Reply NO_PORT_ON_SEA = Reply.of("war.civil.no-port");
	public static final Reply ONE_PROVINCE_HOST_GUILD =
			Reply.of("war.civil.one-province-guild");
	public static final Reply ALREADY_IN_CIVIL_WAR =
			Reply.of("war.civil.already");
	public static final Reply HOST_IS_WAR_PAYLOAD =
			Reply.of("war.civil.host-is-payload");
	public static final Reply CANNOT_CLAIM = Reply.of("war.civil.cannot-claim");
	public static final Reply CANNOT_UNCLAIM = Reply.of("war.civil.cannot-unclaim");
	public static final Reply CANNOT_STEAL = Reply.of("war.civil.cannot-steal");
	public static final Reply DECLARE_VS_CIVIL_WAR =
			Reply.of("war.civil.declare-against");
	public static final Reply VASSALAGE_LAW_MISSING =
			Reply.of("war.civil.law-missing");

	public static Reply cooldown(String remaining) {
		return Reply.of("war.civil.too-recent", "time", remaining);
	}
}