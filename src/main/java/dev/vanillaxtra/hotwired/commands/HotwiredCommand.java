package dev.vanillaxtra.hotwired.commands;

import dev.vanillaxtra.hotwired.HotwiredPlugin;
import dev.vanillaxtra.hotwired.Msg;
import dev.vanillaxtra.hotwired.features.manage.Operations;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Stream;

public final class HotwiredCommand implements TabExecutor {
    private static final List<String> SUBCOMMANDS = List.of("list", "chest", "info", "reload", "enable", "disable",
            "load", "unload", "apply", "check", "update", "undo", "find", "install");

    private static final int FIRST_WITH_DIALOGS = 771;

    private final HotwiredPlugin plugin;

    public HotwiredCommand(HotwiredPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("hotwired.admin")) {
            Msg.send(plugin, sender, plugin.settings().message("no-permission"));
            return true;
        }
        if (args.length == 0) {
            if (sender instanceof Player player) openMenu(player);
            else list(sender);
            return true;
        }
        Operations ops = plugin.operations();
        // RCON stops listening once the command returns, so later replies go to the console.
        boolean[] returned = {false};
        Consumer<String> say = line -> Msg.send(plugin,
                returned[0] && sender instanceof RemoteConsoleCommandSender ? Bukkit.getConsoleSender() : sender,
                "<line>", Msg.value("line", line));
        // Plugin names can contain spaces; Bukkit turns them into underscores.
        String name = String.join("_", Arrays.copyOfRange(args, 1, args.length));

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "list" -> list(sender);
            case "chest" -> {
                if (sender instanceof Player player) plugin.menus().openList(player, 0);
                else list(sender);
            }
            case "check" -> check(sender, say);
            case "reload" -> {
                if (name.isEmpty()) reloadSelf(sender, say);
                else withPlugin(sender, name, p -> {
                    if (p == plugin) reloadSelf(sender, say);
                    else ops.reload(p, say);
                });
            }
            case "info" -> withPlugin(sender, name, p -> ops.describe(p).forEach((key, value) ->
                    Msg.send(plugin, sender, "<key>: <white><value>", Msg.value("key", key), Msg.value("value", value))));
            case "unload" -> withPlugin(sender, name, p -> ops.unload(p, false, say));
            case "disable" -> withPlugin(sender, name, p -> ops.unload(p, true, say));
            case "enable", "load" -> {
                if (name.isEmpty()) usage(sender);
                else ops.load(name, say);
            }
            case "apply" -> {
                if (name.isEmpty()) ops.applyAll(say);
                else withPlugin(sender, name, p -> ops.apply(p, say));
            }
            case "update" -> withPlugin(sender, name, p -> update(p, say));
            case "undo" -> withPlugin(sender, name, p -> ops.undo(p, say));
            case "find" -> {
                String text = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                if (!(sender instanceof Player player) || text.isEmpty()) usage(sender);
                else if (!modrinthOff(say)) plugin.dialogs().find(player, text);
            }
            case "install" -> {
                if (args.length < 2 || args.length > 3) usage(sender);
                else install(args[1], args.length == 3 ? args[2] : null, say);
            }
            default -> usage(sender);
        }
        returned[0] = true;
        return true;
    }

    /** Clients before 1.21.6 have no dialogs; they get the chest menu, as does anyone using /hotwired chest. */
    private void openMenu(Player player) {
        if (player.getProtocolVersion() >= FIRST_WITH_DIALOGS) plugin.dialogs().home(player);
        else plugin.menus().openList(player, 0);
    }

    private void usage(CommandSender sender) {
        Msg.send(plugin, sender, plugin.settings().message("usage"));
    }

    private void withPlugin(CommandSender sender, String name, Consumer<Plugin> action) {
        Plugin found = name.isEmpty() ? null : Stream.of(Bukkit.getPluginManager().getPlugins())
                .filter(p -> p.getName().equalsIgnoreCase(name)).findFirst().orElse(null);
        if (name.isEmpty()) usage(sender);
        else if (found == null) Msg.send(plugin, sender, plugin.settings().message("unknown-plugin"), Msg.value("name", name));
        else action.accept(found);
    }

    private void reloadSelf(CommandSender sender, Consumer<String> say) {
        String error = plugin.reloadAll();
        say.accept(error == null ? "Config reloaded." : "Reload failed: " + error + " Old settings kept.");
    }

    private void list(CommandSender sender) {
        for (Plugin p : Bukkit.getPluginManager().getPlugins()) {
            String color = switch (plugin.operations().risk(p).level()) {
                case SAFE -> "<green>";
                case CAUTION -> "<yellow>";
                case RESTART -> "<red>";
            };
            Msg.send(plugin, sender, color + "<name> <gray><version>", Msg.value("name", p.getName()),
                    Msg.value("version", p.getDescription().getVersion()));
        }
        List<String> off = plugin.operations().notLoaded();
        if (!off.isEmpty()) Msg.send(plugin, sender, "Not loaded: <names>", Msg.value("names", String.join(", ", off)));
    }

    private boolean modrinthOff(Consumer<String> say) {
        if (plugin.settings().modrinth()) return false;
        say.accept("Modrinth is turned off in config.yml.");
        return true;
    }

    private void check(CommandSender sender, Consumer<String> say) {
        if (modrinthOff(say)) return;
        say.accept("Checking Modrinth...");
        plugin.modrinth().check((updates, error) -> {
            if (error != null) say.accept("Check failed: " + error.getMessage() + ".");
            else if (updates.isEmpty()) say.accept("No updates found. Jars that didn't come from Modrinth can't be checked.");
            else updates.forEach((name, release) -> say.accept(name + " -> " + release.version() + "  (/hotwired update " + name + ")"));
        });
    }

    private void update(Plugin target, Consumer<String> say) {
        if (modrinthOff(say)) return;
        say.accept("Updating " + target.getName() + "...");
        plugin.installer().update(target, say, () -> {});
    }

    private void install(String slug, String version, Consumer<String> say) {
        String refusal = plugin.installer().refusal();
        if (refusal != null) {
            say.accept(refusal);
            return;
        }
        say.accept("Looking up " + slug + "...");
        plugin.modrinth().plan(slug, version, (plan, error) -> {
            if (error != null) {
                say.accept("Install failed: " + error.getMessage() + ".");
                return;
            }
            say.accept("Installing " + String.join(", ", plan.items().stream().map(i -> i.title() + " " + i.release().version()).toList()) + "...");
            plugin.installer().install(plan, say, () -> {});
        });
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("hotwired.admin")) return List.of();
        Stream<String> options = Stream.empty();
        if (args.length == 1) {
            options = SUBCOMMANDS.stream();
        } else if (args.length == 2) {
            options = switch (args[0].toLowerCase(Locale.ROOT)) {
                case "info", "reload", "unload", "disable", "apply", "undo" ->
                        Stream.of(Bukkit.getPluginManager().getPlugins()).map(Plugin::getName);
                case "enable", "load" -> plugin.operations().notLoaded().stream();
                case "update" -> plugin.modrinth().updates().keySet().stream();
                default -> Stream.empty();
            };
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.filter(o -> o.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }
}
