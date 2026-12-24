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
import net.tfminecraft.denareconomy.DenarEconomy;

public class CommandManager implements Listener, CommandExecutor{
	private Formatter format = new Formatter();
	/** Sent to a player acting without a ready character session. */
	public static final String NO_CHARACTER = "§cYou need to be playing a character to do that.";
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
				p.sendMessage("§a[SimpleFactions]§c Error with command format, use the gameplay guide for a list of commands");
				return true;
			}
			// Without a character the player is a stranger; only staff commands remain.
			if(Members.key(p) == null && !Permissions.isAdmin(sender)) {
				p.sendMessage(NO_CHARACTER);
				return true;
			}
			if(net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepVehicleCommands.handles(cmd.getName(), args)) {
				return net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepVehicleCommands.handle(p, cmd.getName(), args);
			}
			if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("create") && args.length == 2) {
				Faction f = FactionManager.getByMember(Members.key(p));
				if(f == null) {
					p.sendMessage("§cYou need to be in a faction to make a guild");
					return true;
				}
				if(f.isInGuild(Members.key(p))) {
					p.sendMessage("§cYou are already in a guild");
					return true;
				}
				if(Members.is(p, f.getLeader())) {
					p.sendMessage("§cYou are the leader of the faction");
					return true;
				}
				String id = Formatter.formatId(args[1]);
				if(FactionManager.guildExists(id)) {
					p.sendMessage("§cThis guild already exists");
					return true;
				}
				if(DisplayNameGate.check(p, NameOperation.GUILD_CREATE, args[1])
						== DisplayNameGate.Result.NEEDS_CONFIRM) {
					return true;
				}
				Guild guild = new Guild(args[1], p, f, -1);
				f.getGuildHandler().addGuild(guild);
				p.sendMessage("§aGuild "+guild.getName()+" §acreated!");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("delete") && (args.length == 2 || args.length == 3)) {
				if(args.length == 3 && !args[2].equalsIgnoreCase("confirm")) {
					p.sendMessage("§cUsage: §e/guild delete <guild id> [confirm]");
					return true;
				}
				boolean confirmed = args.length == 3;
				String id = Formatter.formatId(args[1]);
				Guild guild = FactionManager.getGuildByString(id);
				if(guild == null) {
					p.sendMessage("§cNo guild by the id "+args[1]);
					return true;
				}
				if(!Members.is(p, guild.getLeader()) && !Permissions.isAdmin(sender)) {
					p.sendMessage("§cYou are not the leader of this guild");
					return true;
				}
				if(guild.isBase()) {
					p.sendMessage("§cYou cannot delete the base guild of a faction");
					return true;
				}
				double leftover = guild.getBank() != null ? guild.getBank().getWealth() : 0.0;
				// Administrators may remove an unsettled guild, but leaders must settle it first.
				if(!Permissions.isAdmin(sender)) {
					if(net.tfminecraft.simplefactions.vehicles.upkeep.UpkeepGuildChanges.holdsVehicles(guild)) {
						p.sendMessage("§cCannot delete a guild that still keeps upkeep-only vehicles. Give them to members first"
								+ " with §e/guild vehicle upkeep give <member>§c, ask your faction leader to move them to the war"
								+ " pool or an installation (§e/faction vehicle transfer pool|<installation>§c), or ask staff.");
						return true;
					}
					if(guild.isBankrupt()) {
						p.sendMessage("§cCannot delete a guild that is in bankruptcy!");
						return true;
					}
					if(!guild.getLoanHandler().getLoansTaken().isEmpty()) {
						p.sendMessage("§cCannot delete a guild with active loans");
						return true;
					}
					if(leftover > 0 && !confirmed) {
						p.sendMessage("§cWarning: §e" + guild.getName() + " §cstill has §e"
								+ Formatter.formatMoney(leftover) + "d §cin its bank! Disbanding will permanently forfeit this balance.");
						p.sendMessage("§cRun §e/guild delete " + guild.getId() + " confirm §cto disband anyway.");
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
						pl.sendMessage("§cYour guild has been deleted!");
						pl.sendMessage("§aJoined "+guild.getFaction().getName());
					}
					guild.getFaction().addMember(member);
				}
				p.sendMessage("§cGuild "+guild.getName()+" §cdeleted!");
				if(leftover > 0) {
					p.sendMessage("§e" + Formatter.formatMoney(leftover) + "d §cwas forfeited from its bank.");
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("dummyLeader") && args.length == 1) {
				Guild guild = FactionManager.getGuildByMember(Members.key(p));
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§cYou do not have access to this command");
					return true;
				}
				if(guild == null) {
					p.sendMessage("§cYou are not in a guild");
					return true;
				}
				guild.dummyLeader(p);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("dummify") && args.length == 1) {
				Guild guild = FactionManager.getGuildByMember(Members.key(p));
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§cYou do not have access to this command");
					return true;
				}
				if(guild == null) {
					p.sendMessage("§cYou are not in a guild");
					return true;
				}
				guild.dummify(p);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("menu") && args.length == 1) {
				Guild guild = FactionManager.getGuildByMember(Members.key(p));
				if(guild == null) {
					p.sendMessage("§cYou are not in a guild");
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
					p.sendMessage("§cYou are not the leader of a guild");
					return true;
				}
				if(!guild.isLeader(p)) {
					p.sendMessage("§cOnly the guild leader can invite new members!");
					return true;
				}
				if(guild.isBase()) {
					p.sendMessage("§cThis is the base guild, use /faction invite instead");
					return true;
				}
				String invitee = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
				Player invited = Members.resolveOnline(p, invitee);
				if(invited == null) return true;
				if(invited.getUniqueId().equals(p.getUniqueId())) {
					p.sendMessage("§cCannot invite yourself");
					return true;
				}
				String name = Members.key(invited);
				if(name == null) {
					p.sendMessage("§cThat player has not chosen a character yet");
					return true;
				}
				if(guild.isInvited(name)) {
					p.sendMessage("§cPlayer is already invited");
					return true;
				}
				if(guild.isMember(name)) {
					p.sendMessage("§cPlayer is already a member");
					return true;
				}
				Guild otherGuild = FactionManager.getGuildByMember(name);
				if(otherGuild != null) {
					if(!otherGuild.getFaction().equals(guild.getFaction())) {
						p.sendMessage("§cPlayer is already in a guild ("+otherGuild.getName()+") in another faction");
						return true;
					}
					if(!otherGuild.isBase()) {
						p.sendMessage("§cPlayer is already in a guild ("+otherGuild.getName()+") in the same faction");
						return true;
					}
					if(otherGuild.isLeader(name)) {
						p.sendMessage("§cPlayer is the leader of the faction, cannot invite");
						return true;
					}
				}
				boolean inThisFaction = guild.getFaction().isMember(name)
						|| (otherGuild != null && otherGuild.getFaction().equals(guild.getFaction()));
				if(!inThisFaction && guild.getFaction().hasFactionRule(Rules.CLOSED_BORDERS) && !guild.getFaction().isLeader(Members.key(p))) {
					p.sendMessage("§cThe faction has closed borders, cannot invite members from outside the faction");
					return true;
				} 
				guild.invite(name);
				p.sendMessage("§aInvited "+Members.display(name));
				invited.sendMessage("§a"+Members.name(p)+" invited you to the guild "+guild.getName());
				invited.sendMessage(InviteCommands.buttons(cmd2, guild.getId(), guild.getName()));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("leave") && args.length == 1) {
				if(FactionManager.getGuildByMember(Members.key(p)) == null) {
					p.sendMessage("§cYou are not in a guild");
					return true;
				}
				if(FactionManager.getGuildByLeader(Members.key(p)) != null) {
					p.sendMessage("§cA leader cannot abandon their guild.");
					p.sendMessage("§cUse /guild delete first");
					return true;
				}
				Guild g = FactionManager.getGuildByMember(Members.key(p));
				if(g.isBase()) {
					p.sendMessage("§cYou are in the main guild of your faction. Use /faction leave to leave the faction.");
					return true;
				}
				// Leaving a guild keeps you in the faction, back in its main guild.
				MemberDepartures.leaveGuild(g, Members.key(p));
				p.sendMessage("§aLeft "+g.getName()+" §aand returned to the main guild of "+g.getFaction().getName());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("kick") && args.length >= 2) {
				Guild guild = FactionManager.getGuildByLeader(Members.key(p));
				if(guild == null) {
					p.sendMessage("§cYou are not the leader of a guild");
					return true;
				}
				if(guild.isBase()) {
					p.sendMessage("§cThis is the base guild, use /faction kick instead");
					return true;
				}
				String kicked = Members.find(guild.getMembers(), rest(args, 1));
				if(kicked == null) {
					p.sendMessage("§cPlayer is not a member");
					return true;
				}
				if(kicked.equals(guild.getLeader())) {
					p.sendMessage("§cYou cannot dismiss the leader!");
					return true;
				}
				// A guild leader can only remove someone from the guild; they stay in the faction's main guild.
				MemberDepartures.leaveGuild(guild, kicked);
				p.sendMessage("§aKicked "+Members.display(kicked));
				Members.online(kicked).ifPresent(pl -> pl.sendMessage("§a"+Members.name(p)+ " kicked you from "+guild.getName()
						+ "§a. You are back in the main guild of "+guild.getFaction().getName()));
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
						p.sendMessage("§aBank moved");
					} else {
						g.setBank(new Bank(g, 0, p.getLocation().getChunk()));
						p.sendMessage("§aBank established");
					}
					p.playSound(p, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 1f, 1f);
				} else {
					p.sendMessage("§cYou need to be a guild or faction leader to place the bank location");
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("deposit") && args.length == 2) {
				if(FactionManager.getGuildByMember(Members.key(p)) != null) {
					Guild g = FactionManager.getGuildByMember(Members.key(p));
					Bank b = g.getBank();
					if(b == null) {
						p.sendMessage("§cYour guild has not established a bank");
						return false;
					}
					if(!p.getLocation().getChunk().equals(g.getBank().getChunk())) {
						p.sendMessage("§cYou must be at your guild bank to deposit money");
						return false;
					}
					Double parsed = BankAmount.parse(args[1]);
					if(parsed == null) {
						p.sendMessage("§cEnter a positive amount in whole cents, such as 10 or 2.50");
						return false;
					}
					double amount = parsed;
					double pouch = TreasuryActions.pouch(p);
					if(pouch < amount) {
						p.sendMessage("§cNot enough funds");
						return false;
					}
					if (!TreasuryActions.bank(p, g, amount, true)) return false;
					pouch = TreasuryActions.pouch(p);
					p.sendMessage("§e============§6[Bank Report]§e==============");
					p.sendMessage(StringFormatter.formatHex("#6ab05aDeposited: #b39122"+amount+"#dbaf1dd"));
					p.sendMessage(StringFormatter.formatHex("#3ce8c9New Guild Balance: #b39122"+b.getWealth()+"#dbaf1dd"));
					p.sendMessage(StringFormatter.formatHex("#3ce8c9New Pouch Balance: #b39122"+pouch+"#dbaf1dd"));
					p.sendMessage("§e=====================================");
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1f);
				} else {
					p.sendMessage("§cYou need to be in a guild to deposit money into the guild bank");
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("withdraw") && args.length == 2) {
				// Only the guild's leader may take money out; members of the main guild would
				// otherwise be able to empty the faction treasury.
				if(FactionManager.getGuildByLeader(Members.key(p)) != null) {
					Guild g = FactionManager.getGuildByLeader(Members.key(p));
					Bank b = g.getBank();
					if(b == null) {
						p.sendMessage("§cYour guild has not established a bank");
						return false;
					}
					if(!p.getLocation().getChunk().equals(b.getChunk())) {
						p.sendMessage("§cYou must be at your guild bank to withdraw money");
						return false;
					}
					Double parsed = BankAmount.parse(args[1]);
					if(parsed == null) {
						p.sendMessage("§cEnter a positive amount in whole cents, such as 10 or 2.50");
						return false;
					}
					double amount = parsed;
					double pouch = TreasuryActions.pouch(p);
					if(b.getWealth() < amount) {
						p.sendMessage("§cNot enough funds in the guild bank");
						return false;
					}
					if (!TreasuryActions.bank(p, g, amount, false)) return false;
					pouch = TreasuryActions.pouch(p);
					p.sendMessage("§e============§6[Bank Report]§e==============");
					p.sendMessage(StringFormatter.formatHex("#6ab05aWithdrew: #b39122"+amount+"#dbaf1dd"));
					p.sendMessage(StringFormatter.formatHex("#3ce8c9New Guild Balance: #b39122"+b.getWealth()+"#dbaf1dd"));
					p.sendMessage(StringFormatter.formatHex("#3ce8c9New Pouch Balance: #b39122"+pouch+"#dbaf1dd"));
					p.sendMessage("§e=====================================");
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1f);
				} else {
					p.sendMessage("§cYou need to be a guild leader to withdraw from the guild bank");
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("setcapital") && (args.length == 1 || args.length == 2)) {
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				Guild g = FactionManager.getGuildByLeader(Members.key(p));
				if(g == null) {
					p.sendMessage("§cYou must be the leader of a guild to set the capital");
					return true;
				}
				int claim = RestServer.getProvince(p);
				if(claim == -2) {
					p.sendMessage("§a[SimpleFactions] §cError! could not resolve province");
					return true;
				}
				if(claim == 0) {
					p.sendMessage("§cThis location has no province!");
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
					p.sendMessage("§cYou must be the leader of a guild to change the banner!");
					return true;
				}
				if(g.isBase()) {
					p.sendMessage("§cYou cannot change the banner of the base guild!");
					p.sendMessage("§cUse §e/faction setbanner §cto change the faction banner");
					return true;
				}
				ItemStack i = new ItemStack(p.getInventory().getItemInMainHand());
				if(i == null || !i.getType().toString().contains("BANNER")) {
					p.sendMessage("§a[SimpleFactions]§c Error! You must be holding a banner in your main hand!");
					return true;
				}
				i.setAmount(1);
				g.setBanner(i);
				p.sendMessage("§aGuild banner changed!");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("setcolour") && args.length == 2) {
				Guild g = FactionManager.getGuildByLeader(Members.key(p));
				if(g == null) {
					p.sendMessage("§cYou must be the leader of a guild to change the colour!");
					return true;
				}
				if(g.isBase()) {
					p.sendMessage("§cYou cannot change the colour of the base guild!");
					p.sendMessage("§cUse §e/faction setcolour §cto change the faction colour");
					return true;
				}
				String rgb = args[1];
				int result = FactionManager.validateRGB(rgb);
				if(result == 1) {
					p.sendMessage("§cInvalid format. Use: R,G,B (e.g. 255,0,0)");
				} else if(result == 2) {
					p.sendMessage("§cRGB values must be numbers (e.g. 128,128,128)");
				} else if(result == 3) {
					p.sendMessage("§cEach RGB value must be between 0 and 255");
				} else if(result == 4) {
					p.sendMessage("§c0,0,0 is reserved for unclaimed land; pick another colour");
				} else if(!RandomRGB.sameRGB(rgb, g.getRGB()) && !RandomRGB.isFree(rgb)) {
					p.sendMessage("§cThat colour is already used");
				} else {
					g.setRGB(rgb);
					p.sendMessage("§aGuild colour updated to §f" + rgb);
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("setleader") && args.length >= 2) {
				Guild g = FactionManager.getGuildByMember(Members.key(p));
				if(g == null) {
					p.sendMessage("§cYou need to have a guild to change leader");
					return true;
				}
				if(!Members.is(p, g.getLeader())) {
					p.sendMessage("§cOnly the leader can set a new leader!");
					return true;
				}
				String heir = Members.find(g.getMembers(), rest(args, 1));
				if(heir == null) {
					p.sendMessage("§cPlayer is not in the guild");
					return true;
				}
				if(heir.equals(g.getLeader())) {
					p.sendMessage("§cPlayer is already the leader");
					return true;
				}
				g.setLeader(heir);
				for(Player pl : Bukkit.getOnlinePlayers()) {
					if(g.isMember(Members.key(pl))) {
						pl.sendMessage("§a"+Members.display(heir)+ " is the new guild leader!");
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("forceremovecapital") && args.length == 2) {
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Guild g = FactionManager.getGuildByString(args[1]);
				if(g == null) {
					p.sendMessage("§cNo guild by the id "+args[1]);
					return true;
				}
				AdminLandService.forceRemoveCapital(g).forEach(line -> line.send(p));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("forcejoin") && args.length >= 3) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Guild g = FactionManager.getGuildByString(args[1]);
				if(g == null) p.sendMessage("§cNo guild by the id "+args[1]);
				else StaffJoins.guild(g, rest(args, 2)).send(p);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("forceleader") && args.length >= 3) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Guild g = FactionManager.getGuildByString(args[1]);
				if(g == null) {
					p.sendMessage("§cNo guild by the id "+args[1]);
					return true;
				}
				if(g.isBase()) {
					p.sendMessage("§cThis is the base guild, use /faction forceleader instead");
					return true;
				}
				if(g.isLeaderless()) {
					// Any living member of the realm may fill an empty seat, even of a guild with no members.
					String member = Members.find(g.getFaction().getMembers(), rest(args, 2));
					if(member == null || !Members.info(member).map(net.tfminecraft.tlibs.character.CharacterInfo::alive).orElse(false)) {
						p.sendMessage("§cNo living member of "+g.getFaction().getName()+" §cby that name");
					} else if(FactionManager.getGuildByLeader(member) != null) {
						p.sendMessage("§c"+Members.display(member)+" already leads a guild");
					} else {
						Reply failure = net.tfminecraft.simplefactions.guild.LeaderlessGuilds.fill(g, member);
						if(failure != null) failure.send(p);
						else p.sendMessage("§a"+Members.display(member)+" now leads "+g.getName());
					}
					return true;
				}
				String member = Members.find(g.getMembers(), rest(args, 2));
				if(member == null) {
					p.sendMessage("§cPlayer is not in the guild");
					return true;
				}
				if(g.isLeader(member)) {
					p.sendMessage("§cPlayer is already the leader");
					return true;
				}
				g.setLeader(member);
				p.sendMessage("§a"+Members.display(member)+" now leads "+g.getName());
				for(Player pl : Bukkit.getOnlinePlayers()) {
					if(!pl.equals(p) && g.isMember(Members.key(pl))) {
						pl.sendMessage("§a"+Members.display(member)+ " is the new guild leader!");
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd2) && args[0].equalsIgnoreCase("rename") && args.length == 2) {
				Guild g = FactionManager.getGuildByLeader(Members.key(p));
				if(g == null) {
					p.sendMessage("§a[SimpleFactions]§c Error! You must be the leader of a guild to rename one!");
					return true;
				}
				if(DisplayNameGate.check(p, NameOperation.GUILD_RENAME, args[1])
						== DisplayNameGate.Result.NEEDS_CONFIRM) {
					return true;
				}
				Formatter format = new Formatter();
				g.setName(StringFormatter.formatHex(format.formatName(args[1])));
				p.sendMessage("§aGuild renamed to "+g.getName());
				return true;
			} 
			if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("create") && args.length == 2) {
				if(FactionManager.getByMember(Members.key(p)) != null) {
					p.sendMessage("§cYou already have a faction!");
					return true;
				}
				if(DisplayNameGate.check(p, NameOperation.FACTION_CREATE, args[1])
						== DisplayNameGate.Result.NEEDS_CONFIRM) {
					return true;
				}
				if(Members.key(p) == null) {
					p.sendMessage(NO_CHARACTER);
					return true;
				}
				Faction f = new Faction(args[1], Members.key(p));
				FactionCreateEvent factionCreateEvent = new FactionCreateEvent(p, f);
				Bukkit.getPluginManager().callEvent(factionCreateEvent);
				if(!factionCreateEvent.isCancelled()) {
					FactionManager.addFaction(f);
					p.sendMessage("§aFaction "+f.getName()+" §acreated!");
					if(Cache.provincesEnabled) {
						p.sendMessage("§7Use §e/faction setcapital <name> §7to claim your first province and found your capital.");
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
						p.sendMessage("§cUse §e/faction setcapital <name> §cto claim your first province and found your capital city.");
						return true;
					}
					int claim = RestServer.getProvince(p);
					if(claim == -2) {
						p.sendMessage("§a[SimpleFactions] §cError! could not resolve province");
					} else {
						FactionManager.getMap().claim(p, f, claim, false);
					}
				} else {
					p.sendMessage("§cYou need to be a faction leader to claim land");
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("cede") && args.length == 1) {
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					p.sendMessage("§cYou need to be a faction leader to cede land");
					return true;
				}
				int province = RestServer.getProvince(p);
				if(province == -2) {
					p.sendMessage("§a[SimpleFactions] §cError! could not resolve province");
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
					p.sendMessage("§cYou need to be a faction leader to construct installations");
					return true;
				}
				if(args.length == 1) {
					p.sendMessage("§cUsage: §e/faction construct <fort|port|airport|train_station> <name>");
					return true;
				}
				InstallationKind kind = InstallationKind.fromCommand(args[1]);
				if(kind == null) {
					p.sendMessage("§cUnknown installation type. Use: §efort§7, §eport§7, §eairport§7, or §etrain_station");
					return true;
				}
				if(args.length == 2) {
					p.sendMessage("§cName required: §e/faction construct " + kind.getCommandName() + " <name>");
					return true;
				}
				int province = RestServer.getProvince(p);
				if(province == -2) {
					p.sendMessage("§a[SimpleFactions] §cError! could not resolve province");
					return true;
				}
				if(province == 0) {
					p.sendMessage("§cThis location has no province!");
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
					p.sendMessage("§cYou need to be a faction leader to deconstruct installations");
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
					p.sendMessage("§cNo installation with id §f" + id);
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
					p.sendMessage("§cYou need to be a faction leader to upgrade installations");
					return true;
				}
				if (args.length < 2) {
					p.sendMessage("§cUsage: §e/faction upgrade <installation id>");
					return true;
				}
				if (f.getInstallationHandler().getById(args[1]) == null) {
					p.sendMessage("§cNo installation with id §f" + args[1]);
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
					p.sendMessage(net.tfminecraft.simplefactions.vehicles.maintenance.VehicleMaintenanceMessages.payUsage());
					return true;
				}
				p.sendMessage(net.tfminecraft.simplefactions.vehicles.maintenance.VehicleMaintenanceMessages.vehicleUsage());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("transfervehicle")) {
				String transferId = net.tfminecraft.simplefactions.vehicles.VehicleFactionCommands.VehicleCommandRoute.transferInstallationId(args);
				net.tfminecraft.simplefactions.vehicles.VehicleFactionCommands.armTransfer(
						p, transferId == null || transferId.isBlank() ? null : transferId);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("findvehicles")) {
				if(args.length != 2) {
					p.sendMessage(net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages.usage());
					return true;
				}
				if(args[1].equalsIgnoreCase("personal")) {
					net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages.sendPersonalVehicles(p);
					return true;
				}
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					p.sendMessage(net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages.notLeader());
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
					p.sendMessage(net.tfminecraft.simplefactions.vehicles.berth.VehicleFindMessages.unknownInstallation());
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
						p.sendMessage("§cYou need to be a faction leader to unclaim land");
						return true;
					}
				} else if(args.length == 2) {
					if(!Permissions.isAdmin(sender)) {
						p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
						return true;
					}
					f = FactionManager.getByString(args[1]);
					if(f == null) {
						p.sendMessage("§cNo faction by the id "+args[1]);
						return true;
					}
				}
				int claim = RestServer.getProvince(p);
				if(claim == -2) {
					p.sendMessage("§a[SimpleFactions] §cError! could not resolve province");
				} else {
					FactionManager.getMap().unclaim(p, f, claim);
				}
				
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("forceclaim") && args.length == 2) {
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					p.sendMessage("§cNo faction by the id "+args[1]);
					return true;
				}
				int claim = RestServer.getProvince(p);
				if(claim == -2) {
					p.sendMessage("§a[SimpleFactions] §cError! could not resolve province");
					return true;
				}
				AdminLandService.forceClaim(f, claim).forEach(line -> line.send(p));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("accept") && args.length == 1) {
				if(!RequestManager.hasRequest(p)) {
					if(!net.tfminecraft.simplefactions.war.core.CallToArmsService.answerOnly(p, true)) {
						p.sendMessage("§cYou have no requests to accept");
					}
					return true;
				}
				RequestManager.accept(p);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("decline") && args.length == 1) {
				if(!RequestManager.hasRequest(p)) {
					if(!net.tfminecraft.simplefactions.war.core.CallToArmsService.answerOnly(p, false)) {
						p.sendMessage("§cYou have no requests to decline");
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
			            p.sendMessage("§cThat colour is already used");
			        } else if(result == 0) {
			            FactionManager.getMap().enqueue("nation", old);
			            f.setRGB(rgb);
			            FactionManager.getMap().enqueue("nation", f.getRGB());
			            p.sendMessage("§aFaction colour updated to §f" + rgb);
			        } else if(result == 1) {
			            p.sendMessage("§cInvalid format. Use: R,G,B (e.g. 255,0,0)");
			        } else if(result == 2) {
			            p.sendMessage("§cRGB values must be numbers (e.g. 128,128,128)");
			        } else if(result == 3) {
			            p.sendMessage("§cEach RGB value must be between 0 and 255");
			        } else if(result == 4) {
			            p.sendMessage("§c0,0,0 is reserved for unclaimed land; pick another colour");
			        }

			    } else {
			        p.sendMessage("§cYou need to be a faction leader to change colour");
			    }
			    return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("delete") && (args.length == 2 || args.length == 3)) {
				if(args.length == 3 && !args[2].equalsIgnoreCase("confirm")) {
					p.sendMessage("§cUsage: §e/faction delete <faction id> [confirm]");
					return true;
				}
				boolean confirmed = args.length == 3;
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					p.sendMessage("§a[SimpleFactions]§c Error! faction does not exist!");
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
						p.sendMessage("§cCannot delete a faction you are not part of!");
						return true;
					}
					if(f.getOrCreateMainGuild().isBankrupt()) {
						p.sendMessage("§cCannot delete a faction in bankruptcy!");
						return true;
					}
					if(f.getOrCreateMainGuild().getLoanHandler().getLoansTaken().size() > 0) {
						p.sendMessage("§cCannot delete a faction with active loans");
						return true;
					}
					if(!Members.is(p, f.getLeader())) {
						p.sendMessage("§cOnly the faction leader can delete the faction!");
						return true;
					}
					if(totalLeftover > 0 && !confirmed) {
						p.sendMessage("§cWarning: §e" + f.getName() + " §cstill has §e"
								+ Formatter.formatMoney(totalLeftover) + "d §cin its bank"
								+ (leftoverByGuild.size() > 1 ? "s" : "")
								+ "! Disbanding will permanently forfeit this balance.");
						p.sendMessage("§cRun §e/faction delete " + f.getId() + " confirm §cto disband anyway.");
						return true;
					}
				}
				if(totalLeftover > 0 && !Permissions.isAdmin(sender)
						&& !net.tfminecraft.simplefactions.economy.EconomyRuntime.ready()) {
					p.sendMessage("§cThe treasury is not ready. Please try again later.");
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
					p.sendMessage("§aFaction "+f.getName()+" §adeleted!");
					if(totalLeftover > 0) {
						p.sendMessage("§e" + Formatter.formatMoney(totalLeftover) + "d §awas forfeited from bank.");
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
					p.sendMessage("§cYou are not in a faction");
					return true;
				}
				InventoryManager i = new InventoryManager();
				i.factionView(p, f);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("kick") && args.length >= 2) {
				Faction f = FactionManager.getByMember(Members.key(p));
				if(f == null) {
					p.sendMessage("§cYou need to have a faction to kick someone");
					return true;
				}
				if(!Members.is(p, f.getLeader())) {
					p.sendMessage("§cOnly the leader can dismiss members!");
					return true;
				}
				String kicked = Members.find(f.getMembers(), rest(args, 1));
				if(kicked != null && kicked.equals(f.getLeader())) {
					p.sendMessage("§cYou cannot dismiss the leader!");
					return true;
				}
				if(kicked == null) {
					p.sendMessage("§cPlayer is not a member");
					return true;
				}
				Guild led = MemberDepartures.ledGuild(f, kicked);
				if(led != null) {
					p.sendMessage("§c" + Members.display(kicked) + " §cleads the guild " + led.getName()
							+ "§c. To remove them, evict the whole guild from its guild menu.");
					return true;
				}
				Guild left = f.isInGuild(kicked) ? MemberDepartures.guildOf(f, kicked) : null;
				MemberDepartures.leaveRealm(f, kicked, false);
				p.sendMessage("§aKicked "+Members.display(kicked));
				Members.online(kicked).ifPresent(pl -> pl.sendMessage("§a"+Members.name(p)+ " kicked you from "+f.getName()));
				if(left != null) {
					Members.online(left.getLeader()).ifPresent(gl -> gl.sendMessage("§e" + Members.name(p) + " §eremoved "
							+ Members.display(kicked) + " §efrom " + f.getName() + " §eand from your guild " + left.getName() + "§e."));
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setleader") && args.length >= 2) {
				Faction f = FactionManager.getByMember(Members.key(p));
				if(f == null) {
					p.sendMessage("§cYou need to have a faction to change leader");
					return true;
				}
				if(!Members.is(p, f.getLeader())) {
					p.sendMessage("§cOnly the leader can set a new leader!");
					return true;
				}
				if(f.getGovernment().hasLeaderElections()) {
					p.sendMessage("§cCannot set leader in a democracy!");
					return true;
				}
				String heir = Members.find(f.getMembers(), rest(args, 1));
				if(heir == null) {
					p.sendMessage("§cPlayer is not in the faction");
					return true;
				}
				if(heir.equals(f.getLeader())) {
					p.sendMessage("§cPlayer is already the leader");
					return true;
				}
				if(!f.canBecomeLeader(heir)) {
					p.sendMessage("§cPlayer is not eligible to be leader (perhaps they are a guild leader?)");
					return true;
				}
				f.setLeader(heir);
				for(Player pl : Bukkit.getOnlinePlayers()) {
					if(f.getMembers().contains(Members.key(pl))) {
						pl.sendMessage("§a"+Members.display(heir)+ " is the new faction leader!");
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("invite") && args.length >= 2) {
				Faction f = FactionManager.getByMember(Members.key(p));
				if(f == null) {
					p.sendMessage("§cYou need to have a faction to invite someone");
					return true;
				}
				if(!Members.is(p, f.getLeader())) {
					p.sendMessage("§cOnly the leader can invite new members!");
					return true;
				}
				Player invited = Members.resolveOnline(p,
						String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)));
				if(invited == null) {
					return true;
				}
				String name = Members.key(invited);
				if(name == null) {
					p.sendMessage("§cThat player has not chosen a character yet");
					return true;
				}
				if(f.isMember(name)) {
					p.sendMessage("§cPlayer is already a member");
					return true;
				}
				if(FactionManager.getByMember(name) != null) {
					p.sendMessage("§cPlayer is a member of another faction");
					return true;
				}
				if(f.getOrCreateMainGuild().getMembers().size() == Cache.maxMembers) {
					p.sendMessage("§cMain faction guild already has the maximum amount of members");
					return true;
				}
				f.invite(name);
				p.sendMessage("§aInvited "+Members.display(name));
				invited.sendMessage("§a"+Members.name(p)+ " invited you to "+f.getName());
				invited.sendMessage(InviteCommands.buttons(cmd1, f.getId(), f.getName()));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("leave") && args.length == 1) {
				if(FactionManager.getByMember(Members.key(p)) == null) {
					p.sendMessage("§cYou are not in a faction");
					return true;
				}
				if(FactionManager.getByLeader(Members.key(p)) != null) {
					p.sendMessage("§cA leader cannot abandon their faction.");
					p.sendMessage("§cUse /faction delete first");
					return true;
				}
				Faction f = FactionManager.getByMember(Members.key(p));
				if(f.isInGuild(Members.key(p))) {
					p.sendMessage("§cYou are in a guild. Use /guild leave first, then /faction leave");
					return true;
				}
				MemberDepartures.leaveRealm(f, Members.key(p), true);
				p.sendMessage("§aLeft "+f.getName());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("rename") && args.length == 2) {
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					p.sendMessage("§a[SimpleFactions]§c Error! You must be the leader of a faction to rename one!");
					return true;
				}
				if(DisplayNameGate.check(p, NameOperation.FACTION_RENAME, args[1])
						== DisplayNameGate.Result.NEEDS_CONFIRM) {
					return true;
				}
				Formatter format = new Formatter();
				f.setName(StringFormatter.formatHex(format.formatName(args[1])));
				FactionManager.getMap().enqueue("nation", f.getRGB());
				p.sendMessage("§aFaction renamed to "+f.getName());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setrulertitle") && args.length == 2) {
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					p.sendMessage("§cYou must be the leader of a faction to change ruler title");
					return true;
				}
				String s = args[1].replace("_", " ");
				f.setRulerTitle(s);
				p.sendMessage("§aFaction ruler title changed to "+f.getRulerTitle());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setcapital") && (args.length == 1 || args.length == 2)) {
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					p.sendMessage("§cYou must be the leader of a faction to set the capital");
					return true;
				}
				int claim = RestServer.getProvince(p);
				if(claim == -2) {
					p.sendMessage("§a[SimpleFactions] §cError! could not resolve province");
					return true;
				}
				if(claim == 0) {
					p.sendMessage("§cThis location has no province!");
					return true;
				}
				if(args.length < 2 && f.getSettlementHandler().requiresFoundingName(claim)) {
					p.sendMessage("§cName required to found your capital city: §e/faction setcapital <name>");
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
						p.sendMessage("§aCapital is already set here. §7Use §e/faction setcapital <name> §7to rename it.");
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
					p.sendMessage("§cYou must be the leader of a faction to change ruling system!");
					return true;
				}
				String s = args[1].replace("_", " ");
				f.setGovernment(s);
				p.sendMessage("§aFaction ruling system changed to "+f.getGovernmentString());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setculture") && args.length == 2) {
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					p.sendMessage("§cYou must be the leader of a faction to change culture!");
					return true;
				}
				String s = args[1].replace("_", " ");
				if(s.equalsIgnoreCase("<culture>")) {
					p.sendMessage("§cEnter a culture name instead of <culture>.");
					return true;
				}
				f.setCulture(s);
				p.sendMessage("§aFaction culture changed to "+f.getCulture());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setreligion") && args.length == 2) {
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					p.sendMessage("§cYou must be the leader of a faction to change religion!");
					return true;
				}
				String s = args[1].replace("_", " ");
				if(s.equalsIgnoreCase("<religion>")) {
					p.sendMessage("§cEnter a religion name instead of <religion>.");
					return true;
				}
				f.setReligion(s);
				p.sendMessage("§aFaction religion changed to "+f.getReligion());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setbanner") && args.length == 1) {
				Faction f = FactionManager.getByLeader(Members.key(p));
				if(f == null) {
					p.sendMessage("§cYou must be the leader of a faction to change the banner!");
					return true;
				}
				ItemStack i = new ItemStack(p.getInventory().getItemInMainHand());
				if(i == null || !i.getType().toString().contains("BANNER")) {
					p.sendMessage("§a[SimpleFactions]§c Error! You must be holding a banner in your main hand!");
					return true;
				}
				i.setAmount(1);
				f.setBanner(i);
				p.sendMessage("§aFaction banner changed!");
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
						p.sendMessage("§aBank moved");
					} else {
						f.setBank(new Bank(f.getOrCreateMainGuild(), 0, p.getLocation().getChunk()));
						p.sendMessage("§aBank established");
					}
					p.playSound(p, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 1f, 1f);
				} else {
					p.sendMessage("§cYou need to be a faction leader to place the bank location");
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("deposit") && args.length == 2) {
				if(FactionManager.getByMember(Members.key(p)) != null) {
					Faction f = FactionManager.getByMember(Members.key(p));
					Bank b = f.getBank();
					if(b == null) {
						p.sendMessage("§cYour faction has not established a bank");
						return false;
					}
					if(!p.getLocation().getChunk().equals(f.getBank().getChunk())) {
						p.sendMessage("§cYou must be at your faction bank to deposit money");
						return false;
					}
					Double parsed = BankAmount.parse(args[1]);
					if(parsed == null) {
						p.sendMessage("§cEnter a positive amount in whole cents, such as 10 or 2.50");
						return false;
					}
					double amount = parsed;
					double pouch = TreasuryActions.pouch(p);
					if(pouch < amount) {
						p.sendMessage("§cNot enough funds");
						return false;
					}
					if (!TreasuryActions.bank(p, f.getOrCreateMainGuild(), amount, true)) return false;
					pouch = TreasuryActions.pouch(p);
					p.sendMessage("§e============§6[Bank Report]§e==============");
					p.sendMessage(StringFormatter.formatHex("#6ab05aDeposited: #b39122"+amount+"#dbaf1dd"));
					p.sendMessage(StringFormatter.formatHex("#3ce8c9New Faction Balance: #b39122"+b.getWealth()+"#dbaf1dd"));
					p.sendMessage(StringFormatter.formatHex("#3ce8c9New Pouch Balance: #b39122"+pouch+"#dbaf1dd"));
					p.sendMessage("§e=====================================");
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1f);
				} else {
					p.sendMessage("§cYou need to be in a faction to deposit money into the faction bank");
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("withdraw") && args.length == 2) {
				if(FactionManager.getByLeader(Members.key(p)) != null) {
					Faction f = FactionManager.getByMember(Members.key(p));
					Bank b = f.getBank();
					if(b == null) {
						p.sendMessage("§cYour faction has not established a bank");
						return false;
					}
					if(!p.getLocation().getChunk().equals(b.getChunk())) {
						p.sendMessage("§cYou must be at your faction bank to withdraw money");
						return false;
					}
					Double parsed = BankAmount.parse(args[1]);
					if(parsed == null) {
						p.sendMessage("§cEnter a positive amount in whole cents, such as 10 or 2.50");
						return false;
					}
					double amount = parsed;
					double pouch = TreasuryActions.pouch(p);
					if(b.getWealth() < amount) {
						p.sendMessage("§cNot enough funds in the faction bank");
						return false;
					}
					if (!TreasuryActions.bank(p, f.getOrCreateMainGuild(), amount, false)) return false;
					pouch = TreasuryActions.pouch(p);
					p.sendMessage("§e============§6[Bank Report]§e==============");
					p.sendMessage(StringFormatter.formatHex("#6ab05aWithdrew: #b39122"+amount+"#dbaf1dd"));
					p.sendMessage(StringFormatter.formatHex("#3ce8c9New Faction Balance: #b39122"+b.getWealth()+"#dbaf1dd"));
					p.sendMessage(StringFormatter.formatHex("#3ce8c9New Pouch Balance: #b39122"+pouch+"#dbaf1dd"));
					p.sendMessage("§e=====================================");
					p.playSound(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1f);
				} else {
					p.sendMessage("§cYou need to be a faction leader to withdraw from the faction bank");
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("donate")) {
				return donateToGuild(p, args);
			}
			if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("addprestigemodifier") && args.length == 4) {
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
				double amount;
				try {
					amount = Double.parseDouble(args[3]);
				} catch (NumberFormatException exception) {
					p.sendMessage("§cAmount must be a finite number");
					return false;
				}
				if (!Double.isFinite(amount)) {
					p.sendMessage("§cAmount must be a finite number");
					return false;
				}
				Modifier m = new Modifier(type, amount, true);
				f.addPersistentPrestigeModifier(m);
				f.updatePrestige();
				p.sendMessage("§aFaction prestige changed!");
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
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					p.sendMessage("§a[SimpleFactions]§c Error! faction does not exist!");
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
					p.sendMessage("§aFaction "+f.getName()+" §adeleted!");
				}
				return true;
			} else if (cmd.getName().equalsIgnoreCase(cmd1)
					&& args[0].equalsIgnoreCase("forceupgrade")) {
				if (!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				if (!Cache.requireProvinces(p)) {
					return true;
				}
				if (args.length < 3) {
					p.sendMessage("§cUsage: §e/faction forceupgrade <faction> <installation id>");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if (f == null) {
					p.sendMessage("§cError! faction does not exist!");
					return true;
				}
				ConstructResult result = f.getInstallationHandler().upgradeInstant(args[2]);
				result.getMessage().send(p);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("forceconstruct")) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				if(args.length < 2) {
					p.sendMessage("§cUsage: §e/faction forceconstruct <faction> <fort|port|airport|train_station> <name>");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					p.sendMessage("§a[SimpleFactions]§c Error! faction does not exist!");
					return true;
				}
				if(args.length < 3) {
					p.sendMessage("§cUsage: §e/faction forceconstruct <faction> <fort|port|airport|train_station> <name>");
					return true;
				}
				InstallationKind kind = InstallationKind.fromCommand(args[2]);
				if(kind == null) {
					p.sendMessage("§cUnknown installation type. Use: §efort§7, §eport§7, §eairport§7, or §etrain_station");
					return true;
				}
				if(args.length < 4) {
					p.sendMessage("§cName required: §e/faction forceconstruct " + args[1] + " " + kind.getCommandName() + " <name>");
					return true;
				}
				int province = RestServer.getProvince(p);
				if(province == -2) {
					p.sendMessage("§a[SimpleFactions] §cError! could not resolve province");
					return true;
				}
				if(province == 0) {
					p.sendMessage("§cThis location has no province!");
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
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				if(args.length < 4) {
					p.sendMessage("§cUsage: §e/faction forceregiment <faction> give|take <regiment> [amount]");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					p.sendMessage("§a[SimpleFactions]§c Error! faction does not exist!");
					return true;
				}
				boolean give;
				if(args[2].equalsIgnoreCase("give")) {
					give = true;
				} else if(args[2].equalsIgnoreCase("take")) {
					give = false;
				} else {
					p.sendMessage("§cUsage: §e/faction forceregiment <faction> give|take <regiment> [amount]");
					return true;
				}
				String regimentId = args[3];
				int amount = 1;
				if(args.length >= 5) {
					try {
						amount = Integer.parseInt(args[4]);
					} catch (NumberFormatException e) {
						p.sendMessage("§cAmount must be a positive whole number.");
						return true;
					}
					if(amount <= 0) {
						p.sendMessage("§cAmount must be a positive whole number.");
						return true;
					}
				}
				int delta = give ? amount : -amount;
				ExpandResult result = f.getMilitary().adminAdjustSlots(regimentId, delta);
				if(!result.allowed()) {
					p.sendMessage("§c" + result.reason());
					return true;
				}
				Regiment regiment = f.getMilitary().getRegiment(regimentId);
				String regimentName = regiment != null ? regiment.getName() : regimentId;
				String slotWord = amount == 1 ? "slot" : "slots";
				if(give) {
					p.sendMessage("§aAdded " + amount + " " + slotWord + " to " + regimentName);
				} else {
					p.sendMessage("§aRemoved " + amount + " " + slotWord + " from " + regimentName);
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("forceleader") && args.length >= 3) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					p.sendMessage("§a[SimpleFactions]§c Error! faction does not exist!");
					return true;
				}
				if(net.tfminecraft.simplefactions.guild.HeldRealms.isClosing(f)) {
					net.tfminecraft.simplefactions.guild.HeldRealms.CLOSING.send(p);
					return true;
				}
				String heir = Members.find(f.getMembers(), rest(args, 2));
				if(heir == null) {
					p.sendMessage("§cPlayer is not in the faction");
					return true;
				}
				if(heir.equals(f.getLeader())) {
					p.sendMessage("§cPlayer is already the leader");
					return true;
				}
				if(!f.canBecomeLeader(heir)) {
					p.sendMessage("§cPlayer is not eligible to be leader (perhaps they are a guild leader?)");
					return true;
				}
				f.setLeader(heir);
				for(Player pl : Bukkit.getOnlinePlayers()) {
					if(f.getMembers().contains(Members.key(pl))) {
						pl.sendMessage("§a"+Members.display(heir)+ " is the new faction leader!");
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("forcejoin") && args.length == 3) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					p.sendMessage("§a[SimpleFactions]§c Error! faction does not exist!");
					return true;
				}
				if(net.tfminecraft.simplefactions.guild.HeldRealms.isClosing(f)) {
					net.tfminecraft.simplefactions.guild.HeldRealms.CLOSING.send(p);
					return true;
				}
				String joiner = Members.findOnline(args[2]);
				if(joiner == null) {
					p.sendMessage("§cNo online character or character ID matches "+args[2]);
					return true;
				}
				if(f.getMembers().contains(joiner)) {
					p.sendMessage("§cPlayer is already in the faction");
					return true;
				}
				if(FactionManager.getByMember(joiner) != null) {
					p.sendMessage("§cPlayer is already in a faction");
					return true;
				}
				f.addMember(joiner);
				for(Player pl : Bukkit.getOnlinePlayers()) {
					if(f.getMembers().contains(Members.key(pl))) {
						pl.sendMessage("§a"+Members.display(joiner)+ " joined the faction!");
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("forcewithdraw") && args.length == 3) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					p.sendMessage("§a[SimpleFactions]§c Error! faction does not exist!");
					return true;
				}
				Double parsed = BankAmount.parse(args[2]);
				if(parsed == null) {
					p.sendMessage("§cEnter a positive amount in whole cents, such as 10 or 2.50");
					return false;
				}
				double amount = parsed;
				Bank bank = f.getBank();
				if(bank == null) {
					p.sendMessage("§cThis faction has not established a bank");
					return true;
				}

				if(bank.getWealth() < amount) {
					p.sendMessage("§cBank does not have enough wealth");
					return true;
				}
                List<ItemStack> items = DenarEconomy.getMoneyManager().amountToItems(amount);
                if (!net.tfminecraft.simplefactions.economy.TreasuryPhysical.withdraw(p, f.getOrCreateMainGuild(), amount, items)) return false;
				p.sendMessage("§6"+amount+" §cwas withdrawn from the bank of "+f.getName());
				for(String s : f.getMembers()) {
					Player member = Members.player(s);
					if(member != null && member.isOnline()) {
						member.sendMessage("§6"+amount+" §cwas withdrawn from the faction by admins, §cmake a ticket if you believe this was a mistake");
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("refresh") && args.length == 1) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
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
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					p.sendMessage("§cFaction does not exist!");
					return true;
				}
				BankManager.banks.remove(f.getBank());
				f.setBank(null);
				p.sendMessage("§eBank removed");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("startelection") && args.length == 2) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					p.sendMessage("§cFaction does not exist!");
					return true;
				}
				if(!f.getGovernment().hasElections()) {
					p.sendMessage("§cThis faction does not have elections enabled!");
					return true;
				}
				if(f.getGovernment().getElection().isActive()) {
					p.sendMessage("§cElection is already active!");
					return true;
				}
				f.getGovernment().getElection().start();
				p.sendMessage("§aElection started for " + f.getName() + "!");
				for(Player pl : Bukkit.getOnlinePlayers()) {
					if(f.getMembers().contains(Members.key(pl))) {
						pl.sendMessage("§a§lElection Started! §7Vote at voting booths!");
						pl.playSound(pl.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("endelection") && args.length == 2) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Faction f = FactionManager.getByString(args[1]);
				if(f == null) {
					p.sendMessage("§cFaction does not exist!");
					return true;
				}
				if(!f.getGovernment().getElection().isActive()) {
					p.sendMessage("§cNo active election for this faction!");
					return true;
				}
				f.getGovernment().getElection().end();
				p.sendMessage("§aElection ended for " + f.getName() + "!");
				for(Player pl : Bukkit.getOnlinePlayers()) {
					if(f.getMembers().contains(Members.key(pl))) {
						pl.sendMessage("§e§lElection Ended! §7Results have been applied!");
						pl.playSound(pl.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.5f);
					}
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("getglobalwealth") && args.length == 1) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				double globalWealth = format.formatDouble(FactionManager.getGlobalWealth()+FactionManager.getPouchWealth()+FactionManager.getBankWealth());
				p.sendMessage("§f======================================");
				p.sendMessage("§eGlobal Wealth: §6"+globalWealth+"d");
				p.sendMessage("§aTaken up by Nodes: §6"+FactionManager.getGlobalNodeWealth()+"d");
				p.sendMessage("§aLiquid Faction Capital: §6"+FactionManager.getGlobalLiquidWealth()+"d");
				p.sendMessage("§aLiquid Guild Capital: §6"+FactionManager.getGuildLiquidWealth()+"d");
				p.sendMessage("§aGuild Expansions: §6"+FactionManager.getGlobalGuildExpansions()+"d");
				p.sendMessage("§aPersonal Pouches: §6"+FactionManager.getPouchWealth()+"d");
				p.sendMessage("§aPersonal Banks: §6"+FactionManager.getBankWealth()+"d");
				p.sendMessage("§aNode Percentage: §f"+Math.round((FactionManager.getGlobalNodeWealth()/globalWealth)*100)+"% §aof global wealth");
				p.sendMessage("§bDaily Total Guild Income: §6"+FactionManager.getTotalGuildIncome()+"d§7/day");
				p.sendMessage("§f======================================");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("queueallnations") && args.length == 1) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				FactionManager.getMap().queueAllNations();
				p.sendMessage("§eQueued all nations and asked for regen");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("fullregen") && args.length == 2) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				if(!args[1].equalsIgnoreCase("i_love_tfmc")) {
					p.sendMessage("§a[SimpleFactions]§c Authentication Failed, incorrect passcode");
					return true;
				}
				FactionManager.getMap().fullRegen();
				p.sendMessage("§eFull regen started, this might take some time...");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("reloadtitles") && args.length == 1) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				try {
					SimpleFactions.reloadTitles();
					p.sendMessage("§eReloaded titles!");
				} catch (RuntimeException error) {
					p.sendMessage("§cCould not reload titles: " + error.getMessage());
					Bukkit.getLogger().log(java.util.logging.Level.WARNING, "SimpleFactions title reload failed", error);
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("reloadconfigs") && args.length == 1) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				try {
					SimpleFactions.reloadConfigs();
					p.sendMessage("§eReloaded configs!");
					if (Texts.hasProblems()) {
						Texts.send(p, "common.admin.texts-problem");
					}
				} catch (RuntimeException error) {
					p.sendMessage("§cCould not reload configs: " + error.getMessage());
					Bukkit.getLogger().log(java.util.logging.Level.WARNING, "SimpleFactions configuration reload failed", error);
				}
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("destroytitle") && args.length == 2) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				Title title = TitleLoader.getById(args[1]);
				if(title == null){
					p.sendMessage("§cNo title by that id");
					return false;
				}
				Faction owner = TitleManager.getOwner(title);
				if(owner == null){
					p.sendMessage("§cNo faction owns that title");
					return false;
				}
				owner.removeTitle(title);
				p.sendMessage("§aDestroyed title "+title.getName()+" §7("+title.getId()+")");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("granttitle") && args.length == 3) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				Faction reciever = FactionManager.getByString(args[1]);
				if(reciever == null) {
					p.sendMessage("§cNo faction by that id");
					return false;
				}
				Title title = TitleLoader.getById(args[2]);
				if(title == null){
					p.sendMessage("§cNo title by that id");
					return false;
				}
				if(TitleManager.getOwner(title) != null){
					p.sendMessage("§cA faction already owns that title, use usurp instead!");
					return false;
				}
				reciever.addTitle(title);
				p.sendMessage("§aGave "+reciever.getName()+" §athe title "+title.getName()+" §7("+title.getId()+")");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("transfersubject") && args.length == 3) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Faction subject = FactionManager.getByString(args[1]);
				if(subject == null) {
					p.sendMessage("§cNo faction by the id "+args[1]);
					return false;
				}
				Faction recieving = FactionManager.getByString(args[2]);
				if(recieving == null) {
					p.sendMessage("§cNo faction by the id "+args[2]);
					return false;
				}
				String overlord = RelationManager.getOverlord(subject);
				if(overlord == null){
					p.sendMessage(subject.getName()+" §cis not a subject");
					return false;
				}
				if(recieving.getId().equalsIgnoreCase(overlord)){
					p.sendMessage(subject.getName()+" §cis already a subject of "+recieving.getName());
					return false;
				}
				if(RelationManager.isOnOverlordPath(recieving, subject)) {
					p.sendMessage("§cThis transfer would cause a loop");
					return false;
				}
				if(!recieving.canHaveVassals()) {
					p.sendMessage("§cYour faction cannot have vassals!");
					return false;
				}
				RelationManager.transferSubject(subject, recieving);
				p.sendMessage("§aTransfered subject");
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setrelation") && args.length == 4) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Faction sending = FactionManager.getByString(args[1]);
				if(sending == null) {
					p.sendMessage("§cNo faction by the id "+args[1]);
					return false;
				}
				Faction recieving = FactionManager.getByString(args[2]);
				if(recieving == null) {
					p.sendMessage("§cNo faction by the id "+args[2]);
					return false;
				}
				RelationType type = RelationLoader.getType(args[3]);
				if(type == null) {
					p.sendMessage("§cNo relation with the id "+args[3]);
					return false;
				}
				if(type.isTradeAgreement() || type.isTreaty()) {
					p.sendMessage("§cThat is a treaty. Use /faction settreaty");
					return false;
				}
				RelationManager.setRelation(p, type, recieving, sending, false);
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("settreaty") && args.length == 4) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Faction sending = FactionManager.getByString(args[1]);
				if(sending == null) {
					p.sendMessage("§cNo faction by the id "+args[1]);
					return false;
				}
				Faction recieving = FactionManager.getByString(args[2]);
				if(recieving == null) {
					p.sendMessage("§cNo faction by the id "+args[2]);
					return false;
				}
				RelationType type = RelationLoader.getType(args[3]);
				if(type == null) {
					p.sendMessage("§cNo treaty with the id "+args[3]+". Use /faction setrelation for diplomatic relations");
					return false;
				}
				if(type.isTreaty()) {
					RelationManager.setTreatyRelationForced(type, recieving, sending);
					p.sendMessage(StringFormatter.formatHex("#a89977Set treaty to "+type.getName()));
					return true;
				}
				if(!type.isTradeAgreement()) {
					p.sendMessage("§cNo treaty with the id "+args[3]+". Use /faction setrelation for diplomatic relations");
					return false;
				}
				RelationManager.setTradeRelationForced(type, recieving, sending);
				p.sendMessage(StringFormatter.formatHex("#a89977Set treaty to "+type.getName()));
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setpower") && args.length == 3) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Faction faction = FactionManager.getByString(args[1]);
				if(faction == null) {
					p.sendMessage("§cNo faction by the id "+args[1]);
					return false;
				}
				double amount;
				try {
					amount = Double.parseDouble(args[2]);
				} catch (NumberFormatException exception) {
					p.sendMessage("§cAmount must be a number");
					return false;
				}
				if (!Double.isFinite(amount)) {
					p.sendMessage("§cAmount must be a finite number");
					return false;
				}
				faction.getGovernment().setPower(amount);
				p.sendMessage("§aSet admin power of "+faction.getName()+" §ato "+faction.getGovernment().getPower());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setlaw") && args.length == 4) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				Faction faction = FactionManager.getByString(args[1]);
				if(faction == null) {
					p.sendMessage("§cNo faction by the id "+args[1]);
					return false;
				}
				LawGroup template = LawLoader.getByString(args[2]);
				if(template == null) {
					p.sendMessage("§cNo law group with the id "+args[2]);
					return false;
				}
				Law law = template.getLaw(args[3]);
				if(law == null) {
					p.sendMessage("§cNo law "+args[3]+" in group "+args[2]);
					return false;
				}
				LawGroup factionGroup = faction.getLawHandler().getGroup(template.getId());
				if(factionGroup == null) {
					p.sendMessage("§cThat faction has no group "+args[2]);
					return false;
				}
				faction.applyLaw(law, factionGroup);
				p.sendMessage("§aSet "+faction.getName()+" §alaw "+template.getId()+" to "+law.getId());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("setstance") && args.length == 3) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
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
					p.sendMessage("§cNo guild or faction by the id "+args[1]);
					return false;
				}
				Stance stance;
				try {
					stance = Stance.valueOf(args[2].toUpperCase());
				} catch(IllegalArgumentException e) {
					p.sendMessage("§cStance must be oppose, neutral, or support");
					return false;
				}
				guild.setStance(stance);
				new Database().saveFaction(guild.getFaction());
				p.sendMessage("§aSet stance of "+guild.getId()+" to "+stance.name().toLowerCase());
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("usurp") && args.length == 3) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
					return true;
				}
				if(!Cache.requireProvinces(p)) {
					return true;
				}
				Faction usurping = FactionManager.getByString(args[1]);
				if(usurping == null) {
					p.sendMessage("§cNo faction by the id "+args[1]);
					return false;
				}
				Faction losing = FactionManager.getByString(args[2]);
				if(losing == null) {
					p.sendMessage("§cNo faction by the id "+args[2]);
					return false;
				}
				Title t = FactionManager.usurp(p, usurping, losing);
				if(t != null) p.sendMessage(usurping.getName()+" §ausurped "+t.getName());;
				return true;
			} else if(cmd.getName().equalsIgnoreCase(cmd1) && args[0].equalsIgnoreCase("provincecap") && args.length == 1) {
				if(!Permissions.isAdmin(sender)) {
					p.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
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
			p.sendMessage("§a[SimpleFactions]§c Error with command format, use the gameplay guide for a list of commands");
		}
		return false;
	}

	private boolean donateToGuild(Player p, String[] args) {
		if(args.length != 3) {
			p.sendMessage("§cUsage: §e/faction donate <guild id> <amount>");
			return true;
		}
		Faction f = FactionManager.getByLeader(Members.key(p));
		if(f == null) {
			p.sendMessage("§cYou need to be a faction leader to donate to a guild");
			return true;
		}
		String guildId = Formatter.formatId(args[1]);
		final Guild target = FactionManager.getGuildByString(guildId);
		if(target == null) {
			p.sendMessage("§cNo guild by the id " + args[1]);
			return true;
		}
		if(target.getFaction() != f) {
			p.sendMessage("§c" + target.getName() + " §cis not a guild in your faction");
			return true;
		}
		if(target.isBase()) {
			p.sendMessage("§cCannot donate to the faction's own base guild");
			return true;
		}
		Bank factionBank = f.getBank();
		if(factionBank == null) {
			p.sendMessage("§cYour faction has not established a bank");
			return true;
		}
		Bank guildBank = target.getBank();
		if(guildBank == null) {
			p.sendMessage("§c" + target.getName() + " §chas not established a bank");
			return true;
		}
		Double parsed = BankAmount.parse(args[2]);
		if(parsed == null) {
			p.sendMessage("§cEnter a positive amount in whole cents, such as 10 or 2.50");
			return true;
		}
		double amount = parsed;
		if(factionBank.getWealth() < amount) {
			p.sendMessage("§cNot enough funds in the faction bank");
			return true;
		}
		if(!net.tfminecraft.simplefactions.guild.income.FactionGuildDonation.donate(
				p, f.getOrCreateMainGuild(), target, amount)) {
			return true;
		}
		p.sendMessage("§e============§6[Bank Report]§e==============");
		p.sendMessage(StringFormatter.formatHex("#6ab05aDonated to " + target.getName() + ": #b39122"
				+ Formatter.formatMoney(amount) + "#dbaf1dd"));
		p.sendMessage(StringFormatter.formatHex("#3ce8c9New Faction Balance: #b39122"
				+ Formatter.formatMoney(factionBank.getWealth()) + "#dbaf1dd"));
		p.sendMessage(StringFormatter.formatHex("#3ce8c9New Guild Balance: #b39122"
				+ Formatter.formatMoney(guildBank.getWealth()) + "#dbaf1dd"));
		p.sendMessage("§e=====================================");
		p.playSound(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1f);
		String targetLeader = target.getLeader();
		if(targetLeader != null && !targetLeader.isBlank() && !Members.is(p, targetLeader)) {
			Members.online(targetLeader).ifPresent(online -> online.sendMessage(
					"§a" + f.getName() + " §adonated §e" + Formatter.formatMoney(amount)
							+ "d §ato " + target.getName() + "§a's bank."));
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
			sender.sendMessage("§a[SimpleFactions]§c You do not have access to this command");
			return true;
		}
		if(args.length != 3) {
			sender.sendMessage("§cUsage: §e/faction addguildbank <guild id> <amount>");
			return true;
		}
		Guild guild = FactionManager.getGuildByString(args[1]);
		if(guild == null) {
			sender.sendMessage("§a[SimpleFactions]§c Error! guild does not exist!");
			return true;
		}
		Double amount = BankAmount.parse(args[2]);
		if(amount == null) {
			sender.sendMessage("§cUsage: §e/faction addguildbank <guild id> <amount>");
			return true;
		}
		if(guild.getBank() == null) {
			sender.sendMessage("§a[SimpleFactions]§c This guild does not have a bank");
			return true;
		}
		if(!GuildBankGrant.grant(guild, amount)) {
			sender.sendMessage("§a[SimpleFactions]§c This guild does not have a bank");
			return true;
		}
		sender.sendMessage("§a[SimpleFactions]§a Added " + Formatter.formatMoney(amount)
				+ " to " + guild.getName() + "'s bank. New balance: " + Formatter.formatMoney(guild.getBank().getWealth()));
		return true;
	}

	private boolean tryClaimForCapital(Player p, Faction f, int claim) {
		Faction owner = resolveProvinceOwner(claim);
		if(owner != null && !owner.getId().equalsIgnoreCase(f.getId())) {
			p.sendMessage("§cThis province is already owned by another faction!");
			return false;
		}
		if(!f.getProvinces().isEmpty() && !f.ownsProvince(claim)) {
			p.sendMessage("§cYour faction doesn't own this province!");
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
