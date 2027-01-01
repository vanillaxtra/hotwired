package dev.vanillaxtra.hotwired;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;

public final class Msg {
    private Msg() {}

    private static final MiniMessage MM = MiniMessage.miniMessage();

    public static Component component(String text, TagResolver... resolvers) {
        return MM.deserialize(text, resolvers);
    }

    public static void send(HotwiredPlugin plugin, CommandSender to, String text, TagResolver... resolvers) {
        to.sendMessage(component(plugin.settings().message("prefix") + "<gray>" + text, resolvers));
    }

    /** A value that must never be parsed as MiniMessage. */
    public static TagResolver value(String key, String value) {
        return Placeholder.unparsed(key, value);
    }
}
