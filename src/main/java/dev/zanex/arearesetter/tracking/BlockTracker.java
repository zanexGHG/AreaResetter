package dev.zanex.arearesetter.tracking;

import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.api.AreaResetterAPI;
import dev.zanex.arearesetter.area.Area;
import dev.zanex.arearesetter.area.AreaManager;
import dev.zanex.arearesetter.area.BlockChange;
import dev.zanex.arearesetter.storage.StorageBackend;
import dev.zanex.arearesetter.util.SchedulerBridge;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class BlockTracker {
    private static final AtomicInteger THREAD_COUNTER = new AtomicInteger();

    private final AreaManager areaManager;
    private final StorageBackend storage;
    private final int maxChangesPerArea;
    private final boolean cacheBlockData;
    private final boolean cacheEntireArea;

    @Getter
    private final ExecutorService executor;

    private final ConcurrentHashMap<String, BlockData> blockDataCache;
    private final Set<String> snapshotAreas = ConcurrentHashMap.newKeySet();

    private final ConcurrentHashMap<String, ConcurrentHashMap<Long, BlockChange>> areaChanges
            = new ConcurrentHashMap<>();

    public BlockTracker(AreaManager areaManager, StorageBackend storage, ExecutorService executor) {
        this.areaManager = areaManager;
        this.storage = storage;
        this.executor = executor;

        FileConfiguration cfg = Main.getInstance().getPluginConfig();
        this.maxChangesPerArea = cfg.getInt("performance.max-changes-per-area", -1);
        this.cacheBlockData = cfg.getBoolean("performance.cache-block-data", true);
        this.cacheEntireArea = cfg.getBoolean("performance.cache-entire-area", false);
        this.blockDataCache = cacheBlockData ? new ConcurrentHashMap<>() : null;
    }

    public CompletableFuture<Void> load() {
        return storage.loadAllChanges().thenAccept(loaded -> {
            if(loaded.isEmpty()) {
                return;
            }
            loaded.forEach((name, changes) -> {
                areaChanges.put(name, new ConcurrentHashMap<>(changes));
                Main.getInstance().getLogger().info(
                        "Loaded " + changes.size() + " change(s) for area '" + name + "'");
            });
        });
    }

    public CompletableFuture<Void> save() {
        if(areaChanges.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        int count = areaChanges.size();
        Main.getInstance().getLogger().info("Saving changes for " + count + " area(s)...");
        CompletableFuture<?>[] futures = areaChanges.entrySet().stream()
                .map(e -> storage.saveChanges(e.getKey(), e.getValue()))
                .toArray(CompletableFuture[]::new);
        return CompletableFuture.allOf(futures);
    }

    public void snapshotArea(Area area) {
        World world = area.getWorld();
        if(world == null) {
            return;
        }

        String areaName = area.getName().toLowerCase();
        ConcurrentHashMap<Long, BlockChange> changes =
                areaChanges.computeIfAbsent(areaName, k -> new ConcurrentHashMap<>());

        int chunkMinX = area.getMinX() >> 4, chunkMaxX = area.getMaxX() >> 4;
        int chunkMinZ = area.getMinZ() >> 4, chunkMaxZ = area.getMaxZ() >> 4;

        for(int cx = chunkMinX; cx <= chunkMaxX; cx++) {
            for(int cz = chunkMinZ; cz <= chunkMaxZ; cz++) {
                int fCx = cx, fCz = cz;
                SchedulerBridge.runOnLocation(Main.getInstance(),
                        new Location(world, cx << 4, 0, cz << 4), () -> {
                    int xFrom = Math.max(area.getMinX(), fCx << 4), xTo = Math.min(area.getMaxX(), (fCx<<4)+15);
                    int zFrom = Math.max(area.getMinZ(), fCz << 4), zTo = Math.min(area.getMaxZ(), (fCz<<4)+15);
                    for(int x = xFrom; x <= xTo; x++) {
                        for(int y = area.getMinY(); y <= area.getMaxY(); y++) {
                            for(int z = zFrom; z <= zTo; z++) {
                                long key = positionKey(x, y, z);
                                BlockData data = world.getBlockAt(x, y, z).getBlockData();
                                changes.putIfAbsent(key, new BlockChange(x, y, z, data.getAsString()));
                            }
                        }
                    }
                });
            }
        }

        snapshotAreas.add(areaName);
        Main.getInstance().getLogger().info(
                "Snapshotting area '" + areaName + "' (" + area.volume() + " blocks)");
    }

    public boolean isCacheEntireArea() {
        return cacheEntireArea;
    }

    public void trackChange(Location location, BlockData originalData) {
        for(Area area : areaManager.getAllAreas()) {
            if(!area.contains(location)) {
                continue;
            }
            if(!area.isTrackingEnabled()) {
                return;
            }

            String areaName = area.getName().toLowerCase();
            if(snapshotAreas.contains(areaName)) {
                return;
            }

            ConcurrentHashMap<Long, BlockChange> changes =
                    areaChanges.computeIfAbsent(areaName, k -> new ConcurrentHashMap<>());

            int cap = area.getMaxChanges() != null ? area.getMaxChanges() : maxChangesPerArea;
            if(cap > 0 && changes.size() >= cap) {
                break;
            }

            long key = positionKey(location.getBlockX(), location.getBlockY(), location.getBlockZ());
            changes.putIfAbsent(key, new BlockChange(
                    location.getBlockX(), location.getBlockY(), location.getBlockZ(),
                    originalData.getAsString()));
            break;
        }
    }

    public CompletableFuture<Integer> resetArea(Area area) {
        return resetArea(area, executor, false, -1, cacheBlockData);
    }

    public CompletableFuture<Integer> resetArea(Area area, Executor exec, boolean keepChanges) {
        return resetArea(area, exec, keepChanges, -1, cacheBlockData);
    }

    public CompletableFuture<Integer> resetArea(Area area, Executor exec,
                                                boolean keepChanges, int maxChanges, boolean useBlockCache) {
        String areaName = area.getName().toLowerCase();
        ConcurrentHashMap<Long, BlockChange> changes = areaChanges.get(areaName);

        if(changes == null || changes.isEmpty()) {
            return CompletableFuture.completedFuture(0);
        }

        World world = area.getWorld();
        if(world == null) {
            return CompletableFuture.completedFuture(0);
        }

        Stream<BlockChange> stream = changes.values().stream();
        List<BlockChange> snapshot = (maxChanges > 0 ? stream.limit(maxChanges) : stream).toList();
        int count = snapshot.size();

        boolean actuallyKeep = keepChanges || snapshotAreas.contains(areaName);
        if(!actuallyKeep) {
            areaChanges.remove(areaName);
        }

        ConcurrentHashMap<String, BlockData> localCache = useBlockCache ? new ConcurrentHashMap<>() : null;

        return CompletableFuture.supplyAsync(() -> {
            for(BlockChange change : snapshot) {
                Location loc = new Location(world, change.x(), change.y(), change.z());
                BlockData data = localCache != null
                        ? localCache.computeIfAbsent(change.blockData(), Bukkit::createBlockData)
                        : Bukkit.createBlockData(change.blockData());

                SchedulerBridge.runOnLocation(Main.getInstance(), loc, () -> {
                    loc.getBlock().setBlockData(data, false);
                    Material mat = data.getMaterial();
                    if (mat == Material.WATER || mat == Material.LAVA) {
                        loc.getBlock().fluidTick();
                    } else {
                        loc.getBlock().setBlockData(data, true);
                    }
                });
            }

            if(!actuallyKeep) {
                storage.deleteChanges(areaName);
            }

            return count;
        }, exec);
    }

    public void clearChanges(String areaName) {
        String key = areaName.toLowerCase();
        areaChanges.remove(key);
        snapshotAreas.remove(key);
        storage.deleteChanges(key);
    }

    public int getChangeCount(String areaName) {
        ConcurrentHashMap<Long, BlockChange> changes = areaChanges.get(areaName.toLowerCase());
        return changes == null ? 0 : changes.size();
    }

    public void shutdown() {
        storage.close();
        executor.shutdown();
        try {
            if(!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch(InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private static long positionKey(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) | (((long) z & 0x3FFFFFF) << 26) | (((long) y & 0xFFF) << 52);
    }
}
