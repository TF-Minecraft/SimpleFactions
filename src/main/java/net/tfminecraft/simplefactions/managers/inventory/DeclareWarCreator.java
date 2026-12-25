package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.diplomacy.coalition.CoalitionWars;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.managers.inventory.IconGetter;
import net.tfminecraft.simplefactions.diplomacy.RelationType;
import net.tfminecraft.simplefactions.loaders.RelationLoader;
import net.tfminecraft.simplefactions.loaders.TitleLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.tiers.Title;
import net.tfminecraft.simplefactions.war.declare.DeJureAnnexEligibility.DeJureAnnexPreview;
import net.tfminecraft.simplefactions.war.declare.DeJureAnnexEligibility.DeJureTitleOption;
import net.tfminecraft.simplefactions.war.declare.DeJureAnnexEligibility.KeptSettlement;
import net.tfminecraft.simplefactions.war.declare.OpenMarketEligibility;
import net.tfminecraft.simplefactions.war.declare.PillageEligibility;
import net.tfminecraft.simplefactions.war.declare.WarGoalPreview;
import net.tfminecraft.simplefactions.war.declare.WarDeclareRequest;
import net.tfminecraft.simplefactions.war.enums.WarGoalType;
import net.tfminecraft.simplefactions.laws.Law;
import net.tfminecraft.simplefactions.laws.LawGroup;
import net.tfminecraft.simplefactions.settlement.Settlement;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;

public class DeclareWarCreator {

	public ItemStack createTributaryGoalItem(Faction attacker, Faction defender, boolean demand) {
		List<String> lore = MenuText.lines(demand ? "menu.declare.tributary-demand" : "menu.declare.tributary");
		lore.addAll(WarGoalPreview.subjectEffects(RelationLoader.getType("tributary"), attacker, defender));
		return createGoalItem(WarGoalType.TRIBUTARY, lore);
	}

	public ItemStack createSubjugateGoalItem(boolean demand) {
		return createGoalItem(WarGoalType.SUBJUGATE,
				MenuText.lines(demand ? "menu.declare.subjugate-demand" : "menu.declare.subjugate"));
	}

	public ItemStack createUsurpGoalItem(Faction defender, boolean demand) {
		List<String> lore = MenuText.lines(demand ? "menu.declare.usurp-demand" : "menu.declare.usurp");
		lore.addAll(WarGoalPreview.usurp(defender));
		return createGoalItem(WarGoalType.USURP, lore);
	}

	public ItemStack createOpenMarketGoalItem(Faction defender, boolean demand) {
		List<String> lore = MenuText.lines(demand ? "menu.declare.market-demand" : "menu.declare.market");
		addResolvedLawLore(lore, defender, Cache.openMarketApplyDefenderLaw, "menu.declare.law-chosen");
		return createGoalItem(WarGoalType.OPEN_MARKET, lore);
	}

	public ItemStack createChangeGovernmentGoalItem(boolean demand) {
		return createGoalItem(WarGoalType.CHANGE_GOVERNMENT,
				MenuText.lines(demand ? "menu.declare.government-demand" : "menu.declare.government"));
	}

	/** {@code bestLoot}: the richest eligible settlement's line, or null when none is in range. */
	public ItemStack createPillageGoalItem(List<String> bestLoot) {
		List<String> lore = MenuText.lines("menu.declare.pillage");
		lore.addAll(bestLoot != null ? bestLoot : MenuText.lines("menu.declare.pillage-none"));
		return createGoalItem(WarGoalType.PILLAGE, lore);
	}

	/** Shown above the goals: what every war wins or costs, and when the staff code is asked for. */
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createOverviewItem(Faction attacker, Faction defender, boolean codeRequired) {
		ItemStack item = new ItemStack(Material.GOLD_NUGGET);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.declare.overview", "faction", Texts.name(defender.getName())));
		List<String> lore = new ArrayList<>(WarGoalPreview.reparations(attacker, defender));
		lore.add(" ");
		MenuText.add(lore, "menu.declare.hover");
		if (codeRequired) {
			MenuText.add(lore, "menu.declare.code");
		}
		meta.setLore(lore);
		item.setItemMeta(meta);
		return item;
	}

	public ItemStack createDeJureGoalItem(boolean demand) {
		return createGoalItem(WarGoalType.DE_JURE_ANNEX,
				MenuText.lines(demand ? "menu.declare.annex-demand" : "menu.declare.annex"));
	}

	public ItemStack createTransferSubjectGoalItem(boolean demand) {
		return createGoalItem(WarGoalType.TRANSFER_SUBJECT,
				MenuText.lines(demand ? "menu.declare.transfer-demand" : "menu.declare.transfer"));
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	private ItemStack createGoalItem(WarGoalType goal, List<String> description) {
		ItemStack item = IconGetter.getIcon("war");
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.declare.goal", "goal", goal.getDisplayName()));
		List<String> lore = new ArrayList<>(description);
		lore.add(" ");
		MenuText.click(lore, "menu.declare.click.select");
		meta.setLore(lore);
		NamespacedKey goalKey = new NamespacedKey(SimpleFactions.plugin, "goal");
		meta.getPersistentDataContainer().set(goalKey, PersistentDataType.STRING, goal.toJson());
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createRelationTypeItem(RelationType type, Faction attacker, Faction defender, boolean demand) {
		ItemStack item = IconGetter.getIcon("war");
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.declare.choice", "name", MenuText.coloured(type.getName())));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, demand ? "menu.declare.new-subject-demand" : "menu.declare.new-subject");
		lore.addAll(WarGoalPreview.subjectEffects(type, attacker, defender));
		if (attacker != null && RelationManager.atLimit(attacker, type)) {
			MenuText.add(lore, "menu.declare.at-limit");
		}
		lore.add(" ");
		addDeclareClick(lore, demand);
		meta.setLore(lore);
		NamespacedKey idKey = new NamespacedKey(SimpleFactions.plugin, "id");
		meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, type.getId());
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createTitleItem(DeJureTitleOption option, boolean demand) {
		Title title = option.title();
		ItemStack item = new ItemStack(Material.PAPER, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.declare.choice", "name", MenuText.coloured(title.getName())));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.declare.tier", "tier", MenuText.coloured(title.getTier().getName()));
		addAnnexPreviewLore(lore, option.preview());
		lore.add(" ");
		if (option.eligible()) {
			addDeclareClick(lore, demand);
		} else if (option.refusal() != null) {
			MenuText.add(lore, "menu.declare.blocked", "reason", option.refusal());
		}
		meta.setLore(lore);
		NamespacedKey idKey = new NamespacedKey(SimpleFactions.plugin, "id");
		meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, title.getId());
		if (option.eligible()) {
			NamespacedKey eligibleKey = new NamespacedKey(SimpleFactions.plugin, "eligible");
			meta.getPersistentDataContainer().set(eligibleKey, PersistentDataType.STRING, "true");
		}
		item.setItemMeta(meta);
		return item;
	}

	private static void addAnnexPreviewLore(List<String> lore, DeJureAnnexPreview preview) {
		if (preview == null || preview.incoming() < 1) {
			return;
		}
		MenuText.add(lore, preview.incoming() == 1 ? "menu.declare.annex-count-one" : "menu.declare.annex-count",
				"taken", preview.taken(), "count", preview.incoming());
		for (KeptSettlement kept : preview.keptSettlements()) {
			MenuText.add(lore, "menu.declare.annex-kept", "faction", Texts.name(kept.holderName()),
					"settlement", Texts.name(kept.settlementName()));
		}
		if (preview.roadSize() > 0) {
			MenuText.add(lore, preview.roadSize() == 1 ? "menu.declare.annex-road-one" : "menu.declare.annex-road",
					"count", preview.roadSize());
		}
		if (preview.otherKept() > 0) {
			MenuText.add(lore, preview.otherKept() == 1 ? "menu.declare.annex-whole-one" : "menu.declare.annex-whole",
					"count", preview.otherKept());
		}
	}

	private static void addDeclareClick(List<String> lore, boolean demand) {
		MenuText.click(lore, demand ? "menu.declare.click.declare-demand" : "menu.declare.click.declare");
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createSettlementItem(PillageEligibility.PillageSettlementOption option, boolean demand) {
		Settlement settlement = option.settlement();
		ItemStack item = new ItemStack(Material.PAPER, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.declare.choice", "name", Texts.name(settlement.getName())));
		List<String> lore = new ArrayList<>(WarGoalPreview.pillage(settlement));
		lore.add(" ");
		if (option.eligible()) {
			addDeclareClick(lore, demand);
		} else if (option.refusal() != null) {
			MenuText.add(lore, "menu.declare.blocked", "reason", option.refusal());
		}
		meta.setLore(lore);
		NamespacedKey idKey = new NamespacedKey(SimpleFactions.plugin, "id");
		meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, settlement.getId());
		if (option.eligible()) {
			NamespacedKey eligibleKey = new NamespacedKey(SimpleFactions.plugin, "eligible");
			meta.getPersistentDataContainer().set(eligibleKey, PersistentDataType.STRING, "true");
		}
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createSubjectItem(Faction subject, boolean demand) {
		ItemStack item = subject.getBanner();
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.declare.choice", "name", Texts.name(subject.getName())));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.declare.subject");
		lore.add(" ");
		addDeclareClick(lore, demand);
		meta.setLore(lore);
		NamespacedKey idKey = new NamespacedKey(SimpleFactions.plugin, "id");
		meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, subject.getId());
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createGovernmentAxisItem(LawGroup group, Law selected) {
		ItemStack item = IconGetter.getIcon("war");
		ItemMeta meta = item.getItemMeta();
		String groupName = group.getName() != null ? group.getName() : group.getId();
		meta.setDisplayName(MenuText.name("menu.declare.choice", "name", MenuText.coloured(groupName)));
		List<String> lore = new ArrayList<>();
		if (selected != null && selected.getName() != null) {
			MenuText.add(lore, "menu.declare.selected", "law", MenuText.coloured(selected.getName()));
		}
		lore.add(" ");
		MenuText.click(lore, "menu.click.change");
		meta.setLore(lore);
		NamespacedKey idKey = new NamespacedKey(SimpleFactions.plugin, "id");
		meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, group.getId());
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createGovernmentLawItem(Law law, boolean selected) {
		ItemStack item = new ItemStack(Material.PAPER, 1);
		ItemMeta meta = item.getItemMeta();
		String name = law.getName() != null ? law.getName() : law.getId();
		meta.setDisplayName(MenuText.name("menu.declare.choice", "name", MenuText.coloured(name)));
		List<String> lore = new ArrayList<>();
		if (selected) {
			MenuText.add(lore, "menu.declare.selected-now");
		}
		lore.add(" ");
		MenuText.click(lore, "menu.declare.click.select");
		meta.setLore(lore);
		NamespacedKey idKey = new NamespacedKey(SimpleFactions.plugin, "id");
		meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, law.getId());
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createGovernmentConfirmItem(boolean demand) {
		ItemStack item = IconGetter.getIcon("war");
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.button("confirm"));
		List<String> lore = new ArrayList<>();
		addDeclareClick(lore, demand);
		meta.setLore(lore);
		NamespacedKey idKey = new NamespacedKey(SimpleFactions.plugin, "id");
		meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, "confirm");
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createConfirmSummaryItem(WarDeclareRequest request, boolean asksForCode) {
		ItemStack item = IconGetter.getIcon("war");
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.declare.confirm"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.declare.target", "faction", Texts.name(request.getDefender().getName()));
		MenuText.add(lore, "menu.declare.goal-chosen", "goal", request.getGoal().getDisplayName());
		if (request.getGoal() == WarGoalType.DE_JURE_ANNEX) {
			Title title = TitleLoader.getById(request.getTargetTitleId());
			if (title != null) {
				MenuText.add(lore, "menu.declare.title-chosen", "title", MenuText.coloured(title.getName()));
			}
		}
		if (request.getGoal() == WarGoalType.TRANSFER_SUBJECT) {
			Faction subject = FactionManager.getByString(request.getSubjectFactionId());
			if (subject != null) {
				MenuText.add(lore, "menu.declare.subject-chosen", "faction", Texts.name(subject.getName()));
			}
		}
		if (request.getGoal() == WarGoalType.SUBJUGATE) {
			RelationType type = RelationLoader.getType(request.getRelationTypeId());
			if (type != null) {
				MenuText.add(lore, "menu.declare.type-chosen", "type", MenuText.coloured(type.getName()));
			}
		}
		if (request.getGoal() == WarGoalType.OPEN_MARKET) {
			addResolvedLawLore(lore, request.getDefender(), Cache.openMarketApplyDefenderLaw, "menu.declare.law-chosen");
		}
		if (request.getGoal() == WarGoalType.CHANGE_GOVERNMENT) {
			addResolvedLawLore(lore, request.getDefender(), request.getGovernmentLawId(), "menu.declare.government-chosen");
			addResolvedLawLore(lore, request.getDefender(), request.getLeadershipLawId(), "menu.declare.leadership-chosen");
		}
		if (request.getGoal() == WarGoalType.PILLAGE) {
			Settlement settlement = PillageEligibility.findSettlement(request.getTargetSettlementId(), request.getDefender());
			if (settlement != null && settlement.getName() != null) {
				MenuText.add(lore, "menu.declare.settlement-chosen", "settlement", Texts.name(settlement.getName()));
				lore.addAll(WarGoalPreview.pillage(settlement));
			}
		}
		if (request.getGoal() == WarGoalType.USURP) {
			Title title = request.getDefender().getHighestTitle();
			if (title != null) {
				MenuText.add(lore, "menu.declare.primary-title", "title", MenuText.coloured(title.getName()));
			}
		}
		List<String> coalitionWarnings = CoalitionWars.declareWarnings(request.getAttacker(), request.getDefender());
		if (!coalitionWarnings.isEmpty()) {
			lore.add(" ");
			lore.addAll(coalitionWarnings);
		}
		lore.add(" ");
		lore.addAll(WarGoalPreview.reparations(request.getAttacker(), request.getDefender()));
		lore.add(" ");
		if (asksForCode) {
			MenuText.add(lore, "menu.declare.code-next");
		}
		MenuText.add(lore, "menu.declare.no-undo");
		meta.setLore(lore);
		item.setItemMeta(meta);
		return item;
	}

	private static void addResolvedLawLore(List<String> lore, Faction defender, String lawId, String key) {
		OpenMarketEligibility.ResolvedLaw resolved = OpenMarketEligibility.resolve(defender, lawId);
		if (resolved != null && resolved.law() != null && resolved.law().getName() != null) {
			MenuText.add(lore, key, "law", MenuText.coloured(resolved.law().getName()));
		}
	}
}
