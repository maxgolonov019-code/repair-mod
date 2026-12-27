package com.example.repair;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

import java.util.UUID;

record SavedLocation(String worldId, double x, double y, double z, float yaw, float pitch) {
    static SavedLocation from(Location location) {
        return new SavedLocation(
                location.getWorld().getUID().toString(),
                location.getX(),
                location.getY(),
                location.getZ(),
                location.getYaw(),
                location.getPitch());
    }

    static SavedLocation read(ConfigurationSection section) {
        return new SavedLocation(
                section.getString("world", ""),
                section.getDouble("x"),
                section.getDouble("y"),
                section.getDouble("z"),
                (float) section.getDouble("yaw"),
                (float) section.getDouble("pitch"));
    }

    void write(ConfigurationSection section) {
        section.set("world", worldId);
        section.set("x", x);
        section.set("y", y);
        section.set("z", z);
        section.set("yaw", yaw);
        section.set("pitch", pitch);
    }

    Location toLocation() {
        try {
            World world = Bukkit.getWorld(UUID.fromString(worldId));
            return world == null ? null : new Location(world, x, y, z, yaw, pitch);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
