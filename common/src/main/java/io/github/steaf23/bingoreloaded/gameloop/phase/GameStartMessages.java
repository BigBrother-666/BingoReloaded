package io.github.steaf23.bingoreloaded.gameloop.phase;

import io.github.steaf23.bingoreloaded.data.config.BingoConfigurationData;
import io.github.steaf23.bingoreloaded.data.config.BingoOptions;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import io.github.steaf23.bingoreloaded.lib.util.ComponentUtils;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.ParsingException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

final class GameStartMessages {
    private final BingoConfigurationData config;
    private final boolean teams;
    private final Set<UUID> earlySpectators = new HashSet<>();
    private boolean sent;

    GameStartMessages(BingoConfigurationData config, boolean teams) {
        this.config = config;
        this.teams = teams;
    }

    boolean isDue(long remaining) {
        return !sent && config.getOptionValue(BingoOptions.GAME_START_MESSAGES_ENABLED)
                && remaining <= config.getOptionValue(BingoOptions.GAME_START_MESSAGES_SECONDS);
    }

    void sendCountdown(Set<PlayerHandle> viewers, Set<UUID> participants) {
        sent = true;
        var playing = render(config.getOptionValue(BingoOptions.PARTICIPANT_START_MESSAGES));
        var watching = render(config.getOptionValue(BingoOptions.SPECTATOR_START_MESSAGES));
        for (PlayerHandle viewer : viewers) {
            if (participants.contains(viewer.uniqueId())) {
                playing.forEach(viewer::sendMessage);
            } else if (!earlySpectators.contains(viewer.uniqueId())) {
                watching.forEach(viewer::sendMessage);
            }
        }
        earlySpectators.clear();
    }

    void sendSpectatorTips(PlayerHandle player) {
        if (!config.getOptionValue(BingoOptions.GAME_START_MESSAGES_ENABLED)) return;
        var lines = render(config.getOptionValue(BingoOptions.SPECTATOR_START_MESSAGES));
        lines.forEach(player::sendMessage);
        // A player can leave their team before the configured countdown second.
        if (!sent && !lines.isEmpty()) earlySpectators.add(player.uniqueId());
    }

    private List<Component> render(List<String> lines) {
        List<Component> result = new ArrayList<>();
        for (String line : lines) {
            int end = line.indexOf(']');
            if (line.startsWith("[") && end > 0) {
                Boolean show = switch (line.substring(1, end)) {
                    case "teams" -> teams;
                    case "teamChat" -> teams && config.getOptionValue(BingoOptions.ENABLE_TEAM_CHAT);
                    case "viewCards" -> config.getOptionValue(BingoOptions.ALLOW_VIEWING_ALL_CARDS);
                    case "multiple" -> config.getOptionValue(BingoOptions.CONFIGURATION) == BingoOptions.PluginConfiguration.MULTIPLE;
                    default -> null;
                };
                if (Boolean.FALSE.equals(show)) continue;
                if (show != null) line = line.substring(end + 1);
            }
            try {
                result.add(ComponentUtils.MINI_BUILDER.deserialize(line));
            } catch (ParsingException | IllegalArgumentException invalidFormat) {
                // A malformed tip must not interrupt CountdownTimer.start().
                result.add(Component.text(line));
            }
        }
        return result;
    }
}
