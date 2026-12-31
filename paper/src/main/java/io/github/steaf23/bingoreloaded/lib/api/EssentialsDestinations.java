package io.github.steaf23.bingoreloaded.lib.api;

import com.earth2me.essentials.IEssentials;
import com.earth2me.essentials.utils.LocationUtil;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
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
        Location target = PaperApiHelper.locationFromWorldPos(center);
        World world = target.getWorld();
        var chunks = new ArrayList<CompletableFuture<?>>();
        for (int x = (target.getBlockX() - radius) >> 4; x <= (target.getBlockX() + radius) >> 4; x++) {
            for (int z = (target.getBlockZ() - radius) >> 4; z <= (target.getBlockZ() + radius) >> 4; z++) {
                chunks.add(world.getChunkAtAsync(x, z, true));
            }
        }
        return CompletableFuture.allOf(chunks.toArray(CompletableFuture[]::new))
                .orTimeout(30, TimeUnit.SECONDS)
                .handleAsync((ignored, failure) -> {
                    if (failure != null || Bukkit.getWorld(world.getUID()) != world) {
                        throw new IllegalStateException("Could not load Bingo spawn area in " + world.getName(), failure);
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
            int y = safe.getBlockY();
            if (y <= world.getMinHeight() || y + 1 >= world.getMaxHeight()
                    || LocationUtil.isBlockUnsafe(essentials, world, safe.getBlockX(), y, safe.getBlockZ())) return null;
            Block feet = safe.getBlock();
            Block floor = feet.getRelative(0, -1, 0);
            if (!clear(feet) || !clear(feet.getRelative(0, 1, 0))
                    || floor.isPassable() || floor.getType() == Material.POWDER_SNOW
                    || floor.getType() == Material.MAGMA_BLOCK || floor.getType() == Material.CACTUS
                    || floor.getBoundingBox().getMaxY() > y) return null;
            return PaperApiHelper.worldPosFromLocation(safe);
        } catch (Exception failure) {
            owner.getLogger().fine("EssentialsX found no safe destination at " + origin + ": " + failure);
            return null;
        }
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
