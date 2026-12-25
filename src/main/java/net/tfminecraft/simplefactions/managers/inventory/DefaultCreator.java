package net.tfminecraft.simplefactions.managers.inventory;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import net.tfminecraft.simplefactions.enums.RankType;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.tlibs.TLibs;

public class DefaultCreator {
    private DefaultCreator() {}

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public static ItemStack createNextPageButton() {
		ItemStack item = TLibs.getItemAPI().getCreator().getItemsAdderItem("mcicons:icon_next_orange");
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.next-page"));
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public static ItemStack createPreviousPageButton() {
		ItemStack item = TLibs.getItemAPI()
				.getCreator()
				.getItemsAdderItem("mcicons:icon_back_orange");
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.previous-page"));
		item.setItemMeta(meta);

		return item;
	}
    // Preserve the existing additional-tooltip component selection and legacy item text; hiding the whole tooltip is different.
    @SuppressWarnings({"deprecation"})
    public static ItemStack createRankButton(RankType t) {
		ItemStack i = new ItemStack(Material.BLAZE_POWDER, 1);
        switch (t) {
            case PRESTIGE:
                i.setType(Material.DIAMOND);
                break;
            case WEALTH:
                i.setType(Material.GOLD_NUGGET);
                break;
            case TRADE_POWER:
                i.setType(Material.CHEST);
                break;
            case INCOME:
                i.setType(Material.EMERALD);
                break;
            case MEMBERS:
                i.setType(Material.PLAYER_HEAD);
                break;
            default:
                break;
        }
		ItemMeta meta = i.getItemMeta();
		if (t == RankType.MEMBERS) {
			meta.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
		}
		meta.setDisplayName(MenuText.name("menu.sorting", "rank", MenuText.word(switch (t) {
			case WEALTH -> "menu.rank.wealth";
			case PRESTIGE -> "menu.rank.prestige";
			case MEMBERS -> "menu.rank.members";
			case TRADE_POWER -> "menu.rank.trade-power";
			case INCOME -> "menu.rank.income";
		})));
		List<String> lore = new ArrayList<String>();
		MenuText.click(lore, "menu.click.change");
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}
}
