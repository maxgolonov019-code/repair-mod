package com.example.repair;

import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.util.Vector;

final class VoidRescueListener implements Listener {
    private static final double MIN_X = -35.0;
    private static final double MAX_X = 26.0;
    private static final double MIN_Z = -20.0;
    private static final double MAX_Z = 59.0;
    private static final double FALL_LIMIT_Y = -4.0;

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Location location = event.getTo();
        if (location == null
                || location.getY() >= FALL_LIMIT_Y
                || location.getX() < MIN_X || location.getX() > MAX_X
                || location.getZ() < MIN_Z || location.getZ() > MAX_Z) {
            return;
        }

        Location safeLocation = new Location(
                location.getWorld(),
                0.0,
                1.0,
                0.0,
                location.getYaw(),
                location.getPitch());
        if (!event.getPlayer().teleport(safeLocation)) {
            return;
        }
        event.getPlayer().setFallDistance(0.0f);
        event.getPlayer().setVelocity(new Vector(0.0, 0.0, 0.0));
    }
}
