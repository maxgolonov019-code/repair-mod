package com.example.repair;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

final class HomeStorage {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type HOMES_TYPE = new TypeToken<Map<String, Map<String, HomeData>>>() {}.getType();

    private static Map<String, Map<String, HomeData>> homes = new HashMap<>();
    private static Path dataFile;

    private HomeStorage() {}

    static void load(MinecraftServer server) {
        dataFile = server.getWorldPath(LevelResource.ROOT).resolve("repair-mod-homes.json");
        homes = new HashMap<>();
        if (!Files.exists(dataFile)) {
            return;
        }

        try (Reader reader = Files.newBufferedReader(dataFile, StandardCharsets.UTF_8)) {
            Map<String, Map<String, HomeData>> loaded = GSON.fromJson(reader, HOMES_TYPE);
            if (loaded != null) {
                homes = loaded;
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load saved player homes from " + dataFile, exception);
        }
    }

    static Map<String, HomeData> getHomes(UUID playerId) {
        return new TreeMap<>(homes.getOrDefault(playerId.toString(), Map.of()));
    }

    static void setHome(UUID playerId, String name, HomeData home) {
        String playerKey = playerId.toString();
        Map<String, HomeData> playerHomes = homes.computeIfAbsent(playerKey, ignored -> new HashMap<>());
        HomeData previous = playerHomes.put(name, home);
        try {
            save();
        } catch (IllegalStateException exception) {
            if (previous == null) {
                playerHomes.remove(name);
                if (playerHomes.isEmpty()) {
                    homes.remove(playerKey);
                }
            } else {
                playerHomes.put(name, previous);
            }
            throw exception;
        }
    }

    static void save() {
        if (dataFile == null) {
            return;
        }

        Path temporaryFile = dataFile.resolveSibling(dataFile.getFileName() + ".tmp");
        try {
            Files.createDirectories(dataFile.getParent());
            try (Writer writer = Files.newBufferedWriter(temporaryFile, StandardCharsets.UTF_8)) {
                GSON.toJson(homes, HOMES_TYPE, writer);
            }
            try {
                Files.move(temporaryFile, dataFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporaryFile, dataFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Could not save player homes to " + dataFile, exception);
        }
    }

    static final class HomeData {
        String dimension;
        double x;
        double y;
        double z;
        float yaw;
        float pitch;

        HomeData() {}

        HomeData(String dimension, double x, double y, double z, float yaw, float pitch) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
        }
    }
}
