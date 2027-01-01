package dev.vanillaxtra.hotwired.features.manage;

import dev.vanillaxtra.hotwired.configs.Settings;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/** Reads a jar for things that survive an unload. A heuristic: SAFE is not a promise. */
public final class Analyzer {
    private static final String REGISTRIES = "adds to the game's registries, which only works while the server starts";

    private static final Map<String, String> CAUTION_MARKERS = Map.of(
            "io/papermc/paper/registry/event/RegistryEvents", REGISTRIES,
            "net/minecraft/", "uses server internals",
            "org/bukkit/craftbukkit/", "uses CraftBukkit internals",
            "io/netty/channel/", "may inject packet handlers",
            "java/net/ServerSocket", "may open a network port",
            "com/sun/net/httpserver/", "runs a web server",
            "java/lang/Thread", "may start its own threads");

    private final Map<String, Set<String>> cache = new ConcurrentHashMap<>();

    public Risk analyze(File jar, Plugin loaded, Settings settings) {
        List<String> restart = new ArrayList<>();
        Set<String> caution = new LinkedHashSet<>();
        try (JarFile file = new JarFile(jar)) {
            if (file.getEntry("paper-plugin.yml") != null) caution.add("is a Paper plugin, which Paper itself never swaps");
            else if (file.getEntry("plugin.yml") == null) restart.add("has no plugin.yml");
            caution.addAll(cache.computeIfAbsent(jar.getAbsolutePath() + jar.lastModified() + jar.length(), k -> scan(file)));
            if (caution.remove(REGISTRIES)) restart.add(REGISTRIES);
        } catch (IOException e) {
            restart.add("jar could not be read");
        }
        if (loaded != null) {
            if (settings.restartOnly().contains(loaded.getName().toLowerCase(Locale.ROOT))) {
                restart.add("is on the restart-only list");
            }
            for (World world : Bukkit.getWorlds()) {
                if (world.getGenerator() != null
                        && world.getGenerator().getClass().getClassLoader() == loaded.getClass().getClassLoader()) {
                    restart.add("generates the world " + world.getName());
                }
            }
        }
        if (!restart.isEmpty()) return new Risk(Risk.Level.RESTART, restart);
        return new Risk(caution.isEmpty() ? Risk.Level.SAFE : Risk.Level.CAUTION, List.copyOf(caution));
    }

    /** Class names appear as plain text in a class file's constant pool. */
    private static Set<String> scan(JarFile file) {
        Set<String> found = new LinkedHashSet<>();
        Enumeration<JarEntry> entries = file.entries();
        while (entries.hasMoreElements()) {
            JarEntry entry = entries.nextElement();
            String name = entry.getName();
            if (name.matches("(?i).*\\.(dll|so|dylib|jnilib)")) found.add("ships native libraries, which can't be unloaded");
            // Shaded metrics and update libraries would flag nearly every plugin.
            if (!name.endsWith(".class") || name.contains("bstats")) continue;
            try (InputStream in = file.getInputStream(entry)) {
                String bytes = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
                CAUTION_MARKERS.forEach((marker, reason) -> {
                    if (bytes.contains(marker)) found.add(reason);
                });
            } catch (IOException ignored) {
                found.add("has a class that could not be read");
            }
        }
        return found;
    }
}
