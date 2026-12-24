package net.tfminecraft.simplefactions.war.campaign.raid;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import net.tfminecraft.simplefactions.testsupport.Said;
import org.junit.jupiter.api.Test;

import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidResults.JoinResult;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidResults.LaunchResult;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidResults.ValidateLaunchResult;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.installation.InstallationKind;
import net.tfminecraft.simplefactions.Cache;

class CampaignRaidMessagesTest {

	@Test
	void messageForLaunchResult_mapsWindowQuotaAndMutex() {
		int start = Cache.warRaidWindowStartHour;
		int end = Cache.warRaidWindowEndHour;
		Cache.warRaidWindowStartHour = 9;
		Cache.warRaidWindowEndHour = 20;
		try {
			// The configured end is the last hour raids can be called in, so the time shown is an hour later.
			Said.refusal("Campaign raids can only be called between 09:00 and 21:00, after the buildup and while no"
					+ " battle is being fought.",
					CampaignRaidMessages.messageForLaunchResult(LaunchResult.REJECTED_OUTSIDE_WINDOW));
		} finally {
			Cache.warRaidWindowStartHour = start;
			Cache.warRaidWindowEndHour = end;
		}
		assertEquals(
				CampaignRaidMessages.SIDE_QUOTA_SPENT,
				CampaignRaidMessages.messageForLaunchResult(LaunchResult.REJECTED_QUOTA_SPENT));
		assertEquals(
				CampaignRaidMessages.RAID_IN_PROGRESS,
				CampaignRaidMessages.messageForLaunchResult(LaunchResult.REJECTED_RAID_IN_PROGRESS));
		assertNull(CampaignRaidMessages.messageForLaunchResult(LaunchResult.STARTED));
	}

	@Test
	void messageForValidateResult_mapsInvalidSourceTargetAndKind() {
		assertEquals(
				CampaignRaidMessages.INVALID_SOURCE,
				CampaignRaidMessages.messageForValidateResult(ValidateLaunchResult.REJECTED_INVALID_SOURCE));
		assertEquals(
				CampaignRaidMessages.INVALID_TARGET,
				CampaignRaidMessages.messageForValidateResult(ValidateLaunchResult.REJECTED_INVALID_TARGET));
		assertEquals(
				CampaignRaidMessages.KIND_MISMATCH,
				CampaignRaidMessages.messageForValidateResult(ValidateLaunchResult.REJECTED_KIND_MISMATCH));
	}

	@Test
	void messageForJoinResult_mapsWarbandAndMuster() {
		assertEquals(
				CampaignRaidMessages.IN_WARBAND,
				CampaignRaidMessages.messageForJoinResult(JoinResult.REJECTED_IN_WARBAND));
		assertEquals(
				CampaignRaidMessages.OTHER_SIDE,
				CampaignRaidMessages.messageForJoinResult(JoinResult.REJECTED_OTHER_SIDE));
		assertEquals(
				CampaignRaidMessages.NOT_MUSTER,
				CampaignRaidMessages.messageForJoinResult(JoinResult.REJECTED_NOT_MUSTER));
	}

	@Test
	void buildRaidCalledMessage_containsTargetNameAndRaidId() {
		Faction launcher = mock(Faction.class);
		when(launcher.getName()).thenReturn("Attackers");
		Installation target = new Installation("port-def", "Harbor", InstallationKind.PORT, 20, 0, 0, 0L);

		String message = Said.text(CampaignRaidMessages.buildRaidCalledMessage(launcher, target, "harbor_raid"));

		assertNotNull(message);
		assertTrue(message.contains("Harbor"));
		assertTrue(message.contains("harbor_raid"));
		assertTrue(message.contains("/raid join"));
	}

	@Test
	void buildRaidStartedMessage_containsDisplayName() {
		Installation target = new Installation("port-def", "Harbor", InstallationKind.PORT, 20, 0, 0, 0L);
		assertTrue(Said.text(CampaignRaidMessages.buildRaidStartedMessage(target, "Harbor Raid")).contains("Harbor Raid"));
	}
}
