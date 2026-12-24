package net.tfminecraft.simplefactions.managers;

import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.admin.StaffAdminCommand;
import net.tfminecraft.simplefactions.guild.MemberDepartures;
import net.tfminecraft.simplefactions.map.AdminLandService;
import net.tfminecraft.simplefactions.identity.Members;
import net.tfminecraft.simplefactions.economy.TreasuryActions;

import net.tfminecraft.simplefactions.espionage.EspionageCommands;
import net.tfminecraft.simplefactions.utils.BankAmount;
import net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages;
import net.tfminecraft.simplefactions.vehicles.maintenance.VehicleMaintenanceMessages;
import net.tfminecraft.simplefactions.vehicles.VehicleFactionCommands;
import java.util.Arrays;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;

import net.tfminecraft.simplefactions.army.ExpandResult;
import net.tfminecraft.simplefactions.army.Regiment;
import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.database.Database;
import net.tfminecraft.simplefactions.diplomacy.RelationType;
import net.tfminecraft.simplefactions.enums.Stance;
import net.tfminecraft.simplefactions.events.FactionCreateEvent;
import net.tfminecraft.simplefactions.events.FactionDeleteEvent;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.income.GuildBankGrant;
import net.tfminecraft.simplefactions.loaders.LawLoader;
import net.tfminecraft.simplefactions.loaders.RelationLoader;
import net.tfminecraft.simplefactions.loaders.TitleLoader;
import net.tfminecraft.simplefactions.map.provinces.Province;
import net.tfminecraft.simplefactions.objects.Bank;
import net.tfminecraft.simplefactions.objects.BankPlacementValidator;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.objects.Modifier;
import net.tfminecraft.simplefactions.rest.RestServer;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.installation.InstallationKind;
import net.tfminecraft.simplefactions.installation.handler.ConstructResult;
import net.tfminecraft.simplefactions.settlement.handler.CapitalResult;
import net.tfminecraft.simplefactions.settlement.handler.SettlementHandler;
import net.tfminecraft.simplefactions.tiers.Title;
import net.tfminecraft.simplefactions.tiers.admin.TitleAdminCommand;
import net.tfminecraft.simplefactions.utils.DisplayNameGate;
import net.tfminecraft.simplefactions.utils.DisplayNameGate.NameOperation;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.utils.Permissions;
import net.tfminecraft.simplefactions.utils.RandomRGB;
import net.tfminecraft.simplefactions.laws.Law;
import net.tfminecraft.simplefactions.laws.LawGroup;
import net.tfminecraft.simplefactions.enums.Rules;
import net.tfminecraft.simplefactions.enums.Terrain;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.tlibs.objects.api.subapi.StringFormatter;
import net.tfminecraft.simplefactions.vehicles.VehicleFactionCommands.VehicleCommandRoute;
import net.tfminecraft.simplefactions.mercenary.company.MercenaryCompany;
import net.tfminecraft.denareconomy.DenarEconomy;

public class CommandManager implements Listener, CommandExecutor{
	private Formatter format = new Formatter();
	/** Sent to a player acting without a ready character session. */
	public static final Reply NO_CHARACTER = Reply.of("common.no-character");
	public String cmd1 = "faction";
	public String cmd2 = "guild";
	
	@Override
	public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
		return net.tfminecraft.simplefactions.espionage.CommandIntelligence.execute(
				sender instanceof Player player ? player : null,
				() -> dispatchCommand(sender, cmd, label, args));
	}

	/** The arguments from {@code from} on, joined: character names can have spaces. */
	static String rest(String[] args, int from) {
		return String.join(" ", Arrays.copyOfRange(args, from, args.length));
	}

	private boolean dispatchCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (cmd.getName().equalsIgnoreCase(cmd1) && args.length >= 1 && args[0].equalsIgnoreCase("tradegraph"))
            return net.tfminecraft.simplefactions.guild.network.TradeGraphCommand.handle(sender, args);
        if (cmd.getName().equalsIgnoreCase(cmd1) && args.length >= 1 && args[0].equalsIgnoreCase("reloadespionage"))
            return EspionageCommands.reload(sender, args);
		// Staff fixes (and the quarantine) also work from the console.
		if(StaffAdminCommand.matches(cmd.getName(), args)) {
			return StaffAdminCommand.handle(sender, cmd.getName(), args);
		}
		if(cmd.getName().equalsIgnoreCase(cmd1) && args.length >= 1 && args[0].equalsIgnoreCase("addguildbank")) {
			return addGuildBank(sender, args);
		}
		// Title editing is staff-only and also works from the console.
		if(cmd.getName().equalsIgnoreCase(cmd1) && args.length >= 1 && args[0].equalsIgnoreCase(TitleAdminCommand.SUBCOMMAND)) {
			return TitleAdminCommand.handle(sender, args);
		}
		if(sender instanceof Player) {
			Player p = (Player) sender;
			if (cmd.getName().equalsIgnoreCase(cmd1) && args.length >= 1
					&& EspionageCommands.matches(args[0])) {
				return EspionageCommands.handle(p, args);
			}
			if (InviteCommands.handles(cmd.getName(), args)) {
				return InviteCommands.handle(p, cmd.getName(), args);
			}
			if (Members.key(p) != null && net.tfminecraft.simplefactions.guild.LeaderlessGuilds.handles(cmd.getName(), args)) {
				return net.tfminecraft.simplefactions.guild.LeaderlessGuilds.handle(p, args);
			}
			if (Members.key(p) != null && net.tfminecraft.simplefactions.guild.GuildAssignments.handles(cmd.getName(), args)) {
				return net.tfminecraft.simplefactions.guild.GuildAssignments.handle(p, args);
			}
			if((cmd.getName().equalsIgnoreCase(cmd1) || cmd.getName().equalsIgnoreCase(cmd2)) && args.length < 1) {
				Texts.send(p, "command.unknown");
				return true;
			}
			// Without a character the player is a stranger; only staff commands remain.
			if(Members.key(p) == null && !Permissions.isAdmin(sender)) {
				NO_CHARACTER.send(p);
				return true;
			}
			if(net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepVehicleCommands.handles(cmd.getName(), args)) {
				return net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepVehicleCommands.handle(p, cmd.getName(), args);
			}
			if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("create") && args.length == 2) {
				Faction f = FactionManager.getByMember(Members.key(p));
				if(f == null) {
					Texts.send(p, "guild.create.no-faction");
					return true;
				}
				if(f.isInGuild(Members.key(p))) {
					Texts.send(p, "guild.already-in-one");
					return true;
				}
				if(Members.is(p, f.getLeader())) {
					Texts.send(p, "guild.create.faction-leader");
					return true;
				}
				String id = Formatter.formatId(args[1]);
				if(FactionManager.guildExists(id)) {
					Texts.send(p, "guild.create.exists");
					return true;
				}
				if(DisplayNameGate.check(p, NameOperation.GUILD_CREATE, args[1])
						== DisplayNameGate.Result.NEEDS_CONFIRM) {
					return true;
				}
				Guild guild = new Guild(args[1], p, f, -1);
				f.getGuildHandler().addGuild(guild);
				Texts.send(p, "guild.create.done", "guild", Texts.name(guild.getName()));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("delete") && (args.length == 2 || args.length == 3)) {
				if(args.length == 3 && !args[2].equalsIgnoreCase("confirm")) {
					Texts.send(p, "guild.delete.usage");
					return true;
				}
				boolean confirmed = args.length == 3;
				String id = Formatter.formatId(args[1]);
				Guild guild = FactionManager.getGuildByString(id);
				if(guild == null) {
					Texts.send(p, "guild.unknown-id", "id", args[1]);
					return true;
				}
				if(!Members.is(p, guild.getLeader()) && !Permissions.isAdmin(sender)) {
					Texts.send(p, "guild.delete.not-leader");
					return true;
				}
				if(guild.isBase()) {
					Texts.send(p, "guild.delete.main-guild");
					return true;
				}
				double leftover = guild.getBank() != null ? guild.getBank().getWealth() : 0.0;
				// Administrators may remove an unsettled guild, but leaders must settle it first.
				if(!Permissions.isAdmin(sender)) {
					if(net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepGuildChanges.holdsVehicles(guild)) {
						Texts.send(p, "guild.delete.holds-vehicles");
						return true;
					}
					if(guild.isBankrupt()) {
						Texts.send(p, "guild.delete.bankrupt");
						return true;
					}
					if(!guild.getLoanHandler().getLoansTaken().isEmpty()) {
						Texts.send(p, "guild.delete.active-loans");
						return true;
					}
					if(leftover > 0 && !confirmed) {
						Texts.send(p, "guild.delete.warning", "guild", Texts.name(guild.getName()),
								"amount", Formatter.formatMoney(leftover));
						Texts.send(p, "guild.delete.confirm", "id", guild.getId());
						return true;
					}
				}
				if(leftover > 0) {
					boolean burned = false;
					if(net.tfminecraft.simplefactions.economy.EconomyRuntime.ready() || !Permissions.isAdmin(sender)) {
						if(!TreasuryActions.burn(p, "Guild disband forfeiture", java.util.Map.of(guild, leftover))) {
							return true;
						}
						burned = true;
					}
					logDisbandForfeiture("Guild", guild.getId(), guild.getName(), p, leftover, burned);
				}
				net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepGuildChanges.disbanded(guild);
				guild.getFaction().getGuildHandler().removeGuild(guild.getId());
				if(guild.getBank() != null) {
					BankManager.banks.remove(guild.getBank());
				}
				guild.getFaction().getProvinceHandler().revalidateClaims();
				for(String member : guild.getMembers()) {
					Player pl = Members.player(member);
					if(pl != null && !member.equals(guild.getLeader())) {
						Texts.send(pl, "guild.delete.yours");
						Texts.send(pl, "faction.joined-yours", "faction", Texts.name(guild.getFaction().getName()));
					}
					guild.getFaction().addMember(member);
				}
				Texts.send(p, "guild.delete.done", "guild", Texts.name(guild.getName()));
				if(leftover > 0) {
					Texts.send(p, "guild.delete.forfeited", "amount", Formatter.formatMoney(leftover));
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("dummyLeader") && args.length == 1) {
				Guild guild = FactionManager.getGuildByMember(Members.key(p));
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				if(guild == null) {
					Texts.send(p, "guild.not-in-one");
					return true;
				}
				guild.dummyLeader(p);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("dummify") && args.length == 1) {
				Guild guild = FactionManager.getGuildByMember(Members.key(p));
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				if(guild == null) {
					Texts.send(p, "guild.not-in-one");
					return true;
				}
				guild.dummify(p);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("menu") && args.length == 1) {
				Guild guild = FactionManager.getGuildByMember(Members.key(p));
				if(guild == null) {
					Texts.send(p, "guild.not-in-one");
					return true;
				}
				InventoryManager inv = new InventoryManager();
				inv.guildView(p, guild);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("list") && args.length == 1) {
				InventoryManager i = new InventoryManager();
				i.guildList(p);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("invite") && args.length >= 2) {
				Guild guild = FactionManager.getGuildByLeader(Members.key(p));
				if(guild == null) {
					Texts.send(p, "guild.not-a-leader");
					return true;
				}
				if(!guild.isLeader(p)) {
					Texts.send(p, "invite.guild.not-leader");
					return true;
				}
				if(guild.isBase()) {
					Texts.send(p, "invite.guild.main-guild");
					return true;
				}
				String invitee = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
				Player invited = Members.resolveOnline(p, invitee);
				if(invited == null) return true;
				if(invited.getUniqueId().equals(p.getUniqueId())) {
					Texts.send(p, "invite.self");
					return true;
				}
				String name = Members.key(invited);
				if(name == null) {
					Texts.send(p, "invite.no-character");
					return true;
				}
				if(guild.isInvited(name)) {
					Texts.send(p, "invite.already-invited");
					return true;
				}
				if(guild.isMember(name)) {
					Texts.send(p, "invite.already-a-member");
					return true;
				}
				Guild otherGuild = FactionManager.getGuildByMember(name);
				if(otherGuild != null) {
					if(!otherGuild.getFaction().equals(guild.getFaction())) {
						Texts.send(p, "invite.guild.in-other-faction", "guild", Texts.name(otherGuild.getName()));
						return true;
					}
					if(!otherGuild.isBase()) {
						Texts.send(p, "invite.guild.in-other-guild", "guild", Texts.name(otherGuild.getName()));
						return true;
					}
					if(otherGuild.isLeader(name)) {
						Texts.send(p, "invite.guild.leads-faction");
						return true;
					}
				}
				boolean inThisFaction = guild.getFaction().isMember(name)
						|| (otherGuild != null && otherGuild.getFaction().equals(guild.getFaction()));
				if(!inThisFaction && guild.getFaction().hasFactionRule(Rules.CLOSED_BORDERS) && !guild.getFaction().isLeader(Members.key(p))) {
					Texts.send(p, "invite.guild.closed-borders");
					return true;
				} 
				guild.invite(name);
				Texts.send(p, "invite.sent", "player", Members.display(name));
				Texts.send(invited, "invite.guild.received", "player", Members.name(p), "guild", Texts.name(guild.getName()));
				InviteCommands.buttons(cmd2, guild.getId()).send(invited);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("leave") && args.length == 1) {
				if(FactionManager.getGuildByMember(Members.key(p)) == null) {
					Texts.send(p, "guild.not-in-one");
					return true;
				}
				if(FactionManager.getGuildByLeader(Members.key(p)) != null) {
					Texts.send(p, "guild.leave.leader");
					return true;
				}
				Guild g = FactionManager.getGuildByMember(Members.key(p));
				if(g.isBase()) {
					Texts.send(p, "guild.leave.main-guild");
					return true;
				}
				// Leaving a guild keeps you in the faction, back in its main guild.
				MemberDepartures.leaveGuild(g, Members.key(p));
				Texts.send(p, "guild.leave.done", "guild", Texts.name(g.getName()),
						"faction", Texts.name(g.getFaction().getName()));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("kick") && args.length >= 2) {
				Guild guild = FactionManager.getGuildByLeader(Members.key(p));
				if(guild == null) {
					Texts.send(p, "guild.not-a-leader");
					return true;
				}
				if(guild.isBase()) {
					Texts.send(p, "guild.kick.main-guild");
					return true;
				}
				String kicked = Members.find(guild.getMembers(), rest(args, 1));
				if(kicked == null) {
					Texts.send(p, "member.not-a-member");
					return true;
				}
				if(kicked.equals(guild.getLeader())) {
					Texts.send(p, "member.kick-leader");
					return true;
				}
				// A guild leader can only remove someone from the guild; they stay in the faction's main guild.
				MemberDepartures.leaveGuild(guild, kicked);
				Texts.send(p, "member.kicked", "player", Members.display(kicked));
				Members.online(kicked).ifPresent(pl -> Texts.send(pl, "guild.kick.you", "leader", Members.name(p),
						"guild", Texts.name(guild.getName()), "faction", Texts.name(guild.getFaction().getName())));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("setbank") && args.length == 1) {
				if(FactionManager.getGuildByLeader(Members.key(p)) != null) {
					Guild g = FactionManager.getGuildByLeader(Members.key(p));
					Reply bankBlockReason = BankPlacementValidator.failureReasonForGuild(g, p.getLocation());
					if(bankBlockReason != null) {
						bankBlockReason.send(p);
						return true;
					}
					if(g.getBank() != null) {
						Bank bank = g.getBank();
						bank.setChunk(p.getLocation().getChunk());
						Texts.send(p, "bank.moved");
					} else {
						g.setBank(new Bank(g, 0, p.getLocation().getChunk()));
						Texts.send(p, "bank.established");
					}
					p.playSound(p, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 1f, 1f);
				} else {
					Texts.send(p, "bank.guild.place-not-leader");
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("deposit") && args.length == 2) {
				if(FactionManager.getGuildByMember(Members.key(p)) != null) {
					Guild g = FactionManager.getGuildByMember(Members.key(p));
					Bank b = g.getBank();
					if(b == null) {
						Texts.send(p, "bank.guild.none");
						return false;
					}
					if(!p.getLocation().getChunk().equals(g.getBank().getChunk())) {
						Texts.send(p, "bank.guild.deposit-too-far");
						return false;
					}
					Double parsed = BankAmount.parse(args[1]);
					if(parsed == null) {
						Texts.send(p, "bank.bad-amount");
						return false;
					}
					double amount = parsed;
					double pouch = TreasuryActions.pouch(p);
					if(pouch < amount) {
						Texts.send(p, "bank.pouch-too-poor");
						return false;
					}
					if (!TreasuryActions.bank(p, g, amount, true)) return false;
					pouch = TreasuryActions.pouch(p);
					Texts.send(p, "bank.report.header");
					Texts.send(p, "bank.report.deposited", "amount", amount);
					Texts.send(p, "bank.report.guild-balance", "amount", b.getWealth());
					Texts.send(p, "bank.report.pouch-balance", "amount", pouch);
					Texts.send(p, "bank.report.end");
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1f);
				} else {
					Texts.send(p, "bank.guild.deposit-no-guild");
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("withdraw") && args.length == 2) {
				// Only the guild's leader may take money out; members of the main guild would
				// otherwise be able to empty the faction treasury.
				if(FactionManager.getGuildByLeader(Members.key(p)) != null) {
					Guild g = FactionManager.getGuildByLeader(Members.key(p));
					Bank b = g.getBank();
					if(b == null) {
						Texts.send(p, "bank.guild.none");
						return false;
					}
					if(!p.getLocation().getChunk().equals(b.getChunk())) {
						Texts.send(p, "bank.guild.withdraw-too-far");
						return false;
					}
					Double parsed = BankAmount.parse(args[1]);
					if(parsed == null) {
						Texts.send(p, "bank.bad-amount");
						return false;
					}
					double amount = parsed;
					double pouch = TreasuryActions.pouch(p);
					if(b.getWealth() < amount) {
						Texts.send(p, "bank.guild.too-poor");
						return false;
					}
					if (!TreasuryActions.bank(p, g, amount, false)) return false;
					pouch = TreasuryActions.pouch(p);
					Texts.send(p, "bank.report.header");
					Texts.send(p, "bank.report.withdrew", "amount", amount);
					Texts.send(p, "bank.report.guild-balance", "amount", b.getWealth());
					Texts.send(p, "bank.report.pouch-balance", "amount", pouch);
					Texts.send(p, "bank.report.end");
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1f);
				} else {
					Texts.send(p, "bank.guild.withdraw-not-leader");
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("setcapital") && (args.length == 1 || args.length == 2)) {
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				Guild g = FactionManager.getGuildByLeader(Members.key(p));
				if(g == null) {
					Texts.send(p, "settlement.capital.guild-not-leader");
					return true;
				}
				int claim = RestServer.getProvince(p);
				if(claim == -2) {
					Texts.send(p, "common.province-unresolved");
					return true;
				}
				if(claim == 0) {
					Texts.send(p, "common.no-province");
					return true;
				}
				String name = args.length == 2 ? args[1] : null;
				SettlementHandler settlements = g.getFaction().getSettlementHandler();
				boolean renaming = name != null && g.getCapital() == claim
						&& !settlements.requiresFoundingName(claim);
				if(name != null && (renaming || settlements.requiresFoundingName(claim))
						&& DisplayNameGate.check(p, NameOperation.SETTLEMENT_FOUND, name)
						== DisplayNameGate.Result.NEEDS_CONFIRM) {
					return true;
				}
				if(renaming) {
					CapitalResult rename = settlements.renameGuildCapital(g, claim, name, false);
					rename.getMessage().send(p);
					if(rename.isSuccess()) {
						p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
					}
					return true;
				}
				if(!tryClaimForCapital(p, g.getFaction(), claim)) {
					return true;
				}
				CapitalResult result = g.getFaction().getSettlementHandler()
						.resolveGuildCapital(p, g, claim, name);
				result.getMessage().send(p);
				if(result.isSuccess()) {
					g.setCapital(claim);
					p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("setbanner") && args.length == 1) {
				Guild g = FactionManager.getGuildByLeader(Members.key(p));
				if(g == null) {
					Texts.send(p, "guild.look.banner-not-leader");
					return true;
				}
				if(g.isBase()) {
					Texts.send(p, "guild.look.banner-main-guild");
					return true;
				}
				ItemStack i = new ItemStack(p.getInventory().getItemInMainHand());
				if(i == null || !i.getType().toString().contains("BANNER")) {
					Texts.send(p, "common.hold-banner");
					return true;
				}
				i.setAmount(1);
				g.setBanner(i);
				Texts.send(p, "guild.look.banner-set");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("setcolour") && args.length == 2) {
				Guild g = FactionManager.getGuildByLeader(Members.key(p));
				if(g == null) {
					Texts.send(p, "guild.look.colour-not-leader");
					return true;
				}
				if(g.isBase()) {
					Texts.send(p, "guild.look.colour-main-guild");
					return true;
				}
				String rgb = args[1];
				int result = FactionManager.validateRGB(rgb);
				if(result == 1) {
					Texts.send(p, "common.colour-format");
				} else if(result == 2) {
					Texts.send(p, "common.colour-not-a-number");
				} else if(result == 3) {
					Texts.send(p, "common.colour-out-of-range");
				} else if(result == 4) {
					Texts.send(p, "common.colour-reserved");
				} else if(!RandomRGB.sameRGB(rgb, g.getRGB()) && !RandomRGB.isFree(rgb)) {
					Texts.send(p, "common.colour-taken");
				} else {
					g.setRGB(rgb);
					Texts.send(p, "guild.look.colour-set", "colour", rgb);
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("setleader") && args.length >= 2) {
				Guild g = FactionManager.getGuildByMember(Members.key(p));
				if(g == null) {
					Texts.send(p, "guild.leader.no-guild");
					return true;
				}
				if(!Members.is(p, g.getLeader())) {
					Texts.send(p, "member.set-leader-not-leader");
					return true;
				}
				String heir = Members.find(g.getMembers(), rest(args, 1));
				if(heir == null) {
					Texts.send(p, "member.not-in-guild");
					return true;
				}
				if(heir.equals(g.getLeader())) {
					Texts.send(p, "member.already-leader");
					return true;
				}
				g.setLeader(heir);
				for(Player pl : Bukkit.getOnlinePlayers()) {
					if(g.isMember(Members.key(pl))) {
						Texts.send(pl, "guild.leader.new", "player", Members.display(heir));
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("forceremovecapital") && args.length == 2) {
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Guild g = FactionManager.getGuildByString(args[1]);
				if(g == null) {
					Texts.send(p, "command.admin.unknown-guild", "id", args[1]);
					return true;
				}
				AdminLandService.forceRemoveCapital(g).forEach(line -> line.send(p));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("forcejoin") && args.length >= 3) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Guild g = FactionManager.getGuildByString(args[1]);
				if(g == null) Texts.send(p, "command.admin.unknown-guild", "id", args[1]);
				else StaffJoins.guild(g, rest(args, 2)).send(p);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("forceleader") && args.length >= 3) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Guild g = FactionManager.getGuildByString(args[1]);
				if(g == null) {
					Texts.send(p, "command.admin.unknown-guild", "id", args[1]);
					return true;
				}
				if(g.isBase()) {
					Texts.send(p, "command.admin.leader-main-guild");
					return true;
				}
				if(g.isLeaderless()) {
					// Any living member of the realm may fill an empty seat, even of a guild with no members.
					String member = Members.find(g.getFaction().getMembers(), rest(args, 2));
					if(member == null || !Members.info(member).map(net.tfminecraft.tlibs.character.CharacterInfo::alive).orElse(false)) {
						Texts.send(p, "command.admin.no-living-member", "faction", Texts.name(g.getFaction().getName()));
					} else if(FactionManager.getGuildByLeader(member) != null) {
						Texts.send(p, "command.admin.leads-other", "player", Members.display(member));
					} else {
						Reply failure = net.tfminecraft.simplefactions.guild.LeaderlessGuilds.fill(g, member);
						if(failure != null) failure.send(p);
						else Texts.send(p, "command.admin.now-leads", "player", Members.display(member), "guild", Texts.name(g.getName()));
					}
					return true;
				}
				String member = Members.find(g.getMembers(), rest(args, 2));
				if(member == null) {
					Texts.send(p, "command.admin.not-in-guild");
					return true;
				}
				if(g.isLeader(member)) {
					Texts.send(p, "command.admin.already-leader");
					return true;
				}
				g.setLeader(member);
				Texts.send(p, "command.admin.now-leads", "player", Members.display(member), "guild", Texts.name(g.getName()));
				for(Player pl : Bukkit.getOnlinePlayers()) {
					if(!pl.equals(p) && g.isMember(Members.key(pl))) {
						Texts.send(pl, "guild.leader.new", "player", Members.display(member));
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("rename") && args.length == 2) {
				Guild g = FactionManager.getGuildByLeader(Members.key(p));
				if(g == null) {
					Texts.send(p, "guild.look.rename-not-leader");
					return true;
				}
				if(DisplayNameGate.check(p, NameOperation.GUILD_RENAME, args[1])
						== DisplayNameGate.Result.NEEDS_CONFIRM) {
					return true;
				}
				Formatter format = new Formatter();
				g.setName(StringFormatter.formatHex(format.formatName(args[1])));
				Texts.send(p, "guild.look.renamed", "guild", Texts.name(g.getName()));
				return true;
			} 
			if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("create") && args.length == 2) {
				if(FactionManager.getByMember(Members.key(p)) != null) {
					Texts.send(p, "faction.create.already-have-one");
					return true;
				}
				if(DisplayNameGate.check(p, NameOperation.FACTION_CREATE, args[1])
						== DisplayNameGate.Result.NEEDS_CONFIRM) {
					return true;
				}
				if(Members.key(p) == null) {
					NO_CHARACTER.send(p);
					return true;
				}
				Faction f = new Faction(args[1], Members.key(p));
				FactionCreateEvent factionCreateEvent = new FactionCreateEvent(p, f);
				Bukkit.getPluginManager().callEvent(factionCreateEvent);
				if(!factionCreateEvent.isCancelled()) {
					FactionManager.addFaction(f);
					Texts.send(p, "faction.create.done", "faction", Texts.name(f.getName()));
					if(Cache.provincesEnabled) {
						Texts.send(p, "faction.create.next-step");
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("claim") && args.length == 1) {
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				if(FactionManager.getByLeader(Members.key(p)) != null) {
					Faction f = FactionManager.getByMember(Members.key(p));
					if(f.getProvinces().isEmpty()) {
						Texts.send(p, "land.claim.needs-capital");
						return true;
					}
					int claim = RestServer.getProvince(p);
					if(claim == -2) {
						Texts.send(p, "common.province-unresolved");
					} else {
						FactionManager.getMap().claim(p, f, claim, false);
					}
				} else {
					Texts.send(p, "land.claim.not-leader");
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("cede") && args.length == 1) {
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					Texts.send(p, "land.cede.not-leader");
					return true;
				}
				int province = RestServer.getProvince(p);
				if(province == -2) {
					Texts.send(p, "common.province-unresolved");
				} else {
					net.tfminecraft.simplefactions.map.CedeService.request(p, f, province);
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("construct")) {
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					Texts.send(p, "installation.construct-not-leader");
					return true;
				}
				if(args.length == 1) {
					Texts.send(p, "installation.usage-construct");
					return true;
				}
				InstallationKind kind = InstallationKind.fromCommand(args[1]);
				if(kind == null) {
					Texts.send(p, "installation.unknown-type-list");
					return true;
				}
				if(args.length == 2) {
					Texts.send(p, "installation.name-required", "kind", kind.getCommandName());
					return true;
				}
				int province = RestServer.getProvince(p);
				if(province == -2) {
					Texts.send(p, "common.province-unresolved");
					return true;
				}
				if(province == 0) {
					Texts.send(p, "common.no-province");
					return true;
				}
				String name = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
				ConstructResult result = f.getInstallationHandler().construct(
						kind,
						name,
						province,
						p.getLocation().getBlockX(),
						p.getLocation().getBlockZ());
				result.getMessage().send(p);
				if(result.isSuccess()) {
					p.playSound(p, Sound.BLOCK_ANVIL_USE, 1f, 1f);
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("deconstruct")) {
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					Texts.send(p, "installation.deconstruct-not-leader");
					return true;
				}
				InventoryManager inv = FactionManager.getInv();
				if(args.length == 1) {
					inv.installationsView(null, p, f, true);
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
					return true;
				}
				String id = args[1];
				var handler = f.getInstallationHandler();
				boolean exists = handler.getById(id) != null
						|| (handler.getPendingConstruction() != null
								&& handler.getPendingConstruction().getId().equalsIgnoreCase(id));
				if(!exists) {
					Texts.send(p, "installation.unknown-id", "id", id);
					return true;
				}
				inv.confirming.put(p, f);
				inv.installationConfirmFromCommand.put(p, true);
				inv.confirmView(p, f, "installation", id);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				return true;
			} else if (cmd.getName().equalsIgnoreCase(cmd1)
					&& args[0].equalsIgnoreCase("upgrade")) {
				if (!Cache.requireProvinces(p)) {
					return true;
				}
				Faction f = FactionManager.getByLeader(Members.key(p));
				if (f == null) {
					Texts.send(p, "installation.upgrade-not-leader");
					return true;
				}
				if (args.length < 2) {
					Texts.send(p, "installation.usage-upgrade");
					return true;
				}
				if (f.getInstallationHandler().getById(args[1]) == null) {
					Texts.send(p, "installation.unknown-id", "id", args[1]);
					return true;
				}
				InventoryManager inv = FactionManager.getInv();
				inv.confirming.put(p, f);
				inv.confirmView(p, f, "installation_upgrade", args[1]);
				p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("vehicle")) {
				if(VehicleCommandRoute.isDisable(args)) {
					net.tfminecraft.simplefactions.vehicles.VehicleFactionCommands.disarm(p);
					return true;
				}
				if(VehicleCommandRoute.isMaintenancePay(args)) {
					net.tfminecraft.simplefactions.vehicles.VehicleFactionCommands.armMaintenancePay(
							p, VehicleCommandRoute.maintenancePaymentSource(args));
					return true;
				}
				String transferId = net.tfminecraft.simplefactions.vehicles.VehicleFactionCommands.VehicleCommandRoute.transferInstallationId(args);
				if(transferId != null) {
					net.tfminecraft.simplefactions.vehicles.VehicleFactionCommands.armTransfer(
							p, transferId.isBlank() ? null : transferId);
					return true;
				}
				if(VehicleCommandRoute.isTake(args)) {
					net.tfminecraft.simplefactions.vehicles.VehicleFactionCommands.armTake(p);
					return true;
				}
				String handoverTarget = VehicleCommandRoute.handoverTarget(args);
				if(handoverTarget != null) {
					net.tfminecraft.simplefactions.vehicles.VehicleFactionCommands.armHandover(
							p, handoverTarget.isBlank() ? null : handoverTarget);
					return true;
				}
				String giveTarget = VehicleCommandRoute.giveTarget(args);
				if(giveTarget != null) {
					net.tfminecraft.simplefactions.vehicles.VehicleFactionCommands.armGive(
							p, giveTarget.isBlank() ? null : giveTarget);
					return true;
				}
				if(args.length >= 2 && args[1].equalsIgnoreCase("maintenance")) {
					net.tfminecraft.simplefactions.vehicles.maintenance.VehicleMaintenanceMessages.payUsage().send(p);
					return true;
				}
				net.tfminecraft.simplefactions.vehicles.maintenance.VehicleMaintenanceMessages.vehicleUsage().send(p);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("transfervehicle")) {
				String transferId = net.tfminecraft.simplefactions.vehicles.VehicleFactionCommands.VehicleCommandRoute.transferInstallationId(args);
				net.tfminecraft.simplefactions.vehicles.VehicleFactionCommands.armTransfer(
						p, transferId == null || transferId.isBlank() ? null : transferId);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("findvehicles")) {
				if(args.length != 2) {
					net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages.usage().send(p);
					return true;
				}
				if(args[1].equalsIgnoreCase("personal")) {
					net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages.sendPersonalVehicles(p);
					return true;
				}
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages.notLeader().send(p);
					return true;
				}
				if(args[1].equalsIgnoreCase("pool")) {
					net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages.sendPoolVehicles(p, f.getId());
					return true;
				}
				var handler = f.getInstallationHandler();
				Installation installation =
						net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages.resolveInstallation(
								handler, args[1].replaceFirst("(?i)^installation:", ""));
				if(installation == null) {
					net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages.unknownInstallation().send(p);
					return true;
				}
				net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages.sendInstallationVehicles(
						p, installation);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("unclaim") && (args.length == 1 || args.length == 2)) {
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				Faction f = null;
				if(args.length == 1) {
					if(FactionManager.getByLeader(Members.key(p)) != null) {
						f = FactionManager.getByMember(Members.key(p));
					} else {
						Texts.send(p, "land.unclaim.not-leader");
						return true;
					}
				} else if(args.length == 2) {
					if(!Permissions.isAdmin(sender)) {
						Texts.send(p, "common.no-permission");
						return true;
					}
					f = FactionManager.getByString(args[1]);
					if(f == null) {
						Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
						return true;
					}
				}
				int claim = RestServer.getProvince(p);
				if(claim == -2) {
					Texts.send(p, "common.province-unresolved");
				} else {
					FactionManager.getMap().unclaim(p, f, claim);
				}
				
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("forceclaim") && args.length == 2) {
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return true;
				}
				int claim = RestServer.getProvince(p);
				if(claim == -2) {
					Texts.send(p, "common.province-unresolved");
					return true;
				}
				AdminLandService.forceClaim(f, claim).forEach(line -> line.send(p));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("accept") && args.length == 1) {
				if(!RequestManager.hasRequest(p)) {
					if(!net.tfminecraft.simplefactions.war.core.CallToArmsService.answerOnly(p, true)) {
						Texts.send(p, "request.none-to-accept");
					}
					return true;
				}
				RequestManager.accept(p);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("decline") && args.length == 1) {
				if(!RequestManager.hasRequest(p)) {
					if(!net.tfminecraft.simplefactions.war.core.CallToArmsService.answerOnly(p, false)) {
						Texts.send(p, "request.none-to-decline");
					}
					return true;
				}
				RequestManager.decline(p);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setcolour") && args.length == 2) {
			    if(FactionManager.getByLeader(Members.key(p)) != null) {
			        String rgb = args[1];
			        int result = FactionManager.validateRGB(rgb);

			        Faction f = FactionManager.getByLeader(Members.key(p));
			        String old = f.getRGB();
			        if(result == 0 && !RandomRGB.sameRGB(rgb, old) && !RandomRGB.isFree(rgb)) {
			            Texts.send(p, "common.colour-taken");
			        } else if(result == 0) {
			            FactionManager.getMap().enqueue("nation", old);
			            f.setRGB(rgb);
			            FactionManager.getMap().enqueue("nation", f.getRGB());
			            Texts.send(p, "faction.look.colour-set", "colour", rgb);
			        } else if(result == 1) {
			            Texts.send(p, "common.colour-format");
			        } else if(result == 2) {
			            Texts.send(p, "common.colour-not-a-number");
			        } else if(result == 3) {
			            Texts.send(p, "common.colour-out-of-range");
			        } else if(result == 4) {
			            Texts.send(p, "common.colour-reserved");
			        }

			    } else {
			        Texts.send(p, "faction.look.colour-not-leader");
			    }
			    return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("delete") && (args.length == 2 || args.length == 3)) {
				if(args.length == 3 && !args[2].equalsIgnoreCase("confirm")) {
					Texts.send(p, "faction.delete.usage");
					return true;
				}
				boolean confirmed = args.length == 3;
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					Texts.send(p, "faction.delete.unknown");
					return true;
				}
				java.util.Map<Guild, Double> leftoverByGuild = collectFactionLeftoverBanks(f);
				double totalLeftover = 0.0;
				for(double amount : leftoverByGuild.values()) {
					totalLeftover += amount;
				}
				totalLeftover = Formatter.formatDouble(totalLeftover);
				if(!Permissions.isAdmin(sender)) {
					if(!f.getMembers().contains(Members.key(p))) {
						Texts.send(p, "faction.delete.not-yours");
						return true;
					}
					if(f.getOrCreateMainGuild().isBankrupt()) {
						Texts.send(p, "faction.delete.bankrupt");
						return true;
					}
					if(f.getOrCreateMainGuild().getLoanHandler().getLoansTaken().size() > 0) {
						Texts.send(p, "faction.delete.active-loans");
						return true;
					}
					if(!Members.is(p, f.getLeader())) {
						Texts.send(p, "faction.delete.not-leader");
						return true;
					}
					if(totalLeftover > 0 && !confirmed) {
						Texts.send(p, leftoverByGuild.size() > 1 ? "faction.delete.warning-banks" : "faction.delete.warning",
								"faction", Texts.name(f.getName()), "amount", Formatter.formatMoney(totalLeftover));
						Texts.send(p, "faction.delete.confirm", "id", f.getId());
						return true;
					}
				}
				if(totalLeftover > 0 && !Permissions.isAdmin(sender)
						&& !net.tfminecraft.simplefactions.economy.EconomyRuntime.ready()) {
					Texts.send(p, "treasury.not-ready");
					return true;
				}
				FactionDeleteEvent factionDeleteEvent = new FactionDeleteEvent(p, f);
				Bukkit.getPluginManager().callEvent(factionDeleteEvent);
				if(!factionDeleteEvent.isCancelled()) {
					if(totalLeftover > 0) {
						boolean burned = false;
						if(net.tfminecraft.simplefactions.economy.EconomyRuntime.ready() || !Permissions.isAdmin(sender)) {
							if(!TreasuryActions.burn(p, "Faction disband forfeiture", leftoverByGuild)) {
								return true;
							}
							burned = true;
						}
						logDisbandForfeiture("Faction", f.getId(), f.getName(), p, totalLeftover, burned);
					}
					FactionManager.deleteFaction(f);
					removeFactionBanks(f);
					for(Faction fac : FactionManager.factions) {
						if(fac.getRelations().containsKey(f.getId())) fac.getRelations().remove(f.getId());
					}
					Texts.send(p, "faction.delete.done", "faction", Texts.name(f.getName()));
					if(totalLeftover > 0) {
						Texts.send(p, "faction.delete.forfeited", "amount", Formatter.formatMoney(totalLeftover));
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("list") && args.length == 1) {
				InventoryManager i = new InventoryManager();
				i.factionList(p);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("menu") && args.length == 1) {
				Faction f = FactionManager.getByMember(Members.key(p));
				if(f == null) {
					Texts.send(p, "faction.not-in-one");
					return true;
				}
				InventoryManager i = new InventoryManager();
				i.factionView(p, f);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("kick") && args.length >= 2) {
				Faction f = FactionManager.getByMember(Members.key(p));
				if(f == null) {
					Texts.send(p, "faction.kick.no-faction");
					return true;
				}
				if(!Members.is(p, f.getLeader())) {
					Texts.send(p, "member.kick-not-leader");
					return true;
				}
				String kicked = Members.find(f.getMembers(), rest(args, 1));
				if(kicked != null && kicked.equals(f.getLeader())) {
					Texts.send(p, "member.kick-leader");
					return true;
				}
				if(kicked == null) {
					Texts.send(p, "member.not-a-member");
					return true;
				}
				Guild led = MemberDepartures.ledGuild(f, kicked);
				if(led != null) {
					Texts.send(p, "faction.kick.leads-guild", "player", Members.display(kicked),
							"guild", Texts.name(led.getName()));
					return true;
				}
				Guild left = f.isInGuild(kicked) ? MemberDepartures.guildOf(f, kicked) : null;
				MemberDepartures.leaveRealm(f, kicked, false);
				Texts.send(p, "member.kicked", "player", Members.display(kicked));
				Members.online(kicked).ifPresent(pl -> Texts.send(pl, "faction.kick.you", "leader", Members.name(p),
						"faction", Texts.name(f.getName())));
				if(left != null) {
					Members.online(left.getLeader()).ifPresent(gl -> Texts.send(gl, "faction.kick.from-your-guild",
							"leader", Members.name(p), "player", Members.display(kicked),
							"faction", Texts.name(f.getName()), "guild", Texts.name(left.getName())));
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setleader") && args.length >= 2) {
				Faction f = FactionManager.getByMember(Members.key(p));
				if(f == null) {
					Texts.send(p, "faction.leader.no-faction");
					return true;
				}
				if(!Members.is(p, f.getLeader())) {
					Texts.send(p, "member.set-leader-not-leader");
					return true;
				}
				if(f.getGovernment().hasLeaderElections()) {
					Texts.send(p, "faction.leader.democracy");
					return true;
				}
				String heir = Members.find(f.getMembers(), rest(args, 1));
				if(heir == null) {
					Texts.send(p, "faction.leader.not-a-member");
					return true;
				}
				if(heir.equals(f.getLeader())) {
					Texts.send(p, "member.already-leader");
					return true;
				}
				if(!f.canBecomeLeader(heir)) {
					Texts.send(p, "faction.leader.not-eligible");
					return true;
				}
				f.setLeader(heir);
				for(Player pl : Bukkit.getOnlinePlayers()) {
					if(f.getMembers().contains(Members.key(pl))) {
						Texts.send(pl, "faction.leader.new", "player", Members.display(heir));
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("invite") && args.length >= 2) {
				Faction f = FactionManager.getByMember(Members.key(p));
				if(f == null) {
					Texts.send(p, "invite.faction.no-faction");
					return true;
				}
				if(!Members.is(p, f.getLeader())) {
					Texts.send(p, "invite.faction.not-leader");
					return true;
				}
				Player invited = Members.resolveOnline(p,
						String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)));
				if(invited == null) {
					return true;
				}
				String name = Members.key(invited);
				if(name == null) {
					Texts.send(p, "invite.no-character");
					return true;
				}
				if(f.isMember(name)) {
					Texts.send(p, "invite.already-a-member");
					return true;
				}
				if(FactionManager.getByMember(name) != null) {
					Texts.send(p, "invite.faction.in-other-faction");
					return true;
				}
				if(f.getOrCreateMainGuild().getMembers().size() == Cache.maxMembers) {
					Texts.send(p, "invite.faction.full");
					return true;
				}
				f.invite(name);
				Texts.send(p, "invite.sent", "player", Members.display(name));
				Texts.send(invited, "invite.faction.received", "player", Members.name(p), "faction", Texts.name(f.getName()));
				InviteCommands.buttons(cmd1, f.getId()).send(invited);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("leave") && args.length == 1) {
				if(FactionManager.getByMember(Members.key(p)) == null) {
					Texts.send(p, "faction.not-in-one");
					return true;
				}
				if(FactionManager.getByLeader(Members.key(p)) != null) {
					Texts.send(p, "faction.leave.leader");
					return true;
				}
				Faction f = FactionManager.getByMember(Members.key(p));
				if(f.isInGuild(Members.key(p))) {
					Texts.send(p, "faction.leave.guild-first");
					return true;
				}
				MemberDepartures.leaveRealm(f, Members.key(p), true);
				Texts.send(p, "faction.leave.done", "faction", Texts.name(f.getName()));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("rename") && args.length == 2) {
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					Texts.send(p, "faction.look.rename-not-leader");
					return true;
				}
				if(DisplayNameGate.check(p, NameOperation.FACTION_RENAME, args[1])
						== DisplayNameGate.Result.NEEDS_CONFIRM) {
					return true;
				}
				Formatter format = new Formatter();
				f.setName(StringFormatter.formatHex(format.formatName(args[1])));
				FactionManager.getMap().enqueue("nation", f.getRGB());
				Texts.send(p, "faction.look.renamed", "faction", Texts.name(f.getName()));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setrulertitle") && args.length == 2) {
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					Texts.send(p, "faction.look.ruler-title-not-leader");
					return true;
				}
				String s = args[1].replace("_", " ");
				f.setRulerTitle(s);
				Texts.send(p, "faction.look.ruler-title-set", "title", Texts.name(f.getRulerTitle()));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setcapital") && (args.length == 1 || args.length == 2)) {
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					Texts.send(p, "settlement.capital.faction-not-leader");
					return true;
				}
				int claim = RestServer.getProvince(p);
				if(claim == -2) {
					Texts.send(p, "common.province-unresolved");
					return true;
				}
				if(claim == 0) {
					Texts.send(p, "common.no-province");
					return true;
				}
				if(args.length < 2 && f.getSettlementHandler().requiresFoundingName(claim)) {
					Texts.send(p, "settlement.capital.name-required");
					return true;
				}
				String name = args.length == 2 ? args[1] : null;
				boolean inCapital = f.hasCapital() && claim == f.getCapital()
						&& !f.getSettlementHandler().requiresFoundingName(claim);
				if(name != null && (inCapital || f.getSettlementHandler().requiresFoundingName(claim))
						&& DisplayNameGate.check(p, NameOperation.SETTLEMENT_FOUND, name)
						== DisplayNameGate.Result.NEEDS_CONFIRM) {
					return true;
				}
				if(!tryClaimForCapital(p, f, claim)) {
					return true;
				}
				CapitalResult result = f.getSettlementHandler().validateFactionCapital(p, claim, name);
				if(!result.isSuccess()) {
					result.getMessage().send(p);
					return true;
				}
				if(inCapital) {
					if(name == null) {
						Texts.send(p, "settlement.capital.already-set-rename");
						return true;
					}
					CapitalResult rename = f.getSettlementHandler().rename(claim, name, true);
					if(!rename.isSuccess()) {
						rename.getMessage().send(p);
						return true;
					}
					CapitalMovePrompt.begin(p, f, claim, name, true);
					return true;
				}
				if(f.hasCapital() && claim != f.getCapital()) {
					CapitalMovePrompt.begin(p, f, claim, name, false);
					return true;
				}
				CapitalMovePrompt.applyFactionCapitalMove(p, f, claim, name);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setrulingsystem") && args.length == 2) {
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					Texts.send(p, "faction.look.ruling-system-not-leader");
					return true;
				}
				String s = args[1].replace("_", " ");
				f.setGovernment(s);
				Texts.send(p, "faction.look.ruling-system-set", "system", Texts.name(f.getGovernmentString()));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setculture") && args.length == 2) {
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					Texts.send(p, "faction.look.culture-not-leader");
					return true;
				}
				String s = args[1].replace("_", " ");
				if(s.equalsIgnoreCase("<culture>")) {
					Texts.send(p, "faction.look.culture-placeholder");
					return true;
				}
				f.setCulture(s);
				Texts.send(p, "faction.look.culture-set", "culture", Texts.name(f.getCulture()));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setreligion") && args.length == 2) {
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					Texts.send(p, "faction.look.religion-not-leader");
					return true;
				}
				String s = args[1].replace("_", " ");
				if(s.equalsIgnoreCase("<religion>")) {
					Texts.send(p, "faction.look.religion-placeholder");
					return true;
				}
				f.setReligion(s);
				Texts.send(p, "faction.look.religion-set", "religion", Texts.name(f.getReligion()));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setbanner") && args.length == 1) {
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					Texts.send(p, "faction.look.banner-not-leader");
					return true;
				}
				ItemStack i = new ItemStack(p.getInventory().getItemInMainHand());
				if(i == null || !i.getType().toString().contains("BANNER")) {
					Texts.send(p, "common.hold-banner");
					return true;
				}
				i.setAmount(1);
				f.setBanner(i);
				Texts.send(p, "faction.look.banner-set");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setbank") && args.length == 1) {
				if(FactionManager.getByLeader(Members.key(p)) != null) {
					Faction f = FactionManager.getByMember(Members.key(p));
					Reply bankBlockReason = BankPlacementValidator.failureReasonForFaction(f, p.getLocation());
					if(bankBlockReason != null) {
						bankBlockReason.send(p);
						return true;
					}
					if(f.getBank() != null) {
						Bank bank = f.getBank();
						bank.setChunk(p.getLocation().getChunk());
						Texts.send(p, "bank.moved");
					} else {
						f.setBank(new Bank(f.getOrCreateMainGuild(), 0, p.getLocation().getChunk()));
						Texts.send(p, "bank.established");
					}
					p.playSound(p, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 1f, 1f);
				} else {
					Texts.send(p, "bank.faction.place-not-leader");
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("deposit") && args.length == 2) {
				if(FactionManager.getByMember(Members.key(p)) != null) {
					Faction f = FactionManager.getByMember(Members.key(p));
					Bank b = f.getBank();
					if(b == null) {
						Texts.send(p, "bank.faction.none");
						return false;
					}
					if(!p.getLocation().getChunk().equals(f.getBank().getChunk())) {
						Texts.send(p, "bank.faction.deposit-too-far");
						return false;
					}
					Double parsed = BankAmount.parse(args[1]);
					if(parsed == null) {
						Texts.send(p, "bank.bad-amount");
						return false;
					}
					double amount = parsed;
					double pouch = TreasuryActions.pouch(p);
					if(pouch < amount) {
						Texts.send(p, "bank.pouch-too-poor");
						return false;
					}
					if (!TreasuryActions.bank(p, f.getOrCreateMainGuild(), amount, true)) return false;
					pouch = TreasuryActions.pouch(p);
					Texts.send(p, "bank.report.header");
					Texts.send(p, "bank.report.deposited", "amount", amount);
					Texts.send(p, "bank.report.faction-balance", "amount", b.getWealth());
					Texts.send(p, "bank.report.pouch-balance", "amount", pouch);
					Texts.send(p, "bank.report.end");
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1f);
				} else {
					Texts.send(p, "bank.faction.deposit-no-faction");
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("withdraw") && args.length == 2) {
				if(FactionManager.getByLeader(Members.key(p)) != null) {
					Faction f = FactionManager.getByMember(Members.key(p));
					Bank b = f.getBank();
					if(b == null) {
						Texts.send(p, "bank.faction.none");
						return false;
					}
					if(!p.getLocation().getChunk().equals(b.getChunk())) {
						Texts.send(p, "bank.faction.withdraw-too-far");
						return false;
					}
					Double parsed = BankAmount.parse(args[1]);
					if(parsed == null) {
						Texts.send(p, "bank.bad-amount");
						return false;
					}
					double amount = parsed;
					double pouch = TreasuryActions.pouch(p);
					if(b.getWealth() < amount) {
						Texts.send(p, "bank.faction.too-poor");
						return false;
					}
					if (!TreasuryActions.bank(p, f.getOrCreateMainGuild(), amount, false)) return false;
					pouch = TreasuryActions.pouch(p);
					Texts.send(p, "bank.report.header");
					Texts.send(p, "bank.report.withdrew", "amount", amount);
					Texts.send(p, "bank.report.faction-balance", "amount", b.getWealth());
					Texts.send(p, "bank.report.pouch-balance", "amount", pouch);
					Texts.send(p, "bank.report.end");
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1f);
				} else {
					Texts.send(p, "bank.faction.withdraw-not-leader");
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("donate")) {
				return donateToGuild(p, args);
			}
			if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("addprestigemodifier") && args.length == 4) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return true;
				}
				String type = args[2];
				double amount;
				try {
					amount = Double.parseDouble(args[3]);
				} catch (NumberFormatException exception) {
					Texts.send(p, "command.admin.amount-not-finite");
					return false;
				}
				if (!Double.isFinite(amount)) {
					Texts.send(p, "command.admin.amount-not-finite");
					return false;
				}
				Modifier m = new Modifier(type, amount, true);
				f.addPersistentPrestigeModifier(m);
				f.updatePrestige();
				Texts.send(p, "command.admin.prestige-changed");
				return true;
			} /*else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("addwealthmodifier") && args.length == 4) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					p.sendMessage("§a[SimpleFactions]§c Error! Faction not found!");
					return true;
				}
				String type = args[2];
				Double amount = Double.parseDouble(args[3]);
				Modifier m = new Modifier(type, amount);
				f.addPersistentWealthModifier(m);
				f.updateWealth();
				p.sendMessage("§aFaction wealth changed!");
				return true;
			} 
			else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("loadall") && args.length == 1) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Database db = new Database();
				db.loadFactions();
				p.sendMessage("§a[SimpleFactions] §eLoading factions...");
				return true;
			}
			*/
			else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("forcedelete") && args.length == 2) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return true;
				}
				java.util.Map<Guild, Double> leftoverByGuild = collectFactionLeftoverBanks(f);
				double totalLeftover = 0.0;
				for(double amount : leftoverByGuild.values()) {
					totalLeftover += amount;
				}
				totalLeftover = Formatter.formatDouble(totalLeftover);
				FactionDeleteEvent factionDeleteEvent = new FactionDeleteEvent(p, f);
				Bukkit.getPluginManager().callEvent(factionDeleteEvent);
				if(!factionDeleteEvent.isCancelled()) {
					if(totalLeftover > 0) {
						boolean burned = false;
						if(net.tfminecraft.simplefactions.economy.EconomyRuntime.ready()) {
							if(!TreasuryActions.burn(p, "Faction force-delete forfeiture", leftoverByGuild)) {
								return true;
							}
							burned = true;
						}
						logDisbandForfeiture("Faction", f.getId(), f.getName(), p, totalLeftover, burned);
					}
					FactionManager.deleteFaction(f);
					removeFactionBanks(f);
					Texts.send(p, "command.admin.faction-deleted", "faction", Texts.name(f.getName()));
				}
				return true;
			} else if (cmd.getName().equalsIgnoreCase(cmd1)
					&& args[0].equalsIgnoreCase("forceupgrade")) {
				if (!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				if (!Cache.requireProvinces(p)) {
					return true;
				}
				if (args.length < 3) {
					Texts.send(p, "command.admin.usage-force-upgrade");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if (f == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return true;
				}
				ConstructResult result = f.getInstallationHandler().upgradeInstant(args[2]);
				result.getMessage().send(p);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("forceconstruct")) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				if(args.length < 2) {
					Texts.send(p, "command.admin.usage-force-construct");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return true;
				}
				if(args.length < 3) {
					Texts.send(p, "command.admin.usage-force-construct");
					return true;
				}
				InstallationKind kind = InstallationKind.fromCommand(args[2]);
				if(kind == null) {
					Texts.send(p, "installation.unknown-type-list");
					return true;
				}
				if(args.length < 4) {
					Texts.send(p, "command.admin.force-construct-name", "faction", args[1], "kind", kind.getCommandName());
					return true;
				}
				int province = RestServer.getProvince(p);
				if(province == -2) {
					Texts.send(p, "common.province-unresolved");
					return true;
				}
				if(province == 0) {
					Texts.send(p, "common.no-province");
					return true;
				}
				String name = String.join(" ", Arrays.copyOfRange(args, 3, args.length));
				ConstructResult result = f.getInstallationHandler().constructInstant(
						kind,
						name,
						province,
						p.getLocation().getBlockX(),
						p.getLocation().getBlockZ());
				result.getMessage().send(p);
				if(result.isSuccess()) {
					p.playSound(p, Sound.BLOCK_ANVIL_USE, 1f, 1f);
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("forceregiment")) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				if(args.length < 4) {
					Texts.send(p, "command.admin.usage-force-regiment");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return true;
				}
				boolean give;
				if(args[2].equalsIgnoreCase("give")) {
					give = true;
				} else if(args[2].equalsIgnoreCase("take")) {
					give = false;
				} else {
					Texts.send(p, "command.admin.usage-force-regiment");
					return true;
				}
				String regimentId = args[3];
				int amount = 1;
				if(args.length >= 5) {
					try {
						amount = Integer.parseInt(args[4]);
					} catch (NumberFormatException e) {
						Texts.send(p, "command.admin.amount-not-whole");
						return true;
					}
					if(amount <= 0) {
						Texts.send(p, "command.admin.amount-not-whole");
						return true;
					}
				}
				int delta = give ? amount : -amount;
				ExpandResult result = f.getMilitary().adminAdjustSlots(regimentId, delta);
				if(!result.allowed()) {
					Texts.send(p, "command.admin.regiment-refused", "reason", result.reason());
					return true;
				}
				Regiment regiment = f.getMilitary().getRegiment(regimentId);
				String regimentName = regiment != null ? regiment.getName() : regimentId;
				Texts.send(p, give ? "command.admin.regiment-added" : "command.admin.regiment-removed",
						"slots", MercenaryCompany.slots(amount), "regiment", Texts.name(regimentName));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("forceleader") && args.length >= 3) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return true;
				}
				if(net.tfminecraft.simplefactions.guild.HeldRealms.isClosing(f)) {
					net.tfminecraft.simplefactions.guild.HeldRealms.CLOSING.send(p);
					return true;
				}
				String heir = Members.find(f.getMembers(), rest(args, 2));
				if(heir == null) {
					Texts.send(p, "command.admin.not-in-faction");
					return true;
				}
				if(heir.equals(f.getLeader())) {
					Texts.send(p, "command.admin.already-leader");
					return true;
				}
				if(!f.canBecomeLeader(heir)) {
					Texts.send(p, "command.admin.not-eligible");
					return true;
				}
				f.setLeader(heir);
				for(Player pl : Bukkit.getOnlinePlayers()) {
					if(f.getMembers().contains(Members.key(pl))) {
						Texts.send(pl, "faction.leader.new", "player", Members.display(heir));
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("forcejoin") && args.length == 3) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return true;
				}
				if(net.tfminecraft.simplefactions.guild.HeldRealms.isClosing(f)) {
					net.tfminecraft.simplefactions.guild.HeldRealms.CLOSING.send(p);
					return true;
				}
				String joiner = Members.findOnline(args[2]);
				if(joiner == null) {
					StaffJoins.noMatch(args[2]).send(p);
					return true;
				}
				if(f.getMembers().contains(joiner)) {
					Texts.send(p, "command.admin.already-in-it");
					return true;
				}
				if(FactionManager.getByMember(joiner) != null) {
					Texts.send(p, "command.admin.already-in-one");
					return true;
				}
				f.addMember(joiner);
				for(Player pl : Bukkit.getOnlinePlayers()) {
					if(f.getMembers().contains(Members.key(pl))) {
						Texts.send(pl, "faction.joined", "player", Members.display(joiner));
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("forcewithdraw") && args.length == 3) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return true;
				}
				Double parsed = BankAmount.parse(args[2]);
				if(parsed == null) {
					Texts.send(p, "command.admin.amount-not-money");
					return false;
				}
				double amount = parsed;
				Bank bank = f.getBank();
				if(bank == null) {
					Texts.send(p, "command.admin.withdraw-no-bank");
					return true;
				}

				if(bank.getWealth() < amount) {
					Texts.send(p, "command.admin.withdraw-too-poor");
					return true;
				}
                List<ItemStack> items = DenarEconomy.getMoneyManager().amountToItems(amount);
                if (!net.tfminecraft.simplefactions.economy.TreasuryPhysical.withdraw(p, f.getOrCreateMainGuild(), amount, items)) return false;
				Texts.send(p, "command.admin.withdrawn", "amount", amount, "faction", Texts.name(f.getName()));
				for(String s : f.getMembers()) {
					Player member = Members.player(s);
					if(member != null && member.isOnline()) {
						Texts.send(member, "bank.withdrawn-by-staff", "amount", amount);
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("refresh") && args.length == 1) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				for(Faction f : FactionManager.factions) {
					if(!f.getMembers().contains(f.getLeader())) {
						f.getMembers().add(f.getLeader());
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("delbank") && args.length == 2) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return true;
				}
				BankManager.banks.remove(f.getBank());
				f.setBank(null);
				Texts.send(p, "command.admin.bank-removed");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("startelection") && args.length == 2) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return true;
				}
				if(!f.getGovernment().hasElections()) {
					Texts.send(p, "command.admin.election-none");
					return true;
				}
				if(f.getGovernment().getElection().isActive()) {
					Texts.send(p, "command.admin.election-active");
					return true;
				}
				f.getGovernment().getElection().start();
				Texts.send(p, "command.admin.election-started", "faction", Texts.name(f.getName()));
				for(Player pl : Bukkit.getOnlinePlayers()) {
					if(f.getMembers().contains(Members.key(pl))) {
						Texts.send(pl, "election.started");
						pl.playSound(pl.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("endelection") && args.length == 2) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return true;
				}
				if(!f.getGovernment().getElection().isActive()) {
					Texts.send(p, "command.admin.election-not-active");
					return true;
				}
				f.getGovernment().getElection().end();
				Texts.send(p, "command.admin.election-ended", "faction", Texts.name(f.getName()));
				for(Player pl : Bukkit.getOnlinePlayers()) {
					if(f.getMembers().contains(Members.key(pl))) {
						Texts.send(pl, "election.ended");
						pl.playSound(pl.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.5f);
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("getglobalwealth") && args.length == 1) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				double globalWealth = format.formatDouble(FactionManager.getGlobalWealth()+FactionManager.getPouchWealth()+FactionManager.getBankWealth());
				Texts.send(p, "command.admin.wealth.rule");
				Texts.send(p, "command.admin.wealth.total", "amount", globalWealth);
				Texts.send(p, "command.admin.wealth.nodes", "amount", FactionManager.getGlobalNodeWealth());
				Texts.send(p, "command.admin.wealth.factions", "amount", FactionManager.getGlobalLiquidWealth());
				Texts.send(p, "command.admin.wealth.guilds", "amount", FactionManager.getGuildLiquidWealth());
				Texts.send(p, "command.admin.wealth.expansions", "amount", FactionManager.getGlobalGuildExpansions());
				Texts.send(p, "command.admin.wealth.pouches", "amount", FactionManager.getPouchWealth());
				Texts.send(p, "command.admin.wealth.banks", "amount", FactionManager.getBankWealth());
				Texts.send(p, "command.admin.wealth.node-share", "percent", Math.round((FactionManager.getGlobalNodeWealth()/globalWealth)*100));
				Texts.send(p, "command.admin.wealth.income", "amount", FactionManager.getTotalGuildIncome());
				Texts.send(p, "command.admin.wealth.rule");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("queueallnations") && args.length == 1) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				FactionManager.getMap().queueAllNations();
				Texts.send(p, "command.admin.nations-queued");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("fullregen") && args.length == 2) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				if(!args[1].equalsIgnoreCase("i_love_tfmc")) {
					Texts.send(p, "command.admin.regen-refused");
					return true;
				}
				FactionManager.getMap().fullRegen();
				Texts.send(p, "command.admin.regen-started");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("reloadtitles") && args.length == 1) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				try {
					SimpleFactions.reloadTitles();
					Texts.send(p, "command.admin.titles-reloaded");
				} catch (RuntimeException error) {
					Texts.send(p, "command.admin.titles-not-reloaded", "error", error.getMessage());
					Bukkit.getLogger().log(java.util.logging.Level.WARNING, "SimpleFactions title reload failed", error);
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("reloadconfigs") && args.length == 1) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				try {
					SimpleFactions.reloadConfigs();
					Texts.send(p, "command.admin.configs-reloaded");
					if (Texts.hasProblems()) {
						Texts.send(p, "common.admin.texts-problem");
					}
				} catch (RuntimeException error) {
					Texts.send(p, "command.admin.configs-not-reloaded", "error", error.getMessage());
					Bukkit.getLogger().log(java.util.logging.Level.WARNING, "SimpleFactions configuration reload failed", error);
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("destroytitle") && args.length == 2) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				Title title = TitleLoader.getById(args[1]);
				if(title == null){
					Texts.send(p, "command.admin.unknown-title");
					return false;
				}
				Faction owner = TitleManager.getOwner(title);
				if(owner == null){
					Texts.send(p, "command.admin.title-unowned");
					return false;
				}
				owner.removeTitle(title);
				Texts.send(p, "command.admin.title-destroyed", "title", Texts.name(title.getName()), "id", title.getId());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("granttitle") && args.length == 3) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				Faction reciever = FactionManager.getByString(args[1]);
				if(reciever == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return false;
				}
				Title title = TitleLoader.getById(args[2]);
				if(title == null){
					Texts.send(p, "command.admin.unknown-title");
					return false;
				}
				if(TitleManager.getOwner(title) != null){
					Texts.send(p, "command.admin.title-owned");
					return false;
				}
				reciever.addTitle(title);
				Texts.send(p, "command.admin.title-granted", "faction", Texts.name(reciever.getName()),
						"title", Texts.name(title.getName()), "id", title.getId());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("transfersubject") && args.length == 3) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Faction subject = FactionManager.getByString(args[1]);
				if(subject == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return false;
				}
				Faction recieving = FactionManager.getByString(args[2]);
				if(recieving == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[2]);
					return false;
				}
				String overlord = RelationManager.getOverlord(subject);
				if(overlord == null){
					Texts.send(p, "command.admin.not-a-subject", "faction", Texts.name(subject.getName()));
					return false;
				}
				if(recieving.getId().equalsIgnoreCase(overlord)){
					Texts.send(p, "command.admin.already-subject", "faction", Texts.name(subject.getName()),
							"overlord", Texts.name(recieving.getName()));
					return false;
				}
				if(RelationManager.isOnOverlordPath(recieving, subject)) {
					Texts.send(p, "command.admin.subject-loop");
					return false;
				}
				if(!recieving.canHaveVassals()) {
					Texts.send(p, "command.admin.subject-no-vassals", "faction", Texts.name(recieving.getName()));
					return false;
				}
				RelationManager.transferSubject(subject, recieving);
				Texts.send(p, "command.admin.subject-transferred");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setrelation") && args.length == 4) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Faction sending = FactionManager.getByString(args[1]);
				if(sending == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return false;
				}
				Faction recieving = FactionManager.getByString(args[2]);
				if(recieving == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[2]);
					return false;
				}
				RelationType type = RelationLoader.getType(args[3]);
				if(type == null) {
					Texts.send(p, "command.admin.unknown-relation", "id", args[3]);
					return false;
				}
				if(type.isTradeAgreement() || type.isTreaty()) {
					Texts.send(p, "command.admin.is-a-treaty");
					return false;
				}
				RelationManager.setRelation(p, type, recieving, sending, false);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("settreaty") && args.length == 4) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Faction sending = FactionManager.getByString(args[1]);
				if(sending == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return false;
				}
				Faction recieving = FactionManager.getByString(args[2]);
				if(recieving == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[2]);
					return false;
				}
				RelationType type = RelationLoader.getType(args[3]);
				if(type == null) {
					Texts.send(p, "command.admin.unknown-treaty", "id", args[3]);
					return false;
				}
				if(type.isTreaty()) {
					RelationManager.setTreatyRelationForced(type, recieving, sending);
					Texts.send(p, "relation.treaty.set", "relation", Texts.name(type.getName()));
					return true;
				}
				if(!type.isTradeAgreement()) {
					Texts.send(p, "command.admin.unknown-treaty", "id", args[3]);
					return false;
				}
				RelationManager.setTradeRelationForced(type, recieving, sending);
				Texts.send(p, "relation.treaty.set", "relation", Texts.name(type.getName()));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setpower") && args.length == 3) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Faction faction = FactionManager.getByString(args[1]);
				if(faction == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return false;
				}
				double amount;
				try {
					amount = Double.parseDouble(args[2]);
				} catch (NumberFormatException exception) {
					Texts.send(p, "command.admin.amount-not-finite");
					return false;
				}
				if (!Double.isFinite(amount)) {
					Texts.send(p, "command.admin.amount-not-finite");
					return false;
				}
				faction.getGovernment().setPower(amount);
				Texts.send(p, "command.admin.power-set", "faction", Texts.name(faction.getName()),
						"power", faction.getGovernment().getPower());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setlaw") && args.length == 4) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Faction faction = FactionManager.getByString(args[1]);
				if(faction == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return false;
				}
				LawGroup template = LawLoader.getByString(args[2]);
				if(template == null) {
					Texts.send(p, "command.admin.unknown-law-group", "group", args[2]);
					return false;
				}
				Law law = template.getLaw(args[3]);
				if(law == null) {
					Texts.send(p, "command.admin.unknown-law", "law", args[3], "group", args[2]);
					return false;
				}
				LawGroup factionGroup = faction.getLawHandler().getGroup(template.getId());
				if(factionGroup == null) {
					Texts.send(p, "command.admin.faction-lacks-law-group", "group", args[2]);
					return false;
				}
				faction.applyLaw(law, factionGroup);
				Texts.send(p, "command.admin.law-set", "faction", Texts.name(faction.getName()),
						"group", template.getId(), "law", law.getId());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setstance") && args.length == 3) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				Guild guild = FactionManager.getGuildByString(args[1]);
				if(guild == null) {
					Faction faction = FactionManager.getByString(args[1]);
					if(faction != null) {
						guild = faction.getOrCreateMainGuild();
					}
				}
				if(guild == null) {
					Texts.send(p, "command.admin.unknown-guild-or-faction", "id", args[1]);
					return false;
				}
				Stance stance;
				try {
					stance = Stance.valueOf(args[2].toUpperCase());
				} catch(IllegalArgumentException e) {
					Texts.send(p, "command.admin.bad-stance");
					return false;
				}
				guild.setStance(stance);
				new Database().saveFaction(guild.getFaction());
				Texts.send(p, "command.admin.stance-set", "guild", guild.getId(), "stance", stance.name().toLowerCase());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("usurp") && args.length == 3) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				Faction usurping = FactionManager.getByString(args[1]);
				if(usurping == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[1]);
					return false;
				}
				Faction losing = FactionManager.getByString(args[2]);
				if(losing == null) {
					Texts.send(p, "command.admin.unknown-faction", "id", args[2]);
					return false;
				}
				Title t = FactionManager.usurp(p, usurping, losing);
				if(t != null) Texts.send(p, "command.admin.title-usurped", "faction", Texts.name(usurping.getName()),
						"title", Texts.name(t.getName()));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("provincecap") && args.length == 1) {
				if(!Permissions.isAdmin(sender)) {
					Texts.send(p, "common.no-permission");
					return true;
				}
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				for(Faction f : FactionManager.factions) {
					f.provinceCap();
				}
				return true;
			}
			Texts.send(p, "command.unknown");
		}
		return false;
	}

	private boolean donateToGuild(Player p, String[] args) {
		if(args.length != 3) {
			Texts.send(p, "bank.donate.usage");
			return true;
		}
		Faction f = FactionManager.getByLeader(Members.key(p));
		if(f == null) {
			Texts.send(p, "bank.donate.not-leader");
			return true;
		}
		String guildId = Formatter.formatId(args[1]);
		final Guild target = FactionManager.getGuildByString(guildId);
		if(target == null) {
			Texts.send(p, "guild.unknown-id", "id", args[1]);
			return true;
		}
		if(target.getFaction() != f) {
			Texts.send(p, "guild.assign.not-yours", "guild", Texts.name(target.getName()));
			return true;
		}
		if(target.isBase()) {
			Texts.send(p, "bank.donate.main-guild");
			return true;
		}
		Bank factionBank = f.getBank();
		if(factionBank == null) {
			Texts.send(p, "bank.faction.none");
			return true;
		}
		Bank guildBank = target.getBank();
		if(guildBank == null) {
			Texts.send(p, "bank.donate.no-guild-bank", "guild", Texts.name(target.getName()));
			return true;
		}
		Double parsed = BankAmount.parse(args[2]);
		if(parsed == null) {
			Texts.send(p, "bank.bad-amount");
			return true;
		}
		double amount = parsed;
		if(factionBank.getWealth() < amount) {
			Texts.send(p, "bank.faction.too-poor");
			return true;
		}
		if(!net.tfminecraft.simplefactions.guild.income.FactionGuildDonation.donate(
				p, f.getOrCreateMainGuild(), target, amount)) {
			return true;
		}
		Texts.send(p, "bank.report.header");
		Texts.send(p, "bank.report.donated", "guild", Texts.name(target.getName()), "amount", Formatter.formatMoney(amount));
		Texts.send(p, "bank.report.faction-balance", "amount", Formatter.formatMoney(factionBank.getWealth()));
		Texts.send(p, "bank.report.guild-balance", "amount", Formatter.formatMoney(guildBank.getWealth()));
		Texts.send(p, "bank.report.end");
		p.playSound(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1f);
		String targetLeader = target.getLeader();
		if(targetLeader != null && !targetLeader.isBlank() && !Members.is(p, targetLeader)) {
			Members.online(targetLeader).ifPresent(online -> Texts.send(online, "bank.donate.received",
					"faction", Texts.name(f.getName()), "amount", Formatter.formatMoney(amount),
					"guild", Texts.name(target.getName())));
		}
		return true;
	}

	private static java.util.Map<Guild, Double> collectFactionLeftoverBanks(Faction f) {
		java.util.Map<Guild, Double> leftovers = new java.util.LinkedHashMap<>();
		if(f.getGuildHandler() != null) {
			for(Guild g : f.getGuildHandler().getGuilds()) {
				if(g != null && g.getBank() != null) {
					double wealth = g.getBank().getWealth();
					if(wealth > 0) {
						leftovers.put(g, wealth);
					}
				}
			}
		}
		if(leftovers.isEmpty() && f.getBank() != null && f.getBank().getWealth() > 0) {
			Guild main = f.getOrCreateMainGuild();
			if(main != null) {
				leftovers.put(main, f.getBank().getWealth());
			}
		}
		return leftovers;
	}

	private static void removeFactionBanks(Faction f) {
		if(f.getBank() != null) {
			BankManager.banks.remove(f.getBank());
		}
		if(f.getGuildHandler() != null) {
			for(Guild g : f.getGuildHandler().getGuilds()) {
				if(g != null && g.getBank() != null) {
					BankManager.banks.remove(g.getBank());
				}
			}
		}
	}

	private static void logDisbandForfeiture(String kind, String id, String name, Player actor, double amount, boolean burned) {
		SimpleFactions instance = SimpleFactions.getInstance();
		if(instance == null || instance.getLogger() == null) return;
		String actorName = actor == null ? "unknown" : actor.getName();
		String actorKey = actor == null ? null : Members.key(actor);
		String actorLabel = actorKey != null && !actorKey.equals(actorName)
				? actorName + " (" + actorKey + ")"
				: actorName;
		String outcome = burned ? "forfeited from bank." : "left unburned in ledger (economy offline).";
		instance.getLogger().info("[Disband] " + kind + " " + id + " (" + name + ") disbanded by "
				+ actorLabel + " with " + Formatter.formatMoney(amount) + "d " + outcome);
	}

	private boolean addGuildBank(CommandSender sender, String[] args) {
		if(!Permissions.isAdmin(sender)) {
			Texts.send(sender, "common.no-permission");
			return true;
		}
		if(args.length != 3) {
			Texts.send(sender, "command.admin.usage-add-guild-bank");
			return true;
		}
		Guild guild = FactionManager.getGuildByString(args[1]);
		if(guild == null) {
			Texts.send(sender, "command.admin.unknown-guild", "id", args[1]);
			return true;
		}
		Double amount = BankAmount.parse(args[2]);
		if(amount == null) {
			Texts.send(sender, "command.admin.usage-add-guild-bank");
			return true;
		}
		if(guild.getBank() == null) {
			Texts.send(sender, "command.admin.guild-has-no-bank");
			return true;
		}
		if(!GuildBankGrant.grant(guild, amount)) {
			Texts.send(sender, "command.admin.guild-has-no-bank");
			return true;
		}
		Texts.send(sender, "command.admin.guild-bank-added", "amount", Formatter.formatMoney(amount),
				"guild", Texts.name(guild.getName()), "balance", Formatter.formatMoney(guild.getBank().getWealth()));
		return true;
	}

	private boolean tryClaimForCapital(Player p, Faction f, int claim) {
		Faction owner = resolveProvinceOwner(claim);
		if(owner != null && !owner.getId().equalsIgnoreCase(f.getId())) {
			Texts.send(p, "land.claim.owned-by-other");
			return false;
		}
		if(!f.getProvinces().isEmpty() && !f.ownsProvince(claim)) {
			Texts.send(p, "settlement.not-yours");
			return false;
		}
		if(f.getProvinces().isEmpty() && !f.ownsProvince(claim)) {
			FactionManager.getMap().claimForCapital(p, f, claim, true);
		}
		return f.ownsProvince(claim);
	}

	private static Faction resolveProvinceOwner(int provinceId) {
		return FactionManager.getByProvince(provinceId);
	}

}
