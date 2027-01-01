package dev.vanillaxtra.hotwired.features.manage;

import io.papermc.paper.plugin.configuration.PluginMeta;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.StandardCopyOption;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.jar.JarFile;

/** The only reflection in the plugin. Paper has no API for forgetting a plugin. */
final class PaperInternals {
    private PaperInternals() {}

    /** Throws if this server's internals don't look like we expect. Call before disabling anything. */
    static void check() throws ReflectiveOperationException {
        Object manager = instanceManager();
        field(manager, "plugins");
        field(manager, "lookupNames");
        field(manager, "dependencyTree");
    }

    /**
     * Lets a closed plugin loader find its classes again. It reads a copy, so the real jar can still be
     * replaced. Run the result to close it.
     */
    static Runnable reopen(ClassLoader loader, File file) {
        for (Class<?> type = loader.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField("jar");
                field.setAccessible(true);
                Path copy = Files.createTempFile("hotwired", ".jar");
                copy.toFile().deleteOnExit();
                Files.copy(file.toPath(), copy, StandardCopyOption.REPLACE_EXISTING);
                JarFile jar = new JarFile(copy.toFile());
                field.set(loader, jar);
                return () -> {
                    try {
                        jar.close();
                        Files.deleteIfExists(copy);
                    } catch (IOException e) {
                        // Deleted when the server stops.
                    }
                };
            } catch (NoSuchFieldException e) {
                // Paper's own loader keeps it in a parent class.
            } catch (ReflectiveOperationException | IOException | RuntimeException e) {
                break;
            }
        }
        return () -> {};
    }

    /**
     * The server kills itself after a minute without a tick, and a plugin may download libraries while it
     * loads. Gives it five minutes, as a normal start has no limit at all. Interrupt the thread to end it.
     */
    static Thread holdWatchdog() {
        return Thread.ofVirtual().name("Hotwired watchdog hold").start(() -> {
            try {
                Method tick = Class.forName("org.spigotmc.WatchdogThread").getMethod("tick");
                for (int i = 0; i < 60; i++) {
                    Thread.sleep(5000);
                    tick.invoke(null);
                }
            } catch (InterruptedException | ReflectiveOperationException e) {
                // Done, or this server has no watchdog.
            }
        });
    }

    static void forget(Plugin plugin) throws ReflectiveOperationException {
        Object manager = instanceManager();
        ((List<?>) field(manager, "plugins")).remove(plugin);
        ((Map<?, ?>) field(manager, "lookupNames")).values().removeIf(p -> p == plugin);
        Object tree = field(manager, "dependencyTree");
        for (Method method : tree.getClass().getMethods()) {
            if (method.getName().equals("remove") && method.getParameterCount() == 1
                    && method.getParameterTypes()[0].getSimpleName().equals("PluginMeta")) {
                method.invoke(tree, plugin.getPluginMeta());
                return;
            }
        }
        throw new NoSuchMethodException("dependencyTree.remove(PluginMeta)");
    }

    /**
     * Things Paper keeps pointing at an unloaded plugin. Best effort: if the server's layout changed,
     * the unload still stands and the leak warning reports it.
     */
    static void releaseReferences(Plugin plugin, ClassLoader loader) {
        try {
            removeDefineClassHandles(loader);
        } catch (ReflectiveOperationException | RuntimeException e) {
            plugin.getLogger().fine("Could not clear Paper's class cache: " + e);
        }
        try {
            // A cancelled task stays queued, holding the plugin, until the tick it was due.
            Object scheduler = Bukkit.getGlobalRegionScheduler();
            synchronized (field(scheduler, "stateLock")) {
                for (Object due : ((Map<?, ?>) field(scheduler, "tasksByDeadline")).values()) {
                    ((List<?>) due).removeIf(task -> {
                        try {
                            return field(task, "plugin") == plugin;
                        } catch (ReflectiveOperationException e) {
                            return false;
                        }
                    });
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            plugin.getLogger().fine("Could not clear scheduled tasks: " + e);
        }
        try {
            removeProviderRecords(plugin.getName());
        } catch (ReflectiveOperationException | RuntimeException e) {
            plugin.getLogger().fine("Could not remove Paper's record: " + e);
        }
        try {
            // Paper has no way to take back HelpMap.registerHelpTopicFactory.
            Object help = Bukkit.getHelpMap();
            ((Map<?, ?>) field(help, "topicFactoryMap")).entrySet().removeIf(e ->
                    ((Class<?>) e.getKey()).getClassLoader() == loader || e.getValue().getClass().getClassLoader() == loader);
            ((Map<?, ?>) field(help, "helpTopics")).values().removeIf(topic -> topic.getClass().getClassLoader() == loader);
        } catch (ReflectiveOperationException | RuntimeException e) {
            plugin.getLogger().fine("Could not clear help topics: " + e);
        }
    }

    /**
     * Paper keeps a record of each plugin it loaded. /plugins is built from these, and they can reference
     * the plugin's own objects.
     */
    private static void removeProviderRecords(String name) throws ReflectiveOperationException {
        Class<?> handlerType = Class.forName("io.papermc.paper.plugin.entrypoint.LaunchEntryPointHandler");
        Object handler = handlerType.getField("INSTANCE").get(null);
        var getMeta = Class.forName("io.papermc.paper.plugin.provider.PluginProvider").getMethod("getMeta");
        Field providers = Class.forName("io.papermc.paper.plugin.storage.SimpleProviderStorage").getDeclaredField("providers");
        providers.setAccessible(true);
        for (Object storage : ((Map<?, ?>) handlerType.getMethod("getStorage").invoke(handler)).values()) {
            if (!providers.getDeclaringClass().isInstance(storage)) continue;
            ((List<?>) providers.get(storage)).removeIf(provider -> {
                try {
                    return ((PluginMeta) getMeta.invoke(provider)).getName().equals(name);
                } catch (ReflectiveOperationException e) {
                    return false;
                }
            });
        }
    }

    /**
     * Network hooks left behind keep running old code: handlers on the listening sockets and on player
     * connections, and callbacks for when a connection closes. Netty is reached by name, as it is not
     * part of the API.
     */
    static void removePacketHandlers(ClassLoader old) {
        try {
            Object server = Bukkit.getServer().getClass().getMethod("getServer").invoke(Bukkit.getServer());
            Object listener = server.getClass().getMethod("getConnection").invoke(server);
            List<Object> channels = new ArrayList<>();
            List<Object> connections = new ArrayList<>((List<?>) listener.getClass().getMethod("getConnections").invoke(listener));
            // Players still connecting. They move to the list above on the next tick.
            connections.addAll((Collection<?>) field(listener, "pending"));
            for (Object connection : connections) {
                channels.add(connection.getClass().getField("channel").get(connection));
            }
            Field listening = listener.getClass().getDeclaredField("channels");
            listening.setAccessible(true);
            // Some injectors swap the server's socket list for their own class. Put a plain one back.
            if (Leftovers.from(old, listening.get(listener))) {
                listening.set(listener, Collections.synchronizedList(new ArrayList<>((List<?>) listening.get(listener))));
            }
            Method channelOf = Class.forName("io.netty.channel.ChannelFuture").getMethod("channel");
            for (Object future : List.copyOf((List<?>) listening.get(listener))) channels.add(channelOf.invoke(future));

            Class<?> channelType = Class.forName("io.netty.channel.Channel");
            Class<?> pipelineType = Class.forName("io.netty.channel.ChannelPipeline");
            Method removeHandler = pipelineType.getMethod("remove", Class.forName("io.netty.channel.ChannelHandler"));
            for (Object channel : channels) {
                if (channel == null) continue;
                Object pipeline = channelType.getMethod("pipeline").invoke(channel);
                for (Object handler : ((Map<?, ?>) pipelineType.getMethod("toMap").invoke(pipeline)).values()) {
                    if (Leftovers.from(old, handler)) removeHandler.invoke(pipeline, handler);
                }
                removeCloseCallbacks(old, channelType.getMethod("closeFuture").invoke(channel));
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void removeCloseCallbacks(ClassLoader old, Object future) throws ReflectiveOperationException {
        Class<?> promise = Class.forName("io.netty.util.concurrent.DefaultPromise");
        Class<?> callbackType = Class.forName("io.netty.util.concurrent.GenericFutureListener");
        // Netty keeps a single callback in one field and several in another.
        Field one = promise.getDeclaredField("listener");
        Field many = promise.getDeclaredField("listeners");
        one.setAccessible(true);
        many.setAccessible(true);
        List<Object> callbacks = new ArrayList<>();
        synchronized (future) {
            callbacks.add(one.get(future));
            Object group = many.get(future);
            if (group != null) {
                Field array = group.getClass().getDeclaredField("listeners");
                array.setAccessible(true);
                callbacks.addAll(Arrays.asList((Object[]) array.get(group)));
            }
        }
        Method remove = Class.forName("io.netty.util.concurrent.Future").getMethod("removeListener", callbackType);
        for (Object callback : callbacks) {
            if (Leftovers.from(old, callback)) remove.invoke(future, callback);
        }
    }

    /**
     * Metadata outlives the plugin that set it, and a reloaded copy reads the old copy's objects. The API
     * can only remove one key at a time without listing them, so the stores are emptied directly.
     */
    static void removeMetadata(Plugin plugin) {
        try {
            for (String getter : new String[]{"getPlayerMetadata", "getEntityMetadata", "getWorldMetadata"}) {
                Object store = Bukkit.getServer().getClass().getMethod(getter).invoke(Bukkit.getServer());
                Field field = Class.forName("org.bukkit.metadata.MetadataStoreBase").getDeclaredField("metadataMap");
                field.setAccessible(true);
                for (Object values : ((Map<?, ?>) field.get(store)).values()) {
                    ((Map<?, ?>) values).keySet().removeIf(owner -> ((Plugin) owner).getName().equals(plugin.getName()));
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A renderer left on a map keeps drawing with old code. Only maps already in memory can have one. */
    static void removeMapRenderers(ClassLoader old) {
        try {
            for (World world : Bukkit.getWorlds()) {
                Object level = world.getClass().getMethod("getHandle").invoke(world);
                Object storage = level.getClass().getMethod("getDataStorage").invoke(level);
                for (Object entry : List.copyOf(((Map<?, ?>) field(storage, "cache")).values())) {
                    Object data = entry instanceof Optional<?> optional ? optional.orElse(null) : entry;
                    if (data == null || !data.getClass().getSimpleName().equals("MapItemSavedData")) continue;
                    MapView view = (MapView) field(data, "mapView");
                    for (MapRenderer renderer : List.copyOf(view.getRenderers())) {
                        if (Leftovers.from(old, renderer)) view.removeRenderer(renderer);
                    }
                    // Plugins expect a map to have at least the normal one.
                    if (view.getRenderers().isEmpty()) {
                        var normal = Class.forName("org.bukkit.craftbukkit.map.CraftMapRenderer").getConstructors()[0];
                        view.addRenderer((MapRenderer) normal.newInstance(data));
                    }
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Paper reads the command tree on its own threads, and plugins remove commands one at a time while it
     * does, which throws. This keeps those threads busy so sends queue up. The returned task drops what
     * queued and lets them go, so send commands again after it. They give up on their own after a minute.
     */
    static Runnable holdCommandSends() {
        CountDownLatch release = new CountDownLatch(1);
        Runnable letGo = release::countDown;
        try {
            if (Class.forName("net.minecraft.commands.Commands").getField("COMMAND_SENDING_POOL").get(null)
                    instanceof ThreadPoolExecutor pool) {
                CountDownLatch held = new CountDownLatch(pool.getCorePoolSize());
                for (int i = 0; i < pool.getCorePoolSize(); i++) {
                    pool.execute(() -> {
                        held.countDown();
                        try {
                            release.await(60, TimeUnit.SECONDS);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    });
                }
                // A send that already left those threads waits on the main one, holding the old commands.
                // Run it now, while the plugins it asks are still alive.
                if (held.await(1, TimeUnit.SECONDS)) finishQueuedMainThreadWork();
                // What queued up meanwhile was built from the old tree; the caller sends again.
                letGo = () -> {
                    pool.getQueue().clear();
                    release.countDown();
                };
            }
        } catch (ReflectiveOperationException ignored) {
            // A server without that pool has no such race.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return letGo;
    }

    /** Paper rewrites each jar for the running server once and keeps the result, so a later load finds it ready. */
    static void rewriteAhead(File jar) {
        try {
            Object initializer = Class.forName("io.papermc.paper.plugin.PluginInitializerManager").getMethod("instance").invoke(null);
            Object remapper = field(initializer, "pluginRemapper");
            if (remapper != null) remapper.getClass().getMethod("rewritePlugin", java.nio.file.Path.class).invoke(remapper, jar.toPath());
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Loading does it then, and reports what is wrong.
        }
    }

    /** Runs what is queued for the main thread up to this moment, as the server does during a data reload. */
    private static void finishQueuedMainThreadWork() throws ReflectiveOperationException {
        Object server = Bukkit.getServer().getClass().getMethod("getServer").invoke(Bukkit.getServer());
        Class<?> loop = Class.forName("net.minecraft.util.thread.BlockableEventLoop");
        boolean[] reached = {false};
        Object marker = loop.getMethod("wrapRunnable", Runnable.class).invoke(server, (Runnable) () -> reached[0] = true);
        loop.getMethod("schedule", Runnable.class).invoke(server, marker);
        long giveUp = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
        loop.getMethod("managedBlock", BooleanSupplier.class)
                .invoke(server, (BooleanSupplier) () -> reached[0] || System.nanoTime() > giveUp);
    }

    /**
     * Paper's rewriter caches a handle for each class that defines classes of its own, such as a plugin's
     * private loader for a database driver.
     */
    private static void removeDefineClassHandles(ClassLoader old) throws ReflectiveOperationException {
        Class<?> holder = Class.forName("io.papermc.paper.pluginremap.reflect.PaperReflectionHolder");
        Field instance = holder.getDeclaredField("INSTANCE");
        instance.setAccessible(true);
        Object proxy = field(instance.get(null), "defineClassProxy");
        ((Map<?, ?>) field(proxy, "handles")).keySet().removeIf(key -> {
            try {
                return field(key, "owner") instanceof Class<?> owner && Leftovers.ownedBy(old, owner.getClassLoader());
            } catch (ReflectiveOperationException e) {
                return false;
            }
        });
    }

    /** Classes the plugin's loader has defined so far. Must be read before the loader closes. */
    static Collection<Class<?>> loadedClasses(ClassLoader loader) {
        try {
            List<Class<?>> out = new ArrayList<>();
            if (loader.getClass().getSimpleName().equals("PluginClassLoader")) {
                for (Object value : ((Map<?, ?>) field(loader, "classes")).values()) out.add((Class<?>) value);
            } else {
                // Paper's loader keeps no map of its own; Java's list of what it defined will do.
                for (Object value : (List<?>) Leftovers.read(ClassLoader.class, "classes", loader)) out.add((Class<?>) value);
            }
            return out;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return List.of();
        }
    }

    private static Object instanceManager() throws ReflectiveOperationException {
        Class<?> impl = Class.forName("io.papermc.paper.plugin.manager.PaperPluginManagerImpl");
        return field(impl.getMethod("getInstance").invoke(null), "instanceManager");
    }

    private static Object field(Object target, String name) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }
}
