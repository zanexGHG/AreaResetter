package dev.zanex.arearesetter.storage;

import dev.zanex.arearesetter.area.Area;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Storage backend for area configuration (positions, names, per-area settings). */
public interface AreaStorageBackend {
    CompletableFuture<List<Area>> loadAreas();
    CompletableFuture<Void> saveAreas(Collection<Area> areas);

    /** Called when a single area is removed. File-based backends ignore this (full rewrite on save). */
    default CompletableFuture<Void> deleteArea(String name) {
        return CompletableFuture.completedFuture(null);
    }

    default void close() {}
}
