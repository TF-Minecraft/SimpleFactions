package net.tfminecraft.simplefactions.diplomacy;

import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.objects.Faction;
import org.bukkit.entity.Player;

/**
 * Diplomacy write authority for a faction.
 * No diplomacy delegation or grant mechanism exists yet, so only the acting
 * faction's current leader may change diplomacy.
 */
public final class DiplomacyAccess {
	private DiplomacyAccess() {}

	public static boolean canManage(Player player, Faction origin) {
		if (player == null || origin == null) {
			return false;
		}
		return Members.is(player, origin.getLeader());
	}
}
