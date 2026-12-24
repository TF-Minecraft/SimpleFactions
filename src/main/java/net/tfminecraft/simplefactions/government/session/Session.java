package net.tfminecraft.simplefactions.government.session;

import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.government.Council;
import net.tfminecraft.simplefactions.government.proposal.Proposal;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.managers.SessionManager;
import net.tfminecraft.simplefactions.messages.Texts;

public class Session {
    private Player leader;
    private final String leaderCharacter;
    private Block lantern;
    private Faction f;
    private Council c;
    private boolean started = false;
    private boolean terminated;
    private int time = 0;

    private Map<Proposal, VoteResult> proposals = new LinkedHashMap<>();
    private final Map<Proposal, int[]> decidedVoteCounts = new HashMap<>();
    private SessionHologram hologram;
    private Map<String, Vote> currentVotes = new HashMap<>(); // member key -> Vote
    private Set<String> eligibleVoters = new HashSet<>(); // Council members + leader
    
    public Session(Player leader, Faction f) {
        this.leader = leader;
        this.leaderCharacter = Members.key(leader);
        this.f = f;
        c = f.getGovernment().getCouncil();
        Texts.title(leader, Texts.part("session.select-title"), Texts.part("session.select-subtitle"), 20, 80, 20);
    }

    public void tick() {
        if (terminated) return;
        time++;
        if (time >= 60 && !started) {
            cancel();
        }
    }
    
    public void onLanternClick(Block lanternBlock) {
        if (started || terminated) return;
        
        this.lantern = lanternBlock;
        start();
    }

    public boolean isStarted() {
        return started;
    }

    private void nextProposal() {
        if (terminated) return;
        Proposal proposal = c.getProposalHandler().pop();
        if (proposal == null) {
            end();
            return;
        }
        proposals.put(proposal, VoteResult.IN_PROGRESS);
        initializeVoting();
        updateHologram();
    }
    
    private void initializeVoting() {
        currentVotes.clear();
        eligibleVoters.clear();
        
        // Add leader
        eligibleVoters.add(Members.key(leader));
        
        // Add council members
        for (String member : c.getMembers()) {
            eligibleVoters.add(member);
        }
        
        // Auto-abstain offline members
        for (String member : eligibleVoters) {
            if (!Members.isOnline(member)) {
                currentVotes.put(member, Vote.ABSTAIN);
            }
        }
    }
    
    public String getLeaderCharacter() { return leaderCharacter; }

    public Map<String, Vote> votesSnapshot() {
        return new HashMap<>(currentVotes);
    }

    public Set<String> eligibleSnapshot() {
        return new HashSet<>(eligibleVoters);
    }

    public void removeDeadCharacter(String key) {
        currentVotes.remove(key);
        eligibleVoters.remove(key);
        if (key.equals(leaderCharacter)) endSession();
    }

    public boolean recordVote(String voter, Vote vote) {
        if (!started || terminated || getCurrentProposal() == null || !eligibleVoters.contains(voter)) {
            return false;
        }
        currentVotes.put(voter, vote);
        updateHologram();
        
        // Check if all votes are cast
        if (areAllVotesCast()) {
            // Delay counting votes slightly for visual feedback
            new BukkitRunnable() {
                @Override
                public void run() {
                    countVotes();
                }
            }.runTaskLater(SimpleFactions.getInstance(), 10L); // 0.5 seconds delay
        }
        
        return true;
    }
    
    private boolean areAllVotesCast() {
        return currentVotes.size() >= eligibleVoters.size();
    }
    
    private int[] getVoteCounts() {
        int yay = 0, nay = 0, abstain = 0;
        for (Vote v : currentVotes.values()) {
            if (v == Vote.YAY) yay++;
            else if (v == Vote.NAY) nay++;
            else if (v == Vote.ABSTAIN) abstain++;
        }
        return new int[]{yay, nay, abstain};
    }

    public void countVotes() {
        if (terminated) return;
        int[] counts = getVoteCounts();
        int yay = counts[0];
        int nay = counts[1];
        
        Proposal currentProposal = getCurrentProposal();
        if (currentProposal == null) return;
        decidedVoteCounts.put(currentProposal, counts);
        
        VoteResult result;
        if (yay > nay) {
            result = VoteResult.PASSED;
            proposals.put(currentProposal, result);
            Texts.send(leader, "session.passed");
            displayParticles(Particle.HAPPY_VILLAGER);
        } else if (nay > yay) {
            result = VoteResult.FAILED;
            proposals.put(currentProposal, result);
            Texts.send(leader, "session.failed");
            displayParticles(Particle.FLAME);
        } else {
            result = VoteResult.TIE;
            proposals.put(currentProposal, result);
            Texts.send(leader, "session.tied");
            displayParticles(Particle.NOTE);
        }
        
        // Proceed to next proposal after a short delay
        new BukkitRunnable() {
            @Override
            public void run() {
                nextProposal();
            }
        }.runTaskLater(SimpleFactions.getInstance(), 60L); // 3 seconds delay
    }
    
    private void displayParticles(Particle particle) {
        if (lantern == null) return;
        org.bukkit.Location particleLoc = lantern.getLocation().add(0.5, 1.0, 0.5);
        for (int i = 0; i < 20; i++) {
            lantern.getWorld().spawnParticle(particle, particleLoc, 1, 0.5, 0.5, 0.5);
        }
    }

    public Proposal getCurrentProposal() {
        for (Proposal p : proposals.keySet()) {
            if (proposals.get(p).equals(VoteResult.IN_PROGRESS)) {
                return p;
            }
        }
        return null;
    }
    
    public void start() {
        if (started || terminated) return;
        if (!c.hasEnoughValidVoters()) {
            Texts.send(leader, "session.too-few");
            cancel();
            return;
        }
        
        Texts.title(leader, Texts.part("session.started-title"), Texts.part("session.started-subtitle"), 20, 80, 20);
        leader.playSound(leader, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        hologram = new SessionHologram(lantern);
        hologram.create();
        started = true;
        nextProposal();
    }

    public void kill() {
        endSession();
    }

    public void end() {
        if (terminated) return;
        endSession();
        // Create session report
        SessionReport report = new SessionReport(Members.name(leader), f);
        
        // Gather all results
        for(Proposal p : proposals.keySet()) {
            VoteResult result = proposals.get(p);
            if (!result.equals(VoteResult.IN_PROGRESS)) {
                int[] counts = decidedVoteCounts.get(p);
                report.addResult(p, result, counts[0], counts[1], counts[2]);
            }
        }

        ItemStack book;
        if(leader != null && leader.isOnline()) {
            book = report.generateReportBook();
        } else {
            book = null;
        }

        for(Proposal p : proposals.keySet()) {
            VoteResult result = proposals.get(p);
            if (result.equals(VoteResult.PASSED)) {
                p.apply(null);
            }
        }
        
        // Send title to all online eligible voters
        for (String voterName : eligibleVoters) {
            Player voter = Members.player(voterName);
            if (voter != null && voter.isOnline()) {
                Texts.title(voter, Texts.part("session.completed-title"), Texts.part("session.completed-subtitle"), 20, 60, 20);
            }
        }
        
        // Give leader the report book
        if (leader != null && leader.isOnline()) {
            Map<Integer, ItemStack> leftovers = leader.getInventory().addItem(book);
            for (ItemStack remaining : leftovers.values()) {
                leader.getWorld().dropItemNaturally(leader.getLocation(), remaining);
            }
            Texts.send(leader, leftovers.isEmpty() ? "session.report-given" : "session.report-dropped");
        }
        
    }
    
    private void updateHologram() {
        if (hologram == null) return;
        int current = proposals.size();
        int total = c.getProposalHandler().getProposals().size() + current;
        hologram.updateProposalInfo(current, total);
        
        // Get current vote counts
        int[] counts = getVoteCounts();
        hologram.updateVotes(counts[0], counts[1], counts[2]);
    }
    
    private void endSession() {
        if (terminated) return;
        terminated = true;
        started = false;
        if (hologram != null) {
            hologram.destroy();
        }
        SessionManager sessionManager = SimpleFactions.getInstance().getSessionManager();
        if (sessionManager.getSession(c) == this) sessionManager.endSession(c);
    }
    
    private void cancel() {
        if (leader != null) {
            Texts.send(leader, "session.cancelled");
        }
        endSession();
    }
    
    public Player getLeader() {
        return leader;
    }
    
    public Block getLantern() {
        return lantern;
    }
    
    public Faction getFaction() {
        return f;
    }
}
