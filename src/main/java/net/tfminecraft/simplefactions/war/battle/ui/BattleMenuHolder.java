package net.tfminecraft.simplefactions.war.battle.ui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Tells which battle or warband menu an inventory is. */
public class BattleMenuHolder implements InventoryHolder {
	public enum Kind {
		BATTLE(true),
		SIDES(true),
		SIDE_EDIT(true),
		POINTS(true),
		CONTEST(true),
		RAID_TARGET(true),
		TEMPLATES(true),
		LIVES(true),
		BATTLE_LIST(false),
		SIDE_SELECTION(false),
		RESPAWN_POINTS(false),
		WARBAND_LIST(false);

		private final boolean editor;

		Kind(boolean editor) {
			this.editor = editor;
		}

		/** Only staff may use it. */
		public boolean isEditor() {
			return editor;
		}
	}

	private final Kind kind;

	public BattleMenuHolder(Kind kind) {
		this.kind = kind;
	}

	public Kind getKind() {
		return kind;
	}

	/** The battle menu this inventory is, or null. */
	public static Kind kindOf(Inventory top) {
		// No snapshot: a block inventory's holder would otherwise copy the whole block state.
		return top != null && top.getHolder(false) instanceof BattleMenuHolder holder ? holder.getKind() : null;
	}

	@Override
	public Inventory getInventory() {
		return null;
	}
}
