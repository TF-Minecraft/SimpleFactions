package net.tfminecraft.simplefactions.government;

import net.tfminecraft.simplefactions.identity.Members;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.checkerframework.checker.units.qual.t;

import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.war.civilwar.CivilWarHostMovementRules;
import net.tfminecraft.simplefactions.war.resolution.CouncilPeaceQueries;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.database.CauseData;
import net.tfminecraft.simplefactions.database.GovernmentData;
import net.tfminecraft.simplefactions.database.MovementData;
import net.tfminecraft.simplefactions.database.PoolData;
import net.tfminecraft.simplefactions.database.ProposalData;
import net.tfminecraft.simplefactions.database.StabilityModifierData;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.loaders.PoliticalActionLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.LogManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.utils.Wealth;
import net.tfminecraft.simplefactions.enums.FactionModifiers;
import net.tfminecraft.simplefactions.enums.GuildModifier;
import net.tfminecraft.simplefactions.enums.Member;
import net.tfminecraft.simplefactions.enums.Rules;
import net.tfminecraft.simplefactions.government.election.Candidate;
import net.tfminecraft.simplefactions.government.stability.StabilityReport;
import net.tfminecraft.simplefactions.government.stability.StateStability;
import net.tfminecraft.simplefactions.government.election.Election;
import net.tfminecraft.simplefactions.government.movement.Action;
import net.tfminecraft.simplefactions.government.movement.Movement;
import net.tfminecraft.simplefactions.government.movement.PoliticalAction;
import net.tfminecraft.simplefactions.government.movement.UsurpCause;
import net.tfminecraft.simplefactions.government.movement.Pool;
import net.tfminecraft.simplefactions.government.movement.cause.Cause;
import net.tfminecraft.simplefactions.government.proposal.Proposal;
import net.tfminecraft.simplefactions.laws.LawGroup;
import net.tfminecraft.simplefactions.laws.Law;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;
import net.tfminecraft.simplefactions.managers.RelationManager;

public class Government {
    private Faction f;
    private Council council;
    private double power;
    private List<StabilityModifier> stabilityModifiers = new ArrayList<>();

    private final Election election;
    private List<Location> votingBooths = new ArrayList<>();

    private Date lastElectionDate = new Date(0);

    private List<Movement> movements = new ArrayList<>();
    private List<MovementData> movementData = new ArrayList<>();

    public Government(Faction f) {
        this.f = f;
        this.council = new Council(this, f);
        this.power = -1;
        this.election = new Election(this, false);
    }

    public Government(Faction f, GovernmentData data) {
        this.f = f;
        this.council = new Council(this, f);
        this.power = data.power != null ? data.power : -1;
        this.lastElectionDate = data.lastElectionDate != null ? new java.util.Date(data.lastElectionDate) : new java.util.Date(0);
        if (data.stabilityModifiers != null) {
            for (StabilityModifierData smd : data.stabilityModifiers) {
                stabilityModifiers.add(new StabilityModifier(smd.name, smd.modifier, smd.decay));
            }
        }
        boolean electionActive = false;

        // If an election was started less than 7 days ago, it is still active
        if (data.lastElectionDate != null) {
            LocalDate start = Instant.ofEpochMilli(data.lastElectionDate)
                    .atZone(ZoneId.systemDefault())
                    .toLocalDate();

            electionActive = ChronoUnit.DAYS.between(start, LocalDate.now()) < 7;
        }

        this.election = new Election(this, electionActive);
        // Restore election candidates and votes
        if (data.electionCandidates != null || data.electionVotes != null || data.previousVotes != null || data.eligibleVoters != null) {
            election.restoreFromData(data.electionCandidates, data.electionVotes, data.previousVotes, data.eligibleVoters);
        }
        
        // Restore council members
        if (data.councilMembers != null) {
            for (String member : data.councilMembers) {
                council.addMemberForce(member);
            }
        }
        
        // Restore proposals
        if (data.proposals != null) {
            council.getProposalHandler().restoreProposals(f, data.proposals);
        }
        
        // Restore movements
        if (data.movements != null && !data.movements.isEmpty()) {
            movementData = data.movements;
        }

        restoreVotingBooths(data.votingBooths);
    }

    public void loadMovements() {
        for (MovementData md : movementData) {
            Movement movement = new Movement(f, md);
            movements.add(movement);
        }
    }

    public void ping() {
        if (power == -1) {
            double seed = f.getMembers().size() * 10;
            double max = getMaxPower();
            power = Formatter.formatDouble(Math.max(0, Math.min(seed, max)));
        }

        if (shouldStartElection()) {
            election.start();
        }

        if (election.isActive()) {
            LocalDate today = LocalDate.now();
            LocalDate end = getElectionEndDate();

            if (end != null && !today.isBefore(end)) {
                election.end();
            }
        }
    }

    //Movements

    public boolean hasMovements() {
        return !movements.isEmpty();
    }

    public List<Movement> getMovements() {
        return movements;
    }

    public void startMovement(String leader, Proposal cause) {
        if (CivilWarHostMovementRules.blocksHostGuildStart(f, leader)) {
            return;
        }
        Movement movement = new Movement(f, leader, cause);
        movements.add(movement);
        LogManager.movement(
                "CREATE movementId=%s faction=%s leader=%s",
                movement.getId(),
                f != null ? f.getId() : "-",
                leader);
    }

    public void endMovement(Movement movement) {
        movements.remove(movement);
    }

    public Movement getMovementByLeader(String leader) {
        for (Movement movement : movements) {
            if (movement.getLeader() != null && movement.getLeader().equals(leader)) {
                return movement;
            }
        }
        return null;
    }

    public Movement getMovementById(String id) {
        for (Movement movement : movements) {
            if (movement.getId().equalsIgnoreCase(id)) {
                return movement;
            }
        }
        return null;
    }

    public Movement getMovementByMember(String member) {
        for (Movement movement : movements) {
            if (movement.getAllMembers().contains(member)) {
                return movement;
            }
        }
        return null;
    }

    public Movement getMovementByForeignBacker(Faction backer) {
        for (Movement movement : movements) {
            if (movement.getForeignBackers().contains(backer)) {
                return movement;
            }
        }
        return null;
    }

    public StabilityModifier getByName(String name) {
        for (StabilityModifier modifier : stabilityModifiers) {
            if (modifier.getName().equalsIgnoreCase(name)) {
                return modifier;
            }
        }
        return null;
    }

    public void addStabilityModifier(StabilityModifier modifier) {
        if(getByName(modifier.getName()) != null) {
            getByName(modifier.getName()).increaseModifier(modifier.getModifier());
            return;
        }
        stabilityModifiers.add(modifier);
    }

    public List<StabilityModifier> getStabilityModifiers() {
        if (f == null || f.getEspionage() == null) return stabilityModifiers;
        var active = net.tfminecraft.simplefactions.economy.FrozenReads.espionage(f, System.currentTimeMillis());
        if (active.isEmpty()) return stabilityModifiers;
        List<StabilityModifier> result = new ArrayList<>(stabilityModifiers);
        result.addAll(active);
        return result;
    }

    // Government
    public void cancelElections(Candidate type) {
        if (!election.isActive()) return;
        election.cancel(type);
    }

    public void cancelAllElections() {
        if (!election.isActive()) return;
        election.cancelAll();
    }

    public void setLastElectionDate() {
        lastElectionDate = new Date();
    }

    public void applyElectionResults() {
        // Leader
        if (hasLeaderElections()) {
            election.getWinners(Candidate.LEADER).stream()
                    .filter(f::canBecomeLeader)
                    .findFirst()
                    .ifPresent(f::promoteToLeader);
        }

        // Council
        if (hasCouncilElections() && council.getType() == Rules.ELECTED_COUNCIL) {
            int maxSize = council.getMaxSize();

            List<String> oldCouncil = new ArrayList<>(council.getMembers());
            List<String> winners = election.getWinners(Candidate.COUNCIL);

            council.clearMembers();

            for (String name : winners) {
                if (council.getCurrentSize() >= maxSize) break;
                if (council.canBeMember(name, true, false)) {
                    council.addMemberForce(name);
                }
            }

            for (String name : oldCouncil) {
                if (council.getCurrentSize() >= maxSize) break;
                if (council.canBeMember(name, true, false)) {
                    council.addMemberForce(name);
                }
            }
        }
        replace();
    }


    public void tick() {
        for(Movement movement : new ArrayList<>(movements)) {
            if (movement.isFrozen()) {
                continue;
            }
            movement.tick();
        }
        election.tick();
        if(!hasElections()) lastElectionDate = new Date(0);
        // Elections otherwise start only when factions load. The day tick is what
        // catches a Monday that begins while the server is already running.
        ping();
        validateFavoursAndRepressions();
        replace();
    }

    public void applyDailyOrganizationGain() {
        for (Movement movement : new ArrayList<>(movements)) {
            if (movement == null || movement.isFrozen()) {
                continue;
            }
            movement.changeOrganization(movement.getOrganizationGain());
        }
    }

    public void powerTick() {
        for (StabilityModifier modifier : new ArrayList<>(stabilityModifiers)) {
            if (modifier.tick()) {
                stabilityModifiers.remove(modifier);
            }
        }

        double maxPower = getMaxPower();
        double gain = getPowerGain();

        if (gain > 0 && power <= maxPower) {
            power = Math.min(power + gain, maxPower);
        } else {
            power += gain; // allows negative gain or over-max values to decline naturally
        }
    }

    public void replace() {
        replaceLeader();
        council.replace();
    }


    private void replaceLeader() {
        if (f.getLeader() == null || f.getLeader().isBlank() || Members.isQuarantined(f.getLeader())) return;
        if (!f.canRemainLeader(f.getLeader())) {
            boolean promoted =
                election.getWinners(Candidate.LEADER).stream()
                    .filter(f::canBecomeLeader)
                    .findFirst()
                    .map(name -> {
                        f.promoteToLeader(name);
                        return true;
                    })
                    .orElse(false);

            if (!promoted) {
                f.getMembers().stream()
                    .filter(f::canBecomeLeader)
                    .findFirst()
                    .ifPresent(f::promoteToLeader);
            }
        }
    }

    public boolean isCouncilMember(Player p) {
        return p != null && isCouncilMember(Members.key(p));
    }

    /** Key-based so offline checks (mercenary loyalty, contract signing) can use it too. */
    public boolean isCouncilMember(String key) {
        if(key == null) return false;
        return council.isMember(key) || key.equals(f.getLeader());
    }

    public boolean canProposeOrStartMovement(Player p) {
        String name = Members.key(p);
        if(isCouncilMember(p)) {
            return council.getProposalHandler().canPropose(name);
        }
        Guild guild = FactionManager.getGuildByMember(name);
        if(guild != null) {
            if(guild.getFaction().getId().equalsIgnoreCase(f.getId())) {
                if(guild.isBase()) return true; //Member of the base guild in the faction
                if(guild.isLeader(name))return true; //Guild leader of a guild in the faction
            }
        }
        Faction faction = FactionManager.getByLeader(name);
        if(faction != null) {
            if(faction.getOverlord() != null && faction.getOverlord().getId().equalsIgnoreCase(f.getId())) return true;
        }
        return false;
    }

    public Faction getFaction() {
        return f;
    }

    public boolean canPropose(Player p) {
        String name = Members.key(p);
        if(Members.is(p, f.getLeader())) return true;
        if(council.canPropose(name)) return true;
        return false;
    }

    public void propose(Proposal proposal) {
        council.getProposalHandler().propose(proposal);
    }

    public boolean canBeProposed(Proposal proposal) {
        return council.canBeProposed(proposal);
    }

    public boolean canProposePolitical(Player p, Action action) {
        if(action == Action.NONE) return false;
        boolean warEnd = CouncilPeaceQueries.isWarEndAction(action);
        if(warEnd && !CouncilPeaceQueries.isParticipatingInAny(f)) {
            return false;
        }
        String name = Members.key(p);
        if(warEnd && canPropose(p)) {
            return true;
        }
        if(Members.is(p, f.getLeader())) return false;
        if(council.isMember(name)) return false;
        if(action == Action.SNAP_ELECTIONS && !hasElections()) return false;
        Member relation = f.getRelationToFaction(name);
        switch (relation) {
            case LEADER:
            case VASSAL_MEMBER:
            case FOREIGNER:
                return false;
            case MEMBER:
                if(!PoliticalActionLoader.getByAction(action).allowCitizens()) return false;
                return true;
            case GUILD_MEMBER:
                if(action == Action.NATIONHOOD) return false; //only leaders can demand that
            case GUILD_LEADER:
                if(action == Action.NATIONHOOD && !FactionManager.getGuildByMember(name).canBeElevated(null)) return false;
                if(!PoliticalActionLoader.getByAction(action).allowGuilds()) return false;
                break;
            case VASSAL_LEADER:
                if(!PoliticalActionLoader.getByAction(action).allowFactions()) return false;
                if(action == Action.USURP && !UsurpCause.canUsurp(FactionManager.getByLeader(name), f)) return false;
            default:
                break;
            
        }
        return true;
    }

    public void removeDeadCharacter(String key) {
        removeRights(key);
    }

    /**
     * Removes only this character's live political rights, on death or on leaving the realm;
     * other votes retain their order and value.
     */
    public void removeRights(String key) {
        council.getMembers().removeIf(key::equals);
        if (council.refuses(key)) council.toggleRefuse(key);
        council.getProposalHandler().getProposals().removeIf(proposal -> key.equals(proposal.getProposer()));
        var candidates = election.serializeCandidates();
        candidates.values().forEach(list -> list.removeIf(key::equals));
        var votes = election.serializeVotes();
        votes.values().forEach(map -> map.entrySet().removeIf(entry -> key.equals(entry.getKey()) || key.equals(entry.getValue())));
        var previous = election.serializePreviousVotes();
        previous.values().forEach(map -> map.remove(key));
        var eligible = new ArrayList<>(election.getStoredEligibleVoters());
        eligible.removeIf(key::equals);
        election.restoreFromData(candidates, votes, previous, eligible);
        for (Movement movement : movements) {
            if (key.equals(movement.getLeader())) movement.setLeader(null);
            movement.getSupporters().getCitizens().removeIf(key::equals);
            for (var cause : movement.getCauses()) {
                if (key.equals(cause.getLeader())) cause.setLeader(null);
                cause.getPool().getCitizens().removeIf(key::equals);
            }
        }
    }

    /** Replaying a death must not restart an election and erase ballots cast afterward. */
    public void beginDeathElection(long at) {
        if (lastElectionDate.getTime() >= at) return;
        election.start();
        lastElectionDate = new Date(at);
    }

    public Council getCouncil() {
        return council;
    }

    public boolean hasCouncil() {
        return !f.getCouncilType().equals(Rules.NO_COUNCIL);
    }

    public List<String> getCouncilMembers() {
        return council.getMembers();
    }

    public boolean hasLeaderElections() {
        return f.hasFactionRule(Rules.LEADER_ELECTIONS);
    }

    public boolean hasCouncilElections() {
        return f.hasFactionRule(Rules.ELECTED_COUNCIL);
    }

    public double getTotalUpkeep() {
        double total = 0;
        for(LawGroup group : f.getLawHandler().getGroupList()) {
            total += group.getCurrent().getUpkeep();
        }
        for(Guild guild : getFavoured()) {
            total += guild.getRepressFavourCost();
        }
        for(Guild guild : getRepressed()) {
            total += guild.getRepressFavourCost();
        }
        total *= net.tfminecraft.simplefactions.government.stability.StabilityDebuffs.upkeepFactor(
				stateReport().stability,
				net.tfminecraft.simplefactions.government.stability.StabilityTuning.get());
        return total;
    }

    public double getTaxEfficiency() {
        return stateReport().status.getTaxFactor();
    }

    public double getBaseMaxPower() {
        double base = f.getOrCreateMainGuild().getModifier(GuildModifier.ADMIN_POWER);
        base *= 1+f.getModifier(FactionModifiers.ADMIN_POWER_MULTIPLIER).getAmount()/100.0;
        base *= net.tfminecraft.simplefactions.government.stability.StabilityDebuffs.adminFactor(
				stateReport().stability,
				net.tfminecraft.simplefactions.government.stability.StabilityTuning.get());
        return base;
    }

    public double getMaxPower() {
        double max = getBaseMaxPower();
        max -= getTotalUpkeep();
        return max;
    }

    public double getPower() {
        return Formatter.formatDouble(power);
    }

    public void spendPower(double amount) {
        power -= amount;
        if(power < 0) power = 0;
    }

    public void setPower(double amount) {
        if (amount < 0) {
            amount = 0;
        }
        this.power = Formatter.formatDouble(amount);
    }

    private static final double EPSILON = 0.01;

    public double getPowerGain() {
        double base = 1;
        base += f.getOrCreateMainGuild().getModifier(GuildModifier.ADMIN_POWER_GAIN);
        base *= 1 + f.getModifier(FactionModifiers.ADMIN_POWER_GAIN_MULTIPLIER).getAmount() / 100.0;
        base *= net.tfminecraft.simplefactions.government.stability.StabilityDebuffs.adminFactor(
				stateReport().stability,
				net.tfminecraft.simplefactions.government.stability.StabilityTuning.get());

        double power = getPower();
        double maxPower = getMaxPower();

        if (power - maxPower > EPSILON) {
            base = -10;
        } else if (Math.abs(power - maxPower) <= EPSILON) {
            base = 0;
        }

        return base;
    }

    public boolean canAffectStability(Guild guild) {
        if(guild.getFaction().getId().equalsIgnoreCase(f.getId()) && !guild.isBase()) return true;
        for(Faction vassal : RelationManager.getSubjects(f)) {
            if(vassal.getId().equalsIgnoreCase(guild.getId())) {
                return true;
            }
        }
        return false;
    }

    public double getStabilityMalusFromCouncil() {
        if(council.couldBeBigger()) {
            double fillPercentage = council.fillPercentage();
            return (1.0 - fillPercentage) * 50.0;
        }
        return 0;
    }

    public double getBaseStability() {
        return 100.0/(f.getMembers().size()+f.getVassalMembers().size());
    }

    public StabilityReport stateReport() {
        return StateStability.of(f);
    }

    public boolean isIllegitimate() {
        return stateReport().illegitimate;
    }

    public double getLegitimacy() {
        return stateReport().legitimacy;
    }

    public double deJureScore() {
        StabilityReport report = stateReport();
        return f.getModifier(FactionModifiers.DE_JURE).getAmount()
				+ net.tfminecraft.simplefactions.government.stability.StabilityDebuffs.deJureBonus(
						report.stability,
						net.tfminecraft.simplefactions.government.stability.StabilityTuning.get());
    }

    public double getStability() {
        return stateReport().stability;
    }

    public String getStabilityString() {
        // Clamp stability just in case
        double s = Math.max(0, Math.min(100, getStability()));
        double t = s / 100.0;

        // Dark red → bright green
        int startR = 139, startG = 0,   startB = 0;
        int endR   = 0,   endG   = 255, endB   = 0;

        int r = (int) Math.round(startR + (endR - startR) * t);
        int g = (int) Math.round(startG + (endG - startG) * t);
        int b = (int) Math.round(startB + (endB - startB) * t);

        return StringFormatter.formatHex(String.format("#%02X%02X%02X"+getStability(), r, g, b));
    }

    //Elections
    public LocalDate getLastElectionStartDate() {
        return Instant.ofEpochMilli(lastElectionDate.getTime())
                .atZone(ZoneId.systemDefault())
                .toLocalDate();
    }

    public LocalDate getNextElectionStartDate() {
        LocalDate lastStart = getLastElectionStartDate();

        // Last election ends after 7 days, then wait 21 days
        LocalDate earliestAllowed = lastStart.plusDays(7 + 21);

        LocalDate today = LocalDate.now();

        // Choose the later of (earliestAllowed, today)
        LocalDate base = earliestAllowed.isAfter(today) ? earliestAllowed : today;

        // Jump directly to the closest Monday forward (including today if Monday)
        return base.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
    }

    public boolean hasElections() {
        return hasLeaderElections() || hasCouncilElections();
    }

    public String getTimeUntilNextElection() {
        // If elections are disabled
        if (!hasElections()) {
            return MenuText.word("menu.election.not-held");
        }

        LocalDate nextDate = getNextElectionStartDate();

        ZoneId zone = ZoneId.systemDefault();
        Instant now = Instant.now();
        Instant next = nextDate.atStartOfDay(zone).toInstant();
        if (!next.isAfter(now) && nextDate.equals(LocalDate.ofInstant(now, zone))) {
            return MenuText.word("menu.election.today");
        }
        return formatTimeUntil(now, next);
    }

    public static String formatTimeUntil(Instant now, Instant next) {
        if (now == null || next == null || !next.isAfter(now)) {
            return "0d 0h";
        }
        long seconds = ChronoUnit.SECONDS.between(now, next);
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        return days + "d " + hours + "h";
    }

    public String getLastElectionString() {
        if (lastElectionDate == null || lastElectionDate.getTime() == 0) {
            return MenuText.word("menu.election.never");
        }

        LocalDate date = getLastElectionStartDate();

        int day = date.getDayOfMonth();
        int month = date.getMonthValue();

        long timestamp = date
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli();

        String year = Cache.getFantasyYear(timestamp);

        return String.format("%02d/%02d %s", day, month, year);
    }


    public LocalDate getElectionEndDate() {
        // If election never started
        if (lastElectionDate == null || lastElectionDate.getTime() == 0) {
            return null;
        }

        // Election lasts exactly 7 days
        return getLastElectionStartDate().plusDays(7);
    }

    public String getTimeUntilElectionEnds() {
        if (!hasElection()) {
            return MenuText.word("menu.election.not-held");
        }

        LocalDate endDate = getElectionEndDate();
        if(endDate == null) return MenuText.word("menu.election.not-held");
        Instant end = endDate
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant();

        Instant now = Instant.now();

        if (end.isBefore(now)) {
            return "0d 0h";
        }

        long seconds = ChronoUnit.SECONDS.between(now, end);
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;

        return days + "d " + hours + "h";
    }



    public boolean hasElections(Candidate type) {
        return switch (type) {
            case LEADER -> hasLeaderElections();
            case COUNCIL -> hasCouncilElections();
        };
    }

    public boolean hasElection() {
        return election.isActive();
    }

    public boolean shouldStartElection() {
        if(hasElection()) return false;
        if(!election.hasAnyCandidates()) return false;
        LocalDate today = LocalDate.now();
        
        // 1. Must be Monday
        if (today.getDayOfWeek() != DayOfWeek.MONDAY) {
            return false;
        }

        // 2. Calculate last election end
        LocalDate lastElectionStart = getLastElectionStartDate();
        LocalDate lastElectionEnd = lastElectionStart.plusDays(7);

        // 3. Days since last election ended
        long daysSinceEnd = ChronoUnit.DAYS.between(lastElectionEnd, today);

        return daysSinceEnd >= 21;
    }

    public void addVotingBooth(Location loc) {
        votingBooths.add(loc);
    }

    public void removeVotingBooth(Location loc) {
        votingBooths.remove(loc);
    }

    public boolean isVotingBooth(Location loc) {
        for(Location l : votingBooths) {
            if(l.equals(loc)) return true;
        }
        return false;
    }

    public List<Location> getVotingBooths() {
        return votingBooths;
    }

    public static String formatVotingBooth(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return null;
        }
        return formatVotingBooth(loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
    }

    public static String formatVotingBooth(String world, int x, int y, int z) {
        if (world == null || world.isBlank()) {
            return null;
        }
        return world + "," + x + "," + y + "," + z;
    }

    public static String[] parseVotingBoothParts(String encoded) {
        if (encoded == null || encoded.isBlank()) {
            return null;
        }
        String[] parts = encoded.split(",", -1);
        if (parts.length != 4) {
            return null;
        }
        String world = parts[0];
        if (world.isBlank()) {
            return null;
        }
        try {
            Integer.parseInt(parts[1]);
            Integer.parseInt(parts[2]);
            Integer.parseInt(parts[3]);
        } catch (NumberFormatException ex) {
            return null;
        }
        return parts;
    }

    private void restoreVotingBooths(List<String> encoded) {
        votingBooths.clear();
        if (encoded == null) {
            return;
        }
        for (String entry : encoded) {
            Location loc = parseVotingBoothLocation(entry);
            if (loc != null) {
                votingBooths.add(loc);
            }
        }
    }

    private static Location parseVotingBoothLocation(String encoded) {
        String[] parts = parseVotingBoothParts(encoded);
        if (parts == null) {
            return null;
        }
        World world = Bukkit.getWorld(parts[0]);
        if (world == null) {
            return null;
        }
        int x = Integer.parseInt(parts[1]);
        int y = Integer.parseInt(parts[2]);
        int z = Integer.parseInt(parts[3]);
        return new Location(world, x, y, z);
    }

    public Election getElection() {
        return election;
    }

    private List<MovementData> serializeMovements() {
        List<MovementData> result = new ArrayList<>();
        
        for (Movement m : movements) {
            MovementData data = new MovementData();
            if(m.hasLeader()) data.leader = m.getLeader();
            data.organization = m.getOrganization();
            data.phase = m.getPhase().name();
            data.frozen = m.isFrozen();
            data.id = m.getId();
            // Serialize causes
            for (Cause cause : m.getCauses()) {
                CauseData causeData = new CauseData();
                causeData.leader = cause.getLeader();
                causeData.action = cause.getAction().toString();
                
                // Serialize proposal
                Proposal proposal = cause.getProposal();
                causeData.proposal = serializeProposal(proposal);
                
                // Serialize members pool
                Pool memberPool = cause.getPool();
                causeData.members = serializePool(memberPool);
                
                data.causes.add(causeData);
            }
            
            // Serialize supporters pool
            Pool supportersPool = m.getSupporters();
            data.supporters = serializePool(supportersPool);
            
            // Serialize foreign backers
            for (Faction backer : m.getForeignBackers()) {
                data.foreignBackers.add(backer.getId());
            }
            
            result.add(data);
        }
        
        return result;
    }

    private PoolData serializePool(Pool pool) {
        PoolData data = new PoolData();
        data.citizens = new java.util.ArrayList<>(pool.getCitizens());
        
        for (Guild guild : pool.getGuilds()) {
            data.guilds.add(guild.getId());
        }
        
        for (Faction faction : pool.getFactions()) {
            data.factions.add(faction.getId());
        }
        
        return data;
    }

    private ProposalData serializeProposal(Proposal p) {
        ProposalData data = new ProposalData();
        data.proposer = p.getProposer();
        
        if (p.isLawProposal() && p.getLaw() != null) {
            data.type = "law";
            data.groupId = p.getLaw().getGroup();
            data.lawId = p.getLaw().getId();
        } else if (p.isTaxProposal() && p.getTaxChange() != null) {
            data.type = "tax";
            net.tfminecraft.simplefactions.government.proposal.TaxLawChange tax = p.getTaxChange();
            data.taxTarget = tax.getTarget().name();
            data.taxId = tax.getId();
            data.newTax = tax.getNewTax();
        } else if (p.isFeeProposal()) {
            data.type = "fee";
            data.feeKind = p.getFeeChange().getKind().name();
            data.feeVehicle = p.getFeeChange().getVehicleTypeId();
            data.newFee = p.getFeeChange().getNewRate();
        } else if (p.isPoliticalActionProposal() && p.getPoliticalAction() != null) {
            data.type = "political";
            data.actionKey = p.getPoliticalAction().getAction().toString();
            data.target = p.getTarget();
        }
        
        return data;
    }

    public void deserializeMovements(Faction faction, List<MovementData> movementDataList) {
        movements.clear();
        
        for (MovementData movementData : movementDataList) {
            try {
                Movement movement = new Movement(faction, movementData);
                movements.add(movement);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    public GovernmentData serialize() {
        GovernmentData data = new GovernmentData();
        data.power = this.power >= 0 ? this.power : null;
        data.lastElectionDate = this.lastElectionDate.getTime();
        data.councilMembers = new ArrayList<>(council.getMembers());
        data.proposals = council.getProposalHandler().serializeProposals();
        data.electionCandidates = election.serializeCandidates();
        data.electionVotes = election.serializeVotes();
        data.previousVotes = election.serializePreviousVotes();
        data.eligibleVoters = new ArrayList<>(election.getStoredEligibleVoters());
        data.stabilityModifiers = new ArrayList<>();
        for (StabilityModifier modifier : stabilityModifiers) {
            StabilityModifierData modifierData = new StabilityModifierData();
            modifierData.name = modifier.getName();
            modifierData.modifier = modifier.getModifier();
            modifierData.decay = modifier.getDecay();
            data.stabilityModifiers.add(modifierData);
        }
        data.movements = serializeMovements();
        data.votingBooths = new ArrayList<>();
        for (Location loc : votingBooths) {
            String encoded = formatVotingBooth(loc);
            if (encoded != null) {
                data.votingBooths.add(encoded);
            }
        }
        return data;
    }

    public List<Guild> getFavoured() {
        List<Guild> favoured = new ArrayList<>();
        for(Guild guild : f.getGuildHandler().getGuilds()) {
            if(guild.isFavoured()) favoured.add(guild);
        }
        for(Faction vassal : f.getSubjects()) {
            Guild main = vassal.getOrCreateMainGuild();
            if(main.isFavoured()) favoured.add(main);
        }
        return favoured;
    }

    public List<Guild> getRepressed() {
        List<Guild> repressed = new ArrayList<>();
        for(Guild guild : f.getGuildHandler().getGuilds()) {
            if(guild.isRepressed()) repressed.add(guild);
        }
        for(Faction vassal : f.getSubjects()) {
            Guild main = vassal.getOrCreateMainGuild();
            if(main.isRepressed()) repressed.add(main);
        }
        return repressed;
    }

    public boolean canFavour(Guild guild) {
        if(guild.isRepressed()) return false;
        return true;
    }

    public void toggleFavour(Guild guild) {
        if(guild.isRepressed()) return;
        if(!guild.isFavoured()) {
            guild.setFavoured(true);
        } else {
            guild.setFavoured(false);
        }
    }

    public boolean canRepress(Guild guild) {
        if(guild.isFavoured()) return false;
        return true;
    }

    public void toggleRepress(Guild guild) {
        if(guild.isFavoured()) return;
        if(!guild.isRepressed()) {
            guild.setRepressed(true);
        } else {
            guild.setRepressed(false);
        }
    }

    public void validateFavoursAndRepressions() {
        // Repression takes precedence if saved state contains both mutually exclusive flags.
        for(Guild guild : f.getGuildHandler().getGuilds()) {
            if(guild.isFavoured() && !canFavour(guild)) {
                guild.setFavoured(false);
            }
        }
        for(Faction vassal : f.getSubjects()) {
            Guild main = vassal.getOrCreateMainGuild();
            if(main.isFavoured() && !canFavour(main)) {
                main.setFavoured(false);
            }
        }
    }
}
