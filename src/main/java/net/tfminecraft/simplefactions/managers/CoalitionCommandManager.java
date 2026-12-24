package net.tfminecraft.simplefactions.managers;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.diplomacy.RelationType;
import net.tfminecraft.simplefactions.diplomacy.coalition.Coalition;
import net.tfminecraft.simplefactions.diplomacy.coalition.CoalitionCodePrompt;
import net.tfminecraft.simplefactions.diplomacy.coalition.CoalitionCost;
import net.tfminecraft.simplefactions.diplomacy.coalition.CoalitionService;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.loaders.RelationLoader;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.utils.Permissions;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.Reply;

/** {@code /coalition}: forming, joining and running coalitions, plus staff tools. */
public final class CoalitionCommandManager implements CommandExecutor {
	public static final String CMD = "coalition";
	public static final List<String> SUBCOMMANDS = List.of(
			"menu", "list", "create", "invite", "join", "leave", "kick", "leader", "target",
			"setbanner", "resetbanner", "setcolour", "offensive", "disband");
	public static final List<String> ADMIN_SUBCOMMANDS = List.of("disband", "offensive", "add", "kick", "setleader", "cost");
	static final Reply NOT_A_LEADER = Reply.of("coalition.not-faction-leader");
	private static final List<Reply> HELP = List.of(
			Reply.of("coalition.help.menu"),
			Reply.of("coalition.help.list"),
			Reply.of("coalition.help.create"),
			Reply.of("coalition.help.members"),
			Reply.of("coalition.help.join"),
			Reply.of("coalition.help.leave"),
			Reply.of("coalition.help.target"),
			Reply.of("coalition.help.banner"),
			Reply.of("coalition.help.colour"),
			Reply.of("coalition.help.offensive"));

	@Override
	public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
		if (args.length > 0 && args[0].equalsIgnoreCase("admin")) {
			if (!Permissions.isAdmin(sender)) {
				Texts.send(sender, "common.no-permission");
				return true;
			}
			admin(sender, args);
			return true;
		}
		if (!(sender instanceof Player p)) {
			Texts.send(sender, "common.players-only");
			return true;
		}
		String sub = args.length == 0 ? "menu" : args[0].toLowerCase();
		switch (sub) {
			case "menu" -> menu(p);
			case "list" -> FactionManager.getInv().coalitionView.list(p, 0);
			case "create" -> create(p, args);
			case "invite" -> withFaction(p, args, "invite", CoalitionService::invite);
			case "join" -> join(p, args);
			case "leave" -> asLeader(p, leader -> CoalitionService.leave(leader));
			case "kick" -> withFaction(p, args, "kick", CoalitionService::kick);
			case "leader" -> withFaction(p, args, "leader", CoalitionService::transferLeadership);
			case "target" -> withFaction(p, args, "target", CoalitionService::retarget);
			case "setbanner" -> asLeader(p, leader -> CoalitionService.setBanner(leader, p.getInventory().getItemInMainHand()));
			case "resetbanner" -> asLeader(p, CoalitionService::resetBanner);
			case "setcolour", "setcolor" -> {
				if (args.length != 2) {
					Texts.send(p, "coalition.usage.setcolour");
					return true;
				}
				asLeader(p, leader -> CoalitionService.setColour(leader, args[1]));
			}
			case "offensive" -> {
				Faction leader = FactionManager.getByLeader(Members.key(p));
				if (leader == null) NOT_A_LEADER.send(p);
				else CoalitionCodePrompt.begin(p, leader);
			}
			case "disband" -> asLeader(p, CoalitionService::disband);
			default -> usage(p);
		}
		return true;
	}

	private void menu(Player p) {
		Coalition coalition = CoalitionService.of(FactionManager.getByMember(Members.key(p)));
		if (coalition == null) {
			Texts.send(p, "coalition.faction-not-in-one");
			return;
		}
		FactionManager.getInv().coalitionView.menu(p, coalition);
	}

	private void create(Player p, String[] args) {
		if (args.length < 3) {
			Texts.send(p, "coalition.usage.create");
			return;
		}
		Faction leader = FactionManager.getByLeader(Members.key(p));
		if (leader == null) {
			NOT_A_LEADER.send(p);
			return;
		}
		Faction target = MercenaryCommandManager.resolveFaction(args[1]);
		String name = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
		CoalitionService.create(leader, name, target).message().send(p);
	}

	private void join(Player p, String[] args) {
		if (args.length < 2) {
			Texts.send(p, "coalition.usage.join");
			return;
		}
		Faction joiner = FactionManager.getByLeader(Members.key(p));
		if (joiner == null) {
			NOT_A_LEADER.send(p);
			return;
		}
		CoalitionService.join(joiner, CoalitionService.byName(rest(args, 1))).message().send(p);
	}

	private interface LeaderAction {
		CoalitionService.Result apply(Faction leader);
	}

	private interface FactionAction {
		CoalitionService.Result apply(Faction leader, Faction other);
	}

	private void asLeader(Player p, LeaderAction action) {
		Faction leader = FactionManager.getByLeader(Members.key(p));
		if (leader == null) {
			NOT_A_LEADER.send(p);
			return;
		}
		action.apply(leader).message().send(p);
	}

	private void withFaction(Player p, String[] args, String sub, FactionAction action) {
		if (args.length < 2) {
			Texts.send(p, "coalition.usage.faction", "command", sub);
			return;
		}
		asLeader(p, leader -> action.apply(leader, MercenaryCommandManager.resolveFaction(rest(args, 1))));
	}

	private void usage(Player p) {
		HELP.forEach(line -> line.send(p));
	}

	// ---- Staff ----

	private void admin(CommandSender sender, String[] args) {
		String sub = args.length < 2 ? "" : args[1].toLowerCase();
		switch (sub) {
			case "cost" -> cost(sender, Arrays.copyOfRange(args, 2, args.length));
			case "disband" -> {
				Coalition coalition = coalitionArg(sender, args, 2, Reply.of("coalition.admin.usage-disband"));
				if (coalition == null) return;
				CoalitionService.adminDisband(coalition);
				Texts.send(sender, "coalition.admin.disbanded", "coalition", Texts.name(CoalitionService.displayName(coalition)));
			}
			case "offensive" -> {
				if (args.length < 4 || !(args[2].equalsIgnoreCase("on") || args[2].equalsIgnoreCase("off"))) {
					Texts.send(sender, "coalition.admin.usage-offensive");
					return;
				}
				Coalition coalition = coalitionArg(sender, args, 3, Reply.of("coalition.admin.usage-offensive"));
				if (coalition == null) return;
				CoalitionService.setOffensive(coalition, args[2].equalsIgnoreCase("on"));
				Texts.send(sender, coalition.isOffensive() ? "coalition.admin.offensive" : "coalition.admin.defensive",
						"coalition", Texts.name(CoalitionService.displayName(coalition)));
			}
			case "add", "kick", "setleader" -> {
				Reply usage = Reply.of("coalition.admin.usage-faction", "command", sub);
				if (args.length < 4) {
					usage.send(sender);
					return;
				}
				Coalition coalition = coalitionArg(sender, args, 3, usage);
				if (coalition == null) return;
				Faction faction = MercenaryCommandManager.resolveFaction(args[2]);
				CoalitionService.Result result = switch (sub) {
					case "add" -> CoalitionService.adminAdd(coalition, faction);
					case "kick" -> CoalitionService.adminKick(coalition, faction);
					default -> CoalitionService.adminSetLeader(coalition, faction);
				};
				result.message().send(sender);
			}
			default -> Texts.send(sender, "coalition.admin.usage");
		}
	}

	private Coalition coalitionArg(CommandSender sender, String[] args, int from, Reply usage) {
		if (args.length <= from) {
			usage.send(sender);
			return null;
		}
		Coalition coalition = CoalitionService.byName(rest(args, from));
		if (coalition == null) CoalitionService.NO_COALITION.send(sender);
		return coalition;
	}

	/**
	 * Seat costs from live prestige, next to what an alliance with a median faction
	 * costs, for tuning {@code coalition.cost} in diplomacy.yml.
	 */
	private void cost(CommandSender sender, String[] ids) {
		double median = CoalitionCost.medianPrestige();
		List<Faction> factions = new ArrayList<>();
		if (ids.length == 0) {
			for (Faction faction : FactionManager.factions) {
				if (CoalitionService.isIndependent(faction) && faction.getPrestige() != null && faction.getPrestige() > 0) {
					factions.add(faction);
				}
			}
		} else {
			for (String id : ids) {
				Faction faction = MercenaryCommandManager.resolveFaction(id);
				if (faction == null) Texts.send(sender, "coalition.admin.unknown-faction", "faction", id);
				else factions.add(faction);
			}
		}
		factions.sort(Comparator.comparingDouble(CoalitionCost::realmPrestige).reversed());
		Faction typical = closestTo(median);
		RelationType ally = RelationLoader.getType("ally");
		if (typical == null) Texts.send(sender, "coalition.admin.cost-median", "median", Math.round(median));
		else Texts.send(sender, "coalition.admin.cost-median-ally", "median", Math.round(median), "faction", Texts.name(typical.getName()));
		for (Faction faction : factions) {
			String allyCost = typical == null || ally == null || typical == faction ? "-"
					: String.valueOf(Math.round(RelationManager.getDiplomaticCost(faction, typical, ally)));
			Texts.send(sender, "coalition.admin.cost-line", "faction", Texts.name(faction.getName()),
					"prestige", Math.round(CoalitionCost.realmPrestige(faction)),
					"ratio", String.format(java.util.Locale.ROOT, "%.2f", CoalitionCost.ratio(faction)),
					"seat", Math.round(CoalitionCost.cost(faction, false)), "ally", allyCost);
		}
	}

	private static Faction closestTo(double prestige) {
		Faction closest = null;
		for (Faction faction : FactionManager.factions) {
			if (faction.getPrestige() == null || faction.getPrestige() <= 0) continue;
			if (closest == null || Math.abs(faction.getPrestige() - prestige) < Math.abs(closest.getPrestige() - prestige)) {
				closest = faction;
			}
		}
		return closest;
	}

	private static String rest(String[] args, int from) {
		return String.join(" ", Arrays.copyOfRange(args, from, args.length));
	}
}
