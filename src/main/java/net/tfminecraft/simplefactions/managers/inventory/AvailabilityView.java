package net.tfminecraft.simplefactions.managers.inventory;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.managers.holder.AvailabilityHolder;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.campaign.availability.AvailabilityCalendar;
import net.tfminecraft.simplefactions.war.campaign.availability.AvailabilityCalendar.DateState;
import net.tfminecraft.simplefactions.war.campaign.availability.AvailabilityMarks;
import net.tfminecraft.simplefactions.war.campaign.availability.AvailabilityScheduler;
import net.tfminecraft.simplefactions.war.campaign.availability.AvailabilityTally;
import net.tfminecraft.simplefactions.war.campaign.availability.AvailabilityTally.HourCount;
import net.tfminecraft.simplefactions.war.campaign.availability.AvailabilityTally.HourNames;
import net.tfminecraft.simplefactions.war.campaign.availability.BattleAvailability;
import net.tfminecraft.simplefactions.war.campaign.availability.LockedBattleDay;
import net.tfminecraft.simplefactions.war.campaign.progression.BelligerentRole;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleScheduleLookups;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleWindowService;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock;
import net.tfminecraft.simplefactions.war.campaign.ui.CampaignUiCopy;
import net.tfminecraft.simplefactions.war.campaign.ui.CampaignUiTimeFormatter;
import net.tfminecraft.simplefactions.war.campaign.vote.BattleVoteReminders;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.history.WarHistoryEvents;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;

/**
 * "When can you fight?": one column per date, one row per start hour. The top row holds the dates
 * (a click marks or clears the whole date), the left column the start times, the right column the
 * player's status, how it works, "none of these days work", the website link and the way back.
 * Like a shared availability poll, each time is coloured by how many of both sides can come, the
 * player's own times glow, and hovering a time names who marked it.
 */
public class AvailabilityView {
	public static final int DATE_COLUMNS = 7;
	public static final int HOUR_ROWS = 5;
	static final int STATUS_SLOT = 8;
	static final int HELP_SLOT = 17;
	static final int NONE_SLOT = 26;
	static final int WEBSITE_SLOT = 35;
	static final int BACK_SLOT = 53;
	/** Names listed per side on a time before "+N more". */
	static final int NAMES_SHOWN = 5;

	public InventoryManager inv;

	public AvailabilityView(InventoryManager inv) {
		this.inv = inv;
	}

	/** Opens the grid for a player who marks in this war, or says why not. Returns whether it opened. */
	public boolean open(Player player, War war) {
		if (war == null || !AvailabilityScheduler.isScheduling(war)) {
			player.sendMessage("§c" + AvailabilityMarks.NO_SCHEDULE);
			return false;
		}
		if (BattleScheduleLookups.voterFaction(war, player) == null) {
			player.sendMessage("§c" + AvailabilityMarks.NOT_ELIGIBLE);
			return false;
		}
		Instant now = CampaignClock.now();
		List<LocalDate> dates = AvailabilityCalendar.visibleDates(war, now);
		Inventory inventory = SimpleFactions.plugin.getServer().createInventory(
				new AvailabilityHolder(war.getId(), dates), 54, war.getName() + " §7When can you fight?");
		populate(inventory, war, dates, player.getUniqueId(), now);
		player.openInventory(inventory);
		return true;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	void populate(Inventory inventory, War war, List<LocalDate> dates, UUID account, Instant now) {
		inventory.clear();
		List<Integer> hours = BattleWindowService.listValidHours();
		LocalDate first = dates.get(0);
		inventory.setItem(0, item(Material.CLOCK, CampaignUiCopy.VALUE + "Start times",
				List.of(CampaignUiCopy.LABEL + "Each row is a start time, each column a day.")));
		for (int row = 1; row <= HOUR_ROWS; row++) {
			inventory.setItem(row * 9, row - 1 < hours.size()
					// The schedule's own clock is the same on every date; each cell gives its date's other time zones.
					? item(Material.CLOCK, CampaignUiCopy.VALUE + BattleWindowService.formatHourLabel(hours.get(row - 1)),
							List.of())
					: inv.getFiller(Material.GRAY_STAINED_GLASS_PANE));
		}
		var sides = AvailabilityTally.sides(war);
		Map<UUID, String> names = AvailabilityTally.accountNames(war);
		Need need = new Need(AvailabilityTally.need(war, BelligerentRole.ATTACKER),
				AvailabilityTally.need(war, BelligerentRole.DEFENDER));
		for (int column = 1; column <= DATE_COLUMNS; column++) {
			if (column - 1 >= dates.size()) {
				for (int row = 0; row <= HOUR_ROWS; row++) {
					inventory.setItem(row * 9 + column, inv.getFiller(Material.GRAY_STAINED_GLASS_PANE));
				}
				continue;
			}
			LocalDate date = dates.get(column - 1);
			boolean editable = AvailabilityCalendar.editable(war, date, now);
			List<HourCount> counts = AvailabilityTally.count(war, date, sides);
			Integer leading = leadingHour(war, date, counts, need);
			inventory.setItem(column, header(war, date, account, editable, counts, leading, need));
			Map<Integer, HourNames> who = AvailabilityTally.whoMarked(war, date, sides, names);
			for (int row = 1; row <= HOUR_ROWS; row++) {
				inventory.setItem(row * 9 + column, row - 1 < counts.size()
						? cell(war, date, counts.get(row - 1), who.get(counts.get(row - 1).hour()), account, editable,
								leading, need)
						: inv.getFiller(Material.GRAY_STAINED_GLASS_PANE));
			}
		}
		inventory.setItem(STATUS_SLOT, status(war, dates, account, now, sides, names));
		inventory.setItem(HELP_SLOT, help(war));
		inventory.setItem(NONE_SLOT, none(war, account, first));
		inventory.setItem(WEBSITE_SLOT, BattleVoteReminders.voteUrl(war) != null
				? item(Material.COMPASS, "§bVote on the website", List.of(CampaignUiCopy.LABEL + "Click to get the link in chat."))
				: inv.getFiller(Material.GRAY_STAINED_GLASS_PANE));
		inventory.setItem(44, inv.getFiller(Material.GRAY_STAINED_GLASS_PANE));
		inventory.setItem(BACK_SLOT, item(Material.ARROW, "§cBack", List.of(CampaignUiCopy.LABEL + "Back to the campaign.")));
	}

	/** How many of each side must be able to come at one time. */
	record Need(int attackers, int defenders) {
		boolean metBy(HourCount count) {
			return count.attackers() >= attackers && count.defenders() >= defenders;
		}
	}

	/**
	 * The start time the date would get if it were decided now, by the same rules the decision uses;
	 * null when it would get none: not enough people yet, nobody marked, or its time is already fixed.
	 */
	static Integer leadingHour(War war, LocalDate date, List<HourCount> counts, Need need) {
		if (counts.isEmpty() || counts.stream().allMatch(count -> count.total() == 0)) {
			return null;
		}
		DateState state = AvailabilityCalendar.state(war, date);
		if (state == DateState.BATTLE) {
			LockedBattleDay day = war.getAvailability().battleDay(date);
			if (day.hour() != null) {
				return null;
			}
			return day.forced() ? AvailabilityTally.pickForcedHour(counts) : AvailabilityTally.pickHour(counts);
		}
		if (state == DateState.OPEN && AvailabilityTally.meetsNeed(counts, need.attackers(), need.defenders())) {
			return AvailabilityTally.pickHour(counts);
		}
		return null;
	}

	private ItemStack header(War war, LocalDate date, UUID account, boolean editable, List<HourCount> counts,
			Integer leading, Need need) {
		DateState state = AvailabilityCalendar.state(war, date);
		String label = AvailabilityCalendar.label(date);
		List<String> lore = new ArrayList<>();
		String name;
		Material material;
		if (state == DateState.BATTLE) {
			material = Material.GOLD_INGOT;
			name = CampaignUiCopy.STATUS_HIGHLIGHT + "⚔ " + label + ": battle day";
			lore.add(CampaignUiCopy.LABEL + "Start time decided " + CampaignUiTimeFormatter.formatDateTime(
					AvailabilityCalendar.timeLockAt(date)));
			if (editable && leading != null) {
				lore.add(CampaignUiCopy.SELECT + "★ Best start time so far: " + timeAndCount(counts, leading));
			}
		} else if (state == DateState.NO_BATTLE) {
			material = Material.GRAY_DYE;
			name = CampaignUiCopy.MUTED + label + ": no battle";
			lore.add(CampaignUiCopy.LABEL + noBattleText(war.getAvailability().noBattleReason(date)));
		} else {
			material = Material.PAPER;
			name = CampaignUiCopy.VALUE + label;
			lore.add(CampaignUiCopy.LABEL + "Battle or not is decided "
					+ CampaignUiTimeFormatter.formatDateTime(AvailabilityCalendar.dayLockAt(date)));
			if (editable) {
				lore.addAll(soFar(counts, leading, need));
			}
		}
		if (editable) {
			boolean full = war.getAvailability().marksOn(account, date).containsAll(BattleWindowService.listValidHours());
			lore.add(full ? CampaignUiCopy.REMOVE + "Click: clear this day" : CampaignUiCopy.SELECT + "Click: mark every time");
		} else {
			lore.add(CampaignUiCopy.MUTED + "Decided. It can't change.");
		}
		return item(material, name, lore);
	}

	/** Where an undecided date stands: a battle if it stays like this, or what it still lacks. */
	private static List<String> soFar(List<HourCount> counts, Integer leading, Need need) {
		if (leading != null) {
			return List.of(CampaignUiCopy.SELECT + "✔ So far: enough for a battle",
					CampaignUiCopy.SELECT + "★ Best time: " + timeAndCount(counts, leading));
		}
		if (counts.stream().allMatch(count -> count.total() == 0)) {
			return List.of(CampaignUiCopy.LABEL + "So far: nobody marked this day");
		}
		return List.of(CampaignUiCopy.WARNING + "So far: not enough at one time",
				CampaignUiCopy.LABEL + "Needs " + needText(need.attackers(), need.defenders()) + ". Most so far: "
						+ timeAndCount(counts, AvailabilityTally.pickHour(counts)));
	}

	/** {@code 21:00 CET (3 attackers, 1 defender)}. */
	private static String timeAndCount(List<HourCount> counts, int hour) {
		HourCount count = counts.stream().filter(c -> c.hour() == hour).findFirst().orElse(new HourCount(hour, 0, 0));
		return BattleWindowService.formatHourLabel(hour) + " (" + plural(count.attackers(), "attacker") + ", "
				+ plural(count.defenders(), "defender") + ")";
	}

	private static String plural(int count, String noun) {
		return count + " " + noun + (count == 1 ? "" : "s");
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	private ItemStack cell(War war, LocalDate date, HourCount count, HourNames who, UUID account, boolean editable,
			Integer leading, Need need) {
		boolean marked = war.getAvailability().marksOn(account, date).contains(count.hour());
		LockedBattleDay day = war.getAvailability().battleDay(date);
		boolean battleTime = day != null && day.hour() != null && day.hour() == count.hour();
		boolean best = editable && leading != null && leading == count.hour();
		boolean enough = need.metBy(count);
		List<String> lore = new ArrayList<>();
		lore.add(CampaignUiCopy.VALUE + CampaignUiTimeFormatter.formatUtcHour(date, count.hour()));
		lore.add(CampaignUiCopy.LABEL + "Attackers " + CampaignUiCopy.VALUE + count.attackers()
				+ CampaignUiCopy.LABEL + " · Defenders " + CampaignUiCopy.VALUE + count.defenders());
		if (who != null) {
			if (!who.attackers().isEmpty()) {
				lore.add(CampaignUiCopy.LABEL + "  Attackers: " + CampaignUiCopy.VALUE + nameList(who.attackers()));
			}
			if (!who.defenders().isEmpty()) {
				lore.add(CampaignUiCopy.LABEL + "  Defenders: " + CampaignUiCopy.VALUE + nameList(who.defenders()));
			}
		}
		Material material;
		if (battleTime) {
			material = Material.ORANGE_STAINED_GLASS_PANE;
			lore.add(CampaignUiCopy.STATUS_HIGHLIGHT + "⚔ The battle starts at this time");
		} else if (!editable) {
			material = Material.GRAY_STAINED_GLASS_PANE;
		} else if (best) {
			material = Material.GREEN_STAINED_GLASS_PANE;
			lore.add(CampaignUiCopy.SELECT + "★ Best time on this day so far");
		} else if (enough) {
			material = Material.LIME_STAINED_GLASS_PANE;
			lore.add(CampaignUiCopy.SELECT + "Enough of both sides");
		} else if (count.total() > 0) {
			material = Material.YELLOW_STAINED_GLASS_PANE;
			lore.add(CampaignUiCopy.WARNING + "Not enough yet: needs " + needText(need.attackers(), need.defenders()));
		} else {
			material = Material.WHITE_STAINED_GLASS_PANE;
		}
		if (editable) {
			lore.add(marked ? CampaignUiCopy.REMOVE + "Click: I can't make it" : CampaignUiCopy.SELECT + "Click: I can fight then");
		}
		String mark = battleTime ? "⚔ " : best ? "★ " : "";
		ItemStack item = item(material, (marked ? CampaignUiCopy.SELECT + "✔ " : CampaignUiCopy.LABEL) + mark
				+ AvailabilityCalendar.label(date) + " " + BattleWindowService.formatHourLabel(count.hour()), lore);
		if (marked) {
			// The player's own times glow, whatever colour the whole group gives them.
			ItemMeta meta = item.getItemMeta();
			meta.setEnchantmentGlintOverride(true);
			item.setItemMeta(meta);
		}
		return item;
	}

	/** {@code Ann, Bob, Cid}, or the first {@value #NAMES_SHOWN} and {@code +3 more}. */
	static String nameList(List<String> names) {
		if (names.size() <= NAMES_SHOWN) {
			return String.join(", ", names);
		}
		return String.join(", ", names.subList(0, NAMES_SHOWN)) + ", +" + (names.size() - NAMES_SHOWN) + " more";
	}

	private ItemStack status(War war, List<LocalDate> dates, UUID account, Instant now,
			Function<UUID, BelligerentRole> sides, Map<UUID, String> names) {
		BattleAvailability availability = war.getAvailability();
		boolean any = dates.stream().anyMatch(date -> availability.hasMarksOn(account, date));
		String name = any ? CampaignUiCopy.SELECT + "✔ You marked when you can fight"
				: AvailabilityMarks.saidNone(war, account, dates.get(0)) ? CampaignUiCopy.WARNING + "You said none of these days work"
				: CampaignUiCopy.REMOVE + "✘ You haven't marked anything";
		List<String> lore = new ArrayList<>();
		LockedBattleDay next = availability.head();
		if (next == null) {
			lore.add(CampaignUiCopy.LABEL + "No battle day yet.");
		} else if (next.hour() == null) {
			lore.add(CampaignUiCopy.STATUS_HIGHLIGHT + "⚔ Next battle: " + AvailabilityCalendar.label(next.date())
					+ CampaignUiCopy.LABEL + ", start time decided "
					+ CampaignUiTimeFormatter.formatDateTime(AvailabilityCalendar.timeLockAt(next.date())));
		} else {
			lore.add(CampaignUiCopy.STATUS_HIGHLIGHT + "⚔ Next battle: " + AvailabilityCalendar.label(next.date()) + ", "
					+ CampaignUiTimeFormatter.formatUtcHour(next.date(), next.hour()));
		}
		Instant lock = AvailabilityCalendar.nextLockAt(war, now);
		if (lock != null) {
			lore.add(CampaignUiCopy.LABEL + "Next decision: " + CampaignUiCopy.VALUE + CampaignUiTimeFormatter.formatDateTime(lock));
		}
		BelligerentRole side = sides.apply(account);
		Set<UUID> team = side == null ? Set.of() : AvailabilityTally.sideAccounts(war, side);
		if (!team.isEmpty()) {
			List<String> missing = new ArrayList<>();
			for (UUID member : team) {
				if (!answered(war, member, dates)) {
					missing.add(names.getOrDefault(member, "Unknown"));
				}
			}
			missing.sort(String.CASE_INSENSITIVE_ORDER);
			lore.add(CampaignUiCopy.LABEL + "Your side: " + CampaignUiCopy.VALUE + (team.size() - missing.size()) + " of "
					+ team.size() + CampaignUiCopy.LABEL + " have answered");
			if (!missing.isEmpty()) {
				lore.add(CampaignUiCopy.LABEL + "Not yet: " + CampaignUiCopy.VALUE + nameList(missing));
			}
		}
		return item(Material.NETHER_STAR, name, lore);
	}

	/** Marked a shown date, or said none of them work. */
	private static boolean answered(War war, UUID account, List<LocalDate> dates) {
		BattleAvailability availability = war.getAvailability();
		return dates.stream().anyMatch(date -> availability.hasMarksOn(account, date))
				|| AvailabilityMarks.saidNone(war, account, dates.get(0));
	}

	private ItemStack help(War war) {
		int attackers = AvailabilityTally.need(war, BelligerentRole.ATTACKER);
		int defenders = AvailabilityTally.need(war, BelligerentRole.DEFENDER);
		List<String> lore = new ArrayList<>();
		lore.add(CampaignUiCopy.VALUE + "Mark every day and time you could fight.");
		lore.add(CampaignUiCopy.VALUE + "A day becomes a battle when " + needText(attackers, defenders)
				+ " can come at the same time.");
		lore.add(CampaignUiCopy.VALUE + "It's decided " + hours(Cache.warAvailabilityDayLockHours)
				+ " before. The time is decided " + hours(Cache.warAvailabilityTimeLockHours) + " before.");
		if (Cache.warAvailabilityMaxDaysWithoutBattle > 0) {
			lore.add(CampaignUiCopy.VALUE + "After " + Cache.warAvailabilityMaxDaysWithoutBattle
					+ " days without a battle, the last one is a battle anyway.");
		}
		lore.add(CampaignUiCopy.LABEL + "✔ and a glow: you can fight then.");
		lore.add(CampaignUiCopy.LABEL + "White: nobody yet. Yellow: not enough yet.");
		lore.add(CampaignUiCopy.LABEL + "Light green: enough of both sides. Green ★: that day's best time.");
		lore.add(CampaignUiCopy.LABEL + "Orange ⚔: the battle's start time.");
		lore.add(CampaignUiCopy.LABEL + "Hover a time to see who can come. Click a day at the top to mark all of it.");
		return item(Material.BOOK, CampaignUiCopy.VALUE + "How it works", lore);
	}

	private ItemStack none(War war, UUID account, LocalDate first) {
		if (AvailabilityMarks.saidNone(war, account, first)) {
			return item(Material.BARRIER, CampaignUiCopy.WARNING + "You said none of these days work",
					List.of(CampaignUiCopy.LABEL + "Click to take it back."));
		}
		return item(Material.BARRIER, CampaignUiCopy.REMOVE + "None of these days work for me",
				List.of(CampaignUiCopy.LABEL + "Clears your marks and stops the reminders."));
	}

	/** Why a decided date has no battle, as the date's header says it. */
	static String noBattleText(BattleAvailability.NoBattleReason reason) {
		if (reason == null) {
			return "Not enough people could come at the same time.";
		}
		return switch (reason) {
			case QUEUE_FULL -> "Battles were already planned.";
			case TOO_LATE -> "It was decided too late to plan a battle.";
		};
	}

	/** {@code 3 of each side}, or {@code 3 attackers and 1 defender}. */
	static String needText(int attackers, int defenders) {
		if (attackers == defenders) {
			return attackers + " of each side";
		}
		return attackers + (attackers == 1 ? " attacker" : " attackers") + " and " + defenders
				+ (defenders == 1 ? " defender" : " defenders");
	}

	/** {@code 2 days}, {@code 1 day} or {@code 36 hours}. */
	static String hours(int hours) {
		if (hours % 24 != 0) {
			return hours + " hours";
		}
		int days = hours / 24;
		return days == 1 ? "1 day" : days + " days";
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	private static ItemStack item(Material material, String name, List<String> lore) {
		ItemStack item = new ItemStack(material, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(StringFormatter.formatHex(name));
		List<String> lines = new ArrayList<>();
		for (String line : lore) {
			lines.add(StringFormatter.formatHex(line));
		}
		meta.setLore(lines);
		item.setItemMeta(meta);
		return item;
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	public void click(InventoryClickEvent e, Inventory inventory, Player player) {
		if (!(inventory.getHolder(false) instanceof AvailabilityHolder holder)
				|| !InventoryManager.isTopInventoryClick(e.getRawSlot(), inventory.getSize())) {
			return;
		}
		e.setCancelled(true);
		War war = WarManager.getById(holder.getWarId());
		if (war == null || !war.isActive()) {
			player.sendMessage("§cWar not found.");
			player.closeInventory();
			return;
		}
		int slot = e.getRawSlot();
		if (slot == BACK_SLOT) {
			inv.openCampaignView(player, war);
			return;
		}
		if (slot == WEBSITE_SLOT) {
			String url = BattleVoteReminders.voteUrl(war);
			if (url != null) {
				player.sendMessage(LegacyComponentSerializer.legacySection().deserialize("§b§l[Vote on the website] §7" + url)
						.clickEvent(ClickEvent.openUrl(url)));
			}
			return;
		}
		Faction faction = BattleScheduleLookups.voterFaction(war, player);
		UUID account = player.getUniqueId();
		Instant now = CampaignClock.now();
		String refusal;
		if (slot == NONE_SLOT) {
			if (AvailabilityMarks.saidNone(war, account, holder.getDates().get(0))) {
				AvailabilityMarks.clearNone(war, account);
				refusal = null;
			} else {
				refusal = AvailabilityMarks.setNone(war, account, faction, now);
			}
		} else {
			int row = slot / 9;
			int column = slot % 9;
			if (column < 1 || column > DATE_COLUMNS || column - 1 >= holder.getDates().size()) {
				return;
			}
			LocalDate date = holder.getDates().get(column - 1);
			List<Integer> hours = BattleWindowService.listValidHours();
			if (row == 0) {
				refusal = AvailabilityMarks.toggleDate(war, account, faction, date, now);
			} else if (row - 1 < Math.min(HOUR_ROWS, hours.size())) {
				refusal = AvailabilityMarks.toggleHour(war, account, faction, date, hours.get(row - 1), now);
			} else {
				return;
			}
		}
		if (refusal != null) {
			player.sendMessage("§c" + refusal);
			refresh(inventory, holder, war, account, now);
			return;
		}
		WarManager.persist(war);
		WarHistoryEvents.votesChanged(war);
		player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
		refresh(inventory, holder, war, account, now);
	}

	/** Redraws in place with the dates as they are now. */
	private void refresh(Inventory inventory, AvailabilityHolder holder, War war, UUID account, Instant now) {
		List<LocalDate> dates = AvailabilityCalendar.visibleDates(war, now);
		holder.setDates(dates);
		populate(inventory, war, dates, account, now);
	}
}
