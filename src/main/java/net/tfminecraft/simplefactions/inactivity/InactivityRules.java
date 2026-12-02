package net.tfminecraft.simplefactions.inactivity;

import java.util.List;
import java.util.Locale;

/**
 * Inactivity is counted per account ({@link AccountActivity}). After {@link #DAYS_UNTIL_KICKED}
 * days away the account's characters leave their realms ({@link InactiveKicks}); a guild or realm
 * left empty disbands. Until that hourly pass runs, a member past {@link #DAYS_UNTIL_INACTIVE}
 * days is marked inactive: they add no prestige, do not count toward member-based limits and
 * give up council seats, candidacies, movement leadership and the Spymaster post. A realm whose
 * members are all inactive but cannot close because it is at war decays: each guild loses 1% of
 * upgrade output every {@link #DECAY_INTERVAL_MILLIS}, the faction 1% prestige on that cadence,
 * and while it holds more land than its prestige pays for it sheds provinces in claim order,
 * the capital last.
 */
public final class InactivityRules {
	public static final int DAYS_UNTIL_INACTIVE = 28;
	/** Days an account is away before its characters leave their realms ({@link InactiveKicks}). */
	public static final int DAYS_UNTIL_KICKED = DAYS_UNTIL_INACTIVE;
	public static final long DECAY_INTERVAL_MILLIS = 4L * 60L * 60L * 1000L;
	public static final int DECAY_STEP_PERCENT = 1;
	public static final int DECAY_CAP_PERCENT = 100;

	private InactivityRules() {}

	public static boolean isTrackedMember(String name) {
		if (name == null || name.isBlank()) return false;
		return !name.toLowerCase(Locale.ROOT).startsWith("dummy_");
	}

	public static boolean isInactive(int daysOffline) {
		return daysOffline >= DAYS_UNTIL_INACTIVE;
	}

	/** True when every tracked member is inactive. A group with no real members is not inactive. */
	public static boolean isFullyInactive(int trackedMembers, int inactiveMembers) {
		return trackedMembers > 0 && inactiveMembers >= trackedMembers;
	}

	public static int clampPercent(int percent) {
		return Math.max(0, Math.min(DECAY_CAP_PERCENT, percent));
	}

	/** Share of upgrade output still applied. 0% debuff keeps full output; 100% stops it. */
	public static double outputFactor(int debuffPercent) {
		return (DECAY_CAP_PERCENT - clampPercent(debuffPercent)) / 100.0;
	}

	/**
	 * An inactive faction has too many provinces when it is over the normal cap,
	 * or when the only province left is the capital and prestige no longer covers
	 * one province. That last case is what lets the capital go.
	 */
	public static boolean hasTooManyProvinces(double prestige, int provinceCount, double provinceCost, boolean overProvinceCap) {
		if (provinceCount <= 0) return false;
		if (Double.isNaN(prestige) || Double.isInfinite(prestige)) prestige = 0;
		if (provinceCount == 1) {
			if (provinceCost <= 0 || Double.isNaN(provinceCost)) return false;
			return prestige < provinceCost;
		}
		return overProvinceCap;
	}

	/** Oldest claim first. The capital is skipped until it is the only province left. */
	public static Integer nextProvinceToLose(List<Integer> claimOrder, int capital) {
		if (claimOrder == null || claimOrder.isEmpty()) return null;
		Integer capitalId = null;
		for (Integer id : claimOrder) {
			if (id == null) continue;
			if (id == capital) {
				capitalId = id;
				continue;
			}
			return id;
		}
		return capitalId;
	}
}
