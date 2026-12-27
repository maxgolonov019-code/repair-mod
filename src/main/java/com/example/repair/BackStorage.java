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
import java.util.UUID;

final class BackStorage {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type BACKS_TYPE = new TypeToken<Map<String, HomeStorage.HomeData>>() {}.getType();

    private static Map<String, HomeStorage.HomeData> backs = new HashMap<>();
    private static Path dataFile;

    private BackStorage() {}

    static void load(MinecraftServer server) {
        dataFile = server.getWorldPath(LevelResource.ROOT).resolve("repair-mod-back.json");
        backs = new HashMap<>();
        if (!Files.exists(dataFile)) {
            return;
        }

        try (Reader reader = Files.newBufferedReader(dataFile, StandardCharsets.UTF_8)) {
            Map<String, HomeStorage.HomeData> loaded = GSON.fromJson(reader, BACKS_TYPE);
            if (loaded != null) {
                backs = loaded;
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load saved death locations from " + dataFile, exception);
        }
    }

    static void setBack(UUID playerId, HomeStorage.HomeData location) {
        backs.put(playerId.toString(), location);
        save();
    }

    static HomeStorage.HomeData getBack(UUID playerId) {
        return backs.get(playerId.toString());
    }

    static void save() {
        if (dataFile == null) {
            return;
        }

        Path temporaryFile = dataFile.resolveSibling(dataFile.getFileName() + ".tmp");
        try {
            Files.createDirectories(dataFile.getParent());
            try (Writer writer = Files.newBufferedWriter(temporaryFile, StandardCharsets.UTF_8)) {
                GSON.toJson(backs, BACKS_TYPE, writer);
            }
            try {
                Files.move(temporaryFile, dataFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporaryFile, dataFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Could not save player death locations to " + dataFile, exception);
        }
    }
}
