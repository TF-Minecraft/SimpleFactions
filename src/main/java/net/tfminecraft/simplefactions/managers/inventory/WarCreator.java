package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.identity.Members;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.loaders.TitleLoader;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.army.LevyEntry;
import net.tfminecraft.simplefactions.tiers.Title;
import net.tfminecraft.simplefactions.war.enums.WarGoalType;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.core.Participant;
import net.tfminecraft.simplefactions.war.core.Side;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.civilwar.wartime.CivilWarBorderLock;
import net.tfminecraft.simplefactions.war.declare.OpenMarketEligibility;
import net.tfminecraft.simplefactions.war.core.WarGoal;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.war.enums.WarStatus;
import net.tfminecraft.simplefactions.war.enums.CampaignPhase;

public class WarCreator {
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createCampaignButton(War w) {
		ItemStack i = new ItemStack(Material.COMPASS, 1);
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.war.campaign"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.war.initiative-attacker", "points", w.getInitiativeAttacker());
		MenuText.add(lore, "menu.war.initiative-defender", "points", w.getInitiativeDefender());
		MenuText.add(lore, "menu.war.phase", "phase", phase(w.getCampaignPhase()));
		lore.add(" ");
		MenuText.click(lore, "menu.war.click.campaign");
		m.setLore(lore);
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "campaign_war");
		m.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, w.getId());
		i.setItemMeta(m);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createWarItem(War w, boolean button) {
		ItemStack i = IconGetter.getIconOrDefault("war", Material.BLAZE_POWDER);
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.war.name", "war", Texts.name(w.getName())));
		List<String> lore = new ArrayList<>();
		if(button) {
			MenuText.click(lore, "menu.click.view");
			lore.add(" ");
			if (w.getStatus() != null) {
				MenuText.add(lore, "menu.war.status", "status",
						MenuText.word(w.getStatus() == WarStatus.ACTIVE ? "menu.war.active" : "menu.war.ended"));
			}
			MenuText.add(lore, "menu.war.attacker", "faction", leaderName(w.getAttackerLeaderId()));
			MenuText.add(lore, "menu.war.defender", "faction", leaderName(w.getDefenderLeaderId()));
		} else {
			MenuText.add(lore, "menu.war.id", "id", w.getId());
		}
		if (w.getGoal() != null) {
			lore.add(" ");
			MenuText.add(lore, "menu.war.goal", "goal", w.getGoal().getDisplayName());
			if (w.getGoal() == WarGoalType.DE_JURE_ANNEX && w.getTargetTitleId() != null) {
				Title title = TitleLoader.getById(w.getTargetTitleId());
				if (title != null) {
					MenuText.add(lore, "menu.war.title-target", "title", MenuText.coloured(title.getName()));
				}
			}
			if (w.getGoal() == WarGoalType.CHANGE_GOVERNMENT) {
				Faction defender = FactionManager.getByString(w.getDefenderLeaderId());
				if (defender != null) {
					addWarLawLore(lore, defender, w.getGovernmentLawId(), "menu.war.government");
					addWarLawLore(lore, defender, w.getLeadershipLawId(), "menu.war.leadership");
				}
			}
			if (w.getGoal() == WarGoalType.USURP) {
				Faction defender = FactionManager.getByString(w.getDefenderLeaderId());
				if (defender != null && defender.getHighestTitle() != null) {
					MenuText.add(lore, "menu.war.primary-title",
							"title", MenuText.coloured(defender.getHighestTitle().getName()));
				}
			}
		}
		// A civil war has no counter goal and charges no reparations: the realm settles with itself.
		if (!CivilWarBorderLock.isCivilWar(w)) {
			MenuText.add(lore, "menu.war.counter", "goal", w.getDefenderCounterGoal() == null
					? MenuText.word("menu.none") : w.getDefenderCounterGoal().getDisplayName());
			MenuText.add(lore, "menu.war.reparations");
		}
		m.setLore(lore);
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
		m.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, w.getId());
		i.setItemMeta(m);
		return i;
	}

	private static String phase(CampaignPhase phase) {
		if (phase == null) return MenuText.word("menu.war.phase-invasion");
		return MenuText.word(switch (phase) {
			case INVASION -> "menu.war.phase-invasion";
			case RETAKE -> "menu.war.phase-retake";
			case COUNTER_PUSH -> "menu.war.phase-counter-push";
		});
	}

	private static Object leaderName(String leaderId) {
		if (leaderId == null) return MenuText.word("menu.unknown");
		Faction faction = FactionManager.getByString(leaderId);
		return faction != null ? Texts.name(faction.getName()) : leaderId;
	}

	private static void addWarLawLore(List<String> lore, Faction defender, String lawId, String key) {
		OpenMarketEligibility.ResolvedLaw resolved = OpenMarketEligibility.resolve(defender, lawId);
		if (resolved != null && resolved.law() != null && resolved.law().getName() != null) {
			MenuText.add(lore, key, "law", MenuText.coloured(resolved.law().getName()));
		}
	}
	
	public ItemStack createSecondaryItem(Player p, Participant par, War w, Faction f, boolean subject, boolean called) {
		return createSecondaryItem(p, par, w, f, subject, called, false);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createSecondaryItem(
			Player p,
			Participant par,
			War w,
			Faction f,
			boolean subject,
			boolean called,
			boolean backer) {
		Faction pf = FactionManager.getByLeader(Members.key(p));
		ItemStack i = new ItemStack(f.getBanner());
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.war.nation", "faction", Texts.name(f.getName())));
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
		m.getPersistentDataContainer().set(key, PersistentDataType.STRING, f.getId());
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.war.secondary");
		lore.add(" ");
		if(!subject) {
			MenuText.add(lore, "menu.war.soldiers", "count", f.getMilitary().getManpower(true));
		} else {
			Faction overlord = FactionManager.getByString(RelationManager.getOverlord(f));
			LevyEntry e = overlord.getMilitary().getRegiment("levy").getEntry(f);
			int amount = 0;
			if(e != null) {
				amount = e.getAmount();
			}
			MenuText.add(lore, "menu.war.contributes", "count", amount);
		}
		if(subject) {
			lore.add(" ");
			MenuText.add(lore, "menu.war.subject");
		}
		if (backer) {
			lore.add(" ");
			MenuText.add(lore, "menu.war.backer");
		}
		lore.add(" ");
		if(called) {
			MenuText.add(lore, "menu.war.called");
		} else if(f.getId() != null && w.getCallsToArms().containsKey(f.getId().toLowerCase(java.util.Locale.ROOT))) {
			MenuText.add(lore, "menu.war.call-sent");
		} else {
			MenuText.add(lore, "menu.war.not-called");
			if(pf != null && par.getLeader().getId().equalsIgnoreCase(pf.getId())) {
				MenuText.click(lore, "menu.war.click.call");
			}
		}
		if (w.getGoal() == null && pf != null && w.getSide(pf) != null
				&& w.getSide(f) != null && !w.getSide(pf).equals(w.getSide(f))) {
			lore.add(" ");
			MenuText.click(lore, "menu.war.click.set-goal");
		}
		
		m.setLore(lore);
		i.setItemMeta(m);
		return i;
	}
	
	/** Labels a secondary participant item as a coalition member rather than an ally. */
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack markCoalitionMember(ItemStack item) {
		ItemMeta m = item.getItemMeta();
		List<String> lore = new ArrayList<>(m.getLore());
		lore.addAll(MenuText.lines("menu.war.secondary").size(), MenuText.lines("menu.war.coalition-member"));
		m.setLore(lore);
		item.setItemMeta(m);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createParticipantItem(Player p, Participant par, String type, War w, boolean full, boolean warGoal) {
		Faction pf = FactionManager.getByLeader(Members.key(p));
		Faction f = par.getLeader();
		ItemStack i = new ItemStack(f.getBanner());
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.war.nation", "faction", Texts.name(f.getName())));
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "id");
		m.getPersistentDataContainer().set(key, PersistentDataType.STRING, par.getLeader().getId());
		List<String> lore = new ArrayList<>();
		String role = type.equalsIgnoreCase("main_attacker") ? "menu.war.main-attacker"
				: type.equalsIgnoreCase("main_defender") ? "menu.war.main-defender" : "menu.war.secondary";
		if(par.isCivilWar()) MenuText.add(lore, "menu.war.civil-war", "role", Texts.part(role));
		else MenuText.add(lore, role);
		lore.add(" ");
		Side s = w.getSide(f);
		if(type.equalsIgnoreCase("main_defender")) {
			if(!full && !warGoal) MenuText.add(lore, "menu.war.soldiers", "count", s.getTotalManpower(false));
			else MenuText.add(lore, "menu.war.soldiers", "count", f.getMilitary().getManpower(false));
		} else {
			boolean offensive = true;
			if(par.isCivilWar()) offensive = false;
			if(!full && !warGoal) MenuText.add(lore, "menu.war.soldiers", "count", s.getTotalManpower(offensive));
			else MenuText.add(lore, "menu.war.soldiers", "count", f.getMilitary().getManpower(offensive));
		}
		if(full && !type.equalsIgnoreCase("secondary_participant")) {
			if(par.getAllies().size() > 0 || par.getSubjects().size() > 0 || !par.getBackers().isEmpty() || !par.getCoalitionAllies().isEmpty()) {
				lore.add(" ");
				MenuText.add(lore, "menu.war.others");
				if(par.getAllies().size() > 0) MenuText.add(lore, "menu.war.allies", "count", par.getAllies().size());
				if(!par.getCoalitionAllies().isEmpty()) MenuText.add(lore, "menu.war.coalition", "count", par.getCoalitionAllies().size());
				if(!par.getBackers().isEmpty()) MenuText.add(lore, "menu.war.backers", "count", par.getBackers().size());
				if(par.getSubjects().size() > 0) MenuText.add(lore, "menu.war.subjects", "count", par.getSubjects().size());
				lore.add(" ");
				MenuText.click(lore, "menu.click.view");
			} else {
				lore.add(" ");
				MenuText.add(lore, "menu.war.no-others");
			}
		}
		if (w.getGoal() == null && (full || warGoal)) {
			if(pf != null) {
				Participant pp = w.getParticipant(pf);
				if(pp != null) {
					if(!w.getSide(par).equals(w.getSide(pp))) {
						lore.add(" ");
						MenuText.add(lore, "menu.war.your-goal");
						if(pp.hasWarGoal(f)) {
							MenuText.add(lore, "menu.war.goal-name", "goal", MenuText.coloured(pp.getWarGoal(f).getName()));
						} else {
							MenuText.add(lore, "menu.war.goal-unset");
							if(warGoal) {
								MenuText.click(lore, "menu.war.click.set-goal");
							}
						}
					}
				}
				HashMap<Faction, WarGoal> otherGoals = w.getWarGoalsOn(f);
				otherGoals.remove(pf);
				if(otherGoals.size() > 0) {
					lore.add(" ");
					MenuText.add(lore, "menu.war.other-goals");
					for(Faction g : otherGoals.keySet()) {
						MenuText.add(lore, "menu.war.other-goal", "faction", Texts.name(g.getName()),
								"goal", MenuText.coloured(otherGoals.get(g).getName()));
					}
				}
			}
		}
		m.setLore(lore);
		i.setItemMeta(m);
		return i;
	}

	public List<String> buildMercenaryLore(
			net.tfminecraft.simplefactions.mercenary.contract.MercenaryEngagements.Engagement engagement,
			String marker) {
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "mercenary_defender".equalsIgnoreCase(marker)
				? "menu.war.company-defender" : "menu.war.company-attacker");
		if (engagement == null || engagement.company() == null || engagement.contract() == null) {
			return lore;
		}
		net.tfminecraft.simplefactions.mercenary.company.MercenaryCompany company = engagement.company();
		net.tfminecraft.simplefactions.mercenary.contract.MercenaryContract contract = engagement.contract();
		lore.add(" ");
		if (company.getGuild() != null && company.getGuild().getName() != null) {
			MenuText.add(lore, "menu.war.host", "guild", Texts.name(company.getGuild().getName()));
		}
		MenuText.add(lore, "menu.war.home", "place", Texts.name(
				net.tfminecraft.simplefactions.utils.HomeSettlementNames.of(company.getGuild())));
		MenuText.add(lore, "menu.war.slots", "slots", contract.getSlots());
		MenuText.add(lore, "menu.war.reputation", "reputation", MenuText.coloured(company.getReputationString()));
		MenuText.add(lore, "menu.war.days-left", "days", contract.getDaysRemaining());
		lore.add(" ");
		MenuText.click(lore, "menu.war.click.contract");
		return lore;
	}

	public List<String> buildOverflowOpenerLore(int hiddenCount) {
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.war.more-companies");
		lore.add(" ");
		MenuText.add(lore, "menu.war.more-companies-hidden", "count", Math.max(0, hiddenCount));
		MenuText.click(lore, "menu.click.view");
		return lore;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createMercenaryItem(
			net.tfminecraft.simplefactions.mercenary.contract.MercenaryEngagements.Engagement engagement,
			String marker) {
		net.tfminecraft.simplefactions.mercenary.company.MercenaryCompany company =
				engagement == null ? null : engagement.company();
		org.bukkit.inventory.ItemStack banner = company == null || company.getGuild() == null
				? null : company.getGuild().getBanner();
		ItemStack i = banner == null ? new ItemStack(Material.IRON_SWORD, 1) : banner.clone();
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(company == null ? MenuText.name("menu.war.company-unknown")
				: MenuText.name("menu.war.company", "company", Texts.name(company.getName())));
		m.setLore(buildMercenaryLore(engagement, marker));
		if (engagement != null && engagement.contract() != null) {
			m.getPersistentDataContainer().set(
					net.tfminecraft.simplefactions.keys.Keys.CONTRACT_ID,
					PersistentDataType.STRING,
					engagement.contract().getId());
		}
		i.setItemMeta(m);
		return i;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createOverflowOpener(String sideId, int hiddenCount) {
		ItemStack i = new ItemStack(Material.WRITABLE_BOOK, 1);
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.name("menu.war.more-companies"));
		m.setLore(buildOverflowOpenerLore(hiddenCount));
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "mercenary_overflow");
		m.getPersistentDataContainer().set(key, PersistentDataType.STRING, sideId);
		i.setItemMeta(m);
		return i;
	}
}
