package net.tfminecraft.simplefactions.managers.inventory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.diplomacy.Attitude;
import net.tfminecraft.simplefactions.diplomacy.Relation;
import net.tfminecraft.simplefactions.diplomacy.RelationType;
import net.tfminecraft.simplefactions.diplomacy.Threshold;
import net.tfminecraft.simplefactions.guild.network.InstallationTradeCopy;
import net.tfminecraft.simplefactions.loaders.RelationLoader;
import net.tfminecraft.simplefactions.laws.CanHaveLaw;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.FactionModifier;
import net.tfminecraft.simplefactions.utils.EconomicImpact;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.utils.OpinionColourMapper;
import net.tfminecraft.simplefactions.war.resolution.WarReparationsObligation;
import net.tfminecraft.simplefactions.war.resolution.WarReparationsService;
import net.tfminecraft.simplefactions.war.truce.TruceService;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;

public class RelationCreator {
	public void addThreshold(List<String> lore, Threshold h) {
		lore.add(" ");
		MenuText.add(lore, h.isMutual() ? "menu.diplomacy.threshold-mutual" : "menu.diplomacy.threshold",
				"compare", h.getFormattedShort(), "opinion", signedOpinion(h.getOpinion()));
	}

	/** A number in the colour of an opinion that high. */
	private static Component opinion(int opinion) {
		return MenuText.coloured(OpinionColourMapper.getOpinionColor(opinion) + opinion);
	}

	private static Component signedOpinion(int opinion) {
		return MenuText.coloured(OpinionColourMapper.getOpinionColor(opinion) + (opinion > 0 ? "+" : "") + opinion);
	}

	private static Component named(RelationType type) {
		return MenuText.coloured(type.getName());
	}

	private static void addCosts(List<String> lore, double ours, double theirs) {
		if(ours > 0) MenuText.add(lore, theirs > 0 ? "menu.diplomacy.cost-us" : "menu.diplomacy.cost", "cost", Formatter.formatDouble(ours));
		if(theirs > 0) MenuText.add(lore, "menu.diplomacy.cost-them", "cost", Formatter.formatDouble(theirs));
	}

	private static void addMutual(List<String> lore) {
		lore.add(" ");
		MenuText.add(lore, "menu.diplomacy.mutual");
	}

	private static void addLacking(List<String> lore, boolean we, boolean they) {
		if(we) MenuText.add(lore, "menu.diplomacy.we-lack");
		if(they) MenuText.add(lore, "menu.diplomacy.they-lack");
		addUnavailable(lore);
	}

	private static void addUnavailable(List<String> lore) {
		lore.add(" ");
		MenuText.add(lore, "menu.unavailable");
	}

	private static void addEffect(List<String> lore, FactionModifier mod, Faction owner) {
		MenuText.add(lore, "menu.effect.entry", "effect", MenuText.coloured(mod.getString(owner)));
	}

	/** The treaty, with the time left once notice was given. */
	private static void addTreaty(List<String> lore, Faction a, Faction b) {
		String ends = RelationManager.treatyNoticeRemaining(a, b);
		RelationType treaty = a.getDiplomacyHandler().getTreatyRelation(b.getId());
		if(ends == null) MenuText.add(lore, "menu.diplomacy.treaty", "relation", named(treaty));
		else MenuText.add(lore, "menu.diplomacy.treaty-ending", "relation", named(treaty), "time", ends);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createWarButton(Faction target, Faction origin) {
		RelationType r = RelationLoader.getType("war");
		if(r == null) return new ItemStack(Material.AIR, 1);
		ItemStack i = IconGetter.getIcon("war");
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.diplomacy.declare-war"));
		List<String> lore = new ArrayList<>();
		if(r.hasThreshold()) {
			addThreshold(lore, r.getThreshold());
			lore.add("");
			if (Cache.warRequireDeclareCode) {
				MenuText.add(lore, "menu.diplomacy.declare-ticket");
			} else {
				MenuText.add(lore, "menu.diplomacy.declare-goal");
			}
		}
		Duration truce = TruceService.remaining(origin, target);
		if (!truce.isZero()) {
			lore.add("");
			MenuText.add(lore, "menu.diplomacy.truce", "time", TruceService.formatRemaining(truce));
		}
		lore.add(" ");
		m.setLore(lore);
		i.setItemMeta(m);
		return i;
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createRelationItem(Faction target, Faction origin) {
		ItemStack i = target.getBanner();
		i = i == null || i.isEmpty() ? new ItemStack(Material.WHITE_BANNER) : i.clone();
		Relation r = origin.getRelation(target.getId());
		Relation ofR = target.getRelation(origin.getId());
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.faction.name", "faction", Texts.name(target.getName())));
		List<String> lore = new ArrayList<String>();
		if(r.getType().isVisible()) lore.add(r.getType().getFull());
		lore.add(" ");
		if(r.getType().equals(ofR.getType())) {
			MenuText.add(lore, "menu.faction.relation-mutual", "relation", named(r.getType()));
		} else {
			MenuText.add(lore, "menu.faction.relation-outgoing", "relation", named(r.getType()));
			MenuText.add(lore, "menu.faction.relation-incoming", "relation", named(ofR.getType()));
		}
		if(target.getDiplomacyHandler().hasTradeRelation(origin.getId())) {
			MenuText.add(lore, "menu.diplomacy.trade", "relation", named(target.getDiplomacyHandler().getTradeRelation(origin.getId())));
		} else {
			MenuText.add(lore, "menu.diplomacy.trade-none");
		}
		if(target.getDiplomacyHandler().hasTreatyRelation(origin.getId())) {
			addTreaty(lore, target, origin);
		} else {
			MenuText.add(lore, "menu.diplomacy.treaty-none");
		}
		lore.add(" ");
		MenuText.add(lore, "menu.faction.our-opinion", "opinion", opinion(r.getOpinion()));
		MenuText.add(lore, "menu.diplomacy.our-attitude", "attitude", MenuText.coloured(r.getAttitude().getName()));
		lore.add(" ");
		MenuText.add(lore, "menu.faction.their-opinion", "opinion", opinion(ofR.getOpinion()));
		MenuText.add(lore, "menu.diplomacy.their-attitude", "attitude", MenuText.coloured(ofR.getAttitude().getName()));
		lore.add(" ");
		m.setLore(lore);
		i.setItemMeta(m);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createDiplomacyListFactionItem(Faction viewed, Faction other, boolean clickable) {
		ItemStack i = other.getBanner();
		if (i == null || i.getType() == Material.AIR) {
			i = new ItemStack(Material.WHITE_BANNER, 1);
		} else {
			i = i.clone();
		}
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.faction.name", "faction", Texts.name(other.getName())));
		List<String> lore = new ArrayList<>();
		Relation r = viewed.getRelation(other.getId());
		if (r != null && r.getType() != null) {
			MenuText.add(lore, "menu.diplomacy.relation", "relation", named(r.getType()));
		}
		if (viewed.getDiplomacyHandler().hasTradeRelation(other.getId())) {
			MenuText.add(lore, "menu.diplomacy.trade", "relation", named(viewed.getDiplomacyHandler().getTradeRelation(other.getId())));
		}
		if (viewed.getDiplomacyHandler().hasTreatyRelation(other.getId())) {
			addTreaty(lore, viewed, other);
		}
		if (clickable) {
			lore.add(" ");
			MenuText.click(lore, "menu.click.open-diplomacy");
		}
		m.setLore(lore);
		NamespacedKey id = new NamespacedKey(SimpleFactions.plugin, "id");
		m.getPersistentDataContainer().set(id, PersistentDataType.STRING, other.getId());
		i.setItemMeta(m);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createDiplomacySeparatorItem() {
		ItemStack i = new ItemStack(Material.GRAY_STAINED_GLASS_PANE, 1);
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(" ");
		m.setLore(new ArrayList<>());
		i.setItemMeta(m);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createNoOfficialRelationsItem() {
		ItemStack i = new ItemStack(Material.MAP, 1);
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.diplomacy.no-relations"));
		m.setLore(new ArrayList<>());
		i.setItemMeta(m);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createWarReparationsItem(Faction origin, Faction target) {
		ItemStack i = new ItemStack(Material.GOLD_INGOT, 1);
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.reparations.name"));
		List<String> lore = new ArrayList<>();
		WarReparationsObligation paying = WarReparationsService.findObligation(origin, target);
		WarReparationsObligation receiving = WarReparationsService.findObligation(target, origin);
		if (paying == null && receiving == null) {
			MenuText.add(lore, "menu.reparations.nothing");
		} else {
			if (paying != null) {
				MenuText.add(lore, "menu.reparations.paying", "faction", Texts.name(target.getName()));
				MenuText.add(lore, "menu.reparations.paying-share", "percent", Formatter.formatDouble(paying.getIncomePercent()));
				int days = paying.getDaysRemaining();
				MenuText.add(lore, days == 1 ? "menu.reparations.one-day" : "menu.reparations.days", "days", days);
			}
			if (receiving != null) {
				if (paying != null) {
					lore.add(" ");
				}
				MenuText.add(lore, "menu.reparations.receiving", "faction", Texts.name(target.getName()));
				MenuText.add(lore, "menu.reparations.receiving-share", "percent", Formatter.formatDouble(receiving.getIncomePercent()));
				int days = receiving.getDaysRemaining();
				MenuText.add(lore, days == 1 ? "menu.reparations.one-day" : "menu.reparations.days", "days", days);
			}
		}
		lore.add(" ");
		MenuText.add(lore, "menu.reparations.note");
		m.setLore(lore);
		i.setItemMeta(m);
		return i;
	}
	
	public ItemStack createAttitudeItem(Attitude a) {
		return createAttitudeItem(a, null, null, false);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createAttitudeItem(Attitude a, Faction origin, Faction target, boolean picker) {
		ItemStack i = new ItemStack(Material.EMERALD, 1);
		if(IconGetter.hasIcon(a.getId())) {
			i = IconGetter.getIcon(a.getId());
		}
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.diplomacy.attitude-name", "attitude", MenuText.coloured(a.getName())));
		List<String> lore = new ArrayList<String>();
		lore.add(" ");
		MenuText.add(lore, "menu.diplomacy.opinion-target", "opinion", signedOpinion(a.getTarget()));
		if (origin != null && target != null) {
			double cost = RelationManager.getDiplomaticCost(origin, target, a);
			addCosts(lore, cost, 0);
			if (a.hasRecieveModifiers()) {
				lore.add(" ");
				MenuText.add(lore, "menu.diplomacy.we-receive");
				for (FactionModifier template : a.getRecieveModifiers()) {
					addEffect(lore, new FactionModifier(target, template), origin);
				}
			}
		}
		lore.add(" ");
		if (picker && origin != null && target != null) {
			Attitude current = origin.getRelation(target.getId()).getAttitude();
			boolean same = current != null && current.getId().equalsIgnoreCase(a.getId());
			double oldCost = RelationManager.getDiplomaticCost(origin, target, current);
			double newCost = RelationManager.getDiplomaticCost(origin, target, a);
			if (!same && RelationManager.lacksCapacityForChange(origin.getDiplomacyHandler().getAvailableCapacity(), newCost, oldCost)) {
				MenuText.add(lore, "menu.diplomacy.attitude-lack");
				addUnavailable(lore);
			} else if (same) {
				MenuText.add(lore, "menu.current");
				m.addItemFlags(ItemFlag.HIDE_ENCHANTS);
				m.addEnchant(Enchantment.UNBREAKING, 1, true);
			} else {
				MenuText.click(lore, "menu.click.change");
			}
		} else {
			MenuText.click(lore, "menu.click.change");
		}
		m.setLore(lore);
		m.getPersistentDataContainer().set(new NamespacedKey(SimpleFactions.plugin, "id"), PersistentDataType.STRING, a.getId());
		i.setItemMeta(m);
		return i;
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createRelationTypeItem(RelationType t, Faction target, Faction origin, boolean full) {
		ItemStack i = new ItemStack(Material.PAPER, 1);
		if(IconGetter.hasIcon(t.getId())) {
			i = IconGetter.getIcon(t.getId());
		}
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.diplomacy.relation-name", "relation", named(t)));
		List<String> lore = new ArrayList<String>();
		if(t.hasLimit()) {
			MenuText.add(lore, "menu.diplomacy.count", "count", RelationManager.getRelationCount(origin, t), "max", t.getLimit());
		}
		double ourCost = RelationManager.getDiplomaticCost(origin, target, t);
		double theirCost = t.isMutual() ? RelationManager.getDiplomaticCost(target, origin, t.getLink()) : 0;
		addCosts(lore, ourCost, theirCost);
		if(t.isVisible()) {
			lore.add(" ");
			MenuText.add(lore, "menu.diplomacy.opinion-target", "opinion", signedOpinion(t.getTarget()));
		}	
		if(full) {
			NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
			m.getPersistentDataContainer().set(key, PersistentDataType.STRING, t.getId());
			if(t.isMutual()) {
				addMutual(lore);
			}
			if(t.isVassalage()) {
				lore.add(" ");
				MenuText.add(lore, "menu.diplomacy.vassalage", "relation", named(t), "other", named(t.getLink()));
			}
			if(t.hasThreshold()) {
				addThreshold(lore, t.getThreshold());
			}
		}
		if(t.hasRecieveModifiers()) {
			lore.add(" ");
			MenuText.add(lore, "menu.diplomacy.we-receive");
			for(FactionModifier mod : t.getRecieveModifiers()) {
				addEffect(lore, new FactionModifier(target, mod), origin);
			}
		}
		if(t.hasGiveModifiers()) {
			lore.add(" ");
			MenuText.add(lore, "menu.diplomacy.they-receive");
			for(FactionModifier mod : t.getGiveModifiers()) {
				addEffect(lore, new FactionModifier(origin, mod), target);
			}
		}
		lore.add(" ");
		if(full) {
			RelationType current = origin.getRelation(target.getId()).getType();
			Reply wartime = RelationManager.wartimeBlock(t, target, origin);
			if(current.hasLock()) {
				MenuText.add(lore, "menu.diplomacy.bound-relation", "relation", named(current));
				addUnavailable(lore);
			} else if(wartime != null) {
				lore.add(wartime.legacy());
				addUnavailable(lore);
			} else if(RelationManager.actorLacksCapacity(origin, target, t, current) || RelationManager.partnerLacksRelationCapacity(origin, target, t)) {
				addLacking(lore, RelationManager.actorLacksCapacity(origin, target, t, current),
						RelationManager.partnerLacksRelationCapacity(origin, target, t));
			} else {
				RelationType linked = t.getLink() != null ? t.getLink() : RelationLoader.getDefaultType();
				current = target.getRelation(origin.getId()).getType();
				if(RelationManager.reverseChange(target, origin, t)) {
					MenuText.add(lore, "menu.diplomacy.notice");
					MenuText.add(lore, "menu.diplomacy.notice-relation", "relation", named(target.getRelation(origin.getId()).getType()),
							"other", named(origin.getRelation(target.getId()).getType()));
					RelationType link = RelationLoader.getDefaultType();
					if(t.isMutual() || t.hasLink()) {
						link = linked;
					}
					MenuText.add(lore, link.isDefault() ? "menu.diplomacy.notice-reset" : "menu.diplomacy.notice-set", "relation", named(link));
					lore.add(" ");
				}
				if(origin.getRelation(target.getId()).getType().equals(t)) {
					MenuText.add(lore, "menu.current");
					m.addItemFlags(ItemFlag.HIDE_ENCHANTS);
					m.addEnchant(Enchantment.UNBREAKING, 1, true);
				} else if(t.isMutual()) {
					MenuText.click(lore, "menu.click.request");
				} else {
					MenuText.click(lore, "menu.click.change");
				}
			}
		} else {
			MenuText.add(lore, "menu.more-information");
		}
		m.setLore(lore);
		i.setItemMeta(m);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createNoTradeAgreementItem() {
		ItemStack i = new ItemStack(Material.PAPER, 1);
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.diplomacy.no-trade"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.diplomacy.no-trade-lore");
		lore.add("");
		MenuText.click(lore, "menu.click.view-options");
		m.setLore(lore);
		i.setItemMeta(m);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createTradeAgreementTypeItem(Player p, RelationType t, Faction target, Faction origin, boolean full) {
		ItemStack i = new ItemStack(Material.PAPER, 1);
		if(IconGetter.hasIcon(t.getId())) {
			i = IconGetter.getIcon(t.getId());
		}
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(StringFormatter.formatHex(t.getName()));
		List<String> lore = new ArrayList<String>();
		double ourCost = RelationManager.getDiplomaticCost(origin, target, t);
		double theirCost = t.isMutual() ? RelationManager.getDiplomaticCost(target, origin, t.getLink()) : 0;
		addCosts(lore, ourCost, theirCost);
		if(t.isVisible()) {
			lore.add(" ");
			MenuText.add(lore, "menu.diplomacy.opinion-target", "opinion", signedOpinion(t.getTarget()));
		}	
		if(full) {
			NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
			m.getPersistentDataContainer().set(key, PersistentDataType.STRING, t.getId());
			if(t.isMutual()) {
				addMutual(lore);
			}
			if(t.hasThreshold()) {
				addThreshold(lore, t.getThreshold());
			}
		}
		if(t.hasTradeEffectsUs()) {
			lore.add(" ");
			MenuText.add(lore, "menu.diplomacy.our-guilds");
			for(FactionModifier mod : t.getTradeEffectsUs()) {
				addEffect(lore, mod, null);
			}
		}
		if(t.hasTradeEffectsThem()) {
			lore.add(" ");
			MenuText.add(lore, "menu.diplomacy.their-guilds");
			for(FactionModifier mod : t.getTradeEffectsThem()) {
				addEffect(lore, mod, null);
			}
		}
		String installations = InstallationTradeCopy.agreementLine(t);
		if(installations != null) {
			lore.add(installations);
		}
		lore.add(" ");
		if(full) {
			RelationType current = origin.getDiplomacyHandler().getTradeRelation(target.getId());
			RelationType theirCurrent = target.getDiplomacyHandler().getTradeRelation(origin.getId());
			boolean weLack = RelationManager.actorLacksCapacity(origin, target, t, current);
			boolean theyLack = RelationManager.partnerLacksOverlayCapacity(origin, target, t, theirCurrent);
			if(current != null && current.hasLock()) {
				MenuText.add(lore, "menu.diplomacy.bound-agreement", "relation", named(current));
				addUnavailable(lore);
			} else if(weLack || theyLack) {
				addLacking(lore, weLack, theyLack);
			} else if(current != null && current.equals(t)) {
				MenuText.add(lore, "menu.current");
				MenuText.click(lore, "menu.click.end-agreement");
				m.addItemFlags(ItemFlag.HIDE_ENCHANTS);
				m.addEnchant(Enchantment.UNBREAKING, 1, true);
				if(full) EconomicImpact.applyTradeAgreementChange(lore, p, origin, target, null, false, m, false);
			} else if(t.isMutual()) {
				MenuText.click(lore, "menu.click.request-agreement");
				if(full) EconomicImpact.applyTradeAgreementChange(lore, p, origin, target, t, false, m, false);
			} else {
				MenuText.click(lore, "menu.click.set");
				if(full) EconomicImpact.applyTradeAgreementChange(lore, p, origin, target, t, false, m, false);
			}
		} else {
			MenuText.add(lore, "menu.more-information");
		}
		m.setLore(lore);
		i.setItemMeta(m);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createNoTreatyItem() {
		ItemStack i = new ItemStack(Material.PAPER, 1);
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.diplomacy.no-treaty"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.diplomacy.no-treaty-lore");
		lore.add("");
		MenuText.click(lore, "menu.click.view-options");
		m.setLore(lore);
		i.setItemMeta(m);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createTreatyTypeItem(Player p, RelationType t, Faction target, Faction origin, boolean full) {
		ItemStack i = new ItemStack(Material.PAPER, 1);
		if(IconGetter.hasIcon(t.getId())) {
			i = IconGetter.getIcon(t.getId());
		}
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(StringFormatter.formatHex(t.getName()));
		List<String> lore = new ArrayList<String>();
		double ourCost = RelationManager.getDiplomaticCost(origin, target, t);
		double theirCost = t.isMutual() ? RelationManager.getDiplomaticCost(target, origin, t.getLink()) : 0;
		addCosts(lore, ourCost, theirCost);
		if(t.isVisible()) {
			lore.add(" ");
			if(t.getTarget() != 0) MenuText.add(lore, "menu.diplomacy.opinion-target", "opinion", signedOpinion(t.getTarget()));
		}
		if(t.blocksWar()) {
			lore.add(" ");
			MenuText.add(lore, "menu.diplomacy.blocks-war");
		}
		if(t.getCancelNoticeMillis() > 0) {
			MenuText.add(lore, "menu.diplomacy.takes-notice", "time", CanHaveLaw.formatRemaining(t.getCancelNoticeMillis()));
		}
		if(full) {
			NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
			m.getPersistentDataContainer().set(key, PersistentDataType.STRING, t.getId());
			if(t.isMutual()) {
				addMutual(lore);
			}
			if(t.hasThreshold()) {
				addThreshold(lore, t.getThreshold());
			}
		}
		lore.add(" ");
		if(full) {
			RelationType current = origin.getDiplomacyHandler().getTreatyRelation(target.getId());
			RelationType theirCurrent = target.getDiplomacyHandler().getTreatyRelation(origin.getId());
			boolean weLack = !t.isClearTreaty() && RelationManager.actorLacksCapacity(origin, target, t, current);
			boolean theyLack = !t.isClearTreaty() && RelationManager.partnerLacksOverlayCapacity(origin, target, t, theirCurrent);
			if(current != null && current.hasLock()) {
				MenuText.add(lore, "menu.diplomacy.bound-treaty", "relation", named(current));
				addUnavailable(lore);
			} else if(weLack || theyLack) {
				addLacking(lore, weLack, theyLack);
			} else if(t.isClearTreaty()) {
				String ends = RelationManager.treatyNoticeRemaining(origin, target);
				if(current == null) {
					MenuText.add(lore, "menu.current");
				} else if(ends != null) {
					MenuText.add(lore, "menu.diplomacy.notice-given", "time", ends);
				} else if(current.getCancelNoticeMillis() > 0) {
					MenuText.click(lore, "menu.click.give-notice", "time", CanHaveLaw.formatRemaining(current.getCancelNoticeMillis()));
				} else {
					MenuText.click(lore, "menu.click.clear-treaty");
				}
			} else if(current != null && current.equals(t)) {
				String ends = RelationManager.treatyNoticeRemaining(origin, target);
				if(ends == null) {
					MenuText.add(lore, "menu.current");
				} else if(RelationManager.gaveTreatyNotice(origin, target)) {
					MenuText.add(lore, "menu.diplomacy.we-gave-notice", "time", ends);
					MenuText.click(lore, "menu.click.withdraw-notice");
				} else {
					MenuText.add(lore, "menu.diplomacy.they-gave-notice", "time", ends);
					MenuText.click(lore, "menu.click.keep-treaty");
				}
				m.addItemFlags(ItemFlag.HIDE_ENCHANTS);
				m.addEnchant(Enchantment.UNBREAKING, 1, true);
			} else if(t.isMutual()) {
				MenuText.click(lore, "menu.click.request");
			} else {
				MenuText.click(lore, "menu.click.set");
			}
		} else {
			String ends = RelationManager.treatyNoticeRemaining(origin, target);
			if(ends != null) {
				MenuText.add(lore, RelationManager.gaveTreatyNotice(origin, target) ? "menu.diplomacy.we-gave-notice" : "menu.diplomacy.they-gave-notice", "time", ends);
			}
			MenuText.add(lore, "menu.more-information");
		}
		m.setLore(lore);
		i.setItemMeta(m);
		return i;
	}
}
