package net.tfminecraft.simplefactions.war.campaign.raid;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.campaign.progression.CampaignSideService.CampaignSideRole;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidResults.LaunchResult;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleScheduleService;
import net.tfminecraft.simplefactions.war.core.Side;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.core.WarDevMode;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Reply;

public final class CampaignRaidLaunchAvailability {
	private CampaignRaidLaunchAvailability() {}

	public record LaunchAvailability(boolean enabled, List<String> loreLines) {}

	public static LaunchAvailability describe(War war, Faction faction, Instant now) {
		List<String> lore = new ArrayList<>();
		if (WarDevMode.isEnabled()) {
			MenuText.add(lore, "menu.raid.devmode");
		} else {
			boolean windowOpen = war != null && faction != null && now != null
					&& BattleScheduleService.isRaidWindowOpen(war, now);
			if (windowOpen) {
				MenuText.add(lore, "menu.raid.window-open");
			} else {
				MenuText.add(lore, "menu.raid.window-closed");
			}
		}

		CampaignSideRole coalition = coalitionForFaction(war, faction);
		if (coalition != null) {
			MenuText.add(lore, "menu.raid.quota-yours", "quota", quota(war, coalition, now));
			CampaignSideRole enemy = coalition.opposing();
			MenuText.add(lore, enemy == CampaignSideRole.AGGRESSOR ? "menu.raid.quota-attacker" : "menu.raid.quota-defender",
					"quota", quota(war, enemy, now));
		}

		if (war != null && CampaignRaidService.getActive(war) != null) {
			CampaignRaid active = CampaignRaidService.getActive(war);
			boolean hidden = CampaignRaidService.isMusterHiddenFromFaction(war, faction);
			if (!hidden) {
				if (active.getState() == CampaignRaidState.FIGHTING) {
					MenuText.add(lore, "menu.raid.fighting");
				} else if (active.getState() == CampaignRaidState.MUSTER) {
					MenuText.add(lore, "menu.raid.muster");
				}
			}
		}

		boolean enabled = war != null && faction != null && now != null
				&& CampaignRaidService.canLaunch(war, faction, now) == LaunchResult.STARTED;
		if (enabled) {
			MenuText.add(lore, "menu.raid.leader-only");
		}
		return new LaunchAvailability(enabled, List.copyOf(lore));
	}

	private static Reply quota(War war, CampaignSideRole coalition, Instant now) {
		boolean spent = CampaignRaidService.isSideQuotaUsed(war, coalition, now);
		return Reply.of(WarDevMode.isEnabled() ? "menu.raid.quota-bypassed"
				: spent ? "menu.raid.quota-spent" : "menu.raid.quota-left");
	}

	private static CampaignSideRole coalitionForFaction(War war, Faction faction) {
		if (war == null || faction == null) {
			return null;
		}
		Side side = war.getSide(faction);
		if (side == null) {
			return null;
		}
		if (side == war.getAttackers()) {
			return CampaignSideRole.AGGRESSOR;
		}
		return CampaignSideRole.DEFENDER;
	}
}
