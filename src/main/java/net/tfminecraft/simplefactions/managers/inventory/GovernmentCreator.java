package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.identity.Members;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.loaders.PoliticalActionLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.handler.TaxHandler;
import net.tfminecraft.simplefactions.utils.EconomicImpact;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.utils.LoreWriter;
import net.tfminecraft.simplefactions.utils.Represents;
import net.tfminecraft.simplefactions.utils.Wealth;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.enums.Rules;
import net.tfminecraft.simplefactions.enums.Scope;
import net.tfminecraft.simplefactions.enums.Stance;
import net.tfminecraft.simplefactions.government.Council;
import net.tfminecraft.simplefactions.government.Government;
import net.tfminecraft.simplefactions.government.StabilityModifier;
import net.tfminecraft.simplefactions.government.stability.StabilityDebuffs;
import net.tfminecraft.simplefactions.government.stability.StabilityFacts;
import net.tfminecraft.simplefactions.government.stability.StabilityFacts.Body;
import net.tfminecraft.simplefactions.government.stability.StabilityMath;
import net.tfminecraft.simplefactions.government.stability.StabilityReport;
import net.tfminecraft.simplefactions.government.stability.StabilityTuning;
import net.tfminecraft.simplefactions.government.stability.StateStability;
import net.tfminecraft.simplefactions.government.election.Candidate;
import net.tfminecraft.simplefactions.government.movement.Action;
import net.tfminecraft.simplefactions.government.movement.PoliticalAction;
import net.tfminecraft.simplefactions.government.proposal.Proposal;
import net.tfminecraft.simplefactions.government.proposal.TaxLawChange;
import net.tfminecraft.simplefactions.government.proposal.TaxTarget;
import net.tfminecraft.simplefactions.managers.RelationManager;
import net.tfminecraft.simplefactions.keys.Keys;
import net.tfminecraft.simplefactions.laws.LawGroup;
import net.tfminecraft.tlibs.TLibs;

public class GovernmentCreator {
    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createGovernmentItem(Faction f) { return createGovernmentItem(null, f); }

    public ItemStack createGovernmentItem(Player p, Faction f) {
        ItemStack item = new ItemStack(Material.WRITABLE_BOOK);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.faction.government"));
        List<String> lore = new ArrayList<String>();
        Government gov = f.getGovernment();
        MenuText.add(lore, "menu.faction.ruler", "title", f.getRulerTitle(), "leader", Texts.name(Members.display(p, f.getLeader())));
        double power = Formatter.formatDouble(gov.getPower());
        double maxPower = Formatter.formatDouble(gov.getMaxPower());
        double gain = Formatter.formatDouble(gov.getPowerGain());
        MenuText.add(lore, "menu.faction.admin-power", "power", FactionCreator.number(power), "max", FactionCreator.number(maxPower),
                "gain", gov.getPowerGain() >= 0 ? "+" + gain : FactionCreator.number(gain));
        lore.add(" ");
        MenuText.add(lore, "menu.faction.ruling-system", "system", f.getGovernmentString());
        MenuText.add(lore, "menu.faction.leader-elections", "answer", FactionCreator.tick(gov.hasLeaderElections()));
        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createCouncilItem(Faction f) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.council.name"));
        List<String> lore = new ArrayList<String>();
        Government gov = f.getGovernment();
        MenuText.add(lore, "menu.council.selection", "selection", gov.getCouncil().getType().getDisplay());
        MenuText.add(lore, "menu.faction.council-size", "members", gov.getCouncil().getCurrentSize(), "max", gov.getCouncil().getMaxSize());
        lore.add(" ");
        MenuText.add(lore, "menu.faction.council-elections", "answer", FactionCreator.tick(gov.hasCouncilElections()));
        if(gov.getCouncil().getCurrentSize() > 0) {
            MenuText.add(lore, "menu.faction.council-members");
            for(String member : gov.getCouncilMembers()) {
                MenuText.add(lore, "menu.faction.council-member", "member", Texts.name(Members.display(member)),
                        "represents", MenuText.coloured(Represents.represents(f, member)));
            }
        }
        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createElectionItem(Player p, Faction f) {
        ItemStack item = TLibs.getItemAPI().getCreator().getItemFromPath("ia.iasurvival:letter");
        ItemMeta m = item.getItemMeta();
        Government gov = f.getGovernment();

        m.setDisplayName(MenuText.name("menu.election.name"));
        List<String> lore = new ArrayList<>();

        if (gov.hasElection()) {
            MenuText.add(lore, "menu.election.in-progress");
            MenuText.add(lore, "menu.election.ends", "time", gov.getTimeUntilElectionEnds());
        } else {
            MenuText.add(lore, "menu.election.next", "time", gov.getTimeUntilNextElection());
            MenuText.add(lore, "menu.election.last", "date", gov.getLastElectionString());

            Map<Candidate, Map<String, Integer>> prev = gov.getElection().getPreviousVotes();

            // Leader results
            if (gov.hasLeaderElections() && !prev.get(Candidate.LEADER).isEmpty()) {
                lore.add("");
                MenuText.add(lore, "menu.election.leader-results");

                int totalVotes = prev.get(Candidate.LEADER).values().stream().mapToInt(i -> i).sum();
                List<String> winners = gov.getElection().getWinners(Candidate.LEADER);

                int i = 1;
                for (String name : winners) {
                    int votes = prev.get(Candidate.LEADER).getOrDefault(name, 0);

                    String color;
                    if (f.isLeader(name)) {
                        color = "menu.election.result-holds"; // current leader
                    } else if (f.canBecomeLeader(name)) {
                        color = "menu.election.result-eligible";
                    } else {
                        color = "menu.election.result-ineligible";
                    }

                    lore.add(formatElectionLine(i++, Members.display(name), votes, totalVotes, color));
                }

            }

            // Council results
            if (gov.hasCouncilElections()
                    && gov.getCouncil().getType() == Rules.ELECTED_COUNCIL
                    && !prev.get(Candidate.COUNCIL).isEmpty()) {

                lore.add("");
                MenuText.add(lore, "menu.election.council-results");

                int totalVotes = prev.get(Candidate.COUNCIL).values().stream().mapToInt(i -> i).sum();
                List<String> winners = gov.getElection().getWinners(Candidate.COUNCIL);

                int i = 1;
                for (String name : winners) {
                    int votes = prev.get(Candidate.COUNCIL).getOrDefault(name, 0);

                    String color;
                    if (gov.getCouncil().isMember(name)) {
                        color = "menu.election.result-holds"; // current council member
                    } else if (gov.getCouncil().canBeMember(name, true, false)) {
                        color = "menu.election.result-eligible";
                    } else {
                        color = "menu.election.result-ineligible";
                    }

                    lore.add(formatElectionLine(i++, Members.display(name), votes, totalVotes, color));
                }
            }
        }

        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }

    private String formatElectionLine(int index, String name, int votes, int totalVotes, String nameColor) {
        int percent = totalVotes > 0 ? (votes * 100) / totalVotes : 0;

        return MenuText.text(nameColor, "place", index, "name", Texts.name(name), "percent", percent);
    }


    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createStabilityItem(Faction f) {
        ItemStack item = IconGetter.getIconOrDefault("stability", Material.BLACK_DYE);
        ItemMeta m = item.getItemMeta();
        StabilityReport report = f.getGovernment().stateReport();
        String color = report.status.getListColor();
        paint(m, MenuText.name("menu.state.name", "status", MenuText.coloured(color + report.status.getLabel()),
                "stability", MenuText.coloured(color + num(report.stability) + "%")), stabilityLore(f, report));
        item.setItemMeta(m);
        return item;
    }

    public ItemStack createLegitimacyItem(Faction f) {
        ItemStack item = IconGetter.getIconOrDefault("overlord", Material.BLACK_DYE);
        ItemMeta m = item.getItemMeta();
        StabilityReport report = f.getGovernment().stateReport();
        String color = scoreColor(report.legitimacy);
        paint(m, MenuText.name("menu.state.legitimacy-name", "legitimacy", MenuText.coloured(color + num(report.legitimacy) + "%")), legitimacyLore(f, report));
        item.setItemMeta(m);
        return item;
    }

    private List<String> stabilityLore(Faction faction, StabilityReport report) {
        StabilityFacts facts = StateStability.facts(faction);
        List<String> lore = new ArrayList<>();
        double legitimacyCost = StabilityMath.curve(report.legitimacy);
        MenuText.add(lore, legitimacyCost > 0.05 ? "menu.state.legitimacy-cost" : "menu.state.legitimacy-no-cost", "amount", num(legitimacyCost));
        MenuText.add(lore, report.weakStateMalus > 0 ? "menu.state.weak-cost" : "menu.state.weak-no-cost", "amount", num(report.weakStateMalus));
        if (report.weakStateMalus > 0) {
            MenuText.add(lore, "menu.state.weak-size", "size", num(report.requiredLevels));
        }
        if (report.overextension > 0) {
            MenuText.add(lore, "menu.state.provinces", "amount", num(report.overextension));
        }
        Government government = faction.getGovernment();
        if (government != null && government.getStabilityModifiers() != null) {
            for (StabilityModifier modifier : government.getStabilityModifiers()) {
                if (modifier == null) {
                    continue;
                }
                MenuText.add(lore, modifier.getModifier() >= 0 ? "menu.state.modifier-good" : "menu.state.modifier-bad",
                        "modifier", modifier.getName(), "amount", num(modifier.getModifier()));
            }
        }
        if (facts.bankrupt) {
            MenuText.add(lore, "menu.state.bankrupt");
        }
        List<String> effects = effectLines(report, StabilityTuning.get());
        if (!effects.isEmpty()) {
            lore.add(" ");
            MenuText.add(lore, "menu.effects-header");
            lore.addAll(effects);
        }
        return lore;
    }

    private List<String> legitimacyLore(Faction faction, StabilityReport report) {
        StabilityTuning tuning = StabilityTuning.get();
        StabilityFacts facts = StateStability.facts(faction);
        List<String> lore = new ArrayList<>();
        lore.add(legitimacyStanding(report.legitimacy));
        List<String> stances = stanceLines(facts, tuning);
        if (!stances.isEmpty()) {
            lore.add(" ");
            MenuText.add(lore, "menu.state.stances-header");
            lore.addAll(stances);
        }
        lore.add(" ");
        MenuText.add(lore, "menu.effects-header");
        double legitimacyCost = StabilityMath.curve(report.legitimacy);
        MenuText.add(lore, legitimacyCost > 0.05 ? "menu.state.stability-cost" : "menu.state.stability-no-cost", "amount", num(legitimacyCost));
        return lore;
    }

    private static List<String> stanceLines(StabilityFacts facts, StabilityTuning tuning) {
        double base = StabilityMath.baseLegitimacy(facts, tuning);
        int population = 0;
        for (Body body : facts.guilds) {
            if (body != null && !body.realm) {
                population += Math.max(0, body.members);
            }
        }
        for (Body vassal : facts.vassals) {
            if (vassal != null) {
                population += Math.max(0, vassal.members);
            }
        }
        List<String> lines = new ArrayList<>();
        if (population <= 0) {
            return lines;
        }
        double room = Math.max(0, 100 - base);
        for (Body body : facts.guilds) {
            if (body == null || body.realm) {
                continue;
            }
            lines.add(stanceLine(body.name, body.stance, body.members, false, room, population, tuning));
        }
        for (Body vassal : facts.vassals) {
            lines.add(stanceLine(vassal.name, vassal.stance, vassal.members, true, room, population, tuning));
        }
        return lines;
    }

    private static String stanceLine(String name, String stance, int members, boolean vassal, double room, int population, StabilityTuning tuning) {
        String word = MenuText.text(switch (stance == null ? "" : stance.toUpperCase()) {
            case "OPPOSE" -> "menu.state.oppose";
            case "NEUTRAL" -> "menu.state.neutral";
            default -> "menu.state.support";
        });
        double effect = population <= 0 ? 0 : room * Math.max(0, members) * StabilityMath.weight(stance, tuning) / population;
        return MenuText.text(vassal ? "menu.state.stance-vassal" : "menu.state.stance",
                "name", name == null || name.isBlank() ? MenuText.word("menu.state.unnamed-guild") : name,
                "stance", MenuText.coloured(word), "amount", num(effect));
    }

    private static List<String> effectLines(StabilityReport report, StabilityTuning tuning) {
        List<String> lines = new ArrayList<>();
        double taxPenalty = (1 - report.status.getTaxFactor()) * 100;
        double foreign = StabilityDebuffs.foreignTradeBonus(report.stability, tuning) * 100;
        double adminPenalty = (1 - StabilityDebuffs.adminFactor(report.stability, tuning)) * 100;
        double upkeepIncrease = (StabilityDebuffs.upkeepFactor(report.stability, tuning) - 1) * 100;
        double deJure = StabilityDebuffs.deJureBonus(report.stability, tuning);
        double prestige = StabilityDebuffs.prestigeMalus(report.stability, tuning);
        double outputPenalty = Math.max(0, 100 - report.stability);
        penalty(lines, "menu.state.tax-efficiency", taxPenalty);
        penalty(lines, "menu.state.foreign-trade-power", foreign);
        penalty(lines, "menu.state.admin-power-gain", adminPenalty);
        penalty(lines, "menu.state.max-admin-power", adminPenalty);
        penalty(lines, "menu.state.max-diplomatic-capacity", adminPenalty);
        penalty(lines, "menu.state.law-upkeep", upkeepIncrease);
        penalty(lines, "menu.state.de-jure", deJure);
        penalty(lines, "menu.state.prestige", prestige);
        penalty(lines, "menu.state.output", outputPenalty);
        if (!report.status.canWageWar()) {
            MenuText.add(lines, "menu.state.no-offensive-war");
        }
        if (!report.status.canFormTitles()) {
            MenuText.add(lines, "menu.state.no-title-formation");
        }
        if (report.illegitimate) {
            MenuText.add(lines, "menu.state.movement-organization", "factor", num(tuning.movementGainMultiplier));
        }
        return lines;
    }

    private static void penalty(List<String> lines, String key, double amount) {
        if (amount <= 0.05) {
            return;
        }
        MenuText.add(lines, key, "amount", num(amount));
    }

    static String legitimacyStanding(double legitimacy) {
        if (legitimacy < 50) {
            return MenuText.text("menu.state.illegitimate");
        }
        if (legitimacy < 65) {
            return MenuText.text("menu.state.contested");
        }
        return MenuText.text("menu.state.legitimate");
    }

    static void paint(ItemMeta meta, String name, List<String> lore) {
        meta.setDisplayName(name);
        meta.setLore(lore);
    }
    static String scoreColor(double score) {
        if (score >= 75) return "#45c46f";
        if (score >= 50) return "#d1b43f";
        return "#d13530";
    }

    static String num(double value) {
        double rounded = Math.round(value * 10.0) / 10.0;
        if (rounded == (long) rounded) {
            return Long.toString((long) rounded);
        }
        return Double.toString(rounded);
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    public ItemStack createStanceItem(Faction f, Guild guild) {
        return createStanceItem(f, guild, true);
    }

    @SuppressWarnings("deprecation")
    public ItemStack createStanceItem(Faction f, Guild guild, boolean canChange) {
        Stance stance = guild.getStance(f);
        ItemStack item = new ItemStack(Material.YELLOW_CONCRETE);
        if(stance == Stance.OPPOSE) item = new ItemStack(Material.RED_CONCRETE);
        else if(stance == Stance.SUPPORT) item = new ItemStack(Material.GREEN_CONCRETE);
        ItemMeta m = item.getItemMeta();
        List<String> lore = new ArrayList<String>();
        if (canChange) MenuText.click(lore, "menu.click.change");
        else MenuText.add(lore, "menu.government.stance-leader-only");
        paint(m, stance.getDisplay(), lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, guild.getId());
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createToggleRefuseButton(Player p, Faction f) {
        boolean refuse = f.getGovernment().getCouncil().refuses(Members.key(p));
        ItemStack item = TLibs.getItemAPI().getCreator().getItemsAdderItem(refuse ? "mcicons:icon_cancel" : "mcicons:icon_confirm");
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.council.toggle"));
        List<String> lore = new ArrayList<String>();
        if(refuse) {
            MenuText.add(lore, "menu.council.refusing");
        } else {
            MenuText.add(lore, "menu.council.open");
        }
        lore.add("");
        MenuText.click(lore, "menu.click.toggle");
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, f.getId());
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createTaxTypeItem(Player p, Faction f, TaxTarget target, boolean proposalView) {
        ItemStack item = new ItemStack(Material.GOLD_INGOT);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.report.tax", "tax", target.getDisplayName()));
        List<String> lore = new ArrayList<String>();
        if(target == TaxTarget.GUILD_ID || target == TaxTarget.VASSAL_ID || target == TaxTarget.TARIFF_ID) {
            MenuText.click(lore, proposalView ? "menu.click.view-options" : "menu.click.view-specific-rates");
        } else {
            Government gov = f.getGovernment();
            Proposal proposal = new Proposal(Members.key(p), gov);
            proposal.setTaxProposal(new TaxLawChange(target, "all", 50));
            if(gov.canProposeOrStartMovement(p) && gov.canBeProposed(proposal)) {
                MenuText.add(lore, "menu.tax.rate", "rate", f.getTaxRate(target, null, false), "effective", f.getTaxRate(target, null, true));
                if(proposalView) MenuText.add(lore, "menu.tax.propose", "tax", target.getDisplayName());
            }
            else if(proposalView) MenuText.add(lore, "menu.government.target-taken");
        }
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, target.name());
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createSpecificTaxItem(Player p, Faction f, String id, TaxTarget target) {
        String name = "";
        ItemStack item = new ItemStack(Material.GOLD_INGOT);
        if(target == TaxTarget.GUILD_ID) {
            Guild g = FactionManager.getGuildByString(id);
            if(g == null) return null;
            name = g.getName();
            item = g.getBanner().clone();
        } else if(target == TaxTarget.VASSAL_ID) {
            Faction vassal = FactionManager.getByString(id);
            if(vassal == null) return null;
            name = vassal.getName();
            item = vassal.getBanner().clone();
        } else if(target == TaxTarget.TARIFF_ID) {
            Faction faction = FactionManager.getByString(id);
            if(faction == null) return null;
            name = faction.getName();
            item = faction.getBanner().clone();
        }
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.faction.name", "faction", Texts.name(name)));
        List<String> lore = new ArrayList<String>();
        TaxHandler taxHandler = f.getTaxHandler();
        double taxRate = taxHandler.getTaxRate(target, id, false);
        TaxTarget baseTarget = switch(target) {
            case GUILD_ID -> TaxTarget.GUILDS;
            case VASSAL_ID -> TaxTarget.VASSALS;
            case TARIFF_ID -> TaxTarget.TARIFFS;
            default -> target;
        };
        double baseRate = taxHandler.getTaxRate(baseTarget, null, false);
        if(taxHandler.hasSpecificTax(baseTarget, id)) {
            MenuText.add(lore, "menu.tax.rate", "rate", taxRate, "effective", f.getTaxRate(target, id, true));
        } else {
            MenuText.add(lore, target == TaxTarget.TARIFF_ID ? "menu.tax.no-specific-tariff" : "menu.tax.no-specific-tax");
        }
        MenuText.add(lore, "menu.proposal.base-rate", "rate", baseRate);
        Government gov = f.getGovernment();
        Proposal proposal = new Proposal(Members.key(p), gov);
        proposal.setTaxProposal(new TaxLawChange(target, id, 50));
        if(gov.canProposeOrStartMovement(p) && gov.canBeProposed(proposal)) MenuText.click(lore, "menu.click.propose-change");
        else MenuText.add(lore, "menu.government.target-taken");
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, id);
        m.getPersistentDataContainer().set(Keys.SECONDARY_STRING_KEY, PersistentDataType.STRING, target.name());
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createProposalItem(Player p, Faction f) {
        ItemStack item = new ItemStack(Material.WRITABLE_BOOK);
        ItemMeta m = item.getItemMeta();
        Government gov = f.getGovernment();
        m.setDisplayName(MenuText.name(gov.isCouncilMember(p) ? "menu.government.new-proposal" : "menu.government.new-movement"));
        List<String> lore = new ArrayList<String>();
        if(gov.isCouncilMember(p)) {
            MenuText.add(lore, "menu.government.new-proposal-lore");
            MenuText.add(lore, "menu.government.your-proposals", "proposals", gov.getCouncil().getCurrentProposals(Members.key(p)));
        } else {
            MenuText.add(lore, "menu.government.new-movement-lore");
        }
        if(gov.canProposeOrStartMovement(p) && gov.getMovementByMember(Members.key(p)) == null) MenuText.click(lore, "menu.click.start");
        else MenuText.add(lore, "menu.government.cannot-start");
        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createProposalListItem(Player p, Faction f) {
        ItemStack item = new ItemStack(Material.BOOKSHELF);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.report.current-proposals"));
        List<String> lore = new ArrayList<String>();
        Government gov = f.getGovernment();
        int count = gov.getCouncil().getProposalHandler().getProposals().size();
        MenuText.add(lore, "menu.government.active-proposals", "proposals", count);
        lore.add("");
        MenuText.click(lore, "menu.click.view");
        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createMovementListItem(Player p, Faction f) {
        ItemStack item = new ItemStack(Material.BLAZE_POWDER);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.list-name"));
        List<String> lore = new ArrayList<String>();
        Government gov = f.getGovernment();
        int count = gov.getMovements().size();
        MenuText.add(lore, "menu.movement.count", "movements", count);
        lore.add("");
        MenuText.add(lore, "menu.movement.list-lore");
        lore.add("");
        MenuText.click(lore, "menu.click.view");
        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }

    // Existing configuration identifies offline profiles by player name, not UUID.
    @SuppressWarnings("deprecation")
    public ItemStack createCouncilMemberItem(Player player, Faction f, int slot) {
        Council council = f.getGovernment().getCouncil();
        List<String> members = council.getMembers();
        
        String memberName = slot < members.size() ? members.get(slot) : null;
        boolean isEmpty = memberName == null;
        boolean isLeader = Members.is(player, f.getLeader());
        boolean canModify = isLeader && (
            council.getType().equals(Rules.APPOINTED_COUNCIL) ||
            council.getType().equals(Rules.WEALTH_BASED_COUNCIL) ||
            council.getType().equals(Rules.ELECTED_COUNCIL)
        );
        
        // Check if this slot can be appointed to (only next empty slot)
        boolean isNextEmpty = slot == members.size();
        boolean isOccupied = !isEmpty;
        boolean canAppoint = canModify && (isNextEmpty || isOccupied);
        
        ItemStack item;
        if(isEmpty) {
            if(canAppoint) {
                item = new ItemStack(Material.GREEN_CONCRETE);
            } else {
                // Can't appoint yet - not next in order
                item = new ItemStack(Material.RED_CONCRETE);
            }
        } else {
            item = new ItemStack(Material.PLAYER_HEAD);
            ItemMeta skullMeta = item.getItemMeta();
            MemberHeads.apply(skullMeta, memberName);
            item.setItemMeta(skullMeta);
        }
        
        ItemMeta m = item.getItemMeta();
        m.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        
        if(isEmpty) {
            m.setDisplayName(MenuText.name("menu.council.empty-seat"));
            List<String> lore = new ArrayList<>();
            if(canAppoint) {
                MenuText.click(lore, "menu.click.appoint-member");
            } else {
                MenuText.add(lore, "menu.council.fill-in-order");
            }
            m.setLore(lore);
        } else {
            m.setDisplayName(MenuText.name("menu.member", "member", Texts.name(Members.display(memberName))));
            List<String> lore = new ArrayList<>();
            
            // Display wealth and ranking
            double wealth = Wealth.wealth(memberName);
            List<String> topByWealth = Wealth.topWealth(f, true);
            int ranking = topByWealth.indexOf(memberName) + 1;
            addStanding(lore, f, memberName, wealth, ranking);
            lore.add("");
            
            // Display why they have their seat
            Rules councilType = council.getType();
            if(councilType.equals(Rules.APPOINTED_COUNCIL)) {
                MenuText.add(lore, "menu.council.appointed");
            } else if(councilType.equals(Rules.WEALTH_BASED_COUNCIL)) {
                MenuText.add(lore, "menu.council.wealth-based");
            } else if(councilType.equals(Rules.ELECTED_COUNCIL)) {
                MenuText.add(lore, "menu.council.elected");
            }
            
            lore.add("");
            
            // Add modify option if leader
            if(canModify) {
                MenuText.click(lore, "menu.click.replace");
                if(councilType.equals(Rules.APPOINTED_COUNCIL)) {
                    MenuText.add(lore, "menu.council.vacate");
                }
            }
            
            m.setLore(lore);
        }
        
        // Store member name and slot in persistent data
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, 
            memberName != null ? memberName : "");
        m.getPersistentDataContainer().set(Keys.INT, PersistentDataType.INTEGER, slot);
        
        item.setItemMeta(m);
        return item;
    }

    // Existing configuration identifies offline profiles by player name, not UUID.
    @SuppressWarnings("deprecation")
    public ItemStack createPotentialMemberItem(Player player, Faction f, String member, int slot) {
        
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta skullMeta = item.getItemMeta();
        MemberHeads.apply(skullMeta, member);
        item.setItemMeta(skullMeta);
        
        
        ItemMeta m = item.getItemMeta();
        m.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);

        m.setDisplayName(MenuText.name("menu.member", "member", Texts.name(Members.display(member))));
        List<String> lore = new ArrayList<>();
        
        // Display wealth and ranking
        double wealth = Wealth.wealth(member);
        List<String> topByWealth = Wealth.topWealth(f, true);
        int ranking = topByWealth.indexOf(member) + 1;
        addStanding(lore, f, member, wealth, ranking);
        lore.add("");

        MenuText.click(lore, "menu.click.replace");
        
        m.setLore(lore);
        
        // Store member name and slot in persistent data
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, member);
        m.getPersistentDataContainer().set(Keys.INT, PersistentDataType.INTEGER, slot);
        
        item.setItemMeta(m);
        return item;
    }

    /** Whose interests a member of the council speaks for, and how rich they are. */
    private static void addStanding(List<String> lore, Faction f, String member, double wealth, int ranking) {
        MenuText.add(lore, "menu.council.represents", "represents", MenuText.coloured(Represents.represents(f, member)));
        MenuText.add(lore, "menu.wealth.total", "wealth", Formatter.formatDouble(wealth) + "d");
        MenuText.add(lore, "menu.council.ranking", "place", ranking, "members", f.getMembers().size());
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createStartCouncilButton(Player p, Faction f) {
        ItemStack item = new ItemStack(Material.EMERALD);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.council.start-meeting"));
        List<String> lore = new ArrayList<String>();
        MenuText.click(lore, "menu.click.start");
        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createCurrentProposalItem(Player p, Faction f, Proposal proposal) {
        ItemStack item = new ItemStack(Material.BOOK);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name(proposal.isLawProposal() ? "menu.proposal.law-name"
                : proposal.isFeeProposal() ? "menu.proposal.fee-name" : "menu.proposal.tax-name"));
        List<String> lore = new ArrayList<String>();
        MenuText.add(lore, "menu.proposal.by", "member", Texts.name(Members.display(proposal.getProposer())));
        LoreWriter.applyProposalLore(proposal, lore, p, f, m);
        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createProposalTypeItem(String type) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta m = item.getItemMeta();
        if(type.equalsIgnoreCase("law")) {
            m.setDisplayName(MenuText.name("menu.proposal.law-name"));
            List<String> lore = new ArrayList<String>();
            MenuText.add(lore, "menu.proposal.law-lore");
            m.setLore(lore);
        } else if(type.equalsIgnoreCase("tax")) {
            m.setDisplayName(MenuText.name("menu.proposal.tax-name"));
            List<String> lore = new ArrayList<String>();
            MenuText.add(lore, "menu.proposal.tax-lore");
            m.setLore(lore);
        } else if(type.equalsIgnoreCase("fee")) {
            m.setDisplayName(MenuText.name("menu.proposal.vehicle-fee-name"));
            List<String> lore = new ArrayList<String>();
            MenuText.add(lore, "menu.proposal.fee-lore");
            m.setLore(lore);
        } else if(type.equalsIgnoreCase("political")) {
            m.setDisplayName(MenuText.name("menu.proposal.political-name"));
            List<String> lore = new ArrayList<String>();
            MenuText.add(lore, "menu.proposal.political-lore");
            m.setLore(lore);
        }
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createPoliticalProposalTypeItem(Player p, Faction f, Action action) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.action-name", "action", action.getDisplay()));
        List<String> lore = new ArrayList<String>();
        MenuText.add(lore, "menu.proposal.to-do", "action", action.getDisplay());
        PoliticalAction politicalAction = PoliticalActionLoader.getByAction(action);
        lore.addAll(politicalAction.getDescription());
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, action.name());
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createWarPeaceSelectItem(War war, Action action) {
        ItemStack item = new ItemStack(Material.IRON_SWORD, 1);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(war.getName());
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.action-line", "action", action.getDisplay());
        MenuText.click(lore, "menu.click.select-war");
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, String.valueOf(war.getId()));
        item.setItemMeta(m);
        return item;
    }

    // Preserve the existing additional-tooltip component selection and legacy item text; hiding the whole tooltip is different.
    @SuppressWarnings({"deprecation"})
    public ItemStack createFavourRepressEntryButton() {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta m = item.getItemMeta();
        m.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        m.setDisplayName(MenuText.name("menu.favour.main-name"));
        List<String> lore = new ArrayList<String>();
        MenuText.add(lore, "menu.favour.main-lore");
        lore.add("");
        MenuText.click(lore, "menu.click.open");
        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createFavourButton() {
        ItemStack item = TLibs.getItemAPI().getCreator().getItemsAdderItem("mcicons:icon_confirm");
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.favour.favour-name"));
        List<String> lore = new ArrayList<String>();
        MenuText.add(lore, "menu.favour.favour-lore");
        lore.add("");
        MenuText.click(lore, "menu.click.manage");
        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createRepressButton() {
        ItemStack item = TLibs.getItemAPI().getCreator().getItemsAdderItem("mcicons:icon_cancel");
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.favour.repress-name"));
        List<String> lore = new ArrayList<String>();
        MenuText.add(lore, "menu.favour.repress-lore");
        lore.add("");
        MenuText.click(lore, "menu.click.manage");
        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createGuildsTypeButton(boolean favour) {
        ItemStack item = new ItemStack(Material.WRITABLE_BOOK);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.faction.guilds"));
        List<String> lore = new ArrayList<String>();
        Scope scope = favour ? Scope.FAVOURED_GUILDS : Scope.REPRESSED_GUILDS;
        if(Cache.baseEffects.containsKey(scope)) {
            LoreWriter.writeEffect(scope, Cache.baseEffects.get(scope), lore);
            lore.add("");
        }
        MenuText.click(lore, "menu.click.view-guilds");
        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createVassalsTypeButton(boolean favour) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.favour.vassals"));
        List<String> lore = new ArrayList<String>();
        Scope scope = favour ? Scope.FAVOURED_VASSALS : Scope.REPRESSED_VASSALS;
        if(Cache.baseEffects.containsKey(scope)) {
            LoreWriter.writeEffect(scope, Cache.baseEffects.get(scope), lore);
            lore.add("");
        }
        MenuText.click(lore, "menu.click.view-vassals");
        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createFavourRepressGuildItem(Player p, Faction f, Guild guild, boolean isFavourMode) {
        ItemStack item = guild.getBanner().clone();
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.guild.name", "guild", Texts.name(guild.getName())));
        List<String> lore = new ArrayList<String>();
        
        Government gov = f.getGovernment();
        
        if(isFavourMode) {
            if(guild.isFavoured()) {
                MenuText.add(lore, "menu.favour.favoured");
            } else {
                MenuText.add(lore, "menu.favour.not-favoured");
            }
            
            if(gov.canFavour(guild)) {
                MenuText.add(lore, "menu.favour.if-toggled");
                EconomicImpact.applyFavourRepressChange(lore, p, f, guild, isFavourMode, false, m, false);
                if(f.isLeader(Members.key(p))) {
                    if(!guild.isFavoured()) {
                        MenuText.add(lore, "menu.favour.upkeep", "upkeep", guild.getRepressFavourCost());
                    }
                    lore.add("");
                    MenuText.click(lore, "menu.click.toggle");
                }
            } else if(f.isLeader(Members.key(p))) {
                lore.add("");
                if(guild.isRepressed()) {
                    MenuText.add(lore, "menu.favour.guild-is-repressed");
                } else {
                    MenuText.add(lore, "menu.favour.no-guild-favour");
                }
            }
        } else {
            if(guild.isRepressed()) {
                MenuText.add(lore, "menu.favour.repressed");
            } else {
                MenuText.add(lore, "menu.favour.not-repressed");
            }
            
            if(gov.canRepress(guild)) {
                MenuText.add(lore, "menu.favour.if-toggled");
                EconomicImpact.applyFavourRepressChange(lore, p, f, guild, isFavourMode, false, m, false);
                if(f.isLeader(Members.key(p))) {
                    if(!guild.isRepressed()) {
                        MenuText.add(lore, "menu.favour.upkeep", "upkeep", guild.getRepressFavourCost());
                    }
                    lore.add("");
                    MenuText.click(lore, "menu.click.toggle");
                }
            } else if(f.isLeader(Members.key(p))) {
                lore.add("");
                if(guild.isFavoured()) {
                    MenuText.add(lore, "menu.favour.guild-is-favoured");
                } else {
                    MenuText.add(lore, "menu.favour.no-guild-repress");
                }
            }
        }
        
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, guild.getId());
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createFavourRepressVassalItem(Player p, Faction f, Faction vassal, boolean isFavourMode) {
        Guild mainGuild = vassal.getOrCreateMainGuild();
        ItemStack item = vassal.getBanner().clone();
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.faction.name", "faction", Texts.name(vassal.getName())));
        List<String> lore = new ArrayList<String>();
        
        Government gov = f.getGovernment();
        
        if(isFavourMode) {
            if(mainGuild.isFavoured()) {
                MenuText.add(lore, "menu.favour.favoured");
            } else {
                MenuText.add(lore, "menu.favour.not-favoured");
            }
            
            if(gov.canFavour(mainGuild)) {
                MenuText.add(lore, "menu.favour.if-toggled");
                EconomicImpact.applyFavourRepressChange(lore, p, f, mainGuild, isFavourMode, false, m, false);
                if(f.isLeader(Members.key(p))) {
                    if(!mainGuild.isFavoured()) {
                        MenuText.add(lore, "menu.favour.upkeep", "upkeep", mainGuild.getRepressFavourCost());
                    }
                    lore.add("");
                    MenuText.click(lore, "menu.click.toggle");
                }
            } else if(f.isLeader(Members.key(p))) {
                lore.add("");
                if(mainGuild.isRepressed()) {
                    MenuText.add(lore, "menu.favour.vassal-is-repressed");
                } else {
                    MenuText.add(lore, "menu.favour.no-vassal-favour");
                }
            }
        } else {
            if(mainGuild.isRepressed()) {
                MenuText.add(lore, "menu.favour.repressed");
            } else {
                MenuText.add(lore, "menu.favour.not-repressed");
            }
            
            if(gov.canRepress(mainGuild)) {
                MenuText.add(lore, "menu.favour.if-toggled");
                EconomicImpact.applyFavourRepressChange(lore, p, f, mainGuild, isFavourMode, false, m, false);
                if(f.isLeader(Members.key(p))) {
                    lore.add("");
                    if(!mainGuild.isRepressed()) {
                        MenuText.add(lore, "menu.favour.upkeep", "upkeep", mainGuild.getRepressFavourCost());
                    }
                    MenuText.click(lore, "menu.click.toggle");
                }
            } else if(f.isLeader(Members.key(p))) {
                lore.add("");
                if(mainGuild.isFavoured()) {
                    MenuText.add(lore, "menu.favour.vassal-is-favoured");
                } else {
                    MenuText.add(lore, "menu.favour.no-vassal-repress");
                }
            }
        }
        
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, vassal.getId());
        item.setItemMeta(m);
        return item;
    }
}
