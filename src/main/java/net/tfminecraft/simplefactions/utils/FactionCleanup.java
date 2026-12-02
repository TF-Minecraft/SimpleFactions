package net.tfminecraft.simplefactions.utils;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntPredicate;

import org.bukkit.Bukkit;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.inactivity.AccountActivity;
import net.tfminecraft.simplefactions.inactivity.InactivityRules;
import net.tfminecraft.simplefactions.objects.Faction;

public class FactionCleanup {

    private static final File LOGIN_FILE = new File("plugins/SimpleFactions/Cache", "logins.json");
    private static Map<String, Integer> offlineDays;

    /**
     * The new day's count for every member: the whole days since its player's account was last
     * on with any character ({@link AccountActivity}). A member whose account is unknown counts a
     * day for each new day its own character is not played, as before.
     */
    public static void advanceOfflineDays(List<Faction> factions) {
        try {
            restoreOfflineDays(planOfflineDays(factions == null ? List.of() : factions));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /** Pure day snapshot; recovery applies this exact map instead of incrementing it again. */
    public static Map<String, Integer> planOfflineDays(List<Faction> factions) throws IOException {
        if (!ensureLoaded()) throw new IOException("Cannot read offline days");
        Map<String, Integer> result = new HashMap<>(offlineDays);
        for (Faction faction : factions) {
            if (faction == null) continue;
            for (String member : faction.getMembers()) {
                if (InactivityRules.isTrackedMember(member)) result.putIfAbsent(member, 0);
            }
        }
        long now = System.currentTimeMillis();
        Map<UUID, Integer> seen = new HashMap<>();
        result.replaceAll((member, days) -> {
            int account = AccountActivity.daysOffline(member, now, seen);
            if (account != AccountActivity.UNKNOWN) return account;
            return isOnline(member) ? 0 : Math.addExact(days == null ? 0 : days, 1);
        });
        return result;
    }

    /**
     * Sets each member's count to its account's days offline where that is known and the account
     * is away, so a member whose player played another character is not marked inactive. Server thread.
     */
    public static void syncAccounts(List<Faction> factions, long now) {
        if (factions == null || !ensureLoaded()) return;
        Map<UUID, Integer> seen = new HashMap<>();
        boolean changed = false;
        for (Faction faction : factions) {
            if (faction == null) continue;
            for (String member : faction.getMembers()) {
                int account = AccountActivity.daysOffline(member, now, seen);
                // An account on now is left to the login, which reads the count before resetting it.
                if (account == AccountActivity.UNKNOWN || account == 0) continue;
                Integer before = offlineDays.put(member, account);
                if (before == null || before != account) changed = true;
            }
        }
        if (!changed) return;
        try {
            saveOfflineDays(offlineDays);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static void restoreOfflineDays(Map<String, Integer> values) throws IOException {
        net.tfminecraft.simplefactions.database.DurableJson.write(LOGIN_FILE.toPath(), values);
        offlineDays = new HashMap<>(values);
    }

    public static int daysOffline(String member) {
        if (member == null) return 0;
        if (!ensureLoaded()) return 0;
        Integer days = offlineDays.get(member);
        return days == null ? 0 : days;
    }

    /** Members whose offline day count matches, in one pass over the day counts. Server thread. */
    public static List<String> membersOffline(IntPredicate days) {
        if (!ensureLoaded()) return List.of();
        List<String> members = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : offlineDays.entrySet()) {
            Integer count = entry.getValue();
            if (days.test(count == null ? 0 : count)) members.add(entry.getKey());
        }
        return members;
    }

    /** Every character of an account that just came on counts as active again. */
    public static void ping(java.util.Collection<String> members) {
        if (members == null || members.isEmpty()) return;
        try {
            if (!ensureLoaded()) return;
            for (String member : members) {
                if (member != null && !member.isBlank()) offlineDays.put(member, 0);
            }
            saveOfflineDays(offlineDays);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static void ping(String member) {
        if (member == null || member.isBlank()) return;
        try {
            if (!ensureLoaded()) return;
            offlineDays.put(member, 0);
            saveOfflineDays(offlineDays);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static boolean ensureLoaded() {
        if (offlineDays != null) return true;
        try {
            Map<String, Integer> loaded = loadOfflineDays();
            if (loaded == null) return false;
            offlineDays = loaded;
            return true;
        } catch (IOException e) {
            e.printStackTrace();
            return false;
        }
    }

    private static boolean isOnline(String member) {
        return Bukkit.getServer() != null && Members.isOnline(member);
    }

    private static Map<String, Integer> loadOfflineDays() throws IOException {
        if (!LOGIN_FILE.exists()) {
            LOGIN_FILE.getParentFile().mkdirs();
            LOGIN_FILE.createNewFile();
            return new HashMap<>();
        }

        try (FileReader reader = new FileReader(LOGIN_FILE)) {
            Type mapType = new TypeToken<Map<String, Integer>>() {}.getType();
            Map<String, Integer> loaded = new Gson().fromJson(reader, mapType);
            return loaded == null ? new HashMap<>() : loaded;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private static void saveOfflineDays(Map<String, Integer> data) throws IOException {
        File parent = LOGIN_FILE.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        if (!LOGIN_FILE.exists()) {
            LOGIN_FILE.createNewFile();
        }
        try (FileWriter writer = new FileWriter(LOGIN_FILE)) {
            new Gson().toJson(data, writer);
        }
    }
}
