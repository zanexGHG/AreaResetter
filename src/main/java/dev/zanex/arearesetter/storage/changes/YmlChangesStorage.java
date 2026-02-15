package dev.zanex.arearesetter.storage.changes;

import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.area.BlockChange;
import dev.zanex.arearesetter.storage.StorageBackend;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class YmlChangesStorage implements StorageBackend {
    private final Path dir;
    private final Executor executor;

    public YmlChangesStorage(Path dir, Executor executor) {
        this.dir = dir;
        this.executor = executor;

        try {
            Files.createDirectories(dir);
        } catch(IOException ignored) {}
    }

    @Override
    public CompletableFuture<Map<String, Map<Long, BlockChange>>> loadAllChanges() {
        return CompletableFuture.supplyAsync(() -> {
            Map<String, Map<Long, BlockChange>> result = new HashMap<>();
            if(!Files.isDirectory(dir)) {
                return result;
            }

            try(DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.yml")) {
                for(Path file : stream) {
                    String raw = file.getFileName().toString();
                    String name = raw.substring(0, raw.length() - 4);
                    result.put(name, readYml(file));
                }
            } catch(IOException ignored) {}

            return result;
        }, executor);
    }

    @Override
    public CompletableFuture<Void> saveChanges(String areaName, Map<Long, BlockChange> changes) {
        return CompletableFuture.runAsync(() -> {
            YamlConfiguration yml = new YamlConfiguration();
            int i = 0;
            for(BlockChange c : changes.values()) {
                String key = "changes." + i++;
                yml.set(key + ".x", c.x());
                yml.set(key + ".y", c.y());
                yml.set(key + ".z", c.z());
                yml.set(key + ".data", c.blockData());
            }
            try {
                yml.save(dir.resolve(areaName.toLowerCase() + ".yml").toFile());
            } catch(IOException e) {
                Main.getInstance().getLogger().warning(
                        "Failed to save changes for '" + areaName + "': " + e.getMessage());
            }
        }, executor);
    }

    @Override
    public CompletableFuture<Void> deleteChanges(String areaName) {
        return CompletableFuture.runAsync(() -> {
            try {
                Files.deleteIfExists(dir.resolve(areaName.toLowerCase() + ".yml"));
            } catch(IOException ignored) {}
        }, executor);
    }

    @Override
    public void close() {}

    private Map<Long, BlockChange> readYml(Path file) {
        Map<Long, BlockChange> map = new HashMap<>();
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file.toFile());
        ConfigurationSection section = yml.getConfigurationSection("changes");
        if(section == null) {
            return map;
        }
        for(String key : section.getKeys(false)) {
            int x = section.getInt(key + ".x");
            int y = section.getInt(key + ".y");
            int z = section.getInt(key + ".z");
            String data = section.getString(key + ".data", "minecraft:air");
            map.put(posKey(x, y, z), new BlockChange(x, y, z, data));
        }
        return map;
    }

    private static long posKey(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) | (((long) z & 0x3FFFFFF) << 26) | (((long) y & 0xFFF) << 52);
    }
}
