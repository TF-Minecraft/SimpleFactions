package net.tfminecraft.simplefactions.managers.inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.utils.EconomicImpact;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.utils.LoreWriter;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.enums.Scope;
import net.tfminecraft.simplefactions.government.Government;
import net.tfminecraft.simplefactions.government.stability.StabilityMath;
import net.tfminecraft.simplefactions.government.stability.StabilityTuning;
import net.tfminecraft.simplefactions.government.proposal.Proposal;
import net.tfminecraft.simplefactions.keys.Keys;
import net.tfminecraft.simplefactions.laws.CanHaveLaw;
import net.tfminecraft.simplefactions.laws.Law;
import net.tfminecraft.simplefactions.laws.LawEffect;
import net.tfminecraft.simplefactions.laws.LawGroup;

public class LawCreator {

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createLawGroupItem(Player p, Faction f, LawGroup group) {
        Law current = group.getCurrent();
		ItemStack i = current.getIcon();
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(group.getName());

		List<String> lore = new ArrayList<>();

		// ---- Group description (top) ----
		if (group.hasDescription()) {
			lore.addAll(group.getDescription());
			lore.add("");
		}

		// ---- Current law highlight ----
		MenuText.add(lore, "menu.law.current-policy", "law", MenuText.coloured(current.getName()));
		String expectation = statePowerExpectation(current);
		if (expectation != null) {
			MenuText.add(lore, "menu.law.current-expectation", "percent", expectation);
		}
		lore.add("");

		// ---- Effects header ----
		if (current.hasEffects()) {
			for (Map.Entry<Scope, LawEffect> entry : current.getScopedEffects().entrySet()) {

				Scope scope = entry.getKey();
				LawEffect effect = entry.getValue();
				LoreWriter.writeEffect(scope, effect, lore);
			}
			lore.add("");
		}
		// ---- Law description ----
		if (current.hasDescription()) {
			lore.addAll(current.getDescription());
		}

		meta.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, group.getId());
		meta.setLore(lore);
		i.setItemMeta(meta);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createLawItem(Player p, Faction f, LawGroup group, Law law, boolean forProposal) {
		ItemStack i = law.getIcon();
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(law.getName());

		boolean isCurrent = group.getCurrent().equals(law);

		List<String> lore = new ArrayList<>();

		// ---- Law description (top) ----
		if (law.hasDescription()) {
			lore.addAll(law.getDescription());
			lore.add("");
		}
		String expectation = statePowerExpectation(law);
		if (expectation != null) {
			MenuText.add(lore, "menu.law.expectation", "percent", expectation);
			lore.add("");
		}
		if(!isCurrent) {
			double cost = law.getCost()*law.getCompatibility(group.getCurrent().getId());
			double upkeep = law.getUpkeep();
			if(forProposal) {
				MenuText.add(lore, "menu.admin-power-cost", "cost", Formatter.formatDouble(cost));
				if(upkeep > 0) {
					MenuText.add(lore, "menu.favour.upkeep", "upkeep", Formatter.formatDouble(upkeep));
				} else {
					MenuText.add(lore, "menu.law.no-upkeep");
				}
				lore.add("");
			}
		}

		Reply unavailable = CanHaveLaw.blockReason(f, law);
		if (unavailable != null) {
			MenuText.add(lore, unavailable);
			lore.add("");
		}

		// ---- Effects ----
		boolean affectsEconomy = law.affectsEconomy();

		if (law.hasEffects()) {
			for (Map.Entry<Scope, LawEffect> entry : law.getScopedEffects().entrySet()) {

				Scope scope = entry.getKey();
				LawEffect effect = entry.getValue();

				if (effect.affectsEconomy()) {
					affectsEconomy = true;
				}

				LoreWriter.writeEffect(scope, effect, lore, true);

				lore.add("");
			}
		}

		// ---- Economic preview ----
		if (!isCurrent && affectsEconomy) {
			EconomicImpact.applyEconomicChange(lore, p, f, group, law, false, meta, false);
		}
		Government gov = f.getGovernment();
		Proposal proposal = new Proposal("console", gov);
		proposal.setLawProposal(law);
		if(!gov.canBeProposed(proposal) && gov.canPropose(p)) {
			MenuText.add(lore, "menu.law.group-taken");
		}

		meta.setLore(lore);
		meta.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, law.getId());
		meta.getPersistentDataContainer().set(Keys.SECONDARY_STRING_KEY, PersistentDataType.STRING, law.getGroup());
		i.setItemMeta(meta);
		return i;
	}

	private static String statePowerExpectation(Law law) {
		if (law == null || !"government".equalsIgnoreCase(law.getGroup())) {
			return null;
		}
		double ratio = StabilityMath.governmentExpectation(law.getId(), StabilityTuning.get());
		return String.valueOf(Math.round(ratio * 100));
	}
}
