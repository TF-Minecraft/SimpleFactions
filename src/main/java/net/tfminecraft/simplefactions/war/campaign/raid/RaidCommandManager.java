package net.tfminecraft.simplefactions.war.campaign.raid;

import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.identity.Members;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.managers.FactionManager;
import net.tfminecraft.simplefactions.managers.WarManager;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.war.campaign.raid.CampaignRaidResults.JoinResult;
import net.tfminecraft.simplefactions.war.campaign.runtime.CampaignClock;
import net.tfminecraft.simplefactions.war.core.War;

public class RaidCommandManager implements CommandExecutor {
	public String cmd = "raid";

	@Override
	public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
		if (!(sender instanceof Player player)) {
			return true;
		}
		if (args.length < 1) {
			Texts.send(player, "raid.usage");
			return true;
		}
		if (!args[0].equalsIgnoreCase("join") || args.length != 2) {
			Texts.send(player, "raid.usage");
			return true;
		}

		Faction faction = FactionManager.getByMember(Members.key(player));
		if (faction == null) {
			faction = FactionManager.getByLeader(Members.key(player));
		}
		if (faction == null) {
			CampaignRaidMessages.NOT_PARTICIPANT.send(player);
			return true;
		}

		War war = CampaignRaidJoinService.findWarByRaidId(args[1]);
		if (war == null) {
			CampaignRaidMessages.RAID_NOT_FOUND.send(player);
			return true;
		}

		JoinResult result = CampaignRaidJoinService.join(
				war, player.getUniqueId(), Members.key(player), faction, args[1], CampaignClock.now());
		if (result != JoinResult.OK) {
			Reply message = CampaignRaidMessages.messageForJoinResult(result);
			if (message != null) {
				message.send(player);
			}
			return true;
		}

		WarManager.persist(war);
		CampaignRaidMessages.JOINED.send(player);
		return true;
	}
}
