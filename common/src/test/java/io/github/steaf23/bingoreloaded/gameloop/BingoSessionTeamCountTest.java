package io.github.steaf23.bingoreloaded.gameloop;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BingoSessionTeamCountTest {
    @ParameterizedTest
    @CsvSource({
            // online, endWithOneTeam, maxTeams, multipleFinishers, shouldEnd
            "0, false, 4, false, true",
            "0, true,  4, false, true",
            "0, false, 1, false, true",
            "0, true,  1, false, true",
            "0, false, 4, true,  true",
            "1, false, 4, false, false",
            "1, true,  4, false, true",
            "1, true,  1, false, false",
            "1, true,  4, true,  false",
            "2, true,  4, false, false",
            "2, false, 4, false, false"
    })
    void checksRemainingTeams(long online, boolean endWithOneTeam, int maxTeams,
                              boolean multipleFinishers, boolean shouldEnd) {
        assertEquals(shouldEnd, BingoSession.shouldEndForTeamCount(
                online, endWithOneTeam, maxTeams, multipleFinishers));
    }
}
