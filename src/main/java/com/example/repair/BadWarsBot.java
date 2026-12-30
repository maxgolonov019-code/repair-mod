package com.example.repair;

import org.bukkit.Location;
import org.bukkit.entity.Player;

public interface BadWarsBot {
    Player player();

    boolean isValid();

    void teleport(Location location);

    void showTo(Player viewer);

    void remove();
}
