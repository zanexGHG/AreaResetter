package dev.zanex.arearesetter.storage.area;

import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.area.Area;
import dev.zanex.arearesetter.storage.AreaStorageBackend;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;

public final class YmlAreaStorage implements AreaStorageBackend {
    private final Path areasDir;
    private final Executor executor;

    public YmlAreaStorage(Path dataDir, Executor executor) {
        this.areasDir = dataDir.resolve("areas");
        this.executor = executor;
        areasDir.toFile().mkdirs();
    }

    @Override
    public CompletableFuture<List<Area>> loadAreas() {
        return CompletableFuture.supplyAsync(() -> {
            List<Area> areas = new ArrayList<>();
            File[] files = areasDir.toFile().listFiles((d, n) -> n.endsWith(".area"));
            if(files == null) {
                return areas;
            }

            for(File file : files) {
                String name = file.getName().replace(".area", "");
                try {
                    YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
                    areas.add(Area.fromYaml(name, yml));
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

                YamlConfiguration yml = new YamlConfiguration();
                yml.set("world",  area.getWorldUuid().toString());
                yml.set("min-x",  area.getMinX());
                yml.set("min-y",  area.getMinY());
                yml.set("min-z",  area.getMinZ());
                yml.set("max-x",  area.getMaxX());
                yml.set("max-y",  area.getMaxY());
                yml.set("max-z",  area.getMaxZ());

                yml.set("auto-reset.enabled", area.isAutoResetEnabled());
                int total = area.getScheduleSeconds() != null ? area.getScheduleSeconds() : 0;
                yml.set("auto-reset.hours",   total / 3600);
                yml.set("auto-reset.minutes", (total % 3600) / 60);
                yml.set("auto-reset.seconds", total % 60);

                yml.set("tracking-enabled", area.isTrackingEnabled());
                yml.set("max-changes", area.getMaxChanges() != null ? area.getMaxChanges() : -1);
                if(area.getCacheEntireArea() != null) {
                    yml.set("cache-entire-area", area.getCacheEntireArea());
                }

                try {
                    yml.save(areasDir.resolve(name + ".area").toFile());
                } catch(IOException e) {
                    Main.getInstance().getLogger().warning("Failed to save area '" + name + "': " + e.getMessage());
                }
            }

            File[] existing = areasDir.toFile().listFiles((d, n) -> n.endsWith(".area"));
            if(existing != null) {
                for(File f : existing) {
                    String n = f.getName().replace(".area", "");
                    if(!savedNames.contains(n)) {
                        f.delete();
                    }
                }
            }

            for(String name : savedNames) {
                File old = areasDir.resolve(name + ".json").toFile();
                if(old.exists()) {
                    old.delete();
                }
            }
        }, executor);
    }

    @Override
    public CompletableFuture<Void> deleteArea(String name) {
        return CompletableFuture.runAsync(() -> {
            File f = areasDir.resolve(name.toLowerCase() + ".area").toFile();
            if(f.exists()) {
                f.delete();
            }
        }, executor);
    }
}
