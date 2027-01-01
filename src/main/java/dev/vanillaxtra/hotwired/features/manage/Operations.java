package dev.vanillaxtra.hotwired.features.manage;

import dev.vanillaxtra.hotwired.HotwiredPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import io.papermc.paper.plugin.configuration.PluginMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.java.LibraryLoader;

import java.io.File;
import java.io.IOException;
import java.net.URLClassLoader;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.logging.Level;

/** What an admin can ask for. Every method runs on the main thread and reports plain text lines. */
public final class Operations {
    private final HotwiredPlugin hotwired;
    private final Loader loader;
    private final Analyzer analyzer = new Analyzer();
    private final Map<String, Long> attempted = new HashMap<>();
    private static final String WENT_BACK = "Went back to ";

    private boolean busy;

    public Operations(HotwiredPlugin hotwired) {
        this.hotwired = hotwired;
        this.loader = new Loader(hotwired);
    }

    public Risk risk(Plugin plugin) {
        File jar = Jars.find(Jars.in(Jars.pluginsFolder()), plugin.getName());
        return risk(plugin, jar == null ? Loader.jarOf(plugin) : jar);
    }

    public Risk risk(Plugin plugin, File jar) {
        return analyzer.analyze(jar, plugin, hotwired.settings());
    }

    /** Loaded plugins that use this one, directly or through another, dependencies first. */
    public List<Plugin> dependentsOf(Plugin target) {
        Set<Plugin> found = new LinkedHashSet<>();
        found.add(target);
        boolean grew = true;
        while (grew) {
            grew = false;
            for (Plugin other : Bukkit.getPluginManager().getPlugins()) {
                if (!found.contains(other) && found.stream().anyMatch(p -> uses(other, p, true))) {
                    found.add(other);
                    grew = true;
                }
            }
        }
        found.remove(target);
        return ordered(found);
    }

    /**
     * Everything that restarts when this one does. That includes plugins it must register with before they
     * start, such as WorldGuard for its flags: reloaded on its own it would always be too late.
     */
    public List<Plugin> reloadsWith(Plugin target) {
        List<Plugin> group = group(target);
        group.remove(target);
        return group;
    }

    private List<Plugin> group(Plugin target) {
        PluginMeta meta = target.getPluginMeta();
        List<String> names = new ArrayList<>(meta.getPluginDependencies());
        names.addAll(meta.getPluginSoftDependencies());
        Set<Plugin> found = withDependents(hosts(names));
        found.add(target);
        found.addAll(dependentsOf(target));
        return ordered(found);
    }

    /** Running plugins among these names that only accept add-ons while they start. */
    private List<Plugin> hosts(Collection<String> names) {
        return hotwired.settings().startTogether().stream().filter(names::contains)
                .map(Bukkit.getPluginManager()::getPlugin).filter(p -> p != null && p.isEnabled()).toList();
    }

    private Set<Plugin> withDependents(List<Plugin> plugins) {
        Set<Plugin> found = new LinkedHashSet<>(plugins);
        for (Plugin plugin : plugins) found.addAll(dependentsOf(plugin));
        return found;
    }

    /** Dependencies first. */
    private static List<Plugin> ordered(Set<Plugin> plugins) {
        List<Plugin> remaining = new ArrayList<>(plugins);
        List<Plugin> ordered = new ArrayList<>();
        while (!remaining.isEmpty()) {
            Plugin next = remaining.stream()
                    .filter(p -> remaining.stream().noneMatch(q -> q != p && uses(p, q, true)))
                    .findFirst().orElse(remaining.getFirst()); // soft dependency cycle
            remaining.remove(next);
            ordered.add(next);
        }
        return ordered;
    }

    private static boolean uses(Plugin user, Plugin used, boolean includeSoft) {
        PluginMeta meta = user.getPluginMeta();
        Set<String> names = new LinkedHashSet<>(meta.getPluginDependencies());
        if (includeSoft) names.addAll(meta.getPluginSoftDependencies());
        return names.contains(used.getName()) || used.getPluginMeta().getProvidedPlugins().stream().anyMatch(names::contains);
    }

    // --- operations ---

    public void reload(Plugin target, Consumer<String> say) {
        run(say, () -> cycle(target, null, "Reloaded ", say));
    }

    /** Swaps in the jar waiting in plugins/update/, keeping the old one to fall back on. */
    public void apply(Plugin target, Consumer<String> say) {
        run(say, () -> {
            File next = Jars.find(Jars.in(Jars.updateFolder()), target.getName());
            if (next == null) say.accept("Nothing for " + target.getName() + " in plugins/" + Jars.updateFolder().getName() + "/.");
            else cycle(target, next, "Updated ", say);
        });
    }

    /** The jar the last update replaced, or null. */
    public File previous(String name) {
        File[] kept = new File(hotwired.getDataFolder(), "backups").listFiles((d, n) -> n.matches(java.util.regex.Pattern.quote(name) + "-\\d+\\.jar"));
        // The names differ only in their time, which all have the same length.
        return kept == null ? null : Arrays.stream(kept).max(java.util.Comparator.comparing(File::getName)).orElse(null);
    }

    /** Swaps the last update back out. Doing it twice returns to the newer one. */
    public void undo(Plugin target, Consumer<String> say) {
        run(say, () -> {
            File previous = previous(target.getName());
            if (previous == null) {
                say.accept("There is no earlier version of " + target.getName() + " to go back to.");
                return;
            }
            File staged = new File(hotwired.getDataFolder(), "staging/" + previous.getName());
            Files.createDirectories(staged.toPath().getParent());
            Files.copy(previous.toPath(), staged.toPath(), StandardCopyOption.REPLACE_EXISTING);
            try {
                cycle(target, staged, WENT_BACK, say);
            } finally {
                Files.deleteIfExists(staged.toPath());
            }
        });
    }

    public void applyAll(Consumer<String> say) {
        Map<String, File> waiting = Jars.in(Jars.updateFolder());
        if (waiting.isEmpty()) {
            say.accept("No updates waiting.");
            return;
        }
        for (String name : waiting.keySet()) {
            Plugin plugin = Bukkit.getPluginManager().getPlugin(name);
            if (plugin != null) apply(plugin, say);
            else say.accept(name + " is not loaded, so its update waits for the next restart.");
        }
    }

    /** Called on a timer. Each file is tried once, so a failure doesn't loop. */
    public void autoApply() {
        if (busy) return;
        Jars.in(Jars.updateFolder()).forEach((name, file) -> {
            Plugin plugin = Bukkit.getPluginManager().getPlugin(name);
            // Skip files still being copied in.
            boolean settled = System.currentTimeMillis() - file.lastModified() > 5_000;
            if (plugin == null || !settled || Long.valueOf(file.lastModified()).equals(attempted.get(file.getName()))) return;
            attempted.put(file.getName(), file.lastModified());
            apply(plugin, line -> hotwired.getLogger().info(line));
        });
    }

    /** Loads a jar from plugins/ that is not running. Also re-enables a disabled one. */
    public void load(String name, Consumer<String> say) {
        load(name, say, () -> {});
    }

    /** Runs done once finished, whether or not it loaded. */
    public void load(String name, Consumer<String> say, Runnable done) {
        File waiting = Jars.find(Jars.in(Jars.pluginsFolder()), name);
        PluginDescriptionFile description = waiting == null ? null : Jars.needingPreparation(waiting);
        if (busy || waiting == null || Bukkit.getPluginManager().getPlugin(name) != null) {
            loadNow(name, say);
            done.run();
            return;
        }
        // Paper would do this work while the server waits: rewriting the jar for this server, fetching
        // libraries, and for a plugin with no api-version a one-time setup of the old material names.
        busy = true;
        say.accept("Preparing " + name + ", then loading it.");
        Bukkit.getScheduler().runTaskAsynchronously(hotwired, () -> {
            PaperInternals.rewriteAhead(waiting);
            if (description != null && description.getAPIVersion() == null) {
                try {
                    Class.forName("org.bukkit.craftbukkit.legacy.CraftLegacy", true, Bukkit.getServer().getClass().getClassLoader());
                } catch (ClassNotFoundException | LinkageError ignored) {
                    // A server without it has nothing to set up.
                }
            }
            try {
                if (description != null && !description.getLibraries().isEmpty()
                        && new LibraryLoader(hotwired.getLogger()).createLoader(description) instanceof URLClassLoader libraries) {
                    libraries.close();
                }
            } catch (Exception e) {
                // Loading tries again and reports it.
                hotwired.getLogger().log(Level.WARNING, "Could not get the libraries of " + name, e);
            }
            Bukkit.getScheduler().runTask(hotwired, () -> {
                busy = false;
                loadNow(name, say);
                done.run();
            });
        });
    }

    private void loadNow(String name, Consumer<String> say) {
        run(say, () -> {
            if (Bukkit.getPluginManager().getPlugin(name) != null) {
                say.accept(name + " is already loaded.");
                return;
            }
            File jar = Jars.find(Jars.in(Jars.pluginsFolder()), name);
            if (jar == null) {
                File off = disabledJar(name);
                if (off == null) {
                    say.accept("No jar for " + name + " in plugins/.");
                    return;
                }
                jar = new File(off.getParentFile(), off.getName().replaceFirst("\\.disabled$", ""));
                move(off, jar);
            }
            Risk risk = risk(null, jar);
            if (risk.level() == Risk.Level.RESTART) {
                say.accept(name + " " + String.join(", ", risk.reasons()) + ". It will load at the next restart.");
                return;
            }
            Jars.Needs needs = Jars.needsOf(jar);
            List<String> absent = needs.hard().stream().filter(n -> !isRunning(n)).toList();
            if (!absent.isEmpty()) {
                say.accept("Failed: " + name + " needs " + String.join(", ", absent) + ", which isn't running.");
                return;
            }
            List<String> names = new ArrayList<>(needs.hard());
            names.addAll(needs.soft());
            List<Plugin> hosts = hosts(names);
            if (!hosts.isEmpty() && loadTogether(name, jar, hosts, say)) return;
            Plugin loaded = loader.load(jar);
            loader.refreshCommands(Jars.usesLifecycle(jar));
            say.accept("Loaded " + name + ".");
            hotwired.history().add("Loaded " + name);
            List<String> users = couldUse(loaded);
            if (!users.isEmpty()) {
                say.accept(String.join(", ", users) + " can use it, but only after a reload (/hotwired reload <name>).");
            }
        });
    }

    private static boolean isRunning(String name) {
        return Arrays.stream(Bukkit.getPluginManager().getPlugins())
                .anyMatch(p -> p.isEnabled() && (p.getName().equals(name) || p.getPluginMeta().getProvidedPlugins().contains(name)));
    }

    /** Restarts the plugins it has to register with, with the new one among them. False if they can't be. */
    private boolean loadTogether(String name, File jar, List<Plugin> hosts, Consumer<String> say) throws Exception {
        List<Plugin> group = ordered(withDependents(hosts));
        if (group.stream().anyMatch(p -> risk(p).level() == Risk.Level.RESTART)) return false;
        List<String> names = new ArrayList<>(group.stream().map(Plugin::getName).toList());
        Map<String, File> jars = new java.util.HashMap<>(Jars.in(Jars.pluginsFolder()));
        if (names.stream().anyMatch(n -> Jars.find(jars, n) == null)) return false;
        names.add(name);
        List<Leak> leaks = unloadAll(group);
        start(names, jars, say);
        loader.refreshCommands(true);
        if (Bukkit.getPluginManager().isPluginEnabled(name)) {
            hotwired.history().add("Loaded " + name);
            say.accept("Loaded " + name + ". Restarted " + String.join(", ", names.subList(0, names.size() - 1))
                    + " with it, because it has to register before they start.");
        }
        checkLeaks(leaks, say);
        return true;
    }

    /** Stops a plugin now. With keepOff its jar is renamed so it stays off after a restart. */
    public void unload(Plugin target, boolean keepOff, Consumer<String> say) {
        run(say, () -> {
            List<Plugin> dependents = dependentsOf(target);
            List<Plugin> chain = new ArrayList<>();
            chain.add(target);
            chain.addAll(dependents);
            if (blocked(chain, say)) return;

            Map<String, File> jars = Jars.in(Jars.pluginsFolder());
            // Hard dependents can't run without it; soft ones are started again afterwards.
            Set<Plugin> stays = new LinkedHashSet<>();
            stays.add(target);
            for (Plugin p : dependents) if (stays.stream().anyMatch(s -> uses(p, s, false))) stays.add(p);
            List<String> restart = dependents.stream().filter(p -> !stays.contains(p)).map(Plugin::getName).toList();
            String name = target.getName();
            File jar = Jars.find(jars, name);
            List<String> stopped = stays.stream().map(Plugin::getName).toList();

            List<Leak> leaks = unloadAll(chain);
            if (keepOff && jar != null) move(jar, new File(jar.getPath() + ".disabled"));
            start(restart, jars, say);
            loader.refreshCommands(true);
            say.accept("Stopped " + String.join(", ", stopped) + ".");
            hotwired.history().add("Stopped " + String.join(", ", stopped));
            checkLeaks(leaks, say);
        });
    }

    /** Running plugins that hook this one if it is there when they start. */
    public List<String> couldUse(Plugin plugin) {
        return Arrays.stream(Bukkit.getPluginManager().getPlugins())
                .filter(p -> p != plugin && p != hotwired && p.isEnabled() && uses(p, plugin, true))
                .map(Plugin::getName).toList();
    }

    public List<String> notLoaded() {
        List<String> names = new ArrayList<>();
        for (String name : Jars.in(Jars.pluginsFolder()).keySet()) {
            if (Bukkit.getPluginManager().getPlugin(name) == null) names.add(name);
        }
        File[] off = Jars.pluginsFolder().listFiles((d, n) -> n.endsWith(".jar.disabled"));
        if (off != null) {
            for (File file : off) {
                String name = Jars.nameOf(file);
                if (name != null && !names.contains(name)) names.add(name);
            }
        }
        return names;
    }

    // --- internals ---

    private interface Step {
        void run() throws Exception;
    }

    private void run(Consumer<String> say, Step step) {
        if (busy) {
            say.accept("Another operation is still running.");
            return;
        }
        busy = true;
        Runnable releaseCommandSends = PaperInternals.holdCommandSends();
        Thread patience = PaperInternals.holdWatchdog();
        try {
            step.run();
        } catch (Exception e) {
            hotwired.getLogger().log(Level.SEVERE, "Operation failed", e);
            say.accept("Failed: " + e.getMessage() + " (see console).");
        } finally {
            patience.interrupt();
            // A tick later, after the command tree has been rebuilt.
            Bukkit.getScheduler().runTask(hotwired, () -> {
                releaseCommandSends.run();
                Bukkit.getOnlinePlayers().forEach(Player::updateCommands);
            });
            busy = false;
        }
    }

    private boolean blocked(List<Plugin> chain, Consumer<String> say) {
        boolean blocked = false;
        for (Plugin plugin : chain) {
            if (plugin == hotwired) {
                say.accept("Hotwired can't swap itself or anything it depends on.");
                return true;
            }
            Risk risk = risk(plugin);
            if (risk.level() == Risk.Level.RESTART) {
                say.accept(plugin.getName() + " " + String.join(", ", risk.reasons()) + ". Restart the server instead.");
                blocked = true;
            }
        }
        return blocked;
    }

    /** Verb is how the result is announced when the jar was swapped or reloaded as asked. */
    private void cycle(Plugin target, File next, String verb, Consumer<String> say) throws Exception {
        String name = target.getName();
        List<Plugin> chain = group(target);
        if (blocked(chain, say)) return;
        if (next != null && risk(null, next).level() == Risk.Level.RESTART) {
            say.accept("The new " + name + " " + String.join(", ", risk(null, next).reasons())
                    + ". It stays in the update folder for the next restart.");
            return;
        }

        Map<String, File> jars = Jars.in(Jars.pluginsFolder());
        List<String> names = chain.stream().map(Plugin::getName).toList();
        for (String n : names) {
            if (Jars.find(jars, n) == null) {
                say.accept("Can't find the jar for " + n + ", nothing changed.");
                return;
            }
        }
        long start = System.nanoTime();
        Set<String> wasOn = chain.stream().filter(Plugin::isEnabled).map(Plugin::getName).collect(java.util.stream.Collectors.toSet());
        List<Leak> leaks = unloadAll(chain);

        File current = Jars.find(jars, name);
        File backup = next == null ? null : install(name, current, next, say);
        boolean updated = backup != null;
        boolean rolledBack = false;
        start(names, jars, say);
        // An update that starts but stops a plugin that needs it is no better than one that fails.
        List<String> broken = names.stream().filter(n -> wasOn.contains(n) && !Bukkit.getPluginManager().isPluginEnabled(n)).toList();
        if (updated && !broken.isEmpty()) {
            say.accept("Rolling back " + name + ", because " + String.join(", ", broken) + " didn't start with the new version.");
            rolledBack = true;
            updated = false;
            List<Plugin> started = names.stream().map(n -> Bukkit.getPluginManager().getPlugin(n))
                    .filter(java.util.Objects::nonNull).toList();
            unloadAll(started);
            restore(backup, current, say);
            start(names, jars, say);
        }
        loader.refreshCommands(true);

        if (Bukkit.getPluginManager().getPlugin(name) != null) {
            String now = name + " " + Bukkit.getPluginManager().getPlugin(name).getPluginMeta().getVersion();
            String did = rolledBack ? "Update failed, kept " : updated ? verb : "Reloaded ";
            hotwired.history().add(did + now);
            // Going back is the fix, so only a new version is watched.
            if (updated && !verb.equals(WENT_BACK)) hotwired.updateWatch().start(name, names);
            say.accept(did + now + " in " + (System.nanoTime() - start) / 1_000_000 + " ms"
                    + (names.size() > 1 ? ", along with " + String.join(", ", names.stream().filter(n -> !n.equals(name)).toList()) : "") + ".");
        }
        checkLeaks(leaks, say);
    }

    /** Puts the new jar where the old one was. Returns the backup of the old one, or null if nothing changed. */
    private File install(String name, File current, File next, Consumer<String> say) {
        File backup = new File(hotwired.getDataFolder(), "backups/" + name + "-" + System.currentTimeMillis() + ".jar");
        try {
            Files.createDirectories(backup.getParentFile().toPath());
            move(current, backup);
        } catch (IOException e) {
            say.accept("The old jar is still in use, so the update waits for the next restart.");
            return null;
        }
        try {
            // Same file name as before, which keeps the plugins folder predictable.
            move(next, current);
            return backup;
        } catch (IOException e) {
            hotwired.getLogger().log(Level.SEVERE, "Could not install the new " + name, e);
            restore(backup, current, say);
            return null;
        }
    }

    private void restore(File backup, File current, Consumer<String> say) {
        try {
            if (current.exists()) {
                File failed = new File(hotwired.getDataFolder(), "failed/" + current.getName());
                Files.createDirectories(failed.toPath().getParent());
                move(current, failed);
            }
            // Moved, not copied: a backup of the running version would be offered as something to go back to.
            move(backup, current);
        } catch (IOException e) {
            hotwired.getLogger().log(Level.SEVERE, "Could not restore " + current + " from " + backup, e);
            say.accept("Could not restore the old jar. It is at " + backup + ".");
        }
    }

    private record Leak(String name, WeakReference<ClassLoader> loader) {}

    private List<Leak> unloadAll(List<Plugin> chain) throws Exception {
        List<Plugin> reversed = new ArrayList<>(chain);
        Collections.reverse(reversed);
        List<Leak> leaks = new ArrayList<>();
        List<Runnable> close = new ArrayList<>();
        try {
            for (Plugin plugin : reversed) {
                String name = plugin.getName();
                ClassLoader code = plugin.getClass().getClassLoader();
                File jar = Loader.jarOf(plugin);
                leaks.add(new Leak(name, loader.unload(plugin)));
                // The next one can still call this one's code while it stops, as WorldGuard does with flag
                // handlers, and so can its own background work until checkLeaks stops that.
                close.add(PaperInternals.reopen(code, jar));
            }
        } finally {
            Bukkit.getScheduler().runTaskLater(hotwired, () -> close.forEach(Runnable::run), 45L);
        }
        return leaks;
    }

    /**
     * Loads them all, then enables them all, as a server start does. Some plugins have to be able to
     * register with their dependency before it enables.
     */
    private void start(List<String> names, Map<String, File> jars, Consumer<String> say) {
        List<Plugin> loaded = new ArrayList<>();
        for (String name : names) {
            File jar = Jars.find(jars, name);
            if (Bukkit.getPluginManager().getPlugin(name) != null) continue;
            if (jar == null || !jar.exists()) {
                say.accept("No jar to load " + name + " from.");
                continue;
            }
            try {
                loaded.add(loader.construct(jar));
            } catch (Exception e) {
                failed(name, e, say);
            }
        }
        for (Plugin plugin : loaded) {
            try {
                loader.enable(plugin);
            } catch (Exception e) {
                failed(plugin.getName(), e, say);
            }
        }
    }

    private void failed(String name, Exception e, Consumer<String> say) {
        hotwired.getLogger().log(Level.SEVERE, "Could not load " + name, e);
        say.accept(name + " did not start: " + e.getMessage() + ". Fix it and use /hotwired load, or restart.");
    }

    /** Two seconds after unloading: stop forgotten threads, then see whether the old code is gone. */
    private void checkLeaks(List<Leak> leaks, Consumer<String> say) {
        // Bukkit's scheduler holds on to the last task it ran; an empty one pushes the old plugin's out.
        Bukkit.getScheduler().runTask(hotwired, () -> {});
        Bukkit.getScheduler().runTaskAsynchronously(hotwired, () -> {});
        Bukkit.getScheduler().runTaskLater(hotwired, () -> {
            if (!hotwired.settings().stopThreads()) return;
            for (Leak leak : leaks) {
                ClassLoader old = leak.loader().get();
                if (old == null) continue;
                try {
                    LogHooks.remove(old);
                } catch (RuntimeException | LinkageError e) {
                    hotwired.getLogger().log(Level.WARNING, "Could not remove log hooks of " + leak.name(), e);
                }
                Set<String> stopped = Leftovers.stop(old);
                if (!stopped.isEmpty()) {
                    hotwired.getLogger().info("Stopped threads " + leak.name() + " left running: " + String.join(", ", stopped));
                }
            }
        }, 40L);
        if (!hotwired.settings().leakCheck()) return;
        Bukkit.getScheduler().runTaskLater(hotwired, () -> {
            System.gc();
            for (Leak leak : leaks) {
                ClassLoader old = leak.loader().get();
                if (old == null) continue;
                List<String> threads = Thread.getAllStackTraces().keySet().stream()
                        .filter(t -> t.getContextClassLoader() == old || t.getClass().getClassLoader() == old
                                || Arrays.stream(t.getStackTrace()).anyMatch(f -> belongsTo(old, f.getClassName())))
                        .map(Thread::getName).limit(5).toList();
                // With no thread running it, this is often a cache that empties when memory runs short.
                say.accept(threads.isEmpty()
                        ? "Note: old code of " + leak.name() + " isn't freed yet. Restart if memory keeps growing."
                        : "Warning: old code of " + leak.name() + " is still running (threads: "
                                + String.join(", ", threads) + "). A restart will clear it.");
            }
        }, 60L);
    }

    /** True when a stack frame's class is one the old jar contained. A closed loader still knows its URLs. */
    private static boolean belongsTo(ClassLoader old, String className) {
        if (!(old instanceof java.net.URLClassLoader urls) || className.startsWith("java.")) return false;
        String path = className.replace('.', '/') + ".class";
        for (java.net.URL url : urls.getURLs()) {
            try (java.util.jar.JarFile jar = new java.util.jar.JarFile(new File(url.toURI()))) {
                if (jar.getEntry(path) != null) return true;
            } catch (Exception ignored) {
                return false;
            }
        }
        return false;
    }

    private File disabledJar(String name) {
        File[] off = Jars.pluginsFolder().listFiles((d, n) -> n.endsWith(".jar.disabled"));
        if (off == null) return null;
        for (File file : off) if (name.equalsIgnoreCase(Jars.nameOf(file))) return file;
        return null;
    }

    private static void move(File from, File to) throws IOException {
        Path source = from.toPath();
        try {
            Files.move(source, to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            System.gc(); // Windows holds a jar open until the handle is collected.
            Files.move(source, to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** For the info command. */
    public Map<String, String> describe(Plugin plugin) {
        Map<String, String> out = new LinkedHashMap<>();
        Risk risk = risk(plugin);
        out.put("Version", plugin.getDescription().getVersion());
        out.put("State", plugin.isEnabled() ? "enabled" : "disabled");
        out.put("Live swap", switch (risk.level()) {
            case SAFE -> "looks safe";
            case CAUTION -> "be careful: " + String.join(", ", risk.reasons());
            case RESTART -> "restart only: " + String.join(", ", risk.reasons());
        });
        List<String> dependents = reloadsWith(plugin).stream().map(Plugin::getName).toList();
        out.put("Reloads with it", dependents.isEmpty() ? "nothing" : String.join(", ", dependents));
        return out;
    }
}
