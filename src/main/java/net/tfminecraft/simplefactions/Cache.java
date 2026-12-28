package net.tfminecraft.simplefactions;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.tfminecraft.simplefactions.war.enums.WarGoalType;

import net.tfminecraft.simplefactions.enums.Scope;
import net.tfminecraft.simplefactions.enums.Terrain;
import net.tfminecraft.simplefactions.laws.LawEffect;
import net.tfminecraft.simplefactions.war.battle.enums.BattleLootMode;
import net.tfminecraft.simplefactions.war.battle.enums.DefenderRespawnMode;
import net.tfminecraft.simplefactions.messages.Texts;

public class Cache {
    private Cache() {}

	public static String mapRef;
	/** Chapter slug for a future Archive prefill. Not the live upload folder. */
	public static String chapterId = "unknown";
	public static String chapterName = "Unknown";
	public static String worldName;

	public static int maxMembers;
	public static int maxWealthPrestige;
	public static double prestigePerTradePower = 2.0;
	public static double prestigeFromTradeSoftCap = 2000;
	public static double prestigeFromTradeFalloff = 0.1;
	public static double prosperitySoftCap = 80;
	public static double prosperitySoftCapScale = 20;
	public static double maxTradeUpkeep = 0.75;
	public static double maxPlaytimePrestigeExponent = 5;
	public static int memberShareWindowDays = 30;
	/** Hours after a held realm's death before the will heir takes it on (HeldRealms). */
	public static double heldRealmHeirWaitHours = 24;
	public static String baseYear;
	public static int baseIrlYear = java.time.Year.now().getValue();
	public static String bankBlock;
	public static String votingBlock;

	public static int maxExtraNodeCapacity;
	
	public static int maxUntitledProvinces;
	public static int maxFreeTitles;
	public static double deJureRequirement;
	public static double lawSwitchLockDays = 3.0;
	public static boolean mapEnabled;
	public static volatile boolean mapUploadEnabled = true;
	private static boolean deferMapUploadPublish;
	private static boolean pendingMapUploadEnabled;
	public static boolean provincesEnabled = true;

	public static void beginMapUploadReload() {
		deferMapUploadPublish = true;
		pendingMapUploadEnabled = mapUploadEnabled;
	}

	public static void setMapUploadEnabled(boolean enabled) {
		if (deferMapUploadPublish) {
			pendingMapUploadEnabled = enabled;
		} else {
			mapUploadEnabled = enabled;
		}
	}

	public static void commitMapUploadReload() {
		if (deferMapUploadPublish) {
			deferMapUploadPublish = false;
			mapUploadEnabled = pendingMapUploadEnabled;
		}
	}

	public static void abortMapUploadReload() {
		deferMapUploadPublish = false;
	}
	public static boolean chronicleEnabled = true;
	public static boolean inactivityKicksEnabled = true;

	public static boolean requireProvinces(org.bukkit.command.CommandSender sender) {
		if (provincesEnabled) {
			return true;
		}
		Texts.send(sender, "common.provinces-disabled");
		return false;
	}

	public static boolean dividendRequirePreviousTickMembership = true;

	public static int provinceCost;

	public static int settlementLargePopulationThreshold;

	public static int portSeaProximityBlocks;

	public static boolean warRequireDeclareCode;
	public static int warDeclareCodeTimeoutSeconds = 10;
	public static int warDeclareOpinionThreshold;
	public static double warInitiativeFactor = 1.5;
	public static int warPortSeaZocRadius = 2;
	public static double warReparationsIncomePercent = 25;
	public static int warReparationsDays = 10;
	public static int warTruceDays = 10;
	/** Sends war events and battle records to the website's war pages (war.history.enabled). */
	public static boolean warHistoryEnabled = true;
	/** Applies the votes and call to arms answers players make on the website or Discord (war.history.actions_enabled). */
	public static boolean warActionsEnabled = true;
	public static Map<WarGoalType, Integer> warGoalMaxBattles = new EnumMap<>(WarGoalType.class);
	public static final int MAX_BATTLES_PER_LEG = 4;
	public static List<String> openMarketDefenderMustNotHave = List.of();
	public static List<String> openMarketAttackerMustNotHave = List.of();
	public static String openMarketApplyDefenderLaw = "";
	public static String civilWarVassalageGroup = "vassalage";
	public static String civilWarVassalageLaw = "inclusive";
	public static int pillageRangeProvinces = 3;
	public static int pillageLootDays = 10;
	public static double pillageTradeHitPercent = -100;
	public static int pillageTradeHitDays = 10;
	public static int warDeclinedAllyStabilityPenalty;
	public static int warDeclinedCoalitionStabilityPenalty = -45;
	public static boolean warFirstBattleAtBorder;
	public static int warProvincesBetweenBattles;
	public static boolean warOccupationIncludeEnemyNeighbors;
	public static double warPathfinderNeutralPenalty;
	public static boolean warPathfinderSeaPassEnabled;
	public static double warPathfinderWaterCost;

	public static boolean loggingEnabled;
	public static boolean wipeLog;

	public static int warBattleWindowStartHour;
	public static int warBattleWindowEndHour;
	public static int warRaidWindowStartHour;
	public static int warRaidWindowEndHour;
	public static int warVoteCloseHour;
	public static int warDefenderChoiceDeadlineHour;
	public static boolean warOneBattlePerDay;
	public static boolean warFirstBattleDayAfterDeclare;
	/** A declared war waits in a buildup, frozen, until its first battle. */
	public static boolean warBuildupEnabled = true;
	/** Earliest first battle day, counted in battle days after the declaration's. */
	public static int warBuildupFirstOptionDay = 7;
	/** Dates the availability grid shows at once (at most 7, the menu's columns). */
	public static int warAvailabilityDaysShown = 7;
	/** A date is decided battle day or not this many hours before its battle window opens. */
	public static int warAvailabilityDayLockHours = 48;
	/** A battle day's start time is fixed this many hours before its battle window opens. */
	public static int warAvailabilityTimeLockHours = 24;
	/** A date becomes a battle day when this many of each side (or the whole side, if smaller) can come at one time. */
	public static int warAvailabilityMinPerSide = 3;
	/** After this many dates in a row without a battle, the last one becomes a battle day anyway; 0 never forces one. */
	public static int warAvailabilityMaxDaysWithoutBattle = 3;
	/** Website vote link for in-game reminders; {war_key} is replaced. Empty: no link. */
	public static String warAvailabilityVoteUrl = "";
	/** When faction leaders are warned before their installation choices for a battle lock. */
	public static net.tfminecraft.simplefactions.war.campaign.vote.InstallationPickWarnings warInstallationWarnings =
			net.tfminecraft.simplefactions.war.campaign.vote.InstallationPickWarnings.defaults();
	/** Days an undelivered war notice waits for its character to log in. */
	public static int warNoticeKeepDays = 14;
	public static double warAutoresolveLuck = 0.15;
	public static double warAutoresolveLoserLossFraction = 0.5;
	public static int warBattleLivesPerRegiment;
	public static int warBattleMinSideLives;
	public static int warBattleDeathsPerRegimentLoss;
	public static double warMercenaryHealPercent = 25;
	public static double warMercenaryHealHours = 6;
	public static BattleLootMode battleLootMode;
	public static List<String> battleLootCommands = new ArrayList<>();
	public static String battleLootItemPath;
	public static int battleLootItemAmount;
	public static net.tfminecraft.simplefactions.war.battle.loot.BattleLootTable battleLootTable =
			net.tfminecraft.simplefactions.war.battle.loot.BattleLootTable.empty();

	public static int campaignRaidMusterSeconds;
	public static List<Integer> campaignRaidMusterReminderSecondsBefore = new ArrayList<>();
	public static int campaignRaidDurationSeconds;
	public static int campaignRaidRepairLockHours;
	public static int campaignRaidIntruderDamageIntervalTicks;
	public static int campaignRaidIntruderDamageAmount;

	public static int battleEmptySideGraceSeconds = 300;
	public static boolean battleTimeCapEnabled = false;
	public static int battleTimeCapMinutes = 120;
	public static boolean battleControlEnabled = true;
	public static int battleControlTarget = 1000;
	public static double battleControlPerSecond = 0.5;
	public static double battleControlAllPointsMultiplier = 4.0;
	public static int battleProvincePollIntervalTicks;
	public static int battleProvinceLeaveCountdownSeconds;
	public static boolean battleProvinceBlockProtectionEnabled;
	public static int battleCaptureMinPlayers;
	public static int battleRetreatMinElapsedSeconds;
	public static List<Integer> battleSignupReminderSecondsBefore = new ArrayList<>();
	public static int warDevmodePhantomCount;
	public static int battleSiegeContestDurationSeconds;
	public static DefenderRespawnMode battleRaidDefenderRespawnModeDefault;
	public static String battleCampaignTemplateField;
	public static String battleCampaignTemplateSiege;
	public static String battleCampaignTemplateRaid;

	public static double battleItemDurabilityMultiplier;

	public static HashMap<String, String> icons = new HashMap<>();

	public static double branchUpgradeCost;
	public static double branchUpgradeExponent;

	/** Administrative power: elevation-base + (guild size × multiplier) ^ exponent. */
	public static double elevationBase = 25.0;
	public static double elevationSizeMultiplier = 1.0;
	public static double elevationExponent = 1.1;
	/** Eviction costs this many times the elevation cost. */
	public static double evictionMultiplier = 2.0;

	public static double capitalMoveCost = 100.0;

	public static double mercenaryFormationCost = 100.0;
	public static int mercenaryFormationSeconds = 86400;
	public static double mercenarySlotUpkeep = 8.0;
	public static double mercenaryMinPricePerBattle = 50.0;
	public static double mercenaryMinPricePerDay = 10.0;
	public static int mercenaryMaxContractDays = 14;
	public static double mercenaryDefaultBreachRefund = 500.0;

	/** Share of a sea or rail delivery left in the provinces along the way. */
	public static double supplyHubCorridorShare = 0.5;

	public static Map<Scope, LawEffect> baseEffects = new HashMap<>();

	public static Map<Terrain, Double> tradeCarry = new HashMap<>();
	public static double getTradeCarry(Terrain t) {
		return tradeCarry.getOrDefault(t, 0.5);
	}

	public static String getFantasyYear(long timestamp) {
		// Current IRL year of the timestamp
		int irlYear = Instant.ofEpochMilli(timestamp)
				.atZone(ZoneId.systemDefault())
				.getYear();

		// Parse configured fantasy year (e.g. "322 AE")
		String[] parts = baseYear.split(" ", 2);
		int baseFantasyYear = Integer.parseInt(parts[0]);
		String era = parts.length > 1 ? parts[1] : "";

		// 1-to-1 year mapping
		int yearDelta = irlYear - baseIrlYear;
		int fantasyYear = baseFantasyYear + yearDelta;

		return fantasyYear + (era.isEmpty() ? "" : " " + era);
	}

	public static String getFantasyDate(long timestamp) {

		var zonedDateTime = Instant.ofEpochMilli(timestamp)
				.atZone(ZoneId.systemDefault());

		int day = zonedDateTime.getDayOfMonth();
		int month = zonedDateTime.getMonthValue();

		String fantasyYear = getFantasyYear(timestamp);

		return String.format("%02d/%02d/%s", day, month, fantasyYear);
	}
}
