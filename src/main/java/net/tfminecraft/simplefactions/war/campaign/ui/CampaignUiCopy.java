package net.tfminecraft.simplefactions.war.campaign.ui;

import java.time.LocalDate;

import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.enums.BattleSchedulePhase;
import net.tfminecraft.simplefactions.war.enums.CampaignBattleKind;
import net.tfminecraft.simplefactions.war.enums.CampaignPhase;
import net.tfminecraft.simplefactions.war.campaign.progression.BelligerentRole;
import net.tfminecraft.simplefactions.war.campaign.progression.postbattle.CampaignPostBattleChoiceService;
import net.tfminecraft.simplefactions.messages.MenuText;

public final class CampaignUiCopy {
	public static final String NAVY_BLOCKADE =
			"You need an operational port for a naval path. Source ships before the battle.";

	private CampaignUiCopy() {}

	/** The kind of a battle on the live map. The menus have their own texts for it. */
	public static String formatBattleKind(CampaignBattleKind kind) {
		if (kind == null) {
			return "Field Battle";
		}
		return switch (kind) {
			case FIELD -> "Field Battle";
			case SIEGE -> "Siege";
			case NAVAL -> "Naval Battle";
			case NAVAL_INVASION -> "Naval Invasion";
		};
	}

	public static String titleCasePhase(CampaignPhase phase) {
		if (phase == null) {
			return MenuText.word("menu.campaign.phase-invasion");
		}
		return MenuText.word(switch (phase) {
			case INVASION -> "menu.campaign.phase-invasion";
			case RETAKE -> "menu.campaign.phase-retake";
			case COUNTER_PUSH -> "menu.campaign.phase-counter-push";
		});
	}

	public static String formatInitiativeHolder(BelligerentRole holder) {
		return MenuText.word(holder == BelligerentRole.DEFENDER ? "menu.battle.defender" : "menu.battle.attacker");
	}

	public static String formatBattleDay(LocalDate date) {
		if (date == null) {
			return "-";
		}
		return String.format("%02d/%02d/%04d", date.getDayOfMonth(), date.getMonthValue(), date.getYear());
	}

	public static String resolveActivityStatus(War war) {
		return MenuText.word(activityStatus(war));
	}

	private static String activityStatus(War war) {
		if (war == null) {
			return "menu.campaign.status-between";
		}
		Battle battle = BattleManager.getByWarId(war.getId());
		if (battle != null && battle.hasStarted()) {
			return "menu.campaign.status-fighting";
		}
		if (CampaignPostBattleChoiceService.needsAnyChoice(war)) {
			return "menu.campaign.status-choice";
		}
		BattleSchedulePhase schedulePhase = war.getBattleSchedulePhase();
		if (schedulePhase == BattleSchedulePhase.BUILDUP) {
			return "menu.campaign.status-buildup";
		}
		if (schedulePhase == BattleSchedulePhase.VOTING) {
			return war.getBattleDay() != null ? "menu.campaign.status-day-set" : "menu.campaign.status-marking";
		}
		if (schedulePhase == BattleSchedulePhase.SCHEDULED) {
			return "menu.campaign.status-scheduled";
		}
		if (schedulePhase == BattleSchedulePhase.AUTORESOLVE_PENDING) {
			return "menu.campaign.status-autoresolve";
		}
		return "menu.campaign.status-between";
	}

	public static String navyBlockadeDeclareMessage() {
		return "§c" + NAVY_BLOCKADE;
	}

	public static String navalAutoLossBroadcast() {
		return "§eThe side on the offensive had no berthed navy at a committed port. §7The other side wins the naval slot.";
	}
}
