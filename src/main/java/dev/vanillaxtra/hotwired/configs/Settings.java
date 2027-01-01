package dev.vanillaxtra.hotwired.configs;

import dev.vanillaxtra.hotwired.HotwiredPlugin;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Everything read from disk, built whole and swapped in one go. */
public record Settings(Set<String> restartOnly, List<String> startTogether, boolean reloadData, boolean leakCheck, boolean stopThreads,
                       boolean autoApply, boolean modrinth, boolean allowInstall, Map<String, String> messages) {

    public static Settings load(HotwiredPlugin plugin) throws IOException, InvalidConfigurationException {
        YamlConfiguration c = read(plugin, "config.yml");
        YamlConfiguration m = read(plugin, "messages.yml");
        Map<String, String> messages = new HashMap<>();
        for (String key : m.getDefaults().getKeys(false)) messages.put(key, m.getString(key));
        return new Settings(
                c.getStringList("restart-only").stream().map(s -> s.toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet()),
                List.copyOf(c.getStringList("start-together")),
                c.getBoolean("reload-data"),
                c.getBoolean("leak-check"),
                c.getBoolean("stop-leftover-threads"),
                c.getBoolean("auto-apply-updates"),
                c.getBoolean("modrinth.enabled"),
                c.getBoolean("modrinth.allow-install"),
                Map.copyOf(messages));
    }

    private static YamlConfiguration read(HotwiredPlugin plugin, String name) throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        File file = new File(plugin.getDataFolder(), name);
        if (file.exists()) yaml.load(file);
        try (InputStream in = plugin.getResource(name)) {
            yaml.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
        }
        return yaml;
    }

    public String message(String key) {
        return messages.getOrDefault(key, key);
    }
}
