package io.github.steaf23.bingoreloaded.world;

import io.github.steaf23.bingoreloaded.data.world.WorldGroup;
import io.github.steaf23.bingoreloaded.data.world.WorldResetter;
import org.apache.commons.io.FileUtils;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Level;

public final class PaperWorldResetter implements WorldResetter {
    private final Plugin plugin;

    public PaperWorldResetter(Plugin plugin) {
        this.plugin = plugin;
    }

    private record Dimension(String name, UUID id, long seed, Path folder) {}

    @Override
    public WorldGroup reset(WorldGroup original, Supplier<WorldGroup> create) throws IOException {
        Path data = plugin.getDataFolder().toPath().toRealPath();
        Path root = data.resolve("worlds");
        List<Dimension> dimensions = new ArrayList<>();
        String name = original.worldName();
        dimensions.add(checkWorld(root, name, original.overworldId()));
        if (!original.netherId().equals(original.overworldId())) {
            dimensions.add(checkWorld(root, name + "_nether", original.netherId()));
        }
        if (!original.endId().equals(original.overworldId())) {
            dimensions.add(checkWorld(root, name + "_the_end", original.endId()));
        }

        // Keep backups outside worlds/ so startup cleanup cannot remove a failed reset.
        Path backup = Files.createTempDirectory(data, "reset-");
        List<Dimension> moved = new ArrayList<>();
        WorldGroup replacement;
        try {
            for (Dimension dimension : dimensions) {
                World world = Bukkit.getWorld(dimension.id());
                if (world == null) {
                    throw new IOException("World disappeared: " + dimension.name());
                }
                unload(world, true);
            }
            for (Dimension dimension : dimensions) {
                Files.move(dimension.folder(), backup.resolve(dimension.folder().getFileName()));
                moved.add(dimension);
            }

            // The normal Paper and custom generators both choose random seeds for fresh folders.
            replacement = create.get();
            for (Dimension dimension : dimensions) {
                World world = Bukkit.getWorld(dimension.name());
                if (world == null || !replacement.hasWorld(world.getUID()) || original.hasWorld(world.getUID())
                        || world.getSeed() == dimension.seed()) {
                    throw new IOException("Failed to generate a fresh world for " + dimension.name());
                }
            }
        } catch (IOException | RuntimeException failure) {
            try {
                restore(original, create, backup, moved);
            } catch (IOException | RuntimeException recoveryFailure) {
                recoveryFailure.addSuppressed(failure);
                throw new IllegalStateException("World recovery failed. Check " + backup, recoveryFailure);
            }
            cleanUp(backup);
            throw new IOException("Reset failed for " + name + ", original worlds restored", failure);
        }

        cleanUp(backup);
        return replacement;
    }

    private void cleanUp(Path backup) {
        // Only the detached directories may be accessed off the server thread.
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                FileUtils.deleteDirectory(backup.toFile());
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Could not clean up " + backup, e);
            }
        });
    }

    private Dimension checkWorld(Path root, String name, UUID id) throws IOException {
        World world = Bukkit.getWorld(id);
        Path expected = root.resolve(name).normalize();
        if (world == null || !root.equals(expected.getParent()) || !expected.toRealPath().equals(expected)
                || !world.getWorldFolder().toPath().toRealPath().equals(expected)
                || world.equals(Bukkit.getWorlds().getFirst())) {
            throw new IllegalStateException("Refusing to reset an unmanaged world: " + name);
        }
        if (!world.getPlayers().isEmpty()) {
            throw new IOException("Players still present in " + name);
        }
        return new Dimension(world.getName(), id, world.getSeed(), expected);
    }

    private void unload(World world, boolean save) throws IOException {
        if (!world.getPlayers().isEmpty() || !Bukkit.unloadWorld(world, save)
                || Bukkit.getWorld(world.getName()) != null || Bukkit.getWorld(world.getUID()) != null) {
            throw new IOException("Could not unload " + world.getName());
        }
    }

    private void restore(WorldGroup original, Supplier<WorldGroup> create, Path backup,
                         List<Dimension> moved) throws IOException {
        for (Dimension dimension : moved) {
            World partial = Bukkit.getWorld(dimension.name());
            if (partial != null) {
                unload(partial, false);
            }
        }
        for (Dimension dimension : moved) {
            Path folder = dimension.folder();
            if (Files.exists(folder)) {
                Files.move(folder, backup.resolve("failed-" + folder.getFileName()));
            }
            Files.move(backup.resolve(folder.getFileName()), folder);
        }
        if (!original.equals(create.get())) {
            throw new IOException("Restored world UUIDs do not match " + original.worldName());
        }
    }
}
