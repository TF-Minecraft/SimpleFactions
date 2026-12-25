package net.tfminecraft.simplefactions.espionage;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.bukkit.entity.Player;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.objects.Faction;

/** One roster format for owned, staff and estimated views. Never sort foreign guilds by exact wealth. */
public final class RosterLore {
    private RosterLore() {}

    public static List<String> faction(Player viewer, Faction faction) { return build(viewer, faction, null); }
    public static List<String> guild(Player viewer, Guild guild) { return build(viewer, guild.getFaction(), guild); }

    private static List<String> build(Player viewer, Faction faction, Guild only) {
        boolean exact = EspionageService.canViewExact(viewer, faction);
        var report = exact ? null : EspionageService.report(viewer, faction);
        List<String> lore = new ArrayList<>();
        String title = faction.getRulerTitle();
        MenuText.add(lore, "menu.roster.ruler", "title", title == null || title.isBlank() ? MenuText.word("menu.roster.leader") : title,
                "leader", Texts.name(Members.display(viewer, faction.getLeader())));
        List<String> leaderOffices = exact ? java.util.Arrays.stream(SpecialPosition.values()).filter(office -> {
            var holder = faction.getEspionage().holder(office);
            return holder != null && faction.isLeader(holder.memberKey());
        }).map(SpecialPosition::label).toList() : report == null ? List.of() : report.details("office-holder", "leader-offices").stream().map(SpecialPosition::labelOf).toList();
        for (String office : leaderOffices) MenuText.add(lore, "menu.roster.office",
                "office", office, "member", Texts.name(Members.display(viewer, faction.getLeader())));
        List<Guild> guilds = new ArrayList<>(only == null ? faction.getGuildHandler().getGuilds() : List.of(only));
        guilds.sort(Comparator.comparing((Guild guild) -> !guild.isBase()).thenComparing(Comparator.comparing((Guild guild) -> {
            var wealth = exact ? guild.getWealth() : EspionageService.visibleValue(viewer, faction,
                    IntelligenceLedger.key(guild, "Wealth"), guild::getWealth);
            return wealth == null ? Double.NEGATIVE_INFINITY : wealth;
        }).reversed()).thenComparing(Guild::getName, String.CASE_INSENSITIVE_ORDER));
        for (Guild guild : guilds) {
            List<IntelligenceReport.RosterMember> entries;
            if (exact) entries = guild.getMembers().stream().filter(name -> !faction.isLeader(name)).map(name ->
                    new IntelligenceReport.RosterMember(Members.display(viewer, name), guild.getId(), guild.getName(), true, guild.isLeader(name),
                            java.util.Arrays.stream(SpecialPosition.values()).filter(office -> {
                                var holder = faction.getEspionage().holder(office);
                                return holder != null && name.equals(holder.memberKey());
                            }).toList())).toList();
            else entries = report == null || report.roster == null ? List.of() : report.roster.stream()
                    .filter(entry -> entry.guildId().equals(guild.getId()))
                    .filter(entry -> (entry.sampled() || report.exact("roster")) && report.allows("guild-members") && report.allows("roster")
                            || entry.guildLeader() && report.allows("guild-leader")
                            || !entry.offices().isEmpty() && report.allows("office-holder")).toList();
            lore.add("");
            if (guild.isBase() && guild.getType() != null) MenuText.add(lore, "menu.roster.base",
                    "guild", Texts.name(guild.getName()), "type", MenuText.coloured(guild.getType().getName()));
            else MenuText.add(lore, guild.isBase() ? "menu.roster.realm" : "menu.roster.guild", "guild", Texts.name(guild.getName()));
            var sorted = new ArrayList<>(entries);
            sorted.sort(Comparator.comparingInt((IntelligenceReport.RosterMember entry) ->
                    (entry.guildLeader() && (exact || report.allows("guild-leader")) ? 0
                            : !entry.offices().isEmpty() && (exact || report.allows("office-holder")) ? 1 : 2))
                    .thenComparing(IntelligenceReport.RosterMember::character, String.CASE_INSENSITIVE_ORDER));
            for (var entry : sorted) {
                List<String> roles = new ArrayList<>();
                if (entry.guildLeader() && (exact || report.allows("guild-leader"))) roles.add(MenuText.word("menu.roster.guild-leader"));
                if (exact || report.allows("office-holder")) entry.offices().forEach(office -> roles.add(office.label()));
                if (roles.isEmpty()) MenuText.add(lore, "menu.roster.member", "member", entry.character());
                else MenuText.add(lore, "menu.roster.office", "office", String.join(" / ", roles), "member", entry.character());
            }
            if (!exact && entries.isEmpty() && !guild.isMember(faction.getLeader())) MenuText.add(lore, "menu.roster.unknown");
        }
        return lore;
    }
}
