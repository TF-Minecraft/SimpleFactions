package net.tfminecraft.simplefactions.managers.inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.loaders.TierLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.TitleManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.tiers.CountyLand;
import net.tfminecraft.simplefactions.tiers.Tier;
import net.tfminecraft.simplefactions.tiers.Title;
import net.tfminecraft.simplefactions.tiers.TitleLand;
import net.tfminecraft.simplefactions.enums.FactionModifiers;
import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.enums.APIType;
import net.tfminecraft.tlibs.objects.api.ItemAPI;

public class TierTitleCreator {

	public ItemStack getPageItem(String s, int page) {
		ItemAPI api = TLibs.getItemAPI();
		ItemStack i = api.getCreator().getItemsAdderItem(s);
		ItemMeta m = i.getItemMeta();
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "page");
		m.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, page);
		i.setItemMeta(m);
		return i;
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createNoTitleItem() {
		ItemStack i = new ItemStack(Material.RED_CONCRETE);
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.title.none-to-grant"));
		i.setItemMeta(m);
		return i;
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createTierViewItem(Faction f, Tier t, int amount) {
		ItemStack i = new ItemStack(Material.SHIELD, 1);
		if(IconGetter.hasIcon(t.getId())) {
			i = IconGetter.getIcon(t.getId());
		}
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(t.getName());
		List<String> lore = new ArrayList<>();	
		MenuText.add(lore, "menu.title.count", "titles", amount);
		m.setLore(lore);
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
		m.getPersistentDataContainer().set(key, PersistentDataType.STRING, t.getId());
		i.setItemMeta(m);
		return i;
	}
	
	public List<ItemStack> getSortedTitleItems(Player p, Faction f, List<Title> allTitles) {
		List<Integer> provinces = TitleManager.getProvinces(f);
		List<Title> titles = TitleManager.getTitles(f);
	    return allTitles.stream()
	        .sorted((t1, t2) -> {
	            double p1 = progressRatio(t1, f, provinces, titles);
	            double p2 = progressRatio(t2, f, provinces, titles);
	            return Double.compare(p2, p1); // Descending order
	        })
	        .map(t -> createTitleItem(p, f, t, provinces, titles))
	        .collect(Collectors.toList());
	}

	private double progressRatio(Title t, Faction f, List<Integer> provinces, List<Title> titles) {
		Faction owner = FactionManager.getTitleOwner(t);
		if(owner != null && owner != f) return -1;
	    int needed = t.getNeededAmount();
	    if (needed == 0) return 0;
	    int current = t.getCurrentAmount(f, provinces, titles);
	    return (double) current / needed;
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createGrantTitleItem(Player p, Faction f, Title t) {
	    ItemStack i = new ItemStack(Material.GREEN_CONCRETE, 1);

	    ItemMeta m = i.getItemMeta();
	    m.setDisplayName(MenuText.name("menu.title.name", "title", MenuText.coloured(t.getName())));

	    List<String> lore = new ArrayList<>();

	    MenuText.click(lore, "menu.click.grant-title", "faction", f.getName());
	    m.setLore(lore);

	    NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
	    m.getPersistentDataContainer().set(key, PersistentDataType.STRING, t.getId());
	    key = new NamespacedKey(SimpleFactions.plugin, "type");
	    m.getPersistentDataContainer().set(key, PersistentDataType.STRING, "grant");
	    i.setItemMeta(m);

	    return i;
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons. This path mutates the existing ItemStack; replacing it would change aliases held by callers.
	@SuppressWarnings("deprecation")
	public ItemStack createTitleItem(Player p, Faction f, Title t, List<Integer> provinces, List<Title> titles) {
	    ItemStack i = new ItemStack(Material.RED_CONCRETE, 1);
	    if (f.hasTitle(t)) i.setType(Material.GREEN_CONCRETE);
	    else if (FactionManager.getTitleOwner(t) != null) i.setType(Material.GRAY_CONCRETE);
	    else if (t.canBeCreatedBy(f, provinces, titles, f.getGovernment().deJureScore())) i.setType(Material.YELLOW_CONCRETE);

	    ItemMeta m = i.getItemMeta();
	    m.setDisplayName(MenuText.name("menu.title.name", "title", MenuText.coloured(t.getName())));

	    List<String> lore = new ArrayList<>();

	    if (i.getType().equals(Material.GREEN_CONCRETE)) {
	        MenuText.add(lore, "menu.current");
	    } else if (i.getType().equals(Material.YELLOW_CONCRETE)) {
	        MenuText.click(lore, "menu.click.claim");
	    } else {
	        MenuText.add(lore, "menu.unavailable");
	    }
	    if(t.getTier().getPrestige() > 0) {
	    	lore.add(""); // Spacer
	    	MenuText.add(lore, "menu.title.prestige", "prestige", t.getTier().getPrestige());
	    }

	    // Add dynamic progress info
	    if(t.isComposite()) {
	        lore.add(""); // Spacer
	        t.getGUIString(f, provinces, titles, f.getGovernment().deJureScore(), lore);
	    } else if(progressRatio(t, f, provinces, titles) > -1){
	        lore.add(""); // Spacer
	        t.getGUIString(f, provinces, titles, f.getGovernment().deJureScore(), lore);
		}
		if(FactionManager.getTitleOwner(t) != null) {
	    	lore.add(""); // Spacer
	        MenuText.add(lore, "menu.title.owner", "faction", Texts.name(FactionManager.getTitleOwner(t).getName()));
	    }

	    m.setLore(lore);

	    NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
	    m.getPersistentDataContainer().set(key, PersistentDataType.STRING, t.getId());
	    key = new NamespacedKey(SimpleFactions.plugin, "type");
	    m.getPersistentDataContainer().set(key, PersistentDataType.STRING, "claim");
	    i.setItemMeta(m);

	    return i;
	}
	
	public int getNewTitleCost(Faction f, Tier t) {
		if(t == null) return 0;
		int amount = 0;
		if(t.canForm()) {
			amount = t.getFormCost();
		}
		/* //Remove the comment out part if you want DE JURE scaling cost
		double deJure = f.getGovernment().deJureScore();
		deJure = deJure/100.0;
		amount = (int) Math.round(amount*deJure);
		if(amount < 1) amount = 1;
		*/
		return amount;
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createNewTitleItem(Faction f, Tier t) {
		ItemStack i = new ItemStack(Material.WRITABLE_BOOK, 1);
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.title.create", "tier", MenuText.coloured(t.getName())));
		List<String> lore = new ArrayList<String>();
		Tier lower = TierLoader.getByLevel(t.getTier()-1);
		if (!t.canForm() || (!t.getId().equalsIgnoreCase("county") && lower == null)) {
			MenuText.add(lore, "menu.unavailable");
		} else {
			int cost = getNewTitleCost(f, TierLoader.getByLevel(t.getTier()));
			int current = 0;
			if(t.getId().equalsIgnoreCase("county")) {
				current = CountyLand.largestCounty(f);
				int percent = (int) Math.round((current * 1.0) / (cost * 1.0) * 100);
				MenuText.add(lore, "menu.title.county-needs", "needed", cost, "tier", MenuText.coloured(t.getName()));
				MenuText.add(lore, "menu.title.largest-area", "count", current, "percent", percent);
				MenuText.add(lore, "menu.title.stand-in", "tier", MenuText.coloured(t.getName()));
			} else {
				current = TitleLand.largestPiece(f, lower);
				int percent = (int) Math.round((current * 1.0) / (cost * 1.0) * 100);
				MenuText.add(lore, "menu.title.title-needs", "needed", cost, "lower", MenuText.coloured(lower.getName()), "tier", MenuText.coloured(t.getName()));
				MenuText.add(lore, "menu.title.largest-group", "count", current, "percent", percent);
				MenuText.add(lore, "menu.title.stand-in", "tier", MenuText.coloured(t.getName()));
			}
			lore.add("");
			if(current >= cost) {
				MenuText.click(lore, "menu.click.create");
			} else {
				MenuText.add(lore, "menu.unavailable");
			}
		}
		m.setLore(lore);
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "tier");
		m.getPersistentDataContainer().set(key, PersistentDataType.STRING, t.getId());
		i.setItemMeta(m);
		return i;
	}

	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons. This path mutates the existing ItemStack; replacing it would change aliases held by callers.
	@SuppressWarnings("deprecation")
	public ItemStack createTierItem(Faction f, Tier t, int index) {
		ItemStack i = new ItemStack(Material.RED_CONCRETE, 1);
		if(t.getTier() == f.getTier().getTier()) {
			if(index == f.getTier().getIndex()) {
				i.setType(Material.GREEN_CONCRETE);
			} else {
				i.setType(Material.YELLOW_CONCRETE);
			}
		}
		ItemMeta m = i.getItemMeta();
		if(index == -1) {
			m.setDisplayName(t.getName());
		} else {
			m.setDisplayName(MenuText.name("menu.tier.alias", "alias", MenuText.coloured(t.getAliases().get(index)), "tier", MenuText.coloured(t.getName())));
		}
		List<String> lore = new ArrayList<>();	
		if(i.getType().equals(Material.GREEN_CONCRETE)) {
			MenuText.add(lore, "menu.current");
		} else if(i.getType().equals(Material.YELLOW_CONCRETE)) {
			MenuText.click(lore, "menu.click.change");
		} else {
			MenuText.add(lore, "menu.unavailable");
		}
		
		m.setLore(lore);
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "index");
		m.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, index);
		m.getPersistentDataContainer().set(new NamespacedKey(SimpleFactions.plugin, "tier"),
				PersistentDataType.STRING, t.getId());
		i.setItemMeta(m);
		return i;
	}
}
