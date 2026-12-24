package net.tfminecraft.simplefactions.guild;

import net.tfminecraft.simplefactions.identity.Members;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.banner.Pattern;
import org.bukkit.block.banner.PatternType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BannerMeta;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.guild.branch.Branch;
import net.tfminecraft.simplefactions.guild.income.IncomePreviewContext;
import net.tfminecraft.simplefactions.guild.income.Ledger;
import net.tfminecraft.simplefactions.guild.income.TradeBreakdown;
import net.tfminecraft.simplefactions.guild.loans.LoanHandler;
import net.tfminecraft.simplefactions.guild.upgrade.Upgrade;
import net.tfminecraft.simplefactions.guild.upgrade.UpgradeExpansion;
import net.tfminecraft.simplefactions.loaders.BranchLoader;
import net.tfminecraft.simplefactions.loaders.GuildLoader;
import net.tfminecraft.simplefactions.loaders.RelationLoader;
import net.tfminecraft.simplefactions.loaders.UpgradeLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.installation.InstallationTransferService;
import net.tfminecraft.simplefactions.map.provinces.Province;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompany;
import net.tfminecraft.simplefactions.objects.Bank;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.FactionModifier;
import net.tfminecraft.simplefactions.objects.Modifier;
import net.tfminecraft.simplefactions.rest.BannerFetcher;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.settlement.handler.CapitalResult;
import net.tfminecraft.simplefactions.army.MilitaryExpansion;
import net.tfminecraft.simplefactions.database.Database;
import net.tfminecraft.simplefactions.database.GuildBranchData;
import net.tfminecraft.simplefactions.database.GuildData;
import net.tfminecraft.simplefactions.database.StabilityModifierData;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.utils.RandomRGB;
import net.tfminecraft.simplefactions.enums.FactionModifiers;
import net.tfminecraft.simplefactions.enums.GuildModifier;
import net.tfminecraft.simplefactions.enums.Rules;
import net.tfminecraft.simplefactions.enums.SFGUI;
import net.tfminecraft.simplefactions.enums.Scope;
import net.tfminecraft.simplefactions.enums.Stance;
import net.tfminecraft.simplefactions.government.StabilityModifier;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.war.resolution.PillageTradeHit;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;

public class Guild {
    private Formatter format = new Formatter();

    private Faction host;

    private String id;
    private String name;
    private String leader;
    private String rgb;
    private GuildType type;
    private List<String> members = new ArrayList<>();
    private List<String> invites = new ArrayList<>();
    private Map<Integer, Branch> branches = new HashMap<>();
    private Map<String, Upgrade> upgrades = new LinkedHashMap<>();
    private Bank bank;

    private Ledger ledger;

    private Double wealth;

    private ItemStack banner;
	private List<String> bannerPatterns = new ArrayList<>();

    private int capital = -1;

	private List<Modifier> wealthModifiers = new ArrayList<>();

    private TradeBreakdown breakdown = new TradeBreakdown();

    private Stance stance;

    private List<UpgradeExpansion> upgradeQueue = new ArrayList<>();

    private final LoanHandler loanHandler;

    private boolean favoured = false;
    private boolean repressed = false;
    private final List<StabilityModifier> pillageHits = new ArrayList<>();
    private double dividendPercent = 0.0;
    /** Denars sent to the realm each day. The fee is extra and is not stored here. */
    private double donationAmount = 0.0;
    private List<String> dividendEligible = new ArrayList<>();
    private MercenaryCompany company;
    /** Fixed for this guild's lifetime; a later guild with the same name gets a new one. */
    private String incarnation = java.util.UUID.randomUUID().toString();

    /** Set while the seat is empty because the leader died with nobody to succeed them. */
    private String deadLeader;
    private long leaderlessSince;
    private long emptySince;
    private String leaderOffer;
    private long closingSince;

    public Guild(Faction f) {
        host = f;
        id = f.getId();
        rgb = RandomRGB.similarButDistinct(f.getRGB());
        stance = Stance.NEUTRAL;
        while(!RandomRGB.isFree(rgb)) {
            rgb = RandomRGB.similarButDistinct(f.getRGB());
        }
        this.bank = new Bank(this);
        bannerPatterns = f.getBannerPatterns();
        name = f.getName();
        leader = f.getLeader();
        if (leader != null && !leader.isBlank()) members.add(leader);
        type = GuildLoader.getBaseType();
        this.wealth = 0.0;
        for (Branch branch : BranchLoader.getList()) {
            if (branch.isAllowed(type)) {
                branches.putIfAbsent(branch.getGroup(), new Branch(branch, 0));
            }
        }
        for(Upgrade u : UpgradeLoader.getList()) {
            upgrades.put(u.getId(), new Upgrade(u, 0));
        }
        this.ledger = new Ledger(this);
        this.loanHandler = new LoanHandler(this);
        this.bank = new Bank(this);
        this.dividendEligible = new ArrayList<>(members);
        createBanner();
    }

    public Guild(String id, Player p, Faction f, int province) {
        host = f;
        this.id = format.formatId(id);
		this.name = StringFormatter.formatHex(format.formatName(id));
        this.leader = Members.key(p);
        rgb = RandomRGB.random();
        stance = Stance.NEUTRAL;
        while(!RandomRGB.isFree(rgb)) {
            rgb = RandomRGB.random();
        }
        this.bank = new Bank(this);
        this.bannerPatterns = BannerFetcher.placeholder();
        this.members.add(leader);
        this.type = GuildLoader.getDefaultType();
        this.capital = province;
        this.wealth = 0.0;
        for (Branch branch : BranchLoader.getList()) {
            if (branch.isAllowed(type)) {
                branches.putIfAbsent(branch.getGroup(), new Branch(branch, 0));
            }
        }
        for(Upgrade u : UpgradeLoader.getList()) {
            upgrades.put(u.getId(), new Upgrade(u, 0));
        }
        f.getOrCreateMainGuild().kick(leader); //remove from main guild
        this.ledger = new Ledger(this);
        this.loanHandler = new LoanHandler(this);
        this.dividendEligible = new ArrayList<>(members);
        createBanner();
        // Keyed per object, like the fetch in Faction's constructor.
        List<String> placeholder = this.bannerPatterns;
        BannerFetcher.fetch("new-guild:" + System.identityHashCode(this), patterns -> {
            // A banner the leader picked while the API was slow wins over the generated one.
            if (patterns == null || bannerPatterns != placeholder || !BannerFetcher.isPlaceholder(placeholder)) return;
            setBannerPatterns(patterns);
        });
    }

    public Guild(GuildData data, Faction host) {
        this.type = GuildLoader.getByString(data.type);
        this.host = host;
        this.id = data.id;
        this.name = data.name;
        this.leader = data.leader;
        if (data.incarnation != null && !data.incarnation.isBlank()) this.incarnation = data.incarnation;
        this.deadLeader = data.deadLeader;
        this.leaderlessSince = data.leaderlessSince == null ? 0 : data.leaderlessSince;
        this.emptySince = data.emptySince == null ? 0 : data.emptySince;
        this.leaderOffer = data.leaderOffer;
        this.closingSince = data.closingSince == null ? 0 : data.closingSince;
        this.rgb = data.rgb;
        this.capital = data.capital;
        this.stance = data.stance != null ? Stance.valueOf(data.stance) : Stance.NEUTRAL;
        this.members = data.members != null ? data.members : new ArrayList<>();
        if(leader != null && !leader.isBlank() && !this.members.contains(leader)) this.members.add(leader);
        for (GuildBranchData bd : data.branches) {
            if (bd != null && bd.level != null && bd.level.intValue() > 0) {
                warnRetiredBranch(host, name, bd.id, bd.level.intValue());
            }
            Branch base = BranchLoader.getByString(bd.id);
            if (base != null) {
                branches.put(base.getGroup(),
                    new Branch(base, bd.level.intValue())
                );
            }
        }
        BranchLoader.replaceDisallowedBranches(branches, type);
        int group = 0;
        while(group < 10) {
            if(!this.branches.containsKey(group)) {
                Branch b = BranchLoader.getByGroup(this, group);
                if(b != null) this.branches.put(group, new Branch(b, 0));
            }
            group++;
        }
        if(data.upgrades != null) {
            for (GuildBranchData bd : data.upgrades) {
                Upgrade base = UpgradeLoader.getByString(bd.id);
                if (base != null) {
                    upgrades.put(base.getId(),
                        new Upgrade(base, bd.level.intValue())
                    );
                }
            }
        }
        for(Upgrade u : UpgradeLoader.getList()) {
            if(!upgrades.containsKey(u.getId())) upgrades.put(u.getId(), new Upgrade(u, 0));
        }
        this.bank = new Bank(this);
        this.bannerPatterns = data.banner;
        this.wealth = 0.0;
        this.wealthModifiers = Database.loadModifiers(data.wealthModifiers);
        this.ledger = new Ledger(this);
        if (data.vehicleFeeIncome != null) {
            this.ledger.setVehicleFeeIncome(data.vehicleFeeIncome);
        }
        this.ledger.restoreCasinoProfitOperations(data.casinoProfitOperations);
        if (data.casinoProfit != null) {
            this.ledger.setCasinoProfit(data.casinoProfit);
        }
        this.ledger.setCitizenTaxes(data.citizenTaxes);
        this.ledger.getHistory().load(data.ledgerLastDay, data.ledgerLifetime, data.depositsToday);
        this.loanHandler = new LoanHandler(this, data.creditScore == null ? 50 : data.creditScore);
        this.loanHandler.restoreUsedOffers(data.usedLoanOffers);
        if(data.favoured != null) this.favoured = data.favoured;
        if(data.repressed != null) this.repressed = data.repressed;
        if (data.dividendPercent != null) {
            this.dividendPercent = clampDividendPercent(data.dividendPercent);
        }
        if (data.donation != null && !isBase()) {
            this.donationAmount = clampDonation(data.donation);
        }
        if (data.dividendEligible != null) {
            this.dividendEligible = new ArrayList<>(data.dividendEligible);
        } else {
            this.dividendEligible = new ArrayList<>(this.members);
        }
        if (data.company != null) {
            this.company = new MercenaryCompany(
                    this, data.company, MercenaryCompany.cloneMercenaryRegiment());
        }
        if(data.pillageHits != null) {
            for (StabilityModifierData smd : data.pillageHits) {
                if (smd == null || smd.name == null) {
                    continue;
                }
                pillageHits.add(new StabilityModifier(smd.name, smd.modifier, smd.decay));
            }
        }
        createBanner();
    }

    public void relocate(Faction f, int newCapital) {
        relocate(f, newCapital, null, null, false);
    }

    public void relocateKeepingSettlements(Faction newFaction, int newCapital) {
        relocate(newFaction, newCapital, null, null, true);
    }

    public void relocate(Faction newFaction, int newCapital, Player actor, String settlementNameOpt) {
        relocate(newFaction, newCapital, actor, settlementNameOpt, false);
    }

    public void relocate(
            Faction newFaction,
            int newCapital,
            Player actor,
            String settlementNameOpt,
            boolean keepSettlements) {
        if(isBase()) return;
        if(newFaction.getId().equalsIgnoreCase(host.getId())) return;
        Faction oldFaction = host;

        if (keepSettlements) {
            oldFaction.getGuildHandler().removeGuild(id, false, false);
        } else {
            oldFaction.getGuildHandler().removeGuild(id);
        }
        newFaction.getGuildHandler().addGuild(this);
        this.host = newFaction;

        if(newCapital != -1) {
            setCapital(newCapital, !keepSettlements);
        } else {
            setCapital(-1, !keepSettlements);
        }

        if(newCapital != -1 && actor != null) {
            CapitalResult result = newFaction.getSettlementHandler()
                    .onGuildRelocateTo(actor, this, newCapital, settlementNameOpt);
            result.getMessage().send(actor);
        }
        newFaction.updateWealth();
    }

    public CapitalResult relocateWithinFaction(Player actor, int newCapital, String settlementNameOpt) {
        if(isBase()) {
            return CapitalResult.fail(Reply.of("guild.relocate.main-guild"));
        }
        Faction faction = host;

        CapitalResult result = faction.getSettlementHandler()
                .onGuildRelocateTo(actor, this, newCapital, settlementNameOpt);
        if (result.isSuccess()) setCapital(newCapital);
        if(actor != null) {
            result.getMessage().send(actor);
        }
        return result;
    }

    public void tickPillageHits() {
        PillageTradeHit.tick(this);
    }

    public List<StabilityModifier> getPillageHits() {
        return pillageHits;
    }

    public void tick() {
		tick(false);
	}

	/** @param factionFrozen the host faction's battle was postponed; war-related upgrades hold */
	public void tick(boolean factionFrozen) {
		tickUpgradeQueue(factionFrozen);
		if(company != null) company.tick();
	}

	private void tickUpgradeQueue(boolean factionFrozen) {
		if(upgradeQueue.size() == 0) return;
		UpgradeExpansion e = upgradeQueue.get(0);
		if(factionFrozen && e.getUpgrade().isWarRelated()) return;
		e.tick();
		if(e.getTimeLeft() != 0) return;
		upgradeQueue.remove(0);
		e.getUpgrade().levelUp();
		FactionManager.getInv().getUpdater().inventorySound("minecraft:block.note_block.chime", SFGUI.UPGRADE_VIEW);
	}

	/** Null until the guild requests a company; non-null while founding too. */
	public MercenaryCompany getCompany() {
		return company;
	}

	public void setCompany(MercenaryCompany company) {
		this.company = company;
	}

	/** A finished company. Founding guilds answer false here and true below. */
	public boolean hasCompany() {
		return company != null && company.isFormed();
	}

	public boolean isFoundingCompany() {
		return company != null && company.isForming();
	}

    public Ledger getLedger() {
        return ledger;
    }
    
    public LoanHandler getLoanHandler() {
        return loanHandler;
    }

    public void dummify(Player p) {
        for(int i = 0; i<members.size(); i++) {
            String member = members.get(i);
            if(member.contains("dummy")) continue;
            String dummy = "dummy_";
            int x = 1;
            while(FactionManager.getGuildByMember((dummy+x)) != null) {
                x++;
            }
            dummy = dummy+x;
            members.set(i, dummy);
            Texts.send(p, "guild.admin.dummy-replaced", "dummy", dummy, "player", Members.display(member));
            if(isLeader(member)) {
                Texts.send(p, "guild.admin.dummy-leads", "dummy", dummy);
                if(isBase()) host.setLeader(dummy);
                else setLeader(dummy);
            }
        }
    }
    public void dummyLeader(Player p) {
        String dummy = "dummy_";
        int x = 1;
        while(FactionManager.getGuildByMember((dummy+x)) != null) {
            x++;
        }
        dummy = dummy+x;
        addMember(dummy);
        if(isBase()) host.setLeader(dummy);
        else setLeader(dummy);
        Texts.send(p, "guild.admin.dummy-leads", "dummy", dummy);
    }
    public boolean isBase() { return type.isBase(); }
    public Faction getFaction() { return host; }

    public void setHost(Faction host) {
        this.host = host;
    }

    /** Exact journal after-values; derived trade data is refreshed once all affected realms agree. */
    public void restoreTopology(Faction faction, int restoredCapital) {
        host = faction;
        capital = restoredCapital;
    }
    public List<String> getInvites() { return invites; }
    public boolean isInvited(String p) {
        return find(invites, p) != null;
    }
    public void invite(String p) {
        if(p == null || isInvited(p)) return;
        invites.add(p);
    }
    public boolean consumeInvite(String p) {
        String stored = find(invites, p);
        if(stored == null) return false;
        invites.remove(stored);
        return true;
    }
    public String getId() { return id; }

    public String getIncarnation() { return incarnation; }

    /** Immutable treasury identity; guild names may be reused after disbanding. */
    public java.util.UUID getIncarnationId() { return java.util.UUID.fromString(incarnation); }

    /** A removed branch still saved above level 0. The level is not refunded. */
    static void warnRetiredBranch(Faction host, String guildName, String branchId, int level) {
        if (level <= 0 || branchId == null) {
            return;
        }
        if (!branchId.equalsIgnoreCase("supply_lines") && !branchId.equalsIgnoreCase("infrastructure")) {
            return;
        }
        String factionName = host == null || host.getName() == null ? "unknown faction" : host.getName();
        String shownGuild = guildName == null || guildName.isBlank() ? "unknown guild" : guildName;
        java.util.logging.Logger.getLogger("SimpleFactions").warning(
                factionName + " guild " + shownGuild + " has retired branch " + branchId
                        + " at level " + level + ". Compensate with the guild bank grant command.");
    }

    public String getName() { return isBase() ? host.getName() : name; }

    /** Backing name, even while this guild is a faction base (display name follows the host). */
    public String getOwnName() { return name; }
    public List<String> getMembers() { return members; }
    public boolean isMember(String p) { return find(members, p) != null; }
    public boolean isMember(Player p) { return isMember(Members.key(p)); }
    public void addMember(String p) {
        if(isMember(p)) return;
        if(!isBase() && host.getOrCreateMainGuild().isMember(p)) {
            host.getOrCreateMainGuild().kick(p);
        } 
        consumeInvite(p);
        members.add(p);
        // Anyone let into a held realm stops its week; the hourly check starts it again once empty.
        Guild main = isBase() ? this
                : host == null || host.getGuildHandler() == null ? null : host.getGuildHandler().getGuild(host.getId());
        if (main != null && main.isHeld()) main.emptySince = 0;
    }
    public void kick(String member) {
        String stored = find(members, member);
        if(stored != null) members.remove(stored);
    }
    /** The death journal has already captured any money owed before this removal. */
    public void removeDeadCharacter(String key) {
        members.removeIf(key::equals);
        forgetDeparted(key);
        if (key.equals(leader)) leader = "";
        if (company != null) company.removeDeadCharacter(key);
    }
    /** Someone who left this guild keeps no invite, dividend place or leadership offer in it. */
    public void forgetDeparted(String key) {
        invites.removeIf(key::equals);
        dividendEligible.removeIf(key::equals);
        if (key.equals(leaderOffer)) leaderOffer = null;
    }

    void restoreDividendEligible(String key) {
        if (key != null && !dividendEligible.contains(key)) dividendEligible.add(key);
    }

    public String getLeader() { return isBase() ? host.getLeader() : leader; }

    /** Last known roleplay name of the leader; a realm's own guild shares the realm's. */
    private String leaderCharacter;
    private String leaderCharacterOf;

    public String getLeaderCharacter() {
        return isBase() ? host.getLeaderCharacter() : leaderCharacter;
    }

    public String getLeaderCharacterOf() {
        return isBase() ? host.getLeaderCharacterOf() : leaderCharacterOf;
    }

    public void rememberLeaderCharacter(String name, String player) {
        this.leaderCharacter = name;
        this.leaderCharacterOf = player;
    }

    /** A realm's own guild becoming an ordinary one keeps the realm's remembered name. */
    void keepHostLeaderCharacter() {
        rememberLeaderCharacter(getLeaderCharacter(), getLeaderCharacterOf());
    }
    public void setLeader(String leader) {
        this.leader = leader;
        if (leader != null && !leader.isBlank()) clearLeaderless();
        net.tfminecraft.simplefactions.vehicles.owners.LeaderStamps.onGuildLeaderChanged(this);
    }

    /**
     * Empties the seat of a leader who died with nobody to succeed them. The guild stays open
     * for the realm leader to appoint someone. Replays keep the first time and any offer made since.
     */
    public void markLeaderless(String deadKey, long at) {
        leader = "";
        net.tfminecraft.simplefactions.vehicles.owners.LeaderStamps.onGuildLeaderChanged(this);
        if (leaderlessSince > 0) return;
        deadLeader = deadKey;
        leaderlessSince = at;
        emptySince = members.isEmpty() ? at : 0;
        leaderOffer = null;
        invites.clear();
    }

    /** Puts back a leaderless state whose filling could not be saved. */
    public void restoreLeaderless(String deadKey, long since, long empty, String offer) {
        leader = "";
        net.tfminecraft.simplefactions.vehicles.owners.LeaderStamps.onGuildLeaderChanged(this);
        deadLeader = deadKey;
        leaderlessSince = since;
        emptySince = empty;
        leaderOffer = offer;
    }

    /** Starts or stops the empty clock of a leaderless guild; true when it changed. */
    public boolean trackEmpty(long now) {
        return trackEmpty(now, members.isEmpty());
    }

    /** As {@link #trackEmpty(long)}, with emptiness judged by the caller (a held realm counts every guild). */
    public boolean trackEmpty(long now, boolean empty) {
        long next = empty ? (emptySince > 0 ? emptySince : now) : 0;
        if (next == emptySince) return false;
        emptySince = next;
        return true;
    }

    /** An ordinary guild whose leader died and has not been replaced. */
    public boolean isLeaderless() {
        return !isBase() && leaderlessSince > 0 && (leader == null || leader.isBlank());
    }

    /** A realm's own guild whose last member died: the realm is held for a revive (HeldRealms). */
    public boolean isHeld() {
        return isBase() && leaderlessSince > 0 && (getLeader() == null || getLeader().isBlank());
    }

    public String getDeadLeader() { return deadLeader; }
    public long getLeaderlessSince() { return leaderlessSince; }
    public long getEmptySince() { return emptySince; }
    public String getLeaderOffer() { return leaderOffer; }
    /** When a held realm's closure began; from then on it closes even if its leader is revived. */
    public long getClosingSince() { return closingSince; }
    public void markClosing(long at) { closingSince = at; }

    public void offerLeadership(String key) { leaderOffer = key; }

    public void withdrawLeaderOffer() { leaderOffer = null; }

    private void clearLeaderless() {
        deadLeader = null;
        leaderlessSince = 0;
        emptySince = 0;
        leaderOffer = null;
        closingSince = 0;
    }
    public boolean isLeader(String p) {
        String currentLeader = getLeader();
        return currentLeader != null && currentLeader.equals(p);
    }
    public boolean isLeader(Player p) { return isLeader(Members.key(p)); }

    /**
     * True while the leader's seat is held by a migration quarantine record:
     * nothing may pass the seat on or disband the guild until staff assign it.
     */
    public boolean hasUnresolvedLeader() { return Members.isQuarantined(getLeader()); }
    public Map<Integer, Branch> getBranches() { return branches; }
    public Branch getBranch(int i) {
        return branches.getOrDefault(i, null);
    }
    public Branch getBranch(String id) {
        // A renamed branch is still found by the id it was saved under.
        Branch definition = BranchLoader.getByString(id);
        String current = definition == null ? id : definition.getId();
        for(Branch b : branches.values()) {
            if(b.getId().equalsIgnoreCase(current)) return b;
        }
        return null;
    }
    public GuildType getType() { return type; }
    public int getCapital() {
        return isBase() ? host.getCapital() : capital;
    }
    public boolean hasCapital() {
        if(isBase()) return host.hasCapital();
		return capital != -1;
	}
    public void setCapital(int i) {
        setCapital(i, true);
    }

    public void setCapital(int i, boolean notifySettlement) {
        if (isBase()) {
            if (host != null) {
                host.setCapital(i, i == -1, notifySettlement);
            }
            return;
        }
        int old = capital;
        capital = i;
        SimpleFactions.getInstance().getProvinceManager().recalculateForSingleGuild(this, true);
        if (notifySettlement && host != null && old != -1 && old != i) {
            host.getSettlementHandler().onGuildDepartedCapital(old);
        }
    }
    public String getRGB() {
        return isBase() ? host.getRGB() : rgb;
    }
    public void setRGB(String rgb) {
        this.rgb = rgb;
    }

    // Preserve the existing additional-tooltip component selection and legacy item text; hiding the whole tooltip is different.
    @SuppressWarnings({"deprecation"})
    private void createBanner() {
		ItemStack item = new ItemStack(
			Material.valueOf(bannerPatterns.get(0).split("\\.")[0].toUpperCase() + "_BANNER"),
			1
		);

		BannerMeta meta = (BannerMeta) item.getItemMeta();
		meta.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
		for (int i = 1; i < bannerPatterns.size(); i++) {
			String p = bannerPatterns.get(i);
			String[] split = p.split("\\.");

			if (split.length != 2) continue;

			String colourName = split[0].toUpperCase();
			String patternName = split[1].toLowerCase();

			DyeColor dye;
			try {
				dye = DyeColor.valueOf(colourName);
			} catch (IllegalArgumentException e) {
				Bukkit.getLogger().warning("Invalid dye color: " + colourName);
				continue;
			}

			PatternType patternType = null;

			// 1️⃣ Try vanilla (minecraft namespace)
			NamespacedKey vanillaKey = NamespacedKey.minecraft(patternName);
			patternType = io.papermc.paper.registry.RegistryAccess.registryAccess().getRegistry(io.papermc.paper.registry.RegistryKey.BANNER_PATTERN).get(vanillaKey);

			// 2️⃣ Try custom namespace (tfmc)
			if (patternType == null) {
				NamespacedKey customKey = new NamespacedKey("tfmc", patternName);
				patternType = io.papermc.paper.registry.RegistryAccess.registryAccess().getRegistry(io.papermc.paper.registry.RegistryKey.BANNER_PATTERN).get(customKey);
			}

			if (patternType == null) {
				Bukkit.getLogger().warning("Invalid banner pattern: " + patternName);
				continue;
			}

			meta.addPattern(new Pattern(dye, patternType));
		}
		item.setItemMeta(meta);
		
		this.banner = item;
	}

    public void setBanner(ItemStack banner) {
        if(isBase()) return;
		BannerMeta b = (BannerMeta) banner.getItemMeta();
		this.bannerPatterns.clear();
		this.bannerPatterns.add(banner.getType().toString().replace("_BANNER", ".BASE"));
		for(Pattern p : b.getPatterns()) {
			NamespacedKey key = io.papermc.paper.registry.RegistryAccess.registryAccess()
				.getRegistry(io.papermc.paper.registry.RegistryKey.BANNER_PATTERN).getKey(p.getPattern());
			if (key == null) continue;
			this.bannerPatterns.add(p.getColor().name() + "." + key.getKey().toUpperCase());
		}
		createBanner();
	}
	public List<String> getBannerPatterns() {
		return isBase() ? host.getBannerPatterns() : bannerPatterns;
	}
	public void setBannerPatterns(List<String> bannerPatterns) {
		this.bannerPatterns = bannerPatterns;
		createBanner();
	}
    
    public ItemStack getBanner() {
        if(isBase()) return host.getBanner();
        return banner;
    }

    public Bank getBank() {
		return bank;
	}
	public void setBank(Bank bank) {
		this.bank = bank;
	}

    public void setName(String name) {
		this.name = name;
	}

    public Double getWealth() {
		return wealth;
	}
	public void setWealth(Double wealth) {
		this.wealth = wealth;
	}

    public void updateWealth() {
		wealth = 0.0;
		addWealthModifier(new Modifier("Bank", bank == null ? 0.0 : bank.getWealth(), false));
        double spent = getTotalExpansionSpent();
        addWealthModifier(new Modifier("Expansions", spent, false));
		for(Modifier p : wealthModifiers) {
			wealth = wealth + p.getAmount();
		}
		wealth = format.formatDouble(wealth);
        host.updateWealth();
    }

    public List<Modifier> getWealthModifiers() {
		return wealthModifiers;
	}
	public void setWealthModifiers(List<Modifier> wealthModifiers) {
		this.wealthModifiers = wealthModifiers;
	}

    public void addWealthModifier(Modifier m) {
		for(int i = 0; i<wealthModifiers.size(); i++) {
			if(wealthModifiers.get(i).getType().equalsIgnoreCase(m.getType())) {
				wealthModifiers.set(i, m);
				return;
			}
		}
		wealthModifiers.add(m);
	}

    public void addPersistentWealthModifier(Modifier m) {
		for(int i = 0; i<wealthModifiers.size(); i++) {
			if(wealthModifiers.get(i).getType().equalsIgnoreCase(m.getType())) {
				m.setAmount(wealthModifiers.get(i).getAmount()+m.getAmount());
				if(Double.compare(m.getAmount(), 0) == 0) {
					wealthModifiers.remove(i);
					i--;
				} else {
					wealthModifiers.set(i, m);
				}
				return;
			}
		}
		if(m.getAmount() != 0) {
			wealthModifiers.add(m);
		}
	}

    public int getSize() {
        int size = 0;
        for(Branch b : branches.values()) {
            size += b.getLevel();
        }
        return size;
    }

    public double getExpansionCost() {
        int size = getSize();
        double baseCost = Cache.branchUpgradeCost;
        double cost = baseCost*Math.pow(Cache.branchUpgradeExponent, size);
        return Math.round(cost * 100.0) / 100.0;
    }

    public double getTotalExpansionSpent() {
        int size = getSize();
        if (size <= 0) return 0.0;

        double baseCost = Cache.branchUpgradeCost;
        double r = Cache.branchUpgradeExponent;

        double total = r == 1.0 ? baseCost * size : baseCost * (Math.pow(r, size) - 1) / (r - 1);
        return Math.round(total * 100.0) / 100.0;
    }

    public double getTotalPossibleRefund() {
        int size = getSize();
        if (size <= 0) return 0.0;

        double baseCost = Cache.branchUpgradeCost;
        double r = Cache.branchUpgradeExponent;

        double totalRefund = r == 1.0 ? 0.8 * baseCost * size : 0.8 * baseCost * (Math.pow(r, size) - 1) / (r - 1);
        return Math.round(totalRefund * 100.0) / 100.0;
    }

    public double getRefund() {
        int size = getSize()-1;
        double baseCost = Cache.branchUpgradeCost;
        double cost = baseCost*Math.pow(Cache.branchUpgradeExponent, size)*0.8;
        return Math.round(cost * 100.0) / 100.0;
    }

    public double getModifier(GuildModifier m) {
        double amount = 0.0;
        for(Branch b : branches.values()) {
            amount += b.getAmount(m);
        }
        for(Upgrade u : upgrades.values()) {
            amount += u.getAmount(m);
        }
        // Levels stay. While the guild is inactive, the benefit of those levels fades.
        if (m != null && m.scalesWithInactivity()) {
            amount *= net.tfminecraft.simplefactions.inactivity.InactivityService.outputFactor(this);
        }
        return amount;
    }

    public TradeBreakdown getTradeBreakdown() {
        TradeBreakdown scratch = IncomePreviewContext.scratchBreakdown(this);
        return scratch != null ? scratch : breakdown;
    }
    public void setTradeBreakdown(TradeBreakdown breakdown) { this.breakdown = breakdown; }

    public double getRepressFavourCost() {
        return Formatter.formatDouble(getStabilityEffect()*0.5);
    }

    /** Members not marked inactive. */
    public List<String> getActiveMembers() {
        return net.tfminecraft.simplefactions.inactivity.InactivityService.activeOnly(members);
    }

    public double getMemberPercentage() {
        int totalMembers = net.tfminecraft.simplefactions.inactivity.InactivityService.activeOnly(host.getMembers()).size()
                + net.tfminecraft.simplefactions.inactivity.InactivityService.activeOnly(host.getVassalMembers()).size();
        if (totalMembers <= 0) {
            return 0.0;
        }
        return (double) getActiveMembers().size() / (double) totalMembers;
    }

    public double getStabilityEffect() {
        double effect = 0.0;

        // Member percentage
        double memberPercentage = getMemberPercentage();
        effect += 30.0 * Math.min(memberPercentage, 1.0);

        // Wealth percentage
        double totalWealth = Math.max(0, host.getWealth()) + Math.max(0, host.getVassalWealth());
        if (totalWealth > 0) {
            double wealthPercentage = wealth / totalWealth;
            effect += 20.0 * Math.min(wealthPercentage, 1.0);
        }

        // Trade power percentage
        double totalTradePower =
                host.getGuildHandler().getTotalTradePower() + host.getVassalTradePower();
        if (totalTradePower > 0) {
            double tradePercentage = breakdown.getTradePower() / totalTradePower;
            effect += 40.0 * Math.min(tradePercentage, 1.0);
        }

        return effect;
    }

    public double getStabilityModifier(Faction f) {
        double stability = getStabilityEffect();
        if(f.getId().equalsIgnoreCase(host.getId()) && isBase()) return stability;
        if(stance == Stance.NEUTRAL) {
            stability *= 0.35;
        } else if(stance == Stance.OPPOSE) {
            stability *= -1;
        }
        stability *= f.getModifier(FactionModifiers.STABILITY_INFLUENCE, id, isBase() ? Scope.VASSALS : Scope.DOMESTIC_GUILDS, null);
        if(isBase()) stability *= (host.getGovernment().getStability()/100.0);
        return stability;
    }

    public Stance getStance(Faction f) {
        if(f.getId().equalsIgnoreCase(host.getId()) && isBase()) {
            return Stance.SUPPORT;
        }
        return stance;
    }

    public void setStance(Stance stance) {
        if(stance == null) return;
        this.stance = stance;
    }

    public void switchStance() {
        switch (stance) {
            case OPPOSE:
                stance = Stance.NEUTRAL;
                break;
            case NEUTRAL:
                stance = Stance.SUPPORT;
                break;
            case SUPPORT:
                stance = Stance.OPPOSE;
                break;
        }
    }

    //Upgrades
    public Upgrade getUpgrade(String id) {
        return upgrades.get(id);
    }

    public List<Upgrade> getUpgrades() {
        List<Upgrade> list = new ArrayList<>();
        for(Upgrade u : upgrades.values()) {
            if(u.isAllowed(type)) list.add(u);
        }
        return list;
    }

    public boolean hasUpgrades() {
        return !getUpgrades().isEmpty();
    }

    public List<UpgradeExpansion> getUpgradeQueue() {
        return upgradeQueue;
    }

    public void setUpgradeQueue(List<UpgradeExpansion> queue) {
        this.upgradeQueue = queue;
    }

    public void enqueueUpgrade(Upgrade u) {
        if(upgradeQueue.size() == 3) return;
        upgradeQueue.add(new UpgradeExpansion(u));
    }

    public void addQueuedUpgrade(Upgrade u, int time) {
        if(upgradeQueue.size() == 3) return;
        upgradeQueue.add(new UpgradeExpansion(u, time));
    }

    public boolean cancelUpgradeQueue(int index) {
        if (index < 0 || index >= upgradeQueue.size()) {
            return false;
        }
        upgradeQueue.remove(index);
        return true;
    }

    public double getUpgradesUpkeep() {
        double total = 0;
        for(Upgrade u : upgrades.values()) {
            total+=u.getTotalUpkeep();
        }
        return total;
    }

    public double getRelocationCost(int province) {
        Province prov = SimpleFactions.getInstance().getProvinceManager().get(province);
        double cost = getTotalExpansionSpent();
        if(prov == null) return -1;
        Faction owner = prov.getOwner();
        if(owner == null) return Math.max(cost *= 0.15, 100);
        if(owner.getId().equalsIgnoreCase(host.getId())) return Math.max(cost *= 0.05, 100);
        return Math.max(cost *= 0.15, 100);
    }

    public double getElevationCost() {
        double scaled = getSize() * Cache.elevationSizeMultiplier;
        double powered = scaled <= 0 ? 0 : Math.pow(scaled, Cache.elevationExponent);
        return Cache.elevationBase + powered;
    }

    public double getEvictionCost() {
        return getElevationCost() * Cache.evictionMultiplier;
    }

    public boolean canBeEvicted(Player p) {
        if(isBase()) {
            if(p != null) Texts.send(p, "guild.evict.main-guild");
            return false;
        }
        if(isLeaderless()) {
            if(p != null) Texts.send(p, "guild.needs-leader");
            return false;
        }
        if(host.getGovernment().getMovementByMember(leader) != null) {
            if(p != null) Texts.send(p, "guild.evict.in-movement");
            return false;
        }
        return true;
    }

    public boolean canBeElevated(Player p) {
        return canBeElevated(p, Set.of(), Guild::getCapital);
    }

    /**
     * For a dissolve preview: {@code departed} are guilds that have already left the host, so they
     * no longer hold a capital this guild would share, and {@code capitalOf} gives each guild's
     * capital at that point (-1 once an earlier departure unseated it).
     */
    public boolean canBeElevated(Player p, Set<Guild> departed, java.util.function.ToIntFunction<Guild> capitalOf) {
        if(isBase()) {
            if(p != null) Texts.send(p, "guild.elevate.main-guild");
            return false;
        }
        if(isLeaderless()) {
            if(p != null) Texts.send(p, "guild.needs-leader");
            return false;
        }
        if(!host.hasFactionRule(Rules.CAN_HAVE_VASSALS)) {
            if(p != null) Texts.send(p, "guild.elevate.host-no-vassals");
            return false;
        }
        int own = capitalOf.applyAsInt(this);
        if(own != -1 && own == host.getCapital()) {
            if(p != null) Texts.send(p, "guild.elevate.capital-is-factions");
            return false;
        }
        for(Guild g : host.getGuildHandler().getGuilds()) {
            if(g.isBase()) continue;
            if(g.getId().equalsIgnoreCase(id)) continue;
            if(departed.contains(g)) continue;
            if(capitalOf.applyAsInt(g) == own) {
                if(p != null) Texts.send(p, "guild.elevate.capital-shared");
                return false;
            }
        }
        return true;
    }

    public void convert(GuildType type) {
        if (isBase()) {
            this.capital = getCapital();
            this.id = getId();
            this.leader = getLeader();
            keepHostLeaderCharacter();
            this.members = new ArrayList<>(getMembers());
            this.invites = new ArrayList<>(getInvites());
            if (this.name == null || this.name.isBlank()) {
                this.name = getName();
            }
            this.bannerPatterns = new ArrayList<>(getBannerPatterns());
            this.rgb = getRGB();
            this.bank = getBank();
            this.ledger = getLedger();
            this.wealth = getWealth();
            this.wealthModifiers = new ArrayList<>(getWealthModifiers());
            this.breakdown = getTradeBreakdown();
            this.stance = Stance.NEUTRAL;
            this.upgradeQueue = new ArrayList<>(getUpgradeQueue());
            createBanner();
        }

        this.type = type;

        for (Branch b : branches.values()) {
            if (!b.isAllowed(type)) {
                branches.put(
                    b.getGroup(),
                    new Branch(BranchLoader.getByGroup(this, b.getGroup()), b.getLevel())
                );
            }
        }

        for (Upgrade u : upgrades.values()) {
            if (!u.isAllowed(type)) {
                u.setLevel(0);
            }
        }
    }

    public Faction toLandless(boolean subjugate) {
        setCapital(-1);
        host.getGuildHandler().removeGuild(id);
        clearFavoursAndRepressions();
        Faction old = host;
        Faction landless = new Faction(this);
        host = landless;
        FactionManager.addFaction(landless);
        net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepGuildChanges.becameRealm(this, old, landless);
        if(subjugate) RelationManager.setRelation(null, RelationLoader.getElevationTarget(), landless, old, false);
        return landless;
    }

    public record RebelNation(Faction faction, String ownName) {}

    /**
     * Turns this guild into a new faction's main guild without dissolving its capital settlement.
     * Land is not moved here.
     */
    public RebelNation rebel() {
        if (host == null || host.getGuildHandler() == null) {
            return null;
        }
        String ownName = getOwnName();
        if (ownName == null || ownName.isBlank()) {
            ownName = format.formatName(id);
        }
        host.getGuildHandler().removeGuild(id, false, false);
        clearFavoursAndRepressions();
        Faction rebels = new Faction(this);
        FactionManager.addFaction(rebels);
        return new RebelNation(rebels, ownName);
    }

    public Faction elevate(boolean subjugate) {
        if(!canBeElevated(null)) return null;
        host.getGuildHandler().removeGuild(id);
        clearFavoursAndRepressions();
        Faction old = host;
        Faction elevated = new Faction(this);
        host = elevated;
        elevated.getProvinceHandler().addProvince(capital);
        InstallationTransferService.transfer(old, elevated, capital);
        old.getProvinceHandler().removeProvince(capital, false);
        FactionManager.addFaction(elevated);
        net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepGuildChanges.becameRealm(this, old, elevated);
        if(subjugate) RelationManager.setRelation(null, RelationLoader.getElevationTarget(), elevated, old, false);
        return elevated;
    }

    public boolean isBankrupt() {
        if (bank == null) {
            return false;
        }
        Double wealth = bank.getWealth();
        return wealth != null && wealth < 0;
    }

    public double getDividendPercent() {
        return dividendPercent;
    }

    public double setDividendPercent(double percent) {
        dividendPercent = clampDividendPercent(percent);
        return dividendPercent;
    }

    public double getDonationAmount() {
        return donationAmount;
    }

    /** {@code amount} is what the realm receives. Zero clears the pledge. Realm guilds cannot donate. */
    public double setDonationAmount(double amount) {
        donationAmount = isBase() ? 0.0 : clampDonation(amount);
        return donationAmount;
    }

    private static double clampDonation(double amount) {
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount <= 0) {
            return 0.0;
        }
        return Formatter.formatDouble(amount);
    }

    public List<String> getDividendEligibleSnapshot() {
        return new ArrayList<>(dividendEligible);
    }

    public List<String> getDividendEligibleMembers() {
        if (!Cache.dividendRequirePreviousTickMembership) {
            return new ArrayList<>(members);
        }
        Set<String> current = new HashSet<>();
        for (String member : members) {
            if (member != null) {
                current.add(member);
            }
        }
        List<String> eligible = new ArrayList<>();
        for (String name : dividendEligible) {
            if (name != null && current.contains(name)) {
                eligible.add(name);
            }
        }
        return eligible;
    }

    public void restoreDividendEligibility(List<String> members) {
        dividendEligible = new ArrayList<>(members);
    }

    public void refreshDividendEligibility() {
        dividendEligible = new ArrayList<>(members);
    }

    private static double clampDividendPercent(double percent) {
        if (Double.isNaN(percent) || Double.isInfinite(percent)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(100.0, percent));
    }

    public boolean canLiquidate() {
        return getSize() > 0;
    }


    public boolean isFavoured() {
        Boolean overlay = IncomePreviewContext.overlayFavoured(this);
        return overlay != null ? overlay : favoured;
    }

    public void setFavoured(boolean favoured) {
        this.favoured = favoured;
    }

    public boolean isRepressed() {
        Boolean overlay = IncomePreviewContext.overlayRepressed(this);
        return overlay != null ? overlay : repressed;
    }

    public void setRepressed(boolean repressed) {
        this.repressed = repressed;
    }

    private void clearFavoursAndRepressions() {
        favoured = false;
        repressed = false;
    }

    /** The stored member key equal to {@code key}, or null; keys match exactly. */
    public static String find(List<String> keys, String key) {
        if(key == null || keys == null) return null;
        for(String stored : keys) {
            if(key.equals(stored)) return stored;
        }
        return null;
    }
}
