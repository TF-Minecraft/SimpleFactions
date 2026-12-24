package net.tfminecraft.simplefactions.diplomacy.coalition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.extension.ExtendWith;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.testsupport.Said;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.tfminecraft.simplefactions.api.GatewayClient;
import net.tfminecraft.simplefactions.managers.CoalitionCommandManager;
import net.tfminecraft.simplefactions.managers.CoalitionTabCompletion;
import net.tfminecraft.simplefactions.managers.inventory.CoalitionView;
import net.tfminecraft.simplefactions.war.declare.WarDeclareCodeService;

@ExtendWith(Said.class)
class CoalitionCommandTest extends CoalitionTestBase {
	private final CoalitionCommandManager commands = new CoalitionCommandManager();
	private final Command command = mock(Command.class);
	private CoalitionView view;
	private final List<String> gatewayCalls = new ArrayList<>();
	private GatewayClient.Result reply = GatewayClient.Result.success("{\"kind\":\"coalition_offensive\"}");

	@BeforeEach
	void wire() {
		when(command.getName()).thenReturn("coalition");
		view = mock(CoalitionView.class);
		fixture.inventory.coalitionView = view;
		WarDeclareCodeService.setGateway((path, body) -> {
			gatewayCalls.add(body);
			return reply;
		});
	}

	@AfterEach
	void unwire() {
		WarDeclareCodeService.resetGateway();
	}

	private void run(CommandSender sender, String... args) {
		assertTrue(commands.onCommand(sender, command, "coalition", args));
	}

	private Player admin() {
		Player staff = fixture.player("Staff");
		when(staff.hasPermission("simplefactions.admin")).thenReturn(true);
		return staff;
	}

	@Test
	void leadersFormInviteAndRunACoalitionFromChat() {
		run(tom, "create");
		Said.told(tom, "Usage: /coalition create <target faction> <name>");
		Player nobody = fixture.player("Nobody");
		run(nobody, "create", "holy", "League");
		Said.refused(nobody, "Only a faction leader can do that.");
		run(tom, "create", "holy", "Grand", "League");
		Coalition league = CoalitionService.of(thalendor);
		assertEquals("Grand League", league.getName());

		run(tom, "invite");
		Said.told(tom, "Usage: /coalition invite <faction>");
		run(tom, "invite", "bog");
		run(bea, "join");
		Said.told(bea, "Usage: /coalition join <coalition>");
		run(nobody, "join", "Grand League");
		run(bea, "join", "Grand", "League");
		assertTrue(league.isMember("bog"));
		run(tom, "invite", "fig");
		run(finn, "join", "grand league");

		run(tom, "leader", "fig");
		assertTrue(league.isLeader("fig"));
		run(finn, "kick", "thalendor");
		assertFalse(league.isMember("thalendor"));
		run(finn, "target", "holy");
		Said.refused(finn, "You can only choose a new target after losing the old one.");
		run(nobody, "leave");

		ItemStack banner = new ItemStack(Material.BLUE_BANNER);
		var hands = finn.getInventory();
		org.mockito.Mockito.doReturn(banner).when(hands).getItemInMainHand();
		run(finn, "setbanner");
		assertEquals(List.of("BLUE.BASE"), league.getBannerPatterns());
		run(finn, "resetbanner");
		assertNull(league.getBannerPatterns());
		run(finn, "setcolour");
		Said.told(finn, "Usage: /coalition setcolour <R,G,B|reset>");
		run(finn, "setcolor", "40,50,60");
		assertEquals("40,50,60", league.getRgb());

		run(bea, "leave");
		run(finn, "disband");
		assertNull(CoalitionRegistry.get(league.getId()));
	}

	@Test
	void menusListsAndHelpOpenForAnyone() {
		run(tom);
		Said.told(tom, "Your faction is not in a coalition. See /coalition list.");
		league();
		run(tom, "menu");
		verify(view).menu(tom, CoalitionService.of(thalendor));
		run(hana, "list");
		verify(view).list(hana, 0);
		run(hana, "help");
		Said.told(hana, "■ /coalition list - every coalition");
		CommandSender console = mock(CommandSender.class);
		run(console, "list");
		Said.refused(console, "This command can only be used by players.");
	}

	@Test
	void theOffensiveCodeIsTakenFromChatAndSpentOffThread() {
		Player nobody = fixture.player("Nobody");
		run(nobody, "offensive");
		Said.refused(nobody, "Only a faction leader can do that.");
		run(bea, "offensive");
		Said.told(bea, CoalitionService.NOT_LEADER);
		Coalition league = league();
		CoalitionCodePrompt prompt = new CoalitionCodePrompt();

		run(tom, "offensive");
		Said.told(tom, "Enter the offensive coalition code staff gave you in chat:");
		AsyncPlayerChatEvent unrelated = new AsyncPlayerChatEvent(true, hana, "hello", Set.of());
		prompt.onPlayerChat(unrelated);
		assertFalse(unrelated.isCancelled());
		AsyncPlayerChatEvent typed = new AsyncPlayerChatEvent(true, tom, "  CODE-1 ", Set.of());
		prompt.onPlayerChat(typed);
		assertTrue(typed.isCancelled());
		fixture.ui.asyncTasks.removeFirst().run();
		assertTrue(gatewayCalls.getFirst().contains("\"kind\":\"coalition_offensive\""));
		assertTrue(gatewayCalls.getFirst().contains("\"attacker_faction_id\":\"thalendor\""));
		fixture.ui.runTasks();
		assertTrue(league.isOffensive());

		run(tom, "offensive");
		Said.refused(tom, "The coalition is already offensive.");
		league.setOffensive(false);
		league.setTargetLostAt(CoalitionRegistry.now());
		run(tom, "offensive");
		Said.refused(tom, "Choose a new target before asking for an offensive code.");
		league.setTargetLostAt(null);

		run(tom, "offensive");
		prompt.onPlayerChat(new AsyncPlayerChatEvent(true, tom, "cancel", Set.of()));
		Said.told(tom, "Cancelled. The coalition stays defensive.");

		run(tom, "offensive");
		prompt.onPlayerQuit(new PlayerQuitEvent(tom, "bye"));
		AsyncPlayerChatEvent afterQuit = new AsyncPlayerChatEvent(true, tom, "CODE", Set.of());
		prompt.onPlayerChat(afterQuit);
		assertFalse(afterQuit.isCancelled());

		run(tom, "offensive");
		var deadline = fixture.ui.tasks.getLast();
		deadline.run();
		Said.refused(tom, "Code entry timed out.");
	}

	@Test
	void aCodeOfTheWrongKindIsCheckedBeforeItIsSpent() {
		Coalition league = league();
		reply = GatewayClient.Result.success("{\"kind\":\"war_declare\"}");
		CoalitionCodePrompt prompt = new CoalitionCodePrompt();
		run(tom, "offensive");
		prompt.onPlayerChat(new AsyncPlayerChatEvent(true, tom, "WAR-CODE", Set.of()));
		fixture.ui.asyncTasks.removeFirst().run();
		fixture.ui.runTasks();
		assertEquals(1, gatewayCalls.size());
		Said.refused(tom, "That code is a war declaration code, not a coalition code.");
		assertFalse(league.isOffensive());
	}

	@Test
	void aRejectedOrStaleCodeChangesNothing() {
		Coalition league = league();
		CoalitionCodePrompt.Pending state = new CoalitionCodePrompt.Pending(league.getId(), "thalendor", "holy");
		CoalitionCodePrompt.apply(tom, state, WarDeclareCodeService.Result.fail(Reply.finished("§cThat code has already been used")));
		Said.told(tom, "That code has already been used");
		assertFalse(league.isOffensive());

		CoalitionCodePrompt.Pending stale = new CoalitionCodePrompt.Pending(league.getId(), "bog", "holy");
		CoalitionCodePrompt.apply(tom, stale, WarDeclareCodeService.Result.success());
		Said.refused(tom, "The code was used, but the coalition changed meanwhile. Ask staff for help.");
		CoalitionCodePrompt.apply(tom, new CoalitionCodePrompt.Pending("gone", "thalendor", "holy"),
				WarDeclareCodeService.Result.success());
		CoalitionCodePrompt.apply(tom, new CoalitionCodePrompt.Pending(league.getId(), "thalendor", "other"),
				WarDeclareCodeService.Result.success());
		assertFalse(league.isOffensive());

		when(tom.isOnline()).thenReturn(false);
		CoalitionCodePrompt.apply(tom, state, WarDeclareCodeService.Result.fail(Reply.finished("§cNope")));
		CoalitionCodePrompt.apply(tom, stale, WarDeclareCodeService.Result.success());
		Said.times(0, tom, "Nope");
	}

	@Test
	void staffToolsNeedThePermission() {
		run(tom, "admin", "cost");
		Said.refused(tom, "You do not have access to this command");
		Player staff = admin();
		Coalition league = league();

		run(staff, "admin");
		Said.told(staff, "Usage: /coalition admin <disband|offensive|add|kick|setleader|cost>");
		run(staff, "admin", "offensive", "maybe", "Grand League");
		Said.told(staff, "Usage: /coalition admin offensive <on|off> <coalition>");
		run(staff, "admin", "offensive", "on");
		run(staff, "admin", "offensive", "on", "Unknown");
		Said.told(staff, CoalitionService.NO_COALITION);
		run(staff, "admin", "offensive", "on", "Grand", "League");
		assertTrue(league.isOffensive());
		run(staff, "admin", "offensive", "OFF", "Grand League");
		assertFalse(league.isOffensive());

		run(staff, "admin", "kick", "bog");
		Said.told(staff, "Usage: /coalition admin kick <faction> <coalition>");
		run(staff, "admin", "kick", "bog", "Grand League");
		assertFalse(league.isMember("bog"));
		run(staff, "admin", "setleader", "fig", "Grand League");
		assertTrue(league.isLeader("fig"));
		run(staff, "admin", "add", "bog", "Grand League");
		assertTrue(league.isMember("bog"));
		Said.told(staff, "Added bog to the Grand League coalition.");

		run(staff, "admin", "disband");
		Said.told(staff, "Usage: /coalition admin disband <coalition>");
		run(staff, "admin", "disband", "Grand League");
		assertNull(CoalitionRegistry.get(league.getId()));
	}

	@Test
	void theCostReportShowsLivePrestigeNextToAnAlliance() {
		CoalitionSettings.costBase = 5;
		Player staff = admin();
		run(staff, "admin", "cost");
		Said.part(staff, "Median prestige of active factions: 428 (ally cost against ");
		Said.part(staff, "thalendor: prestige 1044 realm, r=2.44, seat ");
		Said.part(staff, "fig: prestige 428 realm, r=1.00, seat 5, ally -");
		Said.parts(0, staff, "sanctuary: prestige");

		run(staff, "admin", "cost", "bog", "nobody");
		Said.refused(staff, "No faction nobody.");
		Said.parts(2, staff, "bog: prestige 124 realm, r=0.29, seat 5, ally ");

		CommandSender console = mock(CommandSender.class);
		when(console.hasPermission("simplefactions.admin")).thenReturn(true);
		for (var faction : List.copyOf(net.tfminecraft.simplefactions.managers.FactionManager.factions)) faction.setPrestige(0.0);
		run(console, "admin", "cost");
		Said.told(console, "Median prestige of active factions: 0");
	}

	@Test
	void tabCompletionOffersWhatEachStepTakes() {
		CoalitionTabCompletion tabs = new CoalitionTabCompletion();
		league();
		Player staff = admin();
		assertEquals(List.of("create"), tabs.onTabComplete(tom, command, "coalition", new String[] {"cr"}));
		assertFalse(tabs.onTabComplete(tom, command, "coalition", new String[] {""}).contains("admin"));
		assertTrue(tabs.onTabComplete(staff, command, "coalition", new String[] {"ad"}).contains("admin"));
		assertEquals(List.of("holy"), tabs.onTabComplete(tom, command, "coalition", new String[] {"invite", "ho"}));
		assertEquals(List.of("Grand League"), tabs.onTabComplete(tom, command, "coalition", new String[] {"join", "g"}));
		assertTrue(tabs.onTabComplete(tom, command, "coalition", new String[] {"leave", ""}).isEmpty());
		assertEquals(List.of("reset"), tabs.onTabComplete(tom, command, "coalition", new String[] {"setcolour", "r"}));
		assertTrue(tabs.onTabComplete(tom, command, "coalition", new String[] {"invite", "bog", ""}).isEmpty());
		assertTrue(tabs.onTabComplete(tom, command, "coalition", new String[] {"admin", ""}).isEmpty());
		assertEquals(List.of("cost"), tabs.onTabComplete(staff, command, "coalition", new String[] {"admin", "co"}));
		assertEquals(List.of("fig"), tabs.onTabComplete(staff, command, "coalition", new String[] {"admin", "add", "f"}));
		assertEquals(List.of("fig"), tabs.onTabComplete(staff, command, "coalition", new String[] {"admin", "cost", "bog", "f"}));
		assertEquals(List.of("on", "off"), tabs.onTabComplete(staff, command, "coalition", new String[] {"admin", "offensive", ""}));
		assertEquals(List.of("Grand League"), tabs.onTabComplete(staff, command, "coalition", new String[] {"admin", "offensive", "on", "G"}));
		assertEquals(List.of("thalendor"), tabs.onTabComplete(staff, command, "coalition", new String[] {"admin", "kick", "th"}));
		assertEquals(List.of("bog"), tabs.onTabComplete(staff, command, "coalition", new String[] {"admin", "setleader", "b"}));
		assertEquals(List.of("Grand League"), tabs.onTabComplete(staff, command, "coalition", new String[] {"admin", "disband", ""}));
		assertTrue(tabs.onTabComplete(staff, command, "coalition", new String[] {"admin", "disband", "a", "b", "c"}).isEmpty());
	}
}
