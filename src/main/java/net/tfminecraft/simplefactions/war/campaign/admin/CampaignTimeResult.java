package net.tfminecraft.simplefactions.war.campaign.admin;

import net.tfminecraft.simplefactions.messages.Reply;

public record CampaignTimeResult(boolean success, Reply message) {
	public static CampaignTimeResult ok(Reply message) {
		return new CampaignTimeResult(true, message);
	}

	public static CampaignTimeResult error(Reply message) {
		return new CampaignTimeResult(false, message);
	}
}
