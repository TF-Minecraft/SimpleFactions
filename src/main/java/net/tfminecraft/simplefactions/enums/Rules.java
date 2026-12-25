package net.tfminecraft.simplefactions.enums;

import net.tfminecraft.simplefactions.messages.MenuText;

public enum Rules {
    CAN_HAVE_VASSALS("menu.rule.can-have-vassals", true),
    CAN_MAKE_FEDERATION("menu.rule.can-make-federation", false),
    LEADER_CAN_BE_ON_COUNCIL("menu.rule.leader-can-be-on-council", true),
    LEADER_ELECTIONS("menu.rule.leader-elections", false), //Implemented
    HAS_COUNCIL("menu.rule.has-council", false), //Implemented
    APPOINTED_COUNCIL("menu.rule.appointed-council", false), //Implemented
    WEALTH_BASED_COUNCIL("menu.rule.wealth-based-council", false), //Implemented
    ELECTED_COUNCIL("menu.rule.elected-council", false), //Implemented
    CITIZEN_TAX("menu.rule.citizen-tax", true), //Implemented
    VASSAL_TAX("menu.rule.vassal-tax", true), //Implemented
    GUILD_TAX("menu.rule.guild-tax", true), //Implemented
    DIVIDEND_TAX("menu.rule.dividend-tax", true), //Implemented
    TARIFFS("menu.rule.tariffs", true), //Implemented
    VEHICLE_TAX("menu.rule.vehicle-tax", true), //Implemented
    REGISTRATION_FEE("menu.rule.registration-fee", true), //Implemented
    TRANSFER_FEE("menu.rule.transfer-fee", true), //Implemented
    VASSAL_VOTING_RIGHTS("menu.rule.vassal-voting-rights", true), //Implemented
    CAN_FAVOUR("menu.rule.can-favour", true),
    CAN_REPRESS("menu.rule.can-repress", true),
    CLOSED_BORDERS("menu.rule.closed-borders", false), //Implemented
    OPEN_BORDERS("menu.rule.open-borders", false), //Implemented
    CAN_RECRUIT_PROFESSIONAL_ARMY("menu.rule.can-recruit-professional-army", true),
    NO_COUNCIL("menu.rule.no-council", false); //Implemented

    private final String key;
    private final boolean absentTrue;

    Rules(String key, boolean absentTrue) {
        this.key = key;
        this.absentTrue = absentTrue;
    }

    public String getDisplay() {
        return MenuText.word(key);
    }

    public boolean trueIfAbsent() {
        return absentTrue;
    }
}

