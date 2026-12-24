package net.tfminecraft.simplefactions.government.session;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.TextDisplay;

import net.tfminecraft.simplefactions.messages.Texts;

import org.bukkit.entity.EntityType;

public class SessionHologram {
    private Block lantern;
    private TextDisplay line1; // "Proposal x/y"
    private TextDisplay line2; // "Click to view proposal"
    private TextDisplay line3; // " x Yay y Nay z Abstain"
    
    public SessionHologram(Block lanternBlock) {
        this.lantern = lanternBlock;
    }
    
    public void create() {
        if (lantern == null) return;
        
        Location baseLoc = lantern.getLocation().clone().add(0.5, 1.0, 0.5);
        
        // Line 1: "Proposal x/y"
        line1 = (TextDisplay) lantern.getWorld().spawnEntity(baseLoc.clone().add(0, 0.6, 0), EntityType.TEXT_DISPLAY);
        line1.text(Texts.part("session.hologram.proposal", "current", 1, "total", 1));
        line1.setAlignment(org.bukkit.entity.TextDisplay.TextAlignment.CENTER);
        line1.setBillboard(org.bukkit.entity.TextDisplay.Billboard.CENTER);
        
        // Line 2: "Click to view proposal"
        line2 = (TextDisplay) lantern.getWorld().spawnEntity(baseLoc.clone().add(0, 0.3, 0), EntityType.TEXT_DISPLAY);
        line2.text(Texts.part("session.hologram.view"));
        line2.setAlignment(org.bukkit.entity.TextDisplay.TextAlignment.CENTER);
        line2.setBillboard(org.bukkit.entity.TextDisplay.Billboard.CENTER);
        
        // Line 3: " x Yay y Nay z Abstain"
        line3 = (TextDisplay) lantern.getWorld().spawnEntity(baseLoc.clone(), EntityType.TEXT_DISPLAY);
        line3.text(Texts.part("session.hologram.votes", "yay", 0, "nay", 0, "abstain", 0));
        line3.setAlignment(org.bukkit.entity.TextDisplay.TextAlignment.CENTER);
        line3.setBillboard(org.bukkit.entity.TextDisplay.Billboard.CENTER);
    }
    
    public void updateProposalInfo(int current, int total) {
        if (line1 != null) {
            line1.text(Texts.part("session.hologram.proposal", "current", current, "total", total));
        }
    }
    
    public void updateVotes(int yay, int nay, int abstain) {
        if (line3 != null) {
            line3.text(Texts.part("session.hologram.votes", "yay", yay, "nay", nay, "abstain", abstain));
        }
    }
    
    public void destroy() {
        if (line1 != null) line1.remove();
        if (line2 != null) line2.remove();
        if (line3 != null) line3.remove();
        
        line1 = null;
        line2 = null;
        line3 = null;
    }
}
