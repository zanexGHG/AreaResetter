package dev.zanex.arearesetter.area;

import dev.zanex.arearesetter.storage.AreaStorageBackend;

import java.util.Collection;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public final class AreaManager {
    private final AreaStorageBackend storage;
    private final ConcurrentHashMap<String, Area> areas = new ConcurrentHashMap<>();

    public AreaManager(AreaStorageBackend storage) {
        this.storage = storage;
    }

    public CompletableFuture<Void> load() {
        return storage.loadAreas().thenAccept(list ->
                list.forEach(area -> areas.put(area.getName().toLowerCase(), area)));
    }

    public CompletableFuture<Void> save() {
        return storage.saveAreas(areas.values());
    }

    public void addArea(Area area) {
        areas.put(area.getName().toLowerCase(), area);
        save();
    }

    public void removeArea(String name) {
        String lower = name.toLowerCase();
        areas.remove(lower);
        storage.deleteArea(lower);
        save();
    }

    public void replaceArea(Area area) {
        areas.put(area.getName().toLowerCase(), area);
        save();
    }

    public Area getArea(String name) {
        return areas.get(name.toLowerCase());
    }

    public Collection<Area> getAllAreas() {
        return areas.values();
    }

    public Collection<String> getAreaNames() {
        return areas.keySet();
    }

    public boolean exists(String name) {
        return areas.containsKey(name.toLowerCase());
    }
}
