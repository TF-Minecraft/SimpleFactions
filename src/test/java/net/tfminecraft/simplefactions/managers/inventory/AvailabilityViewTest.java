package net.tfminecraft.simplefactions.managers.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.managers.holder.AvailabilityHolder;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.testsupport.FactionDomainFixture;
import net.tfminecraft.simplefactions.war.campaign.availability.AvailabilityTally.HourCount;
import net.tfminecraft.simplefactions.war.campaign.availability.BattleAvailability;
import net.tfminecraft.simplefactions.war.campaign.availability.LockedBattleDay;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleScheduleLookups;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock;
import net.tfminecraft.simplefactions.war.core.War;
import net.tfminecraft.simplefactions.war.enums.BattleSchedulePhase;
import net.tfminecraft.simplefactions.war.history.WarHistoryEvents;
import net.tfminecraft.simplefactions.war.history.WarHistoryJson;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.simplefactions.messages.OwnTexts;
import net.tfminecraft.simplefactions.war.campaign.availability.AvailabilityMarks;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;

class AvailabilityViewTest {
	/** Wednesday 18 November: Friday, the first date shown, is decided at 21:00 tonight. */
	private static final Instant NOW = Instant.parse("2026-11-18T09:00:00Z");
	private static final LocalDate FRI = LocalDate.of(2026, 11, 20);

	private FactionDomainFixture fixture;
	private final List<Object> saved = new ArrayList<>();
	private MockedStatic<CampaignClock> clock;
	private MockedStatic<WarManager> wars;
	private MockedStatic<WarHistoryEvents> history;
	private InventoryManager navigation;
	private AvailabilityView view;
	private War war;
	private Player player;

	@BeforeEach
	void setUp() {
		fixture = new FactionDomainFixture();
		saved.addAll(List.of(Cache.warBattleWindowStartHour, Cache.warBattleWindowEndHour, Cache.warAvailabilityDaysShown,
				Cache.warAvailabilityDayLockHours, Cache.warAvailabilityTimeLockHours, Cache.warAvailabilityMaxDaysWithoutBattle));
		saved.add(Cache.warAvailabilityVoteUrl);
		saved.add(Cache.warAvailabilityMinPerSide);
		Cache.warBattleWindowStartHour = 21;
		Cache.warBattleWindowEndHour = 26;
		Cache.warAvailabilityDaysShown = 7;
		Cache.warAvailabilityDayLockHours = 48;
		Cache.warAvailabilityTimeLockHours = 24;
		Cache.warAvailabilityMaxDaysWithoutBattle = 3;
		Cache.warAvailabilityVoteUrl = "https://www.example.test/wars/{war_key}#vote";
		Faction attacker = fixture.saved("attacker", "Leader");
		Faction defender = fixture.saved("defender", "Defender");
		player = fixture.player("Leader");
		war = new War(7, attacker, defender);
		war.setBattleSchedulePhase(BattleSchedulePhase.VOTING);
		war.getAvailability().setEarliestBattleDay(FRI);
		clock = mockStatic(CampaignClock.class);
		clock.when(CampaignClock::now).thenReturn(NOW);
		wars = mockStatic(WarManager.class);
		wars.when(() -> WarManager.getById(7)).thenReturn(war);
		history = mockStatic(WarHistoryEvents.class);
		navigation = mock(InventoryManager.class);
		when(navigation.getFiller(any())).thenAnswer(call -> new ItemStack(call.<Material>getArgument(0)));
		view = new AvailabilityView(navigation);
	}

	@AfterEach
	void tearDown() {
		try {
			history.close();
			wars.close();
			clock.close();
		} finally {
			Cache.warBattleWindowStartHour = (Integer) saved.get(0);
			Cache.warBattleWindowEndHour = (Integer) saved.get(1);
			Cache.warAvailabilityDaysShown = (Integer) saved.get(2);
			Cache.warAvailabilityDayLockHours = (Integer) saved.get(3);
			Cache.warAvailabilityTimeLockHours = (Integer) saved.get(4);
			Cache.warAvailabilityMaxDaysWithoutBattle = (Integer) saved.get(5);
			Cache.warAvailabilityVoteUrl = (String) saved.get(6);
			Cache.warAvailabilityMinPerSide = (Integer) saved.get(7);
			fixture.close();
		}
	}

	private static boolean opens(Component text, String url) {
		return ClickEvent.openUrl(url).equals(text.clickEvent())
				|| text.children().stream().anyMatch(child -> opens(child, url));
	}

	@Test
	void theMenuSaysEveryRefusalInItsOwnWords() {
		for (String refusal : List.of(AvailabilityMarks.NOT_ELIGIBLE, AvailabilityMarks.NO_SCHEDULE,
				AvailabilityMarks.NOT_SHOWN, AvailabilityMarks.LOCKED, AvailabilityMarks.BAD_HOUR)) {
			Said.refusal(refusal, AvailabilityView.refusal(refusal));
		}
	}

	@Test
	void namesKeepTheirOwnColours() {
		war.getAttackers().getMainParticipants().get(0).getLeader().setName("§x§4§4§5§5§6§6Aldmark");
		view.open(player, war);
		assertTrue(player.getOpenInventory().getTitle().contains("§x§4§4§5§5§6§6Aldmark"));
	}

	@Test
	void clicksDoNotDependOnWhatTheTextsSay(@TempDir Path folder) {
		try (OwnTexts own = OwnTexts.renamedMenus(folder)) {
			view.open(player, war);
			assertEquals(OwnTexts.RENAMED, name(top().getItem(10)));
			click(10);
			assertEquals(1, marks(FRI).size());
			click(1);
			assertTrue(marks(FRI).size() > 1);
			click(26);
			assertTrue(marks(FRI).isEmpty());
			click(53);
			verify(navigation).openCampaignView(player, war);
		}
	}

	private Inventory top() {
		return player.getOpenInventory().getTopInventory();
	}

	private InventoryClickEvent click(int slot) {
		InventoryClickEvent event = fixture.ui.click(player, slot);
		view.click(event, top(), player);
		return event;
	}

	private static String name(ItemStack item) {
		return ChatColor.stripColor(item.getItemMeta().getDisplayName());
	}

	private static String lore(ItemStack item) {
		return String.join("\n", item.getItemMeta().getLore().stream().map(ChatColor::stripColor).toList());
	}

	private Set<Integer> marks(LocalDate date) {
		return war.getAvailability().marksOn(player.getUniqueId(), date);
	}

	@Test
	void theGridShowsDatesAcrossAndStartTimesDown() {
		view.open(player, war);
		Inventory grid = top();

		assertInstanceOf(AvailabilityHolder.class, grid.getHolder(false));
		assertEquals(List.of(FRI, FRI.plusDays(1), FRI.plusDays(2), FRI.plusDays(3), FRI.plusDays(4), FRI.plusDays(5),
				FRI.plusDays(6)), ((AvailabilityHolder) grid.getHolder(false)).getDates());
		assertEquals("Start times", name(grid.getItem(0)));
		assertEquals("21:00 CET", name(grid.getItem(9)), "The schedule's clock, the same on every date");
		assertEquals("01:00 CET", name(grid.getItem(45)));
		assertEquals("Fri 20/11", name(grid.getItem(1)));
		assertEquals(Material.PAPER, grid.getItem(1).getType());
		assertEquals("Battle or not is decided 18/11/2026 21:00 CET / 15:00 EST\nSo far: nobody marked this day\n"
				+ "Click: mark every time", lore(grid.getItem(1)));
		assertEquals(Material.WHITE_STAINED_GLASS_PANE, grid.getItem(10).getType());
		assertEquals("Fri 20/11 21:00 CET", name(grid.getItem(10)));
		assertEquals("21:00 CET / 15:00 EST\nAttackers 0 · Defenders 0\nClick: I can fight then", lore(grid.getItem(10)));
		assertEquals("Thu 26/11", name(grid.getItem(7)));
		assertEquals("✘ You haven't marked anything", name(grid.getItem(8)));
		assertEquals("No battle day yet.\nNext decision: 18/11/2026 21:00 CET / 15:00 EST", lore(grid.getItem(8)));
		assertEquals("How it works", name(grid.getItem(17)));
		assertEquals("Mark every day and time you could fight.\n"
				+ "A day becomes a battle when 1 of each side can come at the same time.\n"
				+ "It's decided 2 days before. The time is decided 1 day before.\n"
				+ "After 3 days without a battle, the last one is a battle anyway.\n"
				+ "✔ and a glow: you can fight then.\n"
				+ "White: nobody yet. Yellow: not enough yet.\n"
				+ "Light green: enough of both sides. Green ★: that day's best time.\n"
				+ "Orange ⚔: the battle's start time.\n"
				+ "Hover a time to see who can come. Click a day at the top to mark all of it.", lore(grid.getItem(17)));
		assertEquals("None of these days work for me", name(grid.getItem(26)));
		assertEquals(Material.COMPASS, grid.getItem(35).getType());
		assertEquals(Material.ARROW, grid.getItem(53).getType());
	}

	@Test
	void clickingACellOrADayMarksItAndRedrawsTheGrid() {
		view.open(player, war);

		InventoryClickEvent first = click(10);
		assertTrue(first.isCancelled());
		assertEquals(Set.of(21), marks(FRI));
		assertEquals(Material.YELLOW_STAINED_GLASS_PANE, top().getItem(10).getType(), "Marked, but no defender yet");
		assertTrue(top().getItem(10).getItemMeta().getEnchantmentGlintOverride(), "The player's own time glows");
		assertEquals("✔ Fri 20/11 21:00 CET", name(top().getItem(10)));
		assertEquals("✔ You marked when you can fight", name(top().getItem(8)));
		wars.verify(() -> WarManager.persist(war));
		history.verify(() -> WarHistoryEvents.votesChanged(war));
		verify(player).playSound(player, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);

		click(46);
		assertEquals(Set.of(21, 25), marks(FRI), "The bottom row is 01:00");
		click(1);
		assertEquals(Set.of(21, 22, 23, 24, 25), marks(FRI), "The header marks every time");
		assertTrue(lore(top().getItem(1)).contains("Click: clear this day"));
		click(1);
		assertTrue(marks(FRI).isEmpty(), "And clears a fully marked day");
		click(12);
		assertEquals(Set.of(21), marks(FRI.plusDays(2)));
	}

	@Test
	void noneOfTheseDaysIsAnAnswerThatCanBeTakenBack() {
		view.open(player, war);
		click(10);

		click(26);
		assertTrue(marks(FRI).isEmpty());
		assertEquals("You said none of these days work", name(top().getItem(26)));
		assertEquals("You said none of these days work", name(top().getItem(8)));

		click(26);
		assertNull(war.getAvailability().noneUntil(player.getUniqueId()));
		assertEquals("None of these days work for me", name(top().getItem(26)));
	}

	@Test
	void theWebsiteAndBackButtonsAndEmptySlotsDoWhatTheySay() {
		view.open(player, war);
		click(35);
		String url = "https://www.example.test/wars/" + WarHistoryJson.warKey(war) + "#vote";
		Said.told(player, "[Vote on the website] " + url);
		assertTrue(opens(Said.messages(player).get(0).component(), url));

		click(53);
		verify(navigation).openCampaignView(player, war);

		view.open(player, war);
		for (int slot : List.of(0, 9, 44, 17)) {
			click(slot);
		}
		assertTrue(war.getAvailability().marks().isEmpty());
		wars.verify(() -> WarManager.persist(any()), never());

		Cache.warAvailabilityVoteUrl = "";
		view.open(player, war);
		assertEquals(Material.GRAY_STAINED_GLASS_PANE, top().getItem(35).getType());
		click(35);
		Said.total(1, player);
	}

	@Test
	void battleDaysAndDecidedDatesShowWhatCanStillChange() {
		war.getAvailability().putBattleDay(LockedBattleDay.open(FRI, false));
		war.getAvailability().putBattleDay(LockedBattleDay.open(FRI.plusDays(3), true).withHour(22, false));
		war.getAvailability().setLastDayLockProcessed(FRI.plusDays(1));
		war.getAvailability().setMarks(player.getUniqueId(), FRI.plusDays(1), Set.of(22));
		war.setBattleDay(FRI);
		view.open(player, war);
		Inventory grid = top();

		assertEquals(Material.GOLD_INGOT, grid.getItem(1).getType());
		assertEquals("⚔ Fri 20/11: battle day", name(grid.getItem(1)));
		assertTrue(lore(grid.getItem(1)).startsWith("Start time decided 19/11/2026 21:00 CET"));
		assertEquals(Material.GRAY_DYE, grid.getItem(2).getType());
		assertEquals("Sat 21/11: no battle", name(grid.getItem(2)));
		assertEquals("Not enough people could come at the same time.\nDecided. It can't change.", lore(grid.getItem(2)));
		assertEquals(Material.GRAY_STAINED_GLASS_PANE, grid.getItem(20).getType(), "Marked, but decided");
		assertTrue(grid.getItem(20).getItemMeta().getEnchantmentGlintOverride());
		assertEquals(Material.ORANGE_STAINED_GLASS_PANE, grid.getItem(22).getType(), "Monday's start time");
		assertEquals("⚔ Mon 23/11 22:00 CET", name(grid.getItem(22)));
		assertTrue(lore(grid.getItem(22)).contains("⚔ The battle starts at this time"));
		assertEquals(Material.GRAY_STAINED_GLASS_PANE, grid.getItem(11).getType());
		assertEquals("Next battle: Fri 20/11, start time decided 19/11/2026 21:00 CET / 15:00 EST",
				lore(grid.getItem(8)).lines().findFirst().orElseThrow().replace("⚔ ", ""));

		click(11);
		Said.refused(player, "That day is decided and can no longer change.");
		wars.verify(() -> WarManager.persist(any()), never());

		war.getAvailability().removeBattleDay(FRI);
		view.open(player, war);
		assertTrue(lore(top().getItem(8)).startsWith("⚔ Next battle: Mon 23/11, 22:00 CET / 16:00 EST"));
	}

	@Test
	void onlyThoseWhoFightCanOpenAndAnEndedWarClosesTheGrid() {
		Player outsider = fixture.player("Outsider");
		view.open(outsider, war);
		Said.refused(outsider, "Only members of the warring factions and their hired mercenaries mark when they can fight.");
		view.open(player, null);
		war.setBattleSchedulePhase(BattleSchedulePhase.IDLE);
		view.open(player, war);
		Said.times(2, player, "This war has no battles to plan.");

		war.setBattleSchedulePhase(BattleSchedulePhase.VOTING);
		view.open(player, war);
		InventoryClickEvent below = fixture.ui.click(player, 60);
		view.click(below, top(), player);
		assertFalse(below.isCancelled(), "The player's own inventory is theirs");
		view.click(fixture.ui.click(player, 0), fixture.ui.inventory(null, 9, "Other"), player);

		wars.when(() -> WarManager.getById(7)).thenReturn(null);
		click(10);
		Said.refused(player, "War not found.");
		verify(player).closeInventory();
		assertTrue(war.getAvailability().marks().isEmpty());
	}

	@Test
	void aShortWindowAndFewerDatesLeaveTheRestOfTheGridEmpty() {
		Cache.warBattleWindowEndHour = 24;
		Cache.warAvailabilityDaysShown = 3;
		Cache.warAvailabilityMaxDaysWithoutBattle = 0;
		Cache.warAvailabilityDayLockHours = 36;
		view.open(player, war);
		Inventory grid = top();

		assertEquals(Material.GRAY_STAINED_GLASS_PANE, grid.getItem(36).getType(), "Only three start times");
		assertEquals(Material.GRAY_STAINED_GLASS_PANE, grid.getItem(37).getType());
		assertEquals(Material.GRAY_STAINED_GLASS_PANE, grid.getItem(4).getType(), "Only three dates");
		assertFalse(lore(grid.getItem(17)).contains("without a battle"));
		assertTrue(lore(grid.getItem(17)).contains("It's decided 36 hours before."));
		click(37);
		click(4);
		assertTrue(war.getAvailability().marks().isEmpty());
	}

	@Test
	void aDateWithoutABattleSaysWhy() {
		war.getAvailability().setLastDayLockProcessed(FRI.plusDays(1));
		war.getAvailability().setNoBattleReason(FRI.plusDays(1), BattleAvailability.NoBattleReason.QUEUE_FULL);
		war.getAvailability().setNoBattleReason(FRI, BattleAvailability.NoBattleReason.TOO_LATE);
		view.open(player, war);

		assertEquals("Fri 20/11: no battle", name(top().getItem(1)));
		assertTrue(lore(top().getItem(1)).startsWith("It was decided too late to plan a battle."));
		assertTrue(lore(top().getItem(2)).startsWith("Battles were already planned."));
		assertEquals("menu.availability.no-battle-people", AvailabilityView.noBattleKey(null));
	}

	@Test
	void theGridShowsEveryonesTimesLikeAPoll() {
		Faction attacker = war.getAttackers().getMainParticipants().get(0).getLeader();
		Faction defender = war.getDefenders().getMainParticipants().get(0).getLeader();
		attacker.addMember("Ann");
		attacker.addMember("Bob");
		defender.addMember("Dan");
		try (MockedStatic<BattleScheduleLookups> lookups = mockStatic(BattleScheduleLookups.class, CALLS_REAL_METHODS)) {
			// Each test player's account is the UUID of its name, as the GUI fixture hands it out.
			lookups.when(BattleScheduleLookups::memberNameToUuid).thenReturn(
					(Function<String, UUID>) key -> UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)));
			Cache.warAvailabilityMinPerSide = 2;
			mark("Leader", FRI, 21, 22, 24);
			mark("Ann", FRI, 21, 24);
			mark("Defender", FRI, 21, 24);
			mark("Dan", FRI, 21, 24);
			mark("Dan", FRI.plusDays(1), 23);
			view.open(player, war);
			Inventory grid = top();

			assertEquals(Material.GREEN_STAINED_GLASS_PANE, grid.getItem(10).getType(), "Two of each side: the best time");
			assertEquals("✔ ★ Fri 20/11 21:00 CET", name(grid.getItem(10)));
			assertTrue(grid.getItem(10).getItemMeta().getEnchantmentGlintOverride());
			assertEquals("21:00 CET / 15:00 EST\nAttackers 2 · Defenders 2\n  Attackers: Ann, Leader\n"
					+ "  Defenders: Dan, Defender\n★ Best time on this day so far\nClick: I can't make it", lore(grid.getItem(10)));
			assertEquals(Material.YELLOW_STAINED_GLASS_PANE, grid.getItem(19).getType());
			assertTrue(lore(grid.getItem(19)).contains("Not enough yet: needs 2 of each side"));
			assertEquals(Material.WHITE_STAINED_GLASS_PANE, grid.getItem(28).getType());
			assertFalse(grid.getItem(28).getItemMeta().hasEnchantmentGlintOverride(), "Not the player's time");
			assertEquals(Material.LIME_STAINED_GLASS_PANE, grid.getItem(37).getType(), "As many, but later: not the best");
			assertTrue(lore(grid.getItem(37)).contains("Enough of both sides"));

			assertEquals("Battle or not is decided 18/11/2026 21:00 CET / 15:00 EST\n✔ So far: enough for a battle\n"
					+ "★ Best time: 21:00 CET (2 attackers, 2 defenders)\nClick: mark every time", lore(grid.getItem(1)));
			assertTrue(lore(grid.getItem(2)).contains("So far: not enough at one time\n"
					+ "Needs 2 of each side. Most so far: 23:00 CET (0 attackers, 1 defender)"));

			assertTrue(lore(grid.getItem(8)).endsWith("Your side: 2 of 3 have answered\nNot yet: Bob"), lore(grid.getItem(8)));

			// Once Friday is a battle day, its header gives the start time it would get now.
			war.getAvailability().putBattleDay(LockedBattleDay.open(FRI, false));
			view.open(player, war);
			assertTrue(lore(top().getItem(1)).contains("★ Best start time so far: 21:00 CET (2 attackers, 2 defenders)"));
		}
	}

	@Test
	void aBattleDayLeadsWithTheTimeItsDecisionWouldPick() {
		var counts = List.of(new HourCount(21, 3, 0), new HourCount(22, 1, 1));
		var need = new AvailabilityView.Need(1, 1);
		war.getAvailability().putBattleDay(LockedBattleDay.open(FRI, true));
		assertEquals(21, AvailabilityView.leadingHour(war, FRI, counts, need), "Forced: the most marks, either side");
		war.getAvailability().putBattleDay(LockedBattleDay.open(FRI, false));
		assertEquals(22, AvailabilityView.leadingHour(war, FRI, counts, need), "Otherwise the most of both sides at once");
		war.getAvailability().putBattleDay(LockedBattleDay.open(FRI, false).withHour(21, false));
		assertNull(AvailabilityView.leadingHour(war, FRI, counts, need), "Its time is fixed");
	}

	private void mark(String name, LocalDate date, Integer... hours) {
		war.getAvailability().setMarks(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), date, Set.of(hours));
	}

	@Test
	void longNameListsAreCut() {
		assertEquals("A, B", AvailabilityView.nameList(List.of("A", "B")));
		assertEquals("A, B, C, D, E, +2 more", AvailabilityView.nameList(List.of("A", "B", "C", "D", "E", "F", "G")));
	}

	@Test
	void theNeedReadsPlainly() {
		assertEquals("3 of each side", AvailabilityView.needText(3, 3));
		assertEquals("3 attackers and 1 defender", AvailabilityView.needText(3, 1));
		assertEquals("1 attacker and 2 defenders", AvailabilityView.needText(1, 2));
	}

	@Test
	void hoursReadAsDaysWhenTheyAreWholeDays() {
		assertEquals("1 day", AvailabilityView.hours(24));
		assertEquals("2 days", AvailabilityView.hours(48));
		assertEquals("30 hours", AvailabilityView.hours(30));
	}
}
