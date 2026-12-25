package net.tfminecraft.simplefactions.managers.inventory;

import net.kyori.adventure.text.Component;
import net.tfminecraft.simplefactions.identity.Members;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.utils.LoreWriter;
import net.tfminecraft.simplefactions.war.resolution.CouncilPeaceQueries;
import net.tfminecraft.simplefactions.government.movement.Movement;
import net.tfminecraft.simplefactions.government.movement.MovementCrackdownQueries;
import net.tfminecraft.simplefactions.government.movement.Phase;
import net.tfminecraft.simplefactions.government.movement.cause.Cause;
import net.tfminecraft.simplefactions.government.proposal.Proposal;
import net.tfminecraft.simplefactions.keys.Keys;
import net.tfminecraft.tlibs.TLibs;
import net.Indyuce.mmoitems.stat.data.MaterialData;

public class MovementCreator {
    
    // Preserve the existing additional-tooltip component selection and legacy item text; hiding the whole tooltip is different.
    @SuppressWarnings({"deprecation"})
    public ItemStack createMovementLeaderItem(Player p, Movement movement) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        if(!movement.hasLeader() && movement.canBeLeader(Members.key(p))) {
            item = new ItemStack(Material.GREEN_CONCRETE);
        } else if(!movement.hasLeader()) {
            item = new ItemStack(Material.RED_CONCRETE);
        }
        ItemMeta m = item.getItemMeta();
        if (item.getType() == Material.PLAYER_HEAD) {
            m.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        }
        m.setDisplayName(MenuText.name("menu.movement.leader-name"));
        List<String> lore = new ArrayList<>();
        if (movement.hasLeader()) MenuText.add(lore, "menu.guild.leader", "leader", Texts.name(Members.display(movement.getLeader())));
        else MenuText.add(lore, "menu.movement.leader-none");
        lore.add(" ");
        MenuText.add(lore, "menu.movement.leader-lore");
        if(!movement.hasLeader()) {
            lore.add(" ");
            if(movement.canBeLeader(Members.key(p))) {
                MenuText.click(lore, "menu.click.become-leader");
            } else {
                MenuText.add(lore, "menu.movement.leader-needs-cause");
            }
        }
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, movement.getId());
        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }
    
    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createOrganizationItem(Movement movement) {
        ItemStack item = new ItemStack(Material.BOOK);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.organization-name"));
        List<String> lore = new ArrayList<>();
        double organization = Formatter.formatDouble(movement.getOrganization());
        MenuText.add(lore, "menu.movement.organization-level", "organization", organization, "max", movement.getMaxOrganization());
        MenuText.add(lore, "menu.movement.organization-gain", "gain", gain(movement));
        lore.add(" ");
        MenuText.add(lore, "menu.movement.organization-lore");
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, movement.getId());
        item.setItemMeta(m);
        return item;
    }
    
    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createJoinAsSupporterButton(Player player, Movement movement) {
        boolean isSupporter = movement.getSupporters().getAllMembers().contains(Members.key(player));
        ItemStack item = new ItemStack(isSupporter ? Material.RED_BANNER : Material.GREEN_BANNER);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name(isSupporter ? "menu.movement.leave-supporter" : "menu.movement.join-supporter"));
        List<String> lore = new ArrayList<>();
        if (isSupporter) {
            MenuText.add(lore, "menu.movement.leave-supporter-lore");
        } else {
            MenuText.add(lore, "menu.movement.join-supporter-lore");
        }
        lore.add(" ");
        int supporterCount = movement.getSupporters().getAllMembers().size();
        MenuText.add(lore, "menu.movement.current-supporters", "supporters", supporterCount);
        for(String supporter : movement.getSupporters().getFormattedList()) {
            MenuText.add(lore, "menu.movement.entry", "name", MenuText.coloured(supporter));
        }
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, movement.getId());
        item.setItemMeta(m);
        return item;
    }
    
    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createJoinAsForeignBackerButton(Player player, Movement movement) {
        Faction playerFaction = FactionManager.getByMember(Members.key(player));
        boolean isBacker = playerFaction != null && movement.getForeignBackers().contains(playerFaction);
        ItemStack item = new ItemStack(isBacker ? Material.RED_BANNER : Material.YELLOW_BANNER);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name(isBacker ? "menu.movement.leave-backer" : "menu.movement.join-backer"));
        List<String> lore = new ArrayList<>();
        if (isBacker) {
            MenuText.add(lore, "menu.movement.leave-backer-lore");
        } else {
            MenuText.add(lore, "menu.movement.join-backer-lore");
        }
        lore.add(" ");
        int backerCount = movement.getForeignBackers().size();
        MenuText.add(lore, "menu.movement.current-backers", "backers", backerCount);
        for(Faction backer : movement.getForeignBackers()) {
            MenuText.add(lore, "menu.movement.entry", "name", Texts.name(backer.getName()));
        }
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, movement.getId());
        item.setItemMeta(m);
        return item;
    }
    
    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createCausesButton(Movement movement) {
        ItemStack item = new ItemStack(Material.RED_BANNER);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.causes-name"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.movement.causes-lore");
        lore.add(" ");
        MenuText.add(lore, "menu.movement.total-causes", "causes", movement.getCauses().size());
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, movement.getId());
        item.setItemMeta(m);
        return item;
    }
    
    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createCauseItem(Cause cause, Player p, Faction f) {
        ItemStack item = new ItemStack(Material.WRITABLE_BOOK);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(cause.hasLeader() ? MenuText.name("menu.movement.cause-of", "leader", Texts.name(Members.display(cause.getLeader())))
                : MenuText.name("menu.movement.cause-disorganized"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.proposal.action", "action", cause.getAction().getDisplay());
        if (cause.hasLeader()) {
            MenuText.add(lore, "menu.guild.leader", "leader", Texts.name(Members.display(cause.getLeader())));
        } else {
            MenuText.add(lore, "menu.movement.no-leader");
        }
        lore.add(" ");
        LoreWriter.applyProposalLore(cause.getProposal(), lore, p, f, m);
        lore.add(" ");
        int memberCount = cause.getFullMemberList().size();
        MenuText.add(lore, "menu.members", "members", memberCount);
        for(String member : cause.getPool().getFormattedList()) {
            MenuText.add(lore, "menu.movement.entry", "name", MenuText.coloured(member));
        }
        lore.add(" ");
        MenuText.click(lore, "menu.click.view-details");
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.INT, PersistentDataType.INTEGER, cause.getIndex());
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, cause.getMovement().getId());
        item.setItemMeta(m);
        return item;
    }
    
    // Preserve the existing additional-tooltip component selection and legacy item text; hiding the whole tooltip is different.
    @SuppressWarnings({"deprecation"})
    public ItemStack createCauseLeaderItem(Player p, Cause cause) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        if(!cause.hasLeader() && cause.canBeLeader(Members.key(p))) {
            item = new ItemStack(Material.GREEN_CONCRETE);
        } else if(!cause.hasLeader()) {
            item = new ItemStack(Material.RED_CONCRETE);
        }
        ItemMeta m = item.getItemMeta();
        if (item.getType() == Material.PLAYER_HEAD) {
            m.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        }
        m.setDisplayName(MenuText.name("menu.movement.cause-leader-name"));
        List<String> lore = new ArrayList<>();
        if (cause.hasLeader()) {
            MenuText.add(lore, "menu.guild.leader", "leader", Texts.name(Members.display(cause.getLeader())));
        } else {
            MenuText.add(lore, "menu.movement.no-leader-assigned");
        }
        if(!cause.hasLeader()) {
            lore.add(" ");
            if(cause.canBeLeader(Members.key(p))) {
                MenuText.click(lore, "menu.click.become-leader");
            } else {
                MenuText.add(lore, "menu.movement.cannot-lead");
            }
        }
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.INT, PersistentDataType.INTEGER, cause.getIndex());
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, cause.getMovement().getId());
        item.setItemMeta(m);
        return item;
    }
    
    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createCauseProposalItem(Cause cause, Player p, Faction f) {
        ItemStack icon = cause.getProposal().getPoliticalAction().getIcon();
        ItemStack item = icon == null || icon.isEmpty() ? new ItemStack(Material.PAPER) : icon.clone();
        ItemMeta m = item.getItemMeta();
        if (m == null) {
            item = new ItemStack(Material.PAPER);
            m = item.getItemMeta();
        }
        m.setDisplayName(MenuText.name("menu.movement.proposal-name"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.proposal.action", "action", cause.getAction().getDisplay());
        lore.add(" ");
        LoreWriter.applyProposalLore(cause.getProposal(), lore, p, f, m);
        lore.add(" ");
        MenuText.add(lore, "menu.movement.proposal-lore");
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.INT, PersistentDataType.INTEGER, cause.getIndex());
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, cause.getMovement().getId());
        item.setItemMeta(m);
        return item;
    }
    
    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createJoinCauseButton(Player player, Cause cause) {
        boolean isMember = cause.getFullMemberList().contains(Members.key(player));
        ItemStack item = new ItemStack(isMember ? Material.RED_WOOL : Material.GREEN_WOOL);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name(isMember ? "menu.movement.leave-cause" : "menu.movement.join-cause"));
        List<String> lore = new ArrayList<>();
        if (isMember) {
            MenuText.add(lore, "menu.movement.leave-cause-lore");
        } else {
            MenuText.add(lore, "menu.movement.join-cause-lore");
        }
        lore.add(" ");
        int memberCount = cause.getFullMemberList().size();
        MenuText.add(lore, "menu.movement.current-members", "members", memberCount);
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.INT, PersistentDataType.INTEGER, cause.getIndex());
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, cause.getMovement().getId());
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createEndMovmentItem(Movement movement) {
        ItemStack item = TLibs.getItemAPI().getCreator().getItemsAdderItem("mcicons:icon_cancel");
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.end"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.movement.end-lore");
        lore.add("");
        MenuText.click(lore, "menu.click.confirm");
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, movement.getId());
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createEndMovementConfirmItem(Movement movement) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.end-confirm"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.movement.end-confirm-lore");
        lore.add(" ");
        appendMovementSummaryLore(lore, movement);
        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }
    
    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createMovementListItem(Movement movement) {
        ItemStack item = new ItemStack(Material.BLAZE_POWDER);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.name", "leader", Texts.name(Members.display(movement.getLeader()))));
        List<String> lore = new ArrayList<>();
        appendMovementSummaryLore(lore, movement);
        lore.add(" ");
        MenuText.click(lore, "menu.click.view-details");
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, movement.getId());
        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }

    private void appendMovementSummaryLore(List<String> lore, Movement movement) {
        MenuText.add(lore, "menu.guild.leader", "leader", Texts.name(Members.display(movement.getLeader())));
        MenuText.add(lore, "menu.movement.organization", "organization", Formatter.formatDouble(movement.getOrganization()),
                "max", movement.getMaxOrganization(), "gain", gain(movement));
        MenuText.add(lore, "menu.movement.power-of", "power", movement.getPower(), "faction", Texts.name(movement.getFaction().getName()));
        lore.add(" ");
        MenuText.add(lore, "menu.movement.causes", "causes", movement.getCauses().size());
        MenuText.add(lore, "menu.members", "members", movement.getAllMembers().size());
        MenuText.add(lore, "menu.movement.supporters", "supporters", movement.getSupporters().getAllMembers().size());
        MenuText.add(lore, "menu.movement.backers", "backers", movement.getForeignBackers().size());
    }

    /** What the movement's organization changes by in a day; red when it does not grow. */
    private static Component gain(Movement movement) {
        double gain = movement.getOrganizationGain();
        return MenuText.coloured(MenuText.text(gain > 0 ? "menu.value.neutral" : "menu.value.bad", "value", (gain > 0 ? "+" : "") + gain));
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createPhaseItem(Player p, Phase phase, Movement movement) {
        ItemStack item = new ItemStack(Material.RED_CONCRETE);
        if(phase == movement.getPhase()) {
            item = new ItemStack(Material.GREEN_CONCRETE);
        } else if(phase.getIndex() == movement.getPhase().getIndex()-1 && movement.isLeader(Members.key(p))) {
            item = new ItemStack(Material.YELLOW_CONCRETE);
        } else if(phase.getIndex() < 4 && phase.getIndex() == movement.getPhase().getIndex()+1 && movement.getOrganization() >= movement.getPhase().getMaxOrganization() && movement.isLeader(Members.key(p))) {
            item = new ItemStack(Material.YELLOW_CONCRETE);
        }
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.phase-name", "phase", MenuText.coloured(phase.getDisplayName())));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.movement.phase", "phase", MenuText.coloured(phase.getDisplayName()));
        MenuText.add(lore, "menu.movement.phase-max", "max", phase.getMaxOrganization());
        lore.add(" ");
        MenuText.add(lore, "menu.movement.phase-lore");
        lore.add("");
        if(movement.isLeader(Members.key(p))) {
            if(item.getType().equals(Material.RED_CONCRETE)) {
                MenuText.add(lore, "menu.unavailable");
                if(phase.getIndex() > 0 && movement.getPhase().getIndex() == phase.getIndex()-1) {
                    MenuText.add(lore, "menu.movement.phase-needs", "organization", movement.getOrganization(), "max", movement.getPhase().getMaxOrganization());
                }
            } else if(item.getType().equals(Material.YELLOW_CONCRETE)) {
                MenuText.click(lore, "menu.click.change");
            } else if(item.getType().equals(Material.GREEN_CONCRETE)) {
                MenuText.add(lore, "menu.movement.phase-current");
            }
        } else {
            MenuText.add(lore, "menu.movement.phase-leader-only");
        }
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, movement.getId());
        m.getPersistentDataContainer().set(Keys.SECONDARY_STRING_KEY, PersistentDataType.STRING, phase.name());
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createSendDemandsItem(Movement movement) {
        ItemStack item = TLibs.getItemAPI().getCreator().getItemsAdderItem("iasurvival:letter");
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.send-demands"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.movement.send-demands-lore");
        lore.add(" ");
        appendMovementSummaryLore(lore, movement);
        lore.add(" ");
        if(movement.getOrganization() < 100) {
            MenuText.add(lore, "menu.movement.send-demands-needs");
            MenuText.add(lore, "menu.unavailable");
        } else {
            MenuText.click(lore, "menu.click.send-demands");
        }
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, movement.getId());
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createDemandDisbandItem(Faction f, Movement movement) {
        ItemStack item = new ItemStack(Material.IRON_AXE, 1);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.demand-disband"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.movement.demand-disband-lore");
        lore.add(" ");
        if (MovementCrackdownQueries.canCrush(f, movement)) {
            MenuText.click(lore, "menu.click.demand-disband");
        } else {
            MenuText.add(lore, MovementCrackdownQueries.denyReason(f, movement));
            MenuText.add(lore, "menu.unavailable");
        }
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, movement.getId());
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createRefuseDisbandWarningItem() {
        ItemStack item = new ItemStack(Material.BARRIER);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.warning"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.movement.refuse-warning");
        lore.add(" ");
        MenuText.add(lore, "menu.movement.rises-up");
        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createAcceptDisbandButton(Movement movement) {
        ItemStack item = new ItemStack(Material.GREEN_CONCRETE);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.disband"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.movement.disband-lore");
        lore.add(" ");
        MenuText.click(lore, "menu.click.disband");
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, movement.getId());
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createRefuseDisbandButton(Movement movement) {
        ItemStack item = new ItemStack(Material.RED_CONCRETE);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.refuse"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.movement.refuse-lore");
        lore.add(" ");
        MenuText.click(lore, "menu.click.refuse");
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, movement.getId());
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createEmptyCauseSlot(int index) {
        ItemStack item = new ItemStack(Material.GRAY_CONCRETE);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.empty-slot"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.movement.empty-slot-lore");
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.INT, PersistentDataType.INTEGER, index);
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createAvailableCauseSlot(Movement movement, int index) {
        ItemStack item = new ItemStack(Material.YELLOW_CONCRETE);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.new-cause"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.movement.new-cause-lore");
        lore.add(" ");
        MenuText.add(lore, "menu.movement.new-cause-note");
        lore.add(" ");
        MenuText.click(lore, "menu.click.create-cause");
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.INT, PersistentDataType.INTEGER, index);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, "CREATE_CAUSE");
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createDemandItem(Cause cause, Movement movement) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(cause.hasLeader() ? MenuText.name("menu.movement.demand-of", "leader", Texts.name(Members.display(cause.getLeader())))
                : MenuText.name("menu.movement.demand-leaderless"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.proposal.action", "action", cause.getAction().getDisplay());
        lore.add(" ");
        MenuText.add(lore, "menu.movement.demand-lore");
        for (String desc : cause.getProposal().getPoliticalAction().getDescription()) {
            MenuText.add(lore, "menu.movement.demand-line", "line", MenuText.coloured(desc));
        }
        lore.add(" ");
        int memberCount = cause.getFullMemberList().size();
        MenuText.add(lore, "menu.movement.supporters", "supporters", memberCount);
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.INT, PersistentDataType.INTEGER, cause.getIndex());
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, movement.getId());
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createMovementPowerItem(Movement movement) {
        ItemStack item = new ItemStack(Material.NETHER_STAR);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.power-name"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.movement.power", "power", movement.getPower());
        lore.add(" ");
        MenuText.add(lore, "menu.movement.power-lore");
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, movement.getId());
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createDecliningWarningItem() {
        ItemStack item = new ItemStack(Material.BARRIER);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.warning"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.movement.decline-warning");
        lore.add(" ");
        MenuText.add(lore, "menu.movement.rises-up");
        m.setLore(lore);
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createAcceptDemandsButton(Movement movement) {
        ItemStack item = new ItemStack(Material.GREEN_CONCRETE);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.accept"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.movement.accept-lore");
        lore.add(" ");
        MenuText.add(lore, "menu.evict.stability", "percent", Formatter.formatDouble(movement.getStabilityEffect()));
        lore.add(" ");
        MenuText.click(lore, "menu.click.accept");
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, movement.getId());
        item.setItemMeta(m);
        return item;
    }

    // Keep the existing legacy text representation, formatting, and exact-string comparisons.
    @SuppressWarnings("deprecation")
    public ItemStack createDeclineDemandsButton(Movement movement) {
        ItemStack item = new ItemStack(Material.RED_CONCRETE);
        ItemMeta m = item.getItemMeta();
        m.setDisplayName(MenuText.name("menu.movement.decline"));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.movement.decline-lore");
        lore.add(" ");
        MenuText.click(lore, "menu.click.decline");
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, movement.getId());
        item.setItemMeta(m);
        return item;
    }

    // Preserve the existing additional-tooltip component selection and legacy item text; hiding the whole tooltip is different.
    @SuppressWarnings({"deprecation"})
    public ItemStack createTargetButton(Player p, Cause cause) {
        Proposal proposal = cause.getProposal();
        ItemStack item;
        
        if (proposal.hasTarget()) {
            item = new ItemStack(Material.PLAYER_HEAD);
        } else {
            item = new ItemStack(Material.YELLOW_CONCRETE);
        }
        
        ItemMeta m = item.getItemMeta();
        if (item.getType() == Material.PLAYER_HEAD) {
            m.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        }
        m.setDisplayName(MenuText.name(CouncilPeaceQueries.isWarEndAction(proposal.getPoliticalAction().getAction())
                ? "menu.movement.choose-war" : "menu.movement.choose-leader"));
        List<String> lore = new ArrayList<>();
        
        if (proposal.hasTarget()) {
            MenuText.add(lore, "menu.proposal.leader", "leader", Texts.name(Members.display(proposal.getTarget())));
        } else {
            MenuText.add(lore, "menu.movement.no-target");
        }
        
        lore.add(" ");
        if (CouncilPeaceQueries.isWarEndAction(proposal.getPoliticalAction().getAction())) {
            MenuText.add(lore, "menu.movement.target-war-lore");
        } else {
            MenuText.add(lore, "menu.movement.target-leader-lore");
        }
        
        if (cause.hasLeader() && Members.is(p, cause.getLeader())) {
            lore.add(" ");
            MenuText.click(lore, "menu.click.select-target");
        } else {
            lore.add(" ");
            MenuText.add(lore, "menu.movement.target-leader-only");
        }
        
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.INT, PersistentDataType.INTEGER, cause.getIndex());
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, cause.getMovement().getId());
        item.setItemMeta(m);
        return item;
    }

    // Preserve the existing additional-tooltip component selection and legacy item text; hiding the whole tooltip is different.
    @SuppressWarnings({"deprecation"})
    public ItemStack createPotentialTargetItem(Player player, Faction f, String member, int causeIndex) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta m = item.getItemMeta();
        m.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        m.setDisplayName(MenuText.name("menu.member", "member", Texts.name(Members.display(member))));
        List<String> lore = new ArrayList<>();
        MenuText.add(lore, "menu.movement.select-target-lore");
        lore.add(" ");
        MenuText.click(lore, "menu.click.select");
        m.setLore(lore);
        m.getPersistentDataContainer().set(Keys.STRING_KEY, PersistentDataType.STRING, member);
        m.getPersistentDataContainer().set(Keys.INT, PersistentDataType.INTEGER, causeIndex);
        item.setItemMeta(m);
        return item;
    }
}
