package io.github.steaf23.bingoreloaded.lib.api;

import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletableFuture;

/** Optional platform support. A missing result means refuse the teleport. */
public interface SafeDestinations {
    /** Load the candidate area before inspecting terrain. Complete on the server thread. */
    CompletableFuture<Void> prepare(WorldPosition center, int radius);

    /** Preserve the target's elevation where possible, including caves and indoor lobbies. */
    @Nullable WorldPosition nearby(WorldPosition target);

    /** Death returns may need to load a wider area. Complete on the server thread. */
    default CompletableFuture<@Nullable WorldPosition> afterDeath(WorldPosition death) {
        return CompletableFuture.completedFuture(nearby(death));
    }

    /** Load the recorded location without searching for a safer block. */
    default CompletableFuture<WorldPosition> prepareDeathLocation(WorldPosition death) {
        return prepare(death, 0).thenApply(ignored -> death);
    }

    /** Only accept a safe destination on the surface, even if a cave is closer. */
    @Nullable WorldPosition surface(WorldPosition target);
}
