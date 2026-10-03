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
import dev.zanex.arearesetter.util.Chat;
import dev.zanex.arearesetter.util.SchedulerBridge;
import lombok.Getter;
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
    private static final int SHUTDOWN_TIMEOUT_SECONDS = 3;

    @Getter private static Main instance;

    private static final AtomicInteger THREAD_COUNT = new AtomicInteger();

    @Getter private FileConfiguration pluginConfig;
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

        Chat.init(this);
        loadConfigs();

        int threads = Math.max(1, pluginConfig.getInt("performance.max-threads", 4));
        executor = Executors.newFixedThreadPool(threads, runnable -> {
            Thread thread = new Thread(runnable, "AreaResetter-" + THREAD_COUNT.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });

        changesStorage = StorageFactory.createChanges(getDataFolder().toPath().resolve("changes"), executor);
        areaStorage = StorageFactory.createAreas(getDataFolder().toPath(), executor);

        migrateStorageIfNeeded();

        areaManager = new AreaManager(areaStorage);
        selectionManager = new SelectionManager();
        blockTracker = new BlockTracker(areaManager, changesStorage, executor);
        resetScheduler = new ResetScheduler(areaManager, blockTracker);

        areaManager.load().thenRun(() -> blockTracker.load().thenRun(this::onDataLoaded));

        getServer().getPluginManager().registerEvents(new WandListener(selectionManager), this);
        getServer().getPluginManager().registerEvents(new BlockListener(blockTracker), this);

        AreaResetterCommand handler =
                new AreaResetterCommand(areaManager, selectionManager, blockTracker, resetScheduler);

        PluginCommand command = getCommand("arearesetter");
        if(command != null) {
            command.setExecutor(handler);
            command.setTabCompleter(handler);
        }

        int autoSaveInterval = pluginConfig.getInt("auto-save.interval", 300);
        if(autoSaveInterval > 0) {
            autoSaveTask = SchedulerBridge.runAsyncRepeating(this, () -> blockTracker.save(), autoSaveInterval);
        }

        Chat.broadcast(Chat.render(banner(true)));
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

        flushToDisk();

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
                executor.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch(InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        Chat.broadcast(Chat.render(banner(false)));
        Chat.close();
    }

    private void onDataLoaded() {
        Chat.broadcast(Messages.get("area.loaded",
                Placeholder.unparsed("count", String.valueOf(areaManager.getAreaNames().size()))));

        if(blockTracker.isCacheEntireArea()) {
            areaManager.getAllAreas().forEach(blockTracker::snapshotArea);
        }

        if(pluginConfig.getBoolean("reset-on-start", true)) {
            areaManager.getAllAreas().forEach(area -> blockTracker.resetArea(area));
        }

        startScheduler();
    }

    /** Both stores have to be flushed before the executor they run on is shut down. */
    private void flushToDisk() {
        List<CompletableFuture<?>> saves = new ArrayList<>();
        if(blockTracker != null) {
            saves.add(blockTracker.save());
        }
        if(areaManager != null) {
            saves.add(areaManager.save());
        }

        try {
            CompletableFuture.allOf(saves.toArray(new CompletableFuture[0])).join();
        } catch(Exception e) {
            getLogger().warning("Error saving on shutdown: " + e.getMessage());
        }
    }

    private void loadConfigs() {
        saveFlat("configs/config.yml", "config.yml");
        saveFlat("configs/messages.yml", "messages.yml");
        saveFlat("configs/mysql.yml", "mysql.yml");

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
        Path dataDir = getDataFolder().toPath();
        String areasType = StorageFactory.areasType();
        String changesType = StorageFactory.changesType();

        if(!areasType.equals("mysql")) {
            String previous = detectPreviousAreasType(dataDir.resolve("areas"), areasType);
            if(previous != null) {
                migrateAreas(previous, areasType, dataDir);
            }
        }

        String previousChanges = detectPreviousChangesType(dataDir.resolve("changes"), changesType);
        if(previousChanges != null) {
            migrateChanges(previousChanges, changesType, dataDir.resolve("changes"));
        }
    }

    private String detectPreviousAreasType(Path areasDir, String currentType) {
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

    private String detectPreviousChangesType(Path changesDir, String currentType) {
        boolean hasJson = hasFiles(changesDir, ".json");
        boolean hasYml = hasFiles(changesDir, ".yml");
        boolean hasBinary = hasFiles(changesDir, ".area");

        if(currentType.equals("binary") && !hasBinary) {
            return hasJson ? "json" : hasYml ? "yml" : null;
        }
        if(currentType.equals("json") && !hasJson) {
            return hasBinary ? "binary" : hasYml ? "yml" : null;
        }
        if(currentType.equals("yml") && !hasYml) {
            return hasBinary ? "binary" : hasJson ? "json" : null;
        }
        return null;
    }

    private boolean hasFiles(Path dir, String extension) {
        File[] files = dir.toFile().listFiles((parent, name) -> name.endsWith(extension));
        return files != null && files.length > 0;
    }

    private void migrateAreas(String from, String to, Path dataDir) {
        getLogger().info("Migrating area storage: " + from + " -> " + to);

        AreaStorageBackend source = StorageFactory.createAreasOfType(from, dataDir, Runnable::run);
        try {
            List<Area> areas = source.loadAreas().join();
            if(areas.isEmpty()) {
                getLogger().info("No areas found in old format, skipping migration.");
                return;
            }

            areaStorage.saveAreas(areas).join();
            getLogger().info("Migrated " + areas.size() + " area(s): " + from + " -> " + to + ".");

            deleteFiles(dataDir.resolve("areas"), from.equals("json") ? ".json" : ".area");
        } catch(Exception e) {
            getLogger().warning("Area migration failed: " + e.getMessage());
        } finally {
            source.close();
        }
    }

    private void migrateChanges(String from, String to, Path changesDir) {
        getLogger().info("Migrating changes storage: " + from + " -> " + to);

        StorageBackend source = StorageFactory.createChangesOfType(from, changesDir, Runnable::run);
        try {
            Map<String, Map<Long, BlockChange>> all = source.loadAllChanges().join();
            if(all.isEmpty()) {
                getLogger().info("No changes found in old format, skipping migration.");
                return;
            }

            int blocks = all.values().stream().mapToInt(Map::size).sum();
            CompletableFuture<?>[] saves = all.entrySet().stream()
                    .map(entry -> changesStorage.saveChanges(entry.getKey(), entry.getValue()))
                    .toArray(CompletableFuture[]::new);

            CompletableFuture.allOf(saves).join();
            getLogger().info("Migrated " + all.size() + " area(s) (" + blocks + " blocks) changes: "
                    + from + " -> " + to + ".");

            deleteFiles(changesDir, changesExtension(from));
        } catch(Exception e) {
            getLogger().warning("Changes migration failed: " + e.getMessage());
        } finally {
            source.close();
        }
    }

    private static String changesExtension(String type) {
        if(type.equals("json")) {
            return ".json";
        }
        return type.equals("yml") ? ".yml" : ".area";
    }

    private void deleteFiles(Path dir, String extension) {
        File[] files = dir.toFile().listFiles((parent, name) -> name.endsWith(extension));
        if(files == null) {
            return;
        }

        for(File file : files) {
            if(!file.delete()) {
                getLogger().warning("Could not delete migrated file: " + file.getName());
            }
        }
    }

    private void startScheduler() {
        if(!pluginConfig.getBoolean("scheduler.enabled", true)) {
            return;
        }

        resetScheduler.start(
                pluginConfig.getInt("scheduler.hours", 0),
                pluginConfig.getInt("scheduler.minutes", 30),
                pluginConfig.getInt("scheduler.seconds", 0)
        );
    }

    private String banner(boolean enabled) {
        return (enabled ? "<green>▲" : "<red>▼")
                + " <gradient:#a8b4e0:#e0a4d8><b>AreaResetter</b></gradient>"
                + " <dark_gray>v" + getDescription().getVersion()
                + " <dark_gray>— " + (enabled ? "<green>enabled" : "<red>disabled");
    }
}
