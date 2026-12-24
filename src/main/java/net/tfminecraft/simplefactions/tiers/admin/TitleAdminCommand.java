package net.tfminecraft.simplefactions.tiers.admin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.loaders.TierLoader;
import net.tfminecraft.simplefactions.loaders.TitleLoader;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.TitleManager;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.tiers.Tier;
import net.tfminecraft.simplefactions.tiers.Title;
import net.tfminecraft.simplefactions.utils.Permissions;

/** {@code /faction title ...}: staff-only editing of title names, colours and de jure contents. */
public final class TitleAdminCommand {
	public static final String SUBCOMMAND = "title";
	public static final List<String> SUBCOMMANDS = List.of("list", "info", "where", "rename", "setcolour",
			"addprovince", "removeprovince", "addtitle", "removetitle", "setcomplete");
	/** What each subcommand takes, in the order of the subcommands. */
	private static final List<Reply> USAGE = List.of(
			Reply.of("staff.admin.title.help-list"),
			Reply.of("staff.admin.title.help-info"),
			Reply.of("staff.admin.title.help-where"),
			Reply.of("staff.admin.title.help-rename"),
			Reply.of("staff.admin.title.help-setcolour"),
			Reply.of("staff.admin.title.help-addprovince"),
			Reply.of("staff.admin.title.help-removeprovince"),
			Reply.of("staff.admin.title.help-addtitle"),
			Reply.of("staff.admin.title.help-removetitle"),
			Reply.of("staff.admin.title.help-setcomplete"));

	private TitleAdminCommand() {
	}

	public static boolean handle(CommandSender sender, String[] args) {
		if (!Permissions.isAdmin(sender)) {
			Texts.send(sender, "common.no-permission");
			return true;
		}
		if (!Cache.requireProvinces(sender)) {
			return true;
		}
		if (args.length < 2) {
			help(sender);
			return true;
		}
		String sub = args[1].toLowerCase();
		switch (sub) {
			case "list" -> list(sender, args);
			case "info" -> {
				if (args.length != 3) usage(sender, "info");
				else info(sender, args[2]);
			}
			case "where" -> {
				if (args.length != 3) usage(sender, "where");
				else where(sender, args[2]);
			}
			case "rename" -> {
				if (args.length < 4) usage(sender, "rename");
				else apply(sender, TitleAdminService.rename(args[2], String.join(" ", Arrays.copyOfRange(args, 3, args.length))));
			}
			case "setcolour", "setcolor" -> {
				if (args.length < 4) usage(sender, "setcolour");
				else apply(sender, TitleAdminService.setColour(args[2], String.join("", Arrays.copyOfRange(args, 3, args.length))));
			}
			case "addprovince" -> {
				if (args.length < 4) usage(sender, "addprovince");
				else apply(sender, TitleAdminService.addProvinces(args[2], Arrays.asList(args).subList(3, args.length),
						TitleAdminCommand::provinceExists));
			}
			case "removeprovince" -> {
				if (args.length < 4) usage(sender, "removeprovince");
				else apply(sender, TitleAdminService.removeProvinces(args[2], Arrays.asList(args).subList(3, args.length)));
			}
			case "addtitle" -> {
				if (args.length != 4) usage(sender, "addtitle");
				else apply(sender, TitleAdminService.addTitle(args[2], args[3]));
			}
			case "removetitle" -> {
				if (args.length != 4) usage(sender, "removetitle");
				else apply(sender, TitleAdminService.removeTitle(args[2], args[3]));
			}
			case "setcomplete" -> {
				if (args.length != 4) usage(sender, "setcomplete");
				else apply(sender, TitleAdminService.setComplete(args[2], args[3]));
			}
			default -> help(sender);
		}
		return true;
	}

	private static void help(CommandSender sender) {
		Texts.send(sender, "staff.admin.title.help");
		for (Reply line : USAGE) Texts.send(sender, "staff.admin.help-line", "command", line);
	}

	private static void usage(CommandSender sender, String sub) {
		Texts.send(sender, "staff.admin.usage", "command", USAGE.get(SUBCOMMANDS.indexOf(sub)));
	}

	private static boolean provinceExists(int id) {
		return SimpleFactions.getInstance().getProvinceManager().contains(id);
	}

	private static void apply(CommandSender sender, TitleAdminService.Result result) {
		for (Reply line : result.lines()) line.send(sender);
		if (!result.ok()) return;

		for (Title title : result.changed()) {
			if (!TitleLoader.saveTitle(title)) {
				Texts.send(sender, "staff.admin.title.not-saved", "id", title.getId(), "tier", title.getTier().getId().toLowerCase());
			}
		}
		for (TitleAdminService.MapKey key : result.regenerate()) {
			FactionManager.getMap().enqueue(key.tier(), key.rgb());
		}
		if (!result.regenerate().isEmpty()) {
			Texts.send(sender, "staff.admin.title.map-later");
		}
		// Holders keep their titles; staff decide whether to use destroytitle/granttitle.
		for (Title title : result.changed()) {
			Faction owner = TitleManager.getOwner(title);
			if (owner == null) continue;
			int held = title.getCurrentAmount(owner, TitleManager.getProvinces(owner), TitleManager.getTitles(owner));
			String key = title.isComposite() ? held > 0 ? "staff.admin.title.held-titles" : "staff.admin.title.held-no-titles"
					: held > 0 ? "staff.admin.title.held-provinces" : "staff.admin.title.held-no-provinces";
			Texts.send(sender, key, "title", Texts.name(title.getName()), "holder", Texts.name(owner.getName()),
					"held", held, "needed", title.getNeededAmount());
		}
		SimpleFactions.getInstance().getLogger().info("[TitleAdmin] " + sender.getName() + ": "
				+ ChatColor.stripColor(String.join(" | ", result.lines().stream().map(Reply::shipped).toList())));
	}

	private static void list(CommandSender sender, String[] args) {
		Tier only = null;
		if (args.length >= 3) {
			only = TierLoader.getByString(args[2]);
			if (only == null) {
				Texts.send(sender, "staff.admin.title.unknown-tier", "id", args[2]);
				return;
			}
		}
		for (Tier tier : TierLoader.get()) {
			if (only != null && !tier.getId().equalsIgnoreCase(only.getId())) continue;
			List<Title> titles = TitleLoader.getByTier(tier);
			if (titles.isEmpty()) continue;
			Texts.send(sender, "staff.admin.title.tier", "tier", Texts.name(tier.getName()), "count", titles.size());
			for (Title title : titles) {
				Faction owner = TitleManager.getOwner(title);
				Reply parts = title.isComposite() ? Reply.of("staff.admin.title.titles", "count", title.getTitles().size())
						: Reply.of("staff.admin.title.provinces", "count", title.getProvinces().size());
				if (owner == null) {
					Texts.send(sender, "staff.admin.title.line", "id", title.getId(), "title", Texts.name(title.getName()), "parts", parts);
				} else {
					Texts.send(sender, "staff.admin.title.line-held", "id", title.getId(), "title", Texts.name(title.getName()),
							"parts", parts, "holder", Texts.name(owner.getName()));
				}
			}
		}
	}

	private static void info(CommandSender sender, String id) {
		Title title = TitleLoader.getById(id);
		if (title == null) {
			Texts.send(sender, "staff.admin.title.unknown", "id", id);
			return;
		}
		Texts.send(sender, "staff.admin.title.heading", "title", Texts.name(title.getName()), "id", title.getId());
		Texts.send(sender, "staff.admin.title.details", "tier", Texts.name(title.getTier().getName()), "colour", title.getRgb(),
				"complete", title.isTitleComplete());
		if (!title.getProvinces().isEmpty()) {
			Texts.send(sender, "staff.admin.title.own-provinces", "provinces", title.getProvinces());
		}
		if (!title.getTitles().isEmpty()) {
			List<Component> parts = new ArrayList<>();
			for (String childId : title.getTitles()) {
				Title child = TitleLoader.getById(childId);
				parts.add(child == null ? Texts.part("staff.admin.title.missing", "id", childId) : named(childId, child));
			}
			Texts.send(sender, "staff.admin.title.parts", "titles", Component.join(JoinConfiguration.separator(Component.text(", ")), parts));
			Texts.send(sender, "staff.admin.title.all-provinces", "provinces", TitleManager.getProvinces(title));
		}
		Title parent = TitleLoader.getByTitle(title);
		Texts.send(sender, "staff.admin.title.parent", "title", parent == null ? Texts.part("staff.admin.none") : named(parent.getId(), parent));
		Faction owner = TitleManager.getOwner(title);
		if (owner == null) Texts.send(sender, "staff.admin.title.no-holder");
		else Texts.send(sender, "staff.admin.title.holder", "holder", Texts.name(owner.getName()));
	}

	private static Component named(String id, Title title) {
		return Texts.part("staff.admin.title.named", "id", id, "title", Texts.name(title.getName()));
	}

	private static void where(CommandSender sender, String raw) {
		int province;
		try {
			province = Integer.parseInt(raw);
		} catch (NumberFormatException e) {
			Texts.send(sender, "staff.admin.title.province-not-a-number");
			return;
		}
		if (!provinceExists(province)) {
			Texts.send(sender, "staff.admin.title.unknown-province", "id", province);
			return;
		}
		List<Component> chain = new ArrayList<>();
		Set<Title> seen = new LinkedHashSet<>();
		for (Title t = TitleLoader.getByProvince(province); t != null && seen.add(t); t = TitleLoader.getByTitle(t)) {
			chain.add(named(t.getId(), t));
		}
		Faction owner = FactionManager.getByProvince(province);
		Texts.send(sender, "staff.admin.title.chain", "province", province, "titles", chain.isEmpty() ? Texts.part("staff.admin.title.untitled")
				: Component.join(JoinConfiguration.separator(Texts.part("staff.admin.title.chain-arrow")), chain));
		if (owner == null) Texts.send(sender, "staff.admin.title.uncontrolled");
		else Texts.send(sender, "staff.admin.title.controlled", "faction", Texts.name(owner.getName()));
	}

	public static List<String> complete(String[] args) {
		List<String> completions = new ArrayList<>();
		if (args.length == 2) {
			completions.addAll(SUBCOMMANDS);
			return filtered(completions, args[1]);
		}
		String sub = args[1].toLowerCase();
		if (args.length == 3) {
			if (sub.equals("list")) {
				for (Tier tier : TierLoader.get()) {
					if (!TitleLoader.getByTier(tier).isEmpty()) completions.add(tier.getId());
				}
			} else if (sub.equals("where")) {
				return List.of();
			} else if (SUBCOMMANDS.contains(sub) || sub.equals("setcolor")) {
				for (Title title : TitleLoader.getTitles()) {
					if (sub.equals("addprovince") && title.isComposite()) continue;
					if ((sub.equals("addtitle") || sub.equals("removetitle")) && !title.isComposite()) continue;
					completions.add(title.getId());
				}
			}
			return filtered(completions, args[2]);
		}
		Title title = TitleLoader.getById(args[2]);
		String last = args[args.length - 1];
		switch (sub) {
			case "setcolour", "setcolor" -> {
				if (args.length == 4 && title != null && title.getRgb() != null) completions.add(title.getRgb());
			}
			case "removeprovince" -> {
				if (title != null) {
					for (int province : title.getProvinces()) completions.add(String.valueOf(province));
				}
			}
			case "addtitle" -> {
				if (args.length == 4 && title != null) {
					for (Title child : TitleLoader.getTitles()) {
						if (child.getTier().getTier() == title.getTier().getTier() - 1 && !title.getTitles().contains(child.getId())) {
							completions.add(child.getId());
						}
					}
				}
			}
			case "removetitle" -> {
				if (args.length == 4 && title != null) completions.addAll(title.getTitles());
			}
			case "setcomplete" -> {
				if (args.length == 4) {
					completions.add("true");
					completions.add("false");
				}
			}
			default -> {
			}
		}
		return filtered(completions, last);
	}

	private static List<String> filtered(List<String> completions, String prefix) {
		String lower = prefix == null ? "" : prefix.toLowerCase();
		completions.removeIf(s -> !s.toLowerCase().startsWith(lower));
		return completions;
	}
}
