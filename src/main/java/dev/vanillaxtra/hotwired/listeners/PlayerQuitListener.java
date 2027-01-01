package dev.vanillaxtra.hotwired.listeners;

import dev.vanillaxtra.hotwired.HotwiredPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

public final class PlayerQuitListener implements Listener {
    private final HotwiredPlugin plugin;

    public PlayerQuitListener(HotwiredPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.dialogs().forget(event.getPlayer().getUniqueId());
    }
}
