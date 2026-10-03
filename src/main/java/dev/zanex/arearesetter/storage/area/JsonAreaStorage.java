package dev.zanex.arearesetter.storage.area;

import com.google.gson.*;
import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.area.Area;
import dev.zanex.arearesetter.storage.AreaStorageBackend;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class JsonAreaStorage implements AreaStorageBackend {
    private final Path areasDir;
    private final Executor executor;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public JsonAreaStorage(Path dataDir, Executor executor) {
        this.areasDir = dataDir.resolve("areas");
        this.executor = executor;
        areasDir.toFile().mkdirs();
    }

    @Override
    public CompletableFuture<List<Area>> loadAreas() {
        return CompletableFuture.supplyAsync(() -> {
            List<Area> areas = new ArrayList<>();
            File[] files = areasDir.toFile().listFiles((d, n) -> n.endsWith(".json"));
            if(files == null) {
                return areas;
            }

            for(File file : files) {
                String name = file.getName().replace(".json", "");
                try(Reader r = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
                    areas.add(Area.fromJson(new JsonParser().parse(r).getAsJsonObject()));
                } catch(Exception e) {
                    Main.getInstance().getLogger()
                            .warning("Failed to load area '" + name + "': " + e.getMessage());
                }
            }

            return areas;
        }, executor);
    }

    @Override
    public CompletableFuture<Void> saveAreas(Collection<Area> areas) {
        return CompletableFuture.runAsync(() -> {
            Set<String> savedNames = new HashSet<>();

            for(Area area : areas) {
                String name = area.getName().toLowerCase();
                savedNames.add(name);

                try(Writer w = new OutputStreamWriter(
                        Files.newOutputStream(areasDir.resolve(name + ".json")), StandardCharsets.UTF_8)) {
                    GSON.toJson(area.toJson(), w);
                } catch(IOException e) {
                    Main.getInstance().getLogger().warning("Failed to save area '" + name + "': " + e.getMessage());
                }
            }

            File[] existing = areasDir.toFile().listFiles((d, n) -> n.endsWith(".json"));
            if(existing != null) {
                for(File f : existing) {
                    String n = f.getName().replace(".json", "");
                    if(!savedNames.contains(n)) {
                        f.delete();
                    }
                }
            }

            for(String name : savedNames) {
                File old = areasDir.resolve(name + ".area").toFile();
                if(old.exists()) {
                    old.delete();
                }
            }
        }, executor);
    }

    @Override
    public CompletableFuture<Void> deleteArea(String name) {
        return CompletableFuture.runAsync(() -> {
            File f = areasDir.resolve(name.toLowerCase() + ".json").toFile();
            if(f.exists()) {
                f.delete();
            }
        }, executor);
    }
}
