package dev.zanex.arearesetter.scheduler;

import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.area.Area;
import dev.zanex.arearesetter.area.AreaManager;
import dev.zanex.arearesetter.config.Messages;
import dev.zanex.arearesetter.tracking.BlockTracker;
import dev.zanex.arearesetter.util.Chat;
import dev.zanex.arearesetter.util.SchedulerBridge;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;

import java.util.concurrent.ConcurrentHashMap;

public final class ResetScheduler {
    private final AreaManager  areaManager;
    private final BlockTracker blockTracker;

    private Object globalTask;
    private final ConcurrentHashMap<String, Object> areaTasks = new ConcurrentHashMap<>();

    public ResetScheduler(AreaManager areaManager, BlockTracker blockTracker) {
        this.areaManager  = areaManager;
        this.blockTracker = blockTracker;
    }

    public void start(int hours, int minutes, int seconds) {
        stop();

        long totalSeconds = hours * 3600L + minutes * 60L + seconds;
        if(totalSeconds > 0) {
            globalTask = SchedulerBridge.runAsyncRepeating(Main.getInstance(), this::resetGlobal, totalSeconds);
            Main.getInstance().getLogger().info("Global reset scheduler started: " + hours + "h " + minutes + "m " + seconds + "s");
        }

        areaManager.getAllAreas().forEach(this::scheduleArea);
    }

    public void stop() {
        SchedulerBridge.cancel(globalTask);
        globalTask = null;
        areaTasks.forEach((name, task) -> SchedulerBridge.cancel(task));
        areaTasks.clear();
    }

    public void scheduleArea(Area area) {
        unscheduleArea(area.getName());
        if(!area.isAutoResetEnabled()) {
            return;
        }

        Integer seconds = area.getScheduleSeconds();
        if(seconds == null || seconds <= 0) {
            return;
        }

        Object task = SchedulerBridge.runAsyncRepeating(Main.getInstance(),
                () -> blockTracker.resetArea(area), seconds);
        areaTasks.put(area.getName().toLowerCase(), task);
        Main.getInstance().getLogger().info(
                "Per-area scheduler started for '" + area.getName() + "': " + seconds + "s");
    }

    public void unscheduleArea(String name) {
        Object task = areaTasks.remove(name.toLowerCase());
        if(!SchedulerBridge.isCancelled(task)) {
            SchedulerBridge.cancel(task);
        }
    }

    public boolean isGlobalRunning() {
        return !SchedulerBridge.isCancelled(globalTask);
    }

    public int perAreaTaskCount() {
        return areaTasks.size();
    }

    private void resetGlobal() {
        int count = 0;
        for(Area area : areaManager.getAllAreas()) {
            if(!area.isAutoResetEnabled()) {
                continue;
            }

            if(area.getScheduleSeconds() != null) {
                continue;
            }

            blockTracker.resetArea(area);
            count++;
        }

        if(count > 0) {
            Chat.broadcast(Messages.get("reset.scheduled-done",
                    Placeholder.unparsed("count", String.valueOf(count))));
        }
    }
}
