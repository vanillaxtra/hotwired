package dev.vanillaxtra.hotwired;

import dev.vanillaxtra.hotwired.commands.HotwiredCommand;
import dev.vanillaxtra.hotwired.configs.Settings;
import dev.vanillaxtra.hotwired.features.gui.Dialogs;
import dev.vanillaxtra.hotwired.features.gui.Menus;
import dev.vanillaxtra.hotwired.features.manage.History;
import dev.vanillaxtra.hotwired.features.manage.Operations;
import dev.vanillaxtra.hotwired.features.manage.Tested;
import dev.vanillaxtra.hotwired.features.modrinth.Installer;
import dev.vanillaxtra.hotwired.features.modrinth.Modrinth;
import dev.vanillaxtra.hotwired.listeners.FindCompleteListener;
import dev.vanillaxtra.hotwired.listeners.MenuClickListener;
import dev.vanillaxtra.hotwired.listeners.PlayerQuitListener;
import dev.vanillaxtra.hotwired.listeners.UpdateWatch;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;
import java.util.logging.Level;

public final class HotwiredPlugin extends JavaPlugin {
    private volatile Settings settings;
    private Operations operations;
    private Menus menus;
    private Dialogs dialogs;
    private Modrinth modrinth;
    private Installer installer;
    private Tested tested;
    private History history;
    private UpdateWatch updateWatch;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!getDataFolder().toPath().resolve("messages.yml").toFile().exists()) saveResource("messages.yml", false);
        String error = reloadAll();
        if (error != null) {
            getLogger().severe("Could not read config: " + error);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        tested = new Tested();
        history = new History(this);
        updateWatch = new UpdateWatch(this);
        operations = new Operations(this);
        modrinth = new Modrinth(this);
        installer = new Installer(this);
        menus = new Menus(this);
        dialogs = new Dialogs(this);

        PluginCommand command = Objects.requireNonNull(getCommand("hotwired"));
        HotwiredCommand executor = new HotwiredCommand(this);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
        getServer().getPluginManager().registerEvents(new MenuClickListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerQuitListener(this), this);
        getServer().getPluginManager().registerEvents(updateWatch, this);
        getServer().getPluginManager().registerEvents(new FindCompleteListener(this), this);

        // Picks up jars dropped into plugins/update/ when auto-apply is on.
        getServer().getScheduler().runTaskTimer(this, () -> {
            if (settings.autoApply()) operations.autoApply();
        }, 200L, 100L);
    }

    @Override
    public void onDisable() {
        if (menus != null) menus.closeAll();
    }

    /** Returns null on success, or the reason. The old settings stay live on failure. */
    public String reloadAll() {
        try {
            settings = Settings.load(this);
        } catch (Exception e) {
            getLogger().log(Level.WARNING, "Reload failed, keeping old settings", e);
            return String.valueOf(e.getMessage()).lines().findFirst().orElse("unknown error");
        }
        if (menus != null) menus.closeAll();
        return null;
    }

    public Settings settings() { return settings; }
    public Operations operations() { return operations; }
    public Menus menus() { return menus; }
    public Dialogs dialogs() { return dialogs; }
    public Modrinth modrinth() { return modrinth; }
    public Installer installer() { return installer; }
    public Tested tested() { return tested; }
    public History history() { return history; }
    public UpdateWatch updateWatch() { return updateWatch; }
}
