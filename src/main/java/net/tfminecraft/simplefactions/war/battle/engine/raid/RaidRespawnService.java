package net.tfminecraft.simplefactions.war.battle.engine.raid;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;
import net.tfminecraft.simplefactions.war.battle.enums.DefenderRespawnMode;
import net.tfminecraft.simplefactions.war.battle.persistence.BattlePersistenceService;
import net.tfminecraft.simplefactions.war.battle.template.BattleTemplate;

public final class RaidRespawnService {
	private RaidRespawnService() {
	}

	public static boolean applyRespawn(Battle battle, Player player, BattleSide side) {
		if (battle == null || player == null || side == null || battle.getBattleType() != BattleType.RAID) {
			return false;
		}
		if (BattleTemplate.ATTACKER_SIDE.equalsIgnoreCase(side.getId())) {
			RaidAttackerEliminationService.markOut(battle, player.getUniqueId());
			Location destination = side.getJail() != null ? side.getJail() : side.getSpawn();
			if (destination != null) {
				player.teleport(destination);
			}
			// The stats have counted the death by now: a crash must not put the raider back in.
			if (battle.isCampaignRaid()) {
				BattlePersistenceService.persistBattle(battle);
			}
			return true;
		}
		if (BattleRaidSetup.getEffectiveDefenderRespawnMode(battle) == DefenderRespawnMode.INFINITE) {
			if (side.getSpawn() != null) {
				player.teleport(side.getSpawn());
			}
			return true;
		}
		return false;
	}
}
