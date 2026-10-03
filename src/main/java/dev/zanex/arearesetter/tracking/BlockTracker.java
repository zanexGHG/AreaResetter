package dev.zanex.arearesetter.tracking;

import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.area.Area;
import dev.zanex.arearesetter.area.AreaManager;
import dev.zanex.arearesetter.area.BlockChange;
import dev.zanex.arearesetter.storage.StorageBackend;
import dev.zanex.arearesetter.util.SchedulerBridge;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

public final class BlockTracker {
    private static final int SHUTDOWN_TIMEOUT_SECONDS = 5;

    private final AreaManager areaManager;
    private final StorageBackend storage;

    private final int maxChangesPerArea;
    private final boolean cacheBlockData;

    @Getter
    private final boolean cacheEntireArea;

    @Getter
    private final ExecutorService executor;

    private final Set<String> snapshotAreas = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<String, ConcurrentHashMap<Long, BlockChange>> areaChanges = new ConcurrentHashMap<>();

    public BlockTracker(AreaManager areaManager, StorageBackend storage, ExecutorService executor) {
        this.areaManager = areaManager;
        this.storage = storage;
        this.executor = executor;

        FileConfiguration config = Main.getInstance().getPluginConfig();
        this.maxChangesPerArea = config.getInt("performance.max-changes-per-area", -1);
        this.cacheBlockData = config.getBoolean("performance.cache-block-data", true);
        this.cacheEntireArea = config.getBoolean("performance.cache-entire-area", false);
    }

    public CompletableFuture<Void> load() {
        return storage.loadAllChanges().thenAccept(loaded -> loaded.forEach((name, changes) -> {
            areaChanges.put(name, new ConcurrentHashMap<>(changes));
            Main.getInstance().getLogger().info(
                    "Loaded " + changes.size() + " change(s) for area '" + name + "'");
        }));
    }

    public CompletableFuture<Void> save() {
        if(areaChanges.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }

        Main.getInstance().getLogger().info("Saving changes for " + areaChanges.size() + " area(s)...");

        CompletableFuture<?>[] futures = areaChanges.entrySet().stream()
                .map(entry -> storage.saveChanges(entry.getKey(), entry.getValue()))
                .toArray(CompletableFuture[]::new);

        return CompletableFuture.allOf(futures);
    }

    /**
     * Records the whole area up front so individual edits need no tracking.
     * Chunks go through the region scheduler, which is what makes this Folia-safe.
     */
    public void snapshotArea(Area area) {
        World world = area.getWorld();
        if(world == null) {
            return;
        }

        String areaName = area.getName().toLowerCase();
        ConcurrentHashMap<Long, BlockChange> changes =
                areaChanges.computeIfAbsent(areaName, name -> new ConcurrentHashMap<>());

        for(int cx = area.getMinX() >> 4; cx <= area.getMaxX() >> 4; cx++) {
            for(int cz = area.getMinZ() >> 4; cz <= area.getMaxZ() >> 4; cz++) {
                int chunkX = cx;
                int chunkZ = cz;

                SchedulerBridge.runOnLocation(Main.getInstance(),
                        new Location(world, chunkX << 4, 0, chunkZ << 4),
                        () -> snapshotChunk(area, world, changes, chunkX, chunkZ));
            }
        }

        snapshotAreas.add(areaName);
        Main.getInstance().getLogger().info(
                "Snapshotting area '" + areaName + "' (" + area.volume() + " blocks)");
    }

    /**
     * Reads the block's data only once the area is known, keeping the cost off
     * hot events such as fluid flow.
     */
    public void trackChange(Block block) {
        Map<Long, BlockChange> changes = changesFor(block.getWorld(), block.getX(), block.getY(), block.getZ());
        if(changes != null) {
            record(changes, block.getX(), block.getY(), block.getZ(), block.getBlockData());
        }
    }

    /** For events that already hold the pre-change data, such as block placement. */
    public void trackChange(Location location, BlockData originalData) {
        int x = location.getBlockX();
        int y = location.getBlockY();
        int z = location.getBlockZ();

        Map<Long, BlockChange> changes = changesFor(location.getWorld(), x, y, z);
        if(changes != null) {
            record(changes, x, y, z, originalData);
        }
    }

    /** @return where to record this position, or {@code null} if it is not tracked */
    private Map<Long, BlockChange> changesFor(World world, int x, int y, int z) {
        for(Area area : areaManager.getAllAreas()) {
            if(!area.contains(world, x, y, z)) {
                continue;
            }

            if(!area.isTrackingEnabled()) {
                return null;
            }

            String areaName = area.getName().toLowerCase();
            if(snapshotAreas.contains(areaName)) {
                return null;
            }

            Map<Long, BlockChange> changes =
                    areaChanges.computeIfAbsent(areaName, name -> new ConcurrentHashMap<>());

            int cap = area.getMaxChanges() != null ? area.getMaxChanges() : maxChangesPerArea;
            return cap > 0 && changes.size() >= cap ? null : changes;
        }

        return null;
    }

    private static void record(Map<Long, BlockChange> changes, int x, int y, int z, BlockData data) {
        changes.putIfAbsent(positionKey(x, y, z), new BlockChange(x, y, z, data.getAsString()));
    }

    public CompletableFuture<Integer> resetArea(Area area) {
        return resetArea(area, executor, false, -1, cacheBlockData);
    }

    public CompletableFuture<Integer> resetArea(Area area, Executor exec, boolean keepChanges,
                                                int maxChanges, boolean useBlockCache) {
        String areaName = area.getName().toLowerCase();
        World world = area.getWorld();
        ConcurrentHashMap<Long, BlockChange> changes = areaChanges.get(areaName);

        if(world == null || changes == null || changes.isEmpty()) {
            return CompletableFuture.completedFuture(0);
        }

        List<BlockChange> snapshot = new ArrayList<>(changes.values());
        if(maxChanges > 0 && snapshot.size() > maxChanges) {
            snapshot = snapshot.subList(0, maxChanges);
        }

        // A snapshotted area is its own baseline, so its changes always survive a reset.
        boolean keep = keepChanges || snapshotAreas.contains(areaName);
        if(!keep) {
            areaChanges.remove(areaName);
        }

        List<BlockChange> pending = snapshot;
        Map<String, BlockData> blockDataCache = useBlockCache ? new ConcurrentHashMap<>() : null;

        return CompletableFuture.supplyAsync(() -> {
            for(BlockChange change : pending) {
                Location location = new Location(world, change.x(), change.y(), change.z());
                BlockData data = blockDataCache != null
                        ? blockDataCache.computeIfAbsent(change.blockData(), Bukkit::createBlockData)
                        : Bukkit.createBlockData(change.blockData());

                SchedulerBridge.runOnLocation(Main.getInstance(), location, () -> restore(location, data));
            }

            if(!keep) {
                storage.deleteChanges(areaName);
            }

            return pending.size();
        }, exec);
    }

    public void clearChanges(String areaName) {
        String key = areaName.toLowerCase();
        areaChanges.remove(key);
        snapshotAreas.remove(key);
        storage.deleteChanges(key);
    }

    public int getChangeCount(String areaName) {
        Map<Long, BlockChange> changes = areaChanges.get(areaName.toLowerCase());
        return changes == null ? 0 : changes.size();
    }

    public void shutdown() {
        storage.close();
        executor.shutdown();

        try {
            if(!executor.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch(InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private void snapshotChunk(Area area, World world, Map<Long, BlockChange> changes, int chunkX, int chunkZ) {
        int fromX = Math.max(area.getMinX(), chunkX << 4);
        int toX = Math.min(area.getMaxX(), (chunkX << 4) + 15);
        int fromZ = Math.max(area.getMinZ(), chunkZ << 4);
        int toZ = Math.min(area.getMaxZ(), (chunkZ << 4) + 15);

        for(int x = fromX; x <= toX; x++) {
            for(int y = area.getMinY(); y <= area.getMaxY(); y++) {
                for(int z = fromZ; z <= toZ; z++) {
                    String data = world.getBlockAt(x, y, z).getBlockData().getAsString();
                    changes.putIfAbsent(positionKey(x, y, z), new BlockChange(x, y, z, data));
                }
            }
        }
    }

    // No physics, so restoring a wall cannot knock its neighbours loose; fluids need one update to settle.
    private static void restore(Location location, BlockData data) {
        Block block = location.getBlock();
        block.setBlockData(data, false);

        Material material = data.getMaterial();
        if(material == Material.WATER || material == Material.LAVA) {
            block.setBlockData(data, true);
        }
    }

    private static long positionKey(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) | (((long) z & 0x3FFFFFF) << 26) | (((long) y & 0xFFF) << 52);
    }
}
