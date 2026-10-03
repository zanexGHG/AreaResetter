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
    private static MySQLPool sharedPool;

    private StorageFactory() {
    }

    public static StorageBackend createChanges(Path changesDir, Executor executor) {
        return createChangesOfType(changesType(), changesDir, executor);
    }

    public static AreaStorageBackend createAreas(Path dataDir, Executor executor) {
        return createAreasOfType(areasType(), dataDir, executor);
    }

    public static StorageBackend createChangesOfType(String type, Path changesDir, Executor executor) {
        switch(type) {
            case "json":
                return new JsonChangesStorage(changesDir, executor);
            case "yml":
                return new YmlChangesStorage(changesDir, executor);
            default:
                return new BinaryChangesStorage(changesDir, executor);
        }
    }

    public static AreaStorageBackend createAreasOfType(String type, Path dataDir, Executor executor) {
        switch(type) {
            case "mysql":
                if(mysqlAvailable()) {
                    return new MySQLAreaStorage(getOrCreatePool(), executor);
                }

                Main.getInstance().getLogger().warning(
                        "HikariCP not found - MySQL unavailable, falling back to yml for areas.");
                return new YmlAreaStorage(dataDir, executor);
            case "json":
                return new JsonAreaStorage(dataDir, executor);
            default:
                return new YmlAreaStorage(dataDir, executor);
        }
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
}
