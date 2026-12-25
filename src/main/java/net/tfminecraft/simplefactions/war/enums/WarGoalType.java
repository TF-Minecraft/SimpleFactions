package net.tfminecraft.simplefactions.war.enums;

import net.tfminecraft.simplefactions.messages.MenuText;

public enum WarGoalType {
	DE_JURE_ANNEX("de_jure_annex"),
	SUBJUGATE("subjugate"),
	TRANSFER_SUBJECT("transfer_subject"),
	WAR("war"),
	TRIBUTARY("tributary"),
	USURP("usurp"),
	OPEN_MARKET("open_market"),
	CHANGE_GOVERNMENT("change_government"),
	PILLAGE("pillage"),
	OVERTHROW("overthrow"),
	CHANGE_LAW("change_law"),
	CHANGE_TAX("change_tax"),
	FORCE_PEACE("force_peace"),
	INDEPENDENCE("independence"),
	NATIONHOOD("nationhood");

	private final String jsonId;

	WarGoalType(String jsonId) {
		this.jsonId = jsonId;
	}

	public String toJson() {
		return jsonId;
	}

	public String getDisplayName() {
		return MenuText.word(switch (this) {
			case DE_JURE_ANNEX -> "menu.war.goals.annex";
			case SUBJUGATE -> "menu.war.goals.subjugate";
			case TRANSFER_SUBJECT -> "menu.war.goals.transfer";
			case WAR -> "menu.war.goals.war";
			case TRIBUTARY -> "menu.war.goals.tributary";
			case USURP -> "menu.war.goals.usurp";
			case OPEN_MARKET -> "menu.war.goals.market";
			case CHANGE_GOVERNMENT -> "menu.war.goals.government";
			case PILLAGE -> "menu.war.goals.pillage";
			case OVERTHROW -> "menu.war.goals.overthrow";
			case CHANGE_LAW -> "menu.war.goals.law";
			case CHANGE_TAX -> "menu.war.goals.tax";
			case FORCE_PEACE -> "menu.war.goals.peace";
			case INDEPENDENCE -> "menu.war.goals.independence";
			case NATIONHOOD -> "menu.war.goals.nationhood";
		});
	}

	public boolean isMovementOrigin() {
		return this == OVERTHROW || this == CHANGE_LAW || this == CHANGE_TAX || this == FORCE_PEACE
				|| this == INDEPENDENCE || this == NATIONHOOD;
	}

	public static WarGoalType fromJson(String value) {
		if (value == null || value.isBlank()) return null;
		for (WarGoalType type : values()) {
			if (type.jsonId.equalsIgnoreCase(value)) return type;
		}
		return null;
	}
}
