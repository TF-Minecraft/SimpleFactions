package net.tfminecraft.simplefactions.managers;

import net.tfminecraft.simplefactions.identity.Members;

import java.util.HashMap;
import java.util.Map;

import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.messages.Reply;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.objects.Bank;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.settlement.handler.CapitalResult;
import net.tfminecraft.simplefactions.utils.Formatter;

public class CapitalMovePrompt implements Listener {
    private static final Map<Player, CapitalMovePending> pending = new HashMap<>();

    public record CapitalMovePending(
            Faction faction,
            int fromCapital,
            int province,
            String settlementName,
            boolean rename,
            double cost,
            String operationId,
            net.tfminecraft.tlibs.character.CharacterSession session) {
        CapitalMovePending(Faction faction, int fromCapital, int province, String settlementName, boolean rename, double cost) {
            this(faction, fromCapital, province, settlementName, rename, cost,
                    net.tfminecraft.simplefactions.economy.TreasuryActions.newId(), null);
        }
    }

    /** A faction's first capital move or rename is free; later ones cost {@link Cache#capitalMoveCost}. */
    public static double costFor(Faction faction) {
        return faction.getCapitalMoves() == 0 ? 0 : Cache.capitalMoveCost;
    }

    /** Null when the faction bank covers {@code cost}, otherwise why it cannot. */
    public static Reply checkFunds(Faction faction, double cost) {
        if (cost <= 0) {
            return null;
        }
        Bank bank = faction.getBank();
        if (bank == null) {
            return Reply.of("settlement.capital.no-bank", "cost", Formatter.formatMoney(cost));
        }
        if (bank.getWealth() == null || bank.getWealth() < cost) {
            return Reply.of("settlement.capital.too-poor", "cost", Formatter.formatMoney(cost));
        }
        return null;
    }

    /** Opens the confirmation for moving or renaming an existing capital; nothing is charged until Confirm. */
    public static void begin(
            Player player,
            Faction faction,
            int province,
            String settlementName,
            boolean rename) {
        double cost = costFor(faction);
        var session = Members.session(player).orElse(null);
        if (session == null) { Texts.send(player, "common.character-not-ready"); return; }
        Reply funds = checkFunds(faction, cost);
        if (funds != null) {
            funds.send(player);
            player.playSound(player, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }
        int provincesLost = rename
                ? 0 : faction.getProvinceHandler().previewProvincesLostIfCapitalMoved(province).size();
        pending.put(player, new CapitalMovePending(
                faction, faction.getCapital(), province, settlementName, rename, cost,
                net.tfminecraft.simplefactions.economy.TreasuryActions.newId(), session));
        FactionManager.getInv().confirming.put(player, faction);
        FactionManager.getInv().confirmCapitalMoveView(player, faction, rename, cost, provincesLost);
    }

    enum Outcome { CANCELLED, REFUSED, CHANGED }

    public static void handleConfirm(Player player, boolean confirmed) {
        CapitalMovePending state = pending.remove(player);
        FactionManager.getInv().confirming.remove(player);
        player.closeInventory();
        if (state == null) {
            return;
        }
        switch (confirm(player, state, confirmed)) {
            case CANCELLED -> player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BIT, 1f, 1f);
            case REFUSED -> player.playSound(player, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            case CHANGED -> player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        }
    }

    /** Applies a confirmed change and charges for it. Plays no sounds, so tests can run it without a server. */
    static Outcome confirm(Player player, CapitalMovePending state, boolean confirmed) {
        if (!confirmed) {
            Texts.send(player, "settlement.capital.cancelled");
            return Outcome.CANCELLED;
        }
        Faction faction = state.faction();
        if (state.session() != null && !Members.isCurrent(state.session())) {
            Texts.send(player, "settlement.capital.character-changed");
            return Outcome.REFUSED;
        }
        Boolean resumed = net.tfminecraft.simplefactions.economy.TreasuryActions.resume(state.operationId(), player);
        if (resumed != null) return resumed ? Outcome.CHANGED : Outcome.REFUSED;
        // The leader or the capital may have changed while the menu was open.
        if (FactionManager.getByLeader(Members.key(player)) != faction
                || faction.getCapital() != state.fromCapital()) {
            Texts.send(player, "settlement.capital.outdated");
            return Outcome.REFUSED;
        }
        // Charge the price the menu showed, never a different one.
        double cost = state.cost();
        if (costFor(faction) != cost) {
            Texts.send(player, "settlement.capital.price-changed");
            return Outcome.REFUSED;
        }
        Reply funds = checkFunds(faction, cost);
        if (funds != null) {
            funds.send(player);
            return Outcome.REFUSED;
        }
        boolean changed = net.tfminecraft.simplefactions.economy.TreasuryTopology.capital(player, faction,
                state.province(), state.settlementName(), state.rename(), cost, state.operationId());
        if (!changed) {
            return Outcome.REFUSED;
        }
        if (cost > 0) {
            Texts.send(player, "settlement.capital.paid", "cost", Formatter.formatMoney(cost));
        } else {
            Texts.send(player, "settlement.capital.was-free", "cost", Formatter.formatMoney(Cache.capitalMoveCost));
        }
        return Outcome.CHANGED;
    }

    /** Sets the first capital. Free, and not counted as a move. */
    public static void applyFactionCapitalMove(Player player, Faction faction, int claim, String name) {
        boolean changed = applyMove(player, faction, claim, name);
        player.playSound(player, changed ? Sound.ENTITY_PLAYER_LEVELUP : Sound.ENTITY_VILLAGER_NO, 1f, 1f);
    }

    private static boolean applyMove(Player player, Faction faction, int claim, String name) {
        CapitalResult result = faction.getSettlementHandler().applyFactionCapital(player, claim, name);
        result.getMessage().send(player);
        if (!result.isSuccess()) {
            return false;
        }
        faction.setCapital(claim);
        faction.getProvinceHandler().revalidateClaims();
        return true;
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (pending.remove(event.getPlayer()) != null) {
            FactionManager.getInv().confirming.remove(event.getPlayer());
        }
    }
}
