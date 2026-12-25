package net.tfminecraft.simplefactions.managers;

import net.tfminecraft.simplefactions.war.wounds.WarWounds;
import net.tfminecraft.simplefactions.identity.Members;

import net.tfminecraft.simplefactions.espionage.EspionageAccess;
import net.tfminecraft.simplefactions.managers.inventory.EspionageView;

import net.tfminecraft.simplefactions.war.civilwar.CivilWarCopy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

import net.kyori.adventure.text.Component;

import net.tfminecraft.simplefactions.army.Regiment;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.income.GuildDonation;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.guild.loans.Loan;
import net.tfminecraft.simplefactions.managers.holder.CampaignInventoryHolder;
import net.tfminecraft.simplefactions.managers.holder.CampaignRaidLaunchHolder;
import net.tfminecraft.simplefactions.managers.holder.CoalitionHolder;
import net.tfminecraft.simplefactions.managers.holder.ConfirmHolder;
import net.tfminecraft.simplefactions.managers.holder.DeclareWarHolder;
import net.tfminecraft.simplefactions.managers.inventory.BranchIncomePreviewService;
import net.tfminecraft.simplefactions.managers.inventory.CoalitionView;
import net.tfminecraft.simplefactions.managers.holder.SFCombinedInventoryHolder;
import net.tfminecraft.simplefactions.managers.holder.SFInventoryHolder;
import net.tfminecraft.simplefactions.managers.holder.WarInventoryHolder;
import net.tfminecraft.simplefactions.managers.inventory.CampaignInstallationPickView;
import net.tfminecraft.simplefactions.managers.inventory.CampaignRaidLaunchView;
import net.tfminecraft.simplefactions.managers.inventory.CampaignView;
import net.tfminecraft.simplefactions.managers.inventory.AvailabilityView;
import net.tfminecraft.simplefactions.managers.inventory.CompanyView;
import net.tfminecraft.simplefactions.managers.inventory.QueueCancelPayload;
import net.tfminecraft.simplefactions.managers.inventory.ContractView;
import net.tfminecraft.simplefactions.managers.inventory.MercenaryMarketView;
import net.tfminecraft.simplefactions.managers.inventory.DeclareWarView;
import net.tfminecraft.simplefactions.managers.inventory.DividendChange;
import net.tfminecraft.simplefactions.managers.inventory.DonationChange;
import net.tfminecraft.simplefactions.managers.inventory.ElectionView;
import net.tfminecraft.simplefactions.managers.inventory.FactionView;
import net.tfminecraft.simplefactions.managers.inventory.GovernmentView;
import net.tfminecraft.simplefactions.managers.inventory.GuildView;
import net.tfminecraft.simplefactions.managers.inventory.InstallationView;
import net.tfminecraft.simplefactions.managers.inventory.InventoryUpdater;
import net.tfminecraft.simplefactions.managers.inventory.LawView;
import net.tfminecraft.simplefactions.managers.inventory.LoanPayment;
import net.tfminecraft.simplefactions.managers.inventory.LoanView;
import net.tfminecraft.simplefactions.managers.inventory.MilitaryView;
import net.tfminecraft.simplefactions.managers.inventory.MovementView;
import net.tfminecraft.simplefactions.managers.inventory.PlayerLedgerView;
import net.tfminecraft.simplefactions.managers.inventory.RelationView;
import net.tfminecraft.simplefactions.managers.inventory.SlotChangePrompt;
import net.tfminecraft.simplefactions.managers.inventory.TaxChange;
import net.tfminecraft.simplefactions.managers.inventory.TaxView;
import net.tfminecraft.simplefactions.managers.inventory.TierTitleView;
import net.tfminecraft.simplefactions.managers.inventory.WarView;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.mercenary.MercenaryResult;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompany;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompanyService;
import net.tfminecraft.simplefactions.mercenary.contract.MercenaryContract;
import net.tfminecraft.simplefactions.mercenary.contract.SlotReservations;
import net.tfminecraft.simplefactions.war.battle.campaign.warband.BattleWarbandRetreatService.ConfirmHandler;
import net.tfminecraft.simplefactions.war.battle.ui.BattleMenuHolder;
import net.tfminecraft.simplefactions.war.stats.BattleStatsMenu;
import net.tfminecraft.simplefactions.objects.Bank;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.handler.TaxHandler;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.tiers.Tier;
import net.tfminecraft.simplefactions.war.core.Participant;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.declare.WarDeclareRequest;
import net.tfminecraft.simplefactions.war.campaign.progression.WhitePeaceService;
import net.tfminecraft.simplefactions.enums.SFGUI;
import net.tfminecraft.simplefactions.installation.handler.ConstructResult;
import net.tfminecraft.simplefactions.government.Government;
import net.tfminecraft.simplefactions.government.movement.Movement;
import net.tfminecraft.simplefactions.government.movement.cause.Cause;
import net.tfminecraft.simplefactions.government.proposal.Proposal;
import net.tfminecraft.simplefactions.government.proposal.FeeChange;
import net.tfminecraft.simplefactions.government.proposal.FeeKind;
import net.tfminecraft.simplefactions.government.proposal.TaxLawChange;
import net.tfminecraft.simplefactions.managers.inventory.FeeRateInput;
import net.tfminecraft.simplefactions.managers.inventory.VehicleFeeView;
import net.tfminecraft.simplefactions.objects.handler.VehicleFeeHandler;
import net.tfminecraft.simplefactions.government.proposal.TaxTarget;
import net.tfminecraft.simplefactions.keys.Keys;
import net.tfminecraft.tlibs.character.CharacterSession;

public class InventoryManager implements Listener{
	public HashMap<Player, Faction> confirming = new HashMap<>();
	public HashMap<Player, WarDeclareRequest> pendingWarDeclares = new HashMap<>();
	/** Raw company name awaiting the founding confirmation, keyed by the guild leader. */
	public HashMap<Player, String> pendingCompanyFounds = new HashMap<>();
	public HashMap<Player, Integer> campaignConfirmWar = new HashMap<>();
	public HashMap<Player, Boolean> installationConfirmFromCommand = new HashMap<>();
	public HashMap<Player, TaxChange> taxChange = new HashMap<>();
	public HashMap<Player, FeeRateInput> feeChange = new HashMap<>();
	public HashMap<Player, LoanPayment> loanPayments = new HashMap<>();
	public HashMap<Player, DividendChange> dividendChange = new HashMap<>();
	public HashMap<Player, DonationChange> donationChange = new HashMap<>();
	public HashMap<Player, SlotChangePrompt> slotChanges = new HashMap<>();
	/** The character session each open menu belongs to, by account. */
	private final Map<UUID, Optional<CharacterSession>> menuSessions = new HashMap<>();
	

	InventoryUpdater updater = new InventoryUpdater(this);
	
	public InventoryUpdater getUpdater() {
		return updater;
	}

	public void start() {
		guildView.setProvinceManager(
			SimpleFactions.getInstance().getProvinceManager()
		);
		new BukkitRunnable() {
			@SuppressWarnings("unchecked")
			@Override
			public void run() {
				for(Map.Entry<Player, TaxChange> entry : ((HashMap<Player, TaxChange>) taxChange.clone()).entrySet()) {
					if(entry.getValue().tick()) {
						taxChange.remove(entry.getKey());
						Texts.send(entry.getKey(), "prompt.tax.timed-out");
					}
				}
				for(Map.Entry<Player, FeeRateInput> entry : ((HashMap<Player, FeeRateInput>) feeChange.clone()).entrySet()) {
					if(entry.getValue().tick()) {
						feeChange.remove(entry.getKey());
						Texts.send(entry.getKey(), "prompt.fee.timed-out");
					}
				}
				for(Map.Entry<Player, LoanPayment> entry : ((HashMap<Player, LoanPayment>) loanPayments.clone()).entrySet()) {
					if(entry.getValue().tick()) {
						loanPayments.remove(entry.getKey());
						Texts.send(entry.getKey(), "prompt.loan.timed-out");
					}
				}
				for(Map.Entry<Player, DividendChange> entry : ((HashMap<Player, DividendChange>) dividendChange.clone()).entrySet()) {
					if(entry.getValue().tick()) {
						dividendChange.remove(entry.getKey());
						Texts.send(entry.getKey(), "prompt.dividend.timed-out");
					}
				}
				for(Map.Entry<Player, DonationChange> entry : ((HashMap<Player, DonationChange>) donationChange.clone()).entrySet()) {
					if(entry.getValue().tick()) {
						donationChange.remove(entry.getKey());
						Texts.send(entry.getKey(), "prompt.donation.timed-out");
					}
				}
				for(Map.Entry<Player, SlotChangePrompt> entry : ((HashMap<Player, SlotChangePrompt>) slotChanges.clone()).entrySet()) {
					if(entry.getValue().tick()) {
						slotChanges.remove(entry.getKey());
						Texts.send(entry.getKey(), "prompt.slots.cancelled");
					}
				}
			}
		}.runTaskTimer(SimpleFactions.plugin, 0, 20L);
	}
	
	/*
	 * This is not an ideal way to set up anything, however,
	 * this used to all be in one file which was 2000 lines
	 * so its a bit better albeit overly complicated!
	 */
	
	///WAAAAR
	public WarView warView = new WarView(this);
	public CampaignView campaignView = new CampaignView(this);
	public AvailabilityView availabilityView = new AvailabilityView(this);

	public CampaignInstallationPickView campaignInstallationPickView = new CampaignInstallationPickView(this);
	public CampaignRaidLaunchView campaignRaidLaunchView = new CampaignRaidLaunchView(this);
	public DeclareWarView declareWarView = new DeclareWarView(this);
	public CoalitionView coalitionView = new CoalitionView(this);

	public void warList(Player player) {
		warView.warList(player);
	}

	public void warList(Player player, Inventory i) {
		warView.warList(player, i);
	}

	public void populateWarList(Inventory i) {
		warView.populateWarList(i);
	}
	
	public void warView(Inventory i, Player player, War w, boolean open) {
		warView.warView(i, player, w, open);
	}
	
	public void warDemandsView(Player player, War w) {
		warView.demandsView(player, w);
	}

	public void participantView(Inventory i, Player player, War w, Participant p, boolean open) {
		warView.participantView(i, player, w, p, open); 
	}

	public void openCampaignView(Player player, War war) {
		if (war == null || !war.isActive()) {
			Texts.send(player, "raid.no-war");
			return;
		}
		WhitePeaceService.recalculateProposals(war);
		WarManager.persist(war);
		campaignView.campaignView(player, war, true);
	}

	/** The war's "When can you fight?" grid; the reminders' [Vote in game] opens it. */
	public void openAvailability(Player player, War war) {
		availabilityView.open(player, war);
	}

	/** The installation choices for a faction's leader; the installation warnings' [Choose installations] opens it. */
	public void openInstallationPicks(Player player, War war, Faction faction) {
		campaignInstallationPickView.open(player, war, faction);
	}

	public void openDeclareWarGoalPicker(Player player, Faction attacker, Faction defender) {
		declareWarView.openGoalPicker(player, attacker, defender);
	}
	
	//Factions
	public FactionView factionView = new FactionView(this);
	public void factionList(Player player) {
		factionView.factionList(player);
	}
	public void factionView(Player player, Faction f) {
		factionView.factionView(player, f);
	}

	//Guilds
	public GuildView guildView = new GuildView(this);
	public PlayerLedgerView playerLedgerView = new PlayerLedgerView(this);
	public void guildList(Player player) {
		guildView.guildList(player);
	}
	public void guildView(Player player, Guild guild) {
		guildView.guildView(player, guild);
	}
	public void guildView(Player player, Guild guild, Inventory i) {
		guildView.guildView(player, guild, i);
	}
	public void upgradeView(Player player, Guild guild) {
		guildView.upgradeView(player, guild);
	}
	public void upgradeView(Player player, Guild guild, Inventory i) {
		guildView.upgradeView(player, guild, i);
	}
	public void ledgerView(Player p, Guild guild, Inventory i) {
		guildView.ledgerView(p, guild, i);
	}

	//Mercenary companies
	public CompanyView companyView = new CompanyView(this);
	public void companyView(Player player, Guild guild) {
		companyView.companyView(player, guild);
	}
	public void companyView(Player player, Guild guild, Inventory i) {
		companyView.companyView(player, guild, i);
	}
	public void companySlotsView(Player player, Guild guild, Inventory i) {
		companyView.slotsView(player, guild, i);
	}
	public void companyRosterView(Player player, Guild guild, Inventory i) {
		companyView.rosterView(player, guild, i);
	}
	public void companyUpgradeView(Player player, Guild guild, Inventory i) {
		companyView.companyUpgradeView(player, guild, i);
	}

	//Mercenary contracts
	public ContractView contractView = new ContractView(this);
	public void contractListView(Player player, Guild guild) {
		contractView.listView(player, guild);
	}
	public void contractListView(Player player, Guild guild, Inventory i) {
		contractView.listView(player, guild, i);
	}
	public void contractDetailView(Player player, Guild guild, String contractId) {
		contractView.detailView(player, guild, contractId);
	}
	public void contractDetailView(Player player, Guild guild, Inventory i, String contractId) {
		contractView.detailView(player, guild, i, contractId);
	}

	public MercenaryMarketView mercenaryMarketView = new MercenaryMarketView(this);
	public void mercenaryMarketList(Player player) {
		mercenaryMarketView.marketList(player);
	}
	public void mercenaryMarketList(Player player, Inventory i) {
		mercenaryMarketView.marketList(player, i);
	}

	//Laws
	public LawView lawView = new LawView(this);
	public void lawView(Player player, Faction f, Inventory i) {
		lawView.lawView(player, f, i);
	}

	//Government
	public GovernmentView governmentView = new GovernmentView(this);
	public VehicleFeeView vehicleFeeView = new VehicleFeeView(this);
	public void governmentView(Player player, Faction f, Inventory i) {
		governmentView.governmentView(player, f, i);
	}
	public void proposalView(Player player, Faction f, Inventory i) {
		governmentView.proposalView(player, f, i);
	}
	
	//Movements
	public MovementView movementView = new MovementView(this);
	public void movementView(Player player, Faction f, net.tfminecraft.simplefactions.government.movement.Movement movement, Inventory i) {
		movementView.movementView(player, f, movement, i);
	}
	public void movementListView(Player player, Faction f, Inventory i) {
		movementView.movementListView(player, f, i);
	}
	public void causesView(Player player, Faction f, net.tfminecraft.simplefactions.government.movement.Movement movement, Inventory i) {
		movementView.causesView(player, f, movement, i);
	}
	public void causeView(Player player, Faction f, net.tfminecraft.simplefactions.government.movement.Movement movement, net.tfminecraft.simplefactions.government.movement.cause.Cause cause, Inventory i) {
		movementView.causeView(player, f, movement, cause, i);
	}
	
	//Tiers
	public TierTitleView tierTitleView = new TierTitleView(this);
	
	public void tierView(Inventory i, Player player, Faction f, boolean open) {
		tierTitleView.tierView(i, player, f, open);
	}
	public void titleView(Inventory i, Player player, Faction f, boolean open) {
		tierTitleView.titleView(i, player, f, open);
	}
	public void titleTypeView(Inventory i, Player player, Faction f, Tier tier, boolean open, int page) {
		tierTitleView.titleTypeView(i, player, f, tier, open, page);
	}
	
	//Military
	public MilitaryView militaryView = new MilitaryView(this);
	
	public void militaryView(Inventory i, Player player, Faction f, boolean open) {
		militaryView.militaryView(i, player, f, open);
	}

	//Installations
	public InstallationView installationView = new InstallationView(this);

	public void installationsView(Inventory i, Player player, Faction f, boolean open) {
		installationView.installationsView(i, player, f, open);
	}

	public void installationDetailView(Player player, Faction f, String id) {
		installationView.installationDetailView(player, f, id);
	}

	public void installationDetailView(Player player, Faction f, String id, Inventory i) {
		installationView.installationDetailView(player, f, id, i);
	}
	
	//Relations
	
	public RelationView relationView = new RelationView(this);
	
	public void diplomacyView(Inventory i, Player player, Faction f, boolean open) {
		relationView.diplomacyView(i, player, f, open);
	}
	public void diplomacyListView(Inventory i, Player player, Faction f, boolean open) {
		relationView.diplomacyListView(i, player, f, open);
	}
	public void attitudeView(Inventory i, Player player, Faction f, boolean open) {
		relationView.attitudeView(i, player, f, open);
	}
	public void relationView(Inventory i, Player player, Faction f, boolean open) {
		relationView.relationView(i, player, f, open);
	}

	//Election
	public ElectionView electionView = new ElectionView(this);

	public void electionView(Player p, Faction f) {
		electionView.electionView(p, f);
	}

	//Tax
	public TaxView taxView = new TaxView(this);

	public void taxView(Player p, Faction f) {
		taxView.taxView(p, f);
	}

	//Loans
	public LoanView loanView = new LoanView(this);

	public void loanMainView(Player p, Guild guild) {
		loanView.loanMainView(p, guild);
	}

	public void loanMainView(Player p, Guild guild, Inventory i) {
		loanView.loanMainView(p, guild, i);
	}

	public void loansGivenView(Player p, Guild guild) {
		loanView.loansGivenView(p, guild);
	}

	public void loansGivenView(Player p, Guild guild, Inventory i) {
		loanView.loansGivenView(p, guild, i);
	}

	public void loansTakenView(Player p, Guild guild) {
		loanView.loansTakenView(p, guild);
	}

	public void loansTakenView(Player p, Guild guild, Inventory i) {
		loanView.loansTakenView(p, guild, i);
	}

	public void loanDetailView(Player p, Guild guild, Loan loan, boolean isTaken, Inventory i) {
		loanView.loanDetailView(p, guild, loan, isTaken, i);
	}

	public boolean chatTrigger(Player p) {
		return taxChange.containsKey(p) || feeChange.containsKey(p) || loanPayments.containsKey(p) || dividendChange.containsKey(p)
				|| donationChange.containsKey(p) || slotChanges.containsKey(p);
	}

	public void setChanging(Faction faction, Player p, TaxTarget target, String id) {
		taxChange.put(p, new TaxChange(faction, target, id));
	}

	public void setChangingFee(Faction faction, Player p, FeeKind kind, String vehicleTypeId) {
		feeChange.put(p, new FeeRateInput(faction, kind, vehicleTypeId));
	}

	public boolean isPayingLoan(Player p) {
		return loanPayments.containsKey(p);
	}

	public void setPayingLoan(Player p, Loan loan) {
		Guild guild = FactionManager.getGuildByLeader(Members.key(p));;
		if(guild == null) return;
		loanPayments.put(p, new LoanPayment(guild, loan, p));
		p.closeInventory();
		Texts.send(p, "prompt.loan.ask", "bank", String.format("%.2f", loan.getBorrower().getBank().getWealth()),
				"owed", String.format("%.2f", loan.getTotalOwed()));
	}

	public void setChangingDonation(Player p, Guild guild) {
		if (guild == null || p == null || guild.isBase()) {
			return;
		}
		donationChange.put(p, new DonationChange(guild));
		p.closeInventory();
		double sent = guild.getDonationAmount();
		Texts.send(p, "prompt.donation.ask", "amount", String.format("%.2f", sent));
		Texts.send(p, "prompt.donation.fee", "fee", Formatter.formatMoney(GuildDonation.fee(100)),
				"cost", Formatter.formatMoney(GuildDonation.cost(100)));
	}

	public void setChangingDividend(Player p, Guild guild) {
		if (guild == null || p == null) {
			return;
		}
		dividendChange.put(p, new DividendChange(guild));
		p.closeInventory();
		Texts.send(p, "prompt.dividend.ask", "percent", String.format("%.2f", guild.getDividendPercent()));
	}

	// Retain Bukkit chat-event ordering and String message semantics for existing integrations.
	@SuppressWarnings("deprecation")
	@EventHandler
	public void setRate(AsyncPlayerChatEvent e) {
		Player p = e.getPlayer();
		if(!chatTrigger(p)) return;
		e.setCancelled(true);
		new BukkitRunnable() {
			@Override
			public void run() {
				if(taxChange.containsKey(p)) taxChat(p, e);;
				if(feeChange.containsKey(p)) feeChat(p, e);
				if(loanPayments.containsKey(p)) loanPaymentChat(p, e);
				if(dividendChange.containsKey(p)) dividendChat(p, e);
				if(donationChange.containsKey(p)) donationChat(p, e);
				if(slotChanges.containsKey(p)) slotChat(p, e);
			}
		}.runTask(SimpleFactions.plugin);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons. Retain Bukkit chat-event ordering and String message semantics for existing integrations.
	@SuppressWarnings("deprecation")
	public void taxChat(Player p, AsyncPlayerChatEvent e) {
		Faction f = taxChange.get(p).getFaction();
		if(f == null) {
			taxChange.remove(p);
			return;
		}
		if(e.getMessage().equalsIgnoreCase("cancel")) {
			Texts.send(p, "prompt.tax.cancelled");
			taxChange.remove(p);
			governmentView.governmentView(p, f, null);
			return;
		}
		TaxChange change = taxChange.get(p);
		double amount = 0;
		try {
			amount = Double.parseDouble(e.getMessage());
			if (!Double.isFinite(amount)) throw new NumberFormatException("Amount must be finite");
		} catch (Exception ex) {
			Texts.send(p, "prompt.tax.not-a-number");
			Texts.send(p, "prompt.how-to-cancel");
			return;
		}
		amount = Math.round(amount*100.0)/100.0;
		amount = Math.min(100.0, amount);
		TaxHandler handler = f.getTaxHandler();
		if(amount > handler.getMax(change.getTarget())) {
			Texts.send(p, "prompt.tax.too-high", "tax", change.getTarget().getDisplayName(),
					"percent", handler.getMax(change.getTarget()));
			Texts.send(p, "prompt.how-to-cancel");
			return;
		} else if(amount < handler.getMin(change.getTarget())) {
			Texts.send(p, "prompt.tax.too-low", "tax", change.getTarget().getDisplayName(),
					"percent", handler.getMin(change.getTarget()));
			Texts.send(p, "prompt.how-to-cancel");
			return;
		}
		Proposal proposal = new Proposal(Members.key(p), f.getGovernment());
		TaxLawChange tax = new TaxLawChange(change.getTarget(), change.getId(), amount);
		proposal.setTaxProposal(tax);
		taxChange.remove(p);
		submitRateProposal(p, f, proposal);
	}

	/**
	 * Applies a tax or fee change straight away for a leader with no council, otherwise
	 * proposes it to the council or adds it to the player's movement.
	 */
	private void submitRateProposal(Player p, Faction f, Proposal proposal) {
		Government gov = f.getGovernment();
		if(!gov.hasCouncil() && f.isLeader(Members.key(p))) {
			Texts.send(p, "prompt.rate.applied");
			proposal.apply(null);
			p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
			governmentView.governmentView(p, f, null);
			return;
		}
		if(!gov.canBeProposed(proposal)) {
			Texts.send(p, "prompt.rate.already-proposed");
			return;
		}
		if(gov.canPropose(p)) {
			gov.propose(proposal);
			Texts.title(p, Component.empty(), Texts.part("prompt.rate.proposed"), 20, 80, 20);
			p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
		} else if(gov.canProposeOrStartMovement(p)) {
			Movement movement = gov.getMovementByMember(Members.key(p));
			if(movement != null) {
				movement.createCause(Members.key(p), proposal);
				Texts.send(p, "prompt.rate.added-to-movement");
				p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
				governmentView(p, f, null);
				return;
			}
			if (net.tfminecraft.simplefactions.war.civilwar.CivilWarHostMovementRules.blocksHostGuildStart(f, Members.key(p))) {
				p.playSound(p, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
				net.tfminecraft.simplefactions.war.civilwar.CivilWarCopy.ONE_PROVINCE_HOST_GUILD.send(p);
				return;
			}
			gov.startMovement(Members.key(p), proposal);
			Texts.title(p, Component.empty(), Texts.part("prompt.rate.movement-started-title"), 20, 80, 20);
			p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
			Texts.send(p, "prompt.rate.movement-started");
		} else {
			Texts.send(p, "prompt.rate.not-allowed");
			return;
		}
		governmentView.governmentView(p, f, null);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons. Retain Bukkit chat-event ordering and String message semantics for existing integrations.
	@SuppressWarnings("deprecation")
	public void feeChat(Player p, AsyncPlayerChatEvent e) {
		FeeRateInput change = feeChange.get(p);
		Faction f = change.getFaction();
		if(f == null) {
			feeChange.remove(p);
			return;
		}
		if(e.getMessage().equalsIgnoreCase("cancel")) {
			Texts.send(p, "prompt.fee.cancelled");
			feeChange.remove(p);
			governmentView.governmentView(p, f, null);
			return;
		}
		FeeKind kind = change.getKind();
		double amount;
		try {
			amount = Double.parseDouble(e.getMessage());
			if (!Double.isFinite(amount)) throw new NumberFormatException("Amount must be finite");
		} catch (Exception ex) {
			Texts.send(p, kind.isPercent() ? "prompt.fee.not-a-percentage" : "prompt.fee.not-a-multiple");
			Texts.send(p, "prompt.how-to-cancel");
			return;
		}
		amount = Math.round(amount*100.0)/100.0;
		VehicleFeeHandler handler = f.getVehicleFeeHandler();
		if(amount > handler.getMax(kind)) {
			Texts.send(p, "prompt.fee.too-high", "fee", kind.getDisplayName(), "rate", kind.formatRate(handler.getMax(kind)));
			Texts.send(p, "prompt.how-to-cancel");
			return;
		} else if(amount < handler.getMin(kind)) {
			Texts.send(p, "prompt.fee.too-low", "fee", kind.getDisplayName(), "rate", kind.formatRate(handler.getMin(kind)));
			Texts.send(p, "prompt.how-to-cancel");
			return;
		}
		Proposal proposal = new Proposal(Members.key(p), f.getGovernment());
		proposal.setFeeProposal(new FeeChange(kind, change.getVehicleTypeId(), amount));
		feeChange.remove(p);
		submitRateProposal(p, f, proposal);
	}

	// Retain Bukkit chat-event ordering and String message semantics for existing integrations.
	@SuppressWarnings("deprecation")
	public void loanPaymentChat(Player p, AsyncPlayerChatEvent e) {
		Guild g = loanPayments.get(p).getGuild();
		Guild compare = FactionManager.getGuildByLeader(Members.key(p));
		if(compare == null) {
			loanPayments.remove(p); //player left guild
			return;
		}
		if (!g.getIncarnationId().equals(compare.getIncarnationId()) || !loanPayments.get(p).isCurrent()) {
			loanPayments.remove(p); //player changed guild
			return;
		}

		if(e.getMessage().equalsIgnoreCase("cancel")) {
			Texts.send(p, "prompt.loan.cancelled");
			loanPayments.remove(p);
			loanView.loanMainView(p, g);
			return;
		}

		LoanPayment payment = loanPayments.get(p);
		Loan loan = payment.getLoan();
		double amount = 0;
		try {
			amount = Double.parseDouble(e.getMessage());
            if (!Double.isFinite(amount)) throw new NumberFormatException();
		} catch (Exception ex) {
			Texts.send(p, "prompt.loan.not-a-number");
			Texts.send(p, "prompt.how-to-cancel");
			return;
		}

		amount = Math.round(amount*100.0)/100.0;
		if (!Double.isFinite(amount) || amount <= 0) {
			Texts.send(p, "prompt.loan.not-positive");
			Texts.send(p, "prompt.how-to-cancel");
			return;
		}

		if(amount > g.getBank().getWealth()) {
			Texts.send(p, "prompt.loan.too-poor");
			Texts.send(p, "prompt.how-to-cancel");
			return;
		}

		if(amount > loan.getTotalOwed()) {
			amount = loan.getTotalOwed();
		}

		double finalAmount = net.tfminecraft.simplefactions.economy.TreasuryActions.repay(p, loan, amount, payment.operationId());
        if (finalAmount < 0) return;
		Texts.send(p, "prompt.loan.paid", "amount", String.format("%.2f", finalAmount));
		p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
		loanPayments.remove(p);
	}

	// Retain Bukkit chat-event ordering and String message semantics for existing integrations.
	@SuppressWarnings("deprecation")
	public void dividendChat(Player p, AsyncPlayerChatEvent e) {
		DividendChange change = dividendChange.get(p);
		Guild guild = change == null ? null : change.getGuild();
		if (guild == null) {
			dividendChange.remove(p);
			return;
		}
		if (e.getMessage().equalsIgnoreCase("cancel")) {
			Texts.send(p, "prompt.dividend.cancelled");
			dividendChange.remove(p);
			guildView(p, guild);
			return;
		}
		if (!guild.isLeader(p)) {
			Texts.send(p, "prompt.dividend.leader-only");
			dividendChange.remove(p);
			return;
		}
		double amount;
		try {
			amount = Double.parseDouble(e.getMessage());
			if (!Double.isFinite(amount)) throw new NumberFormatException("Amount must be finite");
		} catch (Exception ex) {
			Texts.send(p, "prompt.dividend.not-a-number");
			Texts.send(p, "prompt.how-to-cancel");
			return;
		}
		amount = Math.round(amount * 100.0) / 100.0;
		if (amount < 0 || amount > 100) {
			Texts.send(p, "prompt.dividend.out-of-range");
			Texts.send(p, "prompt.how-to-cancel");
			return;
		}
		guild.setDividendPercent(amount);
		Texts.send(p, "prompt.dividend.set", "percent", String.format("%.2f", guild.getDividendPercent()));
		p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
		dividendChange.remove(p);
		guildView(p, guild);
	}

	// Retain Bukkit chat-event ordering and String message semantics for existing integrations.
	@SuppressWarnings("deprecation")
	public void donationChat(Player p, AsyncPlayerChatEvent e) {
		DonationChange change = donationChange.get(p);
		Guild guild = change == null ? null : change.getGuild();
		if (guild == null) {
			donationChange.remove(p);
			return;
		}
		if (e.getMessage().equalsIgnoreCase("cancel")) {
			Texts.send(p, "prompt.donation.cancelled");
			donationChange.remove(p);
			guildView(p, guild);
			return;
		}
		if (!guild.isLeader(p) || guild.isBase()) {
			Texts.send(p, "prompt.donation.leader-only");
			donationChange.remove(p);
			return;
		}
		double amount;
		try {
			amount = Double.parseDouble(e.getMessage());
            if (!Double.isFinite(amount)) throw new NumberFormatException();
		} catch (Exception ex) {
			Texts.send(p, "prompt.donation.not-a-number");
			Texts.send(p, "prompt.how-to-cancel");
			return;
		}
		amount = Math.round(amount * 100.0) / 100.0;
		if (amount < 0) {
			Texts.send(p, "prompt.donation.negative");
			Texts.send(p, "prompt.how-to-cancel");
			return;
		}
		guild.setDonationAmount(amount);
		double sent = guild.getDonationAmount();
		if (sent <= 0) {
			Texts.send(p, "prompt.donation.cleared");
		} else {
			Texts.send(p, "prompt.donation.set", "amount", Formatter.formatMoney(sent),
					"fee", Formatter.formatMoney(GuildDonation.fee(sent)),
					"cost", Formatter.formatMoney(GuildDonation.cost(sent)));
		}
		p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
		donationChange.remove(p);
		guildView(p, guild);
	}

	public void beginSlotChange(Player p, Guild guild, MercenaryContract contract) {
		if (p == null || guild == null || contract == null || guild.getCompany() == null) return;
		slotChanges.put(p, new SlotChangePrompt(guild.getId(), contract.getId()));
		p.closeInventory();
		long now = System.currentTimeMillis();
		int current = contract.getSlots();
		int max = SlotReservations.maxForAmendment(guild.getCompany(), contract, now);
		int more = Math.max(0, max - current);
		int ceiling = Math.max(current, max);
		Texts.send(p, "prompt.slots.ask", "current", current, "more", more, "max", ceiling);
	}

	// Retain Bukkit chat-event ordering and String message semantics for existing integrations.
	@SuppressWarnings("deprecation")
	public void slotChat(Player p, AsyncPlayerChatEvent e) {
		SlotChangePrompt prompt = slotChanges.get(p);
		if (prompt == null) return;
		Guild guild = FactionManager.getGuildByString(prompt.getGuildId());
		MercenaryCompany company = guild == null ? null : guild.getCompany();
		MercenaryContract contract = company == null
				? null : company.getContractHandler().getById(prompt.getContractId());
		if (guild == null || company == null || contract == null) {
			slotChanges.remove(p);
			Texts.send(p, "prompt.slots.no-contract");
			return;
		}
		if (e.getMessage().equalsIgnoreCase("cancel")) {
			slotChanges.remove(p);
			Texts.send(p, "prompt.slots.cancelled");
			contractView.detailView(p, guild, contract.getId());
			return;
		}
		if (!company.isLeader(Members.key(p))) {
			slotChanges.remove(p);
			Texts.send(p, "prompt.slots.leader-only");
			return;
		}
		int slots;
		try {
			slots = Integer.parseInt(e.getMessage().trim());
		} catch (NumberFormatException ex) {
			Texts.send(p, "prompt.slots.not-a-number");
			Texts.send(p, "prompt.how-to-cancel");
			return;
		}
		MercenaryResult result = company.getContractHandler()
				.proposeSlots(contract.getId(), Members.key(p), slots, System.currentTimeMillis());
		slotChanges.remove(p);
		result.message().send(p);
		p.playSound(p, result.ok() ? Sound.ENTITY_PLAYER_LEVELUP : Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 1f);
		contractView.detailView(p, guild, contract.getId());
	}
	
	//Confirm
	private static Inventory confirmMenu() {
		return SimpleFactions.plugin.getServer().createInventory(new ConfirmHolder(), 27, MenuText.title("menu.confirm.title"));
	}

	public void confirmView(Player player, Faction f, String key, String data) {
		Inventory i = confirmMenu();
		i.setItem(11, createButton("confirm", key, data));
		i.setItem(15, createButton("cancel", key, data));
		player.openInventory(i);
	}

	/** {@code title} is the name of the item in the middle, with section codes. */
	@SuppressWarnings("deprecation")
	public void openQueueCancelConfirm(Player player, Faction f, String payload, String title) {
		confirming.put(player, f);
		Inventory i = confirmMenu();
		ItemStack info = new ItemStack(Material.PAPER);
		ItemMeta infoMeta = info.getItemMeta();
		infoMeta.setDisplayName(title);
		infoMeta.setLore(MenuText.lines("menu.confirm.queue-lore"));
		info.setItemMeta(infoMeta);
		i.setItem(13, info);
		i.setItem(11, createButton("confirm", "queue_cancel", payload));
		i.setItem(15, createButton("cancel", "queue_cancel", payload));
		player.openInventory(i);
	}

	private void refreshAfterQueueCancel(Player player, QueueCancelPayload.Parsed parsed) {
		switch (parsed.type()) {
			case MILITARY -> {
				Faction f = FactionManager.getByString(parsed.ownerId());
				if (f != null) {
					militaryView(null, player, f, true);
				}
			}
			case GUILD_UPGRADE -> {
				Guild guild = FactionManager.getGuildByString(parsed.ownerId());
				if (guild != null) {
					guildView.upgradeView(player, guild);
				}
			}
			case INSTALLATION -> {
				Faction f = FactionManager.getByString(parsed.ownerId());
				if (f != null) {
					installationsView(null, player, f, true);
				}
			}
			case COMPANY_SLOT -> {
				Guild guild = FactionManager.getGuildByString(parsed.ownerId());
				if (guild != null) {
					companyView.slotsView(player, guild);
				}
			}
			case COMPANY_UPGRADE -> {
				Guild guild = FactionManager.getGuildByString(parsed.ownerId());
				if (guild != null) {
					companyView.companyUpgradeView(player, guild);
				}
			}
			default -> {}
		}
	}

	private boolean executeQueueCancel(Player player, QueueCancelPayload.Parsed parsed) {
		return switch (parsed.type()) {
			case MILITARY -> {
				Faction f = FactionManager.getByString(parsed.ownerId());
				yield f != null && Members.is(player, f.getLeader())
						&& f.getMilitary().cancelQueue(parsed.index());
			}
			case GUILD_UPGRADE -> {
				Guild guild = FactionManager.getGuildByString(parsed.ownerId());
				yield guild != null && guild.isLeader(player) && guild.cancelUpgradeQueue(parsed.index());
			}
			case INSTALLATION -> {
				Faction f = FactionManager.getByString(parsed.ownerId());
				yield f != null && Members.is(player, f.getLeader())
						&& f.getInstallationHandler().cancelPending(parsed.detail());
			}
			case COMPANY_SLOT -> {
				Guild guild = FactionManager.getGuildByString(parsed.ownerId());
				yield guild != null
						&& guild.getCompany() != null
						&& guild.getCompany().isLeader(Members.key(player))
						&& guild.getCompany().cancelSlotQueue(parsed.index());
			}
			case COMPANY_UPGRADE -> {
				Guild guild = FactionManager.getGuildByString(parsed.ownerId());
				yield guild != null
						&& guild.getCompany() != null
						&& guild.getCompany().isLeader(Members.key(player))
						&& guild.getCompany().cancelUpgradeQueue(parsed.index());
			}
		};
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void confirmCapitalMoveView(
			Player player, Faction faction, boolean rename, double cost, int provincesLost) {
		Inventory i = confirmMenu();
		ItemStack info = new ItemStack(Material.PAPER);
		ItemMeta infoMeta = info.getItemMeta();
		infoMeta.setDisplayName(MenuText.name(rename ? "menu.confirm.capital-rename" : "menu.confirm.capital-move"));
		List<String> lore = new ArrayList<>();
		if (cost > 0) {
			MenuText.add(lore, "menu.confirm.capital-cost", "cost", Formatter.formatMoney(cost));
			Bank bank = faction.getBank();
			if (bank != null && bank.getWealth() != null) {
				MenuText.add(lore, "menu.confirm.capital-bank", "bank", Formatter.formatMoney(bank.getWealth()));
			}
		} else {
			MenuText.add(lore, "menu.confirm.capital-free");
			MenuText.add(lore, "menu.confirm.capital-later", "cost", Formatter.formatMoney(Cache.capitalMoveCost));
		}
		if (provincesLost > 0) {
			MenuText.add(lore, "menu.confirm.capital-loses", "provinces", provincesLost);
		}
		infoMeta.setLore(lore);
		info.setItemMeta(infoMeta);
		i.setItem(13, info);
		i.setItem(11, createButton("confirm", "setcapital", "1"));
		i.setItem(15, createButton("cancel", "setcapital", "1"));
		player.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void confirmEndMovementView(Player player, Movement movement) {
		Inventory i = confirmMenu();
		i.setItem(13, movementView.creator.createEndMovementConfirmItem(movement));
		i.setItem(11, createButton("confirm", "end_movement", movement.getId()));
		i.setItem(15, createButton("cancel", "end_movement", movement.getId()));
		player.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void confirmBattleRetreatView(Player player, String battleId) {
		Inventory i = confirmMenu();
		ItemStack info = new ItemStack(Material.PAPER);
		ItemMeta infoMeta = info.getItemMeta();
		infoMeta.setDisplayName(MenuText.name("menu.confirm.retreat"));
		infoMeta.setLore(MenuText.lines("menu.confirm.retreat-lore"));
		info.setItemMeta(infoMeta);
		i.setItem(13, info);
		i.setItem(11, createButton("confirm", "warband_battle_retreat", battleId));
		i.setItem(15, createButton("cancel", "warband_battle_retreat", battleId));
		player.openInventory(i);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void confirmWarDeclareView(Player player, WarDeclareRequest request) {
		pendingWarDeclares.put(player, request);
		confirming.put(player, request.getAttacker());
		Inventory i = confirmMenu();
		i.setItem(13, declareWarView.creator.createConfirmSummaryItem(request, DeclareWarView.needsCode(player, request)));
		i.setItem(11, createButton("confirm", "war_declare", request.getDefender().getId()));
		i.setItem(15, createButton("cancel", "war_declare", request.getDefender().getId()));
		player.openInventory(i);
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void confirmCompanyFoundView(Player player, Guild guild, String name) {
		pendingCompanyFounds.put(player, name);
		confirming.put(player, guild.getFaction());
		Inventory i = confirmMenu();
		i.setItem(13, companyView.creator.createFoundConfirmItem(
				guild, MercenaryCompanyService.displayName(name)));
		i.setItem(11, createButton("confirm", "company_found", guild.getId()));
		i.setItem(15, createButton("cancel", "company_found", guild.getId()));
		player.openInventory(i);
	}

	//Basic Items
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack getFiller(Material mat) {
		ItemStack i = new ItemStack(mat, 1);
		ItemMeta m = i.getItemMeta();
		m.setDisplayName("§c");
		i.setItemMeta(m);
		return i;
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons. This path mutates the existing ItemStack; replacing it would change aliases held by callers.
	@SuppressWarnings("deprecation")
	public ItemStack createButton(String type, String key, String data) {
		ItemStack i = new ItemStack(Material.GREEN_CONCRETE);
		if(type.equalsIgnoreCase("cancel")) {
			i.setType(Material.RED_CONCRETE);
		}
		ItemMeta m = i.getItemMeta();
		if(type.equalsIgnoreCase("cancel")) {
			m.setDisplayName(MenuText.button("cancel"));
		} else {
			m.setDisplayName(MenuText.button("confirm"));
		}
		NamespacedKey id = new NamespacedKey(SimpleFactions.plugin, key);
		m.getPersistentDataContainer().set(id, PersistentDataType.STRING, data);
		i.setItemMeta(m);
		return i;
	}
	
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createBackButton(SFGUI gui) {
		ItemStack i = new ItemStack(Material.BARRIER, 1);
		ItemMeta m = i.getItemMeta();
		m.setDisplayName(MenuText.button("back"));
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "gui");
		m.getPersistentDataContainer().set(key, PersistentDataType.STRING, gui.toString());
		i.setItemMeta(m);
		return i;
	}
	
	@EventHandler
	public void dragInWarGui(InventoryDragEvent e) {
		if (e.getWhoClicked() instanceof Player p && closeIfStale(p, e.getView())) {
			e.setCancelled(true);
			return;
		}
		Inventory inv = e.getView().getTopInventory();
		// Menu contents are replaced on redraw. Keep player items out of every menu,
		// while allowing drags within their own inventory.
		if (isPluginMenu(inv)
				&& e.getRawSlots().stream().anyMatch(slot -> isTopInventoryClick(slot, inv.getSize()))) {
			e.setCancelled(true);
		}
	}

	@EventHandler
	public void clearPendingOnQuit(PlayerQuitEvent e) {
		if (pendingCompanyFounds.remove(e.getPlayer()) != null) {
			confirming.remove(e.getPlayer());
		}
		slotChanges.remove(e.getPlayer());
		menuSessions.remove(e.getPlayer().getUniqueId());
		BranchIncomePreviewService.forget(e.getPlayer().getUniqueId());
		factionView.forgetListItems(e.getPlayer().getUniqueId());
	}

	@EventHandler
	public void captureMenuSession(InventoryOpenEvent e) {
		if (e.getPlayer() instanceof Player p && isMenu(e.getView())) {
			menuSessions.put(p.getUniqueId(), Members.session(p));
		}
	}

	@EventHandler
	public void releaseMenuSession(InventoryCloseEvent e) {
		menuSessions.remove(e.getPlayer().getUniqueId());
		factionView.forgetListItems(e.getPlayer().getUniqueId());
	}

	/** Closes the menus {@link #isPluginMenu} knows: what they show and offer may have changed, or nothing would handle their clicks. */
	public static void closeMenus() {
		for (Player p : List.copyOf(SimpleFactions.plugin.getServer().getOnlinePlayers())) {
			if (isMenu(p.getOpenInventory())) p.closeInventory();
		}
	}

	private static boolean isMenu(InventoryView view) {
		return isPluginMenu(view.getTopInventory());
	}

	/**
	 * Closes a menu opened for a character the player is no longer playing. A
	 * menu opened before its session was captured takes the current one.
	 */
	private boolean closeIfStale(Player p, InventoryView view) {
		if (!isMenu(view) || !belongsToCharacter(view.getTopInventory())) return false;
		Optional<CharacterSession> current = Members.session(p);
		Optional<CharacterSession> opened = menuSessions.computeIfAbsent(p.getUniqueId(), id -> current);
		if (opened.isPresent() && Members.isCurrent(opened.get()) && opened.equals(current)) return false;
		menuSessions.remove(p.getUniqueId());
		p.closeInventory();
		Texts.send(p, "menu.other-character");
		return true;
	}

	/** The battle menus and the battle stats also open for staff who play no character. */
	private static boolean belongsToCharacter(Inventory inv) {
		InventoryHolder holder = inv.getHolder(false);
		return !(holder instanceof BattleMenuHolder || holder instanceof BattleStatsMenu.Holder);
	}

	private static boolean isPluginMenu(Inventory inv) {
		return isPluginHolder(inv.getHolder(false));
	}

	private static boolean isPluginHolder(InventoryHolder holder) {
		return holder instanceof SFInventoryHolder
				|| holder instanceof WarInventoryHolder
				|| holder instanceof CampaignInventoryHolder
				|| holder instanceof CampaignRaidLaunchHolder
				|| holder instanceof SFCombinedInventoryHolder
				|| holder instanceof DeclareWarHolder
				|| holder instanceof CoalitionHolder
				|| holder instanceof ConfirmHolder
				|| holder instanceof BattleMenuHolder
				|| holder instanceof BattleStatsMenu.Holder;
	}

	/** Raw slots below the top inventory's size are its own; the rest belong to the player. */
	public static boolean isTopInventoryClick(int rawSlot, int topSize) {
		return rawSlot >= 0 && rawSlot < topSize;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	@EventHandler
	public void clickButton(InventoryClickEvent e) {
		Player p = (Player) e.getWhoClicked();
		if (closeIfStale(p, e.getView())) {
			e.setCancelled(true);
			return;
		}
		Inventory inv = e.getView().getTopInventory();
		// No snapshot: a block inventory's holder would otherwise copy the whole block state.
		InventoryHolder topHolder = inv.getHolder(false);
		if (topHolder instanceof SFInventoryHolder
				&& ((SFInventoryHolder) topHolder).getType() == SFGUI.PLAYER_LEDGER_VIEW) {
			e.setCancelled(true);
			return;
		}
		if (topHolder instanceof WarInventoryHolder
				|| topHolder instanceof CampaignInventoryHolder
				|| topHolder instanceof CampaignRaidLaunchHolder
				|| topHolder instanceof SFCombinedInventoryHolder
				|| topHolder instanceof DeclareWarHolder
				|| topHolder instanceof CoalitionHolder
				|| (topHolder instanceof ConfirmHolder && e.getRawSlot() >= 0)) {
			e.setCancelled(true);
		}
		if (topHolder instanceof SFInventoryHolder) {
			e.setCancelled(true);
		}
		// Every menu button is in the top inventory. A click in the player's own inventory
		// carries a slot number too, so it must never reach the views as a button press.
		if (isPluginHolder(topHolder) && !isTopInventoryClick(e.getRawSlot(), inv.getSize())) return;
		if (topHolder instanceof SFInventoryHolder holder
				&& EspionageAccess.denied(p, holder)) {
			p.closeInventory();
			return;
		}
		if (topHolder instanceof SFInventoryHolder holder
				&& EspionageView.handles(holder.getType())) {
			EspionageView.click(e, p, holder, this);
			return;
		}
		if(e.getCurrentItem() == null) return;
		if(topHolder instanceof SFInventoryHolder) {
			e.setCancelled(true);
			SFInventoryHolder h = (SFInventoryHolder) topHolder;
			Faction f = null;
			Guild g = null;
			Movement movement = null;
			
			// Determine faction, guild, and movement based on GUI type
			if (h.getType() == SFGUI.MOVEMENT_VIEW || h.getType() == SFGUI.CAUSES_VIEW || 
			    h.getType() == SFGUI.CAUSE_VIEW || h.getType() == SFGUI.TARGET_SELECT || 
			    h.getType() == SFGUI.MOVEMENT_DEMANDS || h.getType() == SFGUI.MOVEMENT_CRACKDOWN) {
				// These GUIs store movement ID in holder
				movement = FactionManager.getMovementById(h.getId());
				if (movement != null) {
					f = movement.getFaction();
				}
			} else if (h.getType() == SFGUI.MOVEMENT_LIST) {
				// MOVEMENT_LIST stores faction ID
				f = FactionManager.getByString(h.getId());
			} else {
				// Other GUIs use faction/guild ID
				f = FactionManager.getByString(h.getId());
				g = FactionManager.getGuildByString(h.getId());
			}
			
			if(e.getCurrentItem().getType().equals(Material.BARRIER)) {
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				switch(h.getType()) {
					case ATTITUDE_VIEW:
						diplomacyView(null, p, f, true);
						break;
					case DIPLOMACY_LIST:
						factionView(p, f);
						break;
					case DIPLOMACY_VIEW:
						Faction viewer = FactionManager.getByMember(Members.key(p));
						if (viewer != null) {
							diplomacyListView(null, p, viewer, true);
						} else {
							factionView(p, f);
						}
						break;
					case FACTION_VIEW:
						factionList(p);
						break;
					case FACTION_GUILDS:
						factionView(p, f);
						break;
					case GUILD_VIEW:
						if (h.getFlag() && g != null && g.getFaction() != null) {
							factionView.factionGuildsView(p, g.getFaction(), null);
						} else {
							guildList(p);
						}
						break;
					case MILITARY_VIEW:
						factionView(p, f);
						break;
					case INSTALLATIONS_VIEW:
						factionView(p, f);
						break;
					case INSTALLATION_DETAIL_VIEW:
						installationsView(null, p, f, true);
						break;
					case RELATION_VIEW:
						diplomacyView(null, p, f, true);
						break;
					case TRADE_AGREEMENT_VIEW:
						diplomacyView(null, p, f, true);
						break;
					case TREATY_VIEW:
						diplomacyView(null, p, f, true);
						break;
					case TIER_VIEW:
						factionView(p, f);
						break;
					case TITLE_VIEW:
						factionView(p, f);
						break;
					case TITLE_TYPE_VIEW:
						titleView(null, p, f, true);
						break;
					case LAW_VIEW:
						factionView(p, f);
						break;
					case LAW_SELECT:
						lawView(p, f, null);
						break;
					case GOVERNMENT_VIEW:
						factionView(p, f);
						break;
					case STABILITY_VIEW:
						governmentView(p, f, null);
						break;
					case PROPOSAL_VIEW:
						governmentView(p, f, null);
						break;
					case POLITICAL_PROPOSAL_VIEW:
						governmentView.proposalView(p, f, null);
						break;
					case WAR_PEACE_SELECT:
						if (h.getFlag()) {
							Cause selectedCause = governmentView.displayedWarPeaceCause(p, f, inv);
							if (selectedCause != null) {
								movementView.causeView(p, f, selectedCause.getMovement(), selectedCause, null);
							} else {
								governmentView(p, f, null);
							}
						} else {
							governmentView.politicalProposalView(p, f, null);
						}
						break;
					case LAW_PROPOSAL_VIEW:
						governmentView.proposalView(p, f, null);
						break;
					case LAW_PROPOSAL_SELECT:
						governmentView.lawProposalView(p, f, null);
						break;
					case TAX_PROPOSAL_VIEW:
						governmentView.proposalView(p, f, null);
						break;
					case SPECIFIC_TAX_PROPOSAL_VIEW:
						governmentView.taxProposalView(p, f, null);
						break;
					case FEE_PROPOSAL_VIEW:
					case FEE_CATEGORY_VIEW:
					case FEE_VEHICLE_VIEW:
						vehicleFeeView.back(p, f, h);
						break;
					case PROPOSALS:
						governmentView(p, f, null);
						break;
					case COUNCIL_VIEW:
						governmentView(p, f, null);
						break;
					case COUNCIL_SELECT:
						governmentView.councilView(p, f, null);
						break;				
					case MOVEMENT_VIEW:
						movementListView(p, f, null);
						break;
					case MOVEMENT_LIST:
						governmentView(p, f, null);
						break;
					case CAUSES_VIEW:
						if (movement != null && f != null) movementView(p, f, movement, null);
						break;
					case CAUSE_VIEW:
						if (movement != null && f != null) causesView(p, f, movement, null);
						break;			
					case TARGET_SELECT:
						if (movement != null && f != null) {
							Cause cause = movementView.displayedCause(inv, movement);
							if(cause != null) {
								causeView(p, f, movement, cause, null);
							} else {
								movementView(p, f, movement, null);
							}
						}
						break;			
					case LEDGER_VIEW:
						// The holder keeps the guild's ID, so f is never set here.
						if (g == null) p.closeInventory();
						else if (h.getFlag()) guildView(p, g);
						else if (g.getFaction() != null) factionView(p, g.getFaction());
						else p.closeInventory();
						break;
					case TAX_VIEW_SPECIFIC:
						taxView(p, f);
						break;
					case TAX_VIEW:
						factionView(p, f);
						break;
					case UPGRADE_VIEW:
						guildView(p, g);
						break;
					case COMPANY_VIEW:
						guildView(p, g);
						break;
					case COMPANY_SLOTS_VIEW:
					case COMPANY_ROSTER_VIEW:
					case COMPANY_UPGRADE_VIEW:
					case CONTRACT_LIST_VIEW:
						companyView(p, g);
						break;
					case CONTRACT_DETAIL_VIEW:
						contractListView(p, g);
						break;
					case LOAN_MAIN_VIEW:
						guildView(p, g);
						break;
					case LOANS_GIVEN_VIEW:
						loanMainView(p, g);
						break;
					case LOANS_TAKEN_VIEW:
						loanMainView(p, g);
						break;
					case ISSUED_LOAN_DETAIL_VIEW:
						loansGivenView(p, g);
						break;
					case TAKEN_LOAN_DETAIL_VIEW:
						loansTakenView(p, g);
						break;
					case FAVOUR_REPRESS_SELECT:
						governmentView.favourRepressTypeView(p, f, h.getFlag(), null);
						break;
					case FAVOUR_REPRESS_TYPE:
						governmentView.favourRepressMainView(p, f, null);
						break;
					case FAVOUR_REPRESS_MAIN:
						governmentView(p, f, null);
						break;
					default:
						break;
				}
			}
            if (h.isReported() && !EspionageAccess.canView(p, EspionageAccess.owner(h), h.getType())) {
                net.tfminecraft.simplefactions.managers.inventory.ReportedMenus.navigate(e, p, h, this);
                return;
            }
			if(h.getType() == SFGUI.FACTION_LIST || h.getType() == SFGUI.FACTION_VIEW || h.getType() == SFGUI.FACTION_GUILDS) {
				factionView.click(e, inv, p);
			} else if(h.getType() == SFGUI.GUILD_LIST || h.getType() == SFGUI.GUILD_VIEW || h.getType() == SFGUI.UPGRADE_VIEW) {
				guildView.click(e, inv, p);
			} else if(h.getType() == SFGUI.COMPANY_VIEW
				|| h.getType() == SFGUI.COMPANY_SLOTS_VIEW
				|| h.getType() == SFGUI.COMPANY_ROSTER_VIEW
				|| h.getType() == SFGUI.COMPANY_UPGRADE_VIEW) {
				companyView.click(e, inv, p);
			} else if(h.getType() == SFGUI.CONTRACT_LIST_VIEW
				|| h.getType() == SFGUI.CONTRACT_DETAIL_VIEW) {
				contractView.click(e, inv, p);
			} else if(h.getType() == SFGUI.MERCENARY_MARKET_LIST) {
				mercenaryMarketView.click(e, inv, p);
			} else if(h.getType() == SFGUI.LOAN_MAIN_VIEW 
				|| h.getType() == SFGUI.LOANS_GIVEN_VIEW 
				|| h.getType() == SFGUI.LOANS_TAKEN_VIEW
				|| h.getType() == SFGUI.TAKEN_LOAN_DETAIL_VIEW
				|| h.getType() == SFGUI.ISSUED_LOAN_DETAIL_VIEW) {
				loanView.click(e, inv, p);
			} else if(h.getType() == SFGUI.LAW_VIEW || h.getType() == SFGUI.LAW_SELECT) {
				lawView.click(e, inv, p);
			} else if(h.getType() == SFGUI.MILITARY_VIEW) {
				militaryView.click(e, inv, p);
			} else if(h.getType() == SFGUI.INSTALLATIONS_VIEW
					|| h.getType() == SFGUI.INSTALLATION_DETAIL_VIEW) {
				installationView.click(e, inv, p);
			} else if(h.getType() == SFGUI.GOVERNMENT_VIEW 
				|| h.getType() == SFGUI.PROPOSAL_VIEW
				|| h.getType() == SFGUI.PROPOSALS
				|| h.getType() == SFGUI.LAW_PROPOSAL_VIEW
				|| h.getType() == SFGUI.LAW_PROPOSAL_SELECT
				|| h.getType() == SFGUI.TAX_PROPOSAL_VIEW
				|| h.getType() == SFGUI.SPECIFIC_TAX_PROPOSAL_VIEW
				|| h.getType() == SFGUI.POLITICAL_PROPOSAL_VIEW
				|| h.getType() == SFGUI.WAR_PEACE_SELECT
				|| h.getType() == SFGUI.COUNCIL_VIEW
				|| h.getType() == SFGUI.COUNCIL_SELECT
				|| h.getType() == SFGUI.FAVOUR_REPRESS_MAIN
				|| h.getType() == SFGUI.FAVOUR_REPRESS_TYPE
				|| h.getType() == SFGUI.FAVOUR_REPRESS_SELECT) {
				governmentView.click(e, inv, p);
			} else if(h.getType() == SFGUI.FEE_PROPOSAL_VIEW
				|| h.getType() == SFGUI.FEE_CATEGORY_VIEW
				|| h.getType() == SFGUI.FEE_VEHICLE_VIEW) {
				vehicleFeeView.click(e, inv, p);
			} else if(h.getType() == SFGUI.MOVEMENT_VIEW
				|| h.getType() == SFGUI.MOVEMENT_LIST
				|| h.getType() == SFGUI.CAUSES_VIEW
				|| h.getType() == SFGUI.CAUSE_VIEW
				|| h.getType() == SFGUI.MOVEMENT_DEMANDS
				|| h.getType() == SFGUI.MOVEMENT_CRACKDOWN
				|| h.getType() == SFGUI.TARGET_SELECT) {
				movementView.click(e, inv, p);
			} else if(h.getType() == SFGUI.DIPLOMACY_VIEW
					|| h.getType() == SFGUI.DIPLOMACY_LIST
					|| h.getType() == SFGUI.ATTITUDE_VIEW 
					|| h.getType() == SFGUI.RELATION_VIEW
					|| h.getType() == SFGUI.TRADE_AGREEMENT_VIEW
					|| h.getType() == SFGUI.TREATY_VIEW) {
				relationView.click(e, inv, p);
			} else if(h.getType() == SFGUI.ELECTION_VIEW || h.getType() == SFGUI.ELECTION_VOTING_VIEW) {
				electionView.click(e, inv, p);
			} else if(h.getType() == SFGUI.TIER_VIEW 
					|| h.getType() == SFGUI.TITLE_VIEW
					|| (topHolder instanceof SFInventoryHolder && ((SFInventoryHolder) topHolder).getType().equals(SFGUI.TITLE_TYPE_VIEW))) {
				tierTitleView.click(e, inv, p);
			} else if(h.getType() == SFGUI.WAR_LIST) {
				warView.click(e, inv, p);
			} else if(topHolder instanceof SFInventoryHolder && ((SFInventoryHolder) topHolder).getType().equals(SFGUI.TAX_VIEW)) {
				taxView.click(e, inv, p);
			} else if(topHolder instanceof SFInventoryHolder && ((SFInventoryHolder) topHolder).getType().equals(SFGUI.TAX_VIEW_SPECIFIC)) {
				taxView.click(e, inv, p);
			}
		} else if (topHolder instanceof WarInventoryHolder warHolder) {
			e.setCancelled(true);
			if (warHolder.getType() == SFGUI.WAR_VIEW || warHolder.getType() == SFGUI.WAR_COUNTER_GOAL
					|| warHolder.getType() == SFGUI.WAR_DEMANDS
					|| warHolder.getType() == SFGUI.WAR_DEMAND_BENEFICIARY
					|| warHolder.getType() == SFGUI.WAR_DEMAND_TARGET) {
				warView.click(e, inv, p);
			}
		} else if (topHolder instanceof CampaignInventoryHolder campaignHolder) {
			e.setCancelled(true);
			if (campaignHolder.getType() == SFGUI.CAMPAIGN_VIEW) {
				campaignView.click(e, inv, p);
			} else if (campaignHolder.getType() == SFGUI.CAMPAIGN_AVAILABILITY_VIEW) {
				availabilityView.click(e, inv, p);
			} else if (campaignHolder.getType() == SFGUI.CAMPAIGN_INSTALLATION_PICK_VIEW) {
				campaignInstallationPickView.click(e, inv, p);
			}
		} else if (topHolder instanceof CampaignRaidLaunchHolder) {
			e.setCancelled(true);
			campaignRaidLaunchView.click(e, inv, p);
		} else if (topHolder instanceof SFCombinedInventoryHolder combinedHolder) {
			e.setCancelled(true);
			SFGUI combinedType = combinedHolder.getType();
			if (combinedType == SFGUI.PARTICIPANT_VIEW
					|| combinedType == SFGUI.MERCENARY_ENGAGEMENT_LIST) {
				warView.click(e, inv, p);
			}
		} else if (topHolder instanceof DeclareWarHolder) {
			declareWarView.click(e, inv, p);
		} else if (topHolder instanceof CoalitionHolder) {
			coalitionView.click(e, inv, p);
		}
		if (topHolder instanceof ConfirmHolder) {
			e.setCancelled(true);
			if(!confirming.containsKey(p)) return;
			ItemStack item = e.getCurrentItem();
			if (item == null || !item.hasItemMeta()) {
				return;
			}
			ItemMeta m = item.getItemMeta();
			NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "queue_cancel");
			String data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if (data != null) {
				var parsed = QueueCancelPayload.parse(data);
				if (parsed.isEmpty()) {
					confirming.remove(p);
					return;
				}
				QueueCancelPayload.Parsed cancel = parsed.get();
				if (item.getType().equals(Material.RED_CONCRETE)) {
					refreshAfterQueueCancel(p, cancel);
					confirming.remove(p);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					return;
				}
				if (executeQueueCancel(p, cancel)) {
					Texts.send(p, "menu.confirm.queue-cancelled");
					p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
				} else {
					Texts.send(p, "menu.confirm.queue-failed");
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 1f);
				}
				refreshAfterQueueCancel(p, cancel);
				confirming.remove(p);
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "regiment");
			data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if (data != null) {
				Faction f = confirming.get(p);
				if (item.getType().equals(Material.RED_CONCRETE)) {
					militaryView(null, p, f, true);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					return;
				}
				if(f == null || !Members.is(p, f.getLeader())) return;
				Regiment r = f.getMilitary().getRegiment(data);
				if(r == null) return;
				if(WarWounds.availablePaidSlots(f, r) <= 0 && WarWounds.woundedSlots(f, r) > 0) {
					Texts.send(p, "menu.confirm.wounded-slots");
					return;
				}
				r.sizeDecrease();
				Texts.send(p, "menu.confirm.regiment-decreased", "regiment", Texts.name(r.getName()));
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				militaryView(null, p, f, true);
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "dissolve");
			data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if(data != null) {
				Faction f = confirming.get(p);
				if (f == null || !Members.is(p, f.getLeader())) {
					confirming.remove(p);
					p.closeInventory();
					return;
				}
				if(item.getType().equals(Material.RED_CONCRETE)) {
					factionView(p, f);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					return;
				}
				Boolean b = Boolean.parseBoolean(data);
				if(b) {
					if(!f.canDissolve()) return;
					Faction returnView = f.dissolve(f.getSubjects(), f.getGuildHandler().getGuilds());
					confirming.remove(p);
					factionView(p, returnView);
					p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
				}
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "installation");
			data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if(data != null) {
				Faction f = confirming.get(p);
				boolean fromCommand = installationConfirmFromCommand.getOrDefault(p, false);
				installationConfirmFromCommand.remove(p);
				if (f == null || !Members.is(p, f.getLeader())) {
					confirming.remove(p);
					p.closeInventory();
					return;
				}
				if(item.getType().equals(Material.RED_CONCRETE)) {
					if(fromCommand) {
						installationsView(null, p, f, true);
					} else {
						installationDetailView(p, f, data);
					}
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					return;
				}
				ConstructResult result = f.getInstallationHandler().deconstruct(data);
				result.getMessage().send(p);
				if(result.isSuccess()) {
					p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
				} else {
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				}
				installationsView(null, p, f, true);
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "installation_upgrade");
			data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if(data != null) {
				Faction f = confirming.get(p);
				if (f == null || !Members.is(p, f.getLeader())) {
					confirming.remove(p);
					p.closeInventory();
					return;
				}
				if(item.getType().equals(Material.RED_CONCRETE)) {
					installationDetailView(p, f, data);
					return;
				}
				ConstructResult result = f.getInstallationHandler().upgrade(data);
				result.getMessage().send(p);
				p.playSound(
						p,
						result.isSuccess()
								? Sound.ENTITY_PLAYER_LEVELUP
								: Sound.BLOCK_NOTE_BLOCK_BIT,
						1f,
						1f);
				installationsView(null, p, f, true);
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "installation_cancel_upgrade");
			data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if (data != null) {
				Faction f = confirming.get(p);
				if (f == null || !Members.is(p, f.getLeader())) {
					confirming.remove(p);
					p.closeInventory();
					return;
				}
				if (item.getType().equals(Material.RED_CONCRETE)) {
					installationDetailView(p, f, data);
					return;
				}
				if (f.getInstallationHandler().cancelPendingUpgrade(data)) {
					Texts.send(p, "menu.confirm.upgrade-cancelled", "id", data);
				} else {
					Texts.send(p, "menu.confirm.no-upgrade", "id", data);
				}
				installationsView(null, p, f, true);
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "campaign_push");
			data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if (data != null) {
				boolean confirmed = item.getType().equals(Material.GREEN_CONCRETE);
				campaignView.handleConfirm(p, "campaign_push", data, confirmed);
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "campaign_hold");
			data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if (data != null) {
				boolean confirmed = item.getType().equals(Material.GREEN_CONCRETE);
				campaignView.handleConfirm(p, "campaign_hold", data, confirmed);
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "campaign_attack");
			data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if (data != null) {
				boolean confirmed = item.getType().equals(Material.GREEN_CONCRETE);
				campaignView.handleConfirm(p, "campaign_attack", data, confirmed);
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "campaign_loser_peace");
			data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if (data != null) {
				boolean confirmed = item.getType().equals(Material.GREEN_CONCRETE);
				campaignView.handleConfirm(p, "campaign_loser_peace", data, confirmed);
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "warband_battle_retreat");
			data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if (data != null) {
				boolean confirmed = item.getType().equals(Material.GREEN_CONCRETE);
				ConfirmHandler.handleConfirm(p, confirmed);
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "campaign_retreat");
			data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if (data != null) {
				boolean confirmed = item.getType().equals(Material.GREEN_CONCRETE);
				campaignView.handleConfirm(p, "campaign_retreat", data, confirmed);
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "campaign_surrender");
			data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if (data != null) {
				boolean confirmed = item.getType().equals(Material.GREEN_CONCRETE);
				campaignView.handleConfirm(p, "campaign_surrender", data, confirmed);
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "campaign_accept_peace");
			data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if (data != null) {
				boolean confirmed = item.getType().equals(Material.GREEN_CONCRETE);
				campaignView.handleConfirm(p, "campaign_accept_peace", data, confirmed);
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "setcapital");
			data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if (data != null) {
				if(!Cache.requireProvinces(p)) {
					p.closeInventory();
					return;
				}
				boolean confirmed = item.getType().equals(Material.GREEN_CONCRETE);
				CapitalMovePrompt.handleConfirm(p, confirmed);
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "end_movement");
			data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if (data != null) {
				boolean confirmed = item.getType().equals(Material.GREEN_CONCRETE);
				movementView.handleEndConfirm(p, data, confirmed);
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "company_found");
			data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if (data != null) {
				String name = pendingCompanyFounds.remove(p);
				confirming.remove(p);
				Guild guild = FactionManager.getGuildByString(data);
				if (name == null || guild == null) {
					p.closeInventory();
					return;
				}
				if (!item.getType().equals(Material.GREEN_CONCRETE)) {
					Texts.send(p, "menu.confirm.company-cancelled");
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					p.closeInventory();
					return;
				}
				MercenaryResult result = MercenaryCompanyService.requestFormation(guild, Members.key(p), name);
				result.message().send(p);
				if (!result.ok()) {
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 1f);
					p.closeInventory();
					return;
				}
				p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
				companyView(p, guild);
				return;
			}
			key = new NamespacedKey(SimpleFactions.plugin, "war_declare");
			data = m.getPersistentDataContainer().get(key, PersistentDataType.STRING);
			if (data != null) {
				WarDeclareRequest request = pendingWarDeclares.remove(p);
				confirming.remove(p);
				if (request == null) return;
				boolean confirmed = item.getType().equals(Material.GREEN_CONCRETE);
				declareWarView.handleConfirm(p, request, confirmed);
				return;
			}
		}
	}
}
