package net.tfminecraft.simplefactions.war.battle.engine.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import org.bukkit.Location;

import net.tfminecraft.simplefactions.map.ProvinceGrid;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;
import net.tfminecraft.simplefactions.war.battle.template.ContestArea;

public final class BattlePlacementValidator {
	private BattlePlacementValidator() {
	}

	public static boolean applies(Battle battle) {
		if (battle == null) {
			return false;
		}
		BattleType type = battle.getBattleType();
		return type == BattleType.FIELD || type == BattleType.SIEGE;
	}

	public static Set<Integer> resolveAllowedProvinces(Battle battle) {
		return Collections.emptySet();
	}

	static Set<Integer> resolveAllowedProvinces(Battle battle, SimpleFactions plugin) {
		return Collections.emptySet();
	}

	public static boolean canResolveBounds(Battle battle) {
		return false;
	}

	public static int provinceAt(Location location) {
		if (location == null || location.getWorld() == null
				|| !location.getWorld().getName().equals(net.tfminecraft.simplefactions.Cache.worldName)) {
			return -1;
		}
		SimpleFactions plugin = SimpleFactions.getInstance();
		if (plugin == null) {
			return -1;
		}
		ProvinceGrid grid = plugin.getProvinceGrid();
		if (grid == null) {
			return -1;
		}
		return grid.getAt(location.getBlockX(), location.getBlockZ());
	}

	public static boolean isLocationAllowed(Battle battle, Location location) {
		return true;
	}

	public static void validatePlacementOrThrow(Battle battle, Location location, String label) {
		// Province bounds removed in step 64.08; staff may place anywhere.
	}

	/** What is missing before the battle can start. */
	public static List<Reply> validate(Battle battle) {
		if (!applies(battle)) {
			return Collections.emptyList();
		}
		List<Reply> errors = new ArrayList<>();
		if (battle.getWarId() != null) {
			for (BattleSide side : battle.getSides()) {
				if (side == null) {
					continue;
				}
				Object label = sideLabel(side);
				if (side.getSpawn() == null) {
					errors.add(Reply.of("battle.start.no-spawn", "side", label));
				}
				if (side.getJail() == null) {
					errors.add(Reply.of("battle.start.no-jail", "side", label));
				}
			}
		}
		if (battle.getBattleType() == BattleType.SIEGE) {
			ContestArea area = battle.getContestArea();
			if (area == null || !area.isConfigured()) {
				errors.add(Reply.of("battle.start.no-contest-area"));
			}
		}
		return errors;
	}

	private static Object sideLabel(BattleSide side) {
		String id = side.getId();
		if (id == null || id.isBlank()) {
			return Reply.of("battle.start.side");
		}
		return id.substring(0, 1).toUpperCase() + id.substring(1);
	}

	public static Reply validateForStart(Battle battle) {
		List<Reply> errors = validate(battle);
		if (errors.isEmpty()) {
			return null;
		}
		return errors.get(0);
	}
}
