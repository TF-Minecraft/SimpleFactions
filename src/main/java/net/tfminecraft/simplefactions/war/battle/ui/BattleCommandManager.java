package net.tfminecraft.simplefactions.war.battle.ui;

import net.tfminecraft.simplefactions.identity.Members;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.time.Instant;

import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.utils.StaffConfirm;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.war.battle.campaign.warband.BattleWarbandRetreatService.Messages;
import net.tfminecraft.simplefactions.war.battle.campaign.warband.BattleWarbandRetreatService;
import net.tfminecraft.simplefactions.war.battle.campaign.warband.BattleWarbandRetreatService.RetreatResult;
import net.tfminecraft.simplefactions.war.battle.campaign.CampaignBattleJoinService;
import net.tfminecraft.simplefactions.war.battle.campaign.warband.CampaignWarbandBattleService;
import net.tfminecraft.simplefactions.war.battle.campaign.warband.CampaignWarbandSignupService;
import net.tfminecraft.simplefactions.war.core.WarDevMode;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidWarbandService;
import net.tfminecraft.simplefactions.war.battle.engine.core.Battle;
import net.tfminecraft.simplefactions.war.battle.engine.capture.BattleCapturePoints;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSideSetupService;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleContestSetup;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleFactory;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleJoinService;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleManager;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattlePlacementValidator;
import net.tfminecraft.simplefactions.war.battle.engine.raid.BattleRaidSetup;
import net.tfminecraft.simplefactions.war.battle.engine.core.BattleSide;
import net.tfminecraft.simplefactions.war.battle.persistence.BattlePersistenceService;
import net.tfminecraft.simplefactions.war.battle.engine.capture.CapturePoint;
import net.tfminecraft.simplefactions.war.battle.enums.BattleType;
import net.tfminecraft.simplefactions.war.battle.warband.Warband;
import net.tfminecraft.simplefactions.war.battle.warband.WarbandManager;
import net.tfminecraft.simplefactions.war.battle.ui.BattlePermissions;
import net.tfminecraft.tlibs.feedback.Message;

public class BattleCommandManager implements CommandExecutor{
	public String cmd1 = "warband";
	public String cmd2 = "battle";
	
	@Override
	public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
		if(sender instanceof Player) {
			Player p = (Player) sender;
			if((cmd.getName().equalsIgnoreCase(cmd1) || cmd.getName().equalsIgnoreCase(cmd2)) && args.length < 1) {
				Texts.send(p, "battle.bad-command");
				return true;
			}
			if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("list") && args.length == 1
					&& BattlePermissions.isAdmin(sender)) {
				new BattleInventoryManager().battleList(p);
				return true;
			}
			if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("list") && args.length == 1) {
				Warband w = WarbandManager.getByPlayer(p);
				if(w == null) {
					Texts.send(p, "battle.list-no-warband");
					return true;
				}
				if (!w.isLeader(p)) {
					Texts.send(p, "battle.list-not-leader");
					return true;
				}
				BattleInventoryManager inv = new BattleInventoryManager();
				inv.battleList(p);
				return true;
			}
			if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("join") && args.length == 3) {
				Battle b = BattleManager.getByString(args[1]);
				if(b == null) {
					Texts.send(p, "battle.unknown");
					return true;
				}
				Reply joinError = BattleJoinService.join(p, b, args[2]);
				if (joinError != null) {
					joinError.send(p);
					return true;
				}
				Texts.send(p, "battle.joined", "side", args[2], "battle", b.getId());
				return true;
			}
			if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("stats")) {
				net.tfminecraft.simplefactions.war.stats.BattleStatsView.command(p, args);
				return true;
			}
			if(cmd.getName().equalsIgnoreCase(cmd2) && !BattlePermissions.isAdmin(sender)) {
				Texts.send(p, "common.no-permission");
				return true;
			}
			if(cmd.getName().equalsIgnoreCase(cmd2) && BattleStaffCommands.battle(p, args)) {
				return true;
			}
			if(cmd.getName().equalsIgnoreCase(cmd1) && BattleStaffCommands.warband(p, args)) {
				return true;
			}
			if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("create") && args.length == 2) {
				if (Members.session(p).filter(Members::isCurrent).isEmpty()) {
					Texts.send(p, "warband.no-character");
					return true;
				}
				boolean reserved = net.tfminecraft.simplefactions.managers.WarManager.getActive().stream()
						.map(war -> war.getActiveCampaignRaid()).filter(java.util.Objects::nonNull)
						.anyMatch(raid -> args[1].equalsIgnoreCase(CampaignRaidWarbandService.attackerWarbandId(raid))
								|| args[1].equalsIgnoreCase(CampaignRaidWarbandService.defenderWarbandId(raid)));
				if (reserved) {
					Texts.send(p, "warband.id-reserved");
					return true;
				}
				if(WarbandManager.getByMemberId(p.getUniqueId()) != null) {
					Texts.send(p, "warband.already-have-one");
					return true;
				}
				if (WarbandManager.getByString(args[1]) != null
						|| net.tfminecraft.simplefactions.war.battle.persistence.WarbandCharacters.isHeld(
								new java.io.File("plugins/SimpleFactions/Warbands", "warband_" + args[1] + ".json"))) {
					Texts.send(p, "warband.id-taken");
					return true;
				}
				Warband w = new Warband(args[1], p);
				WarDevMode.seedDummyMembersIfEnabled(w);
				WarbandManager.addWarband(w);
				BattlePersistenceService.persistWarband(w);
				Texts.send(p, "warband.created", "warband", w.getId());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("delete")
					&& StaffConfirm.strip(args).length == 2) {
				Warband w = WarbandManager.getByString(args[1]);
				if(w == null) {
					Texts.send(p, "warband.unknown");
					return true;
				}
				boolean asStaff = BattlePermissions.isAdmin(sender) && (w.isFaction() || !w.isLeader(p));
				if (asStaff
						&& StaffConfirm.gate(p, cmd1, args, "deletes " + w.getId() + " and drops all "
								+ w.getMemberCount() + " of its members" + (w.isFaction()
										? ", even though it is a campaign warband." : ".")) == null) {
					return true;
				}
				if(!BattlePermissions.isAdmin(sender)) {
					if (w.isFaction()) {
						Texts.send(p, "warband.delete-campaign");
						return true;
					}
					if (!w.hasMember(p)) {
						Texts.send(p, "warband.delete-not-member");
						return true;
					}
					if (!w.isLeader(p)) {
						Texts.send(p, "warband.delete-not-leader");
						return true;
					}
				}
				BattlePersistenceService.deleteWarband(w);
				Texts.send(p, asStaff ? "warband.admin.deleted" : "warband.deleted", "warband", w.getId());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("forcejoin") && args.length >= 3) {
				if(!BattlePermissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Warband w = WarbandManager.getByString(args[1]);
				Reply reply = w == null ? Reply.of("warband.admin.unknown")
						: net.tfminecraft.simplefactions.managers.StaffJoins.warband(w,
								String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length)));
				reply.send(p);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("toggleopen") && args.length == 1) {
				Warband w = WarbandManager.getByLeader(p);
				if(w == null) {
					Texts.send(p, "warband.open-not-leader");
					return true;
				}
				w.setLocked(!w.isLocked());
				if(w.isLocked()) {
					Texts.send(p, "warband.closed");
				} else {
					Texts.send(p, "warband.opened");
				}
				BattlePersistenceService.persistWarband(w);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("list") && args.length == 1) {
				BattleInventoryManager inv = new BattleInventoryManager();
				inv.warbandList(p);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("kick") && args.length == 2) {
				Warband w = WarbandManager.getByPlayer(p);
				if(w == null) {
					Texts.send(p, "warband.kick-no-warband");
					return true;
				}
				if (!w.isLeader(p)) {
					Texts.send(p, "warband.kick-not-leader");
					return true;
				}
				Player kickTarget = onlineTarget(args[1]);
				if (kickTarget != null && kickTarget.getUniqueId().equals(w.getLeaderId())) {
					Texts.send(p, "warband.kick-leader");
					return true;
				}
				if (kickTarget == null || !w.hasMember(kickTarget)) {
					Texts.send(p, "warband.kick-not-member");
					return true;
				}
				w.removePlayer(kickTarget);;
				BattlePersistenceService.persistWarband(w);
				Texts.send(p, "warband.kicked", "player", Members.name(kickTarget));
				Texts.send(kickTarget, "warband.you-were-kicked", "leader", Members.name(p), "warband", w.getId());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setleader") && args.length == 2) {
				Warband w = WarbandManager.getByPlayer(p);
				if(w == null) {
					Texts.send(p, "warband.leader-no-warband");
					return true;
				}
				if (!w.isLeader(p)) {
					Texts.send(p, "warband.leader-not-leader");
					return true;
				}
				Player newLeader = onlineTarget(args[1]);
				if (newLeader == null || !w.hasMember(newLeader)) {
					Texts.send(p, "warband.leader-not-member");
					return true;
				}
				if (newLeader.getUniqueId().equals(w.getLeaderId())) {
					Texts.send(p, "warband.leader-already");
					return true;
				}
				w.setLeader(newLeader);
				BattlePersistenceService.persistWarband(w);
				Message news = Texts.get("warband.new-leader", "player", Members.name(newLeader));
				for(Player pl : Bukkit.getOnlinePlayers()) {
					if (w.hasMember(pl)) {
						news.send(pl);
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("invite") && args.length == 2) {
				Warband w = WarbandManager.getByPlayer(p);
				if(w == null) {
					Texts.send(p, "warband.invite-no-warband");
					return true;
				}
				if (!w.isLeader(p)) {
					Texts.send(p, "warband.invite-not-leader");
					return true;
				}
				Player invitee = onlineTarget(args[1]);
				if (invitee == null) {
					Texts.send(p, "warband.invite-offline");
					return true;
				}
				if (w.hasMember(invitee)) {
					Texts.send(p, "warband.invite-member");
					return true;
				}
				w.invite(invitee);
				BattlePersistenceService.persistWarband(w);
				Texts.send(p, "warband.invited", "player", Members.name(invitee));
				Texts.send(invitee, "warband.you-are-invited", "leader", Members.name(p), "warband", w.getId());
				Texts.send(invitee, "warband.how-to-join", "warband", w.getId());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("join") && args.length == 2) {
				if(WarbandManager.getByMemberId(p.getUniqueId()) != null) {
					Texts.send(p, "warband.join.already-in-one");
					return true;
				}
				Warband w = WarbandManager.getByString(args[1]);
				if (w == null) {
					Texts.send(p, "warband.unknown");
					return true;
				}
				if (w.isLocked() && !w.isFaction()) {
					if (!w.isInvited(p)) {
						Texts.send(p, "warband.join.not-invited");
						return true;
					}
				}
				Faction playerFaction = FactionManager.getByMember(Members.key(p));
				if (w.isFaction()) {
					if (playerFaction == null) {
						Texts.send(p, "warband.join.no-faction");
						return true;
					}
				}
				Reply signupError = CampaignWarbandSignupService.signup(p, w, playerFaction);
				if (signupError != null) {
					signupError.send(p);
					return true;
				}
				Texts.send(p, "warband.joined", "warband", w.getId());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("leave") && args.length == 1) {
				Warband w = WarbandManager.getByPlayer(p);
				if(w == null) {
					Texts.send(p, "warband.not-in-one");
					return true;
				}
				if(WarbandManager.getByLeader(p) != null && !w.isFaction()) {
					Texts.send(p, "warband.leader-cannot-leave");
					return true;
				}
				CampaignWarbandBattleService.processLeave(p, w, true);
				Texts.send(p, "warband.left", "warband", w.getId());
				return true;
			} else if (cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("retreat") && args.length == 1) {
				Instant now = Instant.now();
				RetreatResult rejection = BattleWarbandRetreatService.retreatRejection(p, now);
				if (rejection != null) {
					Messages.messageForResult(rejection, p, now).send(p);
					return true;
				}
				Warband warband = WarbandManager.getByLeader(p);
				CampaignBattleJoinService.CampaignBattleContext ctx =
						CampaignBattleJoinService.findCampaignBattleForWarband(warband);
				Faction faction = FactionManager.getByMember(Members.key(p));
				FactionManager.inv.confirming.put(p, faction);
				FactionManager.inv.confirmBattleRetreatView(p, ctx.battle().getId());
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				return true;
			}
			if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("create") && args.length == 3) {
				if (BattleManager.hasManualBattle()) {
					Texts.send(p, "battle.admin.one-manual");
					return true;
				}
				if(BattleManager.getByString(args[2]) != null) {
					Texts.send(p, "battle.admin.id-taken");
					return true;
				}
				BattleType type = BattleType.fromJson(args[1]);
				if (type == null) {
					Texts.send(p, "battle.admin.bad-type");
					return true;
				}
				try {
					Battle b = BattleFactory.createBlank(type, args[2]);
					BattleManager.addBattle(b);
					BattlePersistenceService.persistBattle(b);
					Texts.send(p, "battle.admin.created", "battle", b.getId());
					BattleManager.currentBattle.put(p, b);
					BattleInventoryManager inv = new BattleInventoryManager();
					inv.battleView(p, b);
				} catch (IllegalArgumentException e) {
					Texts.send(p, "battle.admin.failed", "reason", e.getMessage());
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("edit") && args.length == 2) {
				if(BattleManager.getByString(args[1]) == null) {
					Texts.send(p, "battle.admin.unknown", "id", args[1]);
					return true;
				}
				Battle b = BattleManager.getByString(args[1]);
				BattleManager.currentBattle.put(p, b);
				BattleInventoryManager inv = new BattleInventoryManager();
				inv.battleView(p, b);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("delete") && args.length == 2) {
				Battle b = BattleManager.getByString(args[1]);
				if (b == null) {
					Texts.send(p, "battle.admin.unknown", "id", args[1]);
					return true;
				}
				if (b.getWarId() != null) {
					Texts.send(p, "battle.admin.delete-campaign", "war", b.getWarId());
					return true;
				}
				if (b.hasStarted()) {
					Texts.send(p, "battle.admin.delete-running");
					return true;
				}
				BattlePersistenceService.deleteManualBattle(b);
				BattleManager.clearEditorSessions(b);
				BattleManager.currentBattle.remove(p);
				BattleManager.currentSideEdit.remove(p);
				Texts.send(p, "battle.admin.deleted", "battle", b.getId());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("addside") && args.length == 3) {
				if(BattleManager.getByString(args[1]) == null) {
					Texts.send(p, "battle.admin.unknown", "id", args[1]);
					return true;
				}
				Battle b = BattleManager.getByString(args[1]);
				if(b.getSideById(args[2]) != null) {
					Texts.send(p, "battle.admin.side-taken");
					return true;
				}
				BattleSide s = new BattleSide(args[2], b.getLifeType(), b.getLives());
				b.addSide(s);
				BattlePersistenceService.persistBattle(b);
				Texts.send(p, "battle.admin.side-created", "side", s.getId());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("addpoint") && args.length == 3) {
				if(BattleManager.getByString(args[1]) == null) {
					Texts.send(p, "battle.admin.unknown", "id", args[1]);
					return true;
				}
				Battle b = BattleManager.getByString(args[1]);
				if(b.getSideById(args[2]) == null) {
					Texts.send(p, "battle.admin.side-unknown");
					return true;
				}
				if (!b.isCapturePointsEnabled()) {
					Texts.send(p, "battle.admin.points-off");
					return true;
				}
				CapturePoint point = BattleSideSetupService.addCapturePoint(
						b, b.getSideById(args[2]), p.getLocation());
				BattlePersistenceService.persistBattle(b);
				Texts.send(p, "battle.admin.point-created", "point", point.getId());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("addpoint") && args.length == 4) {
				Texts.send(p, "battle.admin.point-ids-gone");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("setlives") && args.length == 3) {
				if(BattleManager.getByString(args[1]) == null) {
					Texts.send(p, "battle.admin.unknown", "id", args[1]);
					return true;
				}
				Battle b = BattleManager.getByString(args[1]);
				if (b.getWarId() != null) {
					Texts.send(p, "battle.admin.lives-campaign", "battle", b.getId());
					return true;
				}
				Integer lives = parseInteger(p, args[2]);
				if (lives == null) return true;
				if (lives < 1) {
					Texts.send(p, "battle.admin.lives-too-few");
					return true;
				}
				b.setLives(lives);
				BattlePersistenceService.persistBattle(b);
				Texts.send(p, "battle.admin.lives-set", "lives", args[2]);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("setspawn") && args.length == 3) {
				if(BattleManager.getByString(args[1]) == null) {
					Texts.send(p, "battle.admin.unknown", "id", args[1]);
					return true;
				}
				Battle b = BattleManager.getByString(args[1]);
				if(b.getSideById(args[2]) == null) {
					Texts.send(p, "battle.admin.side-unknown");
					return true;
				}
				BattleSide s = b.getSideById(args[2]);
				BattleSideSetupService.setSpawn(b, s, p.getLocation());
				BattlePersistenceService.persistBattle(b);
				Texts.send(p, "battle.admin.spawn-set", "side", s.getId());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("setjail") && args.length == 3) {
				if(BattleManager.getByString(args[1]) == null) {
					Texts.send(p, "battle.admin.unknown", "id", args[1]);
					return true;
				}
				Battle b = BattleManager.getByString(args[1]);
				if(b.getSideById(args[2]) == null) {
					Texts.send(p, "battle.admin.side-unknown");
					return true;
				}
				BattleSide s = b.getSideById(args[2]);
				BattleSideSetupService.setJail(b, s, p.getLocation());
				BattlePersistenceService.persistBattle(b);
				Texts.send(p, "battle.admin.jail-set", "side", s.getId());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("setcontestmin") && args.length == 2) {
				Battle b = BattleManager.getByString(args[1]);
				if(b == null) {
					Texts.send(p, "battle.admin.unknown", "id", args[1]);
					return true;
				}
				warnIfNotSiege(p, b);
				BattleContestSetup.setContestMin(b, p.getLocation());
				BattlePersistenceService.persistBattle(b);
				Texts.send(p, "battle.admin.contest-min-set");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("setcontestmax") && args.length == 2) {
				Battle b = BattleManager.getByString(args[1]);
				if(b == null) {
					Texts.send(p, "battle.admin.unknown", "id", args[1]);
					return true;
				}
				warnIfNotSiege(p, b);
				BattleContestSetup.setContestMax(b, p.getLocation());
				BattlePersistenceService.persistBattle(b);
				Texts.send(p, "battle.admin.contest-max-set");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("setcontestduration") && args.length == 3) {
				Battle b = BattleManager.getByString(args[1]);
				if(b == null) {
					Texts.send(p, "battle.admin.unknown", "id", args[1]);
					return true;
				}
				warnIfNotSiege(p, b);
				Integer seconds = parseInteger(p, args[2]);
				if (seconds == null) return true;
				if (seconds < 1) {
					Texts.send(p, "battle.admin.contest-too-short");
					return true;
				}
				b.setContestDurationSeconds(seconds);
				BattlePersistenceService.persistBattle(b);
				Texts.send(p, "battle.admin.contest-duration-set", "seconds", seconds);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("setraidtarget") && args.length == 2) {
				Battle b = BattleManager.getByString(args[1]);
				if(b == null) {
					Texts.send(p, "battle.admin.unknown", "id", args[1]);
					return true;
				}
				warnIfNotRaid(p, b);
				BattleRaidSetup.setRaidTarget(b, p.getLocation());
				BattlePersistenceService.persistBattle(b);
				Texts.send(p, "battle.admin.raid-target-set");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("setdefenderlives") && args.length == 3) {
				Battle b = BattleManager.getByString(args[1]);
				if(b == null) {
					Texts.send(p, "battle.admin.unknown", "id", args[1]);
					return true;
				}
				warnIfNotRaid(p, b);
				Integer lives = parseInteger(p, args[2]);
				if (lives == null) return true;
				if (lives < 1) {
					Texts.send(p, "battle.admin.defender-lives-too-few");
					return true;
				}
				b.setDefenderLives(lives);
				BattlePersistenceService.persistBattle(b);
				Texts.send(p, "battle.admin.defender-lives-set", "lives", lives);
				return true;
			}
			Texts.send(p, "battle.bad-command");
		}
		return false;
	}

	private static Integer parseInteger(Player player, String value) {
		try {
			return Integer.valueOf(value);
		} catch (NumberFormatException invalid) {
			Texts.send(player, "battle.admin.bad-number");
			return null;
		}
	}

	/** An online player named by Minecraft or character name. */
	private static Player onlineTarget(String input) {
		return Members.player(Members.findOnline(input));
	}

	private void warnIfNotSiege(Player p, Battle b) {
		if (b.getBattleType() != BattleType.SIEGE) {
			Texts.send(p, "battle.admin.not-a-siege");
		}
	}

	private void warnIfNotRaid(Player p, Battle b) {
		if (b.getBattleType() != BattleType.RAID) {
			Texts.send(p, "battle.admin.not-a-raid");
		}
	}
}
