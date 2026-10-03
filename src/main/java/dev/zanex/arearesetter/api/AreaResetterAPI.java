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
 * Public API for AreaResetter, obtained through {@link #get()} once the plugin
 * is enabled. Area names are matched case-insensitively throughout.
 */
public final class AreaResetterAPI {
    private static final AreaResetterAPI INSTANCE = new AreaResetterAPI();

    private AreaResetterAPI() {
    }

    /**
     * @throws IllegalStateException if AreaResetter is not loaded
     */
    @NotNull
    public static AreaResetterAPI get() {
        if(Main.getInstance() == null) {
            throw new IllegalStateException("AreaResetter is not loaded.");
        }

        return INSTANCE;
    }

    @NotNull
    public Collection<String> getAreaNames() {
        return Main.getInstance().getAreaManager().getAreaNames();
    }

    @Nullable
    public Area getArea(@NotNull String name) {
        return Main.getInstance().getAreaManager().getArea(name);
    }

    public boolean areaExists(@NotNull String name) {
        return Main.getInstance().getAreaManager().exists(name);
    }

    public boolean isInsideAnyArea(@NotNull Location location) {
        return Main.getInstance().getAreaManager().getAllAreas()
                .stream().anyMatch(area -> area.contains(location));
    }

    public int getChangeCount(@NotNull String areaName) {
        return Main.getInstance().getBlockTracker().getChangeCount(areaName);
    }

    /** @return blocks restored, or {@code 0} if the area does not exist */
    @NotNull
    public CompletableFuture<Integer> resetArea(@NotNull String areaName) {
        Area area = Main.getInstance().getAreaManager().getArea(areaName);
        if(area == null) {
            return CompletableFuture.completedFuture(0);
        }

        return Main.getInstance().getBlockTracker().resetArea(area);
    }

    public void resetAllAreas() {
        Main.getInstance().getAreaManager().getAllAreas()
                .forEach(area -> Main.getInstance().getBlockTracker().resetArea(area));
    }

    /** A reset with per-call overrides for threading, block limits and change retention. */
    @NotNull
    public ResetBuilder resetBuilder(@NotNull String areaName) {
        return new ResetBuilder(areaName);
    }

    /** The shared pool resets run on; sized by {@code performance.max-threads}. */
    @NotNull
    public Executor getResetExecutor() {
        return Main.getInstance().getBlockTracker().getExecutor();
    }
}
