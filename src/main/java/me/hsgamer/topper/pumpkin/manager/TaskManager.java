package me.hsgamer.topper.pumpkin.manager;

import java.util.HashMap;
import java.util.Map;

import wit.imports.pumpkin.plugin.Scheduler;

public class TaskManager {
    private final Map<Integer, Runnable> taskRunnables = new HashMap<>();
    private final Map<Integer, Integer> taskIds = new HashMap<>();
    private int nextHandlerId = 1;

    public Runnable schedule(Runnable runnable, long delayTicks) {
        long delay = Math.max(1, delayTicks);
        int handlerId = nextHandlerId++;
        taskRunnables.put(handlerId, runnable);
        int taskId = Scheduler.scheduleRepeatingTask(handlerId, delay, delay);
        taskIds.put(handlerId, taskId);
        return () -> {
            taskRunnables.remove(handlerId);
            Integer id = taskIds.remove(handlerId);
            if (id != null) {
                Scheduler.cancelTask(id);
            }
        };
    }

    public void handleTask(int handlerId) {
        Runnable runnable = taskRunnables.get(handlerId);
        if (runnable != null) {
            runnable.run();
        }
    }

    public void shutdown() {
        for (Integer taskId : taskIds.values()) {
            Scheduler.cancelTask(taskId);
        }
        taskIds.clear();
        taskRunnables.clear();
    }
}
