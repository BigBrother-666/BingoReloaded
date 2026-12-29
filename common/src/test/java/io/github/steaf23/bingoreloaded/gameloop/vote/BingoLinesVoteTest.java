package io.github.steaf23.bingoreloaded.gameloop.vote;

import io.github.steaf23.bingoreloaded.cards.CardSize;
import io.github.steaf23.bingoreloaded.settings.gamemode.BingoGamemodes;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.github.steaf23.bingoreloaded.gameloop.vote.VoteTicket.*;
import static org.junit.jupiter.api.Assertions.*;

class BingoLinesVoteTest {
    private VoteTicket vote(String lines) {
        var vote = new VoteTicket();
        assertTrue(vote.addVote(CATEGORY_BINGO_LINES, lines));
        return vote;
    }

    @Test
    void countsEachPlayersLatestChoiceAndIgnoresRemovedOptions() {
        var first = vote("2");
        assertTrue(first.addVote(CATEGORY_BINGO_LINES, "3"));
        assertFalse(first.addVote(CATEGORY_BINGO_LINES, "0"));
        assertFalse(first.addVote(CATEGORY_BINGO_LINES, "13"));
        assertFalse(first.addVote(CATEGORY_BINGO_LINES, "xyz"));
        var votes = List.of(first, vote("2"), vote("3"));
        var result = getVoteResult(votes, List.of("2", "3"));
        assertEquals(3, CATEGORY_BINGO_LINES.getValidResultOrNull(result));
        assertEquals("2", getVoteResult(votes, List.of("2")).getVote(CATEGORY_BINGO_LINES));
        assertTrue(getVoteResult(votes, List.of()).isEmpty());
        assertTrue(getVoteResult(List.of(), List.of("2")).isEmpty());
    }

    @Test
    void simultaneousSizeAndModeVotesDoNotOverwriteTheLineVote() {
        var first = vote("10");
        assertFalse(first.addVote(CATEGORY_GAMEMODE, "regular"));
        assertTrue(first.addVote(CATEGORY_GAMEMODE, "bingo"));
        assertTrue(first.addVote(CATEGORY_CARDSIZE, "3"));
        var result = getVoteResult(List.of(first, vote("12"), vote("1"), vote("12"), vote("10")), List.of("1", "10", "12"));
        assertSame(BingoGamemodes.BINGO, CATEGORY_GAMEMODE.getValidResultOrNull(result));
        assertSame(CardSize.X3, CATEGORY_CARDSIZE.getValidResultOrNull(result));
        assertTrue(List.of("10", "12").contains(result.getVote(CATEGORY_BINGO_LINES)));
    }
}
