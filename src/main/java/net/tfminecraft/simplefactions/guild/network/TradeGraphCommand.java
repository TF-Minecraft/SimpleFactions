package net.tfminecraft.simplefactions.guild.network;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.bukkit.command.CommandSender;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.guild.network.TradeGraph.Edge;
import net.tfminecraft.simplefactions.guild.network.TradeGraph.Node;
import net.tfminecraft.simplefactions.utils.Permissions;
import net.tfminecraft.simplefactions.messages.Texts;
import net.tfminecraft.simplefactions.messages.Reply;

/** Staff inspection of the current trade graph, also available from the console. */
public final class TradeGraphCommand {
    private TradeGraphCommand() { }

    public static boolean handle(CommandSender sender, String[] args) {
        if (!Permissions.isAdmin(sender)) {
            Texts.send(sender, "common.no-permission");
            return true;
        }
        if (!Cache.requireProvinces(sender)) return true;
        if (args.length != 1) {
            Texts.send(sender, "command.admin.usage-trade-graph");
            return true;
        }
        TradeGraph graph = TradeGraph.live();
        Texts.send(sender, "command.admin.trade-graph.heading",
                "installations", counted(graph.nodes().size(), "command.admin.trade-graph.one-installation",
                        "command.admin.trade-graph.installations"),
                "connections", counted(graph.edges().size(), "command.admin.trade-graph.one-connection",
                        "command.admin.trade-graph.connections"));
        List<Node> nodes = new ArrayList<>(graph.nodes());
        nodes.sort(Comparator.comparing((Node node) -> shown(node.name()), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Node::ownerFactionId, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Node::installationId, String.CASE_INSENSITIVE_ORDER));
        for (Node node : nodes) {
            Texts.send(sender, "command.admin.trade-graph.installation", "name", shown(node.name()),
                    "faction", node.ownerFactionId(), "kind", node.kind().getDisplayName());
            List<Edge> edges = new ArrayList<>(graph.edgesAt(node));
            edges.sort(Comparator.comparing(
                    (Edge edge) -> shown(edge.other(node).name()), String.CASE_INSENSITIVE_ORDER));
            for (Edge edge : edges) {
                Node other = edge.other(node);
                Texts.send(sender, "command.admin.trade-graph.connection", "name", shown(other.name()),
                        "mode", edge.mode().getKey(), "length", blocks(edge.length()),
                        "provinces", counted(edge.provinces().size(), "command.admin.trade-graph.one-province",
                                "command.admin.trade-graph.provinces"));
            }
        }
        return true;
    }

    private static String shown(String name) {
        return name == null || name.isBlank() ? Texts.word("command.admin.trade-graph.unnamed") : name;
    }

    private static Reply counted(int amount, String one, String several) {
        return amount == 1 ? Reply.of(one) : Reply.of(several, "count", amount);
    }

    private static String blocks(double length) {
        double distance = Double.isFinite(length) ? Math.max(0, length) : 0;
        long whole = Math.round(distance);
        if (Math.abs(distance - whole) < 0.05) {
            return String.valueOf(whole);
        }
        return String.format(Locale.ROOT, "%.1f", distance);
    }
}
