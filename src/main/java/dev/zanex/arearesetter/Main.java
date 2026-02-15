package dev.zanex.arearesetter;

import dev.zanex.arearesetter.area.Area;
import dev.zanex.arearesetter.area.AreaManager;
import dev.zanex.arearesetter.area.BlockChange;
import dev.zanex.arearesetter.commands.AreaResetterCommand;
import dev.zanex.arearesetter.config.Messages;
import dev.zanex.arearesetter.listeners.BlockListener;
import dev.zanex.arearesetter.listeners.WandListener;
import dev.zanex.arearesetter.scheduler.ResetScheduler;
import dev.zanex.arearesetter.selection.SelectionManager;
import dev.zanex.arearesetter.storage.AreaStorageBackend;
import dev.zanex.arearesetter.storage.StorageBackend;
import dev.zanex.arearesetter.storage.StorageFactory;
import dev.zanex.arearesetter.tracking.BlockTracker;
import dev.zanex.arearesetter.util.SchedulerBridge;
import lombok.Getter;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class Main extends JavaPlugin {
    @Getter private static Main instance;

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final AtomicInteger THREAD_COUNT = new AtomicInteger();

    private FileConfiguration pluginConfig;

    @Getter private AreaManager areaManager;
    @Getter private SelectionManager selectionManager;
    @Getter private BlockTracker blockTracker;
    private ResetScheduler resetScheduler;
    private ExecutorService executor;
    private StorageBackend changesStorage;
    private AreaStorageBackend areaStorage;
    private Object autoSaveTask;

    @Override
    public void onEnable() {
        instance = this;

        loadConfigs();

        int threads = pluginConfig.getInt("performance.max-threads", 4);
        executor = Executors.newFixedThreadPool(Math.max(1, threads), r -> {
            Thread t = new Thread(r, "AreaResetter-" + THREAD_COUNT.incrementAndGet());
            t.setDaemon(true);
            return t;
        });

        changesStorage = StorageFactory.createChanges(getDataFolder().toPath().resolve("changes"), executor);
        areaStorage = StorageFactory.createAreas(getDataFolder().toPath(), executor);

        migrateStorageIfNeeded();

        areaManager = new AreaManager(areaStorage);
        selectionManager = new SelectionManager();
        blockTracker = new BlockTracker(areaManager, changesStorage, executor);
        resetScheduler = new ResetScheduler(areaManager, blockTracker);

        areaManager.load().thenRun(() ->
            blockTracker.load().thenRun(() -> {
                getServer().sendMessage(Messages.get("area.loaded",
                        Placeholder.unparsed("count", String.valueOf(areaManager.getAreaNames().size()))));

                if(blockTracker.isCacheEntireArea()) {
                    areaManager.getAllAreas().forEach(blockTracker::snapshotArea);
                }

                if(pluginConfig.getBoolean("reset-on-start", true)) {
                    areaManager.getAllAreas().forEach(a -> blockTracker.resetArea(a));
                }

                startScheduler();
            })
        );

        getServer().getPluginManager().registerEvents(new WandListener(selectionManager), this);
        getServer().getPluginManager().registerEvents(new BlockListener(blockTracker), this);

        AreaResetterCommand handler =
                new AreaResetterCommand(areaManager, selectionManager, blockTracker, resetScheduler);
        PluginCommand cmd = getCommand("arearesetter");
        if(cmd != null) {
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }

        int autoSaveInterval = pluginConfig.getInt("auto-save.interval", 300);
        if(autoSaveInterval > 0) {
            autoSaveTask = SchedulerBridge.runAsyncRepeating(this,
                    () -> blockTracker.save(), autoSaveInterval);
        }

        getServer().sendMessage(MM.deserialize(banner(true)));
    }

    @Override
    public void onDisable() {
        if(resetScheduler != null) {
            resetScheduler.stop();
        }
        if(selectionManager != null) {
            selectionManager.stopAllParticles();
        }
        if(autoSaveTask != null) {
            SchedulerBridge.cancel(autoSaveTask);
        }

        // Save both before shutting down the executor
        try {
            List<CompletableFuture<?>> saves = new ArrayList<>();
            if(blockTracker != null) {
                saves.add(blockTracker.save());
            }
            if(areaManager != null) {
                saves.add(areaManager.save());
            }
            CompletableFuture.allOf(saves.toArray(new CompletableFuture[0])).join();
        } catch(Exception e) {
            getLogger().warning("Error saving on shutdown: " + e.getMessage());
        }

        if(blockTracker != null) {
            blockTracker.shutdown();
        } else if(changesStorage != null) {
            changesStorage.close();
        }
        if(areaStorage != null) {
            areaStorage.close();
        }

        StorageFactory.closePool();

        if(executor != null && !executor.isShutdown()) {
            executor.shutdown();
            try {
                executor.awaitTermination(3, TimeUnit.SECONDS);
            } catch(InterruptedException ignored) {}
        }

        getServer().sendMessage(MM.deserialize(banner(false)));
    }

    public FileConfiguration getPluginConfig() {
        return pluginConfig;
    }

    private void loadConfigs() {
        saveFlat("configs/config.yml",   "config.yml");
        saveFlat("configs/messages.yml", "messages.yml");
        saveFlat("configs/mysql.yml",    "mysql.yml");

        pluginConfig = YamlConfiguration.loadConfiguration(new File(getDataFolder(), "config.yml"));
        Messages.load(this);
    }

    private void saveFlat(String resource, String target) {
        File out = new File(getDataFolder(), target);
        if(out.exists()) {
            return;
        }
        getDataFolder().mkdirs();
        try(InputStream in = getResource(resource)) {
            if(in == null) {
                getLogger().warning("Missing resource: " + resource);
                return;
            }
            Files.copy(in, out.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch(IOException e) {
            getLogger().warning("Failed to save " + target + ": " + e.getMessage());
        }
    }

    private void migrateStorageIfNeeded() {
        String newAreas = StorageFactory.areasType();
        String newChanges = StorageFactory.changesType();

        Path dataDir = getDataFolder().toPath();
        Path areasDir = dataDir.resolve("areas");
        Path changesDir = dataDir.resolve("changes");

        if(!newAreas.equals("mysql")) {
            String oldAreas = detectOldAreasType(areasDir, newAreas);
            if(oldAreas != null) {
                migrateAreas(oldAreas, newAreas);
            }
        }

        String oldChanges = detectOldChangesType(changesDir, newChanges);
        if(oldChanges != null) {
            migrateChanges(oldChanges, newChanges);
        }
    }

    private String detectOldAreasType(Path areasDir, String currentType) {
        boolean hasJson = hasFiles(areasDir, ".json");
        boolean hasYml = hasFiles(areasDir, ".area");
        if(currentType.equals("json") && !hasJson && hasYml) {
            return "yml";
        }
        if(currentType.equals("yml") && !hasYml && hasJson) {
            return "json";
        }
        return null;
    }

    private String detectOldChangesType(Path changesDir, String currentType) {
        boolean hasJson = hasFiles(changesDir, ".json");
        boolean hasYml = hasFiles(changesDir, ".yml");
        boolean hasBin = hasFiles(changesDir, ".area");
        if(currentType.equals("binary") && !hasBin) {
            if(hasJson) return "json";
            if(hasYml) return "yml";
        }
        if(currentType.equals("json") && !hasJson) {
            if(hasBin) return "binary";
            if(hasYml) return "yml";
        }
        if(currentType.equals("yml") && !hasYml) {
            if(hasBin) return "binary";
            if(hasJson) return "json";
        }
        return null;
    }

    private boolean hasFiles(Path dir, String ext) {
        File[] files = dir.toFile().listFiles((d, n) -> n.endsWith(ext));
        return files != null && files.length > 0;
    }

    private void migrateAreas(String oldType, String newType) {
        getLogger().info("Migrating area storage: " + oldType + " -> " + newType);

        Path dataDir = getDataFolder().toPath();
        AreaStorageBackend oldStorage = StorageFactory.createAreasOfType(oldType, dataDir, Runnable::run);
        try {
            List<Area> areas = oldStorage.loadAreas().join();
            if(areas.isEmpty()) {
                getLogger().info("No areas found in old format, skipping migration.");
                return;
            }

            areaStorage.saveAreas(areas).join();
            getLogger().info("Migrated " + areas.size() + " area(s): " + oldType + " -> " + newType + ".");

            if(!oldType.equals("mysql")) {
                deleteAreaFiles(oldType, dataDir);
            }
        } catch(Exception e) {
            getLogger().warning("Area migration failed: " + e.getMessage());
        } finally {
            oldStorage.close();
        }
    }

    private void migrateChanges(String oldType, String newType) {
        getLogger().info("Migrating changes storage: " + oldType + " -> " + newType);

        Path changesDir = getDataFolder().toPath().resolve("changes");
        StorageBackend oldStorage = StorageFactory.createChangesOfType(oldType, changesDir, Runnable::run);
        try {
            Map<String, Map<Long, BlockChange>> all = oldStorage.loadAllChanges().join();
            if(all.isEmpty()) {
                getLogger().info("No changes found in old format, skipping migration.");
                return;
            }

            int total = all.values().stream().mapToInt(Map::size).sum();
            CompletableFuture<?>[] saves = all.entrySet().stream()
                    .map(e -> changesStorage.saveChanges(e.getKey(), e.getValue()))
                    .toArray(CompletableFuture[]::new);

            CompletableFuture.allOf(saves).join();
            getLogger().info("Migrated " + all.size() + " area(s) (" + total + " blocks) changes: "
                    + oldType + " -> " + newType + ".");
            deleteChangesFiles(oldType, changesDir);
        } catch(Exception e) {
            getLogger().warning("Changes migration failed: " + e.getMessage());
        } finally {
            oldStorage.close();
        }
    }

    private void deleteAreaFiles(String type, Path dataDir) {
        String ext = type.equals("json") ? ".json" : ".area";
        File[] files = dataDir.resolve("areas").toFile().listFiles((d, n) -> n.endsWith(ext));
        if(files != null) {
            for(File f : files) {
                f.delete();
            }
        }
    }

    private void deleteChangesFiles(String type, Path changesDir) {
        String ext = switch(type) {
            case "json" -> ".json";
            case "yml" -> ".yml";
            default -> ".area";
        };

        File[] files = changesDir.toFile().listFiles((d, n) -> n.endsWith(ext));
        if(files != null) {
            for(File f : files) {
                f.delete();
            }
        }
    }

    private void startScheduler() {
        if(!pluginConfig.getBoolean("scheduler.enabled", true)) {
            return;
        }

        resetScheduler.start(
            pluginConfig.getInt("scheduler.hours",   0),
            pluginConfig.getInt("scheduler.seconds", 0),
            pluginConfig.getInt("scheduler.minutes", 30)
        );
    }

    private String banner(boolean enable) {
        String ver   = getDescription().getVersion();
        String state = enable ? "<green>enabled" : "<red>disabled";
        String arrow = enable ? "<green>▲" : "<red>▼";
        return arrow + " <gradient:#a8b4e0:#e0a4d8><b>AreaResetter</b></gradient> <dark_gray>v" + ver + " <dark_gray>— " + state;
    }
}
