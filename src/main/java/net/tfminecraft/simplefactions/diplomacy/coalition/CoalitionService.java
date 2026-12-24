package net.tfminecraft.simplefactions.diplomacy.coalition;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.regex.Pattern;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import net.kyori.adventure.text.Component;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.LogManager;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.utils.BannerPatterns;
import net.tfminecraft.simplefactions.war.truce.TruceService;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;

/**
 * Coalition rules and lifecycle: who may form, join, leave and lead one, what it may
 * target, and how it ends. Every change is saved straight away.
 */
public final class CoalitionService {
	public record Result(boolean ok, Reply message) {
		static Result ok(Reply message) {
			return new Result(true, message);
		}

		static Result fail(Reply message) {
			return new Result(false, message);
		}
	}

	public static final Reply DISABLED = Reply.of("coalition.disabled");
	public static final Reply NOT_IN_COALITION = Reply.of("coalition.not-in-one");
	public static final Reply NOT_LEADER = Reply.of("coalition.not-leader");
	public static final Reply NO_FACTION = Reply.of("coalition.no-faction");
	public static final Reply NO_COALITION = Reply.of("coalition.unknown");

	private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");
	private static final Pattern ALLOWED = Pattern.compile("[A-Za-z0-9 '\\-]+");
	/** Longest gap one tick may add to a paused countdown, so a stalled server cannot freeze it. */
	private static final long MAX_PAUSE_STEP = 10L * 60L * 1000L;

	private static long lastTick;

	private CoalitionService() {}

	// ---- Queries ----

	public static Coalition of(Faction faction) {
		if (faction == null) return null;
		for (Coalition coalition : CoalitionRegistry.all()) {
			if (coalition.isMember(faction.getId())) return coalition;
		}
		return null;
	}

	/** By id, or by name with or without its colours. */
	public static Coalition byName(String nameOrId) {
		if (nameOrId == null) return null;
		Coalition byId = CoalitionRegistry.get(nameOrId);
		if (byId != null) return byId;
		String wanted = plainName(nameOrId);
		for (Coalition coalition : CoalitionRegistry.all()) {
			if (plainName(coalition.getName()).equalsIgnoreCase(wanted)) return coalition;
		}
		return null;
	}

	public static List<Coalition> targeting(Faction faction) {
		List<Coalition> result = new ArrayList<>();
		if (faction == null) return result;
		for (Coalition coalition : CoalitionRegistry.all()) {
			if (coalition.isTarget(faction.getId())) result.add(coalition);
		}
		return result;
	}

	public static boolean sameCoalition(Faction a, Faction b) {
		Coalition coalition = of(a);
		return coalition != null && b != null && coalition.isMember(b.getId());
	}

	public static Faction leader(Coalition coalition) {
		return FactionManager.getByString(coalition.getLeaderId());
	}

	public static Faction target(Coalition coalition) {
		return FactionManager.getByString(coalition.getTargetId());
	}

	public static List<Faction> members(Coalition coalition) {
		List<Faction> result = new ArrayList<>();
		for (String id : coalition.getMemberIds()) {
			Faction faction = FactionManager.getByString(id);
			if (faction != null) result.add(faction);
		}
		return result;
	}

	public static boolean isIndependent(Faction faction) {
		return faction != null && RelationManager.getOverlord(faction) == null;
	}

	/** True once the target stopped being independent or existing, until a new one is chosen. */
	public static boolean targetLost(Coalition coalition) {
		return coalition.getTargetLostAt() != null;
	}

	public static String displayName(Coalition coalition) {
		return StringFormatter.formatHex(coalition.getName());
	}

	private static Component shown(Coalition coalition) {
		return Texts.name(displayName(coalition));
	}

	/** The name without colour codes, as players type it. */
	public static String plainName(String raw) {
		return ChatColor.stripColor(HEX.matcher(raw).replaceAll("")).trim();
	}

	/** The coalition's own banner, or its leader's while it has none. */
	public static ItemStack banner(Coalition coalition) {
		if (coalition.getBannerPatterns() != null) return BannerPatterns.toItem(coalition.getBannerPatterns());
		Faction leader = leader(coalition);
		if (leader == null || leader.getBanner() == null) return new ItemStack(Material.WHITE_BANNER);
		return new ItemStack(leader.getBanner());
	}

	/** The coalition's own colour, or its leader's while it has none; null when neither is known. */
	public static String colour(Coalition coalition) {
		if (coalition.getRgb() != null) return coalition.getRgb();
		Faction leader = leader(coalition);
		return leader == null ? null : leader.getRGB();
	}

	/** The banner patterns the coalition shows: its own, or its leader's. */
	public static List<String> bannerPatterns(Coalition coalition) {
		if (coalition.getBannerPatterns() != null) return coalition.getBannerPatterns();
		Faction leader = leader(coalition);
		return leader == null ? List.of() : leader.getBannerPatterns();
	}

	/** Time left before a coalition that lost its target disbands, or null when it has a target. */
	public static Duration targetLossRemaining(Coalition coalition) {
		if (coalition.getTargetLostAt() == null) return null;
		long deadline = coalition.getTargetLostAt() + CoalitionSettings.days(CoalitionSettings.targetLossDays)
				+ coalition.getTargetLossPausedMillis();
		return Duration.ofMillis(Math.max(0, deadline - CoalitionRegistry.now()));
	}

	// ---- Checks ----

	/** Why the faction cannot join or form a coalition right now, or null when it can. */
	static Reply membershipBlock(Faction faction) {
		if (!isIndependent(faction)) return Reply.of("coalition.independent-only");
		if (of(faction) != null) return Reply.of("coalition.already-in-one", "faction", Texts.name(faction.getName()));
		if (WarManager.isAtWar(faction)) {
			return Reply.of("coalition.at-war", "faction", Texts.name(faction.getName()));
		}
		Long until = CoalitionRegistry.cooldownUntil(faction.getId());
		if (until != null) {
			return Reply.of("coalition.cooldown", "faction", Texts.name(faction.getName()),
					"time", TruceService.formatRemaining(Duration.ofMillis(until - CoalitionRegistry.now())));
		}
		return null;
	}

	/** Why the faction cannot be in a coalition against the target, or null when it can. */
	static Reply targetBlock(Faction faction, Faction target) {
		if (faction.getId().equalsIgnoreCase(target.getId())) {
			return Reply.of("coalition.target-member");
		}
		if (!isIndependent(target)) return Reply.of("coalition.target-not-independent");
		if (RelationManager.isAlly(faction, target) || RelationManager.isAlly(target, faction)) {
			return Reply.of("coalition.target-ally", "faction", Texts.name(faction.getName()), "target", Texts.name(target.getName()));
		}
		if (RelationManager.hasNonAggressionPact(faction, target)) {
			return Reply.of("coalition.target-treaty", "faction", Texts.name(faction.getName()), "target", Texts.name(target.getName()));
		}
		if (TruceService.hasTruce(faction, target)) {
			return Reply.of("coalition.target-truce", "faction", Texts.name(faction.getName()), "target", Texts.name(target.getName()));
		}
		return null;
	}

	/**
	 * A coalition may only be aimed at a realm at least as strong as its strongest member,
	 * so it stays a tool against a dominant realm rather than for piling on a weak one.
	 */
	static Reply gateBlock(Collection<Faction> members, Faction target) {
		Faction strongest = null;
		double most = -1;
		for (Faction member : members) {
			double realm = CoalitionCost.realmPrestige(member);
			if (realm > most) {
				most = realm;
				strongest = member;
			}
		}
		double targetRealm = CoalitionCost.realmPrestige(target);
		if (strongest == null || targetRealm >= CoalitionSettings.gateRatio * most) return null;
		return Reply.of("coalition.target-too-weak", "target", Texts.name(target.getName()), "prestige", Math.round(targetRealm),
				"strongest", Texts.name(strongest.getName()), "strongest-prestige", Math.round(most));
	}

	/** Why the two may not ally while one is in a coalition aimed at the other, or null when they may. */
	public static Reply allianceBlock(Faction a, Faction b) {
		Coalition ofA = of(a);
		Coalition ofB = of(b);
		if ((ofA != null && ofA.isTarget(b.getId())) || (ofB != null && ofB.isTarget(a.getId()))) {
			return Reply.of("coalition.no-alliance");
		}
		return null;
	}

	private static Reply capacityBlock(Faction faction, boolean leader) {
		double cost = CoalitionCost.cost(faction, leader);
		double available = faction.getDiplomacyHandler().getAvailableCapacity();
		if (available >= cost) return null;
		return Reply.of("coalition.no-capacity", "faction", Texts.name(faction.getName()), "cost", Math.round(cost),
				"free", Math.round(available));
	}

	private static Reply nameBlock(String raw) {
		String plain = raw == null ? "" : plainName(raw);
		if (plain.length() < CoalitionSettings.nameMinLength || plain.length() > CoalitionSettings.nameMaxLength) {
			return Reply.of("coalition.name-length", "min", CoalitionSettings.nameMinLength,
					"max", CoalitionSettings.nameMaxLength);
		}
		if (!ALLOWED.matcher(plain).matches()) {
			return Reply.of("coalition.name-characters");
		}
		if (byName(plain) != null) return Reply.of("coalition.name-taken");
		return null;
	}

	private static Coalition ledBy(Faction faction) {
		Coalition coalition = of(faction);
		return coalition != null && coalition.isLeader(faction.getId()) ? coalition : null;
	}

	// ---- Player actions ----

	public static Result create(Faction creator, String name, Faction target) {
		if (!CoalitionSettings.enabled) return Result.fail(DISABLED);
		Reply block = membershipBlock(creator);
		if (block == null) block = nameBlock(name);
		if (block == null && target == null) block = NO_FACTION;
		if (block == null) block = targetBlock(creator, target);
		if (block == null) block = gateBlock(List.of(creator), target);
		if (block == null) block = capacityBlock(creator, true);
		if (block != null) return Result.fail(block);
		long now = CoalitionRegistry.now();
		Coalition coalition = new Coalition(CoalitionRegistry.newId(), name.trim(), creator.getId(), target.getId(), now);
		coalition.setSingleMemberSince(now);
		CoalitionRegistry.add(coalition);
		CoalitionRegistry.save();
		LogManager.relations("COALITION CREATE %s by %s against %s", coalition.getId(), creator.getId(), target.getId());
		notifyFaction(target, Reply.of("coalition.formed-against-you", "faction", Texts.name(creator.getName()), "coalition", shown(coalition)));
		return Result.ok(Reply.of("coalition.formed", "coalition", shown(coalition), "target", Texts.name(target.getName())));
	}

	public static Result invite(Faction leader, Faction invitee) {
		if (!CoalitionSettings.enabled) return Result.fail(DISABLED);
		Coalition coalition = ledBy(leader);
		if (coalition == null) return Result.fail(of(leader) == null ? NOT_IN_COALITION : NOT_LEADER);
		if (invitee == null) return Result.fail(NO_FACTION);
		if (coalition.isMember(invitee.getId())) return Result.fail(Reply.of("coalition.already-member"));
		if (coalition.isTarget(invitee.getId())) return Result.fail(Reply.of("coalition.invite-target"));
		if (!isIndependent(invitee)) return Result.fail(Reply.of("coalition.independent-only"));
		if (of(invitee) != null) return Result.fail(Reply.of("coalition.already-in-one", "faction", Texts.name(invitee.getName())));
		coalition.invite(invitee.getId(), CoalitionRegistry.now() + CoalitionSettings.days(CoalitionSettings.inviteExpiryDays));
		CoalitionRegistry.save();
		Faction target = target(coalition);
		notifyFaction(invitee, target == null
				? Reply.of("coalition.invited-no-target", "faction", Texts.name(leader.getName()), "coalition", shown(coalition),
						"name", plainName(coalition.getName()))
				: Reply.of("coalition.invited", "faction", Texts.name(leader.getName()), "coalition", shown(coalition),
						"target", Texts.name(target.getName()), "name", plainName(coalition.getName())));
		return Result.ok(Reply.of("coalition.invite-sent", "faction", Texts.name(invitee.getName())));
	}

	public static Result join(Faction joiner, Coalition coalition) {
		if (!CoalitionSettings.enabled) return Result.fail(DISABLED);
		if (coalition == null) return Result.fail(NO_COALITION);
		if (!coalition.isInvited(joiner.getId(), CoalitionRegistry.now())) {
			return Result.fail(Reply.of("coalition.not-invited"));
		}
		Reply block = admit(joiner, coalition);
		return block != null ? Result.fail(block) : Result.ok(Reply.of("coalition.joined-yours", "coalition", shown(coalition)));
	}

	/** Staff add a faction as if it had accepted an invite; every other joining rule applies. */
	public static Result adminAdd(Coalition coalition, Faction joiner) {
		if (!CoalitionSettings.enabled) return Result.fail(DISABLED);
		if (joiner == null) return Result.fail(NO_FACTION);
		Reply block = admit(joiner, coalition);
		if (block != null) return Result.fail(block);
		notifyFaction(joiner, Reply.of("coalition.staff-added", "coalition", shown(coalition)));
		return Result.ok(Reply.of("coalition.admin.added", "faction", Texts.name(joiner.getName()), "coalition", shown(coalition)));
	}

	/** Adds the faction once the join rules allow it; returns why not otherwise. */
	private static Reply admit(Faction joiner, Coalition coalition) {
		Reply block = membershipBlock(joiner);
		Faction target = target(coalition);
		if (block == null && (target == null || targetLost(coalition))) block = Reply.of("coalition.target-lost-join");
		if (block == null) block = targetBlock(joiner, target);
		List<Faction> members = members(coalition);
		if (block == null) {
			List<Faction> withJoiner = new ArrayList<>(members);
			withJoiner.add(joiner);
			block = gateBlock(withJoiner, target);
		}
		if (block == null) block = capacityBlock(joiner, false);
		if (block != null) return block;
		notifyMembers(coalition, Reply.of("coalition.joined", "faction", Texts.name(joiner.getName()), "coalition", shown(coalition)));
		coalition.addMember(joiner.getId(), CoalitionRegistry.now());
		coalition.setSingleMemberSince(null);
		CoalitionRegistry.save();
		return null;
	}

	public static Result leave(Faction member) {
		Coalition coalition = of(member);
		if (coalition == null) return Result.fail(NOT_IN_COALITION);
		if (CoalitionWars.joinedThroughCoalition(member)) {
			return Result.fail(Reply.of("coalition.leave-at-war"));
		}
		removeMember(coalition, member, true);
		notifyMembers(coalition, Reply.of("coalition.left", "faction", Texts.name(member.getName()), "coalition", shown(coalition)));
		return Result.ok(Reply.of("coalition.left-yours", "coalition", shown(coalition)));
	}

	public static Result kick(Faction leader, Faction member) {
		Coalition coalition = ledBy(leader);
		if (coalition == null) return Result.fail(of(leader) == null ? NOT_IN_COALITION : NOT_LEADER);
		if (member == null || !coalition.isMember(member.getId())) return Result.fail(Reply.of("coalition.not-a-member"));
		if (coalition.isLeader(member.getId())) return Result.fail(Reply.of("coalition.kick-self"));
		removeMember(coalition, member, true);
		notifyFaction(member, Reply.of("coalition.removed-you", "coalition", shown(coalition)));
		notifyMembers(coalition, Reply.of("coalition.removed", "faction", Texts.name(member.getName())));
		return Result.ok(Reply.of("coalition.kicked", "faction", Texts.name(member.getName())));
	}

	public static Result transferLeadership(Faction leader, Faction member) {
		Coalition coalition = ledBy(leader);
		if (coalition == null) return Result.fail(of(leader) == null ? NOT_IN_COALITION : NOT_LEADER);
		if (member == null || !coalition.isMember(member.getId())) return Result.fail(Reply.of("coalition.not-a-member"));
		if (coalition.isLeader(member.getId())) return Result.fail(Reply.of("coalition.already-leader"));
		setLeader(coalition, member);
		return Result.ok(Reply.of("coalition.leader-set", "faction", Texts.name(member.getName())));
	}

	public static Result retarget(Faction leader, Faction target) {
		if (!CoalitionSettings.enabled) return Result.fail(DISABLED);
		Coalition coalition = ledBy(leader);
		if (coalition == null) return Result.fail(of(leader) == null ? NOT_IN_COALITION : NOT_LEADER);
		if (!targetLost(coalition)) return Result.fail(Reply.of("coalition.target-not-lost"));
		if (target == null) return Result.fail(NO_FACTION);
		List<Faction> members = members(coalition);
		for (Faction member : members) {
			Reply block = targetBlock(member, target);
			if (block != null) return Result.fail(block);
		}
		Reply gate = gateBlock(members, target);
		if (gate != null) return Result.fail(gate);
		coalition.setTargetId(target.getId());
		coalition.setTargetLostAt(null);
		coalition.setTargetLossPausedMillis(0);
		// The offensive code was approved for the old target.
		coalition.setOffensive(false);
		CoalitionRegistry.save();
		notifyMembers(coalition, Reply.of("coalition.target-changed", "coalition", shown(coalition), "target", Texts.name(target.getName())));
		notifyFaction(target, Reply.of("coalition.aimed-at-you", "coalition", shown(coalition)));
		return Result.ok(Reply.of("coalition.target-set", "target", Texts.name(target.getName())));
	}

	public static Result disband(Faction leader) {
		Coalition coalition = ledBy(leader);
		if (coalition == null) return Result.fail(of(leader) == null ? NOT_IN_COALITION : NOT_LEADER);
		if (CoalitionWars.activeCoalitionWar(coalition)) {
			return Result.fail(Reply.of("coalition.disband-at-war"));
		}
		dissolve(coalition, Reply.of("coalition.disbanded-by-leader", "coalition", shown(coalition)), true);
		return Result.ok(Reply.of("coalition.disbanded"));
	}

	public static Result setBanner(Faction leader, ItemStack held) {
		Coalition coalition = ledBy(leader);
		if (coalition == null) return Result.fail(of(leader) == null ? NOT_IN_COALITION : NOT_LEADER);
		if (held == null || !held.getType().toString().endsWith("_BANNER")) {
			return Result.fail(Reply.of("coalition.hold-banner"));
		}
		coalition.setBannerPatterns(BannerPatterns.fromItem(held));
		CoalitionRegistry.save();
		return Result.ok(Reply.of("coalition.banner-set"));
	}

	public static Result resetBanner(Faction leader) {
		Coalition coalition = ledBy(leader);
		if (coalition == null) return Result.fail(of(leader) == null ? NOT_IN_COALITION : NOT_LEADER);
		coalition.setBannerPatterns(null);
		CoalitionRegistry.save();
		return Result.ok(Reply.of("coalition.banner-reset"));
	}

	/** {@code R,G,B} for the website map, or {@code reset} to use the leader's colour again. */
	public static Result setColour(Faction leader, String rgb) {
		Coalition coalition = ledBy(leader);
		if (coalition == null) return Result.fail(of(leader) == null ? NOT_IN_COALITION : NOT_LEADER);
		if (rgb.equalsIgnoreCase("reset")) {
			coalition.setRgb(null);
			CoalitionRegistry.save();
			return Result.ok(Reply.of("coalition.colour-reset"));
		}
		Reply error = switch (FactionManager.validateRGB(rgb)) {
			case 0 -> null;
			case 2 -> Reply.of("common.colour-not-a-number");
			case 3 -> Reply.of("common.colour-out-of-range");
			case 4 -> Reply.of("common.colour-reserved");
			default -> Reply.of("common.colour-format");
		};
		if (error != null) return Result.fail(error);
		coalition.setRgb(rgb.replace(" ", ""));
		CoalitionRegistry.save();
		return Result.ok(Reply.of("coalition.colour-set", "colour", coalition.getRgb()));
	}

	/** Set by a redeemed offensive code or by staff. */
	public static void setOffensive(Coalition coalition, boolean offensive) {
		coalition.setOffensive(offensive);
		CoalitionRegistry.save();
		notifyMembers(coalition, offensive ? Reply.of("coalition.offensive", "coalition", shown(coalition))
				: Reply.of("coalition.defensive", "coalition", shown(coalition)));
		Faction target = target(coalition);
		if (target != null) notifyFaction(target, offensive ? Reply.of("coalition.offensive-against-you", "coalition", shown(coalition))
				: Reply.of("coalition.defensive-against-you", "coalition", shown(coalition)));
	}

	// ---- Staff actions ----

	public static void adminDisband(Coalition coalition) {
		dissolve(coalition, Reply.of("coalition.disbanded-by-staff", "coalition", shown(coalition)), false);
	}

	public static Result adminKick(Coalition coalition, Faction member) {
		if (member == null || !coalition.isMember(member.getId())) return Result.fail(Reply.of("coalition.admin.not-a-member"));
		removeMember(coalition, member, false);
		notifyFaction(member, Reply.of("coalition.staff-removed", "coalition", shown(coalition)));
		return Result.ok(Reply.of("coalition.admin.removed", "faction", Texts.name(member.getName()), "coalition", shown(coalition)));
	}

	public static Result adminSetLeader(Coalition coalition, Faction member) {
		if (member == null || !coalition.isMember(member.getId())) return Result.fail(Reply.of("coalition.admin.not-a-member"));
		setLeader(coalition, member);
		return Result.ok(Reply.of("coalition.admin.leader-set", "faction", Texts.name(member.getName()), "coalition", shown(coalition)));
	}

	// ---- Lifecycle ----

	/**
	 * Applies every rule that depends on time or on the rest of the world: members that
	 * lost independence, a missing leader, expired invites, a lost target and its
	 * countdown, and the single-member timeout.
	 */
	public static void tick() {
		long now = CoalitionRegistry.now();
		long elapsed = lastTick == 0 ? 0 : Math.max(0, Math.min(now - lastTick, MAX_PAUSE_STEP));
		lastTick = now;
		refreshAll(now, elapsed);
	}

	/** A relation changed, so someone may have lost their independence. Only the timer advances the pause clock. */
	public static void onRelationChanged() {
		refreshAll(CoalitionRegistry.now(), 0);
	}

	private static void refreshAll(long now, long elapsed) {
		// Without the factions loaded every member would look gone and every coalition would end.
		if (FactionManager.loading || FactionManager.factions.isEmpty()) return;
		boolean changed = false;
		for (Coalition coalition : CoalitionRegistry.all()) {
			changed |= refresh(coalition, now, elapsed);
		}
		if (changed) CoalitionRegistry.save();
	}

	/** Drops a deleted faction everywhere, since its id may be taken again. */
	public static void forget(String factionId) {
		for (Coalition coalition : CoalitionRegistry.all()) {
			coalition.removeMember(factionId);
			coalition.removeInvite(factionId);
			// A new faction may take the id; it must not become the target unseen.
			if (coalition.isTarget(factionId)) coalition.setTargetId(factionId + " (disbanded)");
		}
		CoalitionRegistry.clearCooldown(factionId);
		onRelationChanged();
		CoalitionRegistry.save();
	}

	private static boolean refresh(Coalition coalition, long now, long elapsed) {
		boolean changed = false;
		for (String id : coalition.getMemberIds()) {
			Faction member = FactionManager.getByString(id);
			if (member != null && isIndependent(member)) continue;
			coalition.removeMember(id);
			changed = true;
			String name = member == null ? id : member.getName();
			notifyMembers(coalition, Reply.of("coalition.lost-independence", "faction", Texts.name(name), "coalition", shown(coalition)));
		}
		if (coalition.getMembers().isEmpty()) {
			dissolve(coalition, null, false);
			return true;
		}
		if (!coalition.isMember(coalition.getLeaderId())) {
			succeed(coalition);
			changed = true;
		}
		changed |= coalition.getInvites().values().removeIf(until -> until <= now);
		changed |= refreshTarget(coalition, now, elapsed);
		if (CoalitionRegistry.get(coalition.getId()) == null) return true;
		return refreshSingleMember(coalition, now) || changed;
	}

	private static boolean refreshTarget(Coalition coalition, long now, long elapsed) {
		Faction target = target(coalition);
		boolean valid = isIndependent(target);
		if (!valid && coalition.getTargetLostAt() == null) {
			coalition.setTargetLostAt(now);
			coalition.setTargetLossPausedMillis(0);
			notifyMembers(coalition, Reply.of("coalition.target-lost", "coalition", shown(coalition),
					"days", CoalitionSettings.targetLossDays));
			return true;
		}
		if (valid && coalition.getTargetLostAt() != null) {
			coalition.setTargetLostAt(null);
			coalition.setTargetLossPausedMillis(0);
			notifyMembers(coalition, Reply.of("coalition.target-back", "target", Texts.name(target.getName())));
			return true;
		}
		if (coalition.getTargetLostAt() == null) return false;
		if (elapsed > 0 && CoalitionWars.activeCoalitionWar(coalition)) {
			coalition.setTargetLossPausedMillis(coalition.getTargetLossPausedMillis() + elapsed);
			return true;
		}
		if (targetLossRemaining(coalition).isZero()) {
			dissolve(coalition, Reply.of("coalition.disbanded-no-target", "coalition", shown(coalition)), false);
			return true;
		}
		return false;
	}

	private static boolean refreshSingleMember(Coalition coalition, long now) {
		if (coalition.getMembers().size() > 1) {
			if (coalition.getSingleMemberSince() == null) return false;
			coalition.setSingleMemberSince(null);
			return true;
		}
		if (coalition.getSingleMemberSince() == null) {
			coalition.setSingleMemberSince(now);
			return true;
		}
		if (now < coalition.getSingleMemberSince() + CoalitionSettings.days(CoalitionSettings.singleMemberDays)) return false;
		dissolve(coalition, Reply.of("coalition.disbanded-alone", "coalition", shown(coalition)), false);
		return true;
	}

	private static void removeMember(Coalition coalition, Faction member, boolean cooldown) {
		coalition.removeMember(member.getId());
		if (cooldown) {
			CoalitionRegistry.setCooldown(member.getId(),
					CoalitionRegistry.now() + CoalitionSettings.days(CoalitionSettings.leaveCooldownDays));
		}
		if (coalition.getMembers().isEmpty()) {
			dissolve(coalition, null, false);
			return;
		}
		if (coalition.isLeader(member.getId())) succeed(coalition);
		refreshSingleMember(coalition, CoalitionRegistry.now());
		CoalitionRegistry.save();
	}

	/** The remaining member with the most realm prestige takes over. */
	private static void succeed(Coalition coalition) {
		Faction next = null;
		for (Faction member : members(coalition)) {
			if (next == null || CoalitionCost.realmPrestige(member) > CoalitionCost.realmPrestige(next)) next = member;
		}
		setLeader(coalition, next);
	}

	private static void setLeader(Coalition coalition, Faction member) {
		coalition.setLeaderId(member.getId());
		CoalitionRegistry.save();
		notifyMembers(coalition, Reply.of("coalition.new-leader", "faction", Texts.name(member.getName()), "coalition", shown(coalition)));
	}

	private static void dissolve(Coalition coalition, Reply message, boolean cooldown) {
		CoalitionRegistry.remove(coalition);
		long until = CoalitionRegistry.now() + CoalitionSettings.days(CoalitionSettings.leaveCooldownDays);
		for (String id : coalition.getMemberIds()) {
			if (cooldown) CoalitionRegistry.setCooldown(id, until);
		}
		if (message != null) notifyMembers(coalition, message);
		CoalitionRegistry.save();
		LogManager.relations("COALITION DISBAND %s", coalition.getId());
	}

	// ---- Messages ----

	public static void notifyMembers(Coalition coalition, Reply message) {
		for (Faction member : members(coalition)) notifyFaction(member, message);
	}

	/** Sends the message to every online member of the faction. */
	public static void notifyFaction(Faction faction, Reply message) {
		if (faction == null) return;
		for (String member : faction.getMembers()) {
			Player player = Members.player(member);
			if (player != null && player.isOnline()) message.send(player);
		}
	}

	/** Test hook: forgets when the timer last ran. */
	static void resetTimer() {
		lastTick = 0;
	}
}
