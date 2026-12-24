package net.tfminecraft.simplefactions.war.campaign.raid;

import net.tfminecraft.simplefactions.identity.Members;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerQuitEvent;

import net.tfminecraft.tlibs.character.CharacterSessionStartEvent;

import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.battle.campaign.warband.CampaignWarbandBattleService;
import net.tfminecraft.simplefactions.war.battle.campaign.warband.CampaignWarbandSideLock;
import net.tfminecraft.simplefactions.war.battle.persistence.BattlePersistenceService;
import net.tfminecraft.simplefactions.war.battle.template.BattleTemplate;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandManager;
import net.tfminecraft.simplefactions.war.campaign.progression.CampaignSideService.CampaignSideRole;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleSideMembers;
import net.tfminecraft.simplefactions.war.core.Side;
import net.tfminecraft.simplefactions.war.core.War;

public final class CampaignRaidWarbandService {
	private CampaignRaidWarbandService() {}

	public static String attackerWarbandId(CampaignRaid raid) {
		if (raid == null || raid.getWarbandIdPrefix() == null || raid.getWarbandIdPrefix().isBlank()) {
			return null;
		}
		return raid.getWarbandIdPrefix() + "_attacker";
	}

	public static String defenderWarbandId(CampaignRaid raid) {
		if (raid == null || raid.getWarbandIdPrefix() == null || raid.getWarbandIdPrefix().isBlank()) {
			return null;
		}
		return raid.getWarbandIdPrefix() + "_defender";
	}

	public static boolean isRaidWarbandHiddenFromPlayer(Warband warband, org.bukkit.entity.Player player) {
		if (warband == null || !isRaidWarband(warband) || player == null) {
			return false;
		}
		net.tfminecraft.simplefactions.objects.Faction faction =
				net.tfminecraft.simplefactions.managers.FactionManager.getByMember(Members.key(player));
		if (faction == null) {
			faction = net.tfminecraft.simplefactions.managers.FactionManager.getByLeader(Members.key(player));
		}
		for (War war : WarManager.getActive()) {
			CampaignRaid raid = CampaignRaidService.getActive(war);
			if (raid == null || raid.getState() != CampaignRaidState.MUSTER) {
				continue;
			}
			String attackerId = attackerWarbandId(raid);
			String defenderId = defenderWarbandId(raid);
			if (!warband.getId().equalsIgnoreCase(attackerId)
					&& !warband.getId().equalsIgnoreCase(defenderId)) {
				continue;
			}
			if (CampaignRaidService.isMusterHiddenFromFaction(war, faction)) {
				return true;
			}
		}
		return false;
	}

	public static boolean isRaidWarband(Warband warband) {
		if (warband == null || warband.getId() == null) {
			return false;
		}
		for (War war : WarManager.getActive()) {
			CampaignRaid raid = CampaignRaidService.getActive(war);
			if (raid == null) {
				continue;
			}
			if (warband == getAttackerWarband(raid) || warband == getDefenderWarband(raid)) {
				return true;
			}
		}
		return false;
	}

	public static void createAttackerWarband(War war, CampaignRaid raid) {
		if (war == null || raid == null) {
			return;
		}
		ensureWarband(war, raid, true);
	}

	public static void createRaidWarbands(War war, CampaignRaid raid) {
		if (war == null || raid == null) {
			return;
		}
		ensureWarband(war, raid, true);
		ensureWarband(war, raid, false);
	}

	public static Warband getAttackerWarband(CampaignRaid raid) {
		if (raid == null || raid.getAttackerCoalition() == null) return null;
		return raidWarband(attackerWarbandId(raid), campaignSideIdForCoalition(raid.getAttackerCoalition()));
	}

	public static Warband getDefenderWarband(CampaignRaid raid) {
		if (raid == null || raid.getAttackerCoalition() == null) return null;
		return raidWarband(defenderWarbandId(raid), campaignSideIdForCoalition(raid.getAttackerCoalition().opposing()));
	}

	private static Warband raidWarband(String id, String sideId) {
		Warband band = id != null ? WarbandManager.getByString(id) : null;
		return band != null && band.isFaction() && sideId.equals(band.getCampaignSideId()) ? band : null;
	}

	public static void signupAttacker(War war, CampaignRaid raid, UUID playerId, String memberKey) {
		if (war == null || raid == null || playerId == null || memberKey == null) {
			return;
		}
		createRaidWarbands(war, raid);
		Warband warband = getAttackerWarband(raid);
		if (warband == null || warband.isIdentityHeld() || warband.hasMember(playerId)) {
			return;
		}
		CampaignSideRole coalition = raid.getAttackerCoalition();
		if (CampaignWarbandSideLock.refusal(war, coalition, playerId) != null) {
			return;
		}
		var character = Warband.participant(playerId, memberKey, null).orElse(null);
		if (character == null) return;
		applyRaidLeaderRules(war, warband, playerId, memberKey);
		warband.addMember(playerId, character);
		if (warband.getMemberCharacter(playerId).isPresent()) {
			// Raid callers save the war after enrolling.
			war.bindAccountCoalition(playerId, coalition);
		}
	}

	public static void signupDefender(War war, CampaignRaid raid, UUID playerId, String memberKey) {
		if (war == null || raid == null || playerId == null || memberKey == null) {
			return;
		}
		createRaidWarbands(war, raid);
		Warband warband = getDefenderWarband(raid);
		if (warband == null || warband.isIdentityHeld() || warband.hasMember(playerId)) {
			return;
		}
		CampaignSideRole coalition = raid.getAttackerCoalition().opposing();
		if (CampaignWarbandSideLock.refusal(war, coalition, playerId) != null) {
			return;
		}
		var character = Warband.participant(playerId, memberKey, null).orElse(null);
		if (character == null) return;
		Warband idle = WarbandManager.getByMemberId(playerId);
		if (idle != null) {
			CampaignWarbandBattleService.processLeave(playerId, Bukkit.getPlayer(playerId), idle, true);
		}
		applyRaidLeaderRules(war, warband, playerId, memberKey);
		warband.addMember(playerId, character);
		if (warband.getMemberCharacter(playerId).isPresent()) {
			// Raid callers save the war after enrolling.
			war.bindAccountCoalition(playerId, coalition);
		}
	}

	/** A hand-made warband that is in no battle doesn't keep anyone from defending. */
	private static boolean isBoundToWarband(Player player) {
		Warband warband = WarbandManager.getByMemberId(player.getUniqueId());
		return warband != null && !BattlePersistenceService.isIdleManualWarband(warband);
	}

	public static void enrollOnlineDefenders(War war, CampaignRaid raid) {
		if (war == null || raid == null) {
			return;
		}
		createRaidWarbands(war, raid);
		Side defenderSide = coalitionSide(war, raid.getAttackerCoalition() != null
				? raid.getAttackerCoalition().opposing()
				: null);
		if (defenderSide == null) {
			return;
		}
		for (String memberName : BattleSideMembers.collectEligibleMemberNames(defenderSide)) {
			Player player = Members.player(memberName);
			if (player == null || !player.isOnline()) {
				continue;
			}
			if (isBoundToWarband(player)) {
				continue;
			}
			signupDefender(war, raid, player.getUniqueId(), memberName);
		}
	}

	public static void tryEnrollDefenderOnLogin(Player player) {
		if (player == null) {
			return;
		}
		Faction faction = FactionManager.getByMember(Members.key(player));
		if (faction == null) {
			faction = FactionManager.getByLeader(Members.key(player));
		}
		if (faction == null || isBoundToWarband(player)) {
			return;
		}
		for (War war : WarManager.getActive()) {
			if (!war.isActive() || war.getSide(faction) == null) {
				continue;
			}
			CampaignRaid raid = CampaignRaidService.getActive(war);
			if (raid == null || raid.getState() != CampaignRaidState.FIGHTING) {
				continue;
			}
			CampaignSideRole playerCoalition = CampaignRaidService.coalitionForFaction(war, faction);
			CampaignSideRole defendingCoalition = raid.getAttackerCoalition() != null
					? raid.getAttackerCoalition().opposing()
					: null;
			if (playerCoalition != defendingCoalition) {
				continue;
			}
			signupDefender(war, raid, player.getUniqueId(), Members.key(player));
			if (WarbandManager.getByMemberId(player.getUniqueId()) != null) {
				WarManager.persist(war);
			}
			return;
		}
	}

	public static void promoteLeaderIfNeeded(Warband warband) {
		if (warband == null || !isRaidWarband(warband)) {
			return;
		}
		if (!warband.isPendingLeader() && warband.getRealMemberCount() > 0) {
			UUID currentLeader = warband.getLeaderId();
			if (currentLeader != null && warband.hasMember(currentLeader)) {
				return;
			}
		}
		UUID nextLeader = warband.getOldestRealMemberId(null);
		if (nextLeader != null) {
			warband.setLeaderId(nextLeader);
		} else {
			warband.resetToPendingLeader();
		}
	}

	public static void destroyRaidWarbands(War war, CampaignRaid raid) {
		if (raid == null) {
			return;
		}
		deleteIfPresent(getAttackerWarband(raid));
		deleteIfPresent(getDefenderWarband(raid));
	}

	private static void ensureWarband(War war, CampaignRaid raid, boolean attacker) {
		String id = attacker ? attackerWarbandId(raid) : defenderWarbandId(raid);
		if (id == null || WarbandManager.getByString(id) != null
				|| net.tfminecraft.simplefactions.war.battle.persistence.WarbandCharacters.isHeld(
						new java.io.File("plugins/SimpleFactions/Warbands", "warband_" + id + ".json"))) {
			return;
		}
		CampaignSideRole coalition = attacker
				? raid.getAttackerCoalition()
				: (raid.getAttackerCoalition() != null ? raid.getAttackerCoalition().opposing() : null);
		Side side = coalitionSide(war, coalition);
		if (side == null) {
			return;
		}
		String campaignSideId = campaignSideIdForCoalition(coalition);
		Warband warband = Warband.createRaidShell(id, side, campaignSideId);
		WarbandManager.addWarband(warband);
	}

	private static void applyRaidLeaderRules(War war, Warband warband, UUID playerId, String memberKey) {
		if (warband.isPendingLeader()) {
			warband.setLeaderId(playerId);
			return;
		}
		if (CampaignWarbandBattleService.isWarSideMainLeader(war, warband, memberKey)) {
			warband.setLeaderId(playerId);
		}
	}

	private static String campaignSideIdForCoalition(CampaignSideRole coalition) {
		return coalition == CampaignSideRole.AGGRESSOR
				? BattleTemplate.ATTACKER_SIDE
				: BattleTemplate.DEFENDER_SIDE;
	}

	private static Side coalitionSide(War war, CampaignSideRole coalition) {
		if (war == null || coalition == null) {
			return null;
		}
		return coalition == CampaignSideRole.AGGRESSOR ? war.getAttackers() : war.getDefenders();
	}

	private static void deleteIfPresent(Warband warband) {
		if (warband != null) {
			BattlePersistenceService.deleteWarband(warband);
		}
	}

	public static final class Listener implements org.bukkit.event.Listener {
		private final Map<UUID, String> pendingLeaderPromotion = new ConcurrentHashMap<>();

		/** Defenders enrol once their character is playing, not on login. */
		@EventHandler
		public void onSessionStart(CharacterSessionStartEvent event) {
			if (!Members.isCurrent(event.getSession())
					|| !Members.session(event.getPlayer()).filter(event.getSession()::equals).isPresent()) return;
			CampaignRaidWarbandService.tryEnrollDefenderOnLogin(event.getPlayer());
		}

		@EventHandler(priority = EventPriority.LOW)
		public void onQuitLow(PlayerQuitEvent event) {
			Player player = event.getPlayer();
			Warband warband = WarbandManager.getByMemberId(player.getUniqueId());
			if (warband == null || !CampaignRaidWarbandService.isRaidWarband(warband)) {
				return;
			}
			if (player.getUniqueId().equals(warband.getLeaderId())) {
				pendingLeaderPromotion.put(player.getUniqueId(), warband.getId());
			}
		}

		@EventHandler(priority = EventPriority.MONITOR)
		public void onQuitMonitor(PlayerQuitEvent event) {
			String warbandId = pendingLeaderPromotion.remove(event.getPlayer().getUniqueId());
			if (warbandId == null) {
				return;
			}
			Warband warband = WarbandManager.getByString(warbandId);
			if (warband != null) {
				CampaignRaidWarbandService.promoteLeaderIfNeeded(warband);
			}
		}

	}
}
