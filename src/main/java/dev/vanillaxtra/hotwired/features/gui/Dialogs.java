package dev.vanillaxtra.hotwired.features.gui;

import dev.vanillaxtra.hotwired.HotwiredPlugin;
import dev.vanillaxtra.hotwired.Msg;
import dev.vanillaxtra.hotwired.features.manage.History;
import dev.vanillaxtra.hotwired.features.manage.Jars;
import dev.vanillaxtra.hotwired.features.manage.Risk;
import dev.vanillaxtra.hotwired.features.modrinth.Modrinth;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The main menu, made of the game's own dialog screens. Every button calls back to the server, where the
 * permission and the plugin are looked up again: what the screen showed may be out of date.
 */
public final class Dialogs {
    private static final int PAGE = 16;
    private static final int WIDTH = 150; // Two columns still fit at GUI scale 3.
    private static final int TEXT_WIDTH = 300;
    private static final int QUERY_LENGTH = 60;
    private static final int NAME_LENGTH = 20; // What fits on a button beside its icon.
    private static final Modrinth.Query START = new Modrinth.Query("", "any", Modrinth.SORTS.getFirst(), 0);

    private final HotwiredPlugin hotwired;
    /** Counts screens that wait for something, so a cancelled one doesn't pop up later. */
    private final Map<UUID, Integer> waiting = new HashMap<>();

    public Dialogs(HotwiredPlugin hotwired) {
        this.hotwired = hotwired;
    }

    // --- screens ---

    public void home(Player player) {
        int ticket = waiting.merge(player.getUniqueId(), 1, Integer::sum);
        boolean look = hotwired.settings().modrinth() && hotwired.modrinth().stale();
        home(player, look ? "<#d8d8d8>Looking for updates…" : null);
        if (!look) return;
        // Fills in the count once it is known, unless they moved on.
        hotwired.modrinth().check((found, error) -> {
            if (stillWaiting(player, ticket)) home(player, error == null ? null : "<#d8d8d8>Couldn't reach Modrinth to look for updates.");
        });
    }

    private void home(Player player, String updateLine) {
        long running = Arrays.stream(Bukkit.getPluginManager().getPlugins()).filter(Plugin::isEnabled).count();
        int off = hotwired.operations().notLoaded().size();
        int updates = hotwired.modrinth().updates().size();
        List<DialogBody> body = new ArrayList<>();
        body.add(text("<white>" + running + "</white> <#d8d8d8>plugins running" + (off > 0 ? ", <white>" + off + "</white> off" : "")));
        if (updateLine != null) body.add(text(updateLine));
        else if (hotwired.settings().modrinth()) body.add(text(updates == 0 ? "<green>✔ Everything from Modrinth is up to date"
                : "<aqua>⬆ " + updates + (updates == 1 ? " update" : " updates") + " available"));
        List<History.Change> changes = hotwired.history().recent();
        if (!changes.isEmpty()) {
            body.add(text("<#d8d8d8>Last change: <#d8d8d8><what></#d8d8d8>, " + changes.getFirst().ago(), Msg.value("what", changes.getFirst().what())));
        }

        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(button(Look.sprite(Material.CHEST_MINECART) + "<green>My plugins", "Reload, update or turn off what's running.", p -> installed(p, 0)));
        if (hotwired.settings().modrinth()) {
            buttons.add(button(Look.sprite(Material.SPYGLASS) + "<aqua>Get plugins", "Find new ones on Modrinth and install them.", p -> browse(p, START)));
            buttons.add(button(Look.sprite(Material.EXPERIENCE_BOTTLE) + "<yellow>Updates" + (updates > 0 ? " (" + updates + ")" : ""),
                    "Looks up every installed jar on Modrinth.", this::updates));
        }
        if (!changes.isEmpty()) buttons.add(button(Look.sprite(Material.WRITABLE_BOOK) + "<white>History", "What changed, newest first.", this::history));
        int jars = Jars.in(Jars.updateFolder()).size();
        if (jars > 0) {
            buttons.add(button(Look.sprite(Material.HOPPER) + "<gold>Apply " + jars + " waiting", "Jars you put in plugins/update/.", p ->
                    work(p, "Applying updates", this::home, (say, done) -> {
                        hotwired.operations().applyAll(say);
                        done.run();
                    })));
        }
        show(player, "Hotwired", body, List.of(), buttons, null);
    }

    private void history(Player player) {
        show(player, "History", hotwired.history().recent().stream().map(change ->
                text("<white><what></white> <#d8d8d8>" + change.ago(), Msg.value("what", change.what()))).toList(), List.of(), List.of(), this::home);
    }

    private void installed(Player player, int page) {
        List<Plugin> plugins = Arrays.stream(Bukkit.getPluginManager().getPlugins())
                .sorted(Comparator.comparing(Plugin::getName, String.CASE_INSENSITIVE_ORDER)).toList();
        List<String> off = hotwired.operations().notLoaded();
        int total = plugins.size() + off.size();
        int current = Math.clamp(page, 0, Math.max(0, (total - 1) / PAGE));
        List<ActionButton> buttons = new ArrayList<>();
        for (int i = current * PAGE; i < Math.min(total, (current + 1) * PAGE); i++) {
            if (i < plugins.size()) {
                Plugin plugin = plugins.get(i);
                Look.Verdict verdict = verdict(plugin);
                String mark = hotwired.modrinth().updates().containsKey(plugin.getName()) ? " <aqua>⬆" : "";
                buttons.add(button(icon(plugin) + verdict.color() + "<name>" + mark, verdict.text(), p -> plugin(p, plugin.getName()),
                        Msg.value("name", shorten(plugin.getName(), NAME_LENGTH))));
            } else {
                String name = off.get(i - plugins.size());
                buttons.add(button("<#d8d8d8><name> (off)", "Not loaded. Click to load it.", p ->
                        work(p, "Loading " + name, q -> installed(q, current), (say, done) -> hotwired.operations().load(name, say, done)),
                        Msg.value("name", shorten(name, NAME_LENGTH))));
            }
        }
        pages(buttons, current, total, PAGE, this::installed);
        show(player, "My plugins", List.of(text("<green>Live</green> | <yellow>May log errors</yellow> | <red>Restart</red> | <white>Not tested")), List.of(), buttons, this::home);
    }

    private void plugin(Player player, String name) {
        Plugin target = Bukkit.getPluginManager().getPlugin(name);
        if (target == null) {
            installed(player, 0);
            return;
        }
        Risk risk = hotwired.operations().risk(target);
        List<DialogBody> body = new ArrayList<>();
        String description = target.getPluginMeta().getDescription();
        body.add(picture(Look.guess(name, description), "<#d8d8d8>Version <white><version></white>\n" + (description == null ? "" : "<text>"),
                Msg.value("version", target.getPluginMeta().getVersion()), Msg.value("text", String.valueOf(description))));
        body.add(text(verdict(target)));

        List<ActionButton> buttons = new ArrayList<>();
        Consumer<Player> back = p -> plugin(p, name);
        Modrinth.Release update = hotwired.modrinth().updates().get(name);
        if (target != hotwired && risk.level() != Risk.Level.RESTART) {
            buttons.add(button(Look.sprite(Material.REDSTONE) + "<green>Reload", "Stops it and starts it again.", p -> confirm(p, "Reload " + name + "?", name, hotwired.operations()::reloadsWith, back,
                    (say, done) -> now(name, done, t -> hotwired.operations().reload(t, say)))));
            if (update != null) {
                buttons.add(button(Look.sprite(Material.EXPERIENCE_BOTTLE) + "<aqua>Update to <version>", "The old jar is kept, and put back if the new one fails.",
                        p -> confirm(p, "Update " + name + "?", name, hotwired.operations()::reloadsWith, back, (say, done) -> {
                            Plugin t = Bukkit.getPluginManager().getPlugin(name);
                            if (t == null) done.run();
                            else hotwired.installer().update(t, say, done);
                        }), Msg.value("version", shorten(update.version(), 12))));
            }
            if (hotwired.settings().modrinth()) {
                buttons.add(button(Look.sprite(Material.BOOK) + "<aqua>Change version", "Move to a newer or older one from Modrinth.", p -> versionsOf(p, name)));
            }
            File previous = hotwired.operations().previous(name);
            if (previous != null) {
                String version = shorten(String.valueOf(Jars.versionOf(previous)), 12);
                buttons.add(button(Look.sprite(Material.ENDER_PEARL) + "<gold>Back to <version>", "The version you had before the last change.", p ->
                        confirm(p, "Put " + name + " back to " + version + "?", name, hotwired.operations()::reloadsWith, back,
                                (say, done) -> now(name, done, t -> hotwired.operations().undo(t, say))), Msg.value("version", version)));
            }
            buttons.add(button(Look.sprite(Material.STRING) + "<yellow>Stop until restart", "Comes back at the next restart.", p -> confirm(p, "Stop " + name + "?", name, hotwired.operations()::dependentsOf,
                    q -> installed(q, 0), (say, done) -> now(name, done, t -> hotwired.operations().unload(t, false, say)))));
            buttons.add(button(Look.sprite(Material.BARRIER) + "<red>Turn off", "Stays off after a restart too.", p -> confirm(p, "Turn off " + name + "?", name, hotwired.operations()::dependentsOf,
                    q -> installed(q, 0), (say, done) -> now(name, done, t -> hotwired.operations().unload(t, true, say)))));
        }
        show(player, name, body, List.of(), buttons, p -> installed(p, 0));
    }

    private void confirm(Player player, String question, String name, Function<Plugin, List<Plugin>> affects,
                         Consumer<Player> after, Work work) {
        Plugin target = Bukkit.getPluginManager().getPlugin(name);
        if (target == null) {
            installed(player, 0);
            return;
        }
        List<DialogBody> body = new ArrayList<>();
        List<String> affected = affects.apply(target).stream().map(Plugin::getName).toList();
        if (!affected.isEmpty()) body.add(text("<#d8d8d8>Also affects <white><names>", Msg.value("names", String.join(", ", affected))));
        body.add(text(verdict(target)));
        show(player, question, body, List.of(), List.of(button("<green>Yes", null, p -> work(p, question, after, work))),
                p -> plugin(p, name));
    }

    private void updates(Player player) {
        int ticket = wait(player, "Checking Modrinth…", this::home);
        hotwired.modrinth().check((found, error) -> {
            if (!stillWaiting(player, ticket)) return;
            if (error != null) {
                result(player, "Check failed", List.of(error.getMessage() + "."), this::home);
                return;
            }
            List<ActionButton> buttons = new ArrayList<>();
            found.keySet().stream().sorted(String.CASE_INSENSITIVE_ORDER).limit(40).forEach(name -> buttons.add(
                    button(icon(name) + "<aqua><name>", "Version " + found.get(name).version(), p -> plugin(p, name), Msg.value("name", shorten(name, NAME_LENGTH)))));
            show(player, "Updates", List.of(text(found.isEmpty()
                    ? "<#d8d8d8>No updates found. Jars that didn't come from Modrinth can't be checked."
                    : "<#d8d8d8>Pick one to update it.")), List.of(), buttons, this::home);
        });
    }

    private void browse(Player player, Modrinth.Query query) {
        int ticket = wait(player, "Searching Modrinth…", this::home);
        hotwired.modrinth().search(query, (results, error) -> {
            if (!stillWaiting(player, ticket)) return;
            if (error != null) result(player, "Search failed", List.of(error.getMessage() + "."), this::home);
            else results(player, query, results);
        });
    }

    /** What someone typed after /hotwired find: a name from the suggestions opens that plugin. */
    public void find(Player player, String text) {
        Modrinth.Query query = new Modrinth.Query(shorten(text, QUERY_LENGTH), "any", "relevance", 0);
        int ticket = wait(player, "Searching Modrinth…", this::home);
        hotwired.modrinth().search(query, (results, error) -> {
            if (!stillWaiting(player, ticket)) return;
            if (error != null) {
                result(player, "Search failed", List.of(error.getMessage() + "."), this::home);
                return;
            }
            results.hits().stream().filter(hit -> hit.slug().equalsIgnoreCase(text)).findFirst().ifPresentOrElse(
                    hit -> project(player, hit, query, results.installed().get(hit.id())), () -> results(player, query, results));
        });
    }

    private void results(Player player, Modrinth.Query query, Modrinth.Results results) {
        List<ActionButton> buttons = new ArrayList<>();
        Look.Kind kind = Look.KINDS.get(query.category());
        buttons.add(button(Look.sprite(Material.SPYGLASS) + "<green>Search", "Or type /hw find to search as you type.",
                (p, view) -> browse(p, new Modrinth.Query(typed(view), query.category(), typed(view).isEmpty() ? query.sort() : "relevance", 0))));
        buttons.add(button((kind == null ? Look.sprite(Material.ITEM_FRAME) + "<yellow>Categories" : Look.sprite(kind.icon()) + "<yellow>" + kind.label()),
                "Pick what kind of plugin to show.", (p, view) -> categories(p, query, typed(view))));
        for (Modrinth.Hit hit : results.hits()) {
            String here = results.installed().get(hit.id());
            Look.Verdict verdict = Look.verdict(hotwired.tested().project(hit.slug()), null);
            buttons.add(button(Look.sprite(Look.icon(hit.categories())) + (here == null ? "<white>" : "<green>✔ ") + "<title> <#9fd8ff>" + Modrinth.brief(hit.downloads()),
                    (here == null ? "" : "Already installed.\n") + hit.description() + (verdict == null ? "" : "\n" + verdict.text()),
                    p -> project(p, hit, query, here), Msg.value("title", shorten(hit.title(), here == null ? 16 : 14))));
        }
        pages(buttons, query.page(), results.total(), Modrinth.PAGE, (p, page) ->
                browse(p, new Modrinth.Query(query.text(), query.category(), query.sort(), page)));
        boolean filtered = !query.text().isEmpty() || kind != null;
        if (filtered) buttons.add(button("<#d8d8d8>Show everything", null, p -> browse(p, START)));

        String heading = results.total() == 0 ? "<red>Nothing found for this version. Search again:"
                : "<#d8d8d8>Search by name. " + (filtered ? "<total> found" : "Most popular") + ", page " + (query.page() + 1);
        show(player, "Get plugins", List.of(),
                List.of(DialogInput.text("query", Msg.component(heading, Msg.value("total", count(results.total())))).initial(query.text())
                        .maxLength(QUERY_LENGTH).width(TEXT_WIDTH).build()), buttons, this::home);
    }

    private void categories(Player player, Modrinth.Query query, String text) {
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(button(Look.sprite(Material.ITEM_FRAME) + "<white>Everything", null, p -> browse(p, new Modrinth.Query(text, "any", query.sort(), 0))));
        Look.KINDS.forEach((id, kind) -> buttons.add(button(Look.sprite(kind.icon()) + (id.equals(query.category()) ? "<green>" : "<white>") + kind.label(),
                null, p -> browse(p, new Modrinth.Query(text, id, query.sort(), 0)))));
        show(player, "Categories", List.of(), List.of(), buttons, p -> browse(p, query));
    }

    private void project(Player player, Modrinth.Hit hit, Modrinth.Query query, String installedAs) {
        Consumer<Player> back = p -> browse(p, query);
        List<DialogBody> body = new ArrayList<>(List.of(picture(Look.icon(hit.categories()), "<white><text>", Msg.value("text", hit.description())),
                text("<#d8d8d8>By <white><author></white>, <white><downloads></white> downloads\n<aqua><u><click:open_url:'https://modrinth.com/plugin/" + hit.id().replaceAll("[^A-Za-z0-9_-]", "")
                        + "'>Open its Modrinth page</click>", Msg.value("author", hit.author()),
                        Msg.value("downloads", count(hit.downloads())))));
        Look.Verdict verdict = Look.verdict(hotwired.tested().project(hit.slug()), null);
        if (verdict != null) body.add(text(verdict));
        if (installedAs != null) {
            show(player, hit.title(), body, List.of(),
                    List.of(button(Look.sprite(Material.CHEST_MINECART) + "<green>Manage it", "It's already installed.", p -> plugin(p, installedAs))), back);
        } else {
            review(player, hit.title(), hit.id(), null, null, body, back);
        }
    }

    /** What picking a version brings in, with the button that does it. InstalledAs is null for a new plugin. */
    private void review(Player player, String title, String project, String version, String installedAs, List<DialogBody> top, Consumer<Player> back) {
        int ticket = wait(player, "Looking up " + title + "…", back);
        hotwired.modrinth().plan(project, version, (plan, error) -> {
            if (!stillWaiting(player, ticket)) return;
            if (error != null) {
                result(player, title, List.of(error.getMessage() + "."), back);
                return;
            }
            Modrinth.Release chosen = plan.items().getLast().release();
            List<DialogBody> body = new ArrayList<>(top);
            List<String> needed = plan.items().subList(0, plan.items().size() - 1).stream()
                    .map(i -> i.title() + " " + i.release().version()).toList();
            body.add(text("<#d8d8d8>Version <white><version></white> (<type>, <date>)" + (needed.isEmpty() ? "" : "\nAlso installs <white><items>"),
                    Msg.value("version", chosen.version()), Msg.value("type", chosen.type()), Msg.value("date", chosen.date()),
                    Msg.value("items", String.join(", ", needed))));
            if (!plan.missing().isEmpty()) {
                body.add(text("<red>Also needs <items>, which has no version here on Modrinth.",
                        Msg.value("items", String.join(", ", plan.missing()))));
            }
            body.add(text(installedAs == null ? "<gold>⚠ Only install plugins you trust."
                    : "<gold>⚠ Going back to an older version? It may not read data the newer one saved."));
            List<ActionButton> buttons = new ArrayList<>();
            buttons.add(installedAs == null
                    ? button(Look.sprite(Material.EMERALD) + "<green>Install" + (needed.isEmpty() ? "" : " all " + plan.items().size()), "Downloads, checks and loads it now.",
                            p -> work(p, "Installing " + title, back, (say, done) -> hotwired.installer().install(plan, say, done)))
                    : button(Look.sprite(Material.EMERALD) + "<green>Switch to it", "The old jar is kept, and put back if this one fails.", p ->
                            work(p, "Switching " + title + " to " + chosen.version(), q -> plugin(q, installedAs),
                                    (say, done) -> hotwired.installer().change(installedAs, plan, say, done))));
            buttons.add(button(Look.sprite(Material.BOOK) + "<aqua>Choose version", "Every version for this server.", p -> {
                int second = wait(p, "Looking up versions…", back);
                hotwired.modrinth().versions(project, (found, failed) -> {
                    if (!stillWaiting(p, second)) return;
                    if (failed != null) result(p, title, List.of(failed.getMessage() + "."), back);
                    else versions(p, title, found, installedAs, top, back, 0);
                });
            }));
            show(player, title, body, List.of(), buttons, back);
        });
    }

    private void versionsOf(Player player, String name) {
        Consumer<Player> back = p -> plugin(p, name);
        int ticket = wait(player, "Looking up versions…", back);
        hotwired.modrinth().versionsOf(name, (found, error) -> {
            if (!stillWaiting(player, ticket)) return;
            if (error != null) result(player, name, List.of(error.getMessage() + "."), back);
            else versions(player, name, found, name, List.of(), back, 0);
        });
    }

    private void versions(Player player, String title, Modrinth.Versions found, String installedAs, List<DialogBody> top, Consumer<Player> back, int page) {
        List<ActionButton> buttons = new ArrayList<>();
        List<Modrinth.Release> releases = found.releases();
        for (Modrinth.Release release : releases.subList(Math.min(page * PAGE, releases.size()), Math.min((page + 1) * PAGE, releases.size()))) {
            boolean current = release.id().equals(found.current());
            String color = current ? "<green>✔ " : release.type().equals("release") ? "<white>" : "<yellow>";
            buttons.add(button(color + "<version>", (current ? "Installed now\n" : "") + release.type() + ", " + release.date(), p -> {
                if (current) versions(p, title, found, installedAs, top, back, page);
                else review(p, title, found.projectId(), release.id(), installedAs, top, back);
            }, Msg.value("version", shorten(release.version(), 24))));
        }
        pages(buttons, page, releases.size(), PAGE, (p, next) -> versions(p, title, found, installedAs, top, back, next));
        show(player, title + " versions", List.of(text(releases.isEmpty() ? "<red>No versions for Minecraft " + Bukkit.getMinecraftVersion() + "."
                : "<#d8d8d8>Newest first. <white>Release</white> <#d8d8d8>|</#d8d8d8> <yellow>Beta or alpha</yellow>")), List.of(), buttons, back);
    }

    // --- running things ---

    private interface Work {
        void start(Consumer<String> say, Runnable done);
    }

    /** Shows a waiting screen, then what was said. Anything said after that goes to chat. */
    private void work(Player player, String title, Consumer<Player> after, Work work) {
        hotwired.getLogger().info(player.getName() + " used the menu: " + title);
        int ticket = wait(player, title + "…", null);
        List<String> lines = new ArrayList<>();
        boolean[] shown = {false};
        // A tick later, so the waiting screen is sent before the server is busy.
        Bukkit.getScheduler().runTaskLater(hotwired, () -> work.start(line -> {
            if (shown[0]) Msg.send(hotwired, player, "<line>", Msg.value("line", line));
            else lines.add(line);
        }, () -> {
            shown[0] = true;
            if (!stillWaiting(player, ticket)) return;
            player.playSound(player.getLocation(), Sound.BLOCK_SMITHING_TABLE_USE, 0.7f, 1f);
            result(player, title, lines.isEmpty() ? List.of("Nothing to do.") : lines, after);
        }), 2L);
    }

    private void now(String name, Runnable done, Consumer<Plugin> action) {
        Plugin target = Bukkit.getPluginManager().getPlugin(name);
        try {
            if (target != null) action.accept(target);
        } finally {
            done.run();
        }
    }

    private void result(Player player, String title, List<String> lines, Consumer<Player> after) {
        show(player, title, lines.stream().map(line -> text("<white><line>", Msg.value("line", line))).toList(),
                List.of(), List.of(button("<green>OK", null, after)), null);
    }

    private int wait(Player player, String title, Consumer<Player> cancel) {
        int ticket = waiting.merge(player.getUniqueId(), 1, Integer::sum);
        ActionButton button = cancel == null ? button("<#d8d8d8>Hide", "It carries on; the result won't pop up.", p -> {
            waiting.merge(p.getUniqueId(), 1, Integer::sum);
            p.closeDialog();
        }) : button("<#d8d8d8>Cancel", null, p -> {
            waiting.merge(p.getUniqueId(), 1, Integer::sum);
            cancel.accept(p);
        });
        open(player, title, false, List.of(), List.of(), List.of(button), null);
        return ticket;
    }

    private boolean stillWaiting(Player player, int ticket) {
        return player.isOnline() && waiting.getOrDefault(player.getUniqueId(), 0) == ticket;
    }

    public void forget(UUID player) {
        waiting.remove(player);
    }

    // --- pieces ---

    private void show(Player player, String title, List<DialogBody> body, List<DialogInput> inputs, List<ActionButton> buttons, Consumer<Player> back) {
        open(player, title, true, body, inputs, buttons, back);
    }

    private void open(Player player, String title, boolean escape, List<DialogBody> body, List<DialogInput> inputs,
                      List<ActionButton> buttons, Consumer<Player> back) {
        ActionButton exit = back != null ? button("<#d8d8d8>Back", null, back)
                : escape ? button("<#d8d8d8>Close", null, Player::closeDialog) : null;
        // An empty button list throws, so a screen with nothing else to press gets its exit as the one button.
        List<ActionButton> all = buttons.isEmpty() ? List.of(exit) : buttons;
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(title)).canCloseWithEscape(escape).pause(false)
                        // Stay until the next screen replaces it, so the game doesn't flash in between.
                        .afterAction(DialogBase.DialogAfterAction.NONE).body(body).inputs(inputs).build())
                .type(DialogType.multiAction(all).columns(all.size() == 1 ? 1 : 2).exitAction(buttons.isEmpty() ? null : exit).build())));
    }

    private ActionButton button(String label, String tooltip, Consumer<Player> click, TagResolver... values) {
        return button(label, tooltip, (player, view) -> click.accept(player), values);
    }

    private ActionButton button(String label, String tooltip, BiConsumer<Player, DialogResponseView> click, TagResolver... values) {
        return ActionButton.builder(Msg.component(label, values)).width(WIDTH)
                .tooltip(tooltip == null ? null : Component.text(tooltip))
                .action(DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player player) || !hotwired.isEnabled()) return;
                    if (player.hasPermission("hotwired.admin")) click.accept(player, view);
                    else player.closeDialog();
                }, ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(30)).build())).build();
    }

    private void pages(List<ActionButton> buttons, int page, int total, int size, BiConsumer<Player, Integer> open) {
        if (page > 0) buttons.add(button("<white>« Previous page", null, p -> open.accept(p, page - 1)));
        if ((page + 1) * size < total) buttons.add(button("<white>Next page »", null, p -> open.accept(p, page + 1)));
    }

    /** A changed client can send anything. */
    private static String typed(DialogResponseView view) {
        String text = view == null ? null : view.getText("query");
        return text == null ? "" : shorten(text.strip(), QUERY_LENGTH);
    }

    private Look.Verdict verdict(Plugin plugin) {
        return Look.verdict(hotwired.tested().plugin(plugin.getName()), hotwired.operations().risk(plugin));
    }

    private static String icon(Plugin plugin) {
        return Look.sprite(Look.guess(plugin.getName(), plugin.getPluginMeta().getDescription()));
    }

    private static String icon(String name) {
        Plugin plugin = Bukkit.getPluginManager().getPlugin(name);
        return plugin == null ? Look.sprite(Material.PAPER) : icon(plugin);
    }

    /** The item with text beside it. */
    private static DialogBody picture(Material item, String line, TagResolver... values) {
        return DialogBody.item(new ItemStack(item)).showTooltip(false).showDecorations(false)
                .description(DialogBody.plainMessage(Msg.component(line, values), TEXT_WIDTH - 40)).build();
    }

    /** The sentence, with the technical reasons shown when pointing at it. */
    private static DialogBody text(Look.Verdict verdict) {
        Component line = Msg.component(verdict.color() + "<text>", Msg.value("text", verdict.text()));
        if (!verdict.details().isEmpty()) {
            line = line.append(Msg.component(" <#d8d8d8><u>Why?")).hoverEvent(HoverEvent.showText(Component.text(verdict.details())));
        }
        return DialogBody.plainMessage(line, TEXT_WIDTH);
    }

    private static DialogBody text(String line, TagResolver... values) {
        return DialogBody.plainMessage(Msg.component(line, values), TEXT_WIDTH);
    }

    private static String shorten(String value, int length) {
        return value.length() <= length ? value : value.substring(0, length - 1) + "…";
    }

    private static String count(long number) {
        return String.format(Locale.ROOT, "%,d", number);
    }
}
