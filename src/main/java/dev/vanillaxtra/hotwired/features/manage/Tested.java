package dev.vanillaxtra.hotwired.features.manage;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** What happened when plugins were really loaded, reloaded and unloaded. Written by tools/sweep/report.py. */
public final class Tested {
    public enum Result { WORKS, MEMORY, ERRORS, RESTART }

    /** Note is a short plain reason, or empty. */
    public record Entry(Result result, String note) {}

    private final Map<String, Entry> byName = new HashMap<>();
    private final Map<String, Entry> bySlug = new HashMap<>();

    public Tested() {
        try (InputStream in = Tested.class.getResourceAsStream("/tested.json")) {
            if (in == null) return;
            JsonObject all = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : all.entrySet()) {
                JsonObject value = e.getValue().getAsJsonObject();
                Entry entry = new Entry(Result.valueOf(value.get("result").getAsString()), value.get("note").getAsString());
                byName.put(e.getKey().toLowerCase(Locale.ROOT), entry);
                if (value.has("slug")) bySlug.put(value.get("slug").getAsString(), entry);
            }
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("tested.json is broken", e);
        }
    }

    /** Null if it was never tested. */
    public Entry plugin(String name) {
        return byName.get(name.toLowerCase(Locale.ROOT));
    }

    /** For a Modrinth project, whose title often differs from the plugin's name. */
    public Entry project(String slug) {
        return bySlug.get(slug);
    }
}
