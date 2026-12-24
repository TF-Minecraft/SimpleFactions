package net.tfminecraft.simplefactions.war.core;

import net.kyori.adventure.text.Component;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.war.wounds.WarArmyAdmin;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.war.campaign.vote.InstallationPickReminders;
import net.tfminecraft.simplefactions.managers.InventoryManager;
import net.tfminecraft.simplefactions.managers.LogManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.war.campaign.buildup.BuildupService;
import net.tfminecraft.simplefactions.war.enums.BattleSchedulePhase;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.utils.Permissions;
import net.tfminecraft.simplefactions.utils.StaffConfirm;
import net.tfminecraft.simplefactions.war.campaign.admin.CampaignTimeCommandService;
import net.tfminecraft.simplefactions.war.campaign.admin.CampaignTimeResult;
import net.tfminecraft.simplefactions.war.campaign.admin.WarReparationsAdminService;
import net.tfminecraft.simplefactions.war.campaign.admin.WarScheduleAdminResult;
import net.tfminecraft.simplefactions.war.campaign.admin.WarScheduleAdminService;
import net.tfminecraft.simplefactions.war.campaign.admin.WarScheduleFeedbackFormatter;
import net.tfminecraft.simplefactions.war.campaign.progression.BelligerentRole;
import net.tfminecraft.simplefactions.war.campaign.progression.CampaignSideService.CampaignSideRole;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidService;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock;
import net.tfminecraft.simplefactions.war.enums.WarEndReason;
import net.tfminecraft.simplefactions.war.enums.WarGoalType;
import net.tfminecraft.simplefactions.war.truce.TruceService;
import net.tfminecraft.simplefactions.war.history.WarHistoryAdmin;
import net.tfminecraft.simplefactions.war.declare.WarDeclareRequest;
import net.tfminecraft.simplefactions.war.declare.WarDemandRules;
import net.tfminecraft.simplefactions.war.declare.WarGoalChangeService;
import net.tfminecraft.simplefactions.war.campaign.runtime.BattleSideMembers;
import net.tfminecraft.simplefactions.war.notice.WarNotices;
import net.tfminecraft.simplefactions.war.declare.WarValidationResult;

public class WarCommandManager implements CommandExecutor {
	public static final String CMD = "war";

	private static final int FACTION_LIST_LIMIT = 40;

	@Override
	public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
		if (!(sender instanceof Player player)) {
			return handleConsole(sender, args);
		}
		if (args.length < 1) {
			Texts.send(player, "war.usage");
			if (Permissions.isAdmin(sender)) {
				Texts.send(player, "war.admin.usage-hint");
			}
			return true;
		}
		return handle(player, args);
	}

	/** The console may declare wars, set demands and goals, and run a buildup; other subcommands need a player. */
	private boolean handleConsole(CommandSender sender, String[] args) {
		String sub = args.length >= 2 && args[0].equalsIgnoreCase("admin")
				? args[1].toLowerCase(java.util.Locale.ROOT) : "";
		return switch (sub) {
			case "declare" -> handleDeclare(sender, args);
			case "demand" -> handleDemand(sender, args);
			case "goal" -> handleGoal(sender, args);
			case "buildup" -> handleBuildup(sender, args);
			default -> {
				Texts.send(sender, "war.admin.usage-console");
				yield true;
			}
		};
	}

	private boolean handle(Player player, String[] args) {
		if (args[0].equalsIgnoreCase("list") && args.length == 1) {
			InventoryManager inventory = new InventoryManager();
			inventory.warList(player);
			return true;
		}
		if (args[0].equalsIgnoreCase("admin")) {
			return handleAdmin(player, args);
		}
		if (args[0].equalsIgnoreCase("vote") && args.length == 2) {
			// The reminders' [Click to vote] runs this.
			War war = WarCommandHelper.parseWarId(args[1]).map(WarManager::getById).orElse(null);
			if (war == null || !war.isActive()) {
				Texts.send(player, "war.none-with-id", "id", args[1]);
				return true;
			}
			new InventoryManager().openAvailability(player, war);
			return true;
		}
		if (args[0].equalsIgnoreCase("installations") && args.length == 2) {
			// The installation warnings' [Choose installations] runs this.
			War war = WarCommandHelper.parseWarId(args[1]).map(WarManager::getById).orElse(null);
			if (war == null || !war.isActive()) {
				Texts.send(player, "war.none-with-id", "id", args[1]);
				return true;
			}
			Faction led = InstallationPickReminders.factionLedBy(war, Members.key(player));
			if (led == null) {
				Texts.send(player, "war.installations-leader-only");
				return true;
			}
			new InventoryManager().openInstallationPicks(player, war, led);
			return true;
		}
		if (args[0].equalsIgnoreCase("calls") && args.length == 1) {
			CallToArmsService.list(player);
			return true;
		}
		if (args[0].equalsIgnoreCase("call")) {
			return handleCall(player, args);
		}
		Texts.send(player, "war.unknown-subcommand");
		return true;
	}

	private boolean handleCall(Player player, String[] args) {
		boolean accept = args.length == 3 && args[1].equalsIgnoreCase("accept");
		boolean decline = args.length == 3 && args[1].equalsIgnoreCase("decline");
		if (!accept && !decline) {
			Texts.send(player, "war.call.usage");
			return true;
		}
		War war = WarCommandHelper.parseWarId(args[2]).map(WarManager::getById).orElse(null);
		if (war == null || !war.isActive()) {
			Texts.send(player, "war.none-with-id", "id", args[2]);
			return true;
		}
		if (accept) {
			CallToArmsService.accept(player, war);
		} else {
			CallToArmsService.decline(player, war);
		}
		return true;
	}

	private boolean handleAdmin(Player player, String[] rawArgs) {
		if (!Permissions.isAdmin(player)) {
			Texts.send(player, "common.no-permission");
			return true;
		}
		String[] args = StaffConfirm.gate(player, CMD, rawArgs, WarAdminRisks.describe(StaffConfirm.strip(rawArgs)));
		if (args == null) {
			return true;
		}
		if (args.length < 2) {
			Texts.send(player, "war.admin.usage");
			return true;
		}
		String subcommand = args[1].toLowerCase(java.util.Locale.ROOT);
		return switch (subcommand) {
			case "declare" -> handleDeclare(player, args);
			case "demand" -> handleDemand(player, args);
			case "goal" -> handleGoal(player, args);
			case "end" -> handleEnd(player, args);
			case "win" -> handleWin(player, args);
			case "status" -> handleStatus(player, args);
			case "path" -> handlePath(player, args);
			case "time" -> handleTime(player, args);
			case "schedule" -> handleSchedule(player, args);
			case "buildup" -> handleBuildup(player, args);
			case "devmode" -> handleDevmode(player, args);
			case "raid" -> handleRaid(player, args);
			case "reparations" -> handleReparations(player, args);
			case "truce" -> handleTruce(player, args);
			case "history" -> {
				WarHistoryAdmin.handle(player, args);
				yield true;
			}
			case "factions" -> handleFactions(player, args);
			case "forceinstallation" -> {
				WarForceInstallation.run(args, player.getName()).send(player);
				yield true;
			}
			case "losses" -> {
				WarArmyAdmin.losses(args, player.getName()).forEach(line -> line.send(player));
				yield true;
			}
			case "army" -> {
				WarArmyAdmin.army(args).forEach(line -> line.send(player));
				yield true;
			}
			case "wounds" -> {
				WarArmyAdmin.wounds(args, player.getName()).forEach(line -> line.send(player));
				yield true;
			}
			default -> {
				Texts.send(player, "war.admin.unknown-subcommand");
				yield true;
			}
		};
	}

	private static final Reply DECLARE_USAGE = Reply.of("war.admin.declare-usage");
	static final Reply GOAL_USAGE = Reply.of("war.admin.goal-usage");
	static final Reply DEMAND_USAGE = Reply.of("war.admin.demand-usage");

	/**
	 * A goal and its arguments read from {@code args[from]} on, as a declare request between
	 * {@code attacker} and {@code defender}. Null after telling the sender what is wrong.
	 */
	private static WarDeclareRequest parseGoal(CommandSender sender, String[] args, int from,
			Faction attacker, Faction defender, WarGoalType fallback, Reply usage) {
		WarGoalType goal = args.length > from ? WarGoalType.fromJson(args[from]) : fallback;
		if (goal == null) {
			if (args.length > from) {
				Texts.send(sender, "war.admin.unknown-goal", "goal", args[from]);
			}
			usage.send(sender);
			return null;
		}
		if (goal.isMovementOrigin()) {
			Texts.send(sender, "war.admin.movement-goal", "goal", goal.getDisplayName());
			return null;
		}
		int goalArgs = switch (goal) {
			case DE_JURE_ANNEX, SUBJUGATE, TRANSFER_SUBJECT, PILLAGE -> 1;
			case CHANGE_GOVERNMENT -> 2;
			default -> 0;
		};
		if (args.length > from + 1 + goalArgs) {
			usage.send(sender);
			return null;
		}
		String arg1 = args.length > from + 1 ? args[from + 1] : null;
		String arg2 = args.length > from + 2 ? args[from + 2] : null;
		String subjectFactionId = null;
		if (goal == WarGoalType.TRANSFER_SUBJECT && arg1 != null) {
			Faction subject = FactionManager.getByString(arg1);
			if (subject == null) {
				Texts.send(sender, "war.admin.unknown-subject", "id", arg1);
				return null;
			}
			subjectFactionId = subject.getId();
		}
		return new WarDeclareRequest(
				attacker,
				defender,
				goal,
				goal == WarGoalType.DE_JURE_ANNEX ? arg1 : null,
				subjectFactionId,
				goal == WarGoalType.SUBJUGATE ? arg1 : null,
				goal == WarGoalType.CHANGE_GOVERNMENT ? arg1 : null,
				goal == WarGoalType.CHANGE_GOVERNMENT ? arg2 : null,
				goal == WarGoalType.PILLAGE ? arg1 : null);
	}

	/**
	 * Declares a war between two factions as staff or from the console, through the same
	 * validation and announcements as the declare GUI.
	 */
	private boolean handleDeclare(CommandSender player, String[] args) {
		if (args.length < 4) {
			DECLARE_USAGE.send(player);
			return true;
		}
		Faction attacker = FactionManager.getByString(args[2]);
		Faction defender = FactionManager.getByString(args[3]);
		if (attacker == null || defender == null) {
			Texts.send(player, "war.admin.unknown-faction", "id", attacker == null ? args[2] : args[3]);
			return true;
		}
		WarDeclareRequest request = parseGoal(player, args, 4, attacker, defender, WarGoalType.WAR, DECLARE_USAGE);
		if (request == null) {
			return true;
		}
		WarGoalType goal = request.getGoal();
		War war = WarManager.declareWar(
				attacker,
				defender,
				goal,
				request.getTargetTitleId(),
				request.getSubjectFactionId(),
				request.getRelationTypeId(),
				request.getGovernmentLawId(),
				request.getLeadershipLawId(),
				request.getTargetSettlementId());
		if (war == null) {
			Reply error = WarManager.getLastDeclareError();
			(error != null ? error : Reply.of("war.declare.failed")).send(player);
			return true;
		}
		LogManager.war(
				"ADMIN_DECLARE warId=%d by=%s attacker=%s defender=%s goal=%s",
				war.getId(),
				player.getName(),
				attacker.getId(),
				defender.getId(),
				goal.toJson());
		Texts.send(player, war.isBuildupFrozen() ? "war.admin.declared-buildup"
						: war.getBattleDay() == null ? "war.admin.declared" : "war.admin.declared-battle-day",
				"id", war.getId(),
				"attacker", Texts.name(attacker.getName()),
				"defender", Texts.name(defender.getName()),
				"goal", goal.getDisplayName(),
				"day", war.isBuildupFrozen() ? war.getAvailability().getEarliestBattleDay() : war.getBattleDay());
		return true;
	}

	/**
	 * Sets a side's second demand as staff or from the console, as its leading nation would in the
	 * war's demands menu: the side leader demands it of the enemy side leader, under the same rules.
	 */
	private boolean handleDemand(CommandSender sender, String[] args) {
		if (args.length < 5) {
			DEMAND_USAGE.send(sender);
			return true;
		}
		War war = WarCommandHelper.parseWarId(args[2]).map(WarManager::getById).orElse(null);
		if (war == null || !war.isActive()) {
			Texts.send(sender, "war.admin.none-active");
			return true;
		}
		BelligerentRole role = WarCommandHelper.parseBelligerentRoleArg(args[3]);
		if (role == null) {
			Texts.send(sender, "war.admin.bad-side");
			return true;
		}
		boolean attackerSide = role == BelligerentRole.ATTACKER;
		Faction beneficiary = FactionManager.getByString(attackerSide ? war.getAttackerLeaderId() : war.getDefenderLeaderId());
		Faction target = FactionManager.getByString(attackerSide ? war.getDefenderLeaderId() : war.getAttackerLeaderId());
		if (beneficiary == null || target == null) {
			Texts.send(sender, "war.admin.no-leaders");
			return true;
		}
		Reply block = WarDemandRules.editBlock(war, beneficiary, attackerSide);
		if (block != null) {
			block.send(sender);
			return true;
		}
		WarDeclareRequest request = parseGoal(sender, args, 4, beneficiary, target, null, DEMAND_USAGE);
		if (request == null) {
			return true;
		}
		request = request.asDemand();
		WarValidationResult validation = WarDemandRules.validate(war, attackerSide, request);
		if (!validation.isValid()) {
			validation.getMessage().send(sender);
			return true;
		}
		WarDemand demand = WarDemand.fromRequest(request);
		war.setSecondDemand(attackerSide, demand);
		WarManager.persist(war);
		LogManager.war("ADMIN_DEMAND warId=%d by=%s side=%s goal=%s target=%s", war.getId(), sender.getName(),
				attackerSide ? "attacker" : "defender", demand.getGoal().toJson(), target.getId());
		Texts.send(sender, "war.admin.demand-set", "goal", Texts.name(demand.describeGoal()),
				"target", Texts.name(target.getName()), "faction", Texts.name(beneficiary.getName()));
		Player leader = Members.player(beneficiary.getLeader());
		if (leader != null && leader.isOnline()) {
			Texts.send(leader, "war.admin.demand-set-for-you", "id", war.getId(),
					"goal", Texts.name(demand.describeGoal()), "target", Texts.name(target.getName()));
		}
		return true;
	}

	/**
	 * Swaps a war's main goal as staff or from the console, before its first battle. The attacker
	 * leader demands it of the defender leader under the goal's own rules.
	 */
	private boolean handleGoal(CommandSender sender, String[] args) {
		if (args.length < 4) {
			GOAL_USAGE.send(sender);
			return true;
		}
		War war = WarCommandHelper.parseWarId(args[2]).map(WarManager::getById).orElse(null);
		if (war == null || !war.isActive()) {
			Texts.send(sender, "war.admin.none-active");
			return true;
		}
		Faction attacker = FactionManager.getByString(war.getAttackerLeaderId());
		Faction defender = FactionManager.getByString(war.getDefenderLeaderId());
		if (attacker == null || defender == null) {
			Texts.send(sender, "war.admin.no-leaders");
			return true;
		}
		WarDeclareRequest request = parseGoal(sender, args, 3, attacker, defender, null, GOAL_USAGE);
		if (request == null) {
			return true;
		}
		Reply refusal = WarGoalChangeService.change(war, request);
		if (refusal != null) {
			refusal.send(sender);
			return true;
		}
		LogManager.war("ADMIN_GOAL warId=%d by=%s goal=%s", war.getId(), sender.getName(), request.getGoal().toJson());
		Texts.send(sender, "war.admin.goal-set", "id", war.getId(),
				"goal", Texts.name(WarDemand.fromRequest(request).describeGoal()));
		return true;
	}

	private boolean handleEnd(Player player, String[] args) {
		if (args.length != 3) {
			Texts.send(player, "war.admin.end-usage");
			return true;
		}
		var warId = WarCommandHelper.parseWarId(args[2]);
		if (warId.isEmpty()) {
			Texts.send(player, "war.admin.bad-id");
			return true;
		}
		War w = WarManager.getById(warId.get());
		if (w == null) {
			Texts.send(player, "war.admin.none");
			return true;
		}
		WarManager.endWar(w);
		Texts.send(player, "war.admin.ended", "war", Texts.name(w.getName()));
		return true;
	}

	private boolean handleWin(Player player, String[] args) {
		if (args.length != 4) {
			Texts.send(player, "war.admin.win-usage");
			return true;
		}
		var warId = WarCommandHelper.parseWarId(args[2]);
		if (warId.isEmpty()) {
			Texts.send(player, "war.admin.bad-id");
			return true;
		}
		BelligerentRole winner = WarCommandHelper.parseBelligerentRoleArg(args[3]);
		if (winner == null) {
			Texts.send(player, "war.admin.bad-winner");
			return true;
		}
		War w = WarManager.getById(warId.get());
		if (w == null) {
			Texts.send(player, "war.admin.none");
			return true;
		}
		if (!w.isActive()) {
			Texts.send(player, "war.admin.not-active");
			return true;
		}
		WarEndReason reason = winner == BelligerentRole.ATTACKER
				? WarEndReason.ATTACKER_VICTORY
				: WarEndReason.DEFENDER_VICTORY;
		WarManager.endWar(w, reason);
		Texts.send(player, "war.admin.won", "id", w.getId(),
				"side", winner.name().toLowerCase(java.util.Locale.ROOT));
		return true;
	}

	/**
	 * Faction id lookup for staff minting war declare codes in Discord. Nothing links a
	 * Discord user to a faction, so the ids have to be read here and pasted there.
	 */
	private boolean handleFactions(Player player, String[] args) {
		if (args.length > 3) {
			Texts.send(player, "war.admin.factions-usage");
			return true;
		}
		String filter = args.length == 3 ? args[2].toLowerCase(java.util.Locale.ROOT) : "";
		List<Faction> matches = new ArrayList<>();
		for (Faction faction : FactionManager.factions) {
			if (faction == null || faction.getId() == null) {
				continue;
			}
			String plainName = faction.getName() == null
					? ""
					: Formatter.formatId(faction.getName());
			if (filter.isEmpty()
					|| faction.getId().toLowerCase(java.util.Locale.ROOT).contains(filter)
					|| plainName.toLowerCase(java.util.Locale.ROOT).contains(filter)) {
				matches.add(faction);
			}
		}
		if (matches.isEmpty()) {
			Texts.send(player, "war.admin.factions-none", "filter", filter.isEmpty() ? "-" : filter);
			return true;
		}
		Texts.send(player, "war.admin.factions-list", "count", matches.size());
		int shown = 0;
		for (Faction faction : matches) {
			if (shown >= FACTION_LIST_LIMIT) {
				// There is no chat pager anywhere in the plugin, so the honest answer is to
				// stop and tell staff to narrow the filter.
				Texts.send(player, "war.admin.factions-more", "count", matches.size() - shown);
				break;
			}
			Texts.send(player, "war.admin.factions-line", "id", faction.getId(), "faction", Texts.name(faction.getName()));
			shown++;
		}
		return true;
	}

	private boolean handleStatus(Player player, String[] args) {
		if (args.length != 3) {
			Texts.send(player, "war.admin.status-usage");
			return true;
		}
		var warId = WarCommandHelper.parseWarId(args[2]);
		if (warId.isEmpty()) {
			Texts.send(player, "war.admin.bad-id");
			return true;
		}
		War w = WarManager.getById(warId.get());
		if (w == null) {
			Texts.send(player, "war.admin.none");
			return true;
		}
		for (String json : WarDebugFormatter.formatStatusLines(w)) {
			Texts.send(player, "war.admin.status", "json", json);
		}
		return true;
	}

	private boolean handlePath(Player player, String[] args) {
		if (args.length != 3) {
			Texts.send(player, "war.admin.path-usage");
			return true;
		}
		var warId = WarCommandHelper.parseWarId(args[2]);
		if (warId.isEmpty()) {
			Texts.send(player, "war.admin.bad-id");
			return true;
		}
		War w = WarManager.getById(warId.get());
		if (w == null) {
			Texts.send(player, "war.admin.none");
			return true;
		}
		if (!w.isActive()) {
			Texts.send(player, "war.admin.not-active");
			return true;
		}
		if (!WarManager.regenerateCampaign(w)) {
			Texts.send(player, "war.admin.path-failed");
			return true;
		}
		List<Integer> axis = w.getCampaignProvinces();
		Integer cursorProvince = null;
		if (axis != null && w.getCursorIndex() >= 0 && w.getCursorIndex() < axis.size()) {
			cursorProvince = axis.get(w.getCursorIndex());
		}
		String phase = w.getCampaignPhase() != null ? w.getCampaignPhase().toJson() : "invasion";
		Texts.send(player, "war.admin.path-done",
				"id", w.getId(),
				"objective", w.getObjectiveProvinceId(),
				"start", w.getCampaignStartProvinceId(),
				"length", axis == null ? 0 : axis.size(),
				"cursor", w.getCursorIndex() + (cursorProvince != null ? " (province " + cursorProvince + ")" : ""),
				"phase", phase,
				"attacker", w.getInitiativeAttacker(),
				"defender", w.getInitiativeDefender());
		for (String json : WarDebugFormatter.formatStatusLines(w)) {
			Texts.send(player, "war.admin.status", "json", json);
		}
		return true;
	}

	private boolean handleTime(Player player, String[] args) {
		if (args.length < 3) {
			Texts.send(player, "war.admin.time.usage");
			return true;
		}
		String subcommand = args[2].toLowerCase(java.util.Locale.ROOT);
		switch (subcommand) {
			case "status" -> {
				CampaignTimeCommandService.statusLines().forEach(line -> line.send(player));
			}
			case "reset" -> {
				CampaignTimeResult result = CampaignTimeCommandService.reset();
				result.message().send(player);
			}
			case "add" -> {
				if (args.length < 4) {
					Texts.send(player, "war.admin.time.usage-add");
					return true;
				}
				CampaignTimeResult result = CampaignTimeCommandService.add(
						Arrays.copyOfRange(args, 3, args.length));
				result.message().send(player);
			}
			case "remove" -> {
				if (args.length < 4) {
					Texts.send(player, "war.admin.time.usage-remove");
					return true;
				}
				CampaignTimeResult result = CampaignTimeCommandService.remove(
						Arrays.copyOfRange(args, 3, args.length));
				result.message().send(player);
			}
			case "skip-to-battle-day" -> {
				if (args.length < 4) {
					Texts.send(player, "war.admin.time.usage-skip");
					return true;
				}
				var warId = WarCommandHelper.parseWarId(args[3]);
				if (warId.isEmpty()) {
					Texts.send(player, "war.admin.bad-id");
					return true;
				}
				War war = WarManager.getById(warId.get());
				CampaignTimeResult result = CampaignTimeCommandService.skipToBattleDay(war);
				result.message().send(player);
			}
			default -> Texts.send(player, "war.admin.time.unknown-subcommand");
		}
		return true;
	}

	private boolean handleDevmode(Player player, String[] args) {
		if (args.length != 3) {
			Texts.send(player, "war.admin.devmode.usage");
			return true;
		}
		switch (args[2].toLowerCase(java.util.Locale.ROOT)) {
			case "on" -> {
				int filled = WarDevMode.setEnabled(true);
				if (filled > 0) {
					Texts.send(player, "war.admin.devmode.enabled-filled", "count", filled);
				} else {
					Texts.send(player, "war.admin.devmode.enabled");
				}
			}
			case "off" -> {
				int cleared = WarDevMode.setEnabled(false);
				if (cleared > 0) {
					Texts.send(player, "war.admin.devmode.disabled-cleared", "count", cleared);
				} else {
					Texts.send(player, "war.admin.devmode.disabled");
				}
			}
			case "status" -> Texts.send(player,
					WarDevMode.isEnabled() ? "war.admin.devmode.status-enabled" : "war.admin.devmode.status-disabled",
					"count", Cache.warDevmodePhantomCount);
			default -> Texts.send(player, "war.admin.devmode.usage");
		}
		return true;
	}

	private boolean handleRaid(Player player, String[] args) {
		if (args.length < 4 || !args[2].equalsIgnoreCase("resetquota")) {
			Texts.send(player, "war.admin.raid.usage");
			return true;
		}
		var warId = WarCommandHelper.parseWarId(args[3]);
		if (warId.isEmpty()) {
			Texts.send(player, "war.admin.bad-id");
			return true;
		}
		War war = WarManager.getById(warId.get());
		if (war == null) {
			Texts.send(player, "war.admin.none");
			return true;
		}
		String sideArg = args.length >= 5 ? args[4] : "both";
		if (!WarCommandHelper.isValidCoalitionScope(sideArg)) {
			Texts.send(player, "war.admin.raid.bad-side");
			return true;
		}
		CampaignSideRole coalition = WarCommandHelper.parseCoalitionScope(sideArg);
		int cleared = CampaignRaidService.resetRaidQuota(war, coalition);
		String scope = coalition == null
				? "both sides"
				: (coalition == CampaignSideRole.AGGRESSOR ? "aggressor" : "defender");
		Texts.send(player, cleared == 1 ? "war.admin.raid.reset-one" : "war.admin.raid.reset",
				"id", war.getId(), "side", scope, "count", cleared);
		return true;
	}

	private boolean handleReparations(Player player, String[] args) {
		if (args.length < 4 || args.length > 6) {
			WarReparationsAdminService.USAGE.send(player);
			return true;
		}
		String percentArg = args.length >= 5 ? args[4] : null;
		String daysArg = args.length >= 6 ? args[5] : null;
		WarReparationsAdminService.ApplyResult result =
				WarReparationsAdminService.apply(args[2], args[3], percentArg, daysArg);
		result.message().send(player);
		return true;
	}

	private boolean handleTruce(Player player, String[] args) {
		String subcommand = args.length >= 3 ? args[2].toLowerCase(java.util.Locale.ROOT) : "";
		if (subcommand.equals("list") && args.length <= 4) {
			String factionId = args.length == 4 ? args[3] : null;
			List<TruceService.Truce> truces = TruceService.list(factionId);
			if (truces.isEmpty()) {
				if (factionId == null) {
					Texts.send(player, "war.admin.truce.none");
				} else {
					Texts.send(player, "war.admin.truce.none-for", "faction", factionName(factionId));
				}
				return true;
			}
			Texts.send(player, "war.admin.truce.list", "count", truces.size());
			for (TruceService.Truce truce : truces) {
				Texts.send(player, "war.admin.truce.line",
						"first", factionName(truce.firstId()), "second", factionName(truce.secondId()),
						"time", TruceService.formatRemaining(TruceService.remainingUntil(truce.until())),
						"id", truce.warId());
			}
			return true;
		}
		if (subcommand.equals("clear") && args.length == 5) {
			Component first = factionName(args[3]);
			Component second = factionName(args[4]);
			if (TruceService.clear(args[3], args[4])) {
				Texts.send(player, "war.admin.truce.cleared", "first", first, "second", second);
			} else {
				Texts.send(player, "war.admin.truce.not-found", "first", first, "second", second);
			}
			return true;
		}
		if (subcommand.equals("cooldowns") && args.length == 3) {
			List<TruceService.Cooldown> cooldowns = TruceService.listCooldowns();
			if (cooldowns.isEmpty()) {
				Texts.send(player, "war.admin.truce.cooldowns-none");
				return true;
			}
			Texts.send(player, "war.admin.truce.cooldowns", "count", cooldowns.size());
			for (TruceService.Cooldown cooldown : cooldowns) {
				Texts.send(player, "war.admin.truce.cooldown-line", "faction", factionName(cooldown.factionId()),
						"time", TruceService.formatRemaining(TruceService.remainingUntil(cooldown.until())),
						"id", cooldown.warId());
			}
			return true;
		}
		if (subcommand.equals("clearcooldown") && args.length == 4) {
			Component name = factionName(args[3]);
			if (TruceService.clearCivilWarCooldown(args[3])) {
				Texts.send(player, "war.admin.truce.cooldown-cleared", "faction", name);
			} else {
				Texts.send(player, "war.admin.truce.cooldown-not-found", "faction", name);
			}
			return true;
		}
		Texts.send(player, "war.admin.truce.usage");
		return true;
	}

	private static Component factionName(String factionId) {
		Faction faction = FactionManager.getByString(factionId);
		return Texts.name(faction != null && faction.getName() != null ? faction.getName() : factionId);
	}

	/** Battle tools that need a battle day, refused while a buildup war has none yet. */
	static final java.util.Set<String> BUILDUP_REFUSED = java.util.Set.of(
			"skipday", "sethour", "setscheduled", "battlecreate", "battlestart", "winbattle", "choice", "battlechoice",
			"defenderchoice", "pushchoice", "holdchoice");

	private static final Reply BUILDUP_USAGE = Reply.of("war.admin.buildup.usage");

	private boolean handleBuildup(CommandSender player, String[] args) {
		if (args.length < 4) {
			BUILDUP_USAGE.send(player);
			return true;
		}
		War w = WarCommandHelper.parseWarId(args[2]).map(WarManager::getById).orElse(null);
		if (w == null || !w.isActive()) {
			Texts.send(player, "war.admin.none-active");
			return true;
		}
		java.time.Instant now = CampaignClock.now();
		switch (args[3].toLowerCase(java.util.Locale.ROOT)) {
			case "status" -> {
				Texts.send(player, w.isBuildupFrozen() ? "war.admin.buildup.frozen" : "war.admin.buildup.not-frozen",
						"id", w.getId());
				Texts.send(player, "war.admin.buildup.days", "earliest", w.getAvailability().getEarliestBattleDay(),
						"next", w.getBattleDay() == null ? "none yet" : w.getBattleDay());
				return true;
			}
			case "end" -> {
				BuildupService.end(w, now);
				Texts.send(player, "war.admin.buildup.ended", "id", w.getId());
			}
			case "setday" -> {
				if (args.length < 5) {
					BUILDUP_USAGE.send(player);
					return true;
				}
				WarScheduleAdminResult result = WarScheduleAdminService.lockDay(w, args[4], now);
				result.message().send(player);
				if (!result.success()) {
					return true;
				}
			}
			case "earliest" -> {
				if (args.length < 5) {
					BUILDUP_USAGE.send(player);
					return true;
				}
				WarScheduleAdminResult result = WarScheduleAdminService.setEarliestDay(w, args[4], now);
				result.message().send(player);
				if (!result.success()) {
					return true;
				}
				Reply news = Reply.of("war.news.earliest-day", "id", w.getId(), "day", args[4].trim());
				for (String member : BattleSideMembers.collectEligibleMemberNames(w.getAttackers())) {
					WarNotices.send(member, news);
				}
				for (String member : BattleSideMembers.collectEligibleMemberNames(w.getDefenders())) {
					WarNotices.send(member, news);
				}
			}
			default -> {
				BUILDUP_USAGE.send(player);
				return true;
			}
		}
		WarManager.persist(w);
		return true;
	}

	private boolean handleSchedule(Player player, String[] args) {
		if (args.length < 4) {
			Texts.send(player, "war.admin.schedule.usage");
			return true;
		}
		var warId = WarCommandHelper.parseWarId(args[2]);
		if (warId.isEmpty()) {
			Texts.send(player, "war.admin.bad-id");
			return true;
		}
		War w = WarManager.getById(warId.get());
		if (w == null) {
			Texts.send(player, "war.admin.none");
			return true;
		}
		String subcommand = args[3].toLowerCase(java.util.Locale.ROOT);
		if (w.getBattleSchedulePhase() == BattleSchedulePhase.BUILDUP && BUILDUP_REFUSED.contains(subcommand)) {
			Texts.send(player, "war.admin.schedule.no-day-yet", "id", w.getId());
			return true;
		}
		WarScheduleAdminResult result = switch (subcommand) {
			case "availability" -> WarScheduleAdminService.availability(w, CampaignClock.now());
			case "skipday" -> WarScheduleAdminService.skipDay(w);
			case "lockday", "unlockday" -> {
				if (args.length < 5) {
					yield WarScheduleAdminResult.error(Reply.of("war.admin.schedule.usage-lockday", "subcommand", subcommand));
				}
				yield subcommand.equals("lockday")
						? WarScheduleAdminService.lockDay(w, args[4], CampaignClock.now())
						: WarScheduleAdminService.unlockDay(w, args[4]);
			}
			case "castvote" -> {
				if (args.length < 6) {
					yield WarScheduleAdminResult.error(Reply.of("war.admin.schedule.usage-castvote"));
				}
				int hour;
				try {
					hour = Integer.parseInt(args[5]);
				} catch (NumberFormatException e) {
					yield WarScheduleAdminResult.error(Reply.of("war.admin.schedule.bad-hour"));
				}
				yield WarScheduleAdminService.castVote(w, args[4], hour, args.length >= 7 ? args[6] : "both");
			}
			case "sethour" -> {
				if (args.length < 5) {
					yield WarScheduleAdminResult.error(Reply.of("war.admin.schedule.usage-sethour"));
				}
				int hour;
				try {
					hour = Integer.parseInt(args[4]);
				} catch (NumberFormatException e) {
					yield WarScheduleAdminResult.error(Reply.of("war.admin.schedule.bad-hour"));
				}
				yield WarScheduleAdminService.setHour(w, hour, args.length >= 6 ? args[5] : null, CampaignClock.now());
			}
			case "setscheduled" -> {
				if (args.length < 5) {
					yield WarScheduleAdminResult.error(Reply.of("war.admin.schedule.usage-setscheduled"));
				}
				yield WarScheduleAdminService.setScheduled(w, args[4]);
			}
			case "battlecreate" -> WarScheduleAdminService.battleCreate(w);
			case "battledelete" -> WarScheduleAdminService.battleDelete(w);
			case "battlestart" -> WarScheduleAdminService.battleStart(w);
			case "battlerestart", "battleabort", "battleend", "battlehold" -> WarScheduleAdminService.battleStaff(
					w, subcommand, args.length >= 5 ? args[4] : null, player.getName());
			case "winbattle" -> {
				if (args.length < 5) {
					yield WarScheduleAdminResult.error(Reply.of("war.admin.schedule.usage-winbattle"));
				}
				BelligerentRole winner = WarCommandHelper.parseBelligerentRoleArg(args[4]);
				if (winner == null) {
					yield WarScheduleAdminResult.error(Reply.of("war.admin.bad-winner"));
				}
				yield WarScheduleAdminService.winBattle(w, winner);
			}
			case "choice", "battlechoice", "defenderchoice", "pushchoice", "holdchoice" -> {
				if (args.length < 5) {
					yield WarScheduleAdminResult.error(Reply.of("war.admin.schedule.usage-choice"));
				}
				yield WarScheduleAdminService.battleChoice(w, args[4]);
			}
			default -> WarScheduleAdminResult.error(Reply.of("war.admin.schedule.unknown-subcommand"));
		};
		if (result.success()) {
			// A command that ended the war already deleted its file; saving it would bring it back.
			if (w.isActive()) {
				WarManager.persist(w);
			}
			result.message().send(player);
			result.details().forEach(line -> line.send(player));
			WarScheduleFeedbackFormatter.format(subcommand, w).forEach(line -> line.send(player));
		} else {
			result.message().send(player);
		}
		WarScheduleAdminService.devModeReminderLines().forEach(line -> line.send(player));
		return true;
	}
}
