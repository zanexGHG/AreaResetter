package dev.zanex.arearesetter.storage;

import dev.zanex.arearesetter.area.Area;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public interface AreaStorageBackend {
    CompletableFuture<List<Area>> loadAreas();
    CompletableFuture<Void> saveAreas(Collection<Area> areas);

    default CompletableFuture<Void> deleteArea(String name) {
        return CompletableFuture.completedFuture(null);
    }

    default void close() {}
}
