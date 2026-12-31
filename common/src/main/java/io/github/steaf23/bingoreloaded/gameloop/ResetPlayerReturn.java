package io.github.steaf23.bingoreloaded.gameloop;

import io.github.steaf23.bingoreloaded.data.BingoLobby;
import io.github.steaf23.bingoreloaded.data.config.BingoOptions;
import io.github.steaf23.bingoreloaded.data.helper.SerializablePlayer;
import io.github.steaf23.bingoreloaded.lib.api.WorldHandle;
import io.github.steaf23.bingoreloaded.lib.api.WorldPosition;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** Return players once, without the normal leave handler cancelling and rescheduling the teleport. */
final class ResetPlayerReturn {
    private final GameManager manager;

    ResetPlayerReturn(GameManager manager) {
        this.manager = manager;
    }

    boolean handleReconnect(PlayerHandle player, @Nullable BingoSession current) {
        UUID previous = manager.getPlayerData().disconnectedWorld(player.uniqueId());
        if (previous == null || (current != null && current.ownsWorldId(previous))) {
            return false;
        }
        // A same-name replacement can be selected by the server when the old UUID is gone.
        // This player has not joined the new round. Firing its leave handler could end it.
        returnPlayer(player, null);
        return true;
    }

    boolean returnPlayer(PlayerHandle player, @Nullable BingoSession source) {
        try {
            SerializablePlayer saved = manager.getGameConfig().getOptionValue(BingoOptions.SAVE_PLAYER_INFORMATION)
                    ? manager.getPlayerData().readForReturn(player.uniqueId()) : null;
            WorldPosition destination = saved != null && outsideBingo(saved.location)
                    ? saved.location : fallbackDestination();
            if (destination == null) {
                return false;
            }

            player.closeInventory();
            if (!manager.teleportForReturn(player, destination) || manager.getSessionFromWorld(player.world()) != null) {
                return false;
            }
            if (source != null) {
                source.removePlayer(player);
            }
            if (saved != null) {
                saved.applyState(player);
                manager.getPlayerData().removePlayer(player.uniqueId());
            } else {
                player.clearInventory();
                player.setRespawnPoint(null, true);
            }
            return true;
        } catch (RuntimeException e) {
            manager.getPlatform().getComponentLogger().error("Could not return " + player.playerName(), e);
            // A state update can fail after the teleport has already succeeded.
            if (source != null && !source.hasPlayer(player)) {
                manager.getPlayerData().markDisconnected(player.uniqueId(), source.getOverworld().uniqueId());
            }
            return false;
        }
    }

    private boolean outsideBingo(@Nullable WorldPosition position) {
        return position != null && position.world() != null && manager.getSessionFromWorld(position.world()) == null;
    }

    private @Nullable WorldPosition fallbackDestination() {
        BingoLobby lobby = manager.getLobbyData().getCreatedLobby();
        if (lobby != null && outsideBingo(lobby.spawnPosition())) {
            int spread = manager.getGameConfig().getOptionValue(BingoOptions.TELEPORT_TO_LOBBY_SPREAD);
            WorldPosition safe = lobby.destination(manager.getPlatform().safeDestinations(), spread);
            if (safe != null) return safe;
        }
        String name = manager.getGameConfig().getOptionValue(BingoOptions.DEFAULT_WORLD_NAME);
        WorldHandle world = manager.getPlatform().getWorld(name);
        if (world == null || manager.getSessionFromWorld(world) != null) return null;
        var safety = manager.getPlatform().safeDestinations();
        return safety == null ? world.spawnPoint() : safety.nearby(world.spawnPoint());
    }
}
