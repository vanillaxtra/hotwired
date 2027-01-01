package dev.vanillaxtra.hotwired.features.manage;

import dev.vanillaxtra.hotwired.HotwiredPlugin;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.boss.KeyedBossBar;
import org.bukkit.command.Command;
import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.configuration.serialization.ConfigurationSerializable;
import org.bukkit.configuration.serialization.ConfigurationSerialization;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.Recipe;
import org.bukkit.permissions.Permission;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarFile;
import java.util.logging.Level;

/** Loads and unloads exactly one plugin. Ordering between plugins belongs to Operations. */
final class Loader {
    private final HotwiredPlugin hotwired;

    Loader(HotwiredPlugin hotwired) {
        this.hotwired = hotwired;
    }

    Plugin load(File jar) throws Exception {
        Plugin plugin = construct(jar);
        enable(plugin);
        return plugin;
    }

    /** Loads without enabling. Paper calls onLoad in here, so don't call it again. */
    Plugin construct(File jar) throws Exception {
        Plugin plugin = PaperPlugins.isPaperPlugin(jar) ? PaperPlugins.load(jar) : Bukkit.getPluginManager().loadPlugin(jar);
        if (plugin == null) throw new IllegalStateException("the server refused to load " + jar.getName());
        return plugin;
    }

    /** A plugin that fails to enable is unloaded again. */
    void enable(Plugin plugin) throws Exception {
        try {
            Bukkit.getPluginManager().enablePlugin(plugin);
            if (!plugin.isEnabled()) throw new IllegalStateException(plugin.getName() + " failed to enable, see console");
        } catch (Throwable t) {
            try {
                unload(plugin);
            } catch (Exception e) {
                t.addSuppressed(e);
            }
            throw new IllegalStateException(String.valueOf(t.getMessage()), t);
        }
    }

    /** Returns a handle that empties once the old code is really gone. */
    WeakReference<ClassLoader> unload(Plugin plugin) throws Exception {
        PaperInternals.check();
        ClassLoader loader = plugin.getClass().getClassLoader();
        List<Class<?>> classes = new ArrayList<>(PaperInternals.loadedClasses(loader));
        List<Permission> permissions = new ArrayList<>(permissionsOf(plugin));
        // Before disabling, while the plugin still holds them.
        step(plugin, "find permissions", () -> permissions.addAll(Detach.permissionsHeldBy(plugin, loader)));

        step(plugin, "find unkept permissions", () -> permissions.addAll(unownedPermissions(plugin)));

        step(plugin, "close menus", () -> closeMenus(loader));
        // Paper removes listeners, tasks, services, channels and chunk tickets, then closes the loader.
        step(plugin, "disable", () -> Bukkit.getPluginManager().disablePlugin(plugin));
        // Each step stands alone: one failing must not leave the plugin half unloaded.
        step(plugin, "remove packet handlers", () -> PaperInternals.removePacketHandlers(loader));
        step(plugin, "remove commands", () -> removeCommands(plugin, loader));
        step(plugin, "detach from dependencies", () -> {
            int removed = Detach.from(plugin, loader);
            if (removed > 0) hotwired.getLogger().info("Removed " + removed + " entries " + plugin.getName()
                    + " had left in the plugins it uses.");
        });
        // Now, not with the later cleanup: a reloaded copy would stack its own handler on the old one.
        step(plugin, "restore error handler", () -> Leftovers.restoreErrorHandler(loader));
        step(plugin, "remove log filters", () -> LogHooks.removeFromJavaLogging(loader, plugin.getLogger()));
        step(plugin, "remove map renderers", () -> PaperInternals.removeMapRenderers(loader));
        step(plugin, "remove permissions", () -> permissions.forEach(p -> Bukkit.getPluginManager().removePermission(p)));
        step(plugin, "remove recipes and boss bars", () -> removeKeyed(plugin));
        for (Class<?> type : classes) {
            step(plugin, "unregister " + type.getName(), () -> {
                if (ConfigurationSerializable.class.isAssignableFrom(type)) {
                    ConfigurationSerialization.unregisterClass(type.asSubclass(ConfigurationSerializable.class));
                }
            });
        }
        step(plugin, "remove metadata", () -> PaperInternals.removeMetadata(plugin));
        PaperInternals.releaseReferences(plugin, loader);
        PaperInternals.forget(plugin);
        return new WeakReference<>(loader);
    }

    private void step(Plugin plugin, String what, Runnable action) {
        try {
            action.run();
        } catch (Exception | LinkageError e) {
            hotwired.getLogger().log(Level.WARNING, "Unloading " + plugin.getName() + ": could not " + what, e);
        }
    }

    /**
     * Read from the jar, not from the plugin: one that disabled itself already has a closed loader,
     * and asking it for anything not yet loaded throws.
     */
    private List<Permission> permissionsOf(Plugin plugin) {
        if (!PaperPlugins.isPaperPlugin(jarOf(plugin))) {
            try (JarFile jar = new JarFile(jarOf(plugin));
                 InputStream in = jar.getInputStream(jar.getEntry("plugin.yml"))) {
                return new PluginDescriptionFile(in).getPermissions();
            } catch (Exception e) {
                // Some jars are packed so that only the server's own loader opens them.
            }
        }
        return Jars.declaredPermissions(plugin);
    }

    /**
     * Permissions registered from code and not kept by the plugin. Bukkit doesn't say who added them, so this takes
     * those nobody declares that start with the plugin's name or are written out in its jar. Left behind, the
     * next copy can't register them and fails to start.
     */
    private static List<Permission> unownedPermissions(Plugin plugin) {
        Set<String> declared = new HashSet<>();
        Set<String> others = new HashSet<>();
        for (Plugin other : Bukkit.getPluginManager().getPlugins()) {
            Jars.declaredPermissions(other).forEach(p -> declared.add(p.getName()));
            if (other != plugin) others.add(other.getName().toLowerCase(Locale.ROOT));
        }
        others.addAll(List.of("minecraft", "bukkit", "paper", "spigot"));
        List<Permission> candidates = Bukkit.getPluginManager().getPermissions().stream()
                .filter(p -> !declared.contains(p.getName()) && !others.contains(p.getName().split("\\.")[0].toLowerCase(Locale.ROOT)))
                .toList();
        if (candidates.isEmpty()) return List.of();
        String own = plugin.getName().toLowerCase(Locale.ROOT) + ".";
        Set<String> written = Jars.mentions(jarOf(plugin), candidates.stream().map(Permission::getName).toList());
        return candidates.stream().filter(p -> p.getName().toLowerCase(Locale.ROOT).startsWith(own) || written.contains(p.getName())).toList();
    }

    private void closeMenus(ClassLoader loader) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            InventoryHolder holder = player.getOpenInventory().getTopInventory().getHolder(false);
            if (holder != null && holder.getClass().getClassLoader() == loader) player.closeInventory();
        }
    }

    private void removeCommands(Plugin plugin, ClassLoader loader) {
        Map<String, Command> known = Bukkit.getCommandMap().getKnownCommands();
        List<String> labels = new ArrayList<>();
        // Paper's map is backed by Brigadier; only its views see the commands (forEach does not).
        for (Map.Entry<String, Command> entry : known.entrySet()) {
            Command command = entry.getValue();
            // By name: a command can outlive the instance that registered it, and names are unique.
            boolean owned = command instanceof PluginIdentifiableCommand identified
                    && identified.getPlugin().getName().equals(plugin.getName());
            if (owned || command.getClass().getClassLoader() == loader) labels.add(entry.getKey());
        }
        for (String label : labels) {
            Command command = known.get(label);
            if (command != null) command.unregister(Bukkit.getCommandMap());
            known.remove(label);
        }
    }

    private void removeKeyed(Plugin plugin) {
        String namespace = plugin.getName().toLowerCase(Locale.ROOT);
        List<NamespacedKey> recipes = new ArrayList<>();
        for (Iterator<Recipe> it = Bukkit.recipeIterator(); it.hasNext(); ) {
            if (it.next() instanceof org.bukkit.Keyed keyed && keyed.getKey().getNamespace().equals(namespace)) {
                recipes.add(keyed.getKey());
            }
        }
        recipes.forEach(Bukkit::removeRecipe);

        List<KeyedBossBar> bars = new ArrayList<>();
        Bukkit.getBossBars().forEachRemaining(bar -> {
            if (bar.getKey().getNamespace().equals(namespace)) bars.add(bar);
        });
        for (KeyedBossBar bar : bars) {
            bar.removeAll();
            Bukkit.removeBossBar(bar.getKey());
        }
    }

    /**
     * A data reload rebuilds the command tree. It registers Brigadier commands of a newly loaded plugin,
     * and without it the old tree can keep unloaded code in memory. It is slow, so only do it for those,
     * and on the next tick rather than inside the command that asked.
     */
    void refreshCommands(boolean dataReload) {
        Bukkit.getScheduler().runTask(hotwired, () -> {
            if (dataReload && hotwired.settings().reloadData()) Bukkit.reloadData();
            Bukkit.getOnlinePlayers().forEach(Player::updateCommands);
        });
    }

    static File jarOf(Plugin plugin) {
        try {
            var method = JavaPlugin.class.getDeclaredMethod("getFile");
            method.setAccessible(true);
            return (File) method.invoke(plugin);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot find the jar of " + plugin.getName(), e);
        }
    }
}
