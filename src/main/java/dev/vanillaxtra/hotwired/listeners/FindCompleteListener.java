package dev.vanillaxtra.hotwired.listeners;

import com.destroystokyo.paper.event.server.AsyncTabCompleteEvent;
import dev.vanillaxtra.hotwired.HotwiredPlugin;
import dev.vanillaxtra.hotwired.features.modrinth.Modrinth;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Searches Modrinth while someone types /hotwired find. The game's menus can't do this, because they only
 * send what was typed once a button is pressed, but it asks for command suggestions on every key.
 */
public final class FindCompleteListener implements Listener {
    private static final Pattern FIND = Pattern.compile("/?(?:hotwired:)?(?:hotwired|hotwire|hw) find (.*)", Pattern.CASE_INSENSITIVE);
    private static final long PAUSE = 200;

    private final HotwiredPlugin hotwired;
    private final Map<UUID, Long> latest = new ConcurrentHashMap<>();

    public FindCompleteListener(HotwiredPlugin hotwired) {
        this.hotwired = hotwired;
    }

    @EventHandler
    public void onTabComplete(AsyncTabCompleteEvent event) {
        Matcher typed = FIND.matcher(event.getBuffer());
        if (!typed.matches() || !(event.getSender() instanceof Player player) || !event.isAsynchronous()) return;
        event.setHandled(true);
        String text = typed.group(1).strip();
        if (!player.hasPermission("hotwired.admin") || !hotwired.settings().modrinth() || text.length() < 2 || text.length() > 60) return;
        long now = System.nanoTime();
        latest.put(player.getUniqueId(), now);
        try {
            // Only ask once typing pauses, so a fast typist is one request and not ten.
            Thread.sleep(PAUSE);
            if (latest.get(player.getUniqueId()) != now) return;
            List<Modrinth.Hit> hits = hotwired.modrinth().suggest(text);
            event.completions(hits.stream().map(hit -> AsyncTabCompleteEvent.Completion.completion(hit.slug(),
                    Component.text(hit.title() + ", " + Modrinth.brief(hit.downloads()) + " downloads\n" + hit.description()))).toList());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IllegalStateException e) {
            // Modrinth is unreachable: no suggestions. Running the command says why.
        } finally {
            latest.remove(player.getUniqueId(), now);
        }
    }
}
