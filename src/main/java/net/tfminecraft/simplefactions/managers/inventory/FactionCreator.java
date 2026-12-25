package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.identity.Members;

import net.tfminecraft.simplefactions.espionage.EspionageService;
import net.tfminecraft.simplefactions.util.LegacyModelData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.ToIntFunction;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.diplomacy.DiplomacyHandler;
import net.tfminecraft.simplefactions.diplomacy.Relation;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.HeldRealms;
import net.tfminecraft.simplefactions.loaders.RankLoader;
import net.tfminecraft.simplefactions.loaders.InstallationConfigLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.managers.TitleManager;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.handler.ProvinceHandler;
import net.tfminecraft.simplefactions.objects.FactionModifier;
import net.tfminecraft.simplefactions.objects.Modifier;
import net.tfminecraft.simplefactions.objects.PrestigeRank;
import net.tfminecraft.simplefactions.tiers.Title;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.utils.FactionRanker;
import net.tfminecraft.simplefactions.utils.HomeSettlementNames;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.installation.InstallationKind;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.utils.Represents;
import net.tfminecraft.simplefactions.utils.OpinionColourMapper;
import net.tfminecraft.simplefactions.enums.FactionModifiers;
import net.tfminecraft.simplefactions.enums.MenuItemType;
import net.tfminecraft.simplefactions.enums.RankType;
import net.tfminecraft.simplefactions.government.Government;
import net.tfminecraft.simplefactions.government.proposal.TaxTarget;
import net.tfminecraft.simplefactions.laws.LawGroup;
import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.tlibs.objects.api.ItemAPI;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;

public class FactionCreator {
	FactionRanker r = new FactionRanker();
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createListItem(Player p, Faction f) {
		ItemStack i = new ItemStack(f.getBanner());
		ItemMeta meta = i.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.faction.name", "faction", Texts.name(f.getName())));
		List<String> lore = listLore(p, f);
		meta.setLore(lore);
		NamespacedKey id = new NamespacedKey(SimpleFactions.plugin, "id");
		meta.getPersistentDataContainer().set(id, PersistentDataType.STRING, f.getId());
		i.setItemMeta(meta);
		return i;
	}

    public List<String> listLore(Player p, Faction f) {
        boolean exact = EspionageService.canViewExact(p, f);
        var report = exact ? null : EspionageService.report(p, f);
		List<String> lore = new ArrayList<String>();
		lore.add(StringFormatter.formatHex(f.getRank().getName()));
        if (exact && f.getGovernment() != null) {
            var status = f.getGovernment().stateReport().status;
            lore.add(StringFormatter.formatHex(status.getListColor() + status.getLabel()));
        } else if (!exact) {
            lore.add(StringFormatter.formatHex(net.tfminecraft.simplefactions.espionage.IntelligenceReport.stabilityState(report)));
        }
		if(f.getTitles().size() > 0) MenuText.add(lore, "menu.faction.primary-title", "title", MenuText.coloured(f.getHighestTitle().getName()));
		MenuText.add(lore, "menu.faction.tier", "tier", MenuText.coloured(f.getTier().getFormattedName()));
		MenuText.add(lore, "menu.based-in", "place", Texts.name(HomeSettlementNames.of(f)));
		int realmSize = TitleManager.getRealmSize(f);
		int subjectSize = realmSize - f.getProvinces().size();
		if(realmSize > 0 && subjectSize > 0) MenuText.add(lore, "menu.faction.realm-size-subjects", "provinces", realmSize, "subjects", subjectSize);
		else if(realmSize > 0) MenuText.add(lore, "menu.faction.realm-size", "provinces", realmSize);
		lore.add(" ");
		addRuler(lore, p, f);
		addSystem(lore, f);
		addBeliefs(lore, f);
        if (exact) {
            int subjectMembers = f.getCompleteMemberList().size() - f.getMembers().size();
            if (subjectMembers > 0) MenuText.add(lore, "menu.faction.members-subjects", "members", f.getCompleteMemberList().size(), "subjects", subjectMembers);
            else MenuText.add(lore, "menu.members", "members", f.getCompleteMemberList().size());
        } else MenuText.add(lore, "menu.members", "members", ReportedMenus.known(report, "Members", ""));
		lore.add(" ");
		MenuText.add(lore, "menu.faction.prestige-ranked", "prestige", f.getPrestige(), "rank", r.getPrestigeRank(f));
        Integer wealthRank = r.getVisibleRank(p, f, RankType.WEALTH);
        Object wealth = exact ? f.getWealth() + "d" : ReportedMenus.known(report, "Wealth", "d");
        if (wealthRank == null) MenuText.add(lore, "menu.wealth.total", "wealth", wealth);
        else MenuText.add(lore, exact ? "menu.wealth.ranked" : "menu.wealth.ranked-estimate", "wealth", wealth, "rank", wealthRank);
        if (!exact || f.getProsperity() > 0) MenuText.add(lore, "menu.faction.prosperity",
                "prosperity", exact ? f.getProsperity() : ReportedMenus.known(report, "Prosperity", ""));
		if(p != null && !EspionageService.isOwn(p, f)) {
			Faction origin = FactionManager.getByMember(Members.key(p));
			if(origin != null) {
				Relation r = origin.getRelation(f.getId());
				Relation ofR = f.getRelation(origin.getId());
				lore.add(" ");
				MenuText.add(lore, "menu.faction.diplomacy-header");
				Component ours = MenuText.coloured(r.getType().getName());
				if(r.getType().equals(ofR.getType())) {
					MenuText.add(lore, "menu.faction.relation-mutual", "relation", ours);
				} else {
					MenuText.add(lore, "menu.faction.relation-outgoing", "relation", ours);
					MenuText.add(lore, "menu.faction.relation-incoming", "relation", MenuText.coloured(ofR.getType().getName()));
				}
				MenuText.add(lore, "menu.faction.our-opinion", "opinion", opinion(r));
				MenuText.add(lore, "menu.faction.their-opinion", "opinion", opinion(ofR));
			}
		}
		List<Guild> guilds = f.getGuildHandler().getGuilds();
		if(guilds.size() > 0){
			lore.add("");
			MenuText.add(lore, "menu.faction.guilds-header");
			for(Guild guild : guilds) {
				MenuText.add(lore, "menu.faction.guild-entry", "guild", Texts.name(guild.getName()), "type", MenuText.coloured(guild.getType().getName()));
			}
		}
		List<Faction> subjects = RelationManager.getSubjects(f);
		if(subjects.size() > 0){
			lore.add("");
			MenuText.add(lore, "menu.faction.subjects-header");
			for(Faction subject : subjects) {
				MenuText.add(lore, "menu.faction.entry", "faction", Texts.name(subject.getName()));
			}
		}
		List<Faction> allies = RelationManager.getAllies(f);
		if(allies.size() > 0){
			lore.add("");
			MenuText.add(lore, "menu.faction.allies-header");
			for(Faction ally : allies) {
				MenuText.add(lore, "menu.faction.entry", "faction", Texts.name(ally.getName()));
			}
		}
		List<String> coalitions = CoalitionView.coalitionLore(f);
		if(!coalitions.isEmpty()) {
			lore.add("");
			lore.addAll(coalitions);
		}
        return lore;
    }

	private static Component opinion(Relation relation) {
		return MenuText.coloured(OpinionColourMapper.getOpinionColor(relation.getOpinion()) + relation.getOpinion());
	}

	private static void addRuler(List<String> lore, Player viewer, Faction f) {
		MenuText.add(lore, "menu.faction.ruler", "title", f.getRulerTitle(), "leader", Texts.name(HeldRealms.leaderName(viewer, f)));
	}

	private static void addSystem(List<String> lore, Faction f) {
		MenuText.add(lore, "menu.faction.ruling-system", "system", f.getGovernmentString());
	}

	private static void addBeliefs(List<String> lore, Faction f) {
		MenuText.add(lore, "menu.faction.culture", "culture", f.getCulture());
		MenuText.add(lore, "menu.faction.religion", "religion", f.getReligion());
	}

	private static void addEffects(List<String> lore, java.util.Collection<FactionModifier> modifiers) {
		for(FactionModifier mod : modifiers) {
			if(mod.getAmount() != 0.0) MenuText.add(lore, "menu.effect.entry", "effect", MenuText.coloured(mod.getString()));
		}
	}

	/** "a" or "an" with a rank's name, and "which gives:" when its modifiers follow. */
	private static Object[] rankValues(PrestigeRank rank, Object amount) {
		return new Object[] {"amount", amount,
				"rank", MenuText.coloured(MenuText.text(rank.getAn() ? "menu.faction.rank.an" : "menu.faction.rank.a",
						"rank", MenuText.coloured(rank.getName()))),
				"gives", rank.hasModifiers() ? MenuText.coloured(MenuText.text("menu.faction.rank.gives")) : ""};
	}

	private static Component tick(boolean yes) {
		return MenuText.coloured(MenuText.text(yes ? "menu.tick" : "menu.cross"));
	}

	/** A number, in the error colour when it is below zero. */
	private static Object number(double value) {
		return value < 0 ? MenuText.coloured(MenuText.text("menu.value.bad", "value", value)) : value;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createDissolveItem(Faction f) {
		ItemStack item = new ItemStack(Material.PRISMARINE_CRYSTALS);
		ItemMeta meta = item.getItemMeta();
		Faction overlord = f.getOverlord();

		// Without an overlord the realm is not removed: Faction.dissolve only lets its guilds and vassals go.
		meta.setDisplayName(MenuText.name(overlord != null ? "menu.dissolve.name" : "menu.dissolve.release-name"));

		List<String> lore = new ArrayList<>();

		MenuText.add(lore, "menu.dissolve.intro");
		lore.add("");

		if (overlord != null) {

			// This faction
			MenuText.add(lore, "menu.dissolve.becomes-guild", "faction", Texts.name(f.getName()), "overlord", Texts.name(overlord.getName()));
			lore.add("");

			// Guilds
			for (Guild g : f.getGuildHandler().getGuilds()) {
				if (g.isBase()) continue;
				MenuText.add(lore, "menu.dissolve.guild-transferred", "guild", Texts.name(g.getName()),
					"type", MenuText.coloured(g.getType().getName()), "overlord", Texts.name(overlord.getName()));
			}

			if (!f.getGuildHandler().getGuilds().isEmpty()) {
				lore.add("");
			}

			// Vassals
			for (Faction vassal : f.getSubjects()) {
				if (WarManager.isAtWar(vassal)) {
					MenuText.add(lore, "menu.dissolve.vassal-at-war", "faction", Texts.name(vassal.getName()));
					continue;
				}
				MenuText.add(lore, "menu.dissolve.vassal-transferred", "faction", Texts.name(vassal.getName()), "overlord", Texts.name(overlord.getName()));
			}
		}
		else {

			// Mirrors Faction.dissolve step by step. Leaderless guilds stay; each other guild is elevated
			// onto its capital or goes landless, and its departure re-checks the realm's claims
			// (GuildHandler.removeGuild -> revalidateClaims): land only its capital made legal is
			// dropped, and a later guild's capital traced through it is unseated.
			ProvinceHandler land = f.getProvinceHandler();
			List<Integer> owned = new ArrayList<>(land.getProvinces());
			Map<String, Integer> capitals = new LinkedHashMap<>();
			for (Guild g : f.getGuildHandler().getGuilds()) capitals.put(g.getId(), g.hasCapital() ? g.getCapital() : -1);
			ToIntFunction<Guild> capitalOf = g -> capitals.getOrDefault(g.getId(), -1);
			Set<Guild> departed = Collections.newSetFromMap(new IdentityHashMap<>());
			int lost = 0;
			for (Guild g : f.getGuildHandler().getGuilds()) {
				if (g.isBase()) continue;
				Object[] guild = {"guild", Texts.name(g.getName()), "type", MenuText.coloured(g.getType().getName()), "faction", Texts.name(f.getName())};
				if (g.isLeaderless()) {
					MenuText.add(lore, "menu.dissolve.guild-stays", guild);
					continue;
				}
				int cap = capitalOf.applyAsInt(g);
				boolean elevated = g.canBeElevated(null, departed, capitalOf);
				departed.add(g);
				capitals.remove(g.getId());
				ProvinceHandler.TopologyClaims claims = land.previewTopology(f.getCapital(), owned, capitals);
				lost += owned.size() - claims.provinces().size();
				owned = new ArrayList<>(claims.provinces());
				capitals.clear();
				capitals.putAll(claims.capitals());
				if (elevated && cap != -1) {
					// The new faction takes its capital even if the re-check dropped it from the realm.
					if (!owned.remove(Integer.valueOf(cap)) && land.getProvinces().contains(cap)) lost--;
					MenuText.add(lore, "menu.dissolve.guild-independent-capital", guild);
				} else if (elevated) {
					MenuText.add(lore, "menu.dissolve.guild-independent", guild);
				} else {
					MenuText.add(lore, cap != -1 ? "menu.dissolve.guild-landless-capital" : "menu.dissolve.guild-landless", guild);
				}
			}
			if (lost > 0) {
				MenuText.add(lore, lost == 1 ? "menu.dissolve.province-lost" : "menu.dissolve.provinces-lost", "provinces", lost);
			}

			if (f.getGuildHandler().getGuilds().stream().anyMatch(g -> !g.isBase())) {
				lore.add("");
			}

			// Vassals released
			for (Faction vassal : f.getSubjects()) {
				MenuText.add(lore, "menu.dissolve.vassal-independent", "faction", Texts.name(vassal.getName()));
			}

			// Nothing happens case (edge-safe)
			if (f.getGuildHandler().getGuilds().size() <= 1 && f.getSubjects().isEmpty()) {
				MenuText.add(lore, "menu.dissolve.nothing-else");
			}

			if (!lore.get(lore.size() - 1).isEmpty()) lore.add("");
			MenuText.add(lore, owned.isEmpty() ? "menu.dissolve.stays" : owned.size() == 1 ? "menu.dissolve.stays-province"
				: "menu.dissolve.stays-provinces", "faction", Texts.name(f.getName()), "provinces", owned.size());
		}

		lore.add("");
		MenuText.add(lore, "menu.permanent");

		meta.setLore(lore);
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
		meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, f.getId());
		item.setItemMeta(meta);
		return item;
	}
	
	@SuppressWarnings("deprecation")
	public ItemStack createMenuItem(Player p, Faction f, MenuItemType t) {
		if (!EspionageService.canViewExact(p, f) && java.util.Set.of(MenuItemType.GOVERNMENT,
				MenuItemType.WEALTH, MenuItemType.PRESTIGE, MenuItemType.MEMBERS, MenuItemType.MODIFIERS,
				MenuItemType.TAX, MenuItemType.LAWS, MenuItemType.INSTALLATIONS, MenuItemType.DIPLOMACY).contains(t)
				|| t == MenuItemType.MILITARY && !EspionageService.canViewCovert(p, f))
			return applyIcon(EspionageView.factionItem(p, f, t), t);
		ItemStack i = new ItemStack(Material.DIRT, 1);
		if(t.equals(MenuItemType.BANNER)) {
			i = new ItemStack(f.getBanner());
			ItemMeta m = i.getItemMeta();
			m.setDisplayName(MenuText.name("menu.faction.banner", "faction", Texts.name(f.getName())));
			List<String> lore = new ArrayList<String>();
			addBeliefs(lore, f);
			m.setLore(lore);
			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.BANNER_GET)) {
			i = new ItemStack(Material.CHEST, 1);
			ItemMeta m = i.getItemMeta();
			m.setDisplayName(MenuText.name("menu.faction.get-banner"));
			List<String> lore = new ArrayList<String>();
			MenuText.click(lore, "menu.click.get-banner");
			m.setLore(lore);
			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.BANNER_RANDOM)) {
			ItemAPI api = TLibs.getItemAPI();
			i = api.getCreator().getItemsAdderItem("mcicons:icon_refresh");
			ItemMeta m = i.getItemMeta();
			m.setDisplayName(MenuText.name("menu.faction.random-banner"));
			List<String> lore = new ArrayList<String>();
			MenuText.click(lore, "menu.click.random-banner");
			m.setLore(lore);
			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.LEADER)) {
			i = new ItemStack(Material.PLAYER_HEAD, 1);
			SkullMeta m = (SkullMeta) i.getItemMeta();
			m.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
			m.setDisplayName(MenuText.name("menu.faction.ruler-name", "title", f.getRulerTitle(), "leader", Texts.name(HeldRealms.leaderName(p, f))));
			MemberHeads.apply(m, f.getLeader());
			List<String> lore = new ArrayList<String>();
			addSystem(lore, f);
			m.setLore(lore);
			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.GOVERNMENT)) {
			i = new ItemStack(Material.PLAYER_HEAD, 1);
			SkullMeta m = (SkullMeta) i.getItemMeta();
			m.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
			m.setDisplayName(MenuText.name("menu.faction.government"));
			MemberHeads.apply(m, f.getLeader());
			List<String> lore = new ArrayList<String>();
			Government gov = f.getGovernment();
			addRuler(lore, p, f);
			double power = Formatter.formatDouble(gov.getPower());
			double maxPower = Formatter.formatDouble(gov.getMaxPower());
			double gain = Formatter.formatDouble(gov.getPowerGain());
			MenuText.add(lore, "menu.faction.admin-power", "power", number(power), "max", number(maxPower),
					"gain", gov.getPowerGain() >= 0 ? "+" + gain : number(gain));
			MenuText.add(lore, "menu.faction.stability", "stability", MenuText.coloured(gov.getStabilityString()));
			lore.add(" ");
			addSystem(lore, f);
			MenuText.add(lore, "menu.faction.leader-elections", "answer", tick(gov.hasLeaderElections()));
			if(gov.hasCouncil()) {
				MenuText.add(lore, "menu.faction.council-size", "members", gov.getCouncil().getCurrentSize(), "max", gov.getCouncil().getMaxSize());
				MenuText.add(lore, "menu.faction.council-elections", "answer", tick(gov.hasCouncilElections()));
				MenuText.add(lore, "menu.faction.council-type", "type", MenuText.coloured(gov.getCouncil().getType().getDisplay()));
				if(gov.getCouncil().getCurrentSize() > 0) {
					MenuText.add(lore, "menu.faction.council-members");
					for(String member : gov.getCouncilMembers()) {
						MenuText.add(lore, "menu.faction.council-member", "member", Members.display(p, member),
								"represents", MenuText.coloured(Represents.represents(f, member)));
					}
				}
			} else {
				MenuText.add(lore, "menu.faction.has-council", "answer", tick(false));
			}
			m.setLore(lore);
			NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
			m.getPersistentDataContainer().set(key, PersistentDataType.STRING, f.getId());
			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.WEALTH)) {
			i = new ItemStack(Material.GOLD_NUGGET, 1);
			ItemMeta m = i.getItemMeta();
			m.setDisplayName(MenuText.name("menu.wealth.name", "wealth", f.getWealth() + "d"));
			List<String> lore = new ArrayList<String>();
			for(Modifier mod : f.getWealthModifiers()) {
				EffectDisplay.addWealth(lore, mod.getAmount(), mod.getType());
			}
			m.setLore(lore);
			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.PRESTIGE)) {
			i = new ItemStack(Material.DIAMOND, 1);
			ItemMeta m = i.getItemMeta();
			m.setDisplayName(MenuText.name("menu.faction.prestige", "prestige", f.getPrestige()));
			List<String> lore = new ArrayList<String>();
			for(Modifier mod : f.getPrestigeModifiers()) {
				double amount = mod.getAmount();
				if (mod.getType() != null && (mod.getType().endsWith("% Malus") || mod.getType().endsWith("% Inactivity"))) {
					MenuText.add(lore, "menu.faction.prestige-malus", "source", MenuText.coloured(mod.getType()), "amount", amount);
					continue;
				}
				MenuText.add(lore, amount < 0 ? "menu.faction.prestige-loss" : "menu.faction.prestige-gain",
						"amount", amount, "source", MenuText.coloured(mod.getType()));
			}
			MenuText.add(lore, "menu.divider");
			MenuText.add(lore, "menu.faction.rank.current", "rank", MenuText.coloured(f.getRank().getName()));
			if(f.getRank().hasModifiers()) addEffects(lore, f.getRank().getModifiers());
			MenuText.add(lore, "menu.divider");
			lore.add("");
			if(f.getRank().getLevel() < RankLoader.getRanks().size()) {
				MenuText.add(lore, "menu.divider");
				PrestigeRank rank = RankLoader.getByLevel(f.getRank().getLevel()+1);
				MenuText.add(lore, "menu.faction.rank.next", rankValues(rank, FactionManager.getRankUpAmount(rank)));
				if(rank.hasModifiers()) addEffects(lore, rank.getModifiers());
			}
			if(f.getRank().getLevel() != 1) {
				MenuText.add(lore, "menu.divider");
				PrestigeRank rank = RankLoader.getByLevel(f.getRank().getLevel()-1);
				double keeps = FactionManager.getRankUpAmount(f.getRank())*0.95;
				MenuText.add(lore, "menu.faction.rank.below", rankValues(rank, rank.getAn() ? keeps : Formatter.formatDouble(keeps)));
				if(rank.hasModifiers()) addEffects(lore, rank.getModifiers());
			}
			m.setLore(lore);
			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.MEMBERS)) {
				i = new ItemStack(Material.PLAYER_HEAD, 1);
				ItemMeta m = i.getItemMeta();
				m.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
				List<String> memberNames = new ArrayList<>(f.getMembers());
				memberNames.removeIf(name -> name.equals(f.getLeader()));
				memberNames.add(0, f.getLeader());
				m.setDisplayName(MenuText.name("menu.members-name", "members", memberNames.size()));
				List<String> lore = net.tfminecraft.simplefactions.espionage.RosterLore.faction(p, f).stream().map(StringFormatter::formatHex).toList();
				m.setLore(lore);
				i.setItemMeta(m);	
		} else if(t.equals(MenuItemType.GUILDS)) {
				i = new ItemStack(Material.SHIELD, 1);
				ItemMeta m = i.getItemMeta();
				m.setDisplayName(MenuText.name("menu.faction.guilds"));
				List<String> lore = new ArrayList<String>();
				int guildCount = f.getGuildHandler().getGuilds().size();
				MenuText.add(lore, guildCount == 1 ? "menu.faction.guild-count-one" : "menu.faction.guild-count", "guilds", guildCount);
				MenuText.click(lore, "menu.click.view");
				m.setLore(lore);
				NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
				m.getPersistentDataContainer().set(key, PersistentDataType.STRING, f.getId());
				i.setItemMeta(m);
		} else if(t.equals(MenuItemType.MILITARY)) {
				i = new ItemStack(Material.IRON_SWORD, 1);
				ItemMeta m = i.getItemMeta();
				m.setDisplayName(MenuText.name("menu.faction.military"));
				List<String> lore = new ArrayList<String>();
				MenuText.click(lore, "menu.click.view-military");
				m.setLore(lore);
				NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
				m.getPersistentDataContainer().set(key, PersistentDataType.STRING, f.getId());
				i.setItemMeta(m);
		} else if(t.equals(MenuItemType.INSTALLATIONS)) {
				i = new ItemStack(Material.GREEN_CONCRETE, 1);
				ItemMeta m = i.getItemMeta();
				m.setDisplayName(MenuText.name("menu.faction.installations"));
				int forts = 0;
				int ports = 0;
				int airports = 0;
				int trainStations = 0;
				double totalUpkeep = 0;
				for(Installation installation : f.getInstallationHandler().getAll()) {
					totalUpkeep += InstallationConfigLoader.getDailyUpkeep(
							installation.getKind(), installation.getLevel());
					if(installation.getKind() == InstallationKind.FORT) forts++;
					else if(installation.getKind() == InstallationKind.PORT) ports++;
					else if(installation.getKind() == InstallationKind.AIRPORT) airports++;
					else if(installation.getKind() == InstallationKind.TRAIN_STATION) trainStations++;
				}
				List<String> lore = new ArrayList<String>();
				MenuText.click(lore, "menu.click.view-installations");
				MenuText.add(lore, "menu.faction.installation-counts", "forts", forts, "ports", ports, "airports", airports, "stations", trainStations);
				MenuText.add(lore, "menu.faction.installation-upkeep", "upkeep", Formatter.formatDouble(totalUpkeep));
				m.setLore(lore);
				NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
				m.getPersistentDataContainer().set(key, PersistentDataType.STRING, f.getId());
				i.setItemMeta(m);
		} else if (t.equals(MenuItemType.DIPLOMACY)) {
			i = new ItemStack(Material.WRITABLE_BOOK, 1);
			ItemMeta m = i.getItemMeta();
			m.setDisplayName(MenuText.name("menu.faction.diplomacy"));

			List<String> lore = new ArrayList<>();

			DiplomacyHandler dh = f.getDiplomacyHandler();
			double used = dh.getUsedDiplomaticCapacity();
			double max = dh.getDiplomaticCapacity();

			MenuText.add(lore, used > max ? "menu.faction.capacity-over" : "menu.faction.capacity",
					"used", Formatter.formatDouble(used), "max", Formatter.formatDouble(max));
			MenuText.click(lore, "menu.click.view-diplomacy");

			m.setLore(lore);

			NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
			m.getPersistentDataContainer().set(key, PersistentDataType.STRING, f.getId());

			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.TIER)) {
			ItemMeta m = i.getItemMeta();
			m.setDisplayName(MenuText.name("menu.faction.tier-name", "tier", MenuText.coloured(f.getTier().getFormattedName())));
			if(Members.is(p, f.getLeader())) {
				List<String> lore = new ArrayList<String>();
				MenuText.click(lore, "menu.click.edit-tier");
				m.setLore(lore);
			}
			NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
			m.getPersistentDataContainer().set(key, PersistentDataType.STRING, f.getId());
			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.TITLES)) {
			ItemMeta m = i.getItemMeta();
			m.setDisplayName(MenuText.name("menu.faction.titles"));
			List<String> lore = new ArrayList<String>();
			if(Members.is(p, f.getLeader())) {
				MenuText.click(lore, "menu.click.view-titles");
			} else {
				Faction pf = FactionManager.getByLeader(Members.key(p));
				String overlord = RelationManager.getOverlord(f);
				if(pf != null && overlord != null && overlord.equalsIgnoreCase(pf.getId())) {
					MenuText.click(lore, "menu.click.view-titles-to-grant", "faction", f.getName());
				} else {
					for(Title title : f.getRankedTitles()) {
						MenuText.add(lore, "menu.title-entry", "title", MenuText.coloured(title.getName()), "tier", MenuText.coloured(title.getTier().getFormattedName()));
					}
				}
			}
			m.setLore(lore);
			NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
			m.getPersistentDataContainer().set(key, PersistentDataType.STRING, f.getId());
			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.MODIFIERS)) {
			i = new ItemStack(Material.GOLDEN_APPLE, 1);
			ItemMeta m = i.getItemMeta();
			m.setDisplayName(MenuText.name("menu.faction.modifiers"));
			List<String> lore = new ArrayList<String>();
			addEffects(lore, f.getCombinedModifiers());
			m.setLore(lore);
			NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
			m.getPersistentDataContainer().set(key, PersistentDataType.STRING, f.getId());
			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.TAX)) {
			i = new ItemStack(Material.GOLD_INGOT, 1);
			ItemMeta m = i.getItemMeta();
			m.setDisplayName(MenuText.name("menu.faction.tax-rates"));
			List<String> lore = new ArrayList<String>();
            // Show base rates for non-ID tax targets (read-only)
            for (TaxTarget target : TaxTarget.values()) {
                if (target == TaxTarget.GUILD_ID || target == TaxTarget.VASSAL_ID || target == TaxTarget.TARIFF_ID) continue;
                if (!f.getTaxHandler().canCollectTax(target)) continue;
                MenuText.add(lore, "menu.faction.tax-rate", "tax", target.getDisplayName(),
                        "rate", f.getTaxRate(target, null, false), "effective", f.getTaxRate(target, null, true));
            }
			lore.add("");
			MenuText.click(lore, "menu.click.view");
			m.setLore(lore);
			NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
			m.getPersistentDataContainer().set(key, PersistentDataType.STRING, f.getId());
			i.setItemMeta(m);
		} else if(t.equals(MenuItemType.LAWS)) {
			i = new ItemStack(Material.WRITABLE_BOOK, 1);
			ItemMeta m = i.getItemMeta();
			m.setDisplayName(MenuText.name("menu.faction.laws"));
			List<String> lore = new ArrayList<String>();
			for(LawGroup group : f.getLawHandler().getGroupList()) {
				MenuText.add(lore, "menu.faction.law", "group", MenuText.coloured(group.getName()), "law", MenuText.coloured(group.getCurrent().getName()));
			}
			lore.add("");
			double upkeep = f.getGovernment().getTotalUpkeep();
			if(upkeep > 0) {
				MenuText.add(lore, "menu.faction.law-upkeep", "upkeep", Formatter.formatDouble(upkeep));
			}
			MenuText.click(lore, "menu.click.view");
			m.setLore(lore);
			NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
			m.getPersistentDataContainer().set(key, PersistentDataType.STRING, f.getId());
			i.setItemMeta(m);
		}
		return applyIcon(i, t);
	}

	public static ItemStack applyIcon(ItemStack i, MenuItemType t) {
		if(IconGetter.hasIcon(t.toString())) {
			ItemStack icon = IconGetter.getIcon(t.toString());
			i.setType(icon.getType());
			ItemMeta m = i.getItemMeta();
			LegacyModelData.set(m, LegacyModelData.get(icon.getItemMeta()));
			if (i.getType() == Material.PLAYER_HEAD) {
				m.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
			}
			i.setItemMeta(m);
		}
		return i;
	}
}
