package net.tfminecraft.simplefactions.war.freeze;

import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Supplier;


import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompanies;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompany;
import net.tfminecraft.simplefactions.mercenary.contract.MercenaryContract;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleSideMembers;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock;
import net.tfminecraft.simplefactions.war.core.War;

/**
 * A war's factions must not build up between the declaration and the first battle. While a war is
 * in its buildup, every faction in it, and the mercenary companies they host or hire, is frozen:
 * running build timers pause and new ones cannot be started. Hiring mercenaries, upkeep and wages
 * keep running. Battles are no longer postponed, but a postponement freeze saved before that still
 * runs out as it was set.
 */
public final class PreparationFreeze {

	/** Why a faction is frozen. */
	public enum Reason {
		/** Until the war's first battle starts. */
		BUILDUP,
		/** Until a fixed time after a postponement (only from saves made before postponements went). */
		POSTPONED
	}

	/** A freeze in force: {@code until} is null for a buildup, which ends with the first battle. */
	public record Freeze(Reason reason, Instant until) {
	}

	/** The {@code what} of a vehicle that cannot be built or taken on. */
	public static final Reply VEHICLES = Reply.of("war.freeze.vehicles");

	private static Supplier<Collection<War>> activeWars = WarManager::getActive;

	private PreparationFreeze() {
	}

	/** Tests swap the war source; pass null to restore {@link WarManager#getActive()}. */
	static void setActiveWars(Supplier<Collection<War>> source) {
		activeWars = source != null ? source : WarManager::getActive;
	}

	/** The freeze on this faction, or null when it is free to build. A buildup outranks a postponement. */
	public static Freeze freeze(Faction faction, Instant now) {
		return freeze(faction, now, false);
	}

	private static Freeze freeze(Faction faction, Instant now, boolean ignoreBuildup) {
		if (faction == null || faction.getId() == null) {
			return null;
		}
		Freeze latest = null;
		for (War war : activeWars.get()) {
			if (war == null || !(ignoreBuildup ? war.isPostponementFrozen(now) : war.isPreparationFrozen(now))) {
				continue;
			}
			if (!participantIds(war).contains(faction.getId().toLowerCase())) {
				continue;
			}
			latest = stronger(latest, of(war, ignoreBuildup));
		}
		return latest;
	}

	public static boolean isFrozen(Faction faction) {
		return freeze(faction, CampaignClock.now()) != null;
	}

	/** A company freezes with its host faction and with every faction it is serving. */
	public static Freeze freeze(MercenaryCompany company, Instant now) {
		return freeze(company, now, false);
	}

	private static Freeze freeze(MercenaryCompany company, Instant now, boolean ignoreBuildup) {
		if (company == null || !anyWarFrozen(now)) {
			return null;
		}
		Guild guild = company.getGuild();
		Freeze latest = guild != null ? freeze(guild.getFaction(), now, ignoreBuildup) : null;
		for (MercenaryContract contract : company.getContractHandler().getActive()) {
			latest = stronger(latest, freeze(contract.getHirer(), now, ignoreBuildup));
		}
		return latest;
	}

	public static boolean isFrozen(MercenaryCompany company) {
		return freeze(company, CampaignClock.now()) != null;
	}

	/** Freeze covering a player's own projects, through their faction or their company. */
	public static Freeze freeze(String memberKey, Instant now) {
		return freeze(memberKey, now, false);
	}

	public static Freeze freeze(String memberKey, Instant now, boolean ignoreBuildup) {
		if (memberKey == null || !anyWarFrozen(now)) {
			return null;
		}
		Freeze latest = freeze(FactionManager.getByMember(memberKey), now, ignoreBuildup);
		return stronger(latest, freeze(MercenaryCompanies.findByMember(memberKey), now, ignoreBuildup));
	}

	/** Why something new cannot be started while frozen, or null when it may; {@code what} is a word or a reply. */
	public static Reply block(Freeze freeze, Object what, Instant now) {
		if (freeze == null) {
			return null;
		}
		if (freeze.reason() == Reason.BUILDUP) {
			return Reply.of("war.freeze.buildup", "what", what);
		}
		return Reply.of("war.freeze.postponed", "what", what, "time", formatRemaining(freeze.until(), now));
	}

	public static Reply block(Faction faction, Reply what) {
		Instant now = CampaignClock.now();
		return block(freeze(faction, now), what, now);
	}

	public static Reply block(MercenaryCompany company, Reply what) {
		Instant now = CampaignClock.now();
		return block(freeze(company, now), what, now);
	}

	/** The same refusal without colour, for menus and code that passes texts on as strings; null when it may start. */
	public static String refusal(Freeze freeze, String what, Instant now) {
		Reply block = block(freeze, what, now);
		return block == null ? null : block.plain();
	}

	public static String refusal(Faction faction, String what) {
		Instant now = CampaignClock.now();
		return refusal(freeze(faction, now), what, now);
	}

	public static String refusal(MercenaryCompany company, String what) {
		Instant now = CampaignClock.now();
		return refusal(freeze(company, now), what, now);
	}

	public static String refusalForMember(String memberKey, String what) {
		Instant now = CampaignClock.now();
		return refusal(freeze(memberKey, now), what, now);
	}

	/** Queue lore line for a held timer, or null when the timer is running. */
	public static String frozenLore(Freeze freeze) {
		if (freeze == null) {
			return null;
		}
		return "§cFrozen: " + reasonText(freeze, CampaignClock.now());
	}

	/** {@code war buildup, until the first battle} or {@code battle postponed (3h 0m left)}. */
	public static String reasonText(Freeze freeze, Instant now) {
		if (freeze.reason() == Reason.BUILDUP) {
			return "war buildup, until the first battle";
		}
		return "battle postponed (" + formatRemaining(freeze.until(), now) + " left)";
	}

	public static String formatRemaining(Instant until, Instant now) {
		long millis = until.toEpochMilli() - now.toEpochMilli();
		long minutes = Math.max(1, (millis + 59_999) / 60_000);
		long hours = minutes / 60;
		long mins = minutes % 60;
		if (hours > 0) return hours + "h " + mins + "m";
		return mins + "m";
	}

	private static Freeze of(War war, boolean ignoreBuildup) {
		if (!ignoreBuildup && war.isBuildupFrozen()) {
			return new Freeze(Reason.BUILDUP, null);
		}
		return new Freeze(Reason.POSTPONED, war.getPreparationFrozenUntil());
	}

	/** A buildup lasts until the first battle, so it outlasts any postponement. */
	private static Freeze stronger(Freeze a, Freeze b) {
		if (a == null) return b;
		if (b == null) return a;
		if (a.reason() == Reason.BUILDUP) return a;
		if (b.reason() == Reason.BUILDUP) return b;
		return b.until().isAfter(a.until()) ? b : a;
	}

	/** Cheap check first: every build timer asks this each second. */
	private static boolean anyWarFrozen(Instant now) {
		for (War war : activeWars.get()) {
			if (war != null && war.isPreparationFrozen(now)) {
				return true;
			}
		}
		return false;
	}

	private static Set<String> participantIds(War war) {
		Set<String> ids = new LinkedHashSet<>();
		for (Faction faction : BattleSideMembers.collectParticipatingFactions(war.getAttackers())) {
			if (faction.getId() != null) ids.add(faction.getId().toLowerCase());
		}
		for (Faction faction : BattleSideMembers.collectParticipatingFactions(war.getDefenders())) {
			if (faction.getId() != null) ids.add(faction.getId().toLowerCase());
		}
		return ids;
	}
}
