package io.github.steaf23.bingoreloaded.gameloop.phase;

import io.github.steaf23.bingoreloaded.data.config.BingoOptions;
import io.github.steaf23.bingoreloaded.player.VirtualBingoPlayer;
import io.github.steaf23.bingoreloaded.player.team.BingoTeam;
import io.github.steaf23.bingoreloaded.settings.gamemode.BingoGamemodes;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BingoFinishesTest {
    private final BingoTeam red = new BingoTeam("red", NamedTextColor.RED, Component.text("Red"), Component.empty());
    private final BingoTeam blue = new BingoTeam("blue", NamedTextColor.BLUE, Component.text("Blue"), Component.empty());

    private VirtualBingoPlayer member(BingoTeam team) {
        var player = new VirtualBingoPlayer(UUID.randomUUID(), team.getIdentifier(), null);
        team.addMember(player);
        return player;
    }

    @Test
    void countsEachTeamOnceAndKeepsWinnersInFinishOrder() {
        var goal = BingoOptions.BINGO_TEAMS_TO_FINISH.fromString("2").orElseThrow();
        var results = new BingoFinishes(BingoGamemodes.BINGO, goal, 3);
        var first = member(red);
        var teammate = member(red);
        var next = member(blue);
        var third = member(new BingoTeam("green", NamedTextColor.GREEN, Component.text("Green"), Component.empty()));
        assertTrue(results.record(red));
        assertTrue(red.outOfTheGame);
        assertFalse(results.record(red));
        assertFalse(results.shouldEnd(List.of(first, teammate, next, third)));
        red.removeMember(first);
        assertTrue(results.teams().get(red).contains(first));
        assertTrue(results.record(blue));
        assertTrue(results.shouldEnd(List.of(teammate, next, third)));
        assertEquals(List.of(red, blue), List.copyOf(results.teams().keySet()));
    }

    @Test
    void waitsForLastUnfinishedOnlineTeamEvenIfAllWinnersDisconnect() {
        var goal = BingoOptions.BINGO_TEAMS_TO_FINISH.fromString("100%").orElseThrow();
        var results = new BingoFinishes(BingoGamemodes.BINGO, goal, 3);
        var winner = member(red);
        var unfinished = member(blue);
        assertFalse(results.shouldEnd(List.of()));
        results.record(red);
        assertFalse(results.shouldEnd(List.of(unfinished)));
        assertTrue(results.shouldEnd(List.of(winner)));
        assertTrue(results.shouldEnd(List.of()));
    }

    @Test
    void onlyRegularBingoCanWaitForMultipleTeams() {
        var goal = BingoOptions.BINGO_TEAMS_TO_FINISH.fromString("30%").orElseThrow();
        for (var mode : BingoGamemodes.GAMEMODES.values()) {
            var finishes = new BingoFinishes(mode, goal, 8);
            assertEquals(mode == BingoGamemodes.BINGO ? 3 : 1, finishes.target(), mode.configName());
        }
    }
}
