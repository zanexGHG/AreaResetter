package dev.zanex.arearesetter.util;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Uses Folia's schedulers where they exist and {@code BukkitScheduler} otherwise.
 * They are absent from the API this compiles against, hence the reflection.
 * Tasks are returned as {@code Object} because the two families share no type.
 */
public final class SchedulerBridge {
    private static final Object REGION_SCHEDULER = schedulerFrom(Bukkit.class, "getRegionScheduler");
    private static final Object ASYNC_SCHEDULER = schedulerFrom(Bukkit.class, "getAsyncScheduler");

    private static final Method REGION_EXECUTE =
            method(REGION_SCHEDULER, "execute", Plugin.class, Location.class, Runnable.class);
    private static final Method ASYNC_AT_FIXED_RATE =
            method(ASYNC_SCHEDULER, "runAtFixedRate", Plugin.class, Consumer.class,
                    long.class, long.class, TimeUnit.class);

    private static final Method ENTITY_SCHEDULER = method(Player.class, "getScheduler");
    private static final Method ENTITY_AT_FIXED_RATE = ENTITY_SCHEDULER == null ? null
            : method(ENTITY_SCHEDULER.getReturnType(), "runAtFixedRate", Plugin.class, Consumer.class,
                    Runnable.class, long.class, long.class);

    private static final long TICKS_PER_SECOND = 20L;

    private SchedulerBridge() {
    }

    public static void runOnLocation(Plugin plugin, Location loc, Runnable task) {
        if(REGION_EXECUTE == null) {
            Bukkit.getScheduler().runTask(plugin, task);
            return;
        }

        invoke(REGION_EXECUTE, REGION_SCHEDULER, plugin, loc, task);
    }

    public static Object runAsyncRepeating(Plugin plugin, Runnable task, long seconds) {
        if(ASYNC_AT_FIXED_RATE == null) {
            long ticks = seconds * TICKS_PER_SECOND;
            return Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, task, ticks, ticks);
        }

        return invoke(ASYNC_AT_FIXED_RATE, ASYNC_SCHEDULER,
                plugin, ignored(task), seconds, seconds, TimeUnit.SECONDS);
    }

    public static Object runEntityRepeating(Plugin plugin, Player player, Runnable task,
                                            long delayTicks, long periodTicks) {
        if(ENTITY_AT_FIXED_RATE == null) {
            return Bukkit.getScheduler().runTaskTimer(plugin, task, delayTicks, periodTicks);
        }

        Object scheduler = invoke(ENTITY_SCHEDULER, player);
        return invoke(ENTITY_AT_FIXED_RATE, scheduler,
                plugin, ignored(task), null, delayTicks, periodTicks);
    }

    public static void cancel(Object task) {
        if(task == null) {
            return;
        }

        if(task instanceof BukkitTask) {
            ((BukkitTask) task).cancel();
            return;
        }

        try {
            task.getClass().getMethod("cancel").invoke(task);
        } catch(ReflectiveOperationException ignored) {
        }
    }

    public static boolean isCancelled(Object task) {
        if(task == null) {
            return true;
        }

        if(task instanceof BukkitTask) {
            return ((BukkitTask) task).isCancelled();
        }

        try {
            return (Boolean) task.getClass().getMethod("isCancelled").invoke(task);
        } catch(ReflectiveOperationException e) {
            return false;
        }
    }

    /** Folia hands the scheduled task to the callback; nothing here needs it. */
    private static Consumer<Object> ignored(Runnable task) {
        return scheduledTask -> task.run();
    }

    private static Object schedulerFrom(Class<?> owner, String getter) {
        Method method = method(owner, getter);
        return method == null ? null : invoke(method, null);
    }

    private static Method method(Object owner, String name, Class<?>... parameterTypes) {
        return owner == null ? null : method(owner.getClass(), name, parameterTypes);
    }

    private static Method method(Class<?> owner, String name, Class<?>... parameterTypes) {
        try {
            Method method = owner.getMethod(name, parameterTypes);
            method.setAccessible(true);
            return method;
        } catch(NoSuchMethodException | SecurityException e) {
            return null;
        }
    }

    private static Object invoke(Method method, Object target, Object... args) {
        try {
            return method.invoke(target, args);
        } catch(ReflectiveOperationException e) {
            throw new IllegalStateException("Folia scheduler call failed: " + method.getName(), e);
        }
    }
}
