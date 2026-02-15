package dev.zanex.arearesetter.api;

import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.area.Area;
import org.bukkit.Location;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Public API for AreaResetter. Obtain the singleton via {@link #get()}.
 *
 * <p>The API is only available after the plugin has been enabled. Calling
 * {@link #get()} before that will throw {@link IllegalStateException}.
 */
public final class AreaResetterAPI {
    private static final AreaResetterAPI INSTANCE = new AreaResetterAPI();

    /**
     * Returns the API singleton.
     *
     * @throws IllegalStateException if AreaResetter is not loaded
     */
    @NotNull
    public static AreaResetterAPI get() {
        if(Main.getInstance() == null) {
            throw new IllegalStateException("AreaResetter is not loaded.");
        }
        return INSTANCE;
    }

    /**
     * Returns an unmodifiable view of all registered area names (lower-case).
     */
    @NotNull
    public Collection<String> getAreaNames() {
        return Main.getInstance().getAreaManager().getAreaNames();
    }

    /**
     * Returns the area with the given name, or {@code null} if not found.
     *
     * @param name area name (case-insensitive)
     */
    @Nullable
    public Area getArea(@NotNull String name) {
        return Main.getInstance().getAreaManager().getArea(name);
    }

    /**
     * Returns {@code true} if an area with the given name exists.
     *
     * @param name area name (case-insensitive)
     */
    public boolean areaExists(@NotNull String name) {
        return Main.getInstance().getAreaManager().exists(name);
    }

    /**
     * Returns {@code true} if the given location is inside any registered area.
     *
     * @param location location to test
     */
    public boolean isInsideAnyArea(@NotNull Location location) {
        return Main.getInstance().getAreaManager().getAllAreas()
                .stream().anyMatch(a -> a.contains(location));
    }

    /**
     * Returns the number of tracked block changes for the given area.
     *
     * @param areaName area name (case-insensitive)
     */
    public int getChangeCount(@NotNull String areaName) {
        return Main.getInstance().getBlockTracker().getChangeCount(areaName);
    }

    /**
     * Resets the given area using default settings.
     * Returns a future that resolves to the number of blocks restored.
     *
     * @param areaName area name (case-insensitive)
     */
    @NotNull
    public CompletableFuture<Integer> resetArea(@NotNull String areaName) {
        Area area = Main.getInstance().getAreaManager().getArea(areaName);
        if(area == null) {
            return CompletableFuture.completedFuture(0);
        }

        return Main.getInstance().getBlockTracker().resetArea(area);
    }

    /**
     * Resets all registered areas using default settings.
     */
    public void resetAllAreas() {
        Main.getInstance().getAreaManager().getAllAreas().forEach(area -> Main.getInstance().getBlockTracker().resetArea(area));
    }

    /**
     * Creates a new {@link ResetBuilder} for the given area, allowing
     * fine-grained control over the reset operation.
     *
     * @param areaName area name (case-insensitive)
     */
    @NotNull
    public ResetBuilder resetBuilder(@NotNull String areaName) {
        return new ResetBuilder(areaName);
    }

    /**
     * Returns the shared {@link Executor} used for async reset operations.
     */
    @NotNull
    public Executor getResetExecutor() {
        return Main.getInstance().getBlockTracker().getExecutor();
    }
}
