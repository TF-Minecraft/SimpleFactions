package net.tfminecraft.simplefactions.migration;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.logging.Level;

import org.bukkit.command.CommandSender;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.utils.Permissions;
import net.tfminecraft.tlibs.character.CharacterInfo;
import net.tfminecraft.tlibs.character.Characters;

/** {@code /f admin quarantine list} and {@code /f admin quarantine assign <recordId> <characterId>}. */
public final class QuarantineCommands {
    private record Snapshot(Path file, List<String> unresolved) {}
    private static volatile Snapshot snapshot = new Snapshot(null, List.of());

    private QuarantineCommands() {}

    /** Refreshed by migration and staff reads/writes, never by a tab request. */
    static void snapshot(Path file, Collection<Quarantine.Record> records) {
        snapshot = new Snapshot(file.toAbsolutePath().normalize(), records.stream()
                .filter(record -> !record.applied && record.assigned == null)
                .map(record -> record.id).toList());
    }

    public static List<String> complete(CommandSender sender, String[] args) {
        if (!Permissions.isAdmin(sender) || args.length < 2 || !args[0].equalsIgnoreCase("admin")) return List.of();
        List<String> candidates = List.of();
        if (args.length == 2) candidates = List.of("quarantine");
        else if (args[1].equalsIgnoreCase("quarantine")) {
            if (args.length == 3) candidates = List.of("list", "assign");
            else if (args.length == 4 && args[2].equalsIgnoreCase("assign")) {
                SimpleFactions plugin = SimpleFactions.getInstance();
                Snapshot current = snapshot;
                if (plugin != null && plugin.getDataFolder().toPath().resolve(CharacterMigration.QUARANTINE)
                        .toAbsolutePath().normalize().equals(current.file())) candidates = current.unresolved();
            }
        }
        String prefix = args[args.length - 1];
        return candidates.stream().filter(value -> value.regionMatches(true, 0, prefix, 0, prefix.length())).toList();
    }

    public static boolean matches(String[] args) {
        return args.length >= 2 && args[0].equalsIgnoreCase("admin") && args[1].equalsIgnoreCase("quarantine");
    }

    public static boolean handle(CommandSender sender, String[] args) {
        if (!Permissions.isAdmin(sender)) {
            Texts.send(sender, "common.no-permission");
            return true;
        }
        Path root = SimpleFactions.getInstance().getDataFolder().toPath();
        Quarantine quarantine;
        try {
            quarantine = Quarantine.load(root.resolve(CharacterMigration.QUARANTINE));
        } catch (IOException unreadable) {
            Texts.send(sender, "staff.admin.quarantine.unreadable", "error", unreadable.getMessage());
            return true;
        }
        if (args.length == 3 && args[2].equalsIgnoreCase("list")) {
            list(sender, quarantine);
        } else if (args.length == 5 && args[2].equalsIgnoreCase("assign")) {
            assign(sender, quarantine, args[3], args[4]);
        } else {
            Texts.send(sender, "staff.admin.quarantine.usage");
        }
        return true;
    }

    private static void list(CommandSender sender, Quarantine quarantine) {
        if (quarantine.records().isEmpty()) {
            Texts.send(sender, "staff.admin.quarantine.empty");
            return;
        }
        Texts.send(sender, "staff.admin.quarantine.heading");
        for (Quarantine.Record record : quarantine.records()) {
            Reply status = record.applied ? Reply.of("staff.admin.quarantine.given", "character", record.assigned)
                    : record.assigned != null ? Reply.of("staff.admin.quarantine.assigned", "character", record.assigned)
                    : Reply.of("staff.admin.quarantine.unresolved");
            int places = record.occurrences.size();
            Texts.send(sender, record.holdsLeader() ? "staff.admin.quarantine.line-leader" : "staff.admin.quarantine.line",
                    "id", record.id, "kind", record.kind, "name", record.original, "file", record.store,
                    "places", Reply.of(places == 1 ? "staff.admin.quarantine.place" : "staff.admin.quarantine.places", "count", places),
                    "status", status);
        }
    }

    private static void assign(CommandSender sender, Quarantine quarantine, String id, String character) {
        Quarantine.Record record = quarantine.get(id);
        if (record == null) {
            Texts.send(sender, "staff.admin.quarantine.unknown", "id", id);
            return;
        }
        if (record.applied) {
            Texts.send(sender, "staff.admin.quarantine.already-given", "id", id, "character", record.assigned);
            return;
        }
        String key = CharacterMigration.characterKey(character);
        if (key == null) {
            Texts.send(sender, "staff.admin.quarantine.not-an-id");
            return;
        }
        CharacterInfo info = Characters.info(Members.characterId(key)).orElse(null);
        if (info == null) {
            Texts.send(sender, "staff.admin.quarantine.no-character", "id", key);
            return;
        }
        record.assigned = key;
        try {
            quarantine.save();
        } catch (IOException failure) {
            SimpleFactions.getInstance().getLogger().log(Level.SEVERE, "Cannot save the quarantine", failure);
            Texts.send(sender, "staff.admin.quarantine.not-saved");
            record.assigned = null;
            return;
        }
        Texts.send(sender, "staff.admin.quarantine.goes-to", "id", id, "name", record.original, "character", Members.display(key));
    }
}
