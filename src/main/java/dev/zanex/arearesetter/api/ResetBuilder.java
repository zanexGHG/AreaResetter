package dev.zanex.arearesetter.api;

import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.area.Area;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Configures a single reset. Obtained from {@link AreaResetterAPI#resetBuilder(String)}.
 *
 * <pre>{@code
 * AreaResetterAPI.get()
 *     .resetBuilder("spawn")
 *     .maxChanges(500)
 *     .onComplete(blocks -> getLogger().info("Reset " + blocks + " blocks"))
 *     .execute();
 * }</pre>
 */
public final class ResetBuilder {
    private final String areaName;

    private Executor executor;
    private boolean keepChanges;
    private int maxChanges = -1;
    private int threads = -1;
    private boolean cacheBlockData = true;

    @Nullable
    private Consumer<Integer> onComplete;

    ResetBuilder(@NotNull String areaName) {
        this.areaName = areaName;
        this.executor = Main.getInstance().getBlockTracker().getExecutor();
    }

    @NotNull
    public ResetBuilder executor(@NotNull Executor executor) {
        this.executor = executor;
        return this;
    }

    /** Uses a dedicated pool, shut down once the reset finishes. Overrides {@link #executor(Executor)}. */
    @NotNull
    public ResetBuilder threads(int n) {
        this.threads = Math.max(1, n);
        return this;
    }

    /** @param max most blocks to restore; {@code -1} for no limit */
    @NotNull
    public ResetBuilder maxChanges(int max) {
        this.maxChanges = max;
        return this;
    }

    /** Reuses parsed {@code BlockData} rather than re-parsing each state string. On by default. */
    @NotNull
    public ResetBuilder cacheBlockData(boolean cache) {
        this.cacheBlockData = cache;
        return this;
    }

    /** Keeps tracked changes so the area can be reset again without re-tracking. Off by default. */
    @NotNull
    public ResetBuilder keepChanges(boolean keep) {
        this.keepChanges = keep;
        return this;
    }

    @NotNull
    public ResetBuilder onComplete(@NotNull Consumer<Integer> callback) {
        this.onComplete = callback;
        return this;
    }

    /** @return blocks restored, or {@code 0} if the area does not exist */
    @NotNull
    public CompletableFuture<Integer> execute() {
        Area area = Main.getInstance().getAreaManager().getArea(areaName);
        if(area == null) {
            if(onComplete != null) {
                onComplete.accept(0);
            }

            return CompletableFuture.completedFuture(0);
        }

        ExecutorService dedicated = threads > 0 ? Executors.newFixedThreadPool(threads) : null;
        Executor exec = dedicated != null ? dedicated : executor;

        CompletableFuture<Integer> future = Main.getInstance().getBlockTracker()
                .resetArea(area, exec, keepChanges, maxChanges, cacheBlockData);

        if(dedicated != null) {
            future.whenComplete((blocks, error) -> dedicated.shutdown());
        }

        if(onComplete != null) {
            future.thenAccept(onComplete);
        }

        return future;
    }
}
