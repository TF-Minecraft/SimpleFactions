package net.tfminecraft.simplefactions.testsupport;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.bukkit.inventory.ItemStack;

/** A name with its own colour and with something that looks like a style tag, for checks that a menu shows it as it is. */
public final class PaintedName {
	public static final String NAME = "§x§a§1§b§2§c§3Iron<red>Hold";

	private PaintedName() {}

	public static void in(String text) {
		assertTrue(text != null && text.toLowerCase().contains(NAME.toLowerCase()), text);
	}

	public static void inName(ItemStack item) {
		in(item.getItemMeta().getDisplayName());
	}

	public static void inLore(ItemStack item) {
		List<String> lore = item.getItemMeta().getLore();
		in(lore == null ? null : String.join("\n", lore));
	}
}
