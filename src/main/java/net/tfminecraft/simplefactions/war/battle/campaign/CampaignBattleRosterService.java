package net.tfminecraft.simplefactions.war.battle.campaign;


import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.war.battle.campaign.warband.CampaignWarbandSignupService;
import java.time.Instant;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.war.core.Side;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.core.WarDevMode;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleJoinService;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.template.BattleTemplate;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandManager;
import net.tfminecraft.simplefactions.war.battle.persistence.BattlePersistenceService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleSideMembers;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock;
import net.tfminecraft.simplefactions.war.campaign.raid.fight.CampaignRaidBattleService;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.tlibs.feedback.Message;

public final class CampaignBattleRosterService {
	private CampaignBattleRosterService() {
	}

	public static void ensureEnrolled(War war, Battle battle) {
		ensureEnrolledAt(war, battle, CampaignClock.now(), false, false);
	}

	public static void ensureEnrolledForced(War war, Battle battle) {
		ensureEnrolledAt(war, battle, CampaignClock.now(), true, false);
	}

	public static void tryEnrollWhenSignupOpens(War war, Instant now) {
		if (war == null || !war.isActive() || now == null) {
			return;
		}
		Battle battle = BattleManager.getByWarId(war.getId());
		if (battle == null || battle.hasStarted()) {
			return;
		}
		ensureEnrolledAt(war, battle, now, false, true);
	}

	static void ensureEnrolledAt(
			War war,
			Battle battle,
			Instant now,
			boolean force,
			boolean broadcastIfNew) {
		if (war == null || battle == null || now == null) {
			return;
		}
		if (CampaignRaidBattleService.isCampaignRaidBattle(war, battle)) {
			return;
		}
		if (!force && !canEnrollCampaignWarbands(war, battle, now)) {
			return;
		}
		boolean hadShells = hasCampaignFactionShells(battle);
		enrollWarbands(war, battle);
		if (broadcastIfNew && !hadShells && hasCampaignFactionShells(battle) && !battle.hasStarted()) {
			broadcastJoinReady(war, battle);
		}
	}

	static boolean canEnrollCampaignWarbands(War war, Battle battle, Instant now) {
		if (WarDevMode.isEnabled()) {
			return true;
		}
		if (battle.hasStarted()) {
			return true;
		}
		return CampaignWarbandSignupService.isSignupOpen(war, now);
	}

	public static void enrollWarbands(War war, Battle battle) {
		if (war == null || battle == null) {
			return;
		}
		enrollSide(
				war,
				battle,
				CampaignBattleSides.warSideFor(war, battle, BattleTemplate.ATTACKER_SIDE),
				BattleTemplate.ATTACKER_SIDE);
		enrollSide(
				war,
				battle,
				CampaignBattleSides.warSideFor(war, battle, BattleTemplate.DEFENDER_SIDE),
				BattleTemplate.DEFENDER_SIDE);
		BattlePersistenceService.persistBattle(battle);
		for (BattleSide side : battle.getSides()) {
			for (Warband warband : side.getBands()) {
				BattlePersistenceService.persistWarband(warband);
			}
		}
	}

	private static boolean hasCampaignFactionShells(Battle battle) {
		return getCampaignWarband(battle, BattleTemplate.ATTACKER_SIDE) != null
				&& getCampaignWarband(battle, BattleTemplate.DEFENDER_SIDE) != null;
	}

	public static Warband getCampaignWarband(Battle battle, String battleSideId) {
		if (battle == null || battleSideId == null) return null;
		BattleSide side = battle.getSideById(battleSideId);
		if (side == null) return null;
		for (Warband band : side.getBands()) {
			if (band.isFaction() && battleSideId.equalsIgnoreCase(band.getCampaignSideId())) {
				return band;
			}
		}
		return null;
	}

	private static void enrollSide(War war, Battle battle, Side side, String battleSideId) {
		if (getCampaignWarband(battle, battleSideId) != null) return;
		// Keep attached legacy shells, but give new shells stable battle-specific identities.
		String baseId = "campaign_" + battle.getId() + "_" + battleSideId;
		String warbandId = baseId;
		for (int suffix = 2; WarbandManager.getByString(warbandId) != null; suffix++) {
			warbandId = baseId + "_" + suffix;
		}
		Warband warband = Warband.createCampaignSideShell(warbandId, war, side, battleSideId);
		WarbandManager.addWarband(warband);
		Reply joinError = BattleJoinService.join(warband, battle, battleSideId);
		if (joinError != null) {
			if (SimpleFactions.plugin != null) {
				SimpleFactions.plugin.getLogger().warning(
						"[SimpleFactions] Campaign warband join failed for "
								+ warbandId
								+ ": "
								+ joinError.shipped()
								+ "; attaching directly.");
			}
			BattleSide battleSide = battle.getSideById(battleSideId);
			if (battleSide != null) {
				battleSide.addBand(warband);
			}
		}
	}

	private static void broadcastJoinReady(War war, Battle battle) {
		Message message = Texts.get("battle.campaign.signup-open", "battle", Texts.name(battle.getDisplayName()));
		notifySide(CampaignBattleSides.warSideFor(war, battle, BattleTemplate.ATTACKER_SIDE), message);
		notifySide(CampaignBattleSides.warSideFor(war, battle, BattleTemplate.DEFENDER_SIDE), message);
	}

	private static void notifySide(Side side, Message message) {
		for (String memberName : BattleSideMembers.collectEligibleMemberNames(side)) {
			Player player = Members.player(memberName);
			if (player != null && player.isOnline()) {
				message.send(player);
			}
		}
	}
}
