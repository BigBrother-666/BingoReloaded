package io.github.steaf23.bingoreloaded.gameloop;

import io.github.steaf23.bingoreloaded.BingoReloaded;
import io.github.steaf23.bingoreloaded.data.config.BingoOptions;
import io.github.steaf23.bingoreloaded.data.world.WorldGroup;
import io.github.steaf23.bingoreloaded.lib.api.ServerSoftware;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import io.github.steaf23.bingoreloaded.lib.util.ConsoleMessenger;
import org.apache.commons.io.function.IOSupplier;

import java.io.IOException;

/** One job per finished game. All session and world operations run on the server thread. */
final class PostGameWorldReset {
    private static final int MAX_REBUILD_ATTEMPTS = 3;
    private static final int QUICK_RETURN_ATTEMPTS = 10;

    private final BingoSession session;
    private final WorldGroup original;
    private final ResetPlayerReturn playerReturn;
    private final IOSupplier<WorldGroup> rebuild;
    private final ServerSoftware platform;
    private int evacuationAttempts;
    private int rebuildAttempts;

    PostGameWorldReset(BingoSession session, WorldGroup original, ResetPlayerReturn playerReturn,
                       IOSupplier<WorldGroup> rebuild) {
        this.session = session;
        this.original = original;
        this.playerReturn = playerReturn;
        this.rebuild = rebuild;
        this.platform = original.platform();
    }

    void scheduleLobbyReturn(int restartSeconds) {
        var config = session.getPluginConfig();
        if (config.getOptionValue(BingoOptions.TELEPORT_TO_LOBBY_AFTER_GAME)) {
            double delay = config.getOptionValue(BingoOptions.TELEPORT_TO_LOBBY_DELAY);
            if (delay < restartSeconds) {
                platform.runTask(Math.max(1, (long) (delay * BingoReloaded.ONE_SECOND)), task -> {
                    if (isCurrent()) {
                        evacuate();
                    }
                });
            }
        }
    }

    void start() {
        // Even a zero countdown must allow end-of-game commands and leave events to run.
        platform.runTask(task -> tryReset());
    }

    private boolean isCurrent() {
        return session.getGameManager().getSession(original.worldName()) == session && session.pendingReset() == this;
    }

    private void evacuate() {
        // Disabled dimensions share the overworld UUID. Visit each online player only once.
        for (PlayerHandle player : platform.getOnlinePlayers()) {
            if (session.hasPlayer(player)) {
                playerReturn.returnPlayer(player, session);
            }
        }
    }

    private void tryReset() {
        if (!isCurrent()) {
            return;
        }
        if (!original.getPlayers().isEmpty()) {
            evacuate();
            evacuationAttempts++;
            // Give delayed leave handlers time to finish. Back off if another plugin blocks travel.
            long delay = 2;
            if (!original.getPlayers().isEmpty()) {
                if (evacuationAttempts == QUICK_RETURN_ATTEMPTS) {
                    ConsoleMessenger.warn("Waiting for players to leave before resetting worlds. Check the lobby and defaultWorldName.", original.worldName());
                }
                delay = evacuationAttempts < QUICK_RETURN_ATTEMPTS ? BingoReloaded.ONE_SECOND : 10 * BingoReloaded.ONE_SECOND;
            }
            platform.runTask(delay, task -> tryReset());
            return;
        }

        WorldGroup replacement;
        try {
            replacement = rebuild.get();
        } catch (IOException e) {
            platform.getComponentLogger().warn("Could not reset " + original.worldName(), e);
            if (++rebuildAttempts < MAX_REBUILD_ATTEMPTS) {
                platform.runTask(rebuildAttempts * BingoReloaded.ONE_SECOND, task -> tryReset());
                return;
            }
            ConsoleMessenger.error("Reset failed after retries. Reopening the original map", original.worldName());
            replacement = original;
        } catch (RuntimeException e) {
            platform.getComponentLogger().error("Keeping session closed: " + original.worldName(), e);
            return;
        }
        if (isCurrent()) {
            session.finishWorldReset(replacement);
            if (replacement != original) {
                ConsoleMessenger.log("World reset complete", original.worldName());
            }
        }
    }
}
