package io.github.steaf23.bingoreloaded.data;

import io.github.steaf23.bingoreloaded.lib.api.SafeDestinations;
import io.github.steaf23.bingoreloaded.lib.api.WorldPosition;
import io.github.steaf23.bingoreloaded.lib.world.BlockHelper;
import org.jetbrains.annotations.Nullable;

public record BingoLobby(WorldPosition spawnPosition) {
    public @Nullable WorldPosition destination(@Nullable SafeDestinations safety, int spread) {
        WorldPosition random = BlockHelper.getRandomPosWithinRange(spawnPosition, spread, spread);
        if (safety == null) return random;
        WorldPosition safe = safety.nearby(random.setY(spawnPosition.y()));
        return safe == null && spread > 0 ? safety.nearby(spawnPosition) : safe;
    }

}
