package net.tfminecraft.simplefactions.messages;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Pattern;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.tfminecraft.tlibs.feedback.Message;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;

/**
 * Menu titles, item names and lore from {@code messages.yml}, as strings with section codes. Values are passed as in
 * {@link Texts}: a component, message or reply keeps its colours, anything else is plain text, and
 * {@link #coloured} makes a value of a name that already has colours.
 *
 * <p>A menu shows the same few texts hundreds of times, so each is taken apart once and only its values are filled in.
 * It is read again after ten seconds, or at once when the plugin's files are read again.
 */
public final class MenuText {
	private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
			.hexColors().useUnusualXRepeatedCharacterHexFormat().build();
	private static final Pattern CODE = Pattern.compile("§[0-9a-fk-orxA-FK-ORX]?");
	private static final long KEEP_NANOS = 10_000_000_000L;
	/** The first of 32 characters that Unicode never gives a meaning; each stands for a value. */
	private static final char MARK = '\uFDD0';
	private static final Map<String, Template> READ = new ConcurrentHashMap<>();

	private MenuText() {
	}

	/** A menu's title, in the colours for light backgrounds. */
	public static String title(String key, Object... values) {
		return String.join(" ", read("title " + key, values, args -> Texts.get(key, args).onLightBackground()));
	}

	/** An item's name. A blank one shows nothing instead of the item's own name. */
	public static String name(String key, Object... values) {
		String name = text(key, values);
		return name.isEmpty() ? " " : name;
	}

	/** A part of another line. */
	public static String text(String key, Object... values) {
		return String.join(" ", lines(key, values));
	}

	/** Only the characters, for a word that takes the colour of the text it goes into. */
	public static String word(String key, Object... values) {
		return CODE.matcher(text(key, values)).replaceAll("");
	}

	/** The lines of a text: none when it is blank. */
	public static List<String> lines(String key, Object... values) {
		return read(key, values, args -> Texts.get(key, args));
	}

	/** Adds a text to an item's lore, or nothing when it is blank. */
	public static void add(List<String> lore, String key, Object... values) {
		lore.addAll(lines(key, values));
	}

	/** {@link #add} for a text that was worked out elsewhere, such as why something is refused. */
	public static void add(List<String> lore, Reply reply) {
		add(lore, reply.key(), reply.values().toArray());
	}

	/** {@link #add} for the page of a book, which has a light background. */
	public static void addToPage(List<String> page, String key, Object... values) {
		page.addAll(read("title " + key, values, args -> Texts.get(key, args).onLightBackground()));
	}

	/** Adds "Click to ..." with this action, or nothing when the action is blank. */
	public static void click(List<String> lore, String action, Object... values) {
		String word = word(action, values);
		if (!word.isEmpty()) lore.addAll(read("button click", new Object[] {"action", word}, args -> Texts.button("click", args)));
	}

	/** The name of a button that is worded the same in every plugin: back, next, close, confirm or cancel. */
	public static String button(String id) {
		return String.join(" ", read("button " + id, new Object[0], args -> Texts.button(id, args)));
	}

	/** A name from a config or a player's faction that may hold {@code #rrggbb} or section codes. */
	public static Component coloured(String text) {
		return text == null ? Component.empty() : Texts.name(StringFormatter.formatHex(text));
	}

	/** After the plugin's files were read again. */
	static void forget() {
		READ.clear();
	}

	private static List<String> read(String id, Object[] values, Function<Object[], Message> source) {
		Template template = READ.get(id);
		if (template == null || System.nanoTime() - template.readAt() > KEEP_NANOS || !template.takes(values)) {
			template = Template.of(values, source);
			READ.put(id, template);
		}
		List<String> lines = new ArrayList<>(template.lines().size());
		for (List<Piece> line : template.lines()) {
			StringBuilder out = new StringBuilder();
			for (Piece piece : line) piece.write(out, values);
			lines.add(out.toString());
		}
		return lines;
	}

	private static String legacy(Object value) {
		return value instanceof Component part ? LEGACY.serialize(part)
				: value instanceof Message part ? part.legacy()
				: value instanceof Reply part ? part.legacy()
				: value == null ? "" : CODE.matcher(value.toString()).replaceAll("");
	}

	/** A text with marks where its values go, split at those marks. */
	private record Template(List<List<Piece>> lines, List<Object> names, long readAt) {
		static Template of(Object[] values, Function<Object[], Message> source) {
			Object[] marked = values.clone();
			for (int i = 1; i < marked.length; i += 2) marked[i] = String.valueOf((char) (MARK + i / 2));
			Message message = source.apply(marked);
			List<List<Piece>> lines = new ArrayList<>();
			if (!message.isEmpty()) {
				message.itemLines().forEach(line -> lines.add(pieces(LEGACY.serialize(line), values.length / 2)));
			}
			return new Template(lines, names(values), System.nanoTime());
		}

		private static List<Piece> pieces(String line, int values) {
			List<Piece> pieces = new ArrayList<>();
			Look look = new Look("", "");
			int start = 0;
			for (int i = 0; i < line.length(); i++) {
				char c = line.charAt(i);
				if (c == '§') {
					int length = codeLength(line, i);
					look = look.then(line.substring(i, i + length));
					i += length - 1;
				} else if (c >= MARK && c < MARK + values) {
					pieces.add(new Piece(line.substring(start, i), 2 * (c - MARK) + 1, look));
					start = i + 1;
				}
			}
			pieces.add(new Piece(line.substring(start), -1, look));
			return pieces;
		}

		boolean takes(Object[] values) {
			return names.equals(names(values));
		}

		private static List<Object> names(Object[] values) {
			Object[] names = new Object[values.length / 2];
			for (int i = 0; i < names.length; i++) names[i] = values[2 * i];
			return Arrays.asList(names);
		}
	}

	/** Some characters and the value after them, or -1 for none. */
	private record Piece(String text, int value, Look look) {
		void write(StringBuilder out, Object[] values) {
			out.append(text);
			if (value < 0) return;
			String filled = legacy(values[value]);
			if (filled.indexOf('§') < 0) {
				out.append(filled);
				return;
			}
			for (int i = 0; i < filled.length(); i++) {
				if (filled.charAt(i) != '§') {
					out.append(filled.charAt(i));
					continue;
				}
				String code = filled.substring(i, i + codeLength(filled, i));
				i += code.length() - 1;
				if (code.equals("§r")) out.append(look.codes());
				else if (isColour(code)) out.append(code).append(look.decorations());
				else out.append(code);
			}
			out.append(look.codes());
		}
	}

	/** The codes in force at some place in a line. */
	private record Look(String colour, String decorations) {
		Look then(String code) {
			if (code.equals("§r")) return new Look("", "");
			return isColour(code) ? new Look(code, "") : new Look(colour, decorations + code);
		}

		String codes() {
			return (colour.isEmpty() ? "§r" : colour) + decorations;
		}
	}

	private static int codeLength(String line, int at) {
		return Math.min(line.length() - at, line.startsWith("§x", at) ? 14 : 2);
	}

	private static boolean isColour(String code) {
		return code.length() > 2 || "0123456789abcdef".indexOf(code.charAt(code.length() - 1)) >= 0;
	}
}
