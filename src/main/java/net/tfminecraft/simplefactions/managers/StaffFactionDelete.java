package net.tfminecraft.simplefactions.managers;

import java.util.Map;
import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.economy.EconomyRuntime;
import net.tfminecraft.simplefactions.economy.TreasuryActions;
import net.tfminecraft.simplefactions.events.FactionDeleteEvent;
import net.tfminecraft.simplefactions.guild.Guild;
import net.tfminecraft.simplefactions.guild.HeldRealms;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.utils.Formatter;
import net.tfminecraft.simplefactions.utils.Permissions;
import net.tfminecraft.simplefactions.war.civilwar.wartime.CivilWarBorderLock;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * {@code /faction forcedelete <faction> [confirm]}: staff remove a faction, from the game or the
 * console. Its land is freed, its money is destroyed and its vassals become independent. Without
 * {@code confirm} it only says what would be lost. A faction at war has to finish its war first.
 */
final class StaffFactionDelete {
	private StaffFactionDelete() {}

	static boolean handle(CommandSender sender, String[] args) {
		if (!Permissions.isAdmin(sender)) {
			Texts.send(sender, "common.no-permission");
			return true;
		}
		boolean confirmed = args.length == 3 && args[2].equalsIgnoreCase("confirm");
		if (args.length != 2 && !confirmed) {
			Texts.send(sender, "command.admin.usage-force-delete");
			return true;
		}
		Faction faction = FactionManager.getByString(args[1]);
		if (faction == null) {
			Texts.send(sender, "command.admin.unknown-faction", "id", args[1]);
			return true;
		}
		if (WarManager.isAtWar(faction) || CivilWarBorderLock.isLocked(faction)) {
			Texts.send(sender, "command.admin.delete-at-war", "faction", Texts.name(faction.getName()));
			return true;
		}
		Map<Guild, Double> banks = CommandManager.collectFactionLeftoverBanks(faction);
		double money = Formatter.formatDouble(banks.values().stream().mapToDouble(Double::doubleValue).sum());
		if (!confirmed) {
			Texts.send(sender, "command.admin.delete-warning", "faction", Texts.name(faction.getName()),
					"provinces", faction.getProvinces().size(), "members", faction.getMembers().size(),
					"amount", Formatter.formatMoney(money));
			Texts.send(sender, "command.admin.delete-confirm", "id", faction.getId());
			return true;
		}
		delete(sender, faction, banks, money);
		return true;
	}

	private static void delete(CommandSender sender, Faction faction, Map<Guild, Double> banks, double money) {
		Player actor = sender instanceof Player player ? player : null;
		FactionDeleteEvent event = new FactionDeleteEvent(actor, faction);
		Bukkit.getPluginManager().callEvent(event);
		if (event.isCancelled()) return;
		// Saved first: from here a failure or a restart part way is finished by the hourly check.
		long now = System.currentTimeMillis();
		boolean resumed = HeldRealms.isClosing(faction);
		if (!HeldRealms.beginClosing(faction, now)) {
			Texts.send(sender, "command.admin.delete-not-saved", "faction", Texts.name(faction.getName()));
			return;
		}
		boolean burned = money > 0 && EconomyRuntime.ready();
		if (burned && !TreasuryActions.burn(actor, "Faction force-delete forfeiture", banks)) {
			if (!resumed) HeldRealms.cancelClosing(faction);
			Texts.send(sender, "command.admin.delete-bank-failed", "faction", Texts.name(faction.getName()));
			return;
		}
		int provinces = faction.getProvinces().size();
		for (Guild guild : faction.getGuildHandler().getGuilds()) {
			if (guild != null && guild.getCompany() != null) guild.getCompany().disband();
		}
		SimpleFactions plugin = SimpleFactions.getInstance();
		boolean closed = HeldRealms.closeByStaff(faction, now, plugin.getDataFolder().toPath(), sender.getName());
		if (!FactionManager.factions.contains(faction)) CommandManager.removeFactionBanks(faction);
		plugin.getLogger().info("[Disband] Faction " + faction.getId() + " (" + faction.getName() + ") deleted by staff "
				+ sender.getName() + " with " + provinces + " provinces and " + Formatter.formatMoney(money) + "d "
				+ (burned || money <= 0 ? "forfeited from bank." : "left unburned in ledger (economy offline)."));
		Texts.send(sender, closed ? "command.admin.faction-deleted" : "command.admin.delete-unfinished", "faction", Texts.name(faction.getName()));
	}
}
