package io.github.steaf23.bingoreloaded.gameloop.vote;

import io.github.steaf23.bingoreloaded.data.BingoMessage;
import io.github.steaf23.bingoreloaded.data.config.BingoConfigurationData.VoteList;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.jetbrains.annotations.NotNull;

import java.util.List;

final class BingoLinesCategory extends VoteCategory<Integer> {
    BingoLinesCategory() {
        super("bingolines", BingoMessage.OPTIONS_BINGO_LINES.asPhrase());
    }

    @Override
    @NotNull List<String> getValidValues() {
        return VoteList.LINE_COUNTS;
    }

    @Override
    Integer createResultForValue(String value) {
        return Integer.valueOf(value);
    }

    @Override
    public Component getValueComponent(String value) {
        return BingoMessage.bingoLines(Integer.parseInt(value)).color(NamedTextColor.YELLOW);
    }
}
