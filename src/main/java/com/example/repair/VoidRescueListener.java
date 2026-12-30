package com.example.repair;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

final class VoidRescueListener implements Listener {
    private static final double MIN_X = -35.0;
    private static final double MAX_X = 26.0;
    private static final double MIN_Z = -20.0;
    private static final double MAX_Z = 59.0;
    private static final double FALL_LIMIT_Y = -21.0;
    private static final int PLACEMENT_MIN_X = -24;
    private static final int PLACEMENT_MAX_X = -24;
    private static final int PLACEMENT_MIN_Y = 7;
    private static final int PLACEMENT_MAX_Y = 38;
    private static final int PLACEMENT_MIN_Z = 207;
    private static final int PLACEMENT_MAX_Z = 327;

    private final JavaPlugin plugin;

    VoidRescueListener(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        var player = event.getPlayer();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                teleportToSafePoint(player, player.getLocation());
            }
            for (World world : Bukkit.getWorlds()) {
                removeMobsInSpawnZone(world);
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Location location = event.getTo();
        if (location == null || location.getY() >= FALL_LIMIT_Y || !isInSpawnZone(location)) {
            return;
        }

        teleportToSafePoint(event.getPlayer(), location);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (isInSpawnZone(event.getBlock().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(ChatColor.RED + "Вы не можете ломать блоки на спавне.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (isInSilentPlacementZone(event.getBlock().getLocation())) {
            event.setCancelled(true);
            return;
        }
        if (isInSpawnZone(event.getBlock().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(ChatColor.RED + "Вы не можете ставить блоки на спавне.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMobSpawn(EntitySpawnEvent event) {
        if (event.getEntity() instanceof Mob && isInSpawnZone(event.getEntity().getLocation())) {
            event.setCancelled(true);
        }
    }

    private boolean isInSpawnZone(Location location) {
        return location.getX() >= MIN_X && location.getX() <= MAX_X
                && location.getZ() >= MIN_Z && location.getZ() <= MAX_Z;
    }

    private boolean isInSilentPlacementZone(Location location) {
        return location.getBlockX() >= PLACEMENT_MIN_X && location.getBlockX() <= PLACEMENT_MAX_X
                && location.getBlockY() >= PLACEMENT_MIN_Y && location.getBlockY() <= PLACEMENT_MAX_Y
                && location.getBlockZ() >= PLACEMENT_MIN_Z && location.getBlockZ() <= PLACEMENT_MAX_Z;
    }

    private void removeMobsInSpawnZone(World world) {
        int minChunkX = Math.floorDiv((int) MIN_X, 16);
        int maxChunkX = Math.floorDiv((int) MAX_X, 16);
        int minChunkZ = Math.floorDiv((int) MIN_Z, 16);
        int maxChunkZ = Math.floorDiv((int) MAX_Z, 16);

        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                for (var entity : world.getChunkAt(chunkX, chunkZ).getEntities()) {
                    if (entity instanceof Mob && isInSpawnZone(entity.getLocation())) {
                        entity.remove();
                    }
                }
            }
        }
    }

    private boolean teleportToSafePoint(Player player, Location currentLocation) {
        boolean teleported = player.teleport(new Location(
                currentLocation.getWorld(),
                0.0,
                1.0,
                0.0,
                currentLocation.getYaw(),
                currentLocation.getPitch()));
        if (teleported) {
            player.setFallDistance(0.0f);
            player.setVelocity(new Vector(0.0, 0.0, 0.0));
        }
        return teleported;
    }
}
