package net.tfminecraft.simplefactions.loaders;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import net.tfminecraft.simplefactions.installation.InstallationKind;
import net.tfminecraft.simplefactions.installation.InstallationKindConfig;
import net.tfminecraft.simplefactions.installation.InstallationKindConfig.Level;

public final class InstallationConfigLoader {
    private static final Map<InstallationKind, InstallationKindConfig> byKind =
            new EnumMap<>(InstallationKind.class);
    private static int consentProximityBlocks = 20;
    private static int transferRequestTimeoutSeconds = 60;
    private static boolean buildProtection = false;

    private InstallationConfigLoader() {}

    public static void load(File installationsYaml) {
        Map<InstallationKind, InstallationKindConfig> nextKinds = new EnumMap<>(InstallationKind.class);

        FileConfiguration config = new YamlConfiguration();
        try {
            config.load(installationsYaml);
        } catch (IOException | InvalidConfigurationException e) {
            e.printStackTrace();
            throw failure("Failed to load installations.yml");
        }

        if (!config.contains("consent-proximity-blocks")) {
            throw failure("installations.yml consent-proximity-blocks is required");
        }
        if (!config.contains("transfer-request-timeout-seconds")) {
            throw failure("installations.yml transfer-request-timeout-seconds is required");
        }

        int nextConsentProximityBlocks = config.getInt("consent-proximity-blocks");
        int nextTransferRequestTimeoutSeconds = config.getInt("transfer-request-timeout-seconds");
        boolean nextBuildProtection = config.getBoolean("build-protection", false);
        if (nextConsentProximityBlocks < 0) {
            throw failure("installations.yml consent-proximity-blocks must be >= 0");
        }
        if (nextTransferRequestTimeoutSeconds <= 0) {
            throw failure("installations.yml transfer-request-timeout-seconds must be > 0");
        }

        Set<String> knownCategories = VehiclesConfigLoader.getCategoryIds();

        for (InstallationKind kind : InstallationKind.values()) {
            String key = kind.getCommandName();
            ConfigurationSection section = config.getConfigurationSection(key);
            if (section == null) {
                if (kind == InstallationKind.TRAIN_STATION) {
                    nextKinds.put(
                            kind,
                            new InstallationKindConfig(
                                    80,
                                    Map.of(
                                            1, new Level(5, 259200, Map.of("static_emplacements", 2)),
                                            2, new Level(35, 259200, Map.of("static_emplacements", 3)),
                                            3, new Level(100, 432000, Map.of("static_emplacements", 4)))));
                    continue;
                }
                throw failure("installations.yml missing required section: " + key);
            }

            if (!section.contains("daily-upkeep")) {
                throw failure("installations.yml " + key + ".daily-upkeep is required");
            }
            if (!section.contains("construction-time")) {
                throw failure("installations.yml " + key + ".construction-time is required");
            }
            if (!section.contains("radius")) {
                throw failure("installations.yml " + key + ".radius is required");
            }

            double dailyUpkeep = section.getDouble("daily-upkeep");
            int constructionTimeSeconds = section.getInt("construction-time");
            int radius = section.getInt("radius");

            if (!Double.isFinite(dailyUpkeep) || dailyUpkeep < 0) {
                throw failure("installations.yml " + key + ".daily-upkeep must be finite and >= 0");
            }
            if (constructionTimeSeconds <= 0) {
                throw failure("installations.yml " + key + ".construction-time must be > 0");
            }
            if (radius <= 0) {
                throw failure("installations.yml " + key + ".radius must be > 0");
            }

            ConfigurationSection slotsSection = section.getConfigurationSection("slots");
            if (slotsSection == null) {
                throw failure("installations.yml " + key + ".slots is required");
            }

            Map<String, Integer> categorySlots = readSlots(key, slotsSection, knownCategories);
            Map<Integer, Level> levels = new HashMap<>();
            levels.put(1, new Level(dailyUpkeep, constructionTimeSeconds, categorySlots));
            ConfigurationSection levelsSection = section.getConfigurationSection("levels");
            if (section.contains("levels") && levelsSection == null) {
                throw failure("installations.yml " + key + ".levels must be a section");
            }
            if (levelsSection != null) {
                Map<Integer, ConfigurationSection> parsedLevels = new HashMap<>();
                for (String levelKey : levelsSection.getKeys(false)) {
                    int level;
                    try {
                        level = Integer.parseInt(levelKey);
                    } catch (NumberFormatException e) {
                        throw failure("installations.yml " + key + ".levels." + levelKey
                                + " must be a level number >= 2");
                    }
                    if (level < 2
                            || parsedLevels.put(
                                    level, levelsSection.getConfigurationSection(levelKey)) != null) {
                        throw failure("installations.yml " + key + ".levels must start at 2 with no gaps");
                    }
                }
                for (int level = 2; level <= parsedLevels.size() + 1; level++) {
                    ConfigurationSection levelSection = parsedLevels.get(level);
                    if (levelSection == null) {
                        throw failure("installations.yml " + key + ".levels must start at 2 with no gaps");
                    }
                    String prefix = key + ".levels." + level;
                    if (!levelSection.contains("daily-upkeep")) {
                        throw failure("installations.yml " + prefix + ".daily-upkeep is required");
                    }
                    if (!levelSection.contains("construction-time")) {
                        throw failure("installations.yml " + prefix + ".construction-time is required");
                    }
                    double levelUpkeep = levelSection.getDouble("daily-upkeep");
                    int levelConstruction = levelSection.getInt("construction-time");
                    if (!Double.isFinite(levelUpkeep) || levelUpkeep < 0) {
                        throw failure("installations.yml " + prefix + ".daily-upkeep must be finite and >= 0");
                    }
                    if (levelConstruction <= 0) {
                        throw failure("installations.yml " + prefix + ".construction-time must be > 0");
                    }
                    ConfigurationSection levelSlots = levelSection.getConfigurationSection("slots");
                    if (levelSlots == null) {
                        throw failure("installations.yml " + prefix + ".slots is required");
                    }
                    levels.put(
                            level,
                            new Level(
                                    levelUpkeep,
                                    levelConstruction,
                                    readSlots(prefix, levelSlots, knownCategories)));
                }
            }

            nextKinds.put(kind, new InstallationKindConfig(radius, levels));
        }
        byKind.clear();
        byKind.putAll(nextKinds);
        consentProximityBlocks = nextConsentProximityBlocks;
        transferRequestTimeoutSeconds = nextTransferRequestTimeoutSeconds;
        buildProtection = nextBuildProtection;
    }

    private static Map<String, Integer> readSlots(
            String key,
            ConfigurationSection slotsSection,
            Set<String> knownCategories) {
        Map<String, Integer> categorySlots = new HashMap<>();
        for (String categoryId : slotsSection.getKeys(false)) {
            String normalizedCategoryId = categoryId.toLowerCase(java.util.Locale.ROOT);
            if (!knownCategories.contains(normalizedCategoryId)) {
                throw failure("installations.yml " + key + ".slots." + categoryId
                        + " references unknown vehicle category (check vehicles.yml categories)");
            }
            int capacity = slotsSection.getInt(categoryId);
            if (capacity < 0) {
                throw failure("installations.yml " + key + ".slots." + categoryId + " must be >= 0");
            }
            categorySlots.put(normalizedCategoryId, capacity);
        }
        return categorySlots;
    }

    public static double getDailyUpkeep(InstallationKind kind) {
        return getDailyUpkeep(kind, 1);
    }

    public static double getDailyUpkeep(InstallationKind kind, int level) {
        return require(kind).getDailyUpkeep(level);
    }

    public static int getConstructionTimeSeconds(InstallationKind kind) {
        return getConstructionTimeSeconds(kind, 1);
    }

    public static int getConstructionTimeSeconds(InstallationKind kind, int level) {
        return require(kind).getConstructionTimeSeconds(level);
    }

    public static int getRadius(InstallationKind kind) {
        return require(kind).getRadius();
    }

    public static int getConsentProximityBlocks() {
        return consentProximityBlocks;
    }

    public static int getTransferRequestTimeoutSeconds() {
        return transferRequestTimeoutSeconds;
    }

    /** Whether only the owning faction may build or dig inside an installation's radius. */
    public static boolean isBuildProtectionEnabled() {
        return buildProtection;
    }

    public static int getCategorySlotCapacity(InstallationKind kind, String categoryId) {
        return getCategorySlotCapacity(kind, 1, categoryId);
    }

    public static int getCategorySlotCapacity(InstallationKind kind, int level, String categoryId) {
        if (categoryId == null || categoryId.isEmpty()) {
            return 0;
        }
        Integer capacity = require(kind).getCategorySlots(level).get(categoryId.toLowerCase(java.util.Locale.ROOT));
        return capacity == null ? 0 : capacity;
    }

    public static Map<String, Integer> getCategorySlots(InstallationKind kind) {
        return getCategorySlots(kind, 1);
    }

    public static Map<String, Integer> getCategorySlots(InstallationKind kind, int level) {
        return require(kind).getCategorySlots(level);
    }

    public static int getMaximumLevel(InstallationKind kind) {
        return require(kind).getMaximumLevel();
    }

    public static Map<InstallationKind, InstallationKindConfig> getAll() {
        return Collections.unmodifiableMap(byKind);
    }

    private static InstallationKindConfig require(InstallationKind kind) {
        InstallationKindConfig config = byKind.get(kind);
        if (config == null) {
            throw new IllegalStateException(
                    "Installation config not loaded for kind " + kind.getCommandName());
        }
        return config;
    }

    private static IllegalStateException failure(String message) {
        if (Bukkit.getServer() != null) {
            Bukkit.getLogger().severe("[SimpleFactions] " + message);
        }
        return new IllegalStateException(message);
    }
}
