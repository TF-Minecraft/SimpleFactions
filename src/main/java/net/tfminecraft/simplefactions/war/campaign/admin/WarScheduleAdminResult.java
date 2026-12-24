package net.tfminecraft.simplefactions.war.campaign.admin;

import java.util.List;
import net.tfminecraft.simplefactions.messages.Reply;

public record WarScheduleAdminResult(boolean success, Reply message, List<Reply> details) {
	public static WarScheduleAdminResult ok(Reply message) {
		return new WarScheduleAdminResult(true, message, List.of());
	}

	public static WarScheduleAdminResult error(Reply message) {
		return new WarScheduleAdminResult(false, message, List.of());
	}
}
