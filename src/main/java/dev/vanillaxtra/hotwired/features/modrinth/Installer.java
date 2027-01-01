package dev.vanillaxtra.hotwired.features.modrinth;

import dev.vanillaxtra.hotwired.HotwiredPlugin;
import dev.vanillaxtra.hotwired.features.manage.Jars;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Downloads plugins and loads them. Used by the commands and the menu. Main thread only. */
public final class Installer {
    private final HotwiredPlugin plugin;
    private boolean busy;

    public Installer(HotwiredPlugin plugin) {
        this.plugin = plugin;
    }

    /** The reason installing isn't possible, or null. */
    public String refusal() {
        if (!plugin.settings().modrinth()) return "Modrinth is turned off in config.yml.";
        if (!plugin.settings().allowInstall()) return "Installing is turned off in config.yml.";
        return busy ? "Another install is still running." : null;
    }

    /** Downloads everything first, so a failed download leaves plugins/ untouched. Then loads in order. */
    public void install(Modrinth.Plan plan, Consumer<String> say, Runnable done) {
        String refusal = refusal();
        if (refusal != null) {
            say.accept(refusal);
            done.run();
            return;
        }
        busy = true;
        Runnable finish = () -> {
            busy = false;
            done.run();
        };
        if (!plan.missing().isEmpty()) {
            say.accept("Not on Modrinth for this version, get these yourself: " + String.join(", ", plan.missing()) + ".");
        }
        download(plan.items(), 0, new ArrayList<>(), say, finish);
    }

    private void download(List<Modrinth.Item> items, int index, List<File> staged, Consumer<String> say, Runnable finish) {
        if (index == items.size()) {
            load(place(staged, say), 0, say, finish);
            return;
        }
        Modrinth.Item item = items.get(index);
        // Staged outside plugins/ until we know it isn't a second copy of an installed plugin.
        File staging = new File(plugin.getDataFolder(), "staging");
        plugin.modrinth().download(item.release(), staging, (file, error) -> {
            if (error != null) {
                staged.forEach(File::delete);
                say.accept("Could not download " + item.title() + ": " + error.getMessage() + ". Nothing was installed.");
                finish.run();
                return;
            }
            staged.add(file);
            download(items, index + 1, staged, say, finish);
        });
    }

    /** Moves the jars into plugins/. Returns the names to load. */
    private List<String> place(List<File> staged, Consumer<String> say) {
        List<String> names = new ArrayList<>();
        for (File file : staged) {
            String name = Jars.nameOf(file);
            File target = new File(Jars.pluginsFolder(), file.getName());
            if (name == null) {
                say.accept(file.getName() + " is not a plugin.");
            } else if (Jars.find(Jars.in(Jars.pluginsFolder()), name) != null || target.exists()) {
                say.accept(name + " is already installed.");
            } else if (file.renameTo(target)) {
                names.add(name);
                continue;
            } else {
                say.accept("Could not move " + file.getName() + " into plugins/.");
            }
            file.delete();
        }
        return names;
    }

    private void load(List<String> names, int index, Consumer<String> say, Runnable finish) {
        if (index == names.size()) finish.run();
        else plugin.operations().load(names.get(index), say, () -> load(names, index + 1, say, finish));
    }

    /** Downloads the update found by the last check and swaps it in. */
    public void update(Plugin target, Consumer<String> say, Runnable done) {
        Modrinth.Release release = plugin.modrinth().updates().get(target.getName());
        if (!plugin.settings().modrinth() || release == null) {
            say.accept("No known update for " + target.getName() + ". Check for updates first.");
            done.run();
            return;
        }
        swap(target.getName(), release, say, done);
    }

    /** Moves an installed plugin to another version, older or newer, after installing anything new it requires. */
    public void change(String name, Modrinth.Plan plan, Consumer<String> say, Runnable done) {
        List<Modrinth.Item> needed = new ArrayList<>(plan.items());
        Modrinth.Release wanted = needed.removeLast().release();
        if (needed.isEmpty() && plan.missing().isEmpty()) swap(name, wanted, say, done);
        else install(new Modrinth.Plan(needed, plan.missing()), say, () -> swap(name, wanted, say, done));
    }

    private void swap(String name, Modrinth.Release release, Consumer<String> say, Runnable done) {
        plugin.modrinth().download(release, Jars.updateFolder(), (file, error) -> {
            // The plugin may have been reloaded meanwhile, so look it up again.
            Plugin now = Bukkit.getPluginManager().getPlugin(name);
            if (error != null) say.accept("Download failed: " + error.getMessage() + ".");
            else if (now != null) {
                plugin.operations().apply(now, say);
                plugin.modrinth().forgetUpdate(name);
            }
            done.run();
        });
    }
}
