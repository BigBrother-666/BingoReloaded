package io.github.steaf23.bingoreloaded.data.world;

import io.github.steaf23.bingoreloaded.lib.api.ServerSoftware;
import io.github.steaf23.bingoreloaded.lib.api.WorldPosition;
import io.github.steaf23.bingoreloaded.lib.api.WorldHandle;
import io.github.steaf23.bingoreloaded.lib.api.player.PlayerHandle;
import net.kyori.adventure.audience.Audience;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * A world group represents a group of 3 worlds, world_name, world_name_nether and world_name_the_end
 * These worlds are saved in the plugin's data folder under the name worlds
 * If the nether or end are disabled, they will be stored with the same UUID as the overworld.
 */
public record WorldGroup(ServerSoftware platform, String worldName, UUID overworldId, UUID netherId, UUID endId)
{
    public boolean teleportPlayer(PlayerHandle player) {
        WorldHandle world = getOverworld();
        if (world == null) return false;
        var safety = platform.safeDestinations();
        WorldPosition spawn = world.spawnPoint();
        if (safety == null) return player.teleportBlocking(spawn);

        WorldPosition destination = safety.surface(spawn);
        for (int attempt = 1; destination == null && attempt < 10; attempt++) {
            // Probe nearby columns too, for example when the spawn column ends in water.
            double angle = attempt * Math.PI / 4;
            int radius = attempt < 9 ? 4 : 8;
            destination = safety.surface(spawn.clone()
                    .moveXBlocks((int) Math.round(radius * Math.cos(angle)))
                    .moveZBlocks((int) Math.round(radius * Math.sin(angle))));
        }
        if (destination == null || !player.teleportBlocking(destination)
                || !overworldId.equals(player.world().uniqueId())) return false;
        player.setRespawnPoint(player.position(), true);
        return true;
    }

    public @Nullable WorldHandle getOverworld() {
        return overworldId == null ? null : platform.getWorld(overworldId);
    }

    public @Nullable WorldHandle getNetherWorld() {
        return netherId == null ? null : platform.getWorld(netherId);
    }

    public @Nullable WorldHandle getEndWorld() {
        return endId == null ? null : platform.getWorld(endId);
    }

    public boolean hasWorld(UUID uuid) {
        return overworldId.equals(uuid) || netherId.equals(uuid) || endId.equals(uuid);
    }

    public Audience audience() {
        return Audience.audience(getPlayers());
    }

    public Stream<WorldHandle> loadedWorlds() {
        // Disabled dimensions reuse the overworld ID.
        return Stream.of(overworldId, netherId, endId)
                .filter(Objects::nonNull).distinct()
                .map(platform::getWorld).filter(Objects::nonNull);
    }

    public Set<PlayerHandle> getPlayers() {
        Set<PlayerHandle> players = new HashSet<>();
        loadedWorlds().forEach(world -> players.addAll(world.players()));
        return players;
    }
}
