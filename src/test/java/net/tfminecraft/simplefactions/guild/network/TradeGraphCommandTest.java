package net.tfminecraft.simplefactions.guild.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import net.tfminecraft.simplefactions.testsupport.Said;
import org.junit.jupiter.api.extension.ExtendWith;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.tfminecraft.simplefactions.Cache;
import net.tfminecraft.simplefactions.enums.Terrain;
import net.tfminecraft.simplefactions.guild.network.TradeGraphBuilder.ProvinceData;
import net.tfminecraft.simplefactions.guild.network.TradeGraphBuilder.Site;
import net.tfminecraft.simplefactions.installation.Installation;
import net.tfminecraft.simplefactions.installation.InstallationKind;
import net.tfminecraft.simplefactions.utils.Permissions;

@ExtendWith(Said.class)
class TradeGraphCommandTest {
    private boolean provincesWereEnabled;

    @BeforeEach
    void enableProvinces() {
        provincesWereEnabled = Cache.provincesEnabled;
        Cache.provincesEnabled = true;
        TradeGraph.setLiveForTests(null);
    }

    @AfterEach
    void restore() {
        TradeGraph.setLiveForTests(null);
        Cache.provincesEnabled = provincesWereEnabled;
    }

    @Test
    void aSenderWithoutPermissionIsRefused() {
        CommandSender sender = mock(CommandSender.class);

        assertTrue(TradeGraphCommand.handle(sender, new String[] {"tradegraph"}));

        Said.refused(sender, "You do not have access to this command");
        Said.total(1, sender);
    }

    @Test
    void staffOnTheConsoleSeeEachNetworkNodeAndEdge() {
        CommandSender sender = admin();
        TradeGraph.setLiveForTests(sample());

        assertTrue(TradeGraphCommand.handle(sender, new String[] {"tradegraph"}));

        assertEquals(List.of(
                "Trade graph. 2 installations, 1 connection.",
                "■ a alpha, port",
                "  b, sea, 500 blocks, 2 provinces",
                "■ b beta, port",
                "  a, sea, 500 blocks, 2 provinces"), Said.all(sender));
    }

    @Test
    void extraWordsShowTheUsageAndAnEmptyGraphSaysSo() {
        CommandSender sender = admin();

        assertTrue(TradeGraphCommand.handle(sender, new String[] {"tradegraph", "more"}));
        Said.told(sender, "Usage: /faction tradegraph");

        assertTrue(TradeGraphCommand.handle(sender, new String[] {"tradegraph"}));
        Said.told(sender, "Trade graph. 0 installations, 0 connections.");
    }

    @Test
    void theCommandWaitsUntilProvincesAreEnabled() {
        CommandSender sender = admin();
        Cache.provincesEnabled = false;
        TradeGraph.setLiveForTests(sample());

        assertTrue(TradeGraphCommand.handle(sender, new String[] {"tradegraph"}));

        Said.refused(sender, "Provinces are disabled on this server");
        Said.total(1, sender);
    }

    private static CommandSender admin() {
        CommandSender sender = mock(CommandSender.class);
        when(sender.hasPermission(Permissions.Permission_Admin)).thenReturn(true);
        return sender;
    }

    private static TradeGraph sample() {
        Map<Integer, ProvinceData> provinces = new HashMap<>();
        provinces.put(1, new ProvinceData(Terrain.PLAINS, java.util.Set.of(2)));
        provinces.put(2, new ProvinceData(Terrain.SEA, java.util.Set.of(1, 3)));
        provinces.put(3, new ProvinceData(Terrain.SEA, java.util.Set.of(2, 4)));
        provinces.put(4, new ProvinceData(Terrain.PLAINS, java.util.Set.of(3)));
        return TradeGraphBuilder.build(List.of(
                new Site("alpha", new Installation("a", "a", InstallationKind.PORT, 1, 0, 0, 1L), true),
                new Site("beta", new Installation("b", "b", InstallationKind.PORT, 4, 300, 400, 1L), true)),
                provinces, (from, to) -> Optional.empty(), point -> 0);
    }

    @Test
    void multipleConnectionsAreSortedAndFractionalDistancesRemainReadable() {
        Map<Integer, ProvinceData> provinces = Map.of(
            1, new ProvinceData(Terrain.PLAINS, java.util.Set.of(2)),
            2, new ProvinceData(Terrain.SEA, java.util.Set.of(1, 3)),
            3, new ProvinceData(Terrain.SEA, java.util.Set.of(2, 4)),
            4, new ProvinceData(Terrain.PLAINS, java.util.Set.of(3)));
        TradeGraph.setLiveForTests(TradeGraphBuilder.build(List.of(
            new Site("alpha", new Installation("a", "a", InstallationKind.PORT, 1, 0, 0, 1L), true),
            new Site("gamma", new Installation("c", "c", InstallationKind.PORT, 4, 400, 0, 1L), true),
            new Site("beta", new Installation("b", "b", InstallationKind.PORT, 4, 300, 401, 1L), true)),
            provinces, (from, to) -> Optional.empty(), point -> 0));
        CommandSender sender = admin();
        assertTrue(TradeGraphCommand.handle(sender, new String[] {"tradegraph"}));
        List<String> lines = Said.all(sender);
        int b = lines.indexOf("  b, sea, 500.8 blocks, 2 provinces");
        int c = lines.indexOf("  c, sea, 400 blocks, 2 provinces");
        assertTrue(b >= 0, lines.toString());
        assertTrue(c > b, lines.toString());
    }

}
