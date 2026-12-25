package net.tfminecraft.simplefactions.government.election;

import net.tfminecraft.simplefactions.messages.MenuText;

public enum Candidate {
    LEADER("menu.candidate.leader"),
    COUNCIL("menu.candidate.council");

    private final String key;

    public String getName() {
        return MenuText.word(key);
    }

    Candidate(String key) {
        this.key = key;
    }
}