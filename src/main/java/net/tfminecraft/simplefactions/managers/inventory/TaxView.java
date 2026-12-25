package net.tfminecraft.simplefactions.managers.inventory;

import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.managers.holder.SFInventoryHolder;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.enums.SFGUI;
import net.tfminecraft.simplefactions.government.proposal.TaxTarget;
import net.tfminecraft.simplefactions.keys.Keys;

public class TaxView {
    private static final int PAGE_SIZE = 45;
    private static final int PREVIOUS_SLOT = 45;
    private static final int NEXT_SLOT = 52;
    private InventoryManager inv;
    private GovernmentCreator creator = new GovernmentCreator();

    public TaxView(InventoryManager inv) {
        this.inv = inv;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public void taxView(Player player, Faction f, Inventory i) {
        if(f == null) return;
        if (!net.tfminecraft.simplefactions.espionage.EspionageService.canViewExact(player, f)) {
            boolean show = i == null;
            if (show) i = ReportedMenus.open(player, f.getId(), SFGUI.TAX_VIEW, 18, MenuText.title("menu.tax.title"));
            ReportedMenus.taxes(i, player, f, inv);
            if (show) player.openInventory(i);
            return;
        }
		boolean open = i == null;
		if(open) i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.TAX_VIEW), 18, MenuText.title("menu.tax.title"));
		i.clear();
		int slot = 0;
		for(TaxTarget target : TaxTarget.values()) {
			if(!f.getTaxHandler().canCollectTax(target)) continue;
			i.setItem(slot, creator.createTaxTypeItem(player, f, target, false));
			slot++;
		}
		i.setItem(17, inv.createBackButton(SFGUI.TAX_VIEW));
		if(open) player.openInventory(i);
	}

	public void taxView(Player player, Faction f) {
		taxView(player, f, null);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void specificTaxView(Player player, Faction f, TaxTarget target, Inventory i) {
		boolean open = i == null;
		if(open) i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.TAX_VIEW_SPECIFIC, target.name()), 54, MenuText.title("menu.report.tax-title", "tax", target.getDisplayName()));
		i.clear();
		java.util.List<String> targets = new java.util.ArrayList<>();
		if(target == TaxTarget.GUILD_ID) {
			for(Guild guild : f.getGuildHandler().getGuilds()) {
				if(!guild.isBase()) targets.add(guild.getId());
			}
		} else if(target == TaxTarget.VASSAL_ID) {
			for(Faction subject : RelationManager.getSubjects(f)) targets.add(subject.getId());
		} else if(target == TaxTarget.TARIFF_ID) {
			for(Faction foreign : FactionManager.factions) {
				if(!foreign.getId().equalsIgnoreCase(f.getId()) && !RelationManager.sameRealm(foreign, f)) {
					targets.add(foreign.getId());
				}
			}
		}
		SFInventoryHolder holder = (SFInventoryHolder) i.getHolder(false);
		int lastPage = Math.max(0, (targets.size() - 1) / PAGE_SIZE);
		holder.setPage(Math.min(holder.getPage(), lastPage));
		int start = holder.getPage() * PAGE_SIZE;
		int end = Math.min(start + PAGE_SIZE, targets.size());
		for(int index = start; index < end; index++) {
			i.setItem(index - start, creator.createSpecificTaxItem(player, f, targets.get(index), target));
		}
		if(holder.getPage() > 0) i.setItem(PREVIOUS_SLOT, DefaultCreator.createPreviousPageButton());
		if(holder.getPage() < lastPage) i.setItem(NEXT_SLOT, DefaultCreator.createNextPageButton());
		i.setItem(53, inv.createBackButton(SFGUI.TAX_VIEW_SPECIFIC));
		if(open) player.openInventory(i);
	}

    public void click(InventoryClickEvent e, Inventory inventory, Player p) {
		e.setCancelled(true);
        SFInventoryHolder holder = (SFInventoryHolder) inventory.getHolder(false);
        Faction f = FactionManager.getByString(holder.getId());
        if(f == null) {
            p.closeInventory();
            return;
        }
        if(holder.getType() == SFGUI.TAX_VIEW_SPECIFIC
                && (e.getSlot() == PREVIOUS_SLOT || e.getSlot() == NEXT_SLOT)) {
            holder.setPage(holder.getPage() + (e.getSlot() == NEXT_SLOT ? 1 : -1));
            specificTaxView(p, f, TaxTarget.valueOf(holder.getSecondaryId()), inventory);
            return;
        }
		if(holder.getType() == SFGUI.TAX_VIEW) {
			ItemStack item = e.getCurrentItem();
			if(item == null || item.getItemMeta() == null) return;
			ItemMeta meta = item.getItemMeta();
			String id = meta.getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
			if(id == null) return;
			try {
				TaxTarget target = TaxTarget.valueOf(id);
				if(target == TaxTarget.GUILD_ID) {
					specificTaxView(p, f, TaxTarget.GUILD_ID, null);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					return;
				} else if(target == TaxTarget.VASSAL_ID) {
					specificTaxView(p, f, TaxTarget.VASSAL_ID, null);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					return;
				} else if(target == TaxTarget.TARIFF_ID) {
					specificTaxView(p, f, TaxTarget.TARIFF_ID, null);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					return;
				}
			} catch (Exception ex) {
				// Non-specific tax type, do nothing
			}
		}
	}
}
