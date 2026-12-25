package net.tfminecraft.simplefactions.managers.inventory;

import java.util.List;

import net.kyori.adventure.text.Component;
import net.tfminecraft.simplefactions.enums.GuildModifier;
import net.tfminecraft.simplefactions.messages.MenuText;

/** Presentation only: a reduction can be a benefit, and zero has no direction. */
final class EffectDisplay {
    private EffectDisplay() {}

    /** An amount in the colour of a benefit, a loss or neither. */
    static Component value(GuildModifier modifier, double value) {
        return shown(direction(modifier, value), value);
    }

    /** {@link #value} with a plus sign in front of an increase. */
    static Component change(GuildModifier modifier, double value) {
        return shown(direction(modifier, value), (value > 0 ? "+" : "") + value);
    }

    /** A range, which has a colour only when both ends point the same way. */
    static Component range(GuildModifier modifier, double first, double second, String shown) {
        int direction = direction(modifier, first);
        return shown(direction == direction(modifier, second) ? direction : 0, shown);
    }

    static void addWealth(List<String> lore, double amount, String source) {
        MenuText.add(lore, amount == 0 ? "menu.wealth.nothing" : amount > 0 ? "menu.wealth.gain" : "menu.wealth.loss",
                "amount", amount == 0 ? (Object) 0 : amount, "source", MenuText.coloured(source));
    }

    private static int direction(GuildModifier modifier, double value) {
        return value == 0 ? 0 : (value > 0) == modifier.isPositive() ? 1 : -1;
    }

    private static Component shown(int direction, Object value) {
        return MenuText.coloured(MenuText.text(direction == 0 ? "menu.value.neutral"
                : direction > 0 ? "menu.value.good" : "menu.value.bad", "value", value));
    }
}
