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
import net.tfminecraft.simplefactions.war.campaign.ui.CampaignUiTimeFormatter;
import net.tfminecraft.simplefactions.war.campaign.vote.BattleVoteReminders;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.history.WarHistoryEvents;
import net.tfminecraft.simplefactions.messages.MenuText;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidMessages;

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
			refusal(AvailabilityMarks.NO_SCHEDULE).send(player);
			return false;
		}
		if (BattleScheduleLookups.voterFaction(war, player) == null) {
			refusal(AvailabilityMarks.NOT_ELIGIBLE).send(player);
			return false;
		}
		Instant now = CampaignClock.now();
		List<LocalDate> dates = AvailabilityCalendar.visibleDates(war, now);
		Inventory inventory = SimpleFactions.plugin.getServer().createInventory(
				new AvailabilityHolder(war.getId(), dates), 54,
				MenuText.title("menu.availability.title", "war", Texts.name(war.getName())));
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
		inventory.setItem(0, item(Material.CLOCK, MenuText.name("menu.availability.start-times"),
				MenuText.lines("menu.availability.start-times-lore")));
		for (int row = 1; row <= HOUR_ROWS; row++) {
			inventory.setItem(row * 9, row - 1 < hours.size()
					// The schedule's own clock is the same on every date; each cell gives its date's other time zones.
					? item(Material.CLOCK, MenuText.name("menu.availability.start-time",
							"time", BattleWindowService.formatHourLabel(hours.get(row - 1))), List.of())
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
				? item(Material.COMPASS, MenuText.name("menu.availability.website"),
						MenuText.lines("menu.availability.website-lore"))
				: inv.getFiller(Material.GRAY_STAINED_GLASS_PANE));
		inventory.setItem(44, inv.getFiller(Material.GRAY_STAINED_GLASS_PANE));
		inventory.setItem(BACK_SLOT, item(Material.ARROW, MenuText.button("back"),
				MenuText.lines("menu.availability.back-lore")));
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
			name = MenuText.name("menu.availability.day-battle", "date", label);
			MenuText.add(lore, "menu.availability.day-time-decided",
					"time", CampaignUiTimeFormatter.formatDateTime(AvailabilityCalendar.timeLockAt(date)));
			if (editable && leading != null) {
				MenuText.add(lore, "menu.availability.day-best-start", "time", timeAndCount(counts, leading));
			}
		} else if (state == DateState.NO_BATTLE) {
			material = Material.GRAY_DYE;
			name = MenuText.name("menu.availability.day-no-battle", "date", label);
			MenuText.add(lore, noBattleKey(war.getAvailability().noBattleReason(date)));
		} else {
			material = Material.PAPER;
			name = MenuText.name("menu.availability.day", "date", label);
			MenuText.add(lore, "menu.availability.day-decided",
					"time", CampaignUiTimeFormatter.formatDateTime(AvailabilityCalendar.dayLockAt(date)));
			if (editable) {
				addSoFar(lore, counts, leading, need);
			}
		}
		if (editable) {
			boolean full = war.getAvailability().marksOn(account, date).containsAll(BattleWindowService.listValidHours());
			MenuText.add(lore, full ? "menu.availability.day-clear" : "menu.availability.day-mark");
		} else {
			MenuText.add(lore, "menu.availability.day-final");
		}
		return item(material, name, lore);
	}

	/** Where an undecided date stands: a battle if it stays like this, or what it still lacks. */
	private static void addSoFar(List<String> lore, List<HourCount> counts, Integer leading, Need need) {
		if (leading != null) {
			MenuText.add(lore, "menu.availability.day-enough");
			MenuText.add(lore, "menu.availability.day-best", "time", timeAndCount(counts, leading));
		} else if (counts.stream().allMatch(count -> count.total() == 0)) {
			MenuText.add(lore, "menu.availability.day-nobody");
		} else {
			MenuText.add(lore, "menu.availability.day-few");
			MenuText.add(lore, "menu.availability.day-needs", "need", needText(need.attackers(), need.defenders()),
					"time", timeAndCount(counts, AvailabilityTally.pickHour(counts)));
		}
	}

	/** {@code 21:00 CET (3 attackers, 1 defender)}. */
	private static String timeAndCount(List<HourCount> counts, int hour) {
		HourCount count = counts.stream().filter(c -> c.hour() == hour).findFirst().orElse(new HourCount(hour, 0, 0));
		return MenuText.word("menu.availability.time-count", "time", BattleWindowService.formatHourLabel(hour),
				"attackers", attackers(count.attackers()), "defenders", defenders(count.defenders()));
	}

	private static String attackers(int count) {
		return MenuText.word(count == 1 ? "menu.availability.attackers-one" : "menu.availability.attackers", "count", count);
	}

	private static String defenders(int count) {
		return MenuText.word(count == 1 ? "menu.availability.defenders-one" : "menu.availability.defenders", "count", count);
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
		MenuText.add(lore, "menu.availability.time-zones", "time", CampaignUiTimeFormatter.formatUtcHour(date, count.hour()));
		MenuText.add(lore, "menu.availability.time-counts",
				"attackers", count.attackers(), "defenders", count.defenders());
		if (who != null) {
			if (!who.attackers().isEmpty()) {
				MenuText.add(lore, "menu.availability.time-attackers", "names", Texts.name(nameList(who.attackers())));
			}
			if (!who.defenders().isEmpty()) {
				MenuText.add(lore, "menu.availability.time-defenders", "names", Texts.name(nameList(who.defenders())));
			}
		}
		Material material;
		if (battleTime) {
			material = Material.ORANGE_STAINED_GLASS_PANE;
			MenuText.add(lore, "menu.availability.time-battle");
		} else if (!editable) {
			material = Material.GRAY_STAINED_GLASS_PANE;
		} else if (best) {
			material = Material.GREEN_STAINED_GLASS_PANE;
			MenuText.add(lore, "menu.availability.time-best");
		} else if (enough) {
			material = Material.LIME_STAINED_GLASS_PANE;
			MenuText.add(lore, "menu.availability.time-enough");
		} else if (count.total() > 0) {
			material = Material.YELLOW_STAINED_GLASS_PANE;
			MenuText.add(lore, "menu.availability.time-few",
					"need", needText(need.attackers(), need.defenders()));
		} else {
			material = Material.WHITE_STAINED_GLASS_PANE;
		}
		if (editable) {
			MenuText.add(lore, marked ? "menu.availability.time-clear" : "menu.availability.time-mark");
		}
		String mark = battleTime ? MenuText.word("menu.availability.mark-battle")
				: best ? MenuText.word("menu.availability.mark-best") : "";
		ItemStack item = item(material, MenuText.name(marked ? "menu.availability.time-marked" : "menu.availability.time",
				"mark", mark, "date", AvailabilityCalendar.label(date),
				"time", BattleWindowService.formatHourLabel(count.hour())), lore);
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
		return MenuText.word("menu.availability.names-more", "names", String.join(", ", names.subList(0, NAMES_SHOWN)),
				"count", names.size() - NAMES_SHOWN);
	}

	private ItemStack status(War war, List<LocalDate> dates, UUID account, Instant now,
			Function<UUID, BelligerentRole> sides, Map<UUID, String> names) {
		BattleAvailability availability = war.getAvailability();
		boolean any = dates.stream().anyMatch(date -> availability.hasMarksOn(account, date));
		String name = MenuText.name(any ? "menu.availability.you-marked"
				: AvailabilityMarks.saidNone(war, account, dates.get(0))
						? "menu.availability.you-none" : "menu.availability.you-unmarked");
		List<String> lore = new ArrayList<>();
		LockedBattleDay next = availability.head();
		if (next == null) {
			MenuText.add(lore, "menu.availability.no-battle-day");
		} else if (next.hour() == null) {
			MenuText.add(lore, "menu.availability.next-battle-undecided", "date", AvailabilityCalendar.label(next.date()),
					"time", CampaignUiTimeFormatter.formatDateTime(AvailabilityCalendar.timeLockAt(next.date())));
		} else {
			MenuText.add(lore, "menu.availability.next-battle", "date", AvailabilityCalendar.label(next.date()),
					"time", CampaignUiTimeFormatter.formatUtcHour(next.date(), next.hour()));
		}
		Instant lock = AvailabilityCalendar.nextLockAt(war, now);
		if (lock != null) {
			MenuText.add(lore, "menu.availability.next-decision", "time", CampaignUiTimeFormatter.formatDateTime(lock));
		}
		Set<UUID> team = AvailabilityTally.sideAccounts(war, sides.apply(account));
		if (!team.isEmpty()) {
			List<String> missing = new ArrayList<>();
			for (UUID member : team) {
				if (!answered(war, member, dates)) {
					missing.add(names.getOrDefault(member, MenuText.word("menu.unknown")));
				}
			}
			missing.sort(String.CASE_INSENSITIVE_ORDER);
			MenuText.add(lore, "menu.availability.your-side",
					"answered", team.size() - missing.size(), "count", team.size());
			if (!missing.isEmpty()) {
				MenuText.add(lore, "menu.availability.your-side-missing", "names", Texts.name(nameList(missing)));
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
		List<String> lore = MenuText.lines("menu.availability.help-lore", "need", needText(attackers, defenders),
				"day", hours(Cache.warAvailabilityDayLockHours), "time", hours(Cache.warAvailabilityTimeLockHours));
		if (Cache.warAvailabilityMaxDaysWithoutBattle > 0) {
			MenuText.add(lore, "menu.availability.help-forced", "days", Cache.warAvailabilityMaxDaysWithoutBattle);
		}
		MenuText.add(lore, "menu.availability.help-colours");
		return item(Material.BOOK, MenuText.name("menu.availability.help"), lore);
	}

	private ItemStack none(War war, UUID account, LocalDate first) {
		if (AvailabilityMarks.saidNone(war, account, first)) {
			return item(Material.BARRIER, MenuText.name("menu.availability.none-taken"),
					MenuText.lines("menu.availability.none-taken-lore"));
		}
		return item(Material.BARRIER, MenuText.name("menu.availability.none"), MenuText.lines("menu.availability.none-lore"));
	}

	/** Why a decided date has no battle, as the date's header says it. */
	static String noBattleKey(BattleAvailability.NoBattleReason reason) {
		if (reason == null) {
			return "menu.availability.no-battle-people";
		}
		return switch (reason) {
			case QUEUE_FULL -> "menu.availability.no-battle-planned";
			case TOO_LATE -> "menu.availability.no-battle-late";
		};
	}

	/** {@code 3 of each side}, or {@code 3 attackers and 1 defender}. */
	static String needText(int attackers, int defenders) {
		if (attackers == defenders) {
			return MenuText.word("menu.availability.need-each", "count", attackers);
		}
		return MenuText.word("menu.availability.need-sides",
				"attackers", attackers(attackers), "defenders", defenders(defenders));
	}

	/** {@code 2 days}, {@code 1 day} or {@code 36 hours}. */
	static String hours(int hours) {
		if (hours % 24 != 0) {
			return MenuText.word("menu.availability.hours", "count", hours);
		}
		int days = hours / 24;
		return MenuText.word(days == 1 ? "menu.availability.days-one" : "menu.availability.days", "count", days);
	}

	// Keep the existing legacy text representation, formatting, and exact-string comparisons.
	@SuppressWarnings("deprecation")
	private static ItemStack item(Material material, String name, List<String> lore) {
		ItemStack item = new ItemStack(material, 1);
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(name);
		meta.setLore(lore);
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
			CampaignRaidMessages.WAR_INACTIVE.send(player);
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
				Texts.send(player, "war.vote.website", "url", url);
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
			refusal(refusal).send(player);
			refresh(inventory, holder, war, account, now);
			return;
		}
		WarManager.persist(war);
		WarHistoryEvents.votesChanged(war);
		player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
		refresh(inventory, holder, war, account, now);
	}

	/** A refusal in the game's own words: the website shows the text of the constant itself. */
	static Reply refusal(String refusal) {
		return Reply.of(switch (refusal) {
			case AvailabilityMarks.NOT_ELIGIBLE -> "war.vote.not-eligible";
			case AvailabilityMarks.NO_SCHEDULE -> "war.vote.no-schedule";
			case AvailabilityMarks.NOT_SHOWN -> "war.vote.not-shown";
			case AvailabilityMarks.LOCKED -> "war.vote.day-locked";
			default -> "war.vote.bad-hour";
		});
	}

	/** Redraws in place with the dates as they are now. */
	private void refresh(Inventory inventory, AvailabilityHolder holder, War war, UUID account, Instant now) {
		List<LocalDate> dates = AvailabilityCalendar.visibleDates(war, now);
		holder.setDates(dates);
		populate(inventory, war, dates, account, now);
	}
}
