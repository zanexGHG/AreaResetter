package dev.zanex.arearesetter.util;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.concurrent.TimeUnit;

/**
 * Compatibility shim for Folia / Paper / Spigot scheduling differences.
 * Falls back to {@code BukkitScheduler} on servers without Paper's async/region schedulers.
 */
public final class SchedulerBridge {
    private static final boolean HAS_REGION;
    private static final boolean HAS_ASYNC;
    private static final boolean HAS_ENTITY;

    static {
        boolean region = false, async = false, entity = false;
        try {
            Bukkit.class.getMethod("getRegionScheduler");
            region = true;
        } catch(NoSuchMethodException ignored) {}
        try {
            Bukkit.class.getMethod("getAsyncScheduler");
            async = true;
        } catch(NoSuchMethodException ignored) {}
        try {
            Player.class.getMethod("getScheduler");
            entity = true;
        } catch(NoSuchMethodException ignored) {}
        HAS_REGION = region;
        HAS_ASYNC = async;
        HAS_ENTITY = entity;
    }

    private SchedulerBridge() {
    }

    /** Runs {@code task} on the correct thread for the given location (Folia-safe). */
    public static void runOnLocation(Plugin plugin, Location loc, Runnable task) {
        if(HAS_REGION) {
            Bukkit.getRegionScheduler().execute(plugin, loc, task);
        } else {
            Bukkit.getScheduler().runTask(plugin, task);
        }
    }

    /**
     * Starts a repeating async task. Returns an opaque handle for {@link #cancel(Object)}.
     *
     * @param seconds period in seconds
     */
    public static Object runAsyncRepeating(Plugin plugin, Runnable task, long seconds) {
        if(HAS_ASYNC) {
            return Bukkit.getAsyncScheduler().runAtFixedRate(
                    plugin, t -> task.run(), seconds, seconds, TimeUnit.SECONDS);
        }
        long ticks = seconds * 20L;
        return Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, task, ticks, ticks);
    }

    /**
     * Starts a repeating sync task tied to a player entity (Folia entity-scheduler safe).
     *
     * @return opaque task handle
     */
    public static Object runEntityRepeating(Plugin plugin, Player player,
                                             Runnable task, long delayTicks, long periodTicks) {
        if(HAS_ENTITY) {
            return player.getScheduler().runAtFixedRate(
                    plugin, t -> task.run(), null, delayTicks, periodTicks);
        }
        return Bukkit.getScheduler().runTaskTimer(plugin, task, delayTicks, periodTicks);
    }

    public static void cancel(Object task) {
        if(task == null) {
            return;
        }
        if(task instanceof BukkitTask bt) {
            bt.cancel();
            return;
        }
        try {
            task.getClass().getMethod("cancel").invoke(task);
        } catch(Exception ignored) {}
    }

    public static boolean isCancelled(Object task) {
        if(task == null) {
            return true;
        }
        if(task instanceof BukkitTask bt) {
            return bt.isCancelled();
        }
        try {
            return (Boolean) task.getClass().getMethod("isCancelled").invoke(task);
        } catch(Exception ignored) {
            return false;
        }
    }
}
