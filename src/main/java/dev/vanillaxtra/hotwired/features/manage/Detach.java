package dev.vanillaxtra.hotwired.features.manage;

import org.bukkit.Bukkit;
import org.bukkit.permissions.Permission;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * An add-on registers with the plugin it extends (event handlers, hooks, expansions), and disabling it
 * removes none of that. The plugin would keep calling the dead code, and a reload would add a second copy.
 *
 * This searches the dependency's own objects and removes list and map entries that are the add-on's,
 * including something the dependency built and filed under the add-on's name, such as a service container
 * it would hand to the next copy. Plain fields are left alone.
 */
final class Detach {
    private static final int MOST_OBJECTS = 100_000;

    private Detach() {}

    /** Returns how many entries were removed. */
    static int from(Plugin addon, ClassLoader old) {
        List<String> names = new ArrayList<>(addon.getPluginMeta().getPluginDependencies());
        names.addAll(addon.getPluginMeta().getPluginSoftDependencies());
        int removed = 0;
        for (String name : names) {
            Plugin dependency = Bukkit.getPluginManager().getPlugin(name);
            if (dependency != null && dependency != addon && dependency.isEnabled()) removed += search(dependency, addon.getName(), old);
        }
        return removed;
    }

    private static int search(Plugin dependency, String addon, ClassLoader old) {
        ClassLoader theirs = dependency.getClass().getClassLoader();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<Object> next = new ArrayDeque<>();
        next.add(dependency);
        for (Class<?> type : PaperInternals.loadedClasses(theirs)) readStatics(type, next);

        int removed = 0;
        while (!next.isEmpty() && seen.size() < MOST_OBJECTS) {
            Object object = next.poll();
            if (!seen.add(object)) continue;
            // Another plugin may be using these right now; one container failing must not stop the search.
            try {
                if (object instanceof Map<?, ?> map) {
                    int before = map.size();
                    map.entrySet().removeIf(e -> belongs(old, e.getKey()) || belongs(old, e.getValue())
                            || addon.equals(e.getKey()) && Leftovers.from(theirs, e.getValue()));
                    removed += Math.max(0, before - map.size());
                    map.forEach((key, value) -> {
                        add(next, key);
                        add(next, value);
                    });
                } else if (object instanceof Collection<?> collection) {
                    int before = collection.size();
                    collection.removeIf(element -> belongs(old, element));
                    removed += Math.max(0, before - collection.size());
                    collection.forEach(element -> add(next, element));
                } else if (object instanceof Object[] array) {
                    for (Object element : array) add(next, element);
                } else if (Leftovers.from(theirs, object)) {
                    readFields(object, next);
                }
            } catch (RuntimeException | LinkageError ignored) {
                // Read-only or changing under us.
            }
        }
        return removed;
    }

    /**
     * Permissions the plugin registered from code. Bukkit doesn't record who added one, but the plugin
     * usually keeps the object. One another plugin declares is left alone, in case this one only looked it up.
     */
    static List<Permission> permissionsHeldBy(Plugin plugin, ClassLoader loader) {
        Set<String> declaredElsewhere = new HashSet<>();
        for (Plugin other : Bukkit.getPluginManager().getPlugins()) {
            if (other != plugin) Jars.declaredPermissions(other).forEach(p -> declaredElsewhere.add(p.getName()));
        }
        List<Permission> found = new ArrayList<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<Object> next = new ArrayDeque<>();
        next.add(plugin);
        for (Class<?> type : PaperInternals.loadedClasses(loader)) readStatics(type, next);
        while (!next.isEmpty() && seen.size() < MOST_OBJECTS) {
            Object object = next.poll();
            if (!seen.add(object)) continue;
            try {
                if (object instanceof Permission permission) {
                    if (Bukkit.getPluginManager().getPermission(permission.getName()) == permission
                            && !declaredElsewhere.contains(permission.getName())) found.add(permission);
                } else if (object instanceof Map<?, ?> map) {
                    map.forEach((key, value) -> add(next, value));
                } else if (object instanceof Collection<?> collection) {
                    collection.forEach(element -> add(next, element));
                } else if (object instanceof Object[] array) {
                    for (Object element : array) add(next, element);
                } else if (Leftovers.from(loader, object)) {
                    readFields(object, next);
                }
            } catch (RuntimeException | LinkageError ignored) {
                // Changing under us.
            }
        }
        return found;
    }

    private static boolean belongs(ClassLoader old, Object object) {
        if (object instanceof ClassLoader loader) return Leftovers.ownedBy(old, loader);
        return object instanceof Class<?> type ? Leftovers.ownedBy(old, type.getClassLoader()) : Leftovers.from(old, object);
    }

    private static void add(Deque<Object> next, Object object) {
        if (object != null) next.add(object);
    }

    private static void readFields(Object object, Deque<Object> next) {
        for (Class<?> type = object.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : fieldsOf(type)) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) continue;
                if (field.trySetAccessible()) {
                    try {
                        add(next, field.get(object));
                    } catch (IllegalAccessException ignored) {
                        // Cannot happen after trySetAccessible.
                    }
                }
            }
        }
    }

    /** Listing fields throws if one has a type that isn't there, such as an optional plugin's. */
    private static Field[] fieldsOf(Class<?> type) {
        try {
            return type.getDeclaredFields();
        } catch (LinkageError e) {
            return new Field[0];
        }
    }

    /** Read without initialising the class, which could run the dependency's code at a bad time. */
    private static void readStatics(Class<?> type, Deque<Object> next) {
        try {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) && !field.getType().isPrimitive()) {
                    add(next, Leftovers.readStatic(field));
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // A class referring to something absent, such as an optional hook.
        }
    }
}
