package io.github.steaf23.bingoreloaded.player;

import io.github.steaf23.bingoreloaded.data.BingoMessage;
import io.github.steaf23.bingoreloaded.lib.api.SafeDestinations;
import io.github.steaf23.bingoreloaded.lib.api.ServerSoftware;
import io.github.steaf23.bingoreloaded.lib.api.WorldPosition;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import net.kyori.adventure.text.format.NamedTextColor;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

public class PlayerRespawnManager {
    private final Map<UUID, Death> deaths = new HashMap<>();
    private final ServerSoftware platform;
    private final long periodMillis;
    private final LongSupplier clock;

    public PlayerRespawnManager(ServerSoftware platform, int respawnPeriodSeconds) {
        this(platform, respawnPeriodSeconds, System::currentTimeMillis);
    }

    PlayerRespawnManager(ServerSoftware platform, int respawnPeriodSeconds, LongSupplier clock) {
        this.platform = platform;
        this.periodMillis = respawnPeriodSeconds * 1000L;
        this.clock = clock;
    }

    private enum State { READY, PENDING, WARNED }

    private static final class Death {
        final WorldPosition location;
        final long expiresAt;
        State state = State.READY;

        Death(WorldPosition location, long expiresAt) {
            this.location = location;
            this.expiresAt = expiresAt;
        }
    }

    public void addPlayer(UUID playerId, WorldPosition deathLocation) {
        deaths.put(playerId, new Death(deathLocation, clock.getAsLong() + periodMillis));
    }

    private Death activeDeath(UUID id) {
        Death death = deaths.get(id);
        if (death != null && clock.getAsLong() >= death.expiresAt) {
            deaths.remove(id);
            return null;
        }
        return death;
    }

    public Optional<WorldPosition> removeDeadPlayer(UUID playerId) {
        return Optional.ofNullable(deaths.remove(playerId)).map(death -> death.location);
    }

    public Optional<WorldPosition> deathLocation(UUID playerId) {
        return Optional.ofNullable(activeDeath(playerId)).map(death -> death.location);
    }

    public void returnAfterDeath(PlayerHandle player, Predicate<PlayerHandle> inGame) {
        UUID id = player.uniqueId();
        Death death = activeDeath(id);
        if (death == null) {
            BingoMessage.RESPAWN_EXPIRED.sendToAudience(player, NamedTextColor.RED);
            return;
        }
        if (death.state == State.PENDING) return;
        SafeDestinations safety = platform.safeDestinations();
        if (safety == null) {
            deaths.remove(id);
            player.teleportAsync(death.location);
            return;
        }

        boolean force = death.state == State.WARNED;
        death.state = State.PENDING;
        CompletableFuture.completedFuture(death.location)
                .thenCompose(location -> force ? safety.prepareDeathLocation(location) : safety.afterDeath(location))
                .whenComplete((destination, failure) -> {
                    if (failure != null) platform.getComponentLogger().warn("Could not prepare death return", failure);
                    PlayerHandle current = platform.getPlayerFromUniqueId(id);
                    death.state = State.READY;
                    if (current == null || !inGame.test(current)) return;
                    Death recorded = activeDeath(id);
                    if (recorded == null) {
                        BingoMessage.RESPAWN_EXPIRED.sendToAudience(current, NamedTextColor.RED);
                    } else if (recorded != death) {
                        // A newer death supersedes both the search and its confirmation.
                        return;
                    } else if (failure != null || (force && destination == null)) {
                        BingoMessage.RESPAWN_FAILED.sendToAudience(current, NamedTextColor.RED);
                    } else if (destination == null) {
                        BingoMessage.RESPAWN_UNSAFE.sendToAudience(current, NamedTextColor.RED);
                        death.state = State.WARNED;
                    } else if (current.teleportBlocking(destination)) {
                        deaths.remove(id, death);
                    } else {
                        BingoMessage.RESPAWN_FAILED.sendToAudience(current, NamedTextColor.RED);
                    }
                });
    }
}
