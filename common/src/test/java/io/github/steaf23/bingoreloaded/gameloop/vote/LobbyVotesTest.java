package io.github.steaf23.bingoreloaded.gameloop.vote;

import io.github.steaf23.bingoreloaded.data.config.BingoConfigurationData;
import io.github.steaf23.bingoreloaded.data.config.BingoConfigurationData.VoteList;
import io.github.steaf23.bingoreloaded.data.config.BingoOptions;
import io.github.steaf23.bingoreloaded.lib.data.core.tag.TagDataAccessor;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static io.github.steaf23.bingoreloaded.gameloop.vote.VoteTicket.*;
import static org.junit.jupiter.api.Assertions.*;

class LobbyVotesTest {
    private final BingoConfigurationData config = new BingoConfigurationData(new TagDataAccessor(null, "config", false));
    private final LobbyVotes votes = new LobbyVotes(config);
    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();

    LobbyVotesTest() {
        config.setOptionValueForce(BingoOptions.VOTE_LIST, ignored -> new VoteList(
                List.of("bingo", "lockout"), List.of(), List.of(), List.of("3", "5"), List.of("2", "3")));
    }

    @Test
    void tiesKeepThePreviousLeaderUntilAnotherChoiceOvertakesIt() {
        assertTrue(votes.preview().leaders().isEmpty());
        assertTrue(votes.cast(first, CATEGORY_BINGO_LINES, "3"));
        assertFalse(votes.cast(first, CATEGORY_BINGO_LINES, "3"));
        assertEquals("3", votes.preview().leaders().getVote(CATEGORY_BINGO_LINES));
        assertTrue(votes.cast(second, CATEGORY_BINGO_LINES, "2"));
        var tie = votes.preview();
        assertEquals("3", tie.leaders().getVote(CATEGORY_BINGO_LINES));
        assertEquals(1, tie.count(CATEGORY_BINGO_LINES));
        assertEquals(0, tie.count(CATEGORY_CARDSIZE));
        assertTrue(List.of("2", "3").contains(votes.result().getVote(CATEGORY_BINGO_LINES)));
        assertEquals("3", votes.preview().leaders().getVote(CATEGORY_BINGO_LINES));

        assertTrue(votes.cast(first, CATEGORY_BINGO_LINES, "2"));
        var changed = votes.preview();
        assertEquals("2", changed.leaders().getVote(CATEGORY_BINGO_LINES));
        assertEquals(2, changed.count(CATEGORY_BINGO_LINES));
        assertEquals(0, changed.tally().count(CATEGORY_BINGO_LINES, "3"));
        assertTrue(votes.cast(second, CATEGORY_BINGO_LINES, "3"));
        assertEquals("2", votes.preview().leaders().getVote(CATEGORY_BINGO_LINES));
    }

    @Test
    void leavingRemovesEveryChoiceFromBothPreviewAndFinalResult() {
        votes.cast(first, CATEGORY_GAMEMODE, "lockout");
        votes.cast(first, CATEGORY_CARDSIZE, "3");
        votes.cast(first, CATEGORY_BINGO_LINES, "3");
        votes.preview();
        votes.cast(second, CATEGORY_BINGO_LINES, "2");
        assertTrue(votes.remove(first));
        assertFalse(votes.remove(first));
        var remaining = votes.preview();
        assertEquals(0, remaining.count(CATEGORY_GAMEMODE));
        assertEquals(0, remaining.count(CATEGORY_CARDSIZE));
        assertEquals("2", remaining.leaders().getVote(CATEGORY_BINGO_LINES));
        assertEquals(1, remaining.count(CATEGORY_BINGO_LINES));
        assertFalse(votes.result().containsCategory(CATEGORY_GAMEMODE));
        assertEquals("2", votes.result().getVote(CATEGORY_BINGO_LINES));
        assertTrue(votes.remove(second));
        assertTrue(votes.preview().leaders().isEmpty());
        assertTrue(votes.result().isEmpty());
    }

    @Test
    void reloadFiltersRemovedOptionsAndDisablingVotingRestoresTheDefaults() {
        votes.cast(first, CATEGORY_GAMEMODE, "bingo");
        votes.cast(first, CATEGORY_CARDSIZE, "3");
        votes.cast(first, CATEGORY_BINGO_LINES, "2");
        assertEquals(1, votes.preview().count(CATEGORY_CARDSIZE));
        config.setOptionValueForce(BingoOptions.VOTE_LIST, ignored -> new VoteList(
                List.of("bingo"), List.of(), List.of(), List.of("5"), List.of("3")));
        assertFalse(votes.cast(second, CATEGORY_CARDSIZE, "3"));
        assertEquals(0, votes.preview().count(CATEGORY_CARDSIZE));
        assertEquals(0, votes.preview().count(CATEGORY_BINGO_LINES));
        assertEquals(1, votes.preview().count(CATEGORY_GAMEMODE));
        assertFalse(votes.result().containsCategory(CATEGORY_BINGO_LINES));
        config.setOptionValue(BingoOptions.USE_VOTE_SYSTEM, false);
        assertFalse(votes.cast(second, CATEGORY_CARDSIZE, "5"));
        assertTrue(votes.preview().leaders().isEmpty());
        assertTrue(votes.result().isEmpty());
    }
}
