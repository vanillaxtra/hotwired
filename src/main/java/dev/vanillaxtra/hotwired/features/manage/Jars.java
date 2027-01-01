package dev.vanillaxtra.hotwired.features.manage;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.permissions.Permission;
import org.bukkit.plugin.InvalidDescriptionException;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;

/** Jars on disk, keyed by the plugin name inside them. File names are never trusted. */
public final class Jars {
    private Jars() {}

    public static File pluginsFolder() {
        return Bukkit.getPluginsFolder();
    }

    public static File updateFolder() {
        return Bukkit.getUpdateFolderFile();
    }

    /** Null if the jar has no readable plugin.yml or paper-plugin.yml. */
    public static String nameOf(File jar) {
        String name = described(jar, "name");
        return name == null ? null : name.replace(' ', '_');
    }

    public static String versionOf(File jar) {
        return described(jar, "version");
    }

    private static String described(File jar, String key) {
        try (JarFile file = new JarFile(jar)) {
            ZipEntry entry = file.getEntry("paper-plugin.yml");
            if (entry == null) entry = file.getEntry("plugin.yml");
            if (entry == null) return null;
            try (Reader reader = new InputStreamReader(file.getInputStream(entry), StandardCharsets.UTF_8)) {
                return YamlConfiguration.loadConfiguration(reader).getString(key);
            }
        } catch (IOException e) {
            return null;
        }
    }

    /** The jar's plugin.yml, if it asks the server to fetch libraries. */
    public static PluginDescriptionFile needingPreparation(File jar) {
        try (JarFile file = new JarFile(jar)) {
            ZipEntry entry = file.getEntry("plugin.yml");
            if (entry == null) return null;
            try (var in = file.getInputStream(entry)) {
                PluginDescriptionFile description = new PluginDescriptionFile(in);
                return description.getLibraries().isEmpty() && description.getAPIVersion() != null ? null : description;
            }
        } catch (IOException | InvalidDescriptionException e) {
            return null;
        }
    }

    /** A plugin that disabled itself has a closed loader, and lists made by libraries inside its jar then throw. */
    static List<Permission> declaredPermissions(Plugin plugin) {
        List<Permission> out = new ArrayList<>();
        try {
            for (Permission permission : plugin.getPluginMeta().getPermissions()) out.add(permission);
        } catch (RuntimeException | LinkageError e) {
            // What was read so far still counts.
        }
        return out;
    }

    /** Plugins this jar names: hard ones it can't start without, and ones it uses if present. */
    record Needs(Set<String> hard, Set<String> soft) {}

    static Needs needsOf(File jar) {
        Needs needs = new Needs(new LinkedHashSet<>(), new LinkedHashSet<>());
        try (JarFile file = new JarFile(jar)) {
            ZipEntry paper = file.getEntry("paper-plugin.yml");
            ZipEntry entry = paper != null ? paper : file.getEntry("plugin.yml");
            if (entry == null) return needs;
            try (Reader reader = new InputStreamReader(file.getInputStream(entry), StandardCharsets.UTF_8)) {
                YamlConfiguration yaml = YamlConfiguration.loadConfiguration(reader);
                ConfigurationSection server = yaml.getConfigurationSection("dependencies.server");
                if (paper == null) {
                    needs.hard().addAll(yaml.getStringList("depend"));
                    needs.soft().addAll(yaml.getStringList("softdepend"));
                } else if (server != null) {
                    for (String name : server.getKeys(false)) {
                        (server.getBoolean(name + ".required", true) ? needs.hard() : needs.soft()).add(name);
                    }
                }
            }
        } catch (IOException e) {
            // Loading it reports what is wrong.
        }
        return needs;
    }

    /** Which of these strings appear in the jar's classes. */
    static Set<String> mentions(File jar, Collection<String> wanted) {
        Set<String> found = new HashSet<>();
        try (JarFile file = new JarFile(jar)) {
            for (ZipEntry entry : java.util.Collections.list(file.entries())) {
                if (!entry.getName().endsWith(".class")) continue;
                try (var in = file.getInputStream(entry)) {
                    String text = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
                    for (String each : wanted) if (text.contains(each)) found.add(each);
                }
            }
        } catch (IOException e) {
            // What was found so far still counts.
        }
        return found;
    }

    /** True if the jar registers through Paper's lifecycle events, as Brigadier commands do. */
    public static boolean usesLifecycle(File jar) {
        try (JarFile file = new JarFile(jar)) {
            for (ZipEntry entry : java.util.Collections.list(file.entries())) {
                if (!entry.getName().endsWith(".class")) continue;
                try (var in = file.getInputStream(entry)) {
                    if (new String(in.readAllBytes(), StandardCharsets.ISO_8859_1)
                            .contains("io/papermc/paper/plugin/lifecycle/event/LifecycleEventManager")) return true;
                }
            }
            return false;
        } catch (IOException e) {
            return true;
        }
    }

    /** Name to jar for every *.jar directly inside the folder. */
    public static Map<String, File> in(File folder) {
        Map<String, File> found = new LinkedHashMap<>();
        File[] files = folder.listFiles((dir, name) -> name.endsWith(".jar"));
        if (files == null) return found;
        for (File file : files) {
            String name = nameOf(file);
            if (name != null) found.put(name, file);
        }
        return found;
    }

    public static File find(Map<String, File> jars, String name) {
        for (Map.Entry<String, File> entry : jars.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name)) return entry.getValue();
        }
        return null;
    }
}
