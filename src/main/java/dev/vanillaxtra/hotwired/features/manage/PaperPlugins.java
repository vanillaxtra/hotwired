package dev.vanillaxtra.hotwired.features.manage;

import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.jar.JarFile;

/**
 * Loads a paper-plugin.yml jar while the server runs. Paper refuses this on purpose, in one check made
 * after it has already accepted the plugin, so this drives Paper's own loader and steps over that check.
 * Anything a bootstrapper can only do at startup, such as adding to registries, still fails.
 */
final class PaperPlugins {
    private PaperPlugins() {}

    static boolean isPaperPlugin(File jar) {
        try (JarFile file = new JarFile(jar)) {
            return file.getEntry("paper-plugin.yml") != null;
        } catch (IOException e) {
            return false;
        }
    }

    /** Runs the bootstrapper, constructs the plugin and calls onLoad. Does not enable it. */
    static Plugin load(File jar) throws Exception {
        Class<?> manager = server("io.papermc.paper.plugin.manager.PaperPluginManagerImpl");
        Object instances = read(manager.getMethod("getInstance").invoke(null), "instanceManager");
        Object source = read(instances.getClass(), null, "FILE_PROVIDER_SOURCE");
        Path path = (Path) call(source, "prepareContext", jar.toPath());

        // Collect the jar's providers: a bootstrapper, if it has one, and the plugin itself.
        Class<?> handlerType = server("io.papermc.paper.plugin.entrypoint.EntrypointHandler");
        Map<Object, Object> providers = new HashMap<>();
        Object handler = Proxy.newProxyInstance(handlerType.getClassLoader(), new Class<?>[]{handlerType}, (proxy, method, args) -> {
            if (method.getName().equals("register")) providers.put(args[0], args[1]);
            return null;
        });
        call(source, "registerProviders", handler, path);

        Class<?> entrypoints = server("io.papermc.paper.plugin.entrypoint.Entrypoint");
        Object pluginProvider = providers.get(entrypoints.getField("PLUGIN").get(null));
        Object bootstrapProvider = providers.get(entrypoints.getField("BOOTSTRAPPER").get(null));
        if (pluginProvider == null) throw new IllegalStateException(jar.getName() + " has no plugin to load");
        // Which other plugins it may see. Its bootstrapper can't load a class that isn't there without this.
        call(pluginProvider, "setContext", read(instances, "dependencyTree"));
        if (bootstrapProvider != null) bootstrap(bootstrapProvider);

        Constructor<?> constructor = server("io.papermc.paper.plugin.manager.SingularRuntimePluginProviderStorage")
                .getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        Object storage = constructor.newInstance(read(instances, "dependencyTree"));
        try {
            call(storage, "register", pluginProvider);
        } catch (InvocationTargetException e) {
            // Thrown after the provider is already stored; any other refusal is real.
            if (!String.valueOf(e.getCause().getMessage()).contains("paper plugins during runtime")) throw e;
            // The rest of what register does for any other plugin.
            Field last = storage.getClass().getDeclaredField("lastProvider");
            last.setAccessible(true);
            last.set(storage, pluginProvider);
            Object records = read(server("io.papermc.paper.plugin.entrypoint.LaunchEntryPointHandler"), null, "INSTANCE");
            call(records, "register", entrypoints.getField("PLUGIN").get(null), pluginProvider);
        }
        call(storage, "enter");
        return (Plugin) ((Optional<?>) call(storage, "getSingleLoaded"))
                .orElseThrow(() -> new IllegalStateException("the server could not load " + jar.getName() + ", see console"));
    }

    private static void bootstrap(Object provider) throws Exception {
        PluginBootstrap bootstrap = (PluginBootstrap) call(provider, "createInstance");
        Class<?> contexts = server("io.papermc.paper.plugin.bootstrap.PluginBootstrapContextImpl");
        Object context = null;
        for (Method method : contexts.getMethods()) {
            if (method.getName().equals("create")) {
                context = method.invoke(null, provider, org.bukkit.Bukkit.getPluginsFolder().toPath());
            }
        }
        bootstrap.bootstrap((BootstrapContext) context);
        call(context, "lockLifecycleEventRegistration");
    }

    private static Class<?> server(String name) throws ClassNotFoundException {
        return Class.forName(name, true, org.bukkit.Bukkit.getServer().getClass().getClassLoader());
    }

    private static Object read(Object target, String name) throws ReflectiveOperationException {
        return read(target.getClass(), target, name);
    }

    private static Object read(Class<?> type, Object target, String name) throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    /** By name and argument count: the parameter types are server classes Hotwired doesn't compile against. */
    private static Object call(Object target, String name, Object... args) throws ReflectiveOperationException {
        for (Method method : target.getClass().getMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == args.length && !method.isBridge()) {
                method.setAccessible(true);
                return method.invoke(target, args);
            }
        }
        throw new NoSuchMethodException(target.getClass().getName() + "." + name);
    }
}
