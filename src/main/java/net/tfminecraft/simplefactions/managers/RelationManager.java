package net.tfminecraft.simplefactions.managers;

import net.tfminecraft.simplefactions.diplomacy.coalition.CoalitionService;
import net.tfminecraft.simplefactions.identity.Members;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import net.tfminecraft.simplefactions.diplomacy.Attitude;
import net.tfminecraft.simplefactions.diplomacy.DiplomacyAccess;
import net.tfminecraft.simplefactions.diplomacy.Relation;
import net.tfminecraft.simplefactions.diplomacy.RelationType;
import net.tfminecraft.simplefactions.diplomacy.Threshold;
import net.tfminecraft.simplefactions.laws.CanHaveLaw;
import net.tfminecraft.simplefactions.loaders.RelationLoader;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.handler.ProvinceHandler;
import net.tfminecraft.simplefactions.objects.request.RelationRequest;
import net.tfminecraft.simplefactions.utils.OpinionColourMapper;
import net.tfminecraft.simplefactions.utils.Permissions;
import net.tfminecraft.simplefactions.mercenary.contract.MercenaryLoyaltyWatcher;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;

public class RelationManager {
	private RelationManager() {}
	
	private static int tick = 0;
	static LongSupplier clock = System::currentTimeMillis;
	
	public static void tick() {
		tick++;
		if(tick % 60 == 0) {
			expireTreatyNotices(clock.getAsLong());
		}
		if(tick >= 3600) {
			tick = 0;
			for(Faction f : FactionManager.factions) {
				f.updateRelations();
			}
		}
	}
	
	public static void reset(Faction origin, Faction target, boolean hostile) {
		Relation relation = new Relation(origin.getRelation(target.getId()));
		Relation reverse = new Relation(target.getRelation(origin.getId()));
		relation.setType(RelationLoader.getDefaultType());
		reverse.setType(RelationLoader.getDefaultType());
		if(hostile) {
			relation.setAttitude(RelationLoader.getAttitude("hostile"));
			reverse.setAttitude(RelationLoader.getAttitude("hostile"));
		} else {
			relation.setAttitude(RelationLoader.getDefaultAttitude());
			reverse.setAttitude(RelationLoader.getDefaultAttitude());
		}
		origin.setRelation(target, relation);
		target.setRelation(origin, reverse);
	}

	public static boolean endVassalage(Faction origin, Faction target, boolean hostile) {
		if(isOverlord(origin, target) || isOverlord(target, origin)) {
			// The former liege's land may have connected through the subject's.
			var lieges = ProvinceHandler.liegeConnections(isOverlord(origin, target) ? origin : target);
			endVassalageKeepingLand(origin, target, hostile);
			ProvinceHandler.dropCutOff(lieges);
			return true;
		}
		return false;
	}

	/** Ends the vassalage without re-checking anyone's land; the caller prunes once the realm settles. */
	private static void endVassalageKeepingLand(Faction origin, Faction target, boolean hostile) {
		reset(origin, target, hostile);
		net.tfminecraft.simplefactions.espionage.EspionageService.forgetReports(origin, target);
		MercenaryLoyaltyWatcher.onRelationChanged(origin, target);
	}

	public static boolean isOverlord(Faction origin, Faction target) {
		String overlord = getOverlord(origin);
		if(overlord == null) return false;
		return overlord.equalsIgnoreCase(target.getId());
	}

	public static double getDiplomaticCost(Faction from, Faction to, RelationType r) {
		if (r == null || from == null || to == null) {
			return 0;
		}
		double cost = r.getBaseCost();
		if(!r.isSettable()) cost = 0;
		cost *= prestigeCostScale(prestigeOf(to));
		if(r.isVassalage()) {
			cost/=3.0;
		}
		if(cost != 0 && r.getBlocScaling() > 0) {
			cost *= 1 + r.getBlocScaling() * blocShare(from, to);
		}
		return cost;
	}

	public static double getDiplomaticCost(Faction from, Faction to, Attitude a) {
		if (a == null || from == null || to == null) {
			return 0;
		}
		double cost = a.getBaseCost();
		if (cost == 0) {
			return 0;
		}
		return cost * prestigeCostScale(prestigeOf(to));
	}

	/**
	 * True when this change spends more capacity than {@code available}.
	 * Ending or cheapening a relation is allowed even if the faction is already over capacity.
	 */
	public static boolean lacksCapacityForChange(double available, double newCost, double oldCost) {
		double increase = newCost - oldCost;
		return increase > 0.0 && available < increase;
	}

	/** The type the other faction will hold after {@code origin} sets {@code next} toward {@code target}. */
	public static RelationType partnerRelationAfter(Faction target, Faction origin, RelationType next) {
		if (next == null || target == null || origin == null) {
			return null;
		}
		if (reverseChange(target, origin, next) || next.willReset()) {
			return next.getLink();
		}
		return target.getRelation(origin.getId()).getType();
	}

	public static boolean actorLacksCapacity(Faction actor, Faction other, RelationType next, RelationType current) {
		if (actor == null || other == null || (next != null && next.equals(current))) {
			return false;
		}
		return lacksCapacityForChange(
				actor.getDiplomacyHandler().getAvailableCapacity(),
				getDiplomaticCost(actor, other, next),
				getDiplomaticCost(actor, other, current));
	}

	public static boolean partnerLacksRelationCapacity(Faction origin, Faction target, RelationType next) {
		if (origin == null || target == null) {
			return false;
		}
		RelationType theirCurrent = target.getRelation(origin.getId()).getType();
		return actorLacksCapacity(target, origin, partnerRelationAfter(target, origin, next), theirCurrent);
	}

	/** Trade and treaty overlays. A non-mutual type leaves the partner's overlay unchanged. */
	public static boolean partnerLacksOverlayCapacity(Faction origin, Faction target, RelationType next, RelationType theirCurrent) {
		if (origin == null || target == null || next == null) {
			return false;
		}
		RelationType theirNext = next.isMutual() ? next.getLink() : theirCurrent;
		return actorLacksCapacity(target, origin, theirNext, theirCurrent);
	}

	/** Keeps existing costs through 100 prestige, then applies diminishing returns. */
	private static double prestigeCostScale(double prestige) {
		double nonNegativePrestige = Math.max(0, prestige);
		if (nonNegativePrestige <= 100) {
			return nonNegativePrestige / 10.0;
		}
		return Math.sqrt(nonNegativePrestige);
	}

	/** The share of all factions' prestige that these two hold together, from 0 to 1. */
	static double blocShare(Faction from, Faction to) {
		double total = 0;
		for (Faction faction : FactionManager.factions) {
			if (faction == null) continue;
			total += Math.max(0, prestigeOf(faction));
		}
		if (total <= 0) {
			return 0;
		}
		double bloc = Math.max(0, prestigeOf(from));
		if (from != to) {
			bloc += Math.max(0, prestigeOf(to));
		}
		return Math.min(1, bloc / total);
	}

	private static double prestigeOf(Faction faction) {
		Double prestige = faction.getPrestige();
		return prestige == null ? 0 : prestige;
	}

	public static boolean sameRealm(Faction a, Faction b) {
		if (a == null || b == null) return false;
		if (a.getId().equalsIgnoreCase(b.getId())) return true;

		// Is A under B?
		if (isOnOverlordPath(a, b)) return true;

		// Is B under A?
		if (isOnOverlordPath(b, a)) return true;

		return false;
	}

	public static boolean atLimit(Faction f, RelationType r) {
		if(!r.hasLimit()) return false;
		int count = 0;
		for(Map.Entry<String, Relation> entry : f.getRelations().entrySet()) {
			if(entry.getValue().getType() != null && r.getId().equalsIgnoreCase(entry.getValue().getType().getId())) count++;
		}
		return count >= r.getLimit();
	}

	public static int getRelationCount(Faction f, RelationType r) {
		int count = 0;
		for(Map.Entry<String, Relation> entry : f.getRelations().entrySet()) {
			if(entry.getValue().getType() != null && r.getId().equalsIgnoreCase(entry.getValue().getType().getId())) count++;
		}
		return count;
	}
	
	public static void setRelation(Player p, RelationType r, Faction target, Faction origin, boolean check) {
		setRelation(p, r, target, origin, check, false);
	}

	public static boolean setRelationForced(RelationType r, Faction target, Faction origin) {
		return applyRelation(null, r, target, origin, false, true, false);
	}

	public static boolean setRelationByAdmin(Player p, RelationType r, Faction target, Faction origin) {
		if (p != null && !Permissions.isAdmin(p)) {
			Texts.send(p, "common.no-permission");
			return false;
		}
		return applyRelation(p, r, target, origin, false, false, false);
	}

	public static boolean setRelation(
			Player p,
			RelationType r,
			Faction target,
			Faction origin,
			boolean check,
			boolean forced) {
		return applyRelation(p, r, target, origin, check, forced, p != null && !forced);
	}

	private static boolean applyRelation(
			Player p,
			RelationType r,
			Faction target,
			Faction origin,
			boolean check,
			boolean forced,
			boolean requireOriginAuthority) {
		if (r == null || target == null || origin == null) {
			return false;
		}
		if (requireOriginAuthority && !DiplomacyAccess.canManage(p, origin)) {
			if (p != null) Texts.send(p, "relation.not-leader");
			return false;
		}
		if (origin.getId().equalsIgnoreCase(target.getId())) {
			if (p != null) Texts.send(p, "relation.self");
			return false;
		}
		Relation relation = new Relation(origin.getRelation(target.getId()));
		Relation reverse = new Relation(target.getRelation(origin.getId()));
		boolean reverseChange = reverseChange(target, origin, r);
		if(r.isVassalage()) {
			// War levy rows are snapshotted at declare / ally join only (61.01b); no mid-war add here.
			if(!origin.canHaveVassals()) {
				if(p != null) Texts.send(p, "relation.no-vassals");
				return false;
			}
			if(!vassalCheck(target, origin)) {
				if(p != null) Texts.send(p, "relation.already-subject");
				return false;
			}
			String topLiege = getTopLiege(origin);
			if(topLiege != null && topLiege.equalsIgnoreCase(target.getId())) {
				if(p != null) Texts.send(p, "relation.top-overlord");
				return false;
			}
		}
		if(atLimit(origin, r)) {
			if(p != null) Texts.send(p, "relation.limit");
			return false;
		}
		Reply coalitionBlock = isAllyType(r) ? CoalitionService.allianceBlock(origin, target) : null;
		if(!forced && coalitionBlock != null) {
			if(p != null) coalitionBlock.send(p);
			return false;
		}
		if(!forced && r.hasThreshold() && !opinionFulfilled(p, r.getThreshold(), target, origin)) {
			return false;
		}
		if(!forced && r.isMutual() && check) {
			sendRequest(p, origin, target, r);
			return false;
		}
		if(r.shouldUpdateMap() || (relation.getType() != null && relation.getType().shouldUpdateMap())) {
			if (FactionManager.getMap() != null) {
				FactionManager.getMap().enqueue("nation", origin.getRGB());
				FactionManager.getMap().enqueue("nation", target.getRGB());
			}
		}
		boolean wasVassalage = isOverlord(origin, target) || isOverlord(target, origin);
		var lieges = wasVassalage
				? ProvinceHandler.liegeConnections(isOverlord(origin, target) ? origin : target)
				: java.util.Map.<Faction, ProvinceHandler.Connection>of();
		boolean wasAllied = isAlly(relation), wasAlliedBack = isAlly(reverse);
		relation.setType(r);
		origin.setRelation(target, relation);
		if(reverseChange) {
			Player l = Members.player(target.getLeader());
			if(l != null && l.isOnline()) {
				Texts.send(l, "relation.changed-by-them", "faction", Texts.name(origin.getName()), "relation", Texts.name(r.getLink().getName()));
			}
			reverse.setType(r.getLink());
			target.setRelation(origin, reverse);
		} else if(r.willReset()) {
			reverse.setType(r.getLink());
			target.setRelation(origin, reverse);
		}
		// Former partners must not keep what they shared today
		if(wasVassalage && !isOverlord(origin, target) && !isOverlord(target, origin)
				|| wasAllied && !isAlly(relation) || wasAlliedBack && !isAlly(reverse))
			net.tfminecraft.simplefactions.espionage.EspionageService.forgetReports(origin, target);
		// A former liege keeps only the land that still connects without the subject's.
		ProvinceHandler.dropCutOff(lieges);
		if(p != null) Texts.send(p, "relation.set", "relation", Texts.name(r.getName()));
		//An alliance or vassalage can make a signed mercenary contract treachery
		MercenaryLoyaltyWatcher.onRelationChanged(origin, target);
		// A new overlord ends a coalition membership or target.
		CoalitionService.onRelationChanged();
		return true;
	}

	/** Whether the opinions a relation asks for are met; tells {@code p} each one that is not. */
	private static boolean opinionFulfilled(Player p, Threshold h, Faction target, Faction origin) {
		var needed = Texts.name(StringFormatter.formatHex(OpinionColourMapper.getOpinionColor(h.getOpinion())
				+ (h.getOpinion() > 0 ? "+" : "") + h.getOpinion()));
		boolean fulfilled = true;
		int opinion = origin.getRelation(target.getId()).getOpinion();
		if(!h.fulfilled(opinion)) {
			if(p != null) Texts.send(p, "relation.opinion-ours", "type", h.getFormattedType(), "needed", needed, "current", opinion);
			fulfilled = false;
		}
		if(h.isMutual()) {
			int reverseOpinion = target.getRelation(origin.getId()).getOpinion();
			if(!h.fulfilled(reverseOpinion)) {
				if(p != null) Texts.send(p, "relation.opinion-theirs", "type", h.getFormattedType(), "needed", needed, "current", reverseOpinion);
				fulfilled = false;
			}
		}
		return fulfilled;
	}

	/**
	 * Why a player may not set this relation during a war, or null if they may.
	 * Neither side of a new alliance may be at war, and a faction at war may not
	 * become someone's subject or tributary. Taking a subject while at war is fine.
	 */
	public static Reply wartimeBlock(RelationType r, Faction target, Faction origin) {
		if (r == null || target == null || origin == null) {
			return null;
		}
		if (r.getId().equalsIgnoreCase("ally")) {
			if (origin.getRelation(target.getId()).getType().getId().equalsIgnoreCase("ally")) return null;
			if (WarManager.isAtWar(origin)) return Reply.of("relation.war-no-allies");
			if (WarManager.isAtWar(target)) return Reply.of("relation.war-no-allies-them", "faction", Texts.name(target.getName()));
			return null;
		}
		if (r.isVassalage()) {
			// Changing the kind of subject an existing vassal is does not bind anyone new
			if (isOverlord(target, origin)) return null;
		} else if (r.getId().equalsIgnoreCase("tributary")) {
			if (isTributaryOf(origin, target)) return null;
		} else {
			return null;
		}
		if (WarManager.isAtWar(target)) return Reply.of("relation.war-no-subject", "faction", Texts.name(target.getName()));
		return null;
	}

	public static void setTradeRelation(Player p, RelationType r, Faction target, Faction origin, boolean check) {
		applyTradeRelation(p, r, target, origin, check, p != null);
	}

	private static boolean applyTradeRelation(
			Player p,
			RelationType r,
			Faction target,
			Faction origin,
			boolean check,
			boolean requireOriginAuthority) {
		if (r == null || target == null || origin == null) {
			return false;
		}
		if (requireOriginAuthority && !DiplomacyAccess.canManage(p, origin)) {
			if (p != null) Texts.send(p, "relation.not-leader");
			return false;
		}
		if (origin.getId().equalsIgnoreCase(target.getId())) {
			if (p != null) Texts.send(p, "relation.self");
			return false;
		}
		if(r.hasThreshold() && !opinionFulfilled(p, r.getThreshold(), target, origin)) {
			return false;
		}
		if(r.isMutual() && check) {
			sendTradeRequest(p, origin, target, r);
			return false;
		}
		origin.getDiplomacyHandler().setTradeRelation(target, r);
		if(r.isMutual()) {
			target.getDiplomacyHandler().setTradeRelation(origin, r.getLink());
		}
		if(p != null) Texts.send(p, "relation.trade.set", "relation", Texts.name(r.getName()));
		return true;
	}

	/**
	 * Ends origin's trade overlay toward target, as "No Treaty" does for treaties. The partner's
	 * half of a mutual agreement goes too, or loading would restore origin's half from it; their
	 * own one-sided overlays, such as an embargo on origin, stay.
	 */
	public static boolean endTradeRelation(Player p, Faction target, Faction origin) {
		if (target == null || origin == null) {
			return false;
		}
		if (p != null && !DiplomacyAccess.canManage(p, origin)) {
			Texts.send(p, "relation.not-leader");
			return false;
		}
		RelationType current = origin.getDiplomacyHandler().getTradeRelation(target.getId());
		if (current == null || current.hasLock()) {
			return false;
		}
		origin.getDiplomacyHandler().removeTradeRelation(target.getId());
		RelationType theirs = target.getDiplomacyHandler().getTradeRelation(origin.getId());
		if (theirs != null && (theirs.isMutual() || (current.isMutual() && theirs.equals(current.getLink())))) {
			target.getDiplomacyHandler().removeTradeRelation(origin.getId());
			Player leader = Members.player(target.getLeader());
			if (leader != null && leader.isOnline()) {
				Texts.send(leader, "relation.trade.ended-by-them",
						"faction", Texts.name(origin.getName()), "relation", Texts.name(theirs.getName()));
			}
		}
		if (p != null) Texts.send(p, "relation.trade.ended",
				"relation", Texts.name(current.getName()), "faction", Texts.name(target.getName()));
		return true;
	}

	public static void setTreatyRelation(Player p, RelationType r, Faction target, Faction origin, boolean check) {
		applyTreatyRelation(p, r, target, origin, check, p != null);
	}

	private static boolean applyTreatyRelation(
			Player p,
			RelationType r,
			Faction target,
			Faction origin,
			boolean check,
			boolean requireOriginAuthority) {
		if (r == null || target == null || origin == null) {
			return false;
		}
		if (requireOriginAuthority && !DiplomacyAccess.canManage(p, origin)) {
			if (p != null) Texts.send(p, "relation.not-leader");
			return false;
		}
		if (origin.getId().equalsIgnoreCase(target.getId())) {
			if (p != null) Texts.send(p, "relation.self");
			return false;
		}
		if(origin.getDiplomacyHandler().getTreatyNoticeEnd(target.getId()) != null
				&& r.equals(origin.getDiplomacyHandler().getTreatyRelation(target.getId()))) {
			withdrawTreatyNotice(r, target, origin);
			return true;
		}
		if(r.hasThreshold() && !opinionFulfilled(p, r.getThreshold(), target, origin)) {
			return false;
		}
		if(r.isClearTreaty()) {
			RelationType current = currentTreaty(origin, target);
			if(current != null && current.getCancelNoticeMillis() > 0) {
				return giveTreatyNotice(p, current, target, origin);
			}
			origin.getDiplomacyHandler().removeTreatyRelation(target.getId());
			target.getDiplomacyHandler().removeTreatyRelation(origin.getId());
			if(p != null) Texts.send(p, "relation.treaty.cleared");
			return true;
		}
		RelationType current = currentTreaty(origin, target);
		if(current != null && !r.isMutual() && !r.equals(current) && current.getCancelNoticeMillis() > 0) {
			// Only a treaty both sides agree to may replace a pact that needs notice to end.
			if(p != null) Texts.send(p, "relation.treaty.needs-notice", "relation", Texts.name(current.getName()));
			return false;
		}
		if(r.isMutual() && check) {
			sendTreatyRequest(p, origin, target, r);
			return false;
		}
		boolean noticeWithdrawn = treatyNoticeEnd(origin, target) != null;
		clearTreatyNotices(origin, target);
		origin.getDiplomacyHandler().setTreatyRelation(target, r);
		if(r.isMutual()) {
			target.getDiplomacyHandler().setTreatyRelation(origin, r.getLink());
		}
		if(p != null) Texts.send(p, "relation.treaty.set", "relation", Texts.name(r.getName()));
		if(noticeWithdrawn) {
			notifyMembers(origin, Reply.of("relation.treaty.renewed", "relation", Texts.name(r.getName()), "faction", Texts.name(target.getName())));
			notifyMembers(target, Reply.of("relation.treaty.renewed", "relation", Texts.name(r.getName()), "faction", Texts.name(origin.getName())));
		}
		return true;
	}

	public static void setTreatyRelationForced(RelationType r, Faction target, Faction origin) {
		if (r == null || target == null || origin == null) {
			return;
		}
		if (r.isClearTreaty()) {
			origin.getDiplomacyHandler().removeTreatyRelation(target.getId());
			target.getDiplomacyHandler().removeTreatyRelation(origin.getId());
			return;
		}
		clearTreatyNotices(origin, target);
		origin.getDiplomacyHandler().setTreatyRelation(target, r);
		if (r.isMutual() && r.getLink() != null) {
			target.getDiplomacyHandler().setTreatyRelation(origin, r.getLink());
		}
	}

	private static RelationType currentTreaty(Faction origin, Faction target) {
		RelationType ours = origin.getDiplomacyHandler().getTreatyRelation(target.getId());
		return ours != null ? ours : target.getDiplomacyHandler().getTreatyRelation(origin.getId());
	}

	private static void clearTreatyNotices(Faction a, Faction b) {
		a.getDiplomacyHandler().clearTreatyNotice(b.getId());
		b.getDiplomacyHandler().clearTreatyNotice(a.getId());
	}

	/** When the treaty between a and b ends after notice from either side, or null when neither gave notice. */
	public static Long treatyNoticeEnd(Faction a, Faction b) {
		if (a == null || b == null) {
			return null;
		}
		Long ours = a.getDiplomacyHandler().getTreatyNoticeEnd(b.getId());
		return ours != null ? ours : b.getDiplomacyHandler().getTreatyNoticeEnd(a.getId());
	}

	/** Time left on the notice to end the treaty between a and b, such as "13d 23h", or null when no notice runs. */
	public static String treatyNoticeRemaining(Faction a, Faction b) {
		Long endsAt = treatyNoticeEnd(a, b);
		return endsAt == null ? null : CanHaveLaw.formatRemaining(endsAt - clock.getAsLong());
	}

	/** Whether viewer's own faction gave the running notice to end its treaty with other. */
	public static boolean gaveTreatyNotice(Faction viewer, Faction other) {
		return viewer.getDiplomacyHandler().getTreatyNoticeEnd(other.getId()) != null;
	}

	private static boolean giveTreatyNotice(Player p, RelationType current, Faction target, Faction origin) {
		String running = treatyNoticeRemaining(origin, target);
		if (running != null) {
			if (p != null) Texts.send(p, "relation.treaty.already-ending",
					"relation", Texts.name(current.getName()), "faction", Texts.name(target.getName()), "time", running);
			return false;
		}
		long endsAt = clock.getAsLong() + current.getCancelNoticeMillis();
		origin.getDiplomacyHandler().setTreatyNoticeEnd(target.getId(), endsAt);
		String left = treatyNoticeRemaining(origin, target);
		LogManager.relations("NOTICE treaty %s -> %s %s endsAt=%d", origin.getId(), target.getId(), current.getId(), endsAt);
		notifyMembers(origin, Reply.of("relation.treaty.notice-given", "relation", Texts.name(current.getName()), "faction", Texts.name(target.getName()), "time", left));
		notifyMembers(target, Reply.of("relation.treaty.notice-received", "relation", Texts.name(current.getName()), "faction", Texts.name(origin.getName()), "time", left));
		return true;
	}

	private static void withdrawTreatyNotice(RelationType r, Faction target, Faction origin) {
		clearTreatyNotices(origin, target);
		LogManager.relations("WITHDRAW treaty notice %s -> %s %s", origin.getId(), target.getId(), r.getId());
		notifyMembers(origin, Reply.of("relation.treaty.notice-withdrawn", "relation", Texts.name(r.getName()), "faction", Texts.name(target.getName())));
		notifyMembers(target, Reply.of("relation.treaty.notice-withdrawn-by-them", "relation", Texts.name(r.getName()), "faction", Texts.name(origin.getName())));
	}

	/** Ends every treaty whose notice ran out by now and tells both sides. */
	public static void expireTreatyNotices(long now) {
		for (Faction f : new ArrayList<>(FactionManager.factions)) {
			if (f == null) continue;
			for (Map.Entry<String, Long> notice : new ArrayList<>(f.getDiplomacyHandler().getTreatyNotices().entrySet())) {
				if (notice.getValue() > now) continue;
				RelationType ended = f.getDiplomacyHandler().getTreatyRelation(notice.getKey());
				f.getDiplomacyHandler().removeTreatyRelation(notice.getKey());
				Faction other = FactionManager.getByString(notice.getKey());
				if (other == null) continue;
				other.getDiplomacyHandler().removeTreatyRelation(f.getId());
				if (ended == null) continue;
				LogManager.relations("EXPIRE treaty %s -> %s %s", f.getId(), other.getId(), ended.getId());
				notifyMembers(f, Reply.of("relation.treaty.ended", "relation", Texts.name(ended.getName()), "faction", Texts.name(other.getName())));
				notifyMembers(other, Reply.of("relation.treaty.ended", "relation", Texts.name(ended.getName()), "faction", Texts.name(f.getName())));
			}
		}
	}

	private static void notifyMembers(Faction f, Reply text) {
		for (String member : f.getMembers()) {
			Player p = Members.player(member);
			if (p != null && p.isOnline()) text.send(p);
		}
	}

	public static void setTradeRelationForced(RelationType r, Faction target, Faction origin) {
		if (r == null || target == null || origin == null) {
			return;
		}
		origin.getDiplomacyHandler().setTradeRelation(target, r);
		if (r.isMutual() && r.getLink() != null) {
			target.getDiplomacyHandler().setTradeRelation(origin, r.getLink());
		}
	}
	
	public static boolean reverseChange(Faction target, Faction origin, RelationType t) {
		RelationType linked = t.getLink() != null ? t.getLink() : RelationLoader.getDefaultType();
		RelationType outgoing = origin.getRelation(target.getId()).getType();
		RelationType incoming = target.getRelation(origin.getId()).getType();
		return ((outgoing != null && outgoing.willReset()) || (incoming != null && incoming.willReset()))
				&& linked != null && (incoming == null || !linked.getId().equalsIgnoreCase(incoming.getId()));
	}
	
	public static String getOverlord(Faction f) {
		for(Map.Entry<String, Relation> entry : f.getRelations().entrySet()) {
			if(entry.getValue().getType() != null && entry.getValue().getType().isOverlord()) return entry.getKey();
		}
		return null;
	}
	
	/** Whether origin's own relation to target is an alliance. */
	public static boolean isAlly(Faction origin, Faction target) {
		return origin != null && target != null && isAlly(origin.getRelation(target.getId()));
	}

	private static boolean isAllyType(RelationType type) {
		return "ally".equalsIgnoreCase(type.getId());
	}

	private static boolean isAlly(Relation relation) {
		return relation != null && relation.getType() != null && "ally".equalsIgnoreCase(relation.getType().getId());
	}

	public static List<Faction> getAllies(Faction f){
		List<Faction> allies = new ArrayList<>();
		for(Map.Entry<String, Relation> entry : f.getRelations().entrySet()) {
			if(isAlly(entry.getValue())) allies.add(FactionManager.getByString(entry.getKey()));
		}
		return allies;
	}

	public static boolean hasTradeEmbargo(Faction origin, Faction target) {
		if (origin == null || target == null || origin.getDiplomacyHandler() == null) {
			return false;
		}
		RelationType trade = origin.getDiplomacyHandler().getTradeRelation(target.getId());
		return trade != null && trade.blocksShops();
	}

	public static boolean hasNonAggressionPact(Faction a, Faction b) {
		if (a == null || b == null) {
			return false;
		}
		return treatyBlocksWar(a, b) || treatyBlocksWar(b, a);
	}

	private static boolean treatyBlocksWar(Faction from, Faction to) {
		RelationType treaty = from.getDiplomacyHandler().getTreatyRelation(to.getId());
		return treaty != null && treaty.blocksWar();
	}

	public static boolean isTributaryOf(Faction suzerain, Faction tributary) {
		if (suzerain == null || tributary == null) {
			return false;
		}
		Relation relation = suzerain.getRelation(tributary.getId());
		if (relation == null || relation.getType() == null) {
			return false;
		}
		return relation.getType().getId().equalsIgnoreCase("tributary");
	}
	
	@SuppressWarnings("unchecked")
	public static List<Faction> getSubjects(Faction f){
		List<Faction> subjects = new ArrayList<>();
		if(f == null) return subjects;
		for(Map.Entry<String, Relation> entry : ((Map<String, Relation>) f.getRelations().clone()).entrySet()) {
			Faction potential = FactionManager.getByString(entry.getKey());
			if(potential == null) {
				LogManager.relations(
						"PRUNE %s dropped %s rel=%s (faction missing)",
						f.getId(),
						entry.getKey(),
						FactionManager.describeRelation(entry.getValue()));
				f.getRelations().remove(entry.getKey());
				continue;
			}
			if(entry.getValue() != null
					&& entry.getValue().getType() != null
					&& entry.getValue().getType().isVassalage()) {
				subjects.add(potential);
			}
		}
		return subjects;
	}
	
	public static String getTopLiege(Faction f) {
	    String liege = getOverlord(f);

	    while (liege != null) {
	        Faction overlord = FactionManager.getByString(liege);
	        if (overlord == null) {
	            break;
	        }

	        String nextLiege = getOverlord(overlord);
	        if (nextLiege == null) {
	            break;
	        }

	        liege = nextLiege;
	    }

	    return liege;
	}

	public static void transferSubject(Faction subject, Faction reciever) {
		if (subject == null || reciever == null) {
			return;
		}
		if (!reciever.canHaveVassals()) {
			return;
		}
		String overlord = getOverlord(subject);
		if (overlord == null) {
			return;
		}
		Faction o = FactionManager.getByString(overlord);
		if (o == null) {
			return;
		}
		Relation relation = o.getRelation(subject.getId());
		if (relation == null || relation.getType() == null) {
			return;
		}
		RelationType type = relation.getType();
		// Validate every forced-transfer constraint before ending the existing relationship.
		if (reciever.getId().equalsIgnoreCase(o.getId())
				|| reciever.getId().equalsIgnoreCase(subject.getId())
				|| atLimit(reciever, type) || isOnOverlordPath(reciever, subject)) return;
		// Prune the former lieges only once the subject sits under its new liege, which may share them.
		var lieges = ProvinceHandler.liegeConnections(subject);
		endVassalageKeepingLand(o, subject, false);
		setRelationForced(type, subject, reciever);
		ProvinceHandler.dropCutOff(lieges);
	}

	public static boolean isOnOverlordPath(Faction origin, Faction target) {
		String liege = getOverlord(origin);

	    while (liege != null) {
	        Faction overlord = FactionManager.getByString(liege);
	        if (overlord == null) {
	            break;
	        }
			if(overlord.getId().equalsIgnoreCase(target.getId())) return true;

	        String nextLiege = getOverlord(overlord);
	        if (nextLiege == null) {
	            break;
	        }

	        liege = nextLiege;
	    }

	    return false;
	}

	
	public static boolean vassalCheck(Faction target, Faction origin) {
		if(getOverlord(target) == null) return true;
		if(getOverlord(target).equalsIgnoreCase(origin.getId())) return true;
		return false;
	}
	
	public static boolean setAttitude(Player p, Attitude a, Faction target, Faction origin) {
		if (p == null || a == null || target == null || origin == null) {
			return false;
		}
		if (!DiplomacyAccess.canManage(p, origin)) {
			Texts.send(p, "relation.not-leader");
			return false;
		}
		if (origin.getId().equalsIgnoreCase(target.getId())) {
			Texts.send(p, "relation.self");
			return false;
		}
		Relation r = origin.getRelation(target.getId());
		Attitude current = r.getAttitude();
		if (current != null && current.getId().equalsIgnoreCase(a.getId())) {
			Texts.send(p, "relation.attitude.set", "attitude", Texts.name(a.getName()));
			return true;
		}
		double oldCost = getDiplomaticCost(origin, target, current);
		double newCost = getDiplomaticCost(origin, target, a);
		if (lacksCapacityForChange(origin.getDiplomacyHandler().getAvailableCapacity(), newCost, oldCost)) {
			Texts.send(p, "relation.attitude.no-capacity");
			return false;
		}
		r.setAttitude(a);
		origin.setRelation(target, r);
		Texts.send(p, "relation.attitude.set", "attitude", Texts.name(a.getName()));
		return true;
	}
	
	private static void sendDiplomacyRequest(
			Player sender,
			Faction origin,
			Faction target,
			RelationType type,
			boolean trade,
			boolean treaty,
			String sentKey,
			String receivedKey) {
		if (sender == null || origin == null || target == null || type == null) {
			return;
		}
		Player recipient = Members.player(target.getLeader());
		if (recipient == null || !recipient.isOnline()) {
			Texts.send(sender, "relation.request.leader-offline");
			return;
		}
		RelationRequest request = new RelationRequest(
				origin.getOrCreateMainGuild(), origin.getId(), target.getId(), Members.key(sender), type, trade, treaty);
		RequestManager.addRequest(sender, recipient, request);
		if (RequestManager.getRequest(recipient) != request) {
			return;
		}
		Texts.send(sender, sentKey, "faction", Texts.name(target.getName()), "relation", Texts.name(type.getName()));
		Texts.send(recipient, receivedKey, "relation", Texts.name(type.getName()), "faction", Texts.name(origin.getName()));
		Texts.send(recipient, "request.accept");
		Texts.send(recipient, "request.timeout");
	}

	private static void sendRequest(Player sender, Faction origin, Faction target, RelationType type) {
		sendDiplomacyRequest(
				sender, origin, target, type, false, false,
				"relation.request.relation-sent", "relation.request.relation");
	}

	private static boolean validAcceptance(Player p, RelationRequest req, Faction reciever) {
		if (reciever == null) {
			Texts.send(p, "request.no-faction");
			return false;
		}
		Faction sender = req.getFaction();
		if (sender == null || FactionManager.getByString(sender.getId()) != sender || req.getType() == null) {
			Texts.send(p, "relation.request.invalid");
			return false;
		}
		if (req.getOriginFactionId() != null && !req.getOriginFactionId().equalsIgnoreCase(sender.getId())) {
			Texts.send(p, "relation.request.invalid");
			return false;
		}
		if (req.getSenderKey() != null && !DiplomacyAccess.canManage(req.getSenderKey(), sender)) {
			Texts.send(p, "relation.request.invalid");
			return false;
		}
		if (req.getTargetFactionId() != null && !req.getTargetFactionId().equalsIgnoreCase(reciever.getId())) {
			Texts.send(p, "relation.request.invalid");
			return false;
		}
		return true;
	}
	
	public static void acceptRequest(Player p) {
		if (!(RequestManager.getRequest(p) instanceof RelationRequest req)) {
			return;
		}
		Faction reciever = FactionManager.getByLeader(Members.key(p));
		if (!validAcceptance(p, req, reciever)) {
			return;
		}
		Faction sender = req.getFaction();
		Player sp = Members.player(sender.getLeader());
		// The war may have started after the request was sent
		Reply blocked = wartimeBlock(req.getType(), reciever, sender);
		if(blocked != null) {
			blocked.send(p);
			if(sp != null && sp.isOnline()) blocked.send(sp);
			return;
		}
		if (applyRelation(p, req.getType(), reciever, sender, false, false, false) && sp != null && sp.isOnline()) {
			Texts.send(sp, "relation.request.relation-accepted", "faction", Texts.name(reciever.getName()),
					"relation", Texts.name(req.getType().getName()));
		}
	}

	private static void sendTradeRequest(Player sender, Faction origin, Faction target, RelationType type) {
		sendDiplomacyRequest(
				sender, origin, target, type, true, false,
				"relation.request.trade-sent", "relation.request.trade");
	}
	
	public static void acceptTradeRequest(Player p) {
		if (!(RequestManager.getRequest(p) instanceof RelationRequest req)) {
			return;
		}
		Faction reciever = FactionManager.getByLeader(Members.key(p));
		if (!validAcceptance(p, req, reciever)) {
			return;
		}
		Faction sender = req.getFaction();
		Player sp = Members.player(sender.getLeader());
		if (applyTradeRelation(p, req.getType(), reciever, sender, false, false) && sp != null && sp.isOnline()) {
			Texts.send(sp, "relation.request.trade-accepted", "faction", Texts.name(reciever.getName()),
					"relation", Texts.name(req.getType().getName()));
		}
	}

	private static void sendTreatyRequest(Player sender, Faction origin, Faction target, RelationType type) {
		sendDiplomacyRequest(
				sender, origin, target, type, false, true,
				"relation.request.treaty-sent", "relation.request.treaty");
	}

	public static void acceptTreatyRequest(Player p) {
		if (!(RequestManager.getRequest(p) instanceof RelationRequest req)) {
			return;
		}
		Faction reciever = FactionManager.getByLeader(Members.key(p));
		if (!validAcceptance(p, req, reciever)) {
			return;
		}
		Faction sender = req.getFaction();
		Player sp = Members.player(sender.getLeader());
		if (applyTreatyRelation(p, req.getType(), reciever, sender, false, false) && sp != null && sp.isOnline()) {
			Texts.send(sp, "relation.request.treaty-accepted", "faction", Texts.name(reciever.getName()),
					"relation", Texts.name(req.getType().getName()));
		}
	}
}
