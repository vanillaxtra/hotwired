package dev.vanillaxtra.hotwired.features.manage;

import jdk.jfr.FlightRecorder;
import jdk.jfr.FlightRecorderListener;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

import javax.imageio.spi.IIORegistry;
import javax.management.JMException;
import javax.management.MBeanServer;
import javax.management.NotificationEmitter;
import javax.management.NotificationListener;
import javax.management.ObjectName;
import java.io.Closeable;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.DatagramSocket;
import java.net.ServerSocket;
import java.nio.channels.Selector;
import java.nio.file.WatchService;
import java.security.Provider;
import java.security.Security;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimerTask;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * Stops threads an unloaded plugin forgot about. Many never shut down their pools (often the one inside
 * bStats), which keeps the whole old plugin in memory.
 *
 * Java has no public route from a Thread to what it runs, so this reads two private fields with Unsafe.
 */
@SuppressWarnings({"removal", "deprecation"})
final class Leftovers {
    private Leftovers() {}

    /** Returns the names of the threads that were told to stop. */
    static Set<String> stop(ClassLoader old) {
        Set<String> stopped = new LinkedHashSet<>();
        removeShutdownHooks(old);
        cancelBorrowedTasks(old);
        deregisterFromJvm(old);
        retireIdlePools(old);
        removeRecorderListeners(old);
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            try {
                clearThreadLocals(old, thread);
                clearNettyCache(old, fastThreadLocalMap(thread));
                // Shared pool threads inherit the loader of whoever first used them and never give it up.
                if (ownedBy(old, thread.getContextClassLoader())) thread.setContextClassLoader(ClassLoader.getSystemClassLoader());
                if (thread instanceof ForkJoinWorkerThread worker) {
                    ForkJoinPool shared = worker.getPool();
                    if (shared != ForkJoinPool.commonPool()
                            && (from(old, shared) || from(old, shared.getFactory()) || from(old, shared.getUncaughtExceptionHandler()))) {
                        shared.shutdown();
                        write(ForkJoinPool.class, "factory", shared, ForkJoinPool.defaultForkJoinWorkerThreadFactory);
                        stopped.add(thread.getName());
                        continue;
                    }
                }
                if (stopTimer(old, thread)) {
                    stopped.add(thread.getName());
                    continue;
                }
                Object holder = read(Thread.class, "holder", thread);
                Object task = holder == null ? null : read(holder.getClass(), "task", holder);
                ExecutorService pool = poolOf(task);
                if (pool instanceof ThreadPoolExecutor executor && (from(old, executor.getThreadFactory())
                        || from(old, executor) || executor.getQueue().stream().anyMatch(job -> jobFrom(old, job)))) {
                    retire(old, executor);
                    stopped.add(thread.getName());
                } else if (pool instanceof ThreadPoolExecutor shared && cancelJobsHolding(old, shared)) {
                    stopped.add(thread.getName() + " (one job)");
                } else if ((from(old, thread) || from(old, task)) && isIdle(thread)) {
                    // Only wake sleepers, so a thread in the middle of writing a file is left alone.
                    if (from(old, task)) closeWaitedOn(thread, task);
                    thread.interrupt();
                    stopped.add(thread.getName());
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                // One odd thread must not stop the rest: the leak warning still tells the admin.
            }
        }
        return stopped;
    }

    /**
     * Some loops swallow the interrupt and go back to waiting. Closing what they wait on ends them, by
     * making the next call throw, which is not worth printing.
     */
    private static void closeWaitedOn(Thread thread, Object task) throws ReflectiveOperationException {
        for (Field field : task.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())) continue;
            field.setAccessible(true);
            Object held = field.get(task);
            if (held instanceof WatchService || held instanceof Selector
                    || held instanceof ServerSocket || held instanceof DatagramSocket) {
                thread.setUncaughtExceptionHandler((ended, error) -> {});
                try {
                    ((Closeable) held).close();
                } catch (IOException ignored) {
                    // It stays open, and the leak warning says so.
                }
            }
        }
    }

    /** A java.util.Timer thread is the JDK's own class; only the tasks queued on it are the plugin's. */
    private static boolean stopTimer(ClassLoader old, Thread thread) throws ReflectiveOperationException {
        if (!thread.getClass().getName().equals("java.util.TimerThread")) return false;
        Object queue = read(thread.getClass(), "queue", thread);
        synchronized (queue) {
            TimerTask[] tasks = (TimerTask[]) read(queue.getClass(), "queue", queue);
            int owned = 0;
            int all = 0;
            for (TimerTask task : tasks) {
                if (task == null) continue;
                all++;
                if (from(old, task)) {
                    task.cancel();
                    owned++;
                }
            }
            // A timer shared with someone else keeps running.
            if (owned == 0 || owned < all) return false;
            Arrays.fill(tasks, null);
            sun.misc.Unsafe unsafe = unsafe();
            unsafe.putInt(queue, unsafe.objectFieldOffset(queue.getClass().getDeclaredField("size")), 0);
            unsafe.putBoolean(thread, unsafe.objectFieldOffset(thread.getClass().getDeclaredField("newTasksMayBeScheduled")), false);
            queue.notifyAll();
            return true;
        }
    }

    private static void retire(ClassLoader old, ThreadPoolExecutor executor) {
        // Not shutdownNow: work queued during onDisable, such as a save, still runs.
        // Delayed jobs of a dead plugin would otherwise sit in the queue until due.
        if (executor instanceof ScheduledThreadPoolExecutor scheduled) {
            scheduled.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        }
        executor.shutdown();
        // The JDK can keep a stopped pool for good, so it must not point back at the plugin.
        executor.setThreadFactory(Executors.defaultThreadFactory());
        if (from(old, executor.getRejectedExecutionHandler())) {
            executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        }
    }

    /**
     * A pool with no live threads can't be found through a thread, but the JDK's cleaner still holds the
     * ones made by {@code Executors.newSingleThreadExecutor}. Relies on the cleaner's layout in Java 25;
     * on another layout this does nothing.
     */
    private static void retireIdlePools(ClassLoader old) {
        try {
            sun.misc.Unsafe unsafe = unsafe();
            Field trustedField = MethodHandles.Lookup.class.getDeclaredField("IMPL_LOOKUP");
            MethodHandles.Lookup trusted = (MethodHandles.Lookup)
                    unsafe.getObject(unsafe.staticFieldBase(trustedField), unsafe.staticFieldOffset(trustedField));
            Class<?> factory = Class.forName("jdk.internal.ref.CleanerFactory");
            Field common = factory.getDeclaredField("commonCleaner");
            Object cleaner = unsafe.getObject(unsafe.staticFieldBase(common), unsafe.staticFieldOffset(common));
            Object impl = read(java.lang.ref.Cleaner.class, "impl", cleaner);
            Object list = read(impl.getClass(), "activeList", impl);
            for (Object node = read(list.getClass(), "head", list); node != null; node = read(node.getClass(), "next", node)) {
                for (Object cleanable : (Object[]) read(node.getClass(), "arr", node)) {
                    if (cleanable == null) continue;
                    Class<?> holder = cleanable.getClass();
                    while (holder != null && Arrays.stream(holder.getDeclaredFields()).noneMatch(f -> f.getName().equals("action"))) {
                        holder = holder.getSuperclass();
                    }
                    if (holder == null) continue;
                    Object action = read(holder, "action", cleanable);
                    if (action == null || !action.getClass().getName().startsWith("java.util.concurrent.Executors$")) continue;
                    for (Field field : action.getClass().getDeclaredFields()) {
                        if (trusted.unreflectGetter(field).invoke(action) instanceof ThreadPoolExecutor executor
                                && from(old, executor.getThreadFactory())) {
                            retire(old, executor);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
            // The leak warning still tells the admin.
        }
    }

    /**
     * Libraries cache helpers per thread, and server threads never end, so the entry keeps the plugin.
     * Only the old plugin's code could look these up again.
     */
    private static void clearThreadLocals(ClassLoader old, Thread thread) throws ReflectiveOperationException {
        Object map = read(Thread.class, "threadLocals", thread);
        if (map == null) return;
        for (Object entry : (Object[]) read(map.getClass(), "table", map)) {
            if (entry == null) continue;
            Object value = read(entry.getClass(), "value", entry);
            Object key = ((java.lang.ref.Reference<?>) entry).get();
            clearNettyCache(old, value);
            if (from(old, value) || from(old, key)) {
                ((java.lang.ref.Reference<?>) entry).clear();
                write(entry.getClass(), "value", entry, null);
            }
        }
    }

    /**
     * Another plugin's pool can hold a job that points back at this one, such as bStats shaded into a
     * dependency. Only that job goes; the pool is not this plugin's to stop.
     */
    private static boolean cancelJobsHolding(ClassLoader old, ThreadPoolExecutor pool) throws ReflectiveOperationException {
        boolean cancelled = false;
        for (Runnable job : pool.getQueue().toArray(new Runnable[0])) {
            if (!(job instanceof FutureTask<?> future)) continue;
            Object callable = read(FutureTask.class, "callable", job);
            if (callable == null || !callable.getClass().getName().endsWith("$RunnableAdapter")) continue;
            if (refersTo(old, read(callable.getClass(), "task", callable), 4)) {
                future.cancel(false);
                pool.remove(job);
                cancelled = true;
            }
        }
        return cancelled;
    }

    /** Follows the fields of plugin objects, a few steps, looking for one of the old plugin's. */
    private static boolean refersTo(ClassLoader old, Object object, int steps) throws ReflectiveOperationException {
        if (object == null) return false;
        if (from(old, object)) return true;
        if (steps == 0 || object.getClass().getModule().isNamed()) return false; // Not into the JDK.
        try {
            for (Field field : object.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) continue;
                if (field.trySetAccessible() && refersTo(old, field.get(object), steps - 1)) return true;
            }
        } catch (LinkageError e) {
            // A field of an optional plugin's type that isn't installed.
        }
        return false;
    }

    /** A queued job is usually the plugin's Runnable wrapped in JDK classes. */
    private static boolean jobFrom(ClassLoader old, Object job) {
        try {
            if (from(old, job)) return true;
            if (!(job instanceof FutureTask<?>)) return false;
            Object callable = read(FutureTask.class, "callable", job);
            if (callable == null || from(old, callable)) return callable != null;
            return callable.getClass().getName().endsWith("$RunnableAdapter") && from(old, read(callable.getClass(), "task", callable));
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /** An add-on may schedule its code under the plugin it extends, so disabling it cancels nothing. */
    private static void cancelBorrowedTasks(ClassLoader old) {
        for (BukkitTask task : Bukkit.getScheduler().getPendingTasks()) {
            try {
                Class<?> type = task.getClass();
                while (!type.getSimpleName().equals("CraftTask")) type = type.getSuperclass();
                if (from(old, read(type, "rTask", task)) || from(old, read(type, "cTask", task))) task.cancel();
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // Unknown task layout.
            }
        }
    }

    /** Java-wide registries a plugin can add itself to: image codecs, security providers, management beans, database drivers. */
    private static void deregisterFromJvm(ClassLoader old) {
        try {
            IIORegistry images = IIORegistry.getDefaultInstance();
            List<Object> codecs = new ArrayList<>();
            images.getCategories().forEachRemaining(category ->
                    images.getServiceProviders(category, false).forEachRemaining(codec -> {
                        if (from(old, codec)) codecs.add(codec);
                    }));
            codecs.forEach(images::deregisterServiceProvider);
            for (Provider provider : Security.getProviders()) {
                if (from(old, provider)) Security.removeProvider(provider.getName());
            }
            MBeanServer beans = ManagementFactory.getPlatformMBeanServer();
            for (ObjectName bean : beans.queryNames(null, null)) {
                try {
                    if (beans.getClassLoaderFor(bean) == old) beans.unregisterMBean(bean);
                } catch (JMException ignored) {
                    // Already gone.
                }
            }
            if (ManagementFactory.getMemoryMXBean() instanceof NotificationEmitter memory) {
                Class<?> support = Class.forName("sun.management.NotificationEmitterSupport");
                for (Object info : List.copyOf((List<?>) read(support, "listenerList", memory))) {
                    Object listener = read(info.getClass(), "listener", info);
                    if (from(old, listener)) memory.removeNotificationListener((NotificationListener) listener);
                }
            }
            // DriverManager hides other loaders' drivers from callers, so the list is read directly.
            Field field = DriverManager.class.getDeclaredField("registeredDrivers");
            sun.misc.Unsafe unsafe = unsafe();
            List<?> drivers = (List<?>) unsafe.getObject(unsafe.staticFieldBase(field), unsafe.staticFieldOffset(field));
            List<Object> owned = new ArrayList<>();
            for (Object info : drivers) {
                if (from(old, read(info.getClass(), "driver", info))) owned.add(info);
            }
            drivers.removeAll(owned);
        } catch (ReflectiveOperationException | JMException | RuntimeException ignored) {
            // The leak warning still tells the admin.
        }
    }

    /** Libraries such as Netty listen for Java Flight Recorder starting, and never stop. */
    private static void removeRecorderListeners(ClassLoader old) {
        try {
            Field field = Class.forName("jdk.jfr.internal.PlatformRecorder").getDeclaredField("changeListeners");
            if (!(readStatic(field) instanceof List<?> listeners)) return;
            for (Object listener : List.copyOf(listeners)) {
                if (from(old, listener)) FlightRecorder.removeListener((FlightRecorderListener) listener);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // No flight recorder in this Java.
        }
    }

    /** Error trackers install themselves as Java's default handler and keep the previous one to pass on to. */
    static void restoreErrorHandler(ClassLoader old) {
        Thread.UncaughtExceptionHandler current = Thread.getDefaultUncaughtExceptionHandler();
        if (!from(old, current)) return;
        Thread.UncaughtExceptionHandler previous = current;
        try {
            // One round per layer, as each reload can add one.
            for (int layer = 0; layer < 20 && from(old, previous); layer++) {
                Thread.UncaughtExceptionHandler next = null;
                for (Field field : previous.getClass().getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers())) continue;
                    field.setAccessible(true);
                    if (field.get(previous) instanceof Thread.UncaughtExceptionHandler held) next = held;
                }
                previous = next;
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            previous = null;
        }
        Thread.setDefaultUncaughtExceptionHandler(from(old, previous) ? null : previous);
    }

    /** A JVM shutdown hook left behind would run dead code at server stop, and holds it until then. */
    private static void removeShutdownHooks(ClassLoader old) {
        try {
            Class<?> registry = Class.forName("java.lang.ApplicationShutdownHooks");
            Field field = registry.getDeclaredField("hooks");
            sun.misc.Unsafe unsafe = unsafe();
            Map<?, ?> hooks = (Map<?, ?>) unsafe.getObject(unsafe.staticFieldBase(field), unsafe.staticFieldOffset(field));
            if (hooks == null) return; // The JVM is already shutting down.
            List<Thread> owned = new ArrayList<>();
            synchronized (registry) {
                for (Object key : hooks.keySet()) {
                    Thread hook = (Thread) key;
                    Object holder = read(Thread.class, "holder", hook);
                    if (from(old, hook) || from(old, read(holder.getClass(), "task", holder))) owned.add(hook);
                }
            }
            owned.forEach(Runtime.getRuntime()::removeShutdownHook);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // The leak warning still tells the admin.
        }
    }

    /** Netty's own threads keep their locals in a field instead of the usual map. */
    private static Object fastThreadLocalMap(Thread thread) throws ReflectiveOperationException {
        for (Class<?> type = thread.getClass(); type != Thread.class; type = type.getSuperclass()) {
            if (type.getName().equals("io.netty.util.concurrent.FastThreadLocalThread")) {
                return read(type, "threadLocalMap", thread);
            }
        }
        return null;
    }

    /** Netty caches per-class data, which keeps packet handler classes alive. It rebuilds a dropped cache. */
    private static void clearNettyCache(ClassLoader old, Object map) throws ReflectiveOperationException {
        if (map == null || !map.getClass().getName().equals("io.netty.util.internal.InternalThreadLocalMap")) return;
        for (String name : List.of("typeParameterMatcherGetCache", "typeParameterMatcherFindCache", "handlerSharableCache")) {
            if (read(map.getClass(), name, map) instanceof Map<?, ?> cache
                    && cache.keySet().stream().anyMatch(k -> k instanceof Class<?> type && ownedBy(old, type.getClassLoader()))) {
                write(map.getClass(), name, map, null);
            }
        }
    }

    private static ExecutorService poolOf(Object task) throws ReflectiveOperationException {
        if (task == null || !task.getClass().getName().equals("java.util.concurrent.ThreadPoolExecutor$Worker")) return null;
        return (ExecutorService) read(task.getClass(), "this$0", task);
    }

    static boolean from(ClassLoader plugin, Object object) {
        return object != null && ownedBy(plugin, object.getClass().getClassLoader());
    }

    /** Some plugins run their real code from a loader of their own, nested inside the plugin's. */
    static boolean ownedBy(ClassLoader plugin, ClassLoader loader) {
        for (; loader != null; loader = loader.getParent()) {
            if (loader == plugin) return true;
        }
        return false;
    }

    private static boolean isIdle(Thread thread) {
        Thread.State state = thread.getState();
        return state == Thread.State.WAITING || state == Thread.State.TIMED_WAITING;
    }

    static Object readStatic(Field field) throws ReflectiveOperationException {
        sun.misc.Unsafe unsafe = unsafe();
        return unsafe.getObject(unsafe.staticFieldBase(field), unsafe.staticFieldOffset(field));
    }

    static Object read(Class<?> type, String name, Object target) throws ReflectiveOperationException {
        sun.misc.Unsafe unsafe = unsafe();
        return unsafe.getObject(target, unsafe.objectFieldOffset(type.getDeclaredField(name)));
    }

    private static void write(Class<?> type, String name, Object target, Object value) throws ReflectiveOperationException {
        sun.misc.Unsafe unsafe = unsafe();
        unsafe.putObject(target, unsafe.objectFieldOffset(type.getDeclaredField(name)), value);
    }

    private static sun.misc.Unsafe unsafe() throws ReflectiveOperationException {
        Field theUnsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        return (sun.misc.Unsafe) theUnsafe.get(null);
    }
}
