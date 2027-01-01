package dev.vanillaxtra.hotwired.listeners;

import com.destroystokyo.paper.event.server.ServerExceptionEvent;
import com.destroystokyo.paper.exception.ServerPluginException;
import dev.vanillaxtra.hotwired.HotwiredPlugin;
import dev.vanillaxtra.hotwired.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.EventPriority;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** For a minute after an update, tells admins about the first error the new version causes, with a way back. */
public final class UpdateWatch implements Listener {
    private static final long TICKS = 20L * 60;

    private final HotwiredPlugin hotwired;
    /** Each plugin that restarted, and the updated one behind it. Errors can arrive on any thread. */
    private final Map<String, String> watched = new ConcurrentHashMap<>();

    public UpdateWatch(HotwiredPlugin hotwired) {
        this.hotwired = hotwired;
    }

    /** Call when an update is in place. Names are everything that restarted with it. */
    public void start(String updated, List<String> names) {
        names.forEach(name -> watched.put(name, updated));
        Bukkit.getScheduler().runTaskLater(hotwired, () -> {
            if (watched.values().removeIf(updated::equals)) {
                hotwired.getLogger().info("No errors in the first minute after updating " + updated + ".");
            }
        }, TICKS);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onException(ServerExceptionEvent event) {
        if (!(event.getException() instanceof ServerPluginException exception)) return;
        Plugin plugin = exception.getResponsiblePlugin();
        String updated = plugin == null ? null : watched.get(plugin.getName());
        // One warning per update: whoever clears it first sends it.
        if (updated == null || !watched.values().removeIf(updated::equals) || !hotwired.isEnabled()) return;
        Throwable cause = exception.getCause() == null ? exception : exception.getCause();
        Bukkit.getScheduler().runTask(hotwired, () -> warn(plugin.getName(), updated, cause));
    }

    private void warn(String name, String updated, Throwable cause) {
        boolean canUndo = hotwired.operations().previous(updated) != null;
        Component undo = canUndo ? Component.text(" [Undo the update]", NamedTextColor.GREEN)
                .hoverEvent(HoverEvent.showText(Component.text("Puts the previous version of " + updated + " back.")))
                .clickEvent(ClickEvent.runCommand("/hotwired undo " + updated)) : Component.empty();
        Component line = Msg.component(hotwired.settings().message("prefix") + "<gold>⚠ <white><name></white> logged an error after the update of <white><updated></white>.",
                Msg.value("name", name), Msg.value("updated", updated))
                .hoverEvent(HoverEvent.showText(Component.text(cause.getClass().getSimpleName() + "\nThe console has the details."))).append(undo);
        Bukkit.getOnlinePlayers().stream().filter(p -> p.hasPermission("hotwired.admin")).forEach(p -> p.sendMessage(line));
        hotwired.getLogger().warning(name + " logged an error within a minute of updating " + updated
                + (canUndo ? ". To go back: /hotwired undo " + updated : "."));
    }
}
