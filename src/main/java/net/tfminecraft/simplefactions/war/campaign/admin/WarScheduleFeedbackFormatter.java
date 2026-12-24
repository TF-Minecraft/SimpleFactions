package net.tfminecraft.simplefactions.war.campaign.admin;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.campaign.progression.postbattle.CampaignPostBattleChoiceService;
import net.tfminecraft.simplefactions.war.campaign.progression.CampaignSideService;
import net.tfminecraft.simplefactions.war.campaign.schedule.CampaignScheduleService;
import net.tfminecraft.simplefactions.war.campaign.schedule.ScheduledCampaignBattle;
import net.tfminecraft.simplefactions.war.campaign.availability.LockedBattleDay;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleWindowService;

public final class WarScheduleFeedbackFormatter {
	private WarScheduleFeedbackFormatter() {
	}

	public static List<Reply> format(String subcommand, War war) {
		if (war == null || subcommand == null) {
			return List.of();
		}
		List<Reply> lines = new ArrayList<>();
		switch (subcommand.toLowerCase(Locale.ROOT)) {
			case "skipday", "lockday", "unlockday", "sethour" -> lines.add(formatBattleDays(war));
			case "setscheduled" -> lines.add(formatSetScheduled(war));
			case "battlecreate" -> lines.add(formatBattleCreate(war));
			case "battledelete" -> lines.add(formatBattleDelete(war));
			case "battlestart" -> lines.add(formatBattleStart(war));
			case "winbattle" -> lines.add(formatWinBattle(war));
			case "battlechoice", "defenderchoice", "pushchoice", "holdchoice" -> lines.add(formatBattleChoice(war));
			default -> {
				return List.of();
			}
		}
		appendCampaignBattleLine(war, lines);
		appendScheduleLines(war, lines);
		return lines;
	}

	private static Reply formatBattleDays(War war) {
		List<String> days = new ArrayList<>();
		for (LockedBattleDay day : war.getAvailability().battleDays()) {
			days.add(day.date() + (day.hour() == null ? "" : " " + BattleWindowService.formatHourLabel(day.hour())));
		}
		return Reply.of("war.admin.schedule.info-days", "days", days.isEmpty() ? "-" : String.join(", ", days),
				"phase", formatPhase(war));
	}

	private static Reply formatSetScheduled(War war) {
		return Reply.of("war.admin.schedule.info-scheduled", "time", formatInstant(war.getScheduledBattleAt()),
				"province", formatProvinceId(war.getScheduledBattleProvinceId()), "phase", formatPhase(war));
	}

	private static Reply formatBattleCreate(War war) {
		Battle battle = BattleManager.getByWarId(war.getId());
		String province = formatProvinceId(war.getScheduledBattleProvinceId());
		return battle == null
				? Reply.of("war.admin.schedule.info-created", "province", province, "phase", formatPhase(war))
				: Reply.of("war.admin.schedule.info-created-battle", "province", province, "phase", formatPhase(war),
						"battle", battle.getId());
	}

	private static Reply formatBattleDelete(War war) {
		Battle battle = BattleManager.getByWarId(war.getId());
		if (battle == null) {
			return Reply.of("war.admin.schedule.info-no-battle");
		}
		return Reply.of("war.admin.schedule.info-battle", "battle", battle.getId(), "started", battle.hasStarted());
	}

	private static Reply formatBattleStart(War war) {
		Battle battle = BattleManager.getByWarId(war.getId());
		if (battle == null) {
			return Reply.of("war.admin.schedule.info-no-battle");
		}
		return Reply.of("war.admin.schedule.info-battle", "battle", Texts.name(battle.getDisplayName()),
				"started", battle.hasStarted());
	}

	private static Reply formatWinBattle(War war) {
		return Reply.of(CampaignPostBattleChoiceService.needsAnyChoice(war)
						? "war.admin.schedule.info-won-choice" : "war.admin.schedule.info-won",
				"holder", war.getInitiativeHolder() != null
						? war.getInitiativeHolder().name().toLowerCase(Locale.ROOT) : "attacker",
				"phase", war.getCampaignPhase() != null ? war.getCampaignPhase().toJson() : "invasion");
	}

	private static Reply formatBattleChoice(War war) {
		return Reply.of("war.admin.schedule.info-choice",
				"holder", CampaignSideService.getInitiativeHolderCoalition(war).toJson(),
				"target", war.getPushTarget() != null ? war.getPushTarget().toJson() : "toward_objective");
	}

	private static void appendCampaignBattleLine(War war, List<Reply> lines) {
		Battle battle = BattleManager.getByWarId(war.getId());
		if (battle != null) {
			lines.add(Reply.of("war.admin.schedule.info-campaign-battle", "battle", battle.getId()));
		}
	}

	private static void appendScheduleLines(War war, List<Reply> lines) {
		appendLegScheduleLines(war, lines, CampaignScheduleService.ScheduleLeg.INVASION, Reply.of("war.admin.schedule.info-invasion"));
		appendLegScheduleLines(war, lines, CampaignScheduleService.ScheduleLeg.COUNTER, Reply.of("war.admin.schedule.info-counter"));
	}

	private static void appendLegScheduleLines(
			War war,
			List<Reply> lines,
			CampaignScheduleService.ScheduleLeg leg,
			Reply label) {
		if (!CampaignScheduleService.hasScheduleForLeg(war, leg)) {
			return;
		}
		lines.add(label);
		List<ScheduledCampaignBattle> schedule = CampaignScheduleService.scheduleListForLeg(war, leg);
		int currentIndex = CampaignScheduleService.scheduleIndexForLeg(war, leg);
		boolean activeLeg = leg == CampaignScheduleService.activeLeg(war);
		for (int index = 0; index < schedule.size(); index++) {
			ScheduledCampaignBattle slot = schedule.get(index);
			String fortId = slot.fortInstallationId() != null ? slot.fortInstallationId() : "-";
			String portId = slot.portInstallationId() != null ? slot.portInstallationId() : "-";
			lines.add(Reply.of(activeLeg && index == currentIndex
							? "war.admin.schedule.info-slot-current" : "war.admin.schedule.info-slot",
					"index", index,
					"province", slot.provinceId(),
					"kind", slot.kind().toJson(),
					"required", slot.required(),
					"fort", fortId,
					"port", portId));
		}
	}

	private static String formatPhase(War war) {
		return war.getBattleSchedulePhase().toJson();
	}

	private static String formatInstant(Instant instant) {
		if (instant == null) {
			return "-";
		}
		return instant.toString();
	}

	private static String formatProvinceId(Integer provinceId) {
		if (provinceId == null) {
			return "-";
		}
		return String.valueOf(provinceId);
	}
}
