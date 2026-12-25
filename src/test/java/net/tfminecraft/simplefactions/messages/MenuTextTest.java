package net.tfminecraft.simplefactions.messages;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.tfminecraft.tlibs.feedback.Message;

class MenuTextTest {
	private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-z-]+)}");
	private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
			.hexColors().useUnusualXRepeatedCharacterHexFormat().build();

	/** Filling in a text that was taken apart must look exactly like TLibs filling it in. */
	@Test
	void everyMenuTextLooksAsTLibsWritesIt() {
		YamlConfiguration shipped = OwnTexts.shipped();
		int compared = 0;
		for (String key : shipped.getKeys(true)) {
			if (!key.startsWith("menu.") || !shipped.isString(key) || key.matches(".*\\.(type|text|sound)")) continue;
			var names = new LinkedHashSet<String>();
			var found = PLACEHOLDER.matcher(shipped.getString(key));
			while (found.find()) names.add(found.group(1));
			for (Object value : List.of("<val>5</val> & {it}", 12.5, MenuText.coloured("plain #ff0000red §lbold §rnot §9§oblue"),
					Reply.of("war.freeze.regiments"), Component.text("x"))) {
				List<Object> values = new ArrayList<>();
				for (String name : names) Collections.addAll(values, name, value);
				Object[] given = values.toArray();
				assertEquals(looks(Texts.get(key, given)), looks(MenuText.lines(key, given)), key + " with " + value);
				List<String> page = new ArrayList<>();
				MenuText.addToPage(page, key, given);
				assertEquals(looks(Texts.get(key, given).onLightBackground()), looks(page), key + " with " + value);
				compared++;
			}
		}
		assertTrue(compared > 1000, "Only " + compared);
	}

	@Test
	void valuesAreNeverReadAsTagsOrColours() {
		assertEquals("§7Based in: §f<red>&cRiver Town", MenuText.text("menu.based-in", "place", "<red>&c§4River Town"));
		assertEquals("§7Based in: §f", MenuText.text("menu.based-in", "place", null));
		assertEquals("§7Based in: §f{place}", MenuText.text("menu.based-in", "place", "{place}"));
	}

	@Test
	void aColouredNameKeepsItsColoursAndTheTextAfterItKeepsIts() {
		assertEquals("§7Based in: §f§x§f§f§0§0§0§0Red§f", MenuText.text("menu.based-in", "place", MenuText.coloured("#ff0000Red")));
		assertEquals("", MenuText.word("menu.based-in", "place", "").replace("Based in: ", ""));
		assertEquals(Component.empty(), MenuText.coloured(null));
	}

	@Test
	void aTextWithOtherValuesIsReadAgain() {
		assertEquals("Based in: A", MenuText.word("menu.based-in", "place", "A"));
		assertEquals("Based in: B", MenuText.word("menu.based-in", "place", "B"));
		assertEquals("Based in: C", MenuText.word("menu.based-in", "other", "x", "place", "C"));
	}

	@Test
	void theServersOwnTextsAreUsedAsSoonAsTheyAreRead(@TempDir Path folder) {
		assertEquals("Based in: Town", MenuText.word("menu.based-in", "place", "Town"));
		try (OwnTexts own = new OwnTexts(folder, """
				menu:
				  based-in: "{place} is <bold>home</bold>, says {place}"
				  confirm:
				    title: "Sure?"
				""")) {
			assertEquals("Town is home, says Town", MenuText.word("menu.based-in", "place", "Town"));
			assertTrue(MenuText.title("menu.confirm.title").endsWith("Sure?"));
			own.write("menu:\n  based-in: \"One\\nTwo {place}\"\n");
			List<String> lore = new ArrayList<>(List.of("first"));
			MenuText.add(lore, "menu.based-in", "place", "Town");
			assertEquals(List.of("first", "One", "Two Town"), lore.stream().map(line -> line.replaceAll("§.", "")).toList());
			assertEquals("One Two Town", MenuText.word("menu.based-in", "place", "Town"));
			assertTrue(MenuText.title("menu.confirm.title").endsWith("Confirm Action"));
		}
		assertEquals("Based in: Town", MenuText.word("menu.based-in", "place", "Town"));
	}

	@Test
	void aBlankTextLeavesItsLineOut(@TempDir Path folder) {
		try (OwnTexts own = new OwnTexts(folder, """
				menu:
				  based-in: ""
				  click:
				    view: ""
				""")) {
			List<String> lore = new ArrayList<>();
			MenuText.add(lore, "menu.based-in", "place", "Town");
			MenuText.addToPage(lore, "menu.based-in", "place", "Town");
			MenuText.click(lore, "menu.click.view");
			assertEquals(List.of(), lore);
			assertEquals("", MenuText.text("menu.based-in", "place", "Town"));
			assertEquals(" ", MenuText.name("menu.based-in", "place", "Town"), "An item's own name must not show instead");
			MenuText.click(lore, "menu.click.change");
			assertEquals(1, lore.size());
		}
	}

	/** A menu's title and a book's page are light, items are dark. */
	@Test
	void pagesUseTheColoursOfTitles() {
		List<String> page = new ArrayList<>();
		MenuText.addToPage(page, "menu.based-in", "place", "Town");
		assertEquals(List.of(MenuText.title("menu.based-in", "place", "Town")), page);
		assertFalse(page.contains(MenuText.text("menu.based-in", "place", "Town")));
	}

	private static List<String> looks(Message message) {
		return message.isEmpty() ? List.of() : looks(message.itemLines().stream().map(LEGACY::serialize).toList());
	}

	/** Each character with the colour and style it is shown in, whatever codes lead to it. */
	private static List<String> looks(List<String> lines) {
		return lines.stream().map(line -> {
			StringBuilder out = new StringBuilder();
			String colour = "", style = "", last = "";
			for (int i = 0; i < line.length(); i++) {
				if (line.charAt(i) == '§') {
					String code = line.substring(i, i + (line.startsWith("§x", i) ? 14 : 2));
					i += code.length() - 1;
					if (code.equals("§r")) colour = style = "";
					else if (code.length() > 2 || "0123456789abcdef".indexOf(code.charAt(1)) >= 0) {
						colour = code;
						style = "";
					} else if (!style.contains(code)) style += code;
				} else {
					if (!last.equals(colour + style)) out.append('[').append((colour + style).replace("§", "")).append(']');
					last = colour + style;
					out.append(line.charAt(i));
				}
			}
			return out.toString();
		}).toList();
	}
}
