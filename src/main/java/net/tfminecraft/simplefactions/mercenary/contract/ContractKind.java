package net.tfminecraft.simplefactions.mercenary.contract;

import net.tfminecraft.simplefactions.messages.MenuText;

/**
 * What a contract buys. The discriminator exists from the first version so the
 * assassin program could reuse this object instead of copying it.
 *
 * <p>Assassins have since been dropped from the roadmap, so {@link #ASSASSIN} is
 * vestigial: nothing constructs it and no code path branches on it. It is kept
 * because saved contracts persist {@code kind} by name, and because the seam costs
 * nothing if hired violence ever returns.
 */
public enum ContractKind {
    MERCENARY("menu.contract.mercenary"),
    ASSASSIN("menu.contract.assassination");

    private final String key;

    ContractKind(String key) {
        this.key = key;
    }

    public String getDisplay() {
        return MenuText.word(key);
    }
}
