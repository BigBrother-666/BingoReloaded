package io.github.steaf23.bingoreloaded.cards;

import io.github.steaf23.bingoreloaded.api.CardDisplayInfo;
import io.github.steaf23.bingoreloaded.api.CardMenu;
import io.github.steaf23.bingoreloaded.data.BingoMessage;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import io.github.steaf23.bingoreloaded.menu.TeamCardLore;
import io.github.steaf23.bingoreloaded.player.VirtualBingoPlayer;
import io.github.steaf23.bingoreloaded.player.team.BingoTeam;
import io.github.steaf23.bingoreloaded.tasks.GameTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class BingoTaskCardTest {
    private final BingoTeam team = new BingoTeam("red", NamedTextColor.RED, Component.text("Red"), Component.empty());
    private final VirtualBingoPlayer player = new VirtualBingoPlayer(UUID.randomUUID(), "player", null);

    private BingoTaskCard makeCard(CardSize size, int goal) {
        team.addMember(player);
        var card = new BingoTaskCard(new TestMenu(), size, goal, null);
        card.setTasks(IntStream.range(0, size.fullCardSize).mapToObj(i -> GameTask.simpleItemTask(null, 1)).toList());
        return card;
    }

    private void complete(BingoTaskCard card, int... positions) {
        for (int index : positions) {
            assertTrue(card.getTasks().get(index).complete(player, 0));
        }
    }

    @Test
    void previewShowsOnlyTheSelectedTeamsProgressInCardOrder() {
        var card = makeCard(CardSize.X3, 1);
        team.setCard(card);
        var other = new BingoTeam("blue", NamedTextColor.BLUE, Component.empty(), Component.empty());
        other.setCard(card);
        complete(card, 1, 5, 6);

        var plain = PlainTextComponentSerializer.plainText();
        var lore = TeamCardLore.build(team);
        assertEquals(plain.serialize(BingoMessage.GAME_SCOREBOARD_TITLE.asPhrase()) + " 3", plain.serialize(lore.getFirst()));
        assertEquals(List.of("•✔•", "••✔", "✔••"), lore.subList(1, 4).stream()
                .map(line -> plain.serialize(line).replace(" ", "")).toList());
        assertEquals(plain.serialize(BingoMessage.SHOW_TEAM_CARD_DETAILS.asPhrase()), plain.serialize(lore.getLast()));
        assertTrue(TeamCardLore.build(other).subList(1, 4).stream()
                .allMatch(line -> plain.serialize(line).replace(" ", "").equals("•••")));
    }

    @Test
    void previewUsesTheFullFiveByFiveCard() {
        assertTrue(TeamCardLore.build(team).isEmpty());
        var card = makeCard(CardSize.X5, 1);
        team.setCard(card);
        complete(card, 24);
        var lore = TeamCardLore.build(team);
        assertEquals(7, lore.size());
        assertEquals("••••✔", PlainTextComponentSerializer.plainText().serialize(lore.get(5)).replace(" ", ""));
    }

    @Test
    void bothDiagonalDirectionsWorkForOneLine() {
        var down = makeCard(CardSize.X5, 1);
        var up = down.copy(null);
        complete(down, 0, 6, 12, 18, 24);
        complete(up, 4, 8, 12, 16, 20);
        assertTrue(down.hasTeamWon(team));
        assertTrue(up.hasTeamWon(team));
    }

    @Test
    void sharedCenterCompletesFourLinesAtOnce() {
        var original = makeCard(CardSize.X5, 3);
        var card = original.copy(null);
        complete(card, 0, 6, 18, 24, 4, 8, 16, 20, 10, 11, 13, 14, 2, 7, 17, 22);
        assertEquals(0, card.completedLines(team));
        complete(card, 12);
        assertEquals(4, card.completedLines(team));
        assertTrue(card.hasTeamWon(team));
        assertFalse(card.hasTeamWon(new BingoTeam("blue", NamedTextColor.BLUE, Component.empty(), Component.empty())));
        assertFalse(original.hasTeamWon(team));
    }

    @Test
    void copyKeepsGoalAndCountsEachLineOnce() {
        var card = makeCard(CardSize.X3, 3).copy(null);
        complete(card, 0, 1, 2, 3, 6);
        assertEquals(2, card.completedLines(team));
        assertFalse(card.hasTeamWon(team));
        complete(card, 4);
        assertEquals(3, card.completedLines(team));
        assertTrue(card.hasTeamWon(team));
    }

    @Test
    void everySizeCanReachItsMaximum() {
        for (CardSize size : CardSize.values()) {
            int maximum = size == CardSize.X3 ? 8 : 12;
            assertEquals(maximum, size.maxLines());
            var card = makeCard(size, maximum);
            complete(card, IntStream.range(1, size.fullCardSize).toArray());
            assertFalse(card.hasTeamWon(team));
            complete(card, 0);
            assertEquals(maximum, card.completedLines(team));
            assertTrue(card.hasTeamWon(team));
        }
    }

    private static class TestMenu implements CardMenu {
        @Override public void setInfo(Component title, Component... description) {}
        @Override public void updateTasks(List<GameTask> tasks) {}
        @Override public void open(PlayerHandle player) {}
        @Override public List<GameTask> getTasks() { return List.of(); }
        @Override public CardMenu copy(Component title) { return new TestMenu(); }
        @Override public CardDisplayInfo displayInfo() { return null; }
    }
}
