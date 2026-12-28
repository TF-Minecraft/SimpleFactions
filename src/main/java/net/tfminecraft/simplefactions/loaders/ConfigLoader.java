package net.tfminecraft.simplefactions.loaders;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;

import org.bukkit.Bukkit;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.guild.income.TradeUpkeep;
import net.tfminecraft.simplefactions.map.export.ChapterIdentity;
import net.tfminecraft.simplefactions.war.battle.enums.BattleLootMode;
import net.tfminecraft.simplefactions.war.battle.enums.DefenderRespawnMode;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleWindowService;
import net.tfminecraft.simplefactions.managers.inventory.AvailabilityView;
import net.tfminecraft.simplefactions.war.enums.WarGoalType;
import net.tfminecraft.simplefactions.enums.Scope;
import net.tfminecraft.simplefactions.enums.Terrain;
import net.tfminecraft.simplefactions.laws.LawEffect;

public class ConfigLoader {
	private static boolean loadMapUploadEnabled(FileConfiguration config) {
		if (!config.isSet("enable-map-upload")) {
			return true;
		}
		if (!config.isBoolean("enable-map-upload")) {
			if (Bukkit.getServer() != null) {
				Bukkit.getLogger().warning(
						"[SimpleFactions] enable-map-upload must be a boolean; disabling uploads.");
			}
			return false;
		}
		return config.getBoolean("enable-map-upload", false);
	}

	private static boolean loadInactivityKicksEnabled(String rawYaml, FileConfiguration config) {
		if (!config.isSet("enable-inactivity-kicks")) {
			if (hasExplicitTopLevelKey(rawYaml, "enable-inactivity-kicks")) {
				throw new IllegalStateException("enable-inactivity-kicks must be a boolean (true or false)");
			}
			return true;
		}
		if (!config.isBoolean("enable-inactivity-kicks")) {
			throw new IllegalStateException("enable-inactivity-kicks must be a boolean (true or false)");
		}
		return config.getBoolean("enable-inactivity-kicks", true);
	}

	private static boolean hasExplicitTopLevelKey(String rawYaml, String key) {
		if (rawYaml == null || rawYaml.isEmpty()) {
			return false;
		}
		Object parsed = new org.yaml.snakeyaml.Yaml(
				new org.yaml.snakeyaml.constructor.SafeConstructor(new org.yaml.snakeyaml.LoaderOptions()))
				.load(rawYaml);
		return parsed instanceof java.util.Map<?, ?> map && map.containsKey(key);
	}

	private static void loadInstallationTrade(FileConfiguration config) {
		org.bukkit.configuration.ConfigurationSection section =
				config == null ? null : config.getConfigurationSection("installation-trade");
		if (section == null && config != null && config.getConfigurationSection("supply-hubs") != null) {
			section = config.getConfigurationSection("supply-hubs");
			Bukkit.getLogger().info("[SimpleFactions] Reading transport and corridor-share from supply-hubs. Rename that section to installation-trade.");
		}
		double corridor = section == null ? 0.5 : section.getDouble("corridor-share", 0.5);
		Cache.supplyHubCorridorShare = Double.isFinite(corridor) ? Math.max(0, Math.min(1, corridor)) : 0.5;
		net.tfminecraft.simplefactions.guild.hub.HubTransport.loadConfig(config);
		net.tfminecraft.simplefactions.guild.hub.OpenTrackSettings.load(config);
	}

	public void loadConfig(File configFile) {
		LoadedYaml loaded = loadYamlWithRaw(configFile);
		FileConfiguration config = loaded.config;
		validateBattlePresenceConfig(config);
		validateBattleTemplateDefaultsConfig(config);
		Cache.mapRef = config.getString("map-reference", "main");
		Cache.chapterId = ChapterIdentity.normalizeId(config.getString("map-id"));
		Cache.chapterName = ChapterIdentity.normalizeName(config.getString("map-name"));
		Cache.worldName = config.getString("world-name", "TFMC_Map");
		net.tfminecraft.simplefactions.government.stability.StabilityTuning.load(config);

		Cache.maxMembers = config.getInt("max-members", 64);
		Cache.maxWealthPrestige = config.getInt("max-prestige-from-wealth", 1000);
		Cache.prestigePerTradePower = config.getDouble("prestige-per-trade-power", 2.0);
		Cache.prestigeFromTradeSoftCap = config.getDouble("prestige-from-trade-soft-cap", 2000);
		Cache.prestigeFromTradeFalloff = config.getDouble("prestige-from-trade-falloff", 0.1);
		Cache.prosperitySoftCap = config.getDouble("prosperity-soft-cap", 80);
		Cache.prosperitySoftCapScale = config.getDouble("prosperity-soft-cap-scale", 20);
		double maxTradeUpkeep = config.getDouble("max-trade-upkeep", TradeUpkeep.DEFAULT_MAX);
		Cache.maxTradeUpkeep = TradeUpkeep.sanitizeMax(maxTradeUpkeep);
		if (Double.compare(Cache.maxTradeUpkeep, maxTradeUpkeep) != 0) {
			Bukkit.getLogger().warning("[SimpleFactions] max-trade-upkeep must be finite and 0 or more, using " + TradeUpkeep.DEFAULT_MAX);
		}
		Cache.maxPlaytimePrestigeExponent = config.getDouble("max-prestige-playtime-exponent", 5);
		Cache.memberShareWindowDays = Math.max(1, config.getInt("member-share-window-days", 30));
		double heirWait = config.getDouble("held-realm-heir-wait-hours", 24);
		Cache.heldRealmHeirWaitHours = Double.isFinite(heirWait) ? Math.max(0, heirWait) : 24;
		Cache.bankBlock = config.getString("bank-block", "v.lodestone");
		Cache.maxExtraNodeCapacity = config.getInt("max-extra-node-capacity", 0);
		
		Cache.deJureRequirement = config.getDouble("de-jure-requirement", 100.0);
		Cache.lawSwitchLockDays = config.getDouble("law-switch-lock-days", 3.0);
		Cache.maxUntitledProvinces = config.getInt("max-untitled-provinces", 5);
		Cache.maxFreeTitles = config.getInt("max-free-titles", 3);
		Cache.mapEnabled = config.getBoolean("enable-map", false);
		Cache.provincesEnabled = config.getBoolean("enable-provinces", true);
		Cache.chronicleEnabled = config.getBoolean("enable-chronicle", true);
		if (!Cache.provincesEnabled) {
			Cache.mapEnabled = false;
		}
		Cache.setMapUploadEnabled(loadMapUploadEnabled(config));
		Cache.inactivityKicksEnabled = loadInactivityKicksEnabled(loaded.raw, config);

		Cache.provinceCost = config.getInt("province-cost", 50);
		Cache.dividendRequirePreviousTickMembership =
				config.getBoolean("dividend-require-previous-tick-membership", true);

		Cache.capitalMoveCost = config.getDouble("capital-move-cost", 100.0);

		Cache.mercenaryFormationCost = config.getDouble("mercenary-formation-cost", 100.0);
		Cache.mercenaryFormationSeconds = config.getInt("mercenary-formation-seconds", 86400);
		Cache.mercenarySlotUpkeep = config.getDouble("mercenary-slot-upkeep", 8.0);
		Cache.mercenaryMinPricePerBattle = config.getDouble("mercenary-min-price-per-battle", 50.0);
		Cache.mercenaryMinPricePerDay = config.getDouble("mercenary-min-price-per-day", 10.0);
		Cache.mercenaryMaxContractDays = config.getInt("mercenary-max-contract-days", 14);
		Cache.mercenaryDefaultBreachRefund = config.getDouble("mercenary-default-breach-refund", 500.0);
		loadInstallationTrade(config);

		Cache.settlementLargePopulationThreshold = config.getInt("settlement-large-population-threshold", 8);
		Cache.portSeaProximityBlocks = config.getInt("port-sea-proximity-blocks", 20);

		Cache.loggingEnabled = config.getBoolean("logging", true);
		Cache.wipeLog = config.getBoolean("wipe-log", true);

		Cache.battleProvincePollIntervalTicks = config.getInt("battle.province_poll_interval_ticks", 20);
		Cache.battleProvinceLeaveCountdownSeconds = config.getInt("battle.province_leave_countdown_seconds", 10);
		Cache.battleProvinceBlockProtectionEnabled =
				config.getBoolean("battle.province_block_protection_enabled", false);
		Cache.battleCaptureMinPlayers = config.getInt("battle.capture_min_players", 1);
		Cache.battleRetreatMinElapsedSeconds = config.getInt("battle.retreat_min_elapsed_seconds", 1200);
		Cache.battleSignupReminderSecondsBefore = loadReminderOffsets(
				config,
				"battle.signup_reminder_seconds_before",
				List.of(1800, 600, 300, 60));
		Cache.battleSiegeContestDurationSeconds = config.getInt("battle.siege.contest_duration_seconds", 180);
		Cache.battleRaidDefenderRespawnModeDefault = DefenderRespawnMode.fromJson(
				config.getString("battle.raid.defender_respawn_mode_default", "INFINITE"));
		if (Cache.battleRaidDefenderRespawnModeDefault == null) {
			Cache.battleRaidDefenderRespawnModeDefault = DefenderRespawnMode.INFINITE;
		}
		Cache.battleCampaignTemplateField = config.getString("battle.campaign_template.field", "field_default");
		Cache.battleCampaignTemplateSiege = config.getString("battle.campaign_template.siege", "siege_default");
		Cache.battleCampaignTemplateRaid = config.getString("battle.campaign_template.raid", "raid_template");
		Cache.battleItemDurabilityMultiplier = clampUnit(
				config.getDouble("battle.item_durability_multiplier", 0.2));
		Cache.battleEmptySideGraceSeconds = Math.max(0, config.getInt("battle.empty_side_grace_seconds", 300));
		Cache.battleTimeCapEnabled = config.getBoolean("battle.time_cap_enabled", false);
		Cache.battleTimeCapMinutes = config.getInt("battle.time_cap_minutes", 120);
		Cache.battleControlEnabled = config.getBoolean("battle.control.enabled", true);
		Cache.battleControlTarget = Math.max(1, config.getInt("battle.control.target", 1000));
		Cache.battleControlPerSecond = Math.max(0.0, config.getDouble("battle.control.per_second", 0.5));
		Cache.battleControlAllPointsMultiplier = Math.max(1.0,
				config.getDouble("battle.control.all_points_multiplier", 4.0));

		Cache.branchUpgradeCost = config.getDouble("branch-upgrade-cost", 100.0);
		Cache.branchUpgradeExponent = config.getDouble("branch-upgrade-exponent", 1.1);
		Cache.elevationBase = nonNegative(config.getDouble("elevation-base", 25.0), 25.0);
		Cache.elevationSizeMultiplier = nonNegative(config.getDouble("elevation-size-multiplier", 1.0), 1.0);
		Cache.elevationExponent = nonNegative(config.getDouble("elevation-exponent", 1.1), 1.1);
		Cache.evictionMultiplier = nonNegative(config.getDouble("eviction-multiplier", 2.0), 2.0);
		Cache.votingBlock = config.getString("voting-block", "iaf(tfmc:voting_booth)");
		Cache.baseYear = config.getString("starting-year", "372 AE");

		if(config.contains("terrain-modifiers")) {
			for(String s : config.getStringList("terrain-modifiers")) {
				String[] args = s.split("\\s+");
				if(args.length != 2) continue;
				try {
					Cache.tradeCarry.put(Terrain.valueOf(args[0].toUpperCase(Locale.ROOT)), Double.parseDouble(args[1]));
				} catch (Exception e) {
					// TODO: handle exception
					Bukkit.getLogger().info("Could not parse "+s);
				}
			}
		}
		
		if(config.contains("icons")) {
			for(String s : config.getStringList("icons")) {
				int opening = s.indexOf('(');
				if (opening <= 0 || !s.endsWith(")") || opening == s.length() - 2) {
					Bukkit.getLogger().warning("[SimpleFactions] Could not parse icon " + s);
					continue;
				}
				String id = s.substring(0, opening).trim();
				String path = s.substring(opening + 1, s.length() - 1).trim();
				if (id.isEmpty() || path.isEmpty()) continue;
				Cache.icons.put(id, path);
			}
		}

		org.bukkit.configuration.ConfigurationSection effects = config.getConfigurationSection("base-effects");
		if(effects != null) {
            for(String s : effects.getKeys(false)) {
                try {
                    Scope scope = Scope.valueOf(s.toUpperCase(Locale.ROOT));
                    Cache.baseEffects.put(scope, new LawEffect(scope, config.getConfigurationSection("base-effects."+s)));
                } catch (Exception e) {
                    Bukkit.getLogger().info("[SimpleFactions] could not parse modifier for scope "+s);
                    // TODO: handle exception
                }
            }
        }
	}

	public void loadWar(File warFile) {
		FileConfiguration config = loadYaml(warFile);
		if (!config.contains("war") && warFile != null && warFile.getParentFile() != null) {
			FileConfiguration fromConfig = loadYaml(new File(warFile.getParentFile(), "config.yml"));
			if (fromConfig != null && fromConfig.contains("war")) {
				config = fromConfig;
			}
		}
		validateBattleScheduleConfig(config);
		validateCampaignRaidConfig(config);
		validateWarDevmodeConfig(config);
		Cache.warRequireDeclareCode = config.getBoolean("war.require_declare_code", false);
		Cache.warDeclareCodeTimeoutSeconds =
				Math.max(1, config.getInt("war.declare_code_timeout_seconds", 10));
		Cache.warDeclareOpinionThreshold = config.getInt("war.declare_opinion_threshold", -50);
		Cache.warInitiativeFactor = config.getDouble("war.initiative_factor", 1.5);
		Cache.warPortSeaZocRadius = config.getInt("war.port_sea_zoc_radius", 2);
		Cache.warReparationsIncomePercent = config.getDouble("war.reparations.income_percent", 25);
		Cache.warReparationsDays = config.getInt("war.reparations.days", 10);
		Cache.warTruceDays = Math.max(0, config.getInt("war.truce.days", 10));
		Cache.warHistoryEnabled = config.getBoolean("war.history.enabled", true);
		Cache.warActionsEnabled = config.getBoolean("war.history.actions_enabled", true);
		Cache.warGoalMaxBattles = new EnumMap<>(WarGoalType.class);
		for (WarGoalType goal : WarGoalType.values()) {
			int maxBattles = config.getInt("war.goals." + goal.name() + ".max_battles_per_leg", -1);
			if (maxBattles < 0) {
				maxBattles = config.getInt("war.goals." + goal.toJson() + ".max_battles_per_leg", -1);
			}
			if (maxBattles < 0) {
				maxBattles = config.getInt("war.goals." + goal.name() + ".max_battles", -1);
			}
			if (maxBattles < 0) {
				maxBattles = config.getInt("war.goals." + goal.toJson() + ".max_battles", 4);
			}
			if (maxBattles > Cache.MAX_BATTLES_PER_LEG) {
				if (Bukkit.getServer() != null) {
					Bukkit.getLogger().warning("[SimpleFactions] war.goals." + goal.name()
							+ " max_battles_per_leg=" + maxBattles + " exceeds cap "
							+ Cache.MAX_BATTLES_PER_LEG + "; clamping.");
				}
				maxBattles = Cache.MAX_BATTLES_PER_LEG;
			}
			Cache.warGoalMaxBattles.put(goal, maxBattles);
		}
		Cache.openMarketDefenderMustNotHave = warGoalStringList(config, "defender_must_not_have");
		Cache.openMarketAttackerMustNotHave = warGoalStringList(config, "attacker_must_not_have");
		Cache.openMarketApplyDefenderLaw = warGoalString(config, "apply_defender_law");
		Cache.civilWarVassalageGroup = config.getString("war.civil_war.vassalage_group", "vassalage");
		Cache.civilWarVassalageLaw = config.getString("war.civil_war.vassalage_law", "inclusive");
		Cache.pillageRangeProvinces = pillageInt(config, "range_provinces", 3);
		Cache.pillageLootDays = pillageInt(config, "loot_days", 10);
		Cache.pillageTradeHitPercent = pillageDouble(config, "trade_hit_percent", -100);
		Cache.pillageTradeHitDays = pillageInt(config, "trade_hit_days", 10);
		Cache.warFirstBattleAtBorder = config.getBoolean("war.battle_cadence.first_battle_at_border", true);
		Cache.warProvincesBetweenBattles = config.getInt("war.battle_cadence.provinces_between_battles", 3);
		Cache.warOccupationIncludeEnemyNeighbors = config.getBoolean("war.occupation.include_enemy_neighbors", true);
		Cache.warDeclinedAllyStabilityPenalty = config.getInt("war.declined_ally_stability_penalty", -30);
		Cache.warDeclinedCoalitionStabilityPenalty = config.getInt("war.declined_coalition_stability_penalty", -45);
		Cache.warPathfinderNeutralPenalty = config.getDouble("war.pathfinder.neutral_penalty", 8.0);
		Cache.warPathfinderSeaPassEnabled = config.getBoolean("war.pathfinder.sea_pass_enabled", true);
		Cache.warPathfinderWaterCost = config.getDouble("war.pathfinder.water_cost", 0.0);

		Cache.warBattleWindowStartHour = config.getInt("war.battle_schedule.window_start_hour", 21);
		// Hours past 24 run into the next morning (25 = 01:00); BattleWindowService caps them at 48.
		Cache.warBattleWindowEndHour = Math.min(
				BattleWindowService.MAX_SCHEDULE_HOUR,
				config.getInt("war.battle_schedule.window_end_hour", 24));
		int windowHours = Cache.warBattleWindowEndHour - Cache.warBattleWindowStartHour;
		if (windowHours > AvailabilityView.HOUR_ROWS) {
			Bukkit.getLogger().warning("[SimpleFactions] war.battle_schedule window has " + windowHours
					+ " start hours but the availability menu only shows the first "
					+ AvailabilityView.HOUR_ROWS + ".");
		}
		Cache.warRaidWindowStartHour = config.getInt("war.battle_schedule.raid_window_start_hour", 19);
		Cache.warRaidWindowEndHour = config.getInt("war.battle_schedule.raid_window_end_hour", 20);
		Cache.warVoteCloseHour = config.getInt("war.battle_schedule.vote_close_hour", 16);
		Cache.warDefenderChoiceDeadlineHour = config.getInt("war.battle_schedule.defender_choice_deadline_hour", 12);
		Cache.warOneBattlePerDay = config.getBoolean("war.battle_schedule.one_battle_per_day", true);
		Cache.warFirstBattleDayAfterDeclare = config.getBoolean("war.battle_schedule.first_battle_day_after_declare", true);
		// war.battle_voting.* and war.buildup.day_options / day_vote_close_hours belonged to the old votes; ignored.
		Cache.warBuildupEnabled = config.getBoolean("war.buildup.enabled", true);
		Cache.warBuildupFirstOptionDay = Math.max(1, config.getInt("war.buildup.first_option_day", 7));
		Cache.warAvailabilityTimeLockHours = Math.max(1, config.getInt("war.availability.time_lock_hours_before", 24));
		// The day must be decided before its time can be.
		Cache.warAvailabilityDayLockHours = Math.max(Cache.warAvailabilityTimeLockHours + 1,
				config.getInt("war.availability.day_lock_hours_before", 48));
		// The grid starts at the first date whose time lock is ahead; the dates before their day lock come
		// after those between the two locks, so enough must be shown to reach an open one.
		int betweenLocks = (Cache.warAvailabilityDayLockHours - Cache.warAvailabilityTimeLockHours + 23) / 24;
		Cache.warAvailabilityDaysShown = Math.max(Math.min(AvailabilityView.DATE_COLUMNS, betweenLocks + 1),
				Math.min(AvailabilityView.DATE_COLUMNS, config.getInt("war.availability.days_shown", 7)));
		Cache.warAvailabilityMinPerSide = Math.max(1, config.getInt("war.availability.min_per_side", 3));
		Cache.warAvailabilityMaxDaysWithoutBattle = Math.max(0, config.getInt("war.availability.max_days_without_battle", 3));
		Cache.warAvailabilityVoteUrl = config.getString("war.availability.vote_url", "");
		Cache.warInstallationWarnings = net.tfminecraft.simplefactions.war.campaign.vote.InstallationPickWarnings.load(
				config, "war.installation_warnings", Bukkit.getServer() == null ? null : Bukkit.getLogger());
		Cache.warNoticeKeepDays = Math.max(1, config.getInt("war.notices.keep_days", 14));
		double autoresolveLuck = config.getDouble("war.autoresolve.luck", 0.15);
		if (autoresolveLuck < 0) {
			autoresolveLuck = 0;
		} else if (autoresolveLuck > 1) {
			autoresolveLuck = 1;
		}
		Cache.warAutoresolveLuck = autoresolveLuck;
		double loserLossFraction = config.getDouble("war.autoresolve.loser_loss_fraction", 0.5);
		Cache.warAutoresolveLoserLossFraction = loserLossFraction < 0 ? 0 : loserLossFraction;
		Cache.warDevmodePhantomCount = config.getInt("war.devmode.phantom_count", 10);

		Cache.warBattleLivesPerRegiment = config.getInt("war.battle_military.lives_per_regiment", 5);
		Cache.warBattleMinSideLives = config.getInt("war.battle_military.min_side_lives", 1);
		int deathsPerRegiment = config.getInt("war.battle_military.deaths_per_regiment_loss", 5);
		Cache.warBattleDeathsPerRegimentLoss = deathsPerRegiment > 0 ? deathsPerRegiment : 5;
		Cache.warMercenaryHealPercent = Math.max(0, config.getDouble("war.battle_military.mercenary_heal_percent", 25));
		double healHours = config.getDouble("war.battle_military.mercenary_heal_hours", 6);
		Cache.warMercenaryHealHours = healHours > 0 ? healHours : 6;
		Cache.battleLootMode = BattleLootMode.fromJson(config.getString("war.battle_loot.mode", "ITEM"));
		if (Cache.battleLootMode == null) {
			Cache.battleLootMode = BattleLootMode.COMMAND;
		}
		Cache.battleLootCommands = new ArrayList<>(config.getStringList("war.battle_loot.commands"));
		Cache.battleLootItemPath = config.getString("war.battle_loot.item", "m.materials.ignitium");
		Cache.battleLootItemAmount = Math.max(1, config.getInt("war.battle_loot.item_amount", 4));
		Cache.battleLootTable = net.tfminecraft.simplefactions.war.battle.loot.BattleLootTable.load(
				config.getConfigurationSection("war.battle_loot"));
		Cache.campaignRaidMusterSeconds = config.getInt("war.campaign_raid.muster_seconds", 60);
		Cache.campaignRaidMusterReminderSecondsBefore = loadReminderOffsets(
				config,
				"war.campaign_raid.muster_reminder_seconds_before",
				List.of(45, 30, 15, 10));
		Cache.campaignRaidDurationSeconds = config.getInt("war.campaign_raid.duration_seconds", 600);
		Cache.campaignRaidRepairLockHours = config.getInt("war.campaign_raid.repair_lock_hours", 48);
		Cache.campaignRaidIntruderDamageIntervalTicks =
				config.getInt("war.campaign_raid.intruder_damage_interval_ticks", 10);
		Cache.campaignRaidIntruderDamageAmount =
				config.getInt("war.campaign_raid.intruder_damage_amount", 4);
	}

	private static double nonNegative(double value, double fallback) {
		if (Double.isNaN(value) || Double.isInfinite(value) || value < 0) {
			return fallback;
		}
		return value;
	}

	private record LoadedYaml(FileConfiguration config, String raw) {}

	private static FileConfiguration loadYaml(File file) {
		return loadYamlWithRaw(file).config;
	}

	private static LoadedYaml loadYamlWithRaw(File file) {
		YamlConfiguration config = new YamlConfiguration();
		String raw = "";
		try {
			if (file != null && file.exists()) {
				raw = java.nio.file.Files.readString(file.toPath(), java.nio.charset.StandardCharsets.UTF_8);
				config.loadFromString(raw);
			}
		} catch (IOException | InvalidConfigurationException e) {
			throw new IllegalStateException("Cannot load configuration from " + file, e);
		}
		return new LoadedYaml(config, raw);
	}

	private static void validateBattleScheduleConfig(FileConfiguration config) {
		// Hours in war.battle_schedule are Europe/Paris (CET/CEST), not UTC.
		int defenderDeadline = config.getInt("war.battle_schedule.defender_choice_deadline_hour", 12);
		int voteClose = config.getInt("war.battle_schedule.vote_close_hour", 16);
		int raidStart = config.getInt("war.battle_schedule.raid_window_start_hour", 19);
		int raidEnd = config.getInt("war.battle_schedule.raid_window_end_hour", 20);
		int windowStart = config.getInt("war.battle_schedule.window_start_hour", 21);
		int windowEnd = config.getInt("war.battle_schedule.window_end_hour", 24);

		// The defender deadline opens the battle day, so it must fall on the battle date itself.
		if (defenderDeadline < 0 || defenderDeadline > 23 || defenderDeadline >= voteClose) {
			throw invalidBattleConfiguration(
					"war.battle_schedule.defender_choice_deadline_hour must be between 0 and 23 and < vote_close_hour");
		}
		if (voteClose >= raidStart) {
			throw invalidBattleConfiguration("war.battle_schedule.vote_close_hour must be < raid_window_start_hour");
		}
		if (raidStart > raidEnd) {
			throw invalidBattleConfiguration("war.battle_schedule requires raid_window_start_hour <= raid_window_end_hour");
		}
		if (raidEnd >= windowStart) {
			throw invalidBattleConfiguration("war.battle_schedule.raid_window_end_hour must be < window_start_hour");
		}
		if (windowStart > windowEnd) {
			throw invalidBattleConfiguration("war.battle_schedule requires window_start_hour <= window_end_hour");
		}
		// The window may run past midnight (25 = 01:00) but must close before the next battle day's first deadline.
		if (windowEnd > 24 + defenderDeadline) {
			throw invalidBattleConfiguration(
					"war.battle_schedule.window_end_hour must be <= 24 + defender_choice_deadline_hour ("
							+ (24 + defenderDeadline) + ")");
		}
	}

	private static IllegalStateException invalidBattleConfiguration(String message) {
		if (Bukkit.getServer() != null) {
			Bukkit.getLogger().severe("[SimpleFactions] " + message);
		}
		return new IllegalStateException(message);
	}

	private static void validateCampaignRaidConfig(FileConfiguration config) {
		if (config.getInt("war.campaign_raid.muster_seconds", 60) < 1) {
			throw invalidBattleConfiguration("war.campaign_raid.muster_seconds must be >= 1");
		}
		if (config.getInt("war.campaign_raid.duration_seconds", 600) < 1) {
			throw invalidBattleConfiguration("war.campaign_raid.duration_seconds must be >= 1");
		}
		if (config.getInt("war.campaign_raid.repair_lock_hours", 48) < 1) {
			throw invalidBattleConfiguration("war.campaign_raid.repair_lock_hours must be >= 1");
		}
		if (config.getInt("war.campaign_raid.intruder_damage_interval_ticks", 10) < 1) {
			throw invalidBattleConfiguration("war.campaign_raid.intruder_damage_interval_ticks must be >= 1");
		}
		if (config.getInt("war.campaign_raid.intruder_damage_amount", 4) < 1) {
			throw invalidBattleConfiguration("war.campaign_raid.intruder_damage_amount must be >= 1");
		}
		for (int offset : loadReminderOffsets(config,
				"war.campaign_raid.muster_reminder_seconds_before", List.of(45, 30, 15, 10))) {
			if (offset < 1) {
				throw invalidBattleConfiguration("war.campaign_raid.muster_reminder_seconds_before values must be >= 1");
			}
		}
	}

	private static void validateBattlePresenceConfig(FileConfiguration config) {
		if (config.getInt("battle.province_poll_interval_ticks", 20) < 1) {
			throw invalidBattleConfiguration("battle.province_poll_interval_ticks must be >= 1");
		}
		if (config.getInt("battle.capture_min_players", 1) < 1) {
			throw invalidBattleConfiguration("battle.capture_min_players must be >= 1");
		}
	}

	private static void validateWarDevmodeConfig(FileConfiguration config) {
		if (config.getInt("war.devmode.phantom_count", 10) < 0) {
			throw invalidBattleConfiguration("war.devmode.phantom_count must be >= 0");
		}
	}

	private static void validateBattleTemplateDefaultsConfig(FileConfiguration config) {
		if (config.getInt("battle.province_leave_countdown_seconds", 10) < 1) {
			throw invalidBattleConfiguration("battle.province_leave_countdown_seconds must be >= 1");
		}
		if (config.getInt("battle.siege.contest_duration_seconds", 180) < 1) {
			throw invalidBattleConfiguration("battle.siege.contest_duration_seconds must be >= 1");
		}
		for (int offset : loadReminderOffsets(config,
				"battle.signup_reminder_seconds_before", List.of(1800, 600, 300, 60))) {
			if (offset < 1) {
				throw invalidBattleConfiguration("battle.signup_reminder_seconds_before values must be >= 1");
			}
		}
	}

	private static List<Integer> loadReminderOffsets(
			org.bukkit.configuration.file.FileConfiguration config,
			String path,
			List<Integer> defaults) {
		List<Integer> offsets = new ArrayList<>();
		List<?> raw = config.getList(path);
		if (raw == null) {
			offsets.addAll(defaults);
		} else {
			for (Object entry : raw) {
				if (entry instanceof Number number) {
					offsets.add(number.intValue());
				}
			}
		}
		offsets.sort(Collections.reverseOrder());
		return offsets;
	}

	static double clampUnit(double value) {
		if (value < 0.0) {
			return 0.0;
		}
		if (value > 1.0) {
			return 1.0;
		}
		return value;
	}

	private static int pillageInt(FileConfiguration config, String key, int defaultValue) {
		int value;
		if (config.contains("war.goals.PILLAGE." + key)) {
			value = config.getInt("war.goals.PILLAGE." + key);
		} else if (config.contains("war.goals.pillage." + key)) {
			value = config.getInt("war.goals.pillage." + key);
		} else {
			return defaultValue;
		}
		return value < 0 ? defaultValue : value;
	}

	private static double pillageDouble(FileConfiguration config, String key, double defaultValue) {
		if (config.contains("war.goals.PILLAGE." + key)) {
			return config.getDouble("war.goals.PILLAGE." + key);
		}
		if (config.contains("war.goals.pillage." + key)) {
			return config.getDouble("war.goals.pillage." + key);
		}
		return defaultValue;
	}

	private static List<String> warGoalStringList(FileConfiguration config, String key) {
		List<String> fromEnumName = trimmedLawIds(config.getStringList("war.goals.OPEN_MARKET." + key));
		if (!fromEnumName.isEmpty()) {
			return fromEnumName;
		}
		return trimmedLawIds(config.getStringList("war.goals.open_market." + key));
	}

	private static String warGoalString(FileConfiguration config, String key) {
		String fromEnumName = config.getString("war.goals.OPEN_MARKET." + key, "");
		if (fromEnumName != null && !fromEnumName.isBlank()) {
			return fromEnumName.trim();
		}
		String fromJsonId = config.getString("war.goals.open_market." + key, "");
		return fromJsonId == null ? "" : fromJsonId.trim();
	}

	private static List<String> trimmedLawIds(List<String> raw) {
		List<String> ids = new ArrayList<>();
		for (String id : raw) {
			String trimmed = id.trim();
			if (!trimmed.isEmpty()) {
				ids.add(trimmed);
			}
		}
		return List.copyOf(ids);
	}
}
