package net.tfminecraft.simplefactions.managers;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.tfminecraft.simplefactions.SimpleFactions;
import net.tfminecraft.simplefactions.guild.TestCharacters;
import net.tfminecraft.simplefactions.inactivity.InactivityService;
import net.tfminecraft.simplefactions.objects.Faction;
import net.tfminecraft.simplefactions.testsupport.FactionDomainFixture;
import net.tfminecraft.simplefactions.vehicles.maintenance.VehicleUpkeepService;
import net.tfminecraft.tlibs.character.CharacterSessionEndEvent;
import net.tfminecraft.tlibs.character.CharacterSessionStartEvent;

class OverProvinceCapWarningTest {
    private FactionDomainFixture fixture;
    private TestCharacters characters;
    private FactionManager manager;
    private Faction realm;
    private Player leader;

    @BeforeEach
    void setUp() {
        FactionManager.clearOverProvinceCapWarnings();
        fixture = new FactionDomainFixture();
        characters = TestCharacters.install();
        manager = new FactionManager();
        String leaderKey = characters.character(UUID.randomUUID(), "King Aldric");
        realm = fixture.saved("realm", leaderKey);
        realm.getProvinces().add(1);
        leader = fixture.player("ruler");
        characters.play(leader, leaderKey);
        FactionManager.useClock(java.time.Clock.fixed(java.time.Instant.ofEpochMilli(3_600_000L), java.time.ZoneOffset.UTC));
    }

    @AfterEach
    void tearDown() {
        FactionManager.clearOverProvinceCapWarnings();
        FactionManager.useClock(java.time.Clock.systemUTC());
        fixture.close();
    }

    @Test
    void warnsAtMostOncePerSessionAndResetsOnQuitOrCharacterSwitch() {
        VehicleUpkeepService upkeep = mock(VehicleUpkeepService.class);
        when(SimpleFactions.getInstance().getVehicleUpkeepService()).thenReturn(upkeep);
        PlayerManager playerManager = new PlayerManager();

        try (MockedStatic<TitleManager> titles = mockStatic(TitleManager.class);
             MockedStatic<InactivityService> inactivity = mockStatic(InactivityService.class)) {
            titles.when(() -> TitleManager.overProvinceCap(realm)).thenReturn(true);

            // First 5-minute tick warns once.
            FactionManager.timer = 299;
            manager.time();
            // Second and third 5-minute ticks in the same session do not repeat.
            FactionManager.timer = 599;
            manager.time();
            FactionManager.timer = 899;
            manager.time();

            verify(leader, times(1)).sendMessage(
                    "§cYou are over your province cap! Other nations can steal your provinces from you!");
            verify(leader, times(1)).sendMessage(
                    "§cGet more prestige or unclaim provinces to counteract this!");

            // Disconnect resets the session gate.
            PlayerQuitEvent quit = mock(PlayerQuitEvent.class);
            when(quit.getPlayer()).thenReturn(leader);
            playerManager.quitEvent(quit);

            FactionManager.timer = 1199;
            manager.time();
            verify(leader, times(2)).sendMessage(
                    "§cYou are over your province cap! Other nations can steal your provinces from you!");

            // Character session end resets the session gate too.
            CharacterSessionEndEvent end = mock(CharacterSessionEndEvent.class);
            when(end.getPlayer()).thenReturn(leader);
            playerManager.characterEnd(end);

            FactionManager.timer = 1499;
            manager.time();
            verify(leader, times(3)).sendMessage(
                    "§cYou are over your province cap! Other nations can steal your provinces from you!");

            // Character session start also resets the session gate.
            CharacterSessionStartEvent start = mock(CharacterSessionStartEvent.class);
            when(start.getPlayer()).thenReturn(leader);
            playerManager.characterStart(start);

            FactionManager.timer = 1799;
            manager.time();
            verify(leader, times(4)).sendMessage(
                    "§cYou are over your province cap! Other nations can steal your provinces from you!");
        }
    }
}
