package com.example.repair;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Level;

final class BadWarsBotService implements Listener {
    private final JavaPlugin plugin;
    private final List<BadWarsBot> bots = new ArrayList<>();
    private boolean available;

    BadWarsBotService(JavaPlugin plugin) {
        this.plugin = plugin;
        this.available = Bukkit.getMinecraftVersion().equals("1.21.11");
        if (!available) {
            plugin.getLogger().warning("BadWars test bot is supported only on Paper 1.21.11.");
        }
    }

    Optional<BadWarsBot> spawn(Location location, Player skinSource) {
        if (!available) {
            return Optional.empty();
        }

        try {
            BadWarsBot bot = com.example.repair.badwars.nms.PaperFakePlayer.spawn(location, "BadWarsBot", skinSource);
            bots.add(bot);
            return Optional.of(bot);
        } catch (LinkageError error) {
            disable(error);
            return Optional.empty();
        } catch (IllegalStateException exception) {
            plugin.getLogger().log(Level.WARNING, "Could not spawn the BadWars test bot.", exception);
            return Optional.empty();
        }
    }

    void remove(BadWarsBot bot) {
        bots.remove(bot);
        try {
            bot.remove();
        } catch (LinkageError error) {
            disable(error);
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!available) {
            return;
        }

        try {
            for (BadWarsBot bot : bots) {
                if (bot.isValid()) {
                    bot.showTo(event.getPlayer());
                }
            }
        } catch (LinkageError error) {
            disable(error);
        }
    }

    void shutdown() {
        for (BadWarsBot bot : List.copyOf(bots)) {
            try {
                bot.remove();
            } catch (LinkageError error) {
                plugin.getLogger().log(Level.WARNING, "Could not fully remove a BadWars test bot.", error);
            }
        }
        bots.clear();
    }

    private void disable(LinkageError error) {
        if (!available) {
            return;
        }
        available = false;
        plugin.getLogger().log(Level.WARNING,
                "The Paper NMS API differs from the build target; BadWars test bot disabled.", error);
        shutdown();
    }
}
