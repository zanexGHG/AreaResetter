package dev.zanex.arearesetter.api;

import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.area.Area;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Fluent builder for configuring and executing an area reset.
 * Obtain an instance via {@link AreaResetterAPI#resetBuilder(String)}.
 *
 * <p>Example:
 * <pre>{@code
 * AreaResetterAPI.get()
 *     .resetBuilder("spawn")
 *     .threads(2)
 *     .maxChanges(500)
 *     .onComplete(n -> Bukkit.broadcast("Reset " + n + " blocks"))
 *     .execute();
 * }</pre>
 */
public final class ResetBuilder {
    private final String areaName;
    private Executor executor;

    private boolean keepChanges = false;
    private int maxChanges = -1;
    private int threads = -1;
    private boolean cacheBlockData = true;

    @Nullable
    private Consumer<Integer> onComplete;

    ResetBuilder(@NotNull String areaName) {
        this.areaName = areaName;
        this.executor = Main.getInstance().getBlockTracker().getExecutor();
    }

    /**
     * Sets a custom executor for the reset task.
     *
     * @param executor the executor to use
     */
    @NotNull
    public ResetBuilder executor(@NotNull Executor executor) {
        this.executor = executor;
        return this;
    }

    /**
     * Creates a dedicated fixed thread pool with the given number of threads.
     * Overrides any executor set via {@link #executor(Executor)}.
     *
     * @param n number of threads (minimum 1)
     */
    @NotNull
    public ResetBuilder threads(int n) {
        this.threads = Math.max(1, n);
        return this;
    }

    /**
     * Limits the number of block changes to restore in this reset.
     *
     * @param max maximum number of changes; {@code -1} means no limit
     */
    @NotNull
    public ResetBuilder maxChanges(int max) {
        this.maxChanges = max;
        return this;
    }

    /**
     * Controls whether block data is cached during the reset to avoid
     * repeated parsing of block state strings.
     *
     * @param cache {@code true} to enable caching (default)
     */
    @NotNull
    public ResetBuilder cacheBlockData(boolean cache) {
        this.cacheBlockData = cache;
        return this;
    }

    /**
     * If {@code true}, the tracked block changes are retained after the reset
     * so the area can be reset again without re-tracking.
     *
     * @param keep {@code true} to keep changes
     */
    @NotNull
    public ResetBuilder keepChanges(boolean keep) {
        this.keepChanges = keep;
        return this;
    }

    /**
     * Registers a callback invoked with the number of blocks restored once
     * the reset future completes.
     *
     * @param callback consumer receiving the block count
     */
    @NotNull
    public ResetBuilder onComplete(@NotNull Consumer<Integer> callback) {
        this.onComplete = callback;
        return this;
    }

    /**
     * Executes the reset and returns a future that resolves to the number
     * of blocks restored. If the area does not exist, the future completes
     * with {@code 0} immediately.
     */
    @NotNull
    public CompletableFuture<Integer> execute() {
        Area area = Main.getInstance().getAreaManager().getArea(areaName);
        if(area == null) {
            if(onComplete != null) {
                onComplete.accept(0);
            }

            return CompletableFuture.completedFuture(0);
        }

        Executor exec = threads > 0 ? Executors.newFixedThreadPool(threads) : executor;
        CompletableFuture<Integer> future = Main.getInstance().getBlockTracker().resetArea(area, exec, keepChanges, maxChanges, cacheBlockData);
        if(onComplete != null) {
            future.thenAccept(onComplete);
        }

        return future;
    }
}
