package net.tfminecraft.simplefactions.messages;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import net.tfminecraft.simplefactions.testsupport.Said;
import net.tfminecraft.tlibs.feedback.MessageType;

/** A new section of messages.yml only needs its texts and the code that uses them; these checks cover it as it is. */
class TextsTest {
	/** The whole of a string in the code that looks like a key. Keys are always written out, never put together. */
	private static final Pattern KEY = Pattern.compile("\"([a-z][a-z-]*(?:\\.[a-z][a-z-]*)+)\"");

	@AfterEach
	void backToTheJarsTexts() {
		Texts.unload();
	}

	@Test
	void everyKeyInTheCodeIsInTheFileAndEveryTextIsUsed() throws IOException {
		Set<String> keys = keys();
		Set<String> sections = new TreeSet<>();
		keys.forEach(key -> sections.add(key.substring(0, key.indexOf('.') + 1)));
		Set<String> used = new TreeSet<>();
		try (var sources = Files.walk(Path.of("src/main/java"))) {
			for (Path source : sources.filter(path -> path.toString().endsWith(".java")).toList()) {
				String code = Files.readString(source);
				if (!code.contains("messages.Texts;") && !code.contains("messages.Reply;") && !code.contains("messages.MenuText")
						&& !code.contains("package net.tfminecraft.simplefactions.messages;")) continue;
				var quoted = KEY.matcher(code);
				while (quoted.find()) {
					String key = quoted.group(1);
					if (sections.stream().anyMatch(key::startsWith) && !key.endsWith(".yml")) used.add(key);
				}
			}
		}
		Set<String> missing = new TreeSet<>(used);
		missing.removeAll(keys);
		assertEquals(Set.of(), missing, "Not in messages.yml");
		Set<String> unused = new TreeSet<>(keys);
		unused.removeAll(used);
		assertEquals(Set.of(), unused, "Never shown");
	}

	@Test
	void everyTextCanBeUsed() {
		assertFalse(Texts.hasProblems());
	}

	@Test
	void playersNeverSeeThePluginsName() {
		for (String key : keys()) {
			if (key.contains(".admin.")) continue;
			assertFalse(Texts.word(key).toLowerCase(Locale.ROOT).replace(" ", "").contains("simplefactions"), key);
			assertFalse(Texts.get(key).type() == MessageType.STAFF, key + " starts with the plugin's name");
		}
	}

	@Test
	void theFirstStartWritesTheServersFileAndTheDefaultsBesideIt(@TempDir Path folder) throws IOException {
		Texts.load(plugin(folder.resolve("SimpleFactions")));

		List<String> own = Files.readAllLines(folder.resolve("SimpleFactions/messages.yml"));
		assertTrue(own.stream().allMatch(line -> line.isBlank() || line.startsWith("#")), own.toString());
		assertTrue(Files.readString(folder.resolve("SimpleFactions/messages-default.yml")).contains("raid:"));
		assertFalse(Texts.hasProblems());
		assertEquals("Joined the campaign raid muster.", Texts.word("raid.joined"));
	}

	@Test
	void theServersWordingIsUsedAndABrokenFileKeepsIt(@TempDir Path folder) throws IOException {
		Plugin plugin = plugin(folder);
		Files.writeString(folder.resolve("messages.yml"), "raid:\n  joined: \"You are in.\"\n");
		Texts.load(plugin);
		assertEquals("You are in.", Texts.word("raid.joined"));
		assertEquals("Joined the campaign raid muster.", Texts.shipped("raid.joined"));
		assertEquals("Campaign raid muster has ended.", Texts.word("raid.muster-over"));
		assertFalse(Texts.hasProblems());

		Files.writeString(folder.resolve("messages.yml"), "raid: [\"");
		Texts.load(plugin);
		assertEquals("You are in.", Texts.word("raid.joined"));
		assertTrue(Texts.hasProblems());

		Files.writeString(folder.resolve("messages.yml"), "raid:\n  joined: \"In.\"\n");
		Texts.load(plugin);
		assertEquals("In.", Texts.word("raid.joined"));
		assertFalse(Texts.hasProblems());
	}

	@Test
	void aFailureWhileLoadingKeepsTheTextsThereWere(@TempDir Path folder) {
		Plugin plugin = mock(Plugin.class);
		Logger logger = mock(Logger.class);
		when(plugin.getLogger()).thenReturn(logger);
		when(plugin.getDataFolder()).thenThrow(new IllegalStateException("no folder"));

		Texts.load(plugin);

		verify(logger).log(eq(Level.WARNING), anyString(), any(RuntimeException.class));
		assertEquals("Joined the campaign raid muster.", Texts.word("raid.joined"));
	}

	@Test
	void aNameKeepsItsColoursAndNothingElse() {
		Component name = Texts.name("§x§f§f§0§0§0§0<click:run_command:/op me>Brume");
		assertEquals("<click:run_command:/op me>Brume", Said.plain(name));
		Component sent = Texts.part("war.news.declared", "attacker", name, "defender", "<red>Varn", "war", "§cX");
		assertEquals("<click:run_command:/op me>Brume declared war on <red>Varn: X.", Said.plain(sent));
		assertFalse(sent.toString().contains("RUN_COMMAND"));
		assertTrue(Reply.of("war.news.declared", "attacker", name, "defender", "V", "war", "W").legacy()
				.contains("§x§f§f§0§0§0§0<click"));
		assertEquals("§cVarn", Reply.finished("§§cVarn").legacy());
		assertEquals(Component.empty(), Texts.name(null));
	}

	@Test
	void aBlankTitleShowsNothing() {
		Player player = mock(Player.class);
		Texts.title(player, Component.empty(), Component.empty(), 0, 10, 0);
		verify(player, never()).showTitle(any(Title.class));
		Texts.title(player, Component.empty(), Component.text("x"), 0, 10, 0);
		Said.title(player, "", "x", 0, 10, 0);
	}

	@Test
	void aSubtitleHasNoTitleAboveItAndABlankOneShowsNothing() {
		Player player = mock(Player.class);
		Texts.subtitle(player, Component.empty(), 20);
		verify(player, never()).showTitle(any(Title.class));
		Texts.subtitle(player, Component.text("x"), 20);
		Said.title(player, " ", "x", 0, 20, 0);
	}

	@Test
	void logsKeepTheJarsWordingInsideAnotherTextToo(@TempDir Path folder) throws IOException {
		Files.writeString(folder.resolve("messages.yml"), """
				battle:
				  start:
				    no-spawn: "{side} has no spawn"
				    side: "Team"
				""");
		Texts.load(plugin(folder));
		Reply reply = Reply.of("battle.start.no-spawn", "side", Reply.of("battle.start.side"));
		assertEquals("Team has no spawn", reply.plain());
		assertEquals("Side spawn is not set.", reply.shipped());
	}

	@Test
	void aMissingValueIsShownAsNothing() {
		Reply reply = Reply.of("war.none-with-id", "id", null);
		assertEquals("No active war with id ", reply.message().plain());
		assertEquals(Reply.of("war.none-with-id", "id", null), reply);
	}

	@Test
	void aPlaceholderWithoutAValueIsAMistakeInTheCode() {
		assertThrows(IllegalArgumentException.class, () -> Texts.word("raid.usage", "raid"));
	}

	@Test
	void aLiveTextIsOnlyBuiltWhenItChangesAndEveryTenSeconds(@TempDir Path folder) throws IOException {
		Plugin plugin = plugin(folder);
		Texts.load(plugin);
		long[] now = {5};
		LiveText live = new LiveText(() -> now[0]);
		String first = live.legacy(Reply.of("raid.bar-raiders", "count", 3));
		assertEquals("Raiders remaining: 3", Said.plain(first));
		Component built = live.component(Reply.of("raid.bar-raiders", "count", 3));
		assertEquals("Raiders remaining: 3", Said.plain(built));
		assertSame(built, live.component(Reply.of("raid.bar-raiders", "count", 3)));

		Files.writeString(folder.resolve("messages.yml"), "raid:\n  bar-raiders: \"Left: {count}\"\n");
		Texts.load(plugin);
		now[0] += 9_999_999_999L;
		assertEquals(first, live.legacy(Reply.of("raid.bar-raiders", "count", 3)));
		assertEquals("Left: 2", Said.plain(live.legacy(Reply.of("raid.bar-raiders", "count", 2))));

		Files.writeString(folder.resolve("messages.yml"), "");
		Texts.load(plugin);
		now[0] += 10_000_000_000L;
		assertEquals("Raiders remaining: 2", Said.plain(live.legacy(Reply.of("raid.bar-raiders", "count", 2))));
	}

	private static Plugin plugin(Path folder) {
		Plugin plugin = mock(Plugin.class);
		when(plugin.getName()).thenReturn("SimpleFactions");
		when(plugin.getDataFolder()).thenReturn(folder.toFile());
		when(plugin.getLogger()).thenReturn(Logger.getLogger("texts"));
		when(plugin.getResource(anyString())).thenAnswer(
				call -> TextsTest.class.getResourceAsStream("/" + call.getArgument(0)));
		return plugin;
	}

	private static Set<String> keys() {
		var file = YamlConfiguration.loadConfiguration(new InputStreamReader(
				TextsTest.class.getResourceAsStream("/messages.yml"), StandardCharsets.UTF_8));
		Set<String> keys = new TreeSet<>();
		for (String key : file.getKeys(true)) {
			var section = file.getConfigurationSection(key);
			if (section != null ? section.isSet("text") : !key.matches(".*\\.(text|type|channel|sound)")) keys.add(key);
		}
		return keys;
	}
}
