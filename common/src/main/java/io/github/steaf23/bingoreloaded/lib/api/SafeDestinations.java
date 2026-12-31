package io.github.steaf23.bingoreloaded.lib.api;

import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletableFuture;

/** Optional platform support. A missing result means refuse the teleport. */
public interface SafeDestinations {
    /** Load the candidate area before inspecting terrain. Complete on the server thread. */
    CompletableFuture<Void> prepare(WorldPosition center, int radius);

    /** Preserve the target's elevation where possible, including caves and indoor lobbies. */
    @Nullable WorldPosition nearby(WorldPosition target);

    /** Only accept a safe destination on the surface, even if a cave is closer. */
    @Nullable WorldPosition surface(WorldPosition target);
}
