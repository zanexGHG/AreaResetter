package dev.zanex.arearesetter.storage;

import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.storage.area.JsonAreaStorage;
import dev.zanex.arearesetter.storage.area.YmlAreaStorage;
import dev.zanex.arearesetter.storage.changes.BinaryChangesStorage;
import dev.zanex.arearesetter.storage.changes.JsonChangesStorage;
import dev.zanex.arearesetter.storage.changes.YmlChangesStorage;
import dev.zanex.arearesetter.storage.mysql.MySQLAreaStorage;
import dev.zanex.arearesetter.storage.mysql.MySQLPool;

import java.nio.file.Path;
import java.util.concurrent.Executor;

public final class StorageFactory {
    private StorageFactory() {}

    private static MySQLPool sharedPool = null;

    public static StorageBackend createChanges(Path changesDir, Executor executor) {
        return createChangesOfType(changesType(), changesDir, executor);
    }

    public static AreaStorageBackend createAreas(Path dataDir, Executor executor) {
        return createAreasOfType(areasType(), dataDir, executor);
    }

    public static StorageBackend createChangesOfType(String type, Path changesDir, Executor executor) {
        return switch(type) {
            case "json" -> new JsonChangesStorage(changesDir, executor);
            case "yml" -> new YmlChangesStorage(changesDir, executor);
            default -> new BinaryChangesStorage(changesDir, executor);
        };
    }

    public static AreaStorageBackend createAreasOfType(String type, Path dataDir, Executor executor) {
        return switch(type) {
            case "mysql" -> {
                if(!mysqlAvailable()) {
                    warnNoHikari("yml (areas)");
                    yield new YmlAreaStorage(dataDir, executor);
                }
                yield new MySQLAreaStorage(getOrCreatePool(), executor);
            }
            case "json" -> new JsonAreaStorage(dataDir, executor);
            default -> new YmlAreaStorage(dataDir, executor);
        };
    }

    public static String areasType() {
        return Main.getInstance().getPluginConfig()
                .getString("storage.areas.type", "yml").toLowerCase();
    }

    public static String changesType() {
        return Main.getInstance().getPluginConfig()
                .getString("storage.changes.type", "binary").toLowerCase();
    }

    public static void closePool() {
        if(sharedPool != null) {
            sharedPool.close();
            sharedPool = null;
        }
    }

    private static MySQLPool getOrCreatePool() {
        if(sharedPool == null || sharedPool.isClosed()) {
            sharedPool = new MySQLPool();
        }
        return sharedPool;
    }

    private static boolean mysqlAvailable() {
        try {
            Class.forName("com.zaxxer.hikari.HikariConfig");
            return true;
        } catch(ClassNotFoundException e) {
            return false;
        }
    }

    private static void warnNoHikari(String fallback) {
        Main.getInstance().getLogger().warning(
                "HikariCP not found — MySQL unavailable. Falling back to " + fallback + ". " +
                "Run Paper or shade HikariCP to enable MySQL.");
    }
}
