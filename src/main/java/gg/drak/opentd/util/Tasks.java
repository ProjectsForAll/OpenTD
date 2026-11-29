package gg.drak.opentd.util;

import host.plas.bou.libs.usched.scheduling.tasks.MyScheduledTask;
import host.plas.bou.scheduling.TaskManager;
import lombok.experimental.UtilityClass;
import org.bukkit.Bukkit;

/** Main-thread scheduling through BOU's {@link TaskManager}. */
@UtilityClass
public class Tasks {
    public static MyScheduledTask sync(Runnable runnable) {
        return TaskManager.runTask(runnable);
    }

    /** Runs now when already on the main thread, otherwise on the next tick. */
    public static void ensureSync(Runnable runnable) {
        if (Bukkit.isPrimaryThread()) {
            runnable.run();
        } else {
            TaskManager.runTask(runnable);
        }
    }

    public static MyScheduledTask later(Runnable runnable, long delayTicks) {
        return TaskManager.runTaskLater(runnable, Math.max(1L, delayTicks));
    }

    public static MyScheduledTask timer(Runnable runnable, long delayTicks, long periodTicks) {
        return TaskManager.runTaskTimer(runnable, Math.max(1L, delayTicks), Math.max(1L, periodTicks));
    }

    public static void cancel(MyScheduledTask task) {
        if (task != null && !task.isCancelled()) {
            task.cancel();
        }
    }
}
