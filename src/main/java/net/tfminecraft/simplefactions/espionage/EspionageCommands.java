package net.tfminecraft.simplefactions.espionage;

import net.tfminecraft.simplefactions.identity.Members;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.managers.inventory.EspionageView;
import net.tfminecraft.simplefactions.messages.Texts;

public final class EspionageCommands {
    private EspionageCommands() {}

    public static boolean reload(org.bukkit.command.CommandSender sender, String[] args) {
        if (!sender.hasPermission(EspionageConfig.reloadPermission())) {
            Texts.send(sender, "common.no-permission");
            return true;
        }
        if (args.length != 1) {
            Texts.send(sender, "espionage.admin.usage-reload");
            return true;
        }
        try {
            SpecialPositionsConfigFile.load(net.tfminecraft.simplefactions.SimpleFactions.plugin);
            int count = EspionageService.regenerateReports();
            Texts.send(sender, "espionage.admin.reloaded", "count", count);
        } catch (IllegalStateException exception) {
            Texts.send(sender, "espionage.admin.reload-failed");
            net.tfminecraft.simplefactions.SimpleFactions.plugin.getLogger().log(java.util.logging.Level.SEVERE,
                    "Espionage reload failed", exception);
        }
        return true;
    }

    public static boolean matches(String subcommand) {
        return subcommand.equalsIgnoreCase("espionage") || subcommand.equalsIgnoreCase("positions")
                || subcommand.equalsIgnoreCase("spymaster");
    }

    public static boolean handle(Player player, String[] args) {
        var faction = FactionManager.getByMember(Members.key(player));
        if (faction == null) {
            Texts.send(player, "faction.not-in-one");
            return true;
        }
        InventoryManager manager = new InventoryManager();
        if (args.length == 1) {
            var holder = EspionageService.spymaster(faction);
            if (!args[0].equalsIgnoreCase("positions") && holder != null && holder.isHolder(player.getUniqueId())) {
                EspionageView.settings(player, faction, manager);
            } else if (args[0].equalsIgnoreCase("positions")) EspionageView.positions(player, faction, manager);
            else EspionageView.spymasterOffice(player, faction, manager);
        } else if (args[0].equalsIgnoreCase("spymaster") && args.length == 4 && args[1].equalsIgnoreCase("share")) {
            var partner = args[2].equalsIgnoreCase("overlord") ? SharingPartner.OVERLORD
                    : args[2].equalsIgnoreCase("vassals") ? SharingPartner.VASSALS
                    : args[2].equalsIgnoreCase("allies") ? SharingPartner.ALLIES : null;
            var tier = args[3].equalsIgnoreCase("none") ? IntelligenceTier.UNKNOWN : IntelligenceTier.parse(args[3]);
            if (partner == null || tier == IntelligenceTier.UNKNOWN && !args[3].equalsIgnoreCase("none")) usage(player);
            else EspionageService.setSharing(player, faction, partner, tier);
        } else if (args[0].equalsIgnoreCase("spymaster") && args.length >= 2 && !args[1].equalsIgnoreCase("sabotage")
                && !args[1].equalsIgnoreCase("share")) {
            if (args[1].equalsIgnoreCase("remove")) {
                if (args.length == 2) EspionageService.remove(player, faction);
                else usage(player);
            }
            else {
                var candidate = Members.resolveOnline(player, String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)));
                if (candidate != null) EspionageService.appoint(player, faction, candidate);
            }
        } else if (args[0].equalsIgnoreCase("spymaster") && args.length == 4 && args[1].equalsIgnoreCase("sabotage")
                && (args[2].equalsIgnoreCase("offense") || args[2].equalsIgnoreCase("defense"))) {
            try {
                EspionageService.setSabotage(player, faction, args[2].equalsIgnoreCase("offense"), Integer.parseInt(args[3]));
            } catch (NumberFormatException exception) {
                usage(player);
            }
        } else usage(player);
        return true;
    }

    private static void usage(Player player) {
        Texts.send(player, "espionage.usage.office");
        Texts.send(player, "espionage.usage.sabotage");
        Texts.send(player, "espionage.usage.share");
    }

    /** Online members who could hold the office, completed by character name. */
    private static List<String> candidates(net.tfminecraft.simplefactions.objects.Faction faction, String[] args) {
        List<String> names = new ArrayList<>();
        for (String member : faction.getMembers())
            if (Members.isOnline(member) && EspionageService.eligible(faction, member)) names.add(Members.display(member));
        return Members.completions(names, args);
    }

    public static List<String> complete(Player player, String[] args) {
        List<String> choices = new ArrayList<>();
        var faction = FactionManager.getByMember(Members.key(player));
        if (faction == null || !args[0].equalsIgnoreCase("spymaster")) return choices;
        var holder = EspionageService.spymaster(faction);
        boolean isHolder = holder != null && holder.isHolder(player.getUniqueId());
        if (args.length == 2) {
            if (faction.isLeader(Members.key(player))) {
                choices.add("remove");
                choices.addAll(candidates(faction, args));
            }
            if (isHolder) choices.add("sabotage");
            if (isHolder && EspionageConfig.sharingAllowed()) choices.add("share");
        } else if (isHolder && args[1].equalsIgnoreCase("sabotage")) {
            if (args.length == 3) choices.addAll(List.of("offense", "defense"));
            if (args.length == 4) choices.addAll(List.of("0", "25", "50", "75", "100"));
        } else if (isHolder && args[1].equalsIgnoreCase("share")) {
            if (args.length == 3) choices.addAll(List.of("overlord", "vassals", "allies"));
            if (args.length == 4) choices.addAll(List.of("none", "rumours", "broad", "reliable", "detailed"));
        } else if (faction.isLeader(Members.key(player))) {
            // Later words of a character name with spaces.
            choices.addAll(candidates(faction, args));
        }
        String prefix = args[args.length - 1];
        choices.removeIf(choice -> !choice.regionMatches(true, 0, prefix, 0, prefix.length()));
        return choices;
    }
}
