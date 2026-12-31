package io.github.steaf23.bingoreloaded.gameloop.phase;

import io.github.steaf23.bingoreloaded.lib.api.SafeDestinations;
import io.github.steaf23.bingoreloaded.lib.api.WorldHandle;
import io.github.steaf23.bingoreloaded.lib.api.WorldPosition;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

/** Pick one area per group. Only inspect terrain after its chunks are ready. */
record StartLocations(SafeDestinations safety, WorldHandle world, int distance, BooleanSupplier active) {
    private static final int SPREAD = 5;
    private static final int MAX_ATTEMPTS = 10;

    CompletableFuture<List<WorldPosition>> find(int count, @Nullable WorldPosition fixed) {
        return find(count, fixed, MAX_ATTEMPTS);
    }

    private CompletableFuture<List<WorldPosition>> find(int count, @Nullable WorldPosition fixed, int remaining) {
        if (!active.getAsBoolean() || remaining == 0 || count == 0) {
            return CompletableFuture.completedFuture(List.of());
        }
        WorldPosition center = fixed == null ? randomCenter() : fixed.clone().floor();
        return CompletableFuture.completedFuture(center)
                .thenCompose(candidate -> safety.prepare(candidate, SPREAD))
                .thenCompose(ignored -> {
                    if (!active.getAsBoolean()) return CompletableFuture.completedFuture(List.of());
                    List<WorldPosition> spots = sample(center, count);
                    if (!spots.isEmpty()) return CompletableFuture.completedFuture(spots);
                    return find(count, fixed, remaining - 1);
                });
    }

    private WorldPosition randomCenter() {
        var random = ThreadLocalRandom.current();
        return new WorldPosition(world, random.nextInt(-distance, distance + 1), 0,
                random.nextInt(-distance, distance + 1));
    }

    private List<WorldPosition> sample(WorldPosition center, int count) {
        var level = center.world();
        if (BingoGame.isOceanBiome(level.biomeAtPos(level.highestBlockAt(center)))) return List.of();
        List<WorldPosition> candidates = new ArrayList<>();
        for (int x = -SPREAD; x <= SPREAD; x++) {
            for (int z = -SPREAD; z <= SPREAD; z++) {
                candidates.add(center.clone().moveXBlocks(x).moveZBlocks(z));
            }
        }
        Collections.shuffle(candidates);
        List<WorldPosition> spots = new ArrayList<>();
        int samples = Math.min(candidates.size(), Math.max(10, count * 3));
        for (WorldPosition candidate : candidates.subList(0, samples)) {
            WorldPosition safe = safety.surface(candidate);
            if (safe == null || Math.abs(Math.floor(safe.x()) - center.x()) > SPREAD
                    || Math.abs(Math.floor(safe.z()) - center.z()) > SPREAD
                    || BingoGame.isOceanBiome(level.biomeAtPos(safe))) continue;
            if (spots.stream().noneMatch(pos -> pos.x() == safe.x() && pos.z() == safe.z())) spots.add(safe);
            if (spots.size() == count) break;
        }
        // A large group may have to share safe blocks in the same area.
        int available = spots.size();
        while (available > 0 && spots.size() < count) spots.add(spots.get(spots.size() % available).clone());
        return spots;
    }
}
