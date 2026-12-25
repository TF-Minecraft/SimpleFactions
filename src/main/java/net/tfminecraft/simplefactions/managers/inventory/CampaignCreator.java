package net.tfminecraft.simplefactions.managers.inventory;


import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.battle.campaign.BattleNamingService;
import net.tfminecraft.simplefactions.war.enums.BattleSchedulePhase;
import net.tfminecraft.simplefactions.war.pathfinder.TitleManagerProvinceOwnerLookup;
import net.tfminecraft.simplefactions.war.campaign.progression.BelligerentRole;
import net.tfminecraft.simplefactions.war.campaign.progression.CampaignCapabilityService;
import net.tfminecraft.simplefactions.war.campaign.progression.CampaignNavyGate;
import net.tfminecraft.simplefactions.war.campaign.ui.CampaignRouteEntry;
import net.tfminecraft.simplefactions.war.campaign.ui.CampaignRouteRenderer;
import net.tfminecraft.simplefactions.war.campaign.runtime.pick.BattleInstallationPickService;
import net.tfminecraft.simplefactions.war.campaign.availability.AvailabilityCalendar;
import net.tfminecraft.simplefactions.war.campaign.availability.AvailabilityMarks;
import net.tfminecraft.simplefactions.war.campaign.availability.AvailabilityScheduler;
import net.tfminecraft.simplefactions.war.campaign.availability.LockedBattleDay;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleWindowService;
import net.tfminecraft.simplefactions.war.campaign.schedule.CampaignScheduleService;
import net.tfminecraft.simplefactions.war.campaign.schedule.ScheduledCampaignBattle;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock;
import net.tfminecraft.simplefactions.war.campaign.ui.CampaignScheduleCountdown;
import net.tfminecraft.simplefactions.war.campaign.ui.CampaignUiCopy;
import net.tfminecraft.simplefactions.war.campaign.ui.CampaignUiTimeFormatter;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidLaunchAvailability;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidLaunchAvailability.LaunchAvailability;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.managers.inventory.IconGetter;
import net.tfminecraft.tlibs.TLibs;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;

public class CampaignCreator {
	private final TitleManagerProvinceOwnerLookup owners = new TitleManagerProvinceOwnerLookup();
	private final InstallationCreator installationCreator = new InstallationCreator();

	public static NamespacedKey installationsEntryWarKey() {
		return new NamespacedKey(SimpleFactions.plugin, "campaign_installations_entry_war");
	}

	public static NamespacedKey installationPickWarKey() {
		return new NamespacedKey(SimpleFactions.plugin, "campaign_installation_pick_war");
	}

	public static NamespacedKey installationPickIdKey() {
		return new NamespacedKey(SimpleFactions.plugin, "campaign_installation_pick_id");
	}

	public static NamespacedKey raidEntryWarKey() {
		return new NamespacedKey(SimpleFactions.plugin, "campaign_raid_entry_war");
	}

	public static NamespacedKey raidLaunchWarKey() {
		return new NamespacedKey(SimpleFactions.plugin, "campaign_raid_launch_war");
	}

	public static NamespacedKey raidLaunchInstallationIdKey() {
		return new NamespacedKey(SimpleFactions.plugin, "campaign_raid_launch_installation_id");
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createRouteEntryItem(War war, Faction viewer, CampaignRouteEntry entry) {
		Optional<ScheduledCampaignBattle> slot = CampaignScheduleService.slotAt(
				war,
				entry.scheduleIndex(),
				entry.scheduleLeg());
		if (slot.isEmpty()) {
			ItemStack fallback = new ItemStack(Material.BARRIER, 1);
			ItemMeta fallbackMeta = fallback.getItemMeta();
			fallbackMeta.setDisplayName(MenuText.name("menu.campaign.battle",
					"battle", MenuText.word("menu.province", "id", entry.provinceId())));
			fallback.setItemMeta(fallbackMeta);
			return fallback;
		}
		ScheduledCampaignBattle battle = slot.get();
		Material material = CampaignRouteRenderer.resolveRouteEntryMaterial(war, viewer, entry, battle, owners);
		ItemStack item = new ItemStack(material, 1);
		ItemMeta meta = item.getItemMeta();
		String displayName = resolveRouteDisplayName(war, entry, battle);
		meta.setDisplayName(MenuText.name("menu.campaign.battle", "battle", MenuText.coloured(displayName)));
		meta.setLore(CampaignRouteRenderer.buildRouteLore(war, entry, owners));
		NamespacedKey provinceKey = new NamespacedKey(SimpleFactions.plugin, "campaign_province");
		meta.getPersistentDataContainer().set(provinceKey, PersistentDataType.INTEGER, entry.provinceId());
		if (entry.hasBattleSlot()) {
			NamespacedKey scheduleKey = new NamespacedKey(SimpleFactions.plugin, "campaign_schedule_index");
			meta.getPersistentDataContainer().set(scheduleKey, PersistentDataType.INTEGER, entry.scheduleIndex());
			NamespacedKey legKey = new NamespacedKey(SimpleFactions.plugin, "campaign_schedule_leg");
			meta.getPersistentDataContainer().set(legKey, PersistentDataType.STRING, entry.scheduleLeg().name());
		}
		item.setItemMeta(meta);
		return item;
	}

	private String resolveRouteDisplayName(War war, CampaignRouteEntry entry, ScheduledCampaignBattle slot) {
		return BattleNamingService.resolveScheduledDisplayName(
				war,
				entry.scheduleLeg(),
				entry.scheduleIndex(),
				slot,
				entry.provinceId());
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createFirstBattleMarkerItem() {
		ItemStack item = TLibs.getItemAPI().getCreator().getItemsAdderItem("mcicons:icon_up_gray");
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.campaign.first-battle"));
		meta.setLore(null);
		item.setItemMeta(meta);
		return item;
	}

	public ItemStack createInfoItem(War war, Faction viewerFaction, UUID viewerUuid) {
		return createInfoItem(war, viewerFaction, viewerUuid, null);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createInfoItem(
			War war,
			Faction viewerFaction,
			UUID viewerUuid,
			Function<UUID, Faction> uuidToFaction) {
		ItemStack item = new ItemStack(Material.BOOK, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.campaign.info"));
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.campaign.initiative-attacker", "points", war.getInitiativeAttacker());
		MenuText.add(lore, "menu.campaign.initiative-defender", "points", war.getInitiativeDefender());
		MenuText.add(lore, "menu.campaign.initiative-holder",
				"side", CampaignUiCopy.formatInitiativeHolder(war.getInitiativeHolder()));
		MenuText.add(lore, "menu.campaign.phase", "phase", CampaignUiCopy.titleCasePhase(war.getCampaignPhase()));
		if (war.isWhitePeaceProposedByAttacker()) {
			MenuText.add(lore, "menu.campaign.peace-attacker");
		}
		if (war.isWhitePeaceProposedByDefender()) {
			MenuText.add(lore, "menu.campaign.peace-defender");
		}
		lore.addAll(buildScheduleInfoLines(war, viewerUuid, uuidToFaction));
		meta.setLore(lore);
		item.setItemMeta(meta);
		return item;
	}

	public static List<String> buildScheduleInfoLines(
			War war,
			UUID viewerUuid,
			Function<UUID, Faction> uuidToFaction) {
		List<String> lines = new ArrayList<>();
		if (war == null) {
			return lines;
		}
		if (war.isBuildupFrozen()) {
			MenuText.add(lines, "menu.campaign.buildup-frozen");
		}
		LocalDate battleDay = war.getBattleDay();
		if (battleDay == null) {
			MenuText.add(lines, "menu.campaign.battle-day-unset");
		} else {
			MenuText.add(lines, "menu.campaign.battle-day", "date", AvailabilityCalendar.label(battleDay));
		}
		BattleSchedulePhase schedulePhase = war.getBattleSchedulePhase();
		LockedBattleDay locked = battleDay == null ? null : war.getAvailability().battleDay(battleDay);
		if (locked != null && schedulePhase != BattleSchedulePhase.SCHEDULED) {
			if (locked.hour() != null) {
				MenuText.add(lines, "menu.campaign.start-time",
						"time", CampaignUiTimeFormatter.formatUtcHour(battleDay, locked.hour()));
			} else {
				MenuText.add(lines, "menu.campaign.start-time-decided",
						"time", CampaignUiTimeFormatter.formatDateTime(AvailabilityCalendar.timeLockAt(battleDay)));
			}
		}
		Instant now = CampaignClock.now();
		if (AvailabilityScheduler.isScheduling(war)) {
			Instant nextLock = AvailabilityCalendar.nextLockAt(war, now);
			if (nextLock != null) {
				MenuText.add(lines, "menu.campaign.next-decision",
						"time", CampaignUiTimeFormatter.formatDateTime(nextLock));
			}
		}
		MenuText.add(lines, "menu.campaign.status", "status", CampaignUiCopy.resolveActivityStatus(war));
		if (viewerUuid != null && AvailabilityScheduler.isScheduling(war)) {
			List<LocalDate> visible = AvailabilityCalendar.visibleDates(war, now);
			boolean marked = visible.stream().anyMatch(date -> war.getAvailability().hasMarksOn(viewerUuid, date));
			MenuText.add(lines, marked ? "menu.campaign.yours-marked"
					: AvailabilityMarks.saidNone(war, viewerUuid, visible.get(0))
							? "menu.campaign.yours-none" : "menu.campaign.yours-unmarked");
		}

		if (schedulePhase == BattleSchedulePhase.SCHEDULED) {
			Instant fightAt = war.getScheduledBattleAt();
			if (fightAt != null) {
				MenuText.add(lines, "menu.campaign.fight-at", "time", CampaignUiTimeFormatter.formatInstant(fightAt));
				CampaignScheduleCountdown.formatNextMilestone(war, now)
						.ifPresent(lines::add);
			}
			if (war.getScheduledBattleProvinceId() != null) {
				MenuText.add(lines, "menu.campaign.battle-province", "province", war.getScheduledBattleProvinceId());
			}
		}

		return lines;
	}

	public static List<String> buildEnemyInstallationIntelLines(
			War war,
			Faction viewerFaction,
			Instant now) {
		List<String> lines = new ArrayList<>();
		if (war == null || viewerFaction == null || !war.isParticipating(viewerFaction)) {
			return lines;
		}
		if (!BattleInstallationPickService.isLocked(war, now)) {
			MenuText.add(lines, "menu.campaign.intel-hidden", "time", picksLock());
			return lines;
		}
		MenuText.add(lines, "menu.campaign.intel-header");
		Map<String, Set<String>> enemyPicks = BattleInstallationPickService.getVisibleEnemyPicks(
				war, viewerFaction.getId(), now);
		for (Map.Entry<String, Set<String>> entry : enemyPicks.entrySet()) {
			Faction enemy = FactionManager.getByString(entry.getKey());
			String factionName = enemy != null ? enemy.getName() : entry.getKey();
			Set<String> picks = entry.getValue();
			if (picks == null || picks.isEmpty()) {
				MenuText.add(lines, "menu.campaign.intel-none", "faction", Texts.name(factionName));
				continue;
			}
			List<String> names = new ArrayList<>();
			if (enemy != null) {
				for (String installationId : picks) {
					Installation installation = enemy.getInstallationHandler().getById(installationId);
					names.add(installation != null ? installation.getName() : installationId);
				}
			} else {
				names.addAll(picks);
			}
			MenuText.add(lines, "menu.campaign.intel-entry", "faction", Texts.name(factionName),
					"installations", Texts.name(String.join(", ", names)));
		}
		return lines;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createEnemyInstallationIntelItem(War war, Faction viewerFaction) {
		ItemStack item = new ItemStack(Material.WRITABLE_BOOK, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.campaign.intel"));
		meta.setLore(buildEnemyInstallationIntelLines(war, viewerFaction, CampaignClock.now()));
		item.setItemMeta(meta);
		return item;
	}

	/** When installation picks lock and the enemy's show: {@code 16:00 CET on the battle day}. */
	static String picksLock() {
		return MenuText.word("menu.campaign.picks-lock", "time", BattleWindowService.formatHourLabel(Cache.warVoteCloseHour));
	}

	public static NamespacedKey availabilityWarKey() {
		return new NamespacedKey(SimpleFactions.plugin, "campaign_availability_war");
	}

	/** Opens the war's availability grid. */
	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createAvailabilityButton(War war) {
		ItemStack item = new ItemStack(Material.CLOCK, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.campaign.availability"));
		List<String> lore = MenuText.lines("menu.campaign.availability-lore");
		MenuText.click(lore, "menu.campaign.click.open");
		meta.setLore(lore);
		meta.getPersistentDataContainer().set(availabilityWarKey(), PersistentDataType.INTEGER, war.getId());
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createAutoresolveProposeButton(War war, BelligerentRole side) {
		ItemStack item = new ItemStack(Material.GRAY_BANNER, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name(side == BelligerentRole.ATTACKER
				? "menu.campaign.autoresolve-attacker" : "menu.campaign.autoresolve-defender"));
		meta.setLore(MenuText.lines("menu.campaign.autoresolve-lore"));
		NamespacedKey warKey = new NamespacedKey(SimpleFactions.plugin, "campaign_autoresolve_war");
		NamespacedKey sideKey = new NamespacedKey(SimpleFactions.plugin, "campaign_autoresolve_side");
		meta.getPersistentDataContainer().set(warKey, PersistentDataType.INTEGER, war.getId());
		meta.getPersistentDataContainer().set(sideKey, PersistentDataType.STRING, side.name());
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createRetreatButton(War war) {
		ItemStack item = new ItemStack(Material.ORANGE_BANNER, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.campaign.retreat"));
		meta.setLore(MenuText.lines("menu.campaign.retreat-lore"));
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "campaign_retreat");
		meta.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, war.getId());
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createSurrenderButton(War war) {
		ItemStack item = new ItemStack(Material.RED_BANNER, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.campaign.surrender"));
		meta.setLore(MenuText.lines("menu.campaign.surrender-lore"));
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "campaign_surrender");
		meta.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, war.getId());
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createAcceptPeaceButton(War war) {
		ItemStack item = new ItemStack(Material.WHITE_BANNER, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.campaign.peace"));
		meta.setLore(MenuText.lines("menu.campaign.peace-lore"));
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "campaign_accept_peace");
		meta.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, war.getId());
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createPushButton(War war) {
		boolean navyBlocked = !CampaignNavyGate.winnerCanContestNextNaval(
				war,
				war != null ? war.getPostBattleWinnerCoalition() : null);
		if (navyBlocked) {
			ItemStack item = new ItemStack(Material.GRAY_CONCRETE, 1);
			ItemMeta meta = item.getItemMeta();
			meta.setDisplayName(MenuText.name("menu.campaign.push-blocked"));
			meta.setLore(MenuText.lines("menu.campaign.push-blocked-lore"));
			item.setItemMeta(meta);
			return item;
		}
		ItemStack item = new ItemStack(Material.LIME_CONCRETE, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.campaign.push"));
		meta.setLore(MenuText.lines("menu.campaign.push-lore"));
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "campaign_push");
		meta.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, war.getId());
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createHoldButton(War war) {
		ItemStack item = new ItemStack(Material.YELLOW_CONCRETE, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.campaign.hold"));
		meta.setLore(MenuText.lines("menu.campaign.hold-lore"));
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "campaign_hold");
		meta.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, war.getId());
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createLoserAttackButton(War war) {
		if (!CampaignCapabilityService.canMountOffensiveAfterLoserAttack(war)) {
			ItemStack item = new ItemStack(Material.GRAY_CONCRETE, 1);
			ItemMeta meta = item.getItemMeta();
			meta.setDisplayName(MenuText.name("menu.campaign.attack-blocked"));
			meta.setLore(MenuText.lines("menu.campaign.attack-blocked-lore"));
			item.setItemMeta(meta);
			return item;
		}
		ItemStack item = new ItemStack(Material.RED_CONCRETE, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.campaign.attack"));
		meta.setLore(MenuText.lines("menu.campaign.attack-lore"));
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "campaign_attack");
		meta.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, war.getId());
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createLoserAcceptPeaceButton(War war) {
		ItemStack item = new ItemStack(Material.WHITE_CONCRETE, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.campaign.peace"));
		meta.setLore(MenuText.lines("menu.campaign.peace-lore-choice"));
		NamespacedKey key = new NamespacedKey(SimpleFactions.plugin, "campaign_loser_peace");
		meta.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, war.getId());
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createInstallationsEntryButton(War war, Faction viewerFaction) {
		ItemStack item = IconGetter.getIconOrDefault("march", Material.GREEN_CONCRETE);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.campaign.installations"));
		int committed = viewerFaction != null
				? BattleInstallationPickService.getPicks(war, viewerFaction.getId()).size()
				: 0;
		boolean locked = BattleInstallationPickService.isLocked(war, CampaignClock.now());
		List<String> lore = new ArrayList<>();
		MenuText.click(lore, "menu.campaign.click.commit-installations");
		MenuText.add(lore, "menu.campaign.committed", "count", committed);
		if (locked) {
			MenuText.add(lore, "menu.campaign.locked", "time", picksLock());
		} else {
			MenuText.add(lore, "menu.campaign.leader-until", "time", picksLock());
		}
		meta.setLore(lore);
		meta.getPersistentDataContainer().set(installationsEntryWarKey(), PersistentDataType.INTEGER, war.getId());
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createInstallationPickSummaryItem(War war, Faction faction, boolean locked) {
		ItemStack item = new ItemStack(Material.GREEN_CONCRETE, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name("menu.campaign.picks"));
		int committed = faction != null
				? BattleInstallationPickService.getPicks(war, faction.getId()).size()
				: 0;
		List<String> lore = new ArrayList<>();
		MenuText.add(lore, "menu.campaign.committed", "count", committed);
		if (locked) {
			MenuText.add(lore, "menu.campaign.locked", "time", picksLock());
		} else {
			MenuText.add(lore, "menu.campaign.picks-hint");
		}
		meta.setLore(lore);
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createInstallationPickToggleItem(
			War war,
			Installation installation,
			boolean selected,
			boolean locked,
			boolean zocLocked) {
		ItemStack item = installationCreator.createInstallationIcon(installation).clone();
		ItemMeta meta = item.getItemMeta();
		List<String> lore = meta.getLore() != null ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
		if (selected) {
			MenuText.add(lore, "menu.campaign.picked");
			meta.addEnchant(Enchantment.UNBREAKING, 1, true);
			meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
		}
		if (zocLocked) {
			MenuText.add(lore, "menu.campaign.pick-required");
		} else if (locked) {
			MenuText.add(lore, "menu.campaign.locked", "time", picksLock());
		} else if (!selected) {
			MenuText.click(lore, "menu.campaign.click.commit");
		} else {
			MenuText.click(lore, "menu.campaign.click.uncommit");
		}
		meta.setLore(lore);
		if (war != null && (!locked || zocLocked)) {
			meta.getPersistentDataContainer().set(
					installationPickWarKey(), PersistentDataType.INTEGER, war.getId());
			meta.getPersistentDataContainer().set(
					installationPickIdKey(), PersistentDataType.STRING, installation.getId());
		}
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createStartRaidEntryButton(War war, Faction viewerFaction, Instant now) {
		LaunchAvailability availability = CampaignRaidLaunchAvailability.describe(war, viewerFaction, now);
		ItemStack item = availability.enabled()
				? new ItemStack(Material.CROSSBOW, 1)
				: new ItemStack(Material.GRAY_STAINED_GLASS_PANE, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(MenuText.name(availability.enabled() ? "menu.raid.start" : "menu.raid.start-blocked"));
		meta.setLore(availability.loreLines());
		if (availability.enabled()) {
			meta.getPersistentDataContainer().set(raidEntryWarKey(), PersistentDataType.INTEGER, war.getId());
		}
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createRaidLaunchSummaryItem(
			War war,
			Faction faction,
			Installation selectedSource,
			boolean emptyList,
			Instant now) {
		ItemStack item = new ItemStack(Material.WRITABLE_BOOK, 1);
		ItemMeta meta = item.getItemMeta();
		if (selectedSource == null) {
			meta.setDisplayName(MenuText.name("menu.raid.pick-source"));
			List<String> lore = new ArrayList<>();
			MenuText.add(lore, "menu.raid.pick-source-lore");
			if (emptyList) {
				MenuText.add(lore, "menu.raid.no-sources");
			}
			meta.setLore(lore);
		} else {
			meta.setDisplayName(MenuText.name("menu.raid.pick-target"));
			List<String> lore = new ArrayList<>();
			MenuText.add(lore, "menu.raid.source", "installation", Texts.name(selectedSource.getName()));
			if (emptyList) {
				MenuText.add(lore, "menu.raid.no-targets");
			} else {
				MenuText.add(lore, "menu.raid.pick-target-lore");
			}
			meta.setLore(lore);
		}
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public ItemStack createRaidLaunchInstallationItem(
			War war,
			Installation installation,
			String ownerFactionName,
			boolean sourcePage) {
		ItemStack item = installationCreator.createInstallationIcon(installation).clone();
		ItemMeta meta = item.getItemMeta();
		List<String> lore = meta.getLore() != null ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
		if (ownerFactionName != null && !ownerFactionName.isBlank()) {
			MenuText.add(lore, "menu.raid.owner", "faction", Texts.name(ownerFactionName));
		}
		if (sourcePage) {
			MenuText.click(lore, "menu.raid.click.targets");
		} else {
			MenuText.click(lore, "menu.raid.click.launch");
		}
		meta.setLore(lore);
		meta.getPersistentDataContainer().set(raidLaunchWarKey(), PersistentDataType.INTEGER, war.getId());
		meta.getPersistentDataContainer().set(
				raidLaunchInstallationIdKey(), PersistentDataType.STRING, installation.getId());
		item.setItemMeta(meta);
		return item;
	}
}
