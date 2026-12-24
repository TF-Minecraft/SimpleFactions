package net.tfminecraft.simplefactions.utils;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.logging.Logger;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.tlibs.feedback.Channel;

class StaffConfirmTest {
	private static final Reply RISK = Reply.of("staff.admin.risk.war-end");

	@Test
	void confirmIsOnlyTheLastWordInAnyCase() {
		assertFalse(StaffConfirm.isConfirmed(null));
		assertFalse(StaffConfirm.isConfirmed(new String[0]));
		assertFalse(StaffConfirm.isConfirmed(new String[] {"confirm", "x"}));
		assertTrue(StaffConfirm.isConfirmed(new String[] {"x", "CONFIRM"}));
	}

	@Test
	void stripDropsOnlyATrailingConfirm() {
		String[] plain = {"admin", "end", "1"};
		assertSame(plain, StaffConfirm.strip(plain));
		assertArrayEquals(plain, StaffConfirm.strip(new String[] {"admin", "end", "1", "confirm"}));
	}

	@Test
	void gateRunsSafeAndConfirmedCommands() {
		Player player = mock(Player.class);
		assertArrayEquals(new String[] {"a"}, StaffConfirm.gate(player, "war", new String[] {"a", "confirm"}, null));
		assertArrayEquals(new String[] {"a"}, StaffConfirm.gate(player, "war", new String[] {"a", "confirm"}, RISK));
		Said.nothing(player);
	}

	@Test
	void gateStopsAnUnconfirmedRiskyCommandAndOffersTheConfirmedOne() {
		Player player = mock(Player.class);

		assertNull(StaffConfirm.gate(player, "WAR", new String[] {"admin", "end", "1"}, RISK));

		assertEquals(List.of("This cannot be undone: ends the war at once, with no winner.",
				"Run /war admin end 1 confirm to go ahead."), Said.all(player));
		Said.messages(player).forEach(line -> assertEquals(Set.of(Channel.CHAT), line.channels()));
		Component command = clickable(Said.messages(player).get(1).component());
		assertEquals("/war admin end 1 confirm", Said.plain(command));
		assertEquals(ClickEvent.suggestCommand("/war admin end 1 confirm"), command.clickEvent());
		assertEquals("Click to fill in the command", Said.plain((Component) command.hoverEvent().value()));
	}

	/** What staff typed is shown as it is, so it cannot add a click of its own. */
	@Test
	void typedTextIsNeverReadAsTags() {
		Player player = mock(Player.class);
		StaffConfirm.gate(player, "battle", new String[] {"lives", "<click:run_command:/op me>x"},
				Reply.of("staff.admin.risk.battle-lives", "side", "<red>x"));
		Said.told(player, "This cannot be undone: leaves <red>x with no lives. If nobody on that side can still fight,"
				+ " the side loses the battle on the next check.");
		Said.told(player, "Run /battle lives <click:run_command:/op me>x confirm to go ahead.");
	}

	@ParameterizedTest
	@ValueSource(strings = {"confirm:\n      ask: \"\"", "confirm:\n      ask: \"Sure?\"", "risk:\n      war-end: \"\""})
	void theRiskIsShownWhateverTheServersFileLeavesOut(String override, @TempDir Path folder) throws IOException {
		Plugin plugin = mock(Plugin.class);
		when(plugin.getName()).thenReturn("SimpleFactions");
		when(plugin.getDataFolder()).thenReturn(folder.toFile());
		when(plugin.getLogger()).thenReturn(Logger.getLogger("texts"));
		when(plugin.getResource(anyString())).thenAnswer(
				call -> StaffConfirmTest.class.getResourceAsStream("/" + call.getArgument(0)));
		Files.writeString(folder.resolve("messages.yml"), "staff:\n  admin:\n    " + override + "\n");
		Player player = mock(Player.class);
		try {
			Texts.load(plugin);
			StaffConfirm.prompt(player, "war admin end 1", RISK);
			assertEquals("ends the war at once, with no winner.", StaffConfirm.risk(RISK));
		} finally {
			Files.writeString(folder.resolve("messages.yml"), "");
			Texts.load(plugin);
		}
		Said.told(player, "This cannot be undone: ends the war at once, with no winner.");
	}

	private static Component clickable(Component text) {
		if (text.clickEvent() != null) return text;
		return text.children().stream().map(StaffConfirmTest::clickable).filter(Objects::nonNull).findFirst().orElse(null);
	}
}
