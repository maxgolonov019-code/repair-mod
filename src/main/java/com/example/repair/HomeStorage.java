package com.example.repair;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

final class HomeStorage {
    private final JavaPlugin plugin;
    private final File file;
    private YamlConfiguration data;

    HomeStorage(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "homes.yml");
    }

    void load() {
        if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
            throw new IllegalStateException("Could not create plugin data directory.");
        }
        data = YamlConfiguration.loadConfiguration(file);
    }

    Map<String, SavedLocation> getHomes(UUID playerId) {
        ConfigurationSection section = data.getConfigurationSection(playerId.toString());
        if (section == null) {
            return Collections.emptyMap();
        }

        Map<String, SavedLocation> homes = new TreeMap<>();
        for (String storedName : section.getKeys(false)) {
            ConfigurationSection home = section.getConfigurationSection(storedName);
            if (home != null) {
                try {
                    String name = new String(Base64.getUrlDecoder().decode(storedName), StandardCharsets.UTF_8);
                    homes.put(name, SavedLocation.read(home));
                } catch (IllegalArgumentException exception) {
                    plugin.getLogger().warning("Skipping an invalid saved home key for " + playerId + ".");
                }
            }
        }
        return homes;
    }

    void setHome(Player player, String name) throws IOException {
        String storedName = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(name.getBytes(StandardCharsets.UTF_8));
        SavedLocation.from(player.getLocation()).write(
                data.createSection(player.getUniqueId() + "." + storedName));
        data.save(file);
    }

    void save() {
        if (data == null) {
            return;
        }
        try {
            data.save(file);
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not save player homes: " + exception.getMessage());
        }
    }
}
