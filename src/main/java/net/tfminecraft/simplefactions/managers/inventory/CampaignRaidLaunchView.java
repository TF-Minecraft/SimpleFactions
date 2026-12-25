package net.tfminecraft.simplefactions.managers.inventory;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.identity.Members;


import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidResults;
import java.time.Instant;
import java.util.List;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.holder.CampaignRaidLaunchHolder;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.enums.SFGUI;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaid;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidEligibilityService;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidMessages;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidResults.LaunchResult;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidResults.ValidateLaunchOutcome;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidResults.ValidateLaunchResult;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleSideMembers;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock;
import net.tfminecraft.simplefactions.war.campaign.raid.RaidTargetService.RaidTargetCandidate;
import net.tfminecraft.simplefactions.war.core.Side;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;

public class CampaignRaidLaunchView {
	private static final int SUMMARY_SLOT = 10;
	private static final int LIST_START_SLOT = 12;
	private static final int LIST_END_SLOT = 44;
	private static final int BACK_SLOT = 53;
	private static final int PREVIOUS_SLOT = 45;
	private static final int NEXT_SLOT = 52;
	private static final int PAGE_SIZE = LIST_END_SLOT - LIST_START_SLOT + 1;

	public InventoryManager inv;
	public CampaignCreator creator = new CampaignCreator();

	public CampaignRaidLaunchView(InventoryManager inv) {
		this.inv = inv;
	}

	public void openSourcePage(Player player, War war, Faction viewerFaction) {
		openSourcePage(player, war, viewerFaction, true);
	}

	public void openSourcePage(Player player, War war, Faction viewerFaction, boolean openInventory) {
		openSourcePage(player, war, viewerFaction, openInventory, null);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void openSourcePage(Player player, War war, Faction viewerFaction, boolean openInventory, Inventory existingInventory) {
		if (!validateParticipation(player, war, viewerFaction)) {
			return;
		}
		Instant now = CampaignClock.now();
		List<Installation> sources = CampaignRaidEligibilityService.listValidSources(
				war, viewerFaction.getId(), now);

		Inventory inventory = existingInventory != null ? existingInventory
				: SimpleFactions.plugin.getServer().createInventory(
						new CampaignRaidLaunchHolder(war.getId(), null),
						54,
						MenuText.title("menu.raid.source-title", "war", Texts.name(war.getName())));
		inventory.clear();

		inventory.setItem(SUMMARY_SLOT, creator.createRaidLaunchSummaryItem(
				war, viewerFaction, null, sources.isEmpty(), now));

		CampaignRaidLaunchHolder holder = (CampaignRaidLaunchHolder) inventory.getHolder(false);
		int start = preparePage(inventory, holder, sources.size());
		int end = Math.min(start + PAGE_SIZE, sources.size());
		for (int index = start; index < end; index++) {
			int slot = LIST_START_SLOT + index - start;
			Installation installation = sources.get(index);
			inventory.setItem(
					slot,
					creator.createRaidLaunchInstallationItem(war, installation, null, true));
		}
		clearUnusedListSlots(inventory, end - start);
		inventory.setItem(BACK_SLOT, inv.createBackButton(SFGUI.CAMPAIGN_VIEW));
		if (openInventory) {
			player.openInventory(inventory);
		}
	}

	public void openTargetPage(Player player, War war, Faction viewerFaction, String sourceInstallationId) {
		openTargetPage(player, war, viewerFaction, sourceInstallationId, true);
	}

	public void openTargetPage(
			Player player,
			War war,
			Faction viewerFaction,
			String sourceInstallationId,
			boolean openInventory) {
		openTargetPage(player, war, viewerFaction, sourceInstallationId, openInventory, null);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void openTargetPage(
			Player player,
			War war,
			Faction viewerFaction,
			String sourceInstallationId,
			boolean openInventory,
			Inventory existingInventory) {
		if (!validateParticipation(player, war, viewerFaction)) {
			return;
		}
		Instant now = CampaignClock.now();
		Installation source = viewerFaction.getInstallationHandler().getById(sourceInstallationId);
		List<RaidTargetCandidate> targets = CampaignRaidEligibilityService.listValidTargets(
				war, viewerFaction.getId(), sourceInstallationId, now);

		Inventory inventory = existingInventory != null ? existingInventory
				: SimpleFactions.plugin.getServer().createInventory(
						new CampaignRaidLaunchHolder(war.getId(), sourceInstallationId),
						54,
						MenuText.title("menu.raid.target-title", "war", Texts.name(war.getName())));
		inventory.clear();

		inventory.setItem(SUMMARY_SLOT, creator.createRaidLaunchSummaryItem(
				war, viewerFaction, source, targets.isEmpty(), now));

		CampaignRaidLaunchHolder holder = (CampaignRaidLaunchHolder) inventory.getHolder(false);
		int start = preparePage(inventory, holder, targets.size());
		int end = Math.min(start + PAGE_SIZE, targets.size());
		for (int index = start; index < end; index++) {
			int slot = LIST_START_SLOT + index - start;
			RaidTargetCandidate candidate = targets.get(index);
			Faction owner = FactionManager.getByString(candidate.ownerFactionId());
			String ownerName = owner != null ? owner.getName() : candidate.ownerFactionId();
			inventory.setItem(
					slot,
					creator.createRaidLaunchInstallationItem(
							war, candidate.installation(), ownerName, false));
		}
		clearUnusedListSlots(inventory, end - start);
		inventory.setItem(BACK_SLOT, inv.createBackButton(SFGUI.CAMPAIGN_RAID_LAUNCH_VIEW));
		if (openInventory) {
			player.openInventory(inventory);
		}
	}

	public void click(InventoryClickEvent e, Inventory inventory, Player player) {
		if (!(inventory.getHolder(false) instanceof CampaignRaidLaunchHolder holder)) {
			return;
		}
		e.setCancelled(true);

		War war = WarManager.getById(holder.getWarId());
		if (war == null || !war.isActive()) {
			CampaignRaidMessages.WAR_INACTIVE.send(player);
			return;
		}

		Faction viewerFaction = resolveViewerFaction(player, war);
		if (viewerFaction == null) {
			CampaignRaidMessages.NOT_PARTICIPANT.send(player);
			return;
		}

		int slot = e.getSlot();
		if (slot == BACK_SLOT) {
			if (holder.isSourcePage()) {
				inv.campaignView.campaignView(player, war, true);
			} else {
				openSourcePage(player, war, viewerFaction, true);
			}
			player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			return;
		}

		if (slot == PREVIOUS_SLOT || slot == NEXT_SLOT) {
			holder.setPage(holder.getPage() + (slot == NEXT_SLOT ? 1 : -1));
			if (holder.isSourcePage()) {
				openSourcePage(player, war, viewerFaction, false, inventory);
			} else {
				openTargetPage(player, war, viewerFaction, holder.getSourceInstallationId(), false, inventory);
			}
			return;
		}

		if (!viewerFaction.isLeader(Members.key(player))) {
			CampaignRaidMessages.NOT_LEADER.send(player);
			return;
		}

		ItemStack clicked = e.getCurrentItem();
		if (clicked == null || clicked.getItemMeta() == null) {
			return;
		}
		ItemMeta meta = clicked.getItemMeta();

		Integer launchWarId = meta.getPersistentDataContainer().get(
				CampaignCreator.raidLaunchWarKey(),
				PersistentDataType.INTEGER);
		String installationId = meta.getPersistentDataContainer().get(
				CampaignCreator.raidLaunchInstallationIdKey(),
				PersistentDataType.STRING);
		if (launchWarId == null || installationId == null || launchWarId != war.getId()) {
			return;
		}

		Instant now = CampaignClock.now();
		if (holder.isSourcePage()) {
			if (CampaignRaidService.canLaunch(war, viewerFaction, now) != LaunchResult.STARTED) {
				sendLaunchFailure(player, war, viewerFaction, now);
				return;
			}
			openTargetPage(player, war, viewerFaction, installationId, true);
			player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
			return;
		}

		String sourceId = holder.getSourceInstallationId();
		ValidateLaunchOutcome outcome = CampaignRaidEligibilityService.validateLaunch(
				war, viewerFaction.getId(), sourceId, installationId, now);
		if (outcome.result() != ValidateLaunchResult.OK) {
			Reply message = CampaignRaidMessages.messageForValidateResult(outcome.result());
			if (message != null) {
				message.send(player);
			}
			return;
		}

		// The same source, target and instant passed validation above on this server thread.
		CampaignRaidService.beginMuster(war, viewerFaction, sourceId, installationId, now);

		WarManager.persist(war);
		Installation target = CampaignRaidEligibilityService.resolveTargetInstallation(war, viewerFaction.getId(), installationId);
		broadcastRaidCalled(war, viewerFaction, target);
		Reply.of("raid.muster-started").send(player);
		player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
		inv.campaignView.campaignView(player, war, true);
	}

	private void sendLaunchFailure(
			Player player,
			War war,
			Faction faction,
			Instant now) {
		LaunchResult launch = CampaignRaidService.canLaunch(war, faction, now);
		Reply message = CampaignRaidMessages.messageForLaunchResult(launch);
		if (message != null) {
			message.send(player);
		}
	}

	private void broadcastRaidCalled(War war, Faction launcher, Installation target) {
		CampaignRaid raid = CampaignRaidService.getActive(war);
		Reply message = CampaignRaidMessages.buildRaidCalledMessage(launcher, target, raid.getId());
		Side side = war.getSide(launcher);
		for (String memberName : BattleSideMembers.collectEligibleMemberNames(side)) {
			Player online = Members.player(memberName);
			if (online != null && online.isOnline()) {
				message.send(online);
			}
		}
	}

	private boolean validateParticipation(Player player, War war, Faction viewerFaction) {
		if (war == null || !war.isActive()) {
			CampaignRaidMessages.WAR_INACTIVE.send(player);
			return false;
		}
		if (viewerFaction == null || !war.isParticipating(viewerFaction)) {
			CampaignRaidMessages.NOT_PARTICIPANT.send(player);
			return false;
		}
		return true;
	}

	private Faction resolveViewerFaction(Player player, War war) {
		Faction leaderFaction = FactionManager.getByLeader(Members.key(player));
		if (leaderFaction != null && war.isParticipating(leaderFaction)) {
			return leaderFaction;
		}
		Faction memberFaction = FactionManager.getByMember(Members.key(player));
		if (memberFaction != null && war.isParticipating(memberFaction)) {
			return memberFaction;
		}
		return null;
	}

	private int preparePage(Inventory inventory, CampaignRaidLaunchHolder holder, int count) {
		int lastPage = Math.max(0, (count - 1) / PAGE_SIZE);
		holder.setPage(Math.min(holder.getPage(), lastPage));
		if (holder.getPage() > 0) {
			inventory.setItem(PREVIOUS_SLOT, DefaultCreator.createPreviousPageButton());
		}
		if (holder.getPage() < lastPage) {
			inventory.setItem(NEXT_SLOT, DefaultCreator.createNextPageButton());
		}
		return holder.getPage() * PAGE_SIZE;
	}

	private void clearUnusedListSlots(Inventory inventory, int usedCount) {
		for (int slot = LIST_START_SLOT + usedCount; slot <= LIST_END_SLOT; slot++) {
			inventory.setItem(slot, new ItemStack(Material.AIR, 1));
		}
	}
}
