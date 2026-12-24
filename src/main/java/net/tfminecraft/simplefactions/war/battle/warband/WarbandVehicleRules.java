package net.tfminecraft.simplefactions.war.battle.warband;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService;
import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService.CampaignBattleContext;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaid;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidService;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidState;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidWarbandService;
import net.tfminecraft.simplefactions.war.campaign.raid.fight.CampaignRaidBattleService;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.vehicleframework.VehicleFramework;

public final class WarbandVehicleRules {
	public static final Reply JOIN_BLOCKED_MOUNTED = Reply.of("warband.join.on-vehicle");
	public static final String VEHICLE_BLOCKED_PRE_BATTLE =
			"You cannot use vehicles while signed up for a battle that has not started yet.";

	private WarbandVehicleRules() {
	}

	public static boolean isMountedOnVehicle(Player player) {
		if (player == null) {
			return false;
		}
		if (isVehicleFrameworkEnabled()) {
			try {
				if (VehicleFramework.getVehicleManager().getByPassenger(player) != null) {
					return true;
				}
			} catch (Throwable ignored) {
				// Fall through to Bukkit check.
			}
		}
		return player.isInsideVehicle();
	}

	public static Reply joinBlockedReason(Player player) {
		if (isMountedOnVehicle(player)) {
			return JOIN_BLOCKED_MOUNTED;
		}
		return null;
	}

	/** FIGHTING with a missing or ended battle must never reopen muster. */
	public enum EntryGate { NONE, MUSTER, BLOCKED }

	public static boolean blocksVehicleEntry(Player player) {
		return entryGate(player) != EntryGate.NONE;
	}

	public static EntryGate entryGate(Player player) {
		return player == null ? EntryGate.NONE : gateFor(WarbandManager.getByMemberId(player.getUniqueId()));
	}

	public static boolean blocksVehicleEntryForWarband(Warband warband) {
		return gateFor(warband) != EntryGate.NONE;
	}

	static EntryGate gateFor(Warband warband) {
		if (!isCampaignAutoWarband(warband)) {
			return EntryGate.NONE;
		}
		if (CampaignRaidWarbandService.isRaidWarband(warband)) {
			return raidGate(warband);
		}
		CampaignBattleContext ctx = CampaignBattleJoinService.findCampaignBattleForWarband(warband);
		if (ctx == null || ctx.battle().hasStarted()) return EntryGate.NONE;
		return ctx.battle().getStartedAt() == null ? EntryGate.MUSTER : EntryGate.BLOCKED;
	}

	private static EntryGate raidGate(Warband warband) {
		for (War war : net.tfminecraft.simplefactions.managers.WarManager.getActive()) {
			CampaignRaid raid = CampaignRaidService.getActive(war);
			if (raid == null) {
				continue;
			}
			Warband attacker = CampaignRaidWarbandService.getAttackerWarband(raid);
			Warband defender = CampaignRaidWarbandService.getDefenderWarband(raid);
			if (!warband.equals(attacker) && !warband.equals(defender)) {
				continue;
			}
			if (raid.getState() == CampaignRaidState.MUSTER) {
				return EntryGate.MUSTER;
			}
			if (raid.getState() == CampaignRaidState.FIGHTING) {
				String battleId = raid.getBattleId();
				if (battleId == null || battleId.isBlank()) {
					return EntryGate.BLOCKED;
				}
				Battle battle = BattleManager.getByString(battleId);
				return CampaignRaidBattleService.isCampaignRaidBattle(war, battle) && battle.hasStarted()
						? EntryGate.NONE : EntryGate.BLOCKED;
			}
		}
		return EntryGate.NONE;
	}

	public static boolean isCampaignAutoWarband(Warband warband) {
		if (warband == null) {
			return false;
		}
		if (CampaignRaidWarbandService.isRaidWarband(warband)) {
			return true;
		}
		return warband.isFaction() && warband.getCampaignSideId() != null;
	}

	private static boolean isVehicleFrameworkEnabled() {
		SimpleFactions plugin = SimpleFactions.getInstance();
		return plugin != null
				&& Bukkit.getPluginManager() != null
				&& Bukkit.getPluginManager().isPluginEnabled("VehicleFramework");
	}
}
