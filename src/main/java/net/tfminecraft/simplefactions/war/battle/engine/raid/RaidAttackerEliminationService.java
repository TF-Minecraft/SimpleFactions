package net.tfminecraft.simplefactions.war.battle.engine.raid;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.engine.win.FieldWinService;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;
import net.tfminecraft.simplefactions.war.battle.template.BattleTemplate;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.war.stats.BattleStats;
import net.tfminecraft.simplefactions.war.stats.FighterStats;

/**
 * Who of the attackers is out of a raid. In a campaign raid that is whoever died or left: its jail
 * is the raiders' own start point, so standing there means nothing. In a staff raid the jail is a
 * place staff set, and an attacker standing in it is out too.
 */
public final class RaidAttackerEliminationService {
	private static final Map<String, Set<UUID>> OUT_ATTACKERS = new HashMap<>();
	// Campaign raids picked up after a server restart: until when raiders may still come back.
	private static final Map<String, Instant> RETURN_UNTIL = new HashMap<>();

	private RaidAttackerEliminationService() {
	}

	public static void resetForTests() {
		OUT_ATTACKERS.clear();
		RETURN_UNTIL.clear();
	}

	/**
	 * Picks a campaign raid up after a server restart. Who was out comes back from the battle's
	 * saved stats, and the others get the empty side grace to log in again.
	 */
	public static void resume(Battle battle, Instant now) {
		BattleSide attacker = battle.getSideById(BattleTemplate.ATTACKER_SIDE);
		BattleStats stats = battle.getStats();
		if (attacker == null) {
			return;
		}
		for (Warband warband : attacker.getBands()) {
			warband.getMemberCharacters().forEach((memberId, character) -> {
				FighterStats fighter = stats == null ? null : stats.fighters.get(Members.key(character));
				if (fighter != null && (fighter.deaths > 0 || fighter.logouts > 0)) {
					markOut(battle, memberId);
				}
			});
		}
		RETURN_UNTIL.put(battle.getId(), now.plusSeconds(Math.max(0, Cache.battleEmptySideGraceSeconds)));
	}

	public static void markOut(Battle battle, UUID memberId) {
		if (battle == null || memberId == null) {
			return;
		}
		OUT_ATTACKERS.computeIfAbsent(battle.getId(), ignored -> new HashSet<>()).add(memberId);
	}

	public static boolean isMarkedOut(Battle battle, UUID memberId) {
		if (battle == null || memberId == null) {
			return false;
		}
		Set<UUID> out = OUT_ATTACKERS.get(battle.getId());
		return out != null && out.contains(memberId);
	}

	public static boolean isAttackerSideEliminated(Battle battle) {
		if (battle == null || battle.getBattleType() != BattleType.RAID) {
			return false;
		}
		BattleSide attacker = battle.getSideById(BattleTemplate.ATTACKER_SIDE);
		if (attacker == null) {
			return false;
		}
		List<UUID> members = collectMemberIds(attacker);
		if (members.isEmpty()) {
			return battle.isCampaignRaid() && hadAttackers(battle);
		}
		endReturnGrace(battle, attacker, Instant.now());
		for (UUID memberId : members) {
			if (!isParticipantOut(battle, memberId, attacker)) {
				return false;
			}
		}
		return true;
	}

	public static int countActiveAttackers(Battle battle) {
		if (battle == null || battle.getBattleType() != BattleType.RAID) {
			return 0;
		}
		BattleSide attacker = battle.getSideById(BattleTemplate.ATTACKER_SIDE);
		if (attacker == null) {
			return 0;
		}
		int active = 0;
		for (UUID memberId : collectMemberIds(attacker)) {
			if (!isParticipantOut(battle, memberId, attacker)) {
				active++;
			}
		}
		return active;
	}

	public static int countAttackerRoster(Battle battle) {
		if (battle == null || battle.getBattleType() != BattleType.RAID) {
			return 0;
		}
		BattleSide attacker = battle.getSideById(BattleTemplate.ATTACKER_SIDE);
		if (attacker == null) {
			return 0;
		}
		return collectMemberIds(attacker).size();
	}

	public static void clearBattleState(Battle battle) {
		if (battle != null) {
			OUT_ATTACKERS.remove(battle.getId());
			RETURN_UNTIL.remove(battle.getId());
		}
	}

	private static boolean isParticipantOut(Battle battle, UUID memberId, BattleSide attacker) {
		if (isMarkedOut(battle, memberId)) {
			return true;
		}
		if (RETURN_UNTIL.containsKey(battle.getId())) {
			return false;
		}
		Player player = Bukkit.getPlayer(memberId);
		if (player == null || !player.isOnline()) {
			return true;
		}
		return !battle.isCampaignRaid() && FieldWinService.isAtJail(player, attacker);
	}

	/** Once the grace after a restart is over, whoever has not come back as their raider is out. */
	private static void endReturnGrace(Battle battle, BattleSide attacker, Instant now) {
		Instant until = RETURN_UNTIL.get(battle.getId());
		if (until == null || now.isBefore(until)) {
			return;
		}
		RETURN_UNTIL.remove(battle.getId());
		for (Warband warband : attacker.getBands()) {
			Set<UUID> back = new HashSet<>();
			warband.getOnlineMembers().forEach(player -> back.add(player.getUniqueId()));
			for (UUID memberId : warband.getMemberIds()) {
				if (!back.contains(memberId)) {
					markOut(battle, memberId);
				}
			}
		}
	}

	/** Raiders who leave or switch character drop off the roster, so an empty one can mean all are out. */
	private static boolean hadAttackers(Battle battle) {
		return battle.getStats() != null && battle.getStats().fighters.values().stream()
				.anyMatch(fighter -> BattleTemplate.ATTACKER_SIDE.equalsIgnoreCase(fighter.side));
	}

	private static List<UUID> collectMemberIds(BattleSide side) {
		List<UUID> ids = new ArrayList<>();
		for (Warband warband : side.getBands()) {
			ids.addAll(warband.getMemberIds());
		}
		return ids;
	}
}
