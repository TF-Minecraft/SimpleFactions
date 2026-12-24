package net.tfminecraft.simplefactions.tiers.admin;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;

import net.kyori.adventure.text.Component;
import net.tfminecraft.simplefactions.loaders.TitleLoader;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.tiers.Title;

/**
 * Staff edits to the title definitions in Input/&lt;tier&gt;.json. Title ids never change here:
 * faction saves, wars and the web map all reference them.
 */
public final class TitleAdminService {
	public static final int MAX_NAME_LENGTH = 48;

	private TitleAdminService() {
	}

	/** A web map region to regenerate: the title's tier and its rgb key. */
	public record MapKey(String tier, String rgb) {
	}

	public record Result(boolean ok, List<Reply> lines, Set<Title> changed, Set<MapKey> regenerate) {
		static Result error(Reply reason) {
			return new Result(false, List.of(reason), Set.of(), Set.of());
		}
	}

	private static final class Change {
		private final List<Reply> lines = new ArrayList<>();
		private final Set<Title> changed = new LinkedHashSet<>();
		private final Set<MapKey> regenerate = new LinkedHashSet<>();

		void touch(Title title) {
			changed.add(title);
			// Parents cover the moved provinces too. The set guards against a hand-edited cycle.
			Set<Title> seen = new LinkedHashSet<>();
			for (Title t = title; t != null && seen.add(t); t = TitleLoader.getByTitle(t)) {
				regenerate.add(key(t));
			}
		}

		Result done() {
			return new Result(true, lines, changed, regenerate);
		}
	}

	private static Result unknown(String id) {
		return refuse("staff.admin.title.unknown", "id", id);
	}

	private static Result refuse(String key, Object... values) {
		return Result.error(Reply.of(key, values));
	}

	private static Component name(Title title) {
		return Texts.name(title.getName());
	}

	static MapKey key(Title title) {
		return new MapKey(title.getTier().getId(), title.getRgb());
	}

	public static Result rename(String id, String rawName) {
		Title title = TitleLoader.getById(id);
		if (title == null) return unknown(id);
		String name = rawName == null ? "" : rawName.trim().replaceAll("\\s+", " ");
		if (name.isEmpty()) return refuse("staff.admin.title.name-empty");
		if (name.contains("§")) return refuse("staff.admin.title.name-codes");
		if (name.length() > MAX_NAME_LENGTH) return refuse("staff.admin.title.name-too-long", "length", MAX_NAME_LENGTH);
		String old = title.getName();
		if (name.equals(old)) return refuse("staff.admin.title.name-same", "id", title.getId(), "name", name);
		title.setName(name);
		Change change = new Change();
		change.touch(title);
		change.lines.add(Reply.of("staff.admin.title.renamed", "id", title.getId(), "old", Texts.name(old), "title", name(title)));
		return change.done();
	}

	public static Result setColour(String id, String rawRgb) {
		Title title = TitleLoader.getById(id);
		if (title == null) return unknown(id);
		String rgb = parseRgb(rawRgb);
		if (rgb == null) return refuse("staff.admin.title.colour-format");
		// The web map reads land without an owner as 0,0,0.
		if (rgb.equals("0,0,0")) return refuse("common.colour-reserved");
		String old = title.getRgb();
		if (rgb.equals(old)) return refuse("staff.admin.title.colour-same", "id", title.getId(), "colour", rgb);
		for (Title other : TitleLoader.getByTier(title.getTier())) {
			if (other != title && rgb.equals(other.getRgb())) {
				return refuse("staff.admin.title.colour-taken", "id", other.getId(), "colour", rgb);
			}
		}
		Change change = new Change();
		// The web map keys regions by rgb, so the old colour's overlay must be cleared too.
		if (old != null) change.regenerate.add(new MapKey(title.getTier().getId(), old));
		title.setRgb(rgb);
		change.touch(title);
		change.lines.add(Reply.of("staff.admin.title.coloured", "title", name(title), "id", title.getId(),
				"old", String.valueOf(old), "colour", rgb));
		return change.done();
	}

	public static Result setComplete(String id, String rawValue) {
		Title title = TitleLoader.getById(id);
		if (title == null) return unknown(id);
		if (!"true".equalsIgnoreCase(rawValue) && !"false".equalsIgnoreCase(rawValue)) {
			return refuse("staff.admin.title.true-or-false");
		}
		boolean value = Boolean.parseBoolean(rawValue.toLowerCase());
		if (title.isTitleComplete() == value) return refuse("staff.admin.title.complete-same", "id", title.getId(), "complete", value);
		title.setTitleComplete(value);
		Change change = new Change();
		change.changed.add(title);
		change.lines.add(Reply.of(value ? "staff.admin.title.complete" : "staff.admin.title.not-complete",
				"title", name(title), "id", title.getId()));
		return change.done();
	}

	public static Result addProvinces(String id, List<String> rawProvinces, IntPredicate provinceExists) {
		Title title = TitleLoader.getById(id);
		if (title == null) return unknown(id);
		if (title.isComposite()) return refuse("staff.admin.title.made-of-titles", "id", title.getId());
		List<Integer> provinces = parseProvinces(rawProvinces, provinceExists);
		if (provinces == null) return Result.error(invalidProvinces(rawProvinces, provinceExists));

		// Validate the whole batch first so a rejected province leaves nothing half-applied.
		List<Integer> toAdd = new ArrayList<>();
		for (int province : provinces) {
			if (title.getProvinces().contains(province) || toAdd.contains(province)) continue;
			Title previous = TitleLoader.getByProvince(province);
			if (previous != null) {
				long left = previous.getProvinces().stream().filter(p -> !provinces.contains(p)).count();
				if (left == 0 && previous.getTitles().isEmpty()) {
					return refuse("staff.admin.title.leaves-no-provinces", "province", province, "id", previous.getId());
				}
			}
			toAdd.add(province);
		}
		if (toAdd.isEmpty()) {
			return refuse(provinces.size() == 1 ? "staff.admin.title.has-province" : "staff.admin.title.has-provinces", "id", title.getId());
		}

		Change change = new Change();
		for (int province : toAdd) {
			Title previous = TitleLoader.getByProvince(province);
			if (previous != null) {
				previous.getProvinces().remove(Integer.valueOf(province));
				change.touch(previous);
				change.lines.add(Reply.of("staff.admin.title.province-moved", "province", province,
						"title", name(previous), "id", previous.getId()));
			} else {
				change.lines.add(Reply.of("staff.admin.title.province-added", "province", province));
			}
			title.getProvinces().add(province);
		}
		change.touch(title);
		change.lines.add(Reply.of("staff.admin.title.provinces-now", "title", name(title), "id", title.getId(),
				"provinces", title.getProvinces().toString()));
		return change.done();
	}

	public static Result removeProvinces(String id, List<String> rawProvinces) {
		Title title = TitleLoader.getById(id);
		if (title == null) return unknown(id);
		List<Integer> provinces = parseProvinces(rawProvinces, p -> true);
		if (provinces == null) return Result.error(invalidProvinces(rawProvinces, p -> true));
		for (int province : provinces) {
			if (!title.getProvinces().contains(province)) {
				return refuse("staff.admin.title.province-elsewhere", "province", province, "id", title.getId());
			}
		}
		long left = title.getProvinces().stream().filter(p -> !provinces.contains(p)).count();
		if (left == 0 && title.getTitles().isEmpty()) {
			return refuse("staff.admin.title.left-without-provinces", "id", title.getId());
		}
		for (int province : provinces) {
			title.getProvinces().remove(Integer.valueOf(province));
		}
		Change change = new Change();
		change.touch(title);
		change.lines.add(Reply.of("staff.admin.title.provinces-removed", "provinces", provinces, "title", name(title), "id", title.getId()));
		return change.done();
	}

	public static Result addTitle(String id, String childId) {
		Title parent = TitleLoader.getById(id);
		if (parent == null) return unknown(id);
		Title child = TitleLoader.getById(childId);
		if (child == null) return unknown(childId);
		if (!parent.isComposite()) return refuse("staff.admin.title.made-of-provinces", "id", parent.getId());
		if (child.getTier().getTier() != parent.getTier().getTier() - 1) {
			return refuse("staff.admin.title.wrong-tier", "id", child.getId(), "tier", child.getTier().getId(), "parent", parent.getId());
		}
		if (containsId(parent.getTitles(), child.getId())) return refuse("staff.admin.title.has-title", "parent", parent.getId(), "id", child.getId());
		Title previous = null;
		for (Title t : TitleLoader.getTitles()) {
			if (t != parent && containsId(t.getTitles(), child.getId())) {
				previous = t;
				break;
			}
		}
		if (previous != null && previous.getTitles().size() <= 1 && previous.getProvinces().isEmpty()) {
			return refuse("staff.admin.title.leaves-empty", "id", child.getId(), "parent", previous.getId());
		}
		Change change = new Change();
		if (previous != null) {
			change.touch(previous);
			removeId(previous.getTitles(), child.getId());
			change.lines.add(Reply.of("staff.admin.title.title-moved", "title", name(child), "id", child.getId(),
					"parent", name(previous), "parent-id", previous.getId()));
		}
		parent.getTitles().add(child.getId());
		change.touch(parent);
		change.lines.add(Reply.of("staff.admin.title.titles-now", "title", name(parent), "id", parent.getId(),
				"titles", parent.getTitles().toString()));
		return change.done();
	}

	public static Result removeTitle(String id, String childId) {
		Title parent = TitleLoader.getById(id);
		if (parent == null) return unknown(id);
		if (!containsId(parent.getTitles(), childId)) return refuse("staff.admin.title.title-elsewhere", "id", childId, "parent", parent.getId());
		if (parent.getTitles().size() <= 1 && parent.getProvinces().isEmpty()) {
			return refuse("staff.admin.title.left-empty", "parent", parent.getId());
		}
		Change change = new Change();
		change.touch(parent);
		removeId(parent.getTitles(), childId);
		change.lines.add(Reply.of("staff.admin.title.title-removed", "id", childId,
				"parent", name(parent), "parent-id", parent.getId()));
		return change.done();
	}

	/** Normalises "R,G,B" (spaces allowed) to "r,g,b", or returns null. */
	static String parseRgb(String raw) {
		if (raw == null) return null;
		String[] parts = raw.split(",");
		if (parts.length != 3) return null;
		StringBuilder out = new StringBuilder();
		for (String part : parts) {
			int value;
			try {
				value = Integer.parseInt(part.trim());
			} catch (NumberFormatException e) {
				return null;
			}
			if (value < 0 || value > 255) return null;
			if (out.length() > 0) out.append(',');
			out.append(value);
		}
		return out.toString();
	}

	/** Accepts space- or comma-separated ids; null when any id is malformed or unknown. */
	static List<Integer> parseProvinces(List<String> raw, IntPredicate provinceExists) {
		List<Integer> out = new ArrayList<>();
		for (String arg : raw) {
			for (String part : arg.split(",")) {
				if (part.isBlank()) continue;
				int province;
				try {
					province = Integer.parseInt(part.trim());
				} catch (NumberFormatException e) {
					return null;
				}
				if (!provinceExists.test(province)) return null;
				if (!out.contains(province)) out.add(province);
			}
		}
		return out.isEmpty() ? null : out;
	}

	private static Reply invalidProvinces(List<String> raw, IntPredicate provinceExists) {
		for (String arg : raw) {
			for (String part : arg.split(",")) {
				if (part.isBlank()) continue;
				try {
					int province = Integer.parseInt(part.trim());
					if (!provinceExists.test(province)) {
						return Reply.of("staff.admin.title.unknown-province", "id", province);
					}
				} catch (NumberFormatException e) {
					return Reply.of("staff.admin.title.province-not-a-number-named", "id", part.trim());
				}
			}
		}
		return Reply.of("staff.admin.title.province-needed");
	}

	private static boolean containsId(List<String> ids, String id) {
		return ids.stream().anyMatch(s -> s.equalsIgnoreCase(id));
	}

	private static void removeId(List<String> ids, String id) {
		ids.removeIf(s -> s.equalsIgnoreCase(id));
	}
}
