package dev.zanex.arearesetter.storage;

import dev.zanex.arearesetter.area.BlockChange;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Storage backend for temporary block-change tracking data (used to reset areas). */
public interface StorageBackend {
    CompletableFuture<Map<String, Map<Long, BlockChange>>> loadAllChanges();
    CompletableFuture<Void> saveChanges(String areaName, Map<Long, BlockChange> changes);
    CompletableFuture<Void> deleteChanges(String areaName);
    void close();
}
