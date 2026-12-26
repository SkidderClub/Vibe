package dev.vibe.localgrim.engine;

import ac.grim.grimac.api.plugin.GrimPlugin;
import ac.grim.grimac.platform.api.entity.GrimEntity;
import ac.grim.grimac.platform.api.scheduler.AsyncScheduler;
import ac.grim.grimac.platform.api.scheduler.EntityScheduler;
import ac.grim.grimac.platform.api.scheduler.GlobalRegionScheduler;
import ac.grim.grimac.platform.api.scheduler.PlatformScheduler;
import ac.grim.grimac.platform.api.scheduler.RegionScheduler;
import ac.grim.grimac.platform.api.scheduler.TaskHandle;
import ac.grim.grimac.platform.api.world.PlatformWorld;
import ac.grim.grimac.utils.math.Location;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.LoggerFactory;

/** One thread stands in for all of a server's schedulers and keeps its 20 ticks per second. */
final class ClientScheduler implements PlatformScheduler {
    private static final long TICK = 50;
    private final ScheduledExecutorService executor = executor();
    private final Async async = new Async();
    private final Global global = new Global();
    private final Entity entity = new Entity();
    private final Region region = new Region();

    private static ScheduledExecutorService executor() {
        var pool = new ScheduledThreadPoolExecutor(1, task -> Thread.ofPlatform().daemon().name("LocalGrim").unstarted(task));
        pool.setRemoveOnCancelPolicy(true);
        pool.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        return pool;
    }

    private record Task(Future<?> future) implements TaskHandle {
        @Override public boolean isSync() { return false; }
        @Override public boolean isCancelled() { return future.isCancelled(); }
        @Override public void cancel() { future.cancel(false); }
    }

    private static Runnable guarded(Runnable task) {
        return () -> {
            try { task.run(); }
            catch (Exception | LinkageError | AssertionError error) { LoggerFactory.getLogger("LocalGrim").warn("A Grim task failed", error); }
        };
    }

    private TaskHandle later(Runnable task, long delay, TimeUnit unit) { return new Task(executor.schedule(guarded(task), delay, unit)); }
    private TaskHandle repeat(Runnable task, long delay, long period, TimeUnit unit) {
        return new Task(executor.scheduleAtFixedRate(guarded(task), delay, period, unit));
    }
    private TaskHandle ticks(Runnable task, long delay) { return later(task, delay * TICK, TimeUnit.MILLISECONDS); }
    private TaskHandle repeatTicks(Runnable task, long delay, long period) { return repeat(task, delay * TICK, period * TICK, TimeUnit.MILLISECONDS); }

    void stop() { executor.shutdownNow(); }

    @Override public AsyncScheduler getAsyncScheduler() { return async; }
    @Override public GlobalRegionScheduler getGlobalRegionScheduler() { return global; }
    @Override public EntityScheduler getEntityScheduler() { return entity; }
    @Override public RegionScheduler getRegionScheduler() { return region; }

    private final class Async implements AsyncScheduler {
        @Override public TaskHandle runNow(GrimPlugin plugin, Runnable task) { return ticks(task, 0); }
        @Override public TaskHandle runDelayed(GrimPlugin plugin, Runnable task, long delay, TimeUnit unit) { return later(task, delay, unit); }
        @Override public TaskHandle runAtFixedRate(GrimPlugin plugin, Runnable task, long delay, long period, TimeUnit unit) { return repeat(task, delay, period, unit); }
        @Override public TaskHandle runAtFixedRate(GrimPlugin plugin, Runnable task, long delay, long period) { return repeatTicks(task, delay, period); }
        @Override public void cancel(GrimPlugin plugin) { }
    }

    private final class Global implements GlobalRegionScheduler {
        @Override public void execute(GrimPlugin plugin, Runnable task) { ticks(task, 0); }
        @Override public TaskHandle run(GrimPlugin plugin, Runnable task) { return ticks(task, 0); }
        @Override public TaskHandle runDelayed(GrimPlugin plugin, Runnable task, long delay) { return ticks(task, delay); }
        @Override public TaskHandle runAtFixedRate(GrimPlugin plugin, Runnable task, long delay, long period) { return repeatTicks(task, delay, period); }
        @Override public void cancel(GrimPlugin plugin) { }
    }

    private final class Entity implements EntityScheduler {
        @Override public void execute(GrimEntity entity, GrimPlugin plugin, Runnable task, Runnable retired, long delay) { ticks(task, delay); }
        @Override public TaskHandle run(GrimEntity entity, GrimPlugin plugin, Runnable task, Runnable retired) { return ticks(task, 0); }
        @Override public TaskHandle runDelayed(GrimEntity entity, GrimPlugin plugin, Runnable task, Runnable retired, long delay) { return ticks(task, delay); }
        @Override public TaskHandle runAtFixedRate(GrimEntity entity, GrimPlugin plugin, Runnable task, Runnable retired, long delay, long period) { return repeatTicks(task, delay, period); }
    }

    private final class Region implements RegionScheduler {
        @Override public void execute(GrimPlugin plugin, PlatformWorld world, int x, int z, Runnable task) { ticks(task, 0); }
        @Override public void execute(GrimPlugin plugin, Location location, Runnable task) { ticks(task, 0); }
        @Override public TaskHandle run(GrimPlugin plugin, PlatformWorld world, int x, int z, Runnable task) { return ticks(task, 0); }
        @Override public TaskHandle run(GrimPlugin plugin, Location location, Runnable task) { return ticks(task, 0); }
        @Override public TaskHandle runDelayed(GrimPlugin plugin, PlatformWorld world, int x, int z, Runnable task, long delay) { return ticks(task, delay); }
        @Override public TaskHandle runDelayed(GrimPlugin plugin, Location location, Runnable task, long delay) { return ticks(task, delay); }
        @Override public TaskHandle runAtFixedRate(GrimPlugin plugin, PlatformWorld world, int x, int z, Runnable task, long delay, long period) { return repeatTicks(task, delay, period); }
        @Override public TaskHandle runAtFixedRate(GrimPlugin plugin, Location location, Runnable task, long delay, long period) { return repeatTicks(task, delay, period); }
    }
}
