package com.example.repair;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;

final class BackStorage {
    private final JavaPlugin plugin;
    private final File file;
    private YamlConfiguration data;

    BackStorage(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "deaths.yml");
    }

    void load() {
        if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
            throw new IllegalStateException("Could not create plugin data directory.");
        }
        data = YamlConfiguration.loadConfiguration(file);
    }

    void setBack(Player player) {
        SavedLocation.from(player.getLocation()).write(data.createSection(player.getUniqueId().toString()));
        save();
    }

    SavedLocation getBack(Player player) {
        ConfigurationSection section = data.getConfigurationSection(player.getUniqueId().toString());
        return section == null ? null : SavedLocation.read(section);
    }

    private void save() {
        try {
            data.save(file);
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not save player death locations: " + exception.getMessage());
        }
    }
}
