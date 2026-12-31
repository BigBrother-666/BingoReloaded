package io.github.steaf23.bingoreloaded.lib.api;

import com.earth2me.essentials.IEssentials;
import com.earth2me.essentials.utils.LocationUtil;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Loaded only when the optional Essentials plugin is enabled. */
final class EssentialsDestinations implements SafeDestinations {
    private final Plugin owner;
    private final IEssentials essentials;

    EssentialsDestinations(Plugin owner, Plugin plugin) throws NoSuchMethodException {
        this.owner = owner;
        this.essentials = (IEssentials) plugin;
        // Resolve the user-independent API at startup so older plugins can fall back cleanly.
        LocationUtil.class.getMethod("getSafeDestination", IEssentials.class, Location.class);
        LocationUtil.class.getMethod("isBlockUnsafe", IEssentials.class, World.class, int.class, int.class, int.class);
    }

    @Override
    public CompletableFuture<Void> prepare(WorldPosition center, int radius) {
        return prepare(PaperApiHelper.locationFromWorldPos(center), radius, true);
    }

    private CompletableFuture<Void> prepare(Location target, int radius, boolean generate) {
        World world = target.getWorld();
        var chunks = new ArrayList<CompletableFuture<?>>();
        for (int x = (target.getBlockX() - radius) >> 4; x <= (target.getBlockX() + radius) >> 4; x++) {
            for (int z = (target.getBlockZ() - radius) >> 4; z <= (target.getBlockZ() + radius) >> 4; z++) {
                chunks.add(world.getChunkAtAsync(x, z, generate));
            }
        }
        return CompletableFuture.allOf(chunks.toArray(CompletableFuture[]::new))
                .orTimeout(30, TimeUnit.SECONDS)
                .handleAsync((ignored, failure) -> {
                    if (failure != null || Bukkit.getWorld(world.getUID()) != world) {
                        throw new IllegalStateException("Could not load Bingo teleport area in " + world.getName(), failure);
                    }
                    return null;
                }, Bukkit.getScheduler().getMainThreadExecutor(owner));
    }

    @Override
    public @Nullable WorldPosition surface(WorldPosition target) {
        return find(target, true);
    }

    @Override
    public @Nullable WorldPosition nearby(WorldPosition target) {
        return find(target, false);
    }

    @Override
    public CompletableFuture<WorldPosition> prepareDeathLocation(WorldPosition death) {
        Location origin = PaperApiHelper.locationFromWorldPos(death);
        World world = origin.getWorld();
        if (Bukkit.getWorld(world.getUID()) != world || !world.getWorldBorder().isInside(origin)) {
            return CompletableFuture.failedFuture(new IllegalStateException("Death location is outside the active world"));
        }
        return prepare(origin, 0, false).thenApply(ignored -> {
            if (!world.isChunkLoaded(origin.getBlockX() >> 4, origin.getBlockZ() >> 4)
                    || !world.getWorldBorder().isInside(origin)) {
                throw new IllegalStateException("Death location is unavailable");
            }
            return death;
        });
    }

    @Override
    public CompletableFuture<@Nullable WorldPosition> afterDeath(WorldPosition death) {
        Location origin = PaperApiHelper.locationFromWorldPos(death);
        World world = origin.getWorld();
        int x = origin.getBlockX(), z = origin.getBlockZ();
        return prepareDeathLocation(death).thenCompose(ignored -> {
            var surface = DeathReturnSearch.surface(origin.getBlockY(), world.getMinHeight(), world.getMaxHeight(),
                    y -> cell(world.getBlockAt(x, y, z)));
            if (surface == null) return CompletableFuture.completedFuture(nearby(death));
            if (surface.liquid() == DeathReturnSearch.Cell.WATER) {
                Location water = origin.clone().set(x + 0.5, surface.y(), z + 0.5);
                if (world.getWorldBorder().isInside(water)) {
                    return CompletableFuture.completedFuture(PaperApiHelper.worldPosFromLocation(water));
                }
                return CompletableFuture.completedFuture(null);
            }
            return prepare(origin, DeathReturnSearch.RADIUS, false).thenApply(loaded -> {
                int ceiling = world.getEnvironment() == World.Environment.NETHER
                        ? world.getLogicalHeight() : world.getMaxHeight();
                var shore = DeathReturnSearch.shore(x, surface.y(), z, ceiling, (px, y, pz) -> {
                    if (!world.isChunkLoaded(px >> 4, pz >> 4)
                            || !world.getBlockAt(px, y - 1, pz).getType().isSolid()) return false;
                    Location candidate = origin.clone().set(px + 0.5, y, pz + 0.5);
                    return world.getWorldBorder().isInside(candidate) && safeGround(candidate);
                });
                if (shore == null) return null;
                return PaperApiHelper.worldPosFromLocation(origin.clone().set(shore.x() + 0.5, shore.y(), shore.z() + 0.5));
            });
        });
    }

    private static DeathReturnSearch.Cell cell(Block block) {
        return switch (block.getType()) {
            case WATER -> ((Levelled) block.getBlockData()).getLevel() == 0
                    ? DeathReturnSearch.Cell.WATER : DeathReturnSearch.Cell.UNSAFE_WATER;
            case KELP, KELP_PLANT, SEAGRASS, TALL_SEAGRASS -> DeathReturnSearch.Cell.WATER;
            case BUBBLE_COLUMN -> DeathReturnSearch.Cell.UNSAFE_WATER;
            case LAVA -> DeathReturnSearch.Cell.LAVA;
            case AIR, CAVE_AIR, VOID_AIR -> DeathReturnSearch.Cell.AIR;
            default -> DeathReturnSearch.Cell.OTHER;
        };
    }

    private @Nullable WorldPosition find(WorldPosition target, boolean surface) {
        Location origin = PaperApiHelper.locationFromWorldPos(target);
        World world = origin.getWorld();
        if (Bukkit.getWorld(world.getUID()) != world || !world.getWorldBorder().isInside(origin)) return null;
        try {
            if (surface) origin.setY(surfaceY(origin));
            Location safe = LocationUtil.getSafeDestination(essentials, origin);
            if (safe == null || safe.getWorld() != world || !world.getWorldBorder().isInside(safe)) return null;
            // Essentials can search far down a column. Don't send a player to another floor or cave.
            if (Math.abs(safe.getBlockX() - origin.getBlockX()) > 5
                    || Math.abs(safe.getBlockZ() - origin.getBlockZ()) > 5
                    || Math.abs(safe.getBlockY() - origin.getBlockY()) > 5
                    || surface && safe.getBlockY() != surfaceY(safe)) return null;
            return safeGround(safe) ? PaperApiHelper.worldPosFromLocation(safe) : null;
        } catch (Exception failure) {
            owner.getLogger().fine("EssentialsX found no safe destination at " + origin + ": " + failure);
            return null;
        }
    }

    private boolean safeGround(Location safe) {
        int y = safe.getBlockY();
        World world = safe.getWorld();
        if (y <= world.getMinHeight() || y + 1 >= world.getMaxHeight()
                || LocationUtil.isBlockUnsafe(essentials, world, safe.getBlockX(), y, safe.getBlockZ())) return false;
        Block feet = safe.getBlock();
        Block floor = feet.getRelative(0, -1, 0);
        return clear(feet) && clear(feet.getRelative(0, 1, 0))
                && !floor.isPassable() && floor.getType() != Material.POWDER_SNOW
                && floor.getType() != Material.MAGMA_BLOCK && floor.getType() != Material.CACTUS
                && floor.getBoundingBox().getMaxY() <= y;
    }

    private static int surfaceY(Location location) {
        return location.getWorld().getHighestBlockYAt(location.getBlockX(), location.getBlockZ(),
                HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1;
    }

    private static boolean clear(Block block) {
        return block.isPassable() && !block.isLiquid() && switch (block.getType()) {
            case POWDER_SNOW, FIRE, SOUL_FIRE, SWEET_BERRY_BUSH, WITHER_ROSE -> false;
            default -> true;
        };
    }
}
