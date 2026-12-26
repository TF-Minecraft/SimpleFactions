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
		return canManage(Members.key(player), origin);
	}

	public static boolean canManage(String memberKey, Faction origin) {
		return memberKey != null && origin != null && memberKey.equals(origin.getLeader());
	}
}
