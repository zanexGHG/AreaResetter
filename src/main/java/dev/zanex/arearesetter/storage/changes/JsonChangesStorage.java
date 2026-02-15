package dev.zanex.arearesetter.storage.changes;

import com.google.gson.*;
import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.area.BlockChange;
import dev.zanex.arearesetter.storage.StorageBackend;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Human-readable JSON file storage for block-change tracking data. */
public final class JsonChangesStorage implements StorageBackend {
    private final Path dir;
    private final Executor executor;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public JsonChangesStorage(Path dir, Executor executor) {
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
            try(DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.json")) {
                for(Path file : stream) {
                    String raw = file.getFileName().toString();
                    String name = raw.substring(0, raw.length() - 5);
                    result.put(name, readJson(file));
                }
            } catch(IOException ignored) {
            }
            return result;
        }, executor);
    }

    @Override
    public CompletableFuture<Void> saveChanges(String areaName, Map<Long, BlockChange> changes) {
        return CompletableFuture.runAsync(() -> {
            JsonArray arr = new JsonArray();
            changes.values().forEach(c -> arr.add(c.toJson()));
            JsonObject root = new JsonObject();
            root.add("changes", arr);
            Path file = dir.resolve(areaName.toLowerCase() + ".json");
            try(Writer w = new OutputStreamWriter(Files.newOutputStream(file), StandardCharsets.UTF_8)) {
                GSON.toJson(root, w);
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
                Files.deleteIfExists(dir.resolve(areaName.toLowerCase() + ".json"));
            } catch(IOException ignored) {
            }
        }, executor);
    }

    @Override
    public void close() {}

    private Map<Long, BlockChange> readJson(Path file) {
        Map<Long, BlockChange> map = new HashMap<>();
        try(Reader r = new InputStreamReader(Files.newInputStream(file), StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
            for(JsonElement el : root.getAsJsonArray("changes")) {
                BlockChange c = BlockChange.fromJson(el.getAsJsonObject());
                map.put(posKey(c.x(), c.y(), c.z()), c);
            }
        } catch(IOException | JsonParseException e) {
            Main.getInstance().getLogger().warning(
                    "Failed to read " + file.getFileName() + ": " + e.getMessage());
        }
        return map;
    }

    private static long posKey(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) | (((long) z & 0x3FFFFFF) << 26) | (((long) y & 0xFFF) << 52);
    }
}
