package io.github.steaf23.bingoreloaded.settings;

import io.github.steaf23.bingoreloaded.cards.CardSize;
import io.github.steaf23.bingoreloaded.data.config.BingoConfigurationData;
import io.github.steaf23.bingoreloaded.data.config.BingoOptions;
import io.github.steaf23.bingoreloaded.gameloop.vote.VoteTicket;
import io.github.steaf23.bingoreloaded.lib.data.core.tag.TagDataAccessor;
import io.github.steaf23.bingoreloaded.settings.gamemode.BingoGamemodes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BingoLineGoalTest {
    private final BingoConfigurationData config = new BingoConfigurationData(new TagDataAccessor(null, "config", false));
    private final BingoSettingsBuilder lobby = new BingoSettingsBuilder(config, ignored -> {})
            .cardSize(CardSize.X5).mode(BingoGamemodes.BINGO);

    @Test
    void resolvesModeAndSizeBeforeCappingTheVotedGoal() {
        config.setOptionValue(BingoOptions.BINGO_LINES_TO_WIN, 2);
        var result = new VoteTicket();
        result.addVote(VoteTicket.CATEGORY_BINGO_LINES, "10");
        result.addVote(VoteTicket.CATEGORY_CARDSIZE, "3");
        var small = lobby.applyVoteResult(result);
        assertEquals(10, small.requestedBingoLines());
        assertEquals(8, small.view().bingoLinesToWin());
        result.addVote(VoteTicket.CATEGORY_CARDSIZE, "5");
        assertEquals(10, lobby.applyVoteResult(result).view().bingoLinesToWin());
        result.addVote(VoteTicket.CATEGORY_GAMEMODE, "lockout");
        assertEquals(1, lobby.applyVoteResult(result).view().bingoLinesToWin());
        assertEquals(2, lobby.view().bingoLinesToWin());
    }

    @Test
    void sizeVoteUsesUncappedDefaultAndReloadOnlyAffectsNextGame() {
        config.setOptionValue(BingoOptions.BINGO_LINES_TO_WIN, 11);
        lobby.cardSize(CardSize.X3);
        assertEquals(8, lobby.view().bingoLinesToWin());
        var result = new VoteTicket();
        result.addVote(VoteTicket.CATEGORY_CARDSIZE, "5");
        var game = lobby.applyVoteResult(result).view();
        config.setOptionValue(BingoOptions.BINGO_LINES_TO_WIN, 3);
        assertEquals(11, game.bingoLinesToWin());
        assertEquals(3, lobby.view().bingoLinesToWin());
    }
}
