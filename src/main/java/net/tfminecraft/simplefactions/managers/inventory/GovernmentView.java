package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.identity.Members;

import net.tfminecraft.simplefactions.espionage.EspionageService;
import java.util.List;

import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.checkerframework.checker.units.qual.g;

import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.war.civilwar.CivilWarCopy;
import net.tfminecraft.simplefactions.war.civilwar.CivilWarHostMovementRules;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.resolution.CouncilPeaceQueries;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.managers.holder.SFInventoryHolder;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.enums.Rules;
import net.tfminecraft.simplefactions.enums.SFGUI;
import net.tfminecraft.simplefactions.loaders.PoliticalActionLoader;
import net.tfminecraft.simplefactions.government.Council;
import net.tfminecraft.simplefactions.government.Government;
import net.tfminecraft.simplefactions.government.movement.Action;
import net.tfminecraft.simplefactions.government.movement.Movement;
import net.tfminecraft.simplefactions.government.movement.cause.Cause;
import net.tfminecraft.simplefactions.government.movement.PoliticalAction;
import net.tfminecraft.simplefactions.government.proposal.Proposal;
import net.tfminecraft.simplefactions.government.proposal.TaxTarget;
import net.tfminecraft.simplefactions.keys.Keys;
import net.tfminecraft.simplefactions.laws.CanHaveLaw;
import net.tfminecraft.simplefactions.laws.Law;
import net.tfminecraft.simplefactions.laws.LawGroup;

public class GovernmentView {
    public InventoryManager inv;
	
	public GovernmentCreator creator = new GovernmentCreator();
	public LawCreator lawCreator = new LawCreator();

	private static final List<Integer> SLOTS = List.of(
		10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25
	);
	
	public GovernmentView(InventoryManager inv) {
        this.inv = inv;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public void governmentView(Player player, Faction f, Inventory i) {
		if (!EspionageService.canViewExact(player, f)) {
            boolean show = i == null;
            if (show) i = ReportedMenus.open(player, f.getId(), SFGUI.GOVERNMENT_VIEW, 54, MenuText.title("menu.government.title"));
            ReportedMenus.government(i, player, f, inv);
            if (show) player.openInventory(i);
            return;
        }
        boolean open = i == null;
		if(i == null) i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.GOVERNMENT_VIEW), 54, MenuText.title("menu.government.title"));
		i.clear();
		i.setItem(10, creator.createGovernmentItem(player, f));
		i.setItem(11, creator.createStabilityItem(f));
		i.setItem(12, creator.createLegitimacyItem(f));
		i.setItem(13, creator.createCouncilItem(f));
		i.setItem(15, creator.createProposalItem(player, f));
		if(f.hasFactionRule(Rules.CAN_FAVOUR) | f.hasFactionRule(Rules.CAN_REPRESS)) i.setItem(16, creator.createFavourRepressEntryButton());
		i.setItem(24, creator.createProposalListItem(player, f));
		i.setItem(33, creator.createMovementListItem(player, f));
		Government gov = f.getGovernment();
		if(gov.getCouncil().canBeMember(Members.key(player), true, true)) i.setItem(21, creator.createToggleRefuseButton(player, f));
		if(gov.hasElections()) i.setItem(14, creator.createElectionItem(player, f));
		if(gov.getCouncil().canHostSession() && Members.is(player, f.getLeader())) {
			i.setItem(23, creator.createStartCouncilButton(player, f));
		}
		Guild viewer = FactionManager.getGuildByMember(Members.key(player));
		if(viewer != null && gov.canAffectStability(viewer)) {
			i.setItem(28, creator.createStanceItem(f, viewer, viewer.isLeader(player)));
		}
		
		i.setItem(53, inv.createBackButton(SFGUI.GOVERNMENT_VIEW));
        if(open) player.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void councilView(Player player, Faction f, Inventory i) {
        boolean open = i == null;
		if(i == null) i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.COUNCIL_VIEW), 54, MenuText.title("menu.council.title"));
		i.clear();
		int x = 0;
		for(int slot : SLOTS) {
			if(x >= f.getGovernment().getCouncil().getMaxSize()) break;
			i.setItem(slot, creator.createCouncilMemberItem(player, f, x));
			x++;
		}
		i.setItem(53, inv.createBackButton(SFGUI.COUNCIL_VIEW));
        if(open) player.openInventory(i);
	}
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void councilSelect(Player player, Faction f, Inventory i, int slot) {
		int page = i != null && i.getHolder(false) instanceof SFInventoryHolder holder ? holder.getPage() : 0;
		councilSelect(player, f, i, slot, page);
	}

	private void councilSelect(Player player, Faction f, Inventory i, int slot, int page) {
		List<String> members = new java.util.ArrayList<>(f.getMembers());
		Council council = f.getGovernment().getCouncil();
		members.removeAll(council.getMembers());
		members.addAll(f.getVassalMembers());
		members.removeIf(member -> !council.canBeMember(member, true, false));
		page = Math.max(0, Math.min(page, Math.max(0, (members.size() - 1) / 45)));
		boolean open = i == null;
		if(open) i = SimpleFactions.plugin.getServer().createInventory(
				new SFInventoryHolder(f.getId(), SFGUI.COUNCIL_SELECT, page, false, Integer.toString(slot)), 54, MenuText.title("menu.council.select-title"));
		((SFInventoryHolder)i.getHolder(false)).setPage(page);
		i.clear();
		int start = page * 45;
		for(int x = start; x < Math.min(start + 45, members.size()); x++) {
			i.setItem(x - start, creator.createPotentialMemberItem(player, f, members.get(x), slot));
		}
		if(page > 0) i.setItem(45, DefaultCreator.createPreviousPageButton());
		if(start + 45 < members.size()) i.setItem(52, DefaultCreator.createNextPageButton());
		i.setItem(53, inv.createBackButton(SFGUI.COUNCIL_SELECT));
        if(open) player.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void proposalList(Player player, Faction f, Inventory i) {
		boolean open = i == null;
		if(i == null) i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.PROPOSALS), 27, MenuText.title("menu.government.proposals-title"));
		i.clear();
		for(Proposal proposal : f.getGovernment().getCouncil().getProposalHandler().getProposals()) {
			i.addItem(creator.createCurrentProposalItem(player, f, proposal));
		}
		i.setItem(26, inv.createBackButton(SFGUI.PROPOSALS));
		if(open) player.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void proposalView(Player player, Faction f, Inventory i) {
		boolean open = i == null;
		if(i == null) i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.PROPOSAL_VIEW), 9, MenuText.title("menu.government.type-title"));
		i.clear();
		i.setItem(0, creator.createProposalTypeItem("law"));
		i.setItem(1, creator.createProposalTypeItem("tax"));
		if(VehicleFeeView.anyChargeable(f))
			i.setItem(3, creator.createProposalTypeItem("fee"));
		if((!f.getGovernment().canPropose(player) && f.getGovernment().canProposeOrStartMovement(player))
				|| (f.getGovernment().canPropose(player) && CouncilPeaceQueries.isParticipatingInAny(f)))
			i.setItem(2, creator.createProposalTypeItem("political"));
		i.setItem(8, inv.createBackButton(SFGUI.PROPOSAL_VIEW));
		if(open) player.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void politicalProposalView(Player player, Faction f, Inventory i) {
		boolean open = i == null;
		if(i == null) i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.POLITICAL_PROPOSAL_VIEW), 27, MenuText.title("menu.government.political-title"));
		i.clear();
		int x = 0;
		for(Action action : Action.values()) {
			if(action == Action.TAX_CHANGE || action == Action.LAW_CHANGE) continue; //handled by other views
			if(!f.getGovernment().canProposePolitical(player, action)) continue;
			i.setItem(x, creator.createPoliticalProposalTypeItem(player, f, action));
			x++;
		}
		i.setItem(26, inv.createBackButton(SFGUI.POLITICAL_PROPOSAL_VIEW));
		if(open) player.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void warPeaceSelectView(Player player, Faction f, Action action, boolean fromCause, int causeIndex, Inventory i) {
		boolean open = i == null || !(i.getHolder(false) instanceof WarPeaceHolder);
		if (open) {
			i = SimpleFactions.plugin.getServer().createInventory(
					new WarPeaceHolder(player, f, action, fromCause, causeIndex),
					54,
					MenuText.title("menu.government.war-title"));
		}
		i.clear();
		int x = 0;
		for (War war : CouncilPeaceQueries.warsFor(f)) {
			i.setItem(x, creator.createWarPeaceSelectItem(war, action));
			x++;
			if (x >= 53) {
				break;
			}
		}
		i.setItem(53, inv.createBackButton(SFGUI.WAR_PEACE_SELECT));
		if (open) {
			player.openInventory(i);
		}
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void taxProposalView(Player player, Faction f, Inventory i) {
		boolean open = i == null;
		if(i == null) i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.TAX_PROPOSAL_VIEW), 18, MenuText.title("menu.government.tax-title"));
		i.clear();
		int x = 0;
		for(TaxTarget target : TaxTarget.values()) {
			if(!f.getTaxHandler().canCollectTax(target)) continue;
			i.setItem(x, creator.createTaxTypeItem(player, f, target, true));
			x++;
		}
		i.setItem(17, inv.createBackButton(SFGUI.TAX_PROPOSAL_VIEW));
		if(open) player.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void specificTaxProposalView(Player player, Faction f, Inventory i, TaxTarget target) {
		boolean open = i == null;
		if(open) i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.SPECIFIC_TAX_PROPOSAL_VIEW, target.name()), 54, MenuText.title("menu.government.target-title"));
		i.clear();
		int x = 0;
		if(target == TaxTarget.GUILD_ID) {
			for(Guild g : f.getGuildHandler().getGuilds()) {
				if(g.isBase()) continue;
				i.setItem(x, creator.createSpecificTaxItem(player, f, g.getId(), target));
				if(x >= 53) break;
				x++;
			}
		} else if(target == TaxTarget.VASSAL_ID) {
			for(Faction s : RelationManager.getSubjects(f)) {
				i.setItem(x, creator.createSpecificTaxItem(player, f, s.getId(), target));
				if(x >= 53) break;
				x++;
			}
		} else if(target == TaxTarget.TARIFF_ID) {
			for(Faction fac : FactionManager.factions) {
				if(fac.getId().equalsIgnoreCase(f.getId())) continue;
				if(RelationManager.sameRealm(fac, f)) continue;
				if(x >= 53) break;
				i.setItem(x, creator.createSpecificTaxItem(player, f, fac.getId(), target));
				x++;
			}
		}
		i.setItem(53, inv.createBackButton(SFGUI.SPECIFIC_TAX_PROPOSAL_VIEW));
		if(open) player.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void lawProposalView(Player player, Faction f, Inventory i) {
		boolean open = i == null;
		if(open) i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.LAW_PROPOSAL_VIEW), 54, MenuText.title("menu.government.law-group-title"));
		i.clear();
		for(int x = 0; x<f.getLawHandler().getGroupList().size(); x++) {
			LawGroup group = f.getLawHandler().getGroupList().get(x);
			i.setItem(SLOTS.get(x), lawCreator.createLawGroupItem(player, f, group));
		}
		i.setItem(53, inv.createBackButton(SFGUI.LAW_PROPOSAL_VIEW));
		if(open) player.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void lawProposalSelect(Player player, Faction f, LawGroup group, Inventory i) {
		boolean open = i == null;
		if(open) i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.LAW_PROPOSAL_SELECT, group.getId()), 27, MenuText.title("menu.government.law-title"));
		i.clear();
		int slot = 0;
		for(Law law : group.getLaws().values()) {
			i.setItem(slot, lawCreator.createLawItem(player, f, group, law, true));
			slot++;
		}
		i.setItem(26, inv.createBackButton(SFGUI.LAW_PROPOSAL_SELECT));
		if(open) player.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void favourRepressMainView(Player player, Faction f, Inventory i) {
		boolean open = i == null;
		if(i == null) i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.FAVOUR_REPRESS_MAIN), 9, MenuText.title("menu.favour.main-title"));
		i.clear();
		if(f.hasFactionRule(Rules.CAN_FAVOUR)) i.setItem(3, creator.createFavourButton());
		if(f.hasFactionRule(Rules.CAN_REPRESS)) i.setItem(5, creator.createRepressButton());
		i.setItem(8, inv.createBackButton(SFGUI.FAVOUR_REPRESS_MAIN));
		if(open) player.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void favourRepressTypeView(Player player, Faction f, boolean isFavourMode, Inventory i) {
		boolean open = i == null;
		String title = MenuText.title(isFavourMode ? "menu.favour.favour-type-title" : "menu.favour.repress-type-title");
		if(i == null) i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.FAVOUR_REPRESS_TYPE, 0, isFavourMode), 9, title);
		i.clear();
		i.setItem(3, creator.createGuildsTypeButton(isFavourMode));
		i.setItem(5, creator.createVassalsTypeButton(isFavourMode));
		i.setItem(8, inv.createBackButton(SFGUI.FAVOUR_REPRESS_TYPE));
		if(open) player.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void favourRepressSelectView(Player player, Faction f, boolean isFavourMode, boolean isGuilds, Inventory i) {
		boolean open = i == null;
		String title = MenuText.title(isFavourMode ? isGuilds ? "menu.favour.favour-guilds-title" : "menu.favour.favour-vassals-title"
		: isGuilds ? "menu.favour.repress-guilds-title" : "menu.favour.repress-vassals-title");
		if(i == null) i = SimpleFactions.plugin.getServer().createInventory(new SFInventoryHolder(f.getId(), SFGUI.FAVOUR_REPRESS_SELECT, isGuilds ? 1 : 0, isFavourMode), 54, title);
		i.clear();
		
		int slot = 0;
		if(isGuilds) {
			for(Guild guild : f.getGuildHandler().getGuilds()) {
				if(guild.isBase()) continue;
				if(slot >= 53) break;
				i.setItem(slot, creator.createFavourRepressGuildItem(player, f, guild, isFavourMode));
				slot++;
			}
		} else {
			for(Faction vassal : f.getSubjects()) {
				if(slot >= 53) break;
				i.setItem(slot, creator.createFavourRepressVassalItem(player, f, vassal, isFavourMode));
				slot++;
			}
		}
		
		i.setItem(53, inv.createBackButton(SFGUI.FAVOUR_REPRESS_SELECT));
		if(open) player.openInventory(i);
	}

	private static void askForTax(Player p, Object target) {
		Texts.title(p, Texts.part("menu.tax.ask-title"), Texts.part("menu.tax.ask", "target", target), 20, 40, 20);
		Texts.send(p, "menu.tax.ask-chat", "target", target);
	}

	/**
	 * The leader's right-click on an occupied seat of an appointed council. The seat stays empty
	 * (with the usual stability malus for empty seats) until the leader appoints someone.
	 */
	@SuppressWarnings("deprecation")
	private void vacateSeat(Player p, Faction f, Council council, String member, Inventory inventory) {
		if(council.hasSession()) {
			p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
			Texts.send(p, "menu.council.in-session");
			return;
		}
		if(!council.removeMember(member)) return;
		Texts.send(p, "menu.council.vacated", "member", Texts.name(Members.display(member)));
		Members.online(member).ifPresent(removed -> Texts.send(removed, "menu.council.removed",
				"player", Texts.name(Members.name(p)), "faction", Texts.name(f.getName())));
		councilView(p, f, inventory);
		p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void click(InventoryClickEvent e, Inventory inventory, Player p) {
		SFInventoryHolder h = (SFInventoryHolder) inventory.getHolder(false);
		if (h.getType() == SFGUI.GOVERNMENT_VIEW) {
			e.setCancelled(true);
			int slot = e.getSlot();
			ItemStack item = e.getCurrentItem();
			Faction f = FactionManager.getByString(((SFInventoryHolder)e.getInventory().getHolder(false)).getId());
			if (f == null) return;
			if(slot == 28 && item != null && item.getItemMeta() != null) {
				String id = item.getItemMeta().getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
				if(id != null) {
					Guild guild = FactionManager.getGuildByString(id);
					if(guild != null && guild.isLeader(p) && f.getGovernment().canAffectStability(guild)) {
						guild.switchStance();
						governmentView(p, f, inventory);
						p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					}
				}
			} else if(slot == 15) {
				Government gov = f.getGovernment();
				if(!gov.canProposeOrStartMovement(p) || gov.getMovementByMember(Members.key(p)) != null) {
					p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					return;
				}
				proposalView(p, f, null);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			} else if(slot == 21) {
				Government gov = f.getGovernment();
				// Foreign viewers see this menu too; only those offered the button may use it.
				if(!EspionageService.canViewExact(p, f)
						|| !gov.getCouncil().canBeMember(Members.key(p), true, true)) return;
				gov.getCouncil().toggleRefuse(Members.key(p));
				governmentView(p, f, inventory);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			} else if(slot == 24) {
				proposalList(p, f, null);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			} else if(slot == 33) {
				inv.movementListView(p, f, null);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			} else if(slot == 23) {
				if(!f.getGovernment().hasCouncil()) return;
				if(!f.isLeader(Members.key(p)) || !f.getGovernment().getCouncil().canHostSession()) {
					p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					return;
				}
				if(!f.getGovernment().getCouncil().hasEnoughValidVoters()) {
					p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					Texts.send(p, "session.too-few");
					return;
				}
				SimpleFactions.plugin.getSessionManager().newSession(p, f);
				p.closeInventory();
				p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
			} else if(slot == 13) {
				Government gov = f.getGovernment();
				if(!gov.hasCouncil()) return;
				councilView(p, f, null);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			} else if(slot == 16) {
				favourRepressMainView(p, f, null);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			}
		} else if (h.getType() == SFGUI.PROPOSAL_VIEW) {
			e.setCancelled(true);
			int slot = e.getSlot();
			Faction f = FactionManager.getByString(((SFInventoryHolder)e.getInventory().getHolder(false)).getId());
			if (f == null) return;
			if(slot == 0) {
				lawProposalView(p, f, null);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			} else if(slot == 1) {
				taxProposalView(p, f, null);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			} else if(slot == 2) {
				politicalProposalView(p, f, null);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			} else if(slot == 3 && VehicleFeeView.anyChargeable(f)) {
				inv.vehicleFeeView.feeProposalView(p, f, null);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			}
		} else if (h.getType() == SFGUI.TAX_PROPOSAL_VIEW) {
			e.setCancelled(true);
			ItemStack item = e.getCurrentItem();
			ItemMeta meta = item.getItemMeta();
			if(!(inventory.getHolder(false) instanceof SFInventoryHolder)) return;
			SFInventoryHolder holder = (SFInventoryHolder) inventory.getHolder(false);
			Faction f = FactionManager.getByString(holder.getId());
			if(f == null) return;
			String id = meta.getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
			if(id == null) return;
			try {
				TaxTarget target = TaxTarget.valueOf(id);
				if(target == TaxTarget.GUILD_ID) {
					specificTaxProposalView(p, f, null, TaxTarget.GUILD_ID);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					return;
				} else if(target == TaxTarget.VASSAL_ID) {
					specificTaxProposalView(p, f, null, TaxTarget.VASSAL_ID);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					return;
				} else if(target == TaxTarget.TARIFF_ID) {
					specificTaxProposalView(p, f, null, TaxTarget.TARIFF_ID);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					return;
				}
				inv.setChanging(f, p, target, "all");
				askForTax(p, target.getDisplayName());
				p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
				p.closeInventory();
			} catch (Exception ex) {
				// TODO: handle exception
			}
		} else if (h.getType() == SFGUI.SPECIFIC_TAX_PROPOSAL_VIEW) {
			e.setCancelled(true);
			ItemStack item = e.getCurrentItem();
			ItemMeta meta = item.getItemMeta();
			if(!(inventory.getHolder(false) instanceof SFInventoryHolder)) return;
			SFInventoryHolder holder = (SFInventoryHolder) inventory.getHolder(false);
			Faction f = FactionManager.getByString(holder.getId());
			if(f == null) return;
			String id = meta.getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
			if(id == null) return;

			String t = meta.getPersistentDataContainer().get(Keys.SECONDARY_STRING_KEY, PersistentDataType.STRING);
			if(t == null) return;
			TaxTarget target = TaxTarget.valueOf(t);
			String name;
			if(target == TaxTarget.GUILD_ID) {
				Guild guild = FactionManager.getGuildByString(id);
				if(guild == null) return;
				name = guild.getName();
			} else {
				Faction targetFaction = FactionManager.getByString(id);
				if(targetFaction == null) return;
				name = targetFaction.getName();
			}
			inv.setChanging(f, p, target, id);
			askForTax(p, Texts.name(name));
			p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
			p.closeInventory();
		} else if (h.getType() == SFGUI.LAW_PROPOSAL_VIEW) {
			e.setCancelled(true);
			ItemStack item = e.getCurrentItem();
			ItemMeta meta = item.getItemMeta();
			if(!(inventory.getHolder(false) instanceof SFInventoryHolder)) return;
			SFInventoryHolder holder = (SFInventoryHolder) inventory.getHolder(false);
			Faction f = FactionManager.getByString(holder.getId());
			if(f == null) return;
			String id = meta.getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
			if(id == null) return;
			LawGroup group = f.getLawHandler().getGroup(id);
			if(group == null) return;
			lawProposalSelect(p, f, group, null);
			p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
		} else if (h.getType() == SFGUI.LAW_PROPOSAL_SELECT) {
			e.setCancelled(true);
			ItemStack item = e.getCurrentItem();
			ItemMeta meta = item.getItemMeta();
			if(!(inventory.getHolder(false) instanceof SFInventoryHolder)) return;
			SFInventoryHolder holder = (SFInventoryHolder) inventory.getHolder(false);
			Faction f = FactionManager.getByString(holder.getId());
			if(f == null) return;
			String id = meta.getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
			if(id == null) return;
			String group = meta.getPersistentDataContainer().get(Keys.SECONDARY_STRING_KEY, PersistentDataType.STRING);
			if(group == null) return;
			Law law = f.getLawHandler().getLaw(group, id);
			if(law == null) return;
			Reply unavailable = CanHaveLaw.blockReason(f, law);
			if (unavailable != null) {
				p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				unavailable.send(p);
				return;
			}
			Government gov = f.getGovernment();
			double cost = law.getCost()*law.getCompatibility(f.getLawHandler().getGroup(group).getCurrent().getId());
			Proposal proposal = new Proposal(Members.key(p), gov);
			proposal.setLawProposal(law);
			if(!gov.hasCouncil() && f.isLeader(Members.key(p))) {
				if(gov.getPower() < cost) {
					p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					Texts.send(p, "menu.government.too-little-power", "cost", cost, "power", gov.getPower());
					return;
				}
				Texts.send(p, "prompt.rate.applied");
				gov.spendPower(cost);
				proposal.apply(null);
				governmentView(p, f, null);
				p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
				return;
			}
			if(gov.canPropose(p)) {
				if(!gov.canBeProposed(proposal)) {
					p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					return;
				}
				if(gov.getPower() < cost) {
					p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					Texts.send(p, "menu.government.too-little-power", "cost", cost, "power", gov.getPower());
					return;
				}
				gov.propose(proposal);
				gov.spendPower(cost);
				p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
				governmentView(p, f, null);
			} else if(gov.canProposeOrStartMovement(p)) {
				Movement movement = gov.getMovementByMember(Members.key(p));
				if(movement != null) {
					if(!gov.canBeProposed(proposal)) {
						p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
						return;
					}
					movement.createCause(Members.key(p), proposal);
					Texts.send(p, "prompt.rate.added-to-movement");
					p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
					governmentView(p, f, null);
					return;
				}
				if (CivilWarHostMovementRules.blocksHostGuildStart(f, Members.key(p))) {
					p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					CivilWarCopy.ONE_PROVINCE_HOST_GUILD.send(p);
					return;
				}
				gov.startMovement(Members.key(p), proposal);
				Texts.send(p, "prompt.rate.movement-started");
				p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
				governmentView(p, f, null);
			}
		} else if (h.getType() == SFGUI.POLITICAL_PROPOSAL_VIEW) {
			e.setCancelled(true);
			ItemStack item = e.getCurrentItem();
			ItemMeta meta = item.getItemMeta();
			if(!(inventory.getHolder(false) instanceof SFInventoryHolder)) return;
			SFInventoryHolder holder = (SFInventoryHolder) inventory.getHolder(false);
			Faction f = FactionManager.getByString(holder.getId());
			if(f == null) return;
			String actionName = meta.getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
			if(actionName == null) return;
			
			try {
				Action action = Action.valueOf(actionName);
				Government gov = f.getGovernment();
				
				if(!gov.canProposePolitical(p, action)) {
					p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					return;
				}
				if (CouncilPeaceQueries.isWarEndAction(action)) {
					warPeaceSelectView(p, f, action, false, 0, null);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					return;
				}
				
				Proposal proposal = new Proposal(Members.key(p), gov);
				PoliticalAction politicalAction = PoliticalActionLoader.getByAction(action);
				proposal.setPoliticalActionProposal(politicalAction);
				
				if(gov.canProposeOrStartMovement(p)) {
					Movement movement = gov.getMovementByMember(Members.key(p));
					if(movement != null) {
						if(!gov.canBeProposed(proposal)) {
							p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
							return;
						}
						movement.createCause(Members.key(p), proposal);
						Texts.send(p, "prompt.rate.added-to-movement");
						p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
						governmentView(p, f, null);
						return;
					}
					if (CivilWarHostMovementRules.blocksHostGuildStart(f, Members.key(p))) {
						p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
						CivilWarCopy.ONE_PROVINCE_HOST_GUILD.send(p);
						return;
					}
					gov.startMovement(Members.key(p), proposal);
					Texts.send(p, "prompt.rate.movement-started");
					p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
					governmentView(p, f, null);
				} else {
					Texts.send(p, "menu.government.no-movement-for-action");
					p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				}
			} catch (IllegalArgumentException ex) {
				Texts.send(p, "menu.government.invalid-action");
				p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
			}
		} else if (h.getType() == SFGUI.WAR_PEACE_SELECT) {
			e.setCancelled(true);
			ItemStack item = e.getCurrentItem();
			if (item == null) {
				return;
			}
			ItemMeta meta = item.getItemMeta();
			if (meta == null) {
				return;
			}
			String warId = meta.getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
			if (warId == null) {
				return;
			}
			Faction faction = FactionManager.getByString(h.getId());
			if (faction == null) {
				return;
			}
			Action action;
			try {
				action = Action.valueOf(h.getSecondaryId());
			} catch (RuntimeException ex) {
				return;
			}
			submitWarEnd(p, faction, action, warId, h.getFlag(), inventory);
		} else if (h.getType() == SFGUI.PROPOSALS) {
			e.setCancelled(true);
		} else if (h.getType() == SFGUI.COUNCIL_VIEW) {
			e.setCancelled(true);
			int slot = e.getSlot();
			ItemStack item = e.getCurrentItem();
			if(item == null) return;
			Faction f = FactionManager.getByString(((SFInventoryHolder)e.getInventory().getHolder(false)).getId());
			if(f == null) return;
			boolean isLeader = Members.is(p, f.getLeader());
			if(!isLeader) return;
			// Handle council member click for replace/appoint
			ItemMeta meta = item.getItemMeta();
			if(meta == null) return;
			Integer s = meta.getPersistentDataContainer().get(Keys.INT, PersistentDataType.INTEGER);
			if(s == null) return;
			
			Council council = f.getGovernment().getCouncil();
			List<String> members = council.getMembers();
			boolean isOccupied = s < members.size() && members.get(s) != null && !members.get(s).isEmpty();
			boolean isNextEmpty = s == members.size();
			
			if(!isOccupied && !isNextEmpty) {
				p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				Texts.send(p, "menu.council.seats-in-order");
				return;
			}
			
			// Only appointed seats can be vacated; elected and wealth seats refill themselves.
			if(isOccupied && e.isRightClick() && council.getType() == Rules.APPOINTED_COUNCIL) {
				String shown = meta.getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
				// A menu opened before the council changed must not vacate someone else's seat.
				if(!members.get(s).equals(shown)) {
					Texts.send(p, "menu.council.changed");
					councilView(p, f, inventory);
					return;
				}
				vacateSeat(p, f, council, members.get(s), inventory);
				return;
			}
			// No seat changes hands during a session, empty ones included: the next proposal's voters come from the seats.
			if(council.hasSession()) {
				p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				Texts.send(p, "menu.council.in-session");
				return;
			}
			councilSelect(p, f, null, s);
			p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
		} else if (h.getType() == SFGUI.COUNCIL_SELECT) {
			e.setCancelled(true);
			ItemStack item = e.getCurrentItem();
			if(item == null) return;
			Faction f = FactionManager.getByString(((SFInventoryHolder)e.getInventory().getHolder(false)).getId());
			if(f == null) return;
			boolean isLeader = Members.is(p, f.getLeader());
			if(!isLeader) return;
			if(e.getSlot() == 45 || e.getSlot() == 52) {
				int seat = Integer.parseInt(h.getSecondaryId());
				councilSelect(p, f, null, seat, h.getPage() + (e.getSlot() == 45 ? -1 : 1));
				return;
			}
			// Handle council member click for replace/appoint
			ItemMeta meta = item.getItemMeta();
			if(meta == null) return;
			String member = meta.getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
			if(member == null) return;
			Integer s = meta.getPersistentDataContainer().get(Keys.INT, PersistentDataType.INTEGER);
			if(s == null) return;
			Council council = f.getGovernment().getCouncil();
			
			// Verify slot can be appointed/modified
			if(!council.canBeMember(member, true, false)) return;
			List<String> members = council.getMembers();
			boolean isOccupied = s < members.size() && members.get(s) != null && !members.get(s).isEmpty();
			boolean isNextEmpty = s == members.size();
			
			if(!isOccupied && !isNextEmpty) {
				p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				Texts.send(p, "menu.council.seats-in-order");
				return;
			}
			
			if(council.hasSession()) {
				p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				Texts.send(p, "menu.council.in-session");
				return;
			}
			if(isOccupied) {
				council.replaceMember(s, member);
			} else {
				council.addMember(member);
			}
			councilView(p, f, null);
			p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
		} else if (h.getType() == SFGUI.FAVOUR_REPRESS_MAIN) {
			e.setCancelled(true);
			int slot = e.getSlot();
			Faction f = FactionManager.getByString(h.getId());
			if(f == null) return;
			
			if(slot == 3) { // Favour button
				favourRepressTypeView(p, f, true, null);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			} else if(slot == 5) { // Repress button
				favourRepressTypeView(p, f, false, null);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			}
		} else if (h.getType() == SFGUI.FAVOUR_REPRESS_TYPE) {
			e.setCancelled(true);
			int slot = e.getSlot();
			Faction f = FactionManager.getByString(h.getId());
			if(f == null) return;
			boolean isFavourMode = h.getFlag();
			
			if(slot == 3) { // Guilds button
				favourRepressSelectView(p, f, isFavourMode, true, null);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			} else if(slot == 5) { // Vassals button
				favourRepressSelectView(p, f, isFavourMode, false, null);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			}
		} else if (h.getType() == SFGUI.FAVOUR_REPRESS_SELECT) {
			e.setCancelled(true);
			ItemStack item = e.getCurrentItem();
			if(item == null) return;
			ItemMeta meta = item.getItemMeta();
			if(meta == null) return;
			
			Faction f = FactionManager.getByString(h.getId());
			if(f == null) return;

			if(!f.isLeader(Members.key(p))) return;
			
			String id = meta.getPersistentDataContainer().get(Keys.STRING_KEY, PersistentDataType.STRING);
			if(id == null) return;
			
			boolean isFavourMode = h.getFlag();
			boolean isGuilds = h.getPage() == 1;
			Government gov = f.getGovernment();
			
			if(isGuilds) {
				Guild guild = FactionManager.getGuildByString(id);
				if(guild == null || guild.getFaction() != f || guild.isBase()) return;
				
				if(isFavourMode) {
					if(gov.canFavour(guild)) {
						gov.toggleFavour(guild);
						favourRepressSelectView(p, f, isFavourMode, isGuilds, inventory);
						p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					} else {
						p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					}
				} else {
					if(gov.canRepress(guild)) {
						gov.toggleRepress(guild);
						favourRepressSelectView(p, f, isFavourMode, isGuilds, inventory);
						p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					} else {
						p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					}
				}
			} else {
				Faction vassal = FactionManager.getByString(id);
				if(vassal == null || !f.getSubjects().contains(vassal)) return;
				Guild mainGuild = vassal.getOrCreateMainGuild();
				
				if(isFavourMode) {
					if(gov.canFavour(mainGuild)) {
						gov.toggleFavour(mainGuild);
						favourRepressSelectView(p, f, isFavourMode, isGuilds, inventory);
						p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					} else {
						p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					}
				} else {
					if(gov.canRepress(mainGuild)) {
						gov.toggleRepress(mainGuild);
						favourRepressSelectView(p, f, isFavourMode, isGuilds, inventory);
						p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					} else {
						p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					}
				}
			}
		}
	}

	private static final class WarPeaceHolder extends SFInventoryHolder {
		private final Movement movement;
		private final Cause cause;

		WarPeaceHolder(Player player, Faction faction, Action action, boolean fromCause, int index) {
			super(faction.getId(), SFGUI.WAR_PEACE_SELECT, index, fromCause, action.name());
			movement = fromCause ? faction.getGovernment().getMovementByMember(Members.key(player)) : null;
			cause = movement != null && index >= 0 && index < movement.getCauses().size()
					? movement.getCauses().get(index) : null;
		}
	}

	public Cause displayedWarPeaceCause(Player player, Faction faction, Inventory inventory) {
		if (!(inventory.getHolder(false) instanceof WarPeaceHolder holder) || holder.cause == null
				|| faction.getGovernment().getMovementByMember(Members.key(player)) != holder.movement
				|| !holder.movement.getCauses().contains(holder.cause)) return null;
		return holder.cause;
	}

	private void submitWarEnd(Player p, Faction f, Action action, String warId, boolean fromCause, Inventory inventory) {
		Government gov = f.getGovernment();
		if (!gov.canProposePolitical(p, action) && !fromCause) {
			p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
			return;
		}
		if (!CouncilPeaceQueries.isValidTarget(f, warId)) {
			p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
			Texts.send(p, "menu.government.war-gone");
			return;
		}
		if (fromCause) {
			Cause cause = displayedWarPeaceCause(p, f, inventory);
			if (cause == null) {
				p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				return;
			}
			Movement movement = cause.getMovement();
			if (!cause.hasLeader() || !Members.is(p, cause.getLeader())) {
				p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				return;
			}
			cause.getProposal().setTarget(warId);
			inv.movementView.causeView(p, f, movement, cause, null);
			p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
			return;
		}
		Proposal proposal = new Proposal(Members.key(p), gov);
		PoliticalAction politicalAction = PoliticalActionLoader.getByAction(action);
		proposal.setPoliticalActionProposal(politicalAction);
		proposal.setTarget(warId);
		if (!gov.hasCouncil() && f.isLeader(Members.key(p))) {
			proposal.apply(null);
			Texts.send(p, "prompt.rate.applied");
			governmentView(p, f, null);
			p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
			return;
		}
		if (gov.canPropose(p)) {
			if (!gov.canBeProposed(proposal)) {
				p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				return;
			}
			gov.propose(proposal);
			governmentView(p, f, null);
			p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
			return;
		}
		if (gov.canProposeOrStartMovement(p)) {
			Movement movement = gov.getMovementByMember(Members.key(p));
			if (movement != null) {
				if (!gov.canBeProposed(proposal)) {
					p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
					return;
				}
				movement.createCause(Members.key(p), proposal);
				Texts.send(p, "prompt.rate.added-to-movement");
				p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
				governmentView(p, f, null);
				return;
			}
			if (CivilWarHostMovementRules.blocksHostGuildStart(f, Members.key(p))) {
				p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				CivilWarCopy.ONE_PROVINCE_HOST_GUILD.send(p);
				return;
			}
			gov.startMovement(Members.key(p), proposal);
			Texts.send(p, "prompt.rate.movement-started");
			p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
			governmentView(p, f, null);
			return;
		}
		Texts.send(p, "menu.government.no-movement-for-action");
		p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
	}
}
