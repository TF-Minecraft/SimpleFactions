package net.tfminecraft.simplefactions.managers;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import net.tfminecraft.simplefactions.messages.Texts;

public final class LedgerCommandManager implements CommandExecutor {
    public final String cmd = "ledger";
    private final InventoryManager inventoryManager;

    public LedgerCommandManager(InventoryManager inventoryManager) {
        this.inventoryManager = inventoryManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase(cmd)) {
            return false;
        }
        if (!(sender instanceof Player)) {
            Texts.send(sender, "common.players-only");
            return true;
        }
        inventoryManager.playerLedgerView.open((Player) sender);
        return true;
    }
}
