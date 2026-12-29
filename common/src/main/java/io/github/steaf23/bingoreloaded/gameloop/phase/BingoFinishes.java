package io.github.steaf23.bingoreloaded.gameloop.phase;

import io.github.steaf23.bingoreloaded.data.config.BingoFinishOption;
import io.github.steaf23.bingoreloaded.player.BingoParticipant;
import io.github.steaf23.bingoreloaded.player.team.BingoTeam;
import io.github.steaf23.bingoreloaded.settings.gamemode.BingoGamemode;
import io.github.steaf23.bingoreloaded.settings.gamemode.BingoGamemodes;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.SequencedMap;

final class BingoFinishes {
    private final LinkedHashMap<BingoTeam, List<BingoParticipant>> teams = new LinkedHashMap<>();
    private final int target;

    BingoFinishes(BingoGamemode mode, BingoFinishOption.Goal goal, int startingTeams) {
        target = mode == BingoGamemodes.BINGO ? goal.requiredTeams(startingTeams) : 1;
    }

    int target() {
        return target;
    }

    SequencedMap<BingoTeam, List<BingoParticipant>> teams() {
        return Collections.unmodifiableSequencedMap(teams);
    }

    boolean record(BingoTeam team) {
        // Keep the roster even when a winner leaves the team before settlement.
        if (teams.putIfAbsent(team, List.copyOf(team.getMembers())) != null) {
            return false;
        }
        team.outOfTheGame = true;
        return true;
    }

    boolean shouldEnd(Collection<BingoParticipant> online) {
        return !teams.isEmpty() && (teams.size() >= target
                || online.stream().allMatch(player -> teams.containsKey(player.getTeam())));
    }
}
