package io.github.steaf23.bingoreloaded.menu;

import io.github.steaf23.bingoreloaded.data.BingoMessage;
import io.github.steaf23.bingoreloaded.player.team.BingoTeam;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import java.util.ArrayList;
import java.util.List;

public final class TeamCardLore {
    private static final Component COMPLETED = Component.text("✔", NamedTextColor.GREEN);
    // A bullet plus a space matches the check mark's width in Minecraft's default font.
    private static final Component INCOMPLETE = Component.text("• ", NamedTextColor.GRAY);

    private TeamCardLore() {}

    public static List<Component> build(BingoTeam team) {
        var card = team.getCard().orElse(null);
        if (card == null) {
            return List.of();
        }

        List<Component> lore = new ArrayList<>();
        lore.add(BingoMessage.GAME_SCOREBOARD_TITLE.asPhrase().colorIfAbsent(NamedTextColor.GRAY)
                .append(Component.space()).append(Component.text(card.getCompleteCount(team), NamedTextColor.GREEN)));

        int width = card.size.size;
        var tasks = card.getTasks();
        for (int row = 0; row < width; row++) {
            var line = Component.text();
            for (int column = 0; column < width; column++) {
                if (column > 0) {
                    line.append(Component.space());
                }
                int index = row * width + column;
                boolean completed = index < tasks.size() && tasks.get(index).isCompletedByTeam(team);
                line.append(completed ? COMPLETED : INCOMPLETE);
            }
            lore.add(line.build());
        }

        lore.add(BingoMessage.SHOW_TEAM_CARD_DETAILS.asPhrase().colorIfAbsent(NamedTextColor.YELLOW));
        return lore;
    }
}
