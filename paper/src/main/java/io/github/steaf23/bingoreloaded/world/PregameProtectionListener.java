package io.github.steaf23.bingoreloaded.world;

import io.github.steaf23.bingoreloaded.BingoReloaded;
import io.github.steaf23.bingoreloaded.data.config.BingoOptions;
import io.github.steaf23.bingoreloaded.data.config.ConfigurationOption;
import io.github.steaf23.bingoreloaded.gameloop.BingoSession;
import io.github.steaf23.bingoreloaded.lib.api.WorldHandlePaper;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.Vector;

public record PregameProtectionListener(BingoReloaded bingo) implements Listener {
    private BingoSession session(World world) {
        // The manager can be replaced by /bingo reload worlds.
        return bingo.getGameManager().getSessionFromWorld(new WorldHandlePaper(world));
    }

    private boolean protectedBy(World world, ConfigurationOption<Boolean> option) {
        BingoSession session = session(world);
        return session != null && session.protectionEnabled(option);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        // Do not remove generated structure inhabitants, transformations, commands or plugin spawns.
        switch (event.getSpawnReason()) {
            case NATURAL, SPAWNER, TRIAL_SPAWNER, PATROL, RAID, REINFORCEMENTS, VILLAGE_INVASION,
                    NETHER_PORTAL, JOCKEY, SLIME_SPLIT, SILVERFISH_BLOCK, TRAP, SPELL -> {
                if (event.getEntity() instanceof Enemy
                        && protectedBy(event.getEntity().getWorld(), BingoOptions.PREVENT_HOSTILE_SPAWNING)) {
                    event.setCancelled(true);
                }
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() instanceof Player player && event.getEntity() instanceof Mob
                && protectedBy(player.getWorld(), BingoOptions.PREVENT_MOB_TARGETING)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        BingoSession session = session(player.getWorld());
        if (session == null || !session.protectionEnabled(BingoOptions.PREVENT_PLAYER_DAMAGE)) return;

        event.setCancelled(true);
        if (event.getCause() == EntityDamageEvent.DamageCause.VOID
                && session.getOverworld() instanceof WorldHandlePaper overworld) {
            World world = overworld.handle();
            Location spawn = world.getSpawnLocation();
            int surface = world.getHighestBlockYAt(spawn, HeightMap.MOTION_BLOCKING);
            if (surface >= world.getMinHeight()) {
                spawn.setY(Math.max(spawn.getY(), surface + 1));
            }
            player.setFallDistance(0);
            player.setVelocity(new Vector());
            player.teleport(spawn.toCenterLocation().subtract(0, 0.5, 0), PlayerTeleportEvent.TeleportCause.PLUGIN);
        }
    }

    private boolean preventGriefing(Entity source) {
        return (source instanceof Mob || source instanceof Projectile projectile && projectile.getShooter() instanceof Mob)
                && protectedBy(source.getWorld(), BingoOptions.PREVENT_MOB_GRIEFING);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplosionPrime(ExplosionPrimeEvent event) {
        if (preventGriefing(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        if (preventGriefing(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onChangeBlock(EntityChangeBlockEvent event) {
        if (preventGriefing(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        if (preventGriefing(event.getIgnitingEntity())) event.setCancelled(true);
    }
}
