package com.example.repair;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Cat;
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
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

final class VoidRescueListener implements Listener {
    private static final double MIN_X = -35.0;
    private static final double MAX_X = 26.0;
    private static final double MIN_Z = -20.0;
    private static final double MAX_Z = 59.0;
    private static final double FALL_LIMIT_Y = -21.0;
    private static final int DEATH_ZONE_MIN_X = -24;
    private static final int DEATH_ZONE_MAX_X = 25;
    private static final int DEATH_ZONE_MIN_Z = 207;
    private static final int DEATH_ZONE_MAX_Z = 326;
    private static final int STARTUP_MOB_ZONE_X1 = 35;
    private static final int STARTUP_MOB_ZONE_Y1 = 0;
    private static final int STARTUP_MOB_ZONE_Z1 = 333;
    private static final int STARTUP_MOB_ZONE_X2 = -32;
    private static final int STARTUP_MOB_ZONE_Y2 = 38;
    private static final int STARTUP_MOB_ZONE_Z2 = 204;
    private final JavaPlugin plugin;
    private final Map<UUID, BukkitTask> respawnTasks = new HashMap<>();

    VoidRescueListener(JavaPlugin plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (World world : Bukkit.getWorlds()) {
                removeMobsInProtectedZones(world);
            }
        });
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        var player = event.getPlayer();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                player.getWorld().setTime(1000L);
                teleportToSafePoint(player, player.getLocation());
            }
            for (World world : Bukkit.getWorlds()) {
                removeMobsInProtectedZones(world);
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Location location = event.getTo();
        if (location != null && isInDeathZoneBelowPlatform(location)) {
            beginDeathSequence(event.getPlayer(), location.getWorld());
            return;
        }
        if (location == null || location.getY() >= FALL_LIMIT_Y || !isInSpawnZone(location)) {
            return;
        }

        teleportToSafePoint(event.getPlayer(), location);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        cancelRespawn(event.getPlayer().getUniqueId());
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
        Location location = event.getEntity().getLocation();
        if (event.getEntity() instanceof Mob
                && ((isInSpawnZone(location) && !isBlackCat(event.getEntity()))
                || isInStartupMobZone(location))) {
            event.setCancelled(true);
        }
    }

    private boolean isBlackCat(org.bukkit.entity.Entity entity) {
        return entity instanceof Cat cat && cat.getCatType() == Cat.Type.BLACK;
    }

    private boolean isInSpawnZone(Location location) {
        return location.getX() >= MIN_X && location.getX() <= MAX_X
                && location.getZ() >= MIN_Z && location.getZ() <= MAX_Z;
    }

    private boolean isInDeathZoneBelowPlatform(Location location) {
        return location.getY() < 6
                && location.getBlockX() >= DEATH_ZONE_MIN_X && location.getBlockX() <= DEATH_ZONE_MAX_X
                && location.getBlockZ() >= DEATH_ZONE_MIN_Z && location.getBlockZ() <= DEATH_ZONE_MAX_Z;
    }

    private boolean isInStartupMobZone(Location location) {
        return isWithin(
                location.getBlockX(), location.getBlockY(), location.getBlockZ(),
                STARTUP_MOB_ZONE_X1, STARTUP_MOB_ZONE_Y1, STARTUP_MOB_ZONE_Z1,
                STARTUP_MOB_ZONE_X2, STARTUP_MOB_ZONE_Y2, STARTUP_MOB_ZONE_Z2);
    }

    private void beginDeathSequence(Player player, World world) {
        UUID playerId = player.getUniqueId();
        if (respawnTasks.containsKey(playerId)) {
            return;
        }

        player.setGameMode(GameMode.SPECTATOR);
        if (!player.teleport(new Location(world, 1.0, 37.0, 267.0))) {
            player.setGameMode(GameMode.SURVIVAL);
            plugin.getLogger().warning("Could not teleport " + player.getName() + " to the death spectator point.");
            return;
        }
        player.showTitle(Title.title(
                Component.text("Вы умерли"),
                Component.empty(),
                Title.Times.times(Duration.ZERO, Duration.ofSeconds(5), Duration.ZERO)));
        player.sendActionBar(Component.text("Возрождение через 5 секунд"));

        int[] secondsLeft = {5};
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline()) {
                cancelRespawn(playerId);
                return;
            }

            secondsLeft[0]--;
            if (secondsLeft[0] <= 0) {
                cancelRespawn(playerId);
                player.sendActionBar(Component.empty());
                player.setGameMode(GameMode.SURVIVAL);
                double respawnZ = player.getScoreboardTags().contains("badwars_blue") ? 309.0 : 225.0;
                if (!player.teleport(new Location(world, 1.0, 14.0, respawnZ))) {
                    plugin.getLogger().warning("Could not teleport " + player.getName() + " to the death respawn point.");
                }
                player.setFallDistance(0.0f);
                player.setVelocity(new Vector(0.0, 0.0, 0.0));
                return;
            }
            player.sendActionBar(Component.text("Возрождение через " + secondsLeft[0] + " сек."));
        }, 20L, 20L);
        respawnTasks.put(playerId, task);
    }

    private void cancelRespawn(UUID playerId) {
        BukkitTask task = respawnTasks.remove(playerId);
        if (task != null) {
            task.cancel();
        }
    }

    private boolean isInSilentPlacementZone(Location location) {
        int x = location.getBlockX();
        int y = location.getBlockY();
        int z = location.getBlockZ();
        return isWithin(x, y, z, -24, 38, 327, -24, 7, 207)
                || isWithin(x, y, z, 26, 38, 207, 26, 6, 327)
                || isWithin(x, y, z, 26, 6, 327, -24, 38, 327)
                || isWithin(x, y, z, 26, 38, 207, -24, 7, 207)
                || isWithin(x, y, z, -24, 38, 326, 26, 38, 207);
    }

    private boolean isWithin(int x, int y, int z, int x1, int y1, int z1, int x2, int y2, int z2) {
        return x >= Math.min(x1, x2) && x <= Math.max(x1, x2)
                && y >= Math.min(y1, y2) && y <= Math.max(y1, y2)
                && z >= Math.min(z1, z2) && z <= Math.max(z1, z2);
    }

    private void removeMobsInSpawnZone(World world) {
        int minChunkX = Math.floorDiv((int) MIN_X, 16);
        int maxChunkX = Math.floorDiv((int) MAX_X, 16);
        int minChunkZ = Math.floorDiv((int) MIN_Z, 16);
        int maxChunkZ = Math.floorDiv((int) MAX_Z, 16);

        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                for (var entity : world.getChunkAt(chunkX, chunkZ).getEntities()) {
                    if (entity instanceof Mob && isInSpawnZone(entity.getLocation()) && !isBlackCat(entity)) {
                        entity.remove();
                    }
                }
            }
        }
    }

    private void removeMobsInProtectedZones(World world) {
        removeMobsInSpawnZone(world);

        int minChunkX = Math.floorDiv(Math.min(STARTUP_MOB_ZONE_X1, STARTUP_MOB_ZONE_X2), 16);
        int maxChunkX = Math.floorDiv(Math.max(STARTUP_MOB_ZONE_X1, STARTUP_MOB_ZONE_X2), 16);
        int minChunkZ = Math.floorDiv(Math.min(STARTUP_MOB_ZONE_Z1, STARTUP_MOB_ZONE_Z2), 16);
        int maxChunkZ = Math.floorDiv(Math.max(STARTUP_MOB_ZONE_Z1, STARTUP_MOB_ZONE_Z2), 16);

        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                for (var entity : world.getChunkAt(chunkX, chunkZ).getEntities()) {
                    if (entity instanceof Mob && isInStartupMobZone(entity.getLocation())) {
                        entity.remove();
                    }
                }
            }
        }
    }

    private boolean teleportToSafePoint(Player player, Location currentLocation) {
        Location safeLocation = new Location(currentLocation.getWorld(), 0.0, 1.0, 0.0);
        Vector cameraDirection = new Location(currentLocation.getWorld(), 0.0, 2.0, 13.0)
                .toVector()
                .subtract(safeLocation.toVector().add(new Vector(0.0, player.getEyeHeight(), 0.0)));
        safeLocation.setDirection(cameraDirection);

        boolean teleported = player.teleport(safeLocation);
        if (teleported) {
            player.setFallDistance(0.0f);
            player.setVelocity(new Vector(0.0, 0.0, 0.0));
        }
        return teleported;
    }
}
