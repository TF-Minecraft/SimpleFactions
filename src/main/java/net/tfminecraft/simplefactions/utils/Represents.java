package net.tfminecraft.simplefactions.utils;

import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;

public class Represents {
    /** Their guild and what it is, for menus. */
    public static String represents(Faction f, String player) {
        Guild origin = FactionManager.getGuildByMember(player);
        if(origin == null) return "";
        return MenuText.text(isVassal(origin, f) ? "menu.represents.vassal" : origin.isBase() ? "menu.represents.capital" : "menu.represents.guild",
                "guild", Texts.name(origin.getName()), "type", MenuText.coloured(origin.getType().getName()));
    }

    /** The same in the wording of saved intelligence reports, which never changes. */
    public static String forReport(Faction f, String player) {
        Guild origin = FactionManager.getGuildByMember(player);
        if(origin == null) return "";
        return origin.getName() + (isVassal(origin, f) ? " §7(#4269a8Vassal§7)"
                : origin.isBase() ? " §7(#4ecc5eCapital§7)" : " §7("+origin.getType().getName()+"§7)");
    }

    private static boolean isVassal(Guild origin, Faction f) {
        return origin.getFaction().getOverlord() != null && RelationManager.isOnOverlordPath(origin.getFaction(), f);
    }
}
