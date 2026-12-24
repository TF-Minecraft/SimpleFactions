package net.tfminecraft.simplefactions.war.campaign.progression;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.declare.WarValidationResult;

public final class CampaignDeclareValidator {
	private CampaignDeclareValidator() {}

	public static WarValidationResult validateAttackerCanDeclare(Faction attacker) {
		if (attacker == null || attacker.getMilitary() == null) {
			return WarValidationResult.fail(Reply.of("war.declare.failed"));
		}
		if (attacker.getMilitary().getManpower(true) < 1) {
			return WarValidationResult.fail(Reply.of("war.declare.no-regiment"));
		}
		return WarValidationResult.ok();
	}
}
