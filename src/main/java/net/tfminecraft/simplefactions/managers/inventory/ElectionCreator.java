package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.identity.Members;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.utils.Represents;
import net.tfminecraft.simplefactions.government.Government;
import net.tfminecraft.simplefactions.government.election.Candidate;
import net.tfminecraft.simplefactions.government.election.Election;
import net.tfminecraft.simplefactions.keys.Keys;
import net.tfminecraft.tlibs.TLibs;

public class ElectionCreator {
    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createCandidateTypeItem(Player p, Faction f, Candidate c) {
        Election e = f.getGovernment().getElection();
        ItemStack item = TLibs.getItemAPI().getCreator().getItemFromPath("ia.iasurvival:letter");
        ItemMeta m = item.getItemMeta();
        Government gov = f.getGovernment();
        m.setDisplayName(MenuText.name("menu.election.candidate-name", "position", c.getName()));
        List<String> lore = new ArrayList<String>();
        if(!gov.hasElection()) {
            MenuText.add(lore, "menu.election.no-votes-yet");
            MenuText.add(lore, "menu.election.next", "time", gov.getTimeUntilNextElection());
            lore.add("");
        }
        List<String> candidates = e.getCandidates(c);
        if(candidates.isEmpty()) {
            MenuText.add(lore, "menu.election.no-candidates");
        } else {
            MenuText.add(lore, "menu.election.candidates-header");
            for(String candidate : candidates) {
                MenuText.add(lore, "menu.faction.council-member", "member", Texts.name(Members.display(candidate)),
                        "represents", MenuText.coloured(Represents.represents(f, candidate)));
            }
        }
        lore.add("");
        if(e.isCandiate(c, Members.key(p))) {
            // Already a candidate
            if(!e.isActive()) {
                MenuText.click(lore, "menu.click.withdraw");
            }
        } else if(!e.canBeCandidate(c, Members.key(p))) {
            e.applyReasons(lore, c, p);
        } else {
            MenuText.click(lore, "menu.click.sign-up");
        }
        if(gov.hasElection() && e.canVote(Members.key(p))){
            if(!e.hasVoted(c, Members.key(p))) {
                MenuText.click(lore, "menu.click.view-candidates");
            } else {
                MenuText.add(lore, "menu.election.already-voted");
            }
        }
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, c.name());
        item.setItemMeta(m);
        return item;
    }

    // Existing configuration identifies offline profiles by player name, not UUID.
    @SuppressWarnings("deprecation")
    public ItemStack createCandidateItem(Faction f, Candidate candidateType, String candidateName) {
        ItemStack item = new ItemStack(org.bukkit.Material.PLAYER_HEAD);
        SkullMeta skull = (SkullMeta) item.getItemMeta();
        skull.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        MemberHeads.apply(skull, candidateName);
        skull.setDisplayName(MenuText.name("menu.member", "member", Texts.name(Members.display(candidateName))));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.represents.line", "represents", MenuText.coloured(Represents.represents(f, candidateName)));
        skull.setLore(lore);
        skull.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, candidateName);
        skull.getPersistentDataContainer().set(Keys.SECONDARY_STRING_KEY, PersistentDataType.STRING, candidateType.name());
        item.setItemMeta(skull);
        return item;
    }
}
