package io.github.steaf23.bingoreloaded.cards;

import io.github.steaf23.bingoreloaded.api.CardMenu;
import io.github.steaf23.bingoreloaded.data.BingoMessage;
import io.github.steaf23.bingoreloaded.player.team.BingoTeam;
import io.github.steaf23.bingoreloaded.settings.gamemode.BingoGamemode;
import io.github.steaf23.bingoreloaded.settings.gamemode.BingoGamemodes;
import io.github.steaf23.bingoreloaded.tasks.GameTask;
import io.github.steaf23.bingoreloaded.tasks.tracker.TaskProgressTracker;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class BingoTaskCard extends TaskCard
{

    private final int linesToWin;

    public BingoTaskCard(CardMenu menu, CardSize size, int linesToWin, TaskProgressTracker progressTracker) {
        super(menu, size, progressTracker);
        this.linesToWin = linesToWin;
        menu.setInfo(BingoMessage.INFO_REGULAR_NAME.asPhrase(),
                BingoMessage.INFO_BINGO_GOAL.asMultiline(BingoMessage.bingoLines(linesToWin)));
    }

    @Override
    public BingoGamemode getMode() {
        return BingoGamemodes.BINGO;
    }

    @Override
    public boolean hasTeamWon(BingoTeam team) {
        return completedLines(team) >= linesToWin;
    }

    public int completedLines(BingoTeam team) {
        int width = size.size;
        int lines = 0;
        for (int i = 0; i < width; i++) {
            if (isLineComplete(team, i * width, 1)) lines++;
            if (isLineComplete(team, i, width)) lines++;
        }
        if (isLineComplete(team, 0, width + 1)) lines++;
        if (isLineComplete(team, width - 1, width - 1)) lines++;
        return lines;
    }

    private boolean isLineComplete(BingoTeam team, int start, int step) {
        for (int i = 0; i < size.size; i++) {
            if (!getTasks().get(start + i * step).isCompletedByTeam(team)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public BingoTaskCard copy(@Nullable Component alternateTitle) {
        BingoTaskCard card = new BingoTaskCard(menu.copy(alternateTitle), this.size, linesToWin, getProgressTracker());
        List<GameTask> newTasks = new ArrayList<>();
        for (GameTask slot : getTasks()) {
            newTasks.add(slot.copy());
        }
        card.setTasks(newTasks);
        return card;
    }

    @Override
    public boolean canGenerateSeparateCards() {
        return true;
    }
}
