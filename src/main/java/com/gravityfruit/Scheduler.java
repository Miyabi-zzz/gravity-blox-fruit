package com.gravityfruit;

import java.util.ArrayList;
import java.util.List;

/** Bộ hẹn giờ theo tick cho các chiêu nhiều pha. */
public class Scheduler {
    public interface Step { boolean run(int age); }   // trả về false để kết thúc
    private static class Task { final Step step; int age; Task(Step s) { step = s; } }
    private static final List<Task> TASKS = new ArrayList<>();
    public static long time;

    public static void add(Step step) { TASKS.add(new Task(step)); }
    public static void later(int delay, Runnable r) {
        add(age -> { if (age < delay) return true; r.run(); return false; });
    }
    static void tick() {
        time++;
        for (Task t : new ArrayList<>(TASKS)) if (!t.step.run(t.age++)) TASKS.remove(t);
    }
    static void clear() { TASKS.clear(); }
}
