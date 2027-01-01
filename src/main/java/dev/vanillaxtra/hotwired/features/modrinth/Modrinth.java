package dev.vanillaxtra.hotwired.features.modrinth;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.vanillaxtra.hotwired.HotwiredPlugin;
import dev.vanillaxtra.hotwired.features.manage.Jars;
import org.bukkit.Bukkit;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/** Update checks and downloads. Every network call is off the main thread. */
public final class Modrinth {
    private static final String API = "https://api.modrinth.com/v2";
    private static final List<String> LOADERS = List.of("paper", "spigot", "bukkit", "purpur");

    public static final int PAGE = 10;
    /** What Modrinth accepts; anything else a client sends is dropped. */
    public static final List<String> CATEGORIES = List.of("adventure", "decoration", "economy", "equipment", "food", "game-mechanics",
            "library", "magic", "management", "minigame", "mobs", "optimization", "social", "storage", "technology",
            "transportation", "utility", "worldgen");
    public static final List<String> SORTS = List.of("downloads", "relevance", "follows", "updated", "newest");

    /** Type is release, beta or alpha. */
    public record Release(String id, String version, String type, String date, String url, String fileName, String sha512,
                          String projectId, List<Needed> needs) {}

    /** Every version for this server, newest first, and the id of the installed one if it is known. */
    public record Versions(String projectId, String current, List<Release> releases) {}

    /** A required dependency. Either id can be null. */
    public record Needed(String projectId, String versionId) {}

    public record Query(String text, String category, String sort, int page) {}

    public record Hit(String id, String slug, String title, String author, String description, long downloads, List<String> categories) {}

    public record Results(int total, List<Hit> hits, Map<String, String> installed) {}

    public record Item(String title, Release release) {}

    /** Everything one install brings in, dependencies first. Missing lists what has to be found by hand. */
    public record Plan(List<Item> items, List<String> missing) {}

    private final HotwiredPlugin plugin;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private volatile Map<String, Release> updates = Map.of();
    private final Map<String, List<Hit>> suggestions = new ConcurrentHashMap<>();
    private volatile long checkedAt;
    private final Map<String, String> hashes = new ConcurrentHashMap<>();
    private volatile Known known = new Known(Set.of(), Map.of(), Map.of());

    public Modrinth(HotwiredPlugin plugin) {
        this.plugin = plugin;
    }

    /** Plugin name to newer release, from the last check. */
    public Map<String, Release> updates() {
        return updates;
    }

    /** True if the last check is missing or over half an hour old. */
    public boolean stale() {
        return System.currentTimeMillis() - checkedAt > Duration.ofMinutes(30).toMillis();
    }

    /** 1234567 as 1.2M. */
    public static String brief(long number) {
        if (number < 1_000) return String.valueOf(number);
        return number < 1_000_000 ? number / 1_000 + "K" : String.format(Locale.ROOT, "%.1fM", number / 1_000_000d);
    }

    /** Finds each jar on Modrinth by its file hash, so names never have to be guessed. */
    public void check(BiConsumer<Map<String, Release>, Throwable> done) {
        Map<String, File> jars = Jars.in(Jars.pluginsFolder());
        String minecraft = Bukkit.getMinecraftVersion();
        reply(CompletableFuture.supplyAsync(() -> {
            Map<String, String> nameByHash = new LinkedHashMap<>();
            jars.forEach((name, file) -> nameByHash.put(hash(file.toPath(), "SHA-1"), name));
            JsonObject body = new JsonObject();
            body.add("hashes", new Gson().toJsonTree(nameByHash.keySet()));
            body.addProperty("algorithm", "sha1");
            body.add("loaders", new Gson().toJsonTree(LOADERS));
            body.add("game_versions", new Gson().toJsonTree(List.of(minecraft)));
            JsonObject found = JsonParser.parseString(send(request(API + "/version_files/update")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build())).getAsJsonObject();

            Map<String, Release> newer = new LinkedHashMap<>();
            found.entrySet().forEach(entry -> {
                String name = nameByHash.get(entry.getKey());
                JsonObject version = entry.getValue().getAsJsonObject();
                // The same hash among the files means the installed jar is already this version.
                boolean same = version.getAsJsonArray("files").asList().stream()
                        .anyMatch(f -> f.getAsJsonObject().getAsJsonObject("hashes").get("sha1").getAsString().equals(entry.getKey()));
                if (name != null && !same) newer.put(name, release(version));
            });
            updates = Map.copyOf(newer);
            checkedAt = System.currentTimeMillis();
            return updates;
        }), done);
    }

    /** Plugins that have a version for this server. */
    public void search(Query query, BiConsumer<Results, Throwable> done) {
        String minecraft = Bukkit.getMinecraftVersion();
        reply(CompletableFuture.supplyAsync(() -> searchNow(query, minecraft)), done);
    }

    /** The first hits for something half typed. Blocks, so never on the main thread. */
    public List<Hit> suggest(String text) {
        String key = text.toLowerCase(Locale.ROOT);
        List<Hit> known = suggestions.get(key);
        if (known != null) return known;
        List<Hit> hits = searchNow(new Query(key, "any", "relevance", 0), Bukkit.getMinecraftVersion()).hits();
        if (suggestions.size() > 200) suggestions.clear();
        suggestions.put(key, hits);
        return hits;
    }

    private Results searchNow(Query query, String minecraft) {
        List<List<String>> facets = new ArrayList<>();
        facets.add(List.of("project_type:plugin"));
        facets.add(LOADERS.stream().map(l -> "categories:" + l).toList());
        facets.add(List.of("versions:" + minecraft));
        if (CATEGORIES.contains(query.category())) facets.add(List.of("categories:" + query.category()));
        JsonObject found = get("/search?limit=" + PAGE + "&offset=" + query.page() * PAGE
                + "&index=" + (SORTS.contains(query.sort()) ? query.sort() : SORTS.getFirst())
                + "&query=" + encode(query.text()) + "&facets=" + encode(new Gson().toJson(facets))).getAsJsonObject();
        List<Hit> hits = new ArrayList<>();
        for (JsonElement element : found.getAsJsonArray("hits")) {
            JsonObject hit = element.getAsJsonObject();
            hits.add(new Hit(hit.get("project_id").getAsString(), hit.get("slug").getAsString(), hit.get("title").getAsString(), hit.get("author").getAsString(),
                    hit.get("description").getAsString(), hit.get("downloads").getAsLong(),
                    hit.getAsJsonArray("display_categories").asList().stream().map(JsonElement::getAsString).toList()));
        }
        return new Results(found.get("total_hits").getAsInt(), hits, installed());
    }

    /**
     * Works out the download for a project and for everything it requires that isn't here yet.
     * Version is an id or a number; null picks the newest.
     */
    public void plan(String project, String version, BiConsumer<Plan, Throwable> done) {
        String minecraft = Bukkit.getMinecraftVersion();
        reply(CompletableFuture.supplyAsync(() -> {
            Plan plan = new Plan(new ArrayList<>(), new ArrayList<>());
            collect(new Needed(project, version), minecraft, new HashSet<>(installed().keySet()), plan, true);
            return plan;
        }), done);
    }

    private void collect(Needed needed, String minecraft, Set<String> have, Plan plan, boolean asked) {
        Release release;
        String title = needed.projectId();
        try {
            String id = needed.projectId() != null ? needed.projectId()
                    : get("/version/" + encode(needed.versionId())).getAsJsonObject().get("project_id").getAsString();
            if (!asked && have.contains(id)) return;
            title = get("/project/" + encode(id)).getAsJsonObject().get("title").getAsString();
            // A dependency's pinned version is often outdated, so only what the admin asked for is exact.
            release = pick(releases(id, minecraft), asked ? needed.versionId() : null, minecraft);
        } catch (IllegalStateException e) {
            if (asked) throw e;
            plan.missing().add(title == null ? "an unnamed plugin" : title);
            return;
        }
        // Also ends loops of plugins that require each other.
        if (!have.add(release.projectId()) && !asked) return;
        for (Needed next : release.needs()) collect(next, minecraft, have, plan, false);
        plan.items().add(new Item(title, release));
    }

    /** Modrinth project id to the name of the plugin installed from it. */
    private Map<String, String> installed() {
        Map<String, String> nameByHash = new LinkedHashMap<>();
        Jars.in(Jars.pluginsFolder()).forEach((name, file) -> nameByHash.put(
                hashes.computeIfAbsent(file.getPath() + file.lastModified() + file.length(), k -> hash(file.toPath(), "SHA-1")), name));
        Known last = known;
        if (last.hashes().equals(nameByHash.keySet())) return last.projects();
        JsonObject body = new JsonObject();
        body.add("hashes", new Gson().toJsonTree(nameByHash.keySet()));
        body.addProperty("algorithm", "sha1");
        Map<String, String> projects = new HashMap<>();
        Map<String, String> versions = new HashMap<>();
        JsonParser.parseString(send(request(API + "/version_files").header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build())).getAsJsonObject().entrySet()
                .forEach(e -> {
                    JsonObject version = e.getValue().getAsJsonObject();
                    projects.put(version.get("project_id").getAsString(), nameByHash.get(e.getKey()));
                    versions.put(nameByHash.get(e.getKey()), version.get("id").getAsString());
                });
        known = new Known(Set.copyOf(nameByHash.keySet()), Map.copyOf(projects), Map.copyOf(versions));
        return known.projects();
    }

    /** Projects is project id to plugin name; versions is plugin name to version id. */
    private record Known(Set<String> hashes, Map<String, String> projects, Map<String, String> versions) {}

    public void versions(String project, BiConsumer<Versions, Throwable> done) {
        String minecraft = Bukkit.getMinecraftVersion();
        reply(CompletableFuture.supplyAsync(() -> {
            String name = installed().get(project);
            return new Versions(project, name == null ? null : known.versions().get(name), releases(project, minecraft));
        }), done);
    }

    /** The same for an installed plugin, which has to have come from Modrinth. */
    public void versionsOf(String plugin, BiConsumer<Versions, Throwable> done) {
        String minecraft = Bukkit.getMinecraftVersion();
        reply(CompletableFuture.supplyAsync(() -> {
            String project = installed().entrySet().stream().filter(e -> e.getValue().equals(plugin)).map(Map.Entry::getKey)
                    .findFirst().orElseThrow(() -> new IllegalStateException("this jar didn't come from Modrinth"));
            return new Versions(project, known.versions().get(plugin), releases(project, minecraft));
        }), done);
    }

    /** Call after swapping a jar: what the last check found no longer applies. */
    public void forgetUpdate(String plugin) {
        Map<String, Release> left = new LinkedHashMap<>(updates);
        left.remove(plugin);
        updates = Map.copyOf(left);
    }

    private List<Release> releases(String project, String minecraft) {
        List<Release> out = new ArrayList<>();
        for (JsonElement version : get("/project/" + encode(project) + "/version?loaders=" + encode(new Gson().toJson(LOADERS))
                + "&game_versions=" + encode(new Gson().toJson(List.of(minecraft)))).getAsJsonArray()) {
            try {
                out.add(release(version.getAsJsonObject()));
            } catch (IllegalStateException e) {
                // Not a jar, so not something a server can load.
            }
        }
        return out;
    }

    /** The one asked for, or the newest full release, or the newest of any kind. */
    private static Release pick(List<Release> releases, String version, String minecraft) {
        if (version != null) {
            return releases.stream().filter(r -> r.id().equals(version) || r.version().equalsIgnoreCase(version)).findFirst()
                    .orElseThrow(() -> new IllegalStateException("no version " + version + " for Minecraft " + minecraft));
        }
        return releases.stream().filter(r -> r.type().equals("release")).findFirst().or(() -> releases.stream().findFirst())
                .orElseThrow(() -> new IllegalStateException("no version for Minecraft " + minecraft));
    }

    /** Downloads into the folder and verifies the hash before the file gets a .jar name. */
    public void download(Release release, File folder, BiConsumer<File, Throwable> done) {
        reply(CompletableFuture.supplyAsync(() -> {
            try {
                if (!release.url().startsWith("https://cdn.modrinth.com/")) throw new IOException("unexpected download host");
                Files.createDirectories(folder.toPath());
                Path part = folder.toPath().resolve(release.fileName() + ".part");
                HttpResponse<Path> response = http.send(request(release.url()).GET().build(),
                        HttpResponse.BodyHandlers.ofFile(part));
                if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
                if (!hash(part, "SHA-512").equals(release.sha512())) {
                    Files.delete(part);
                    throw new IOException("downloaded file does not match its checksum");
                }
                return Files.move(part, folder.toPath().resolve(release.fileName()), StandardCopyOption.REPLACE_EXISTING).toFile();
            } catch (IOException e) {
                throw new IllegalStateException(e.getMessage(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("interrupted", e);
            }
        }), done);
    }

    private static Release release(JsonObject version) {
        JsonObject file = version.getAsJsonArray("files").asList().stream().map(JsonElement::getAsJsonObject)
                .filter(f -> f.get("primary").getAsBoolean())
                .findFirst().orElseGet(() -> version.getAsJsonArray("files").get(0).getAsJsonObject());
        // Never let a remote file name escape the target folder.
        String name = new File(file.get("filename").getAsString()).getName();
        if (!name.endsWith(".jar")) throw new IllegalStateException("that project's file is not a plugin jar");
        List<Needed> needs = new ArrayList<>();
        for (JsonElement element : version.getAsJsonArray("dependencies")) {
            JsonObject d = element.getAsJsonObject();
            Needed needed = new Needed(text(d, "project_id"), text(d, "version_id"));
            if ("required".equals(text(d, "dependency_type")) && (needed.projectId() != null || needed.versionId() != null)) needs.add(needed);
        }
        return new Release(version.get("id").getAsString(), version.get("version_number").getAsString(), version.get("version_type").getAsString(),
                version.get("date_published").getAsString().substring(0, 10), file.get("url").getAsString(), name,
                file.getAsJsonObject("hashes").get("sha512").getAsString(), version.get("project_id").getAsString(), needs);
    }

    private JsonElement get(String path) {
        return JsonParser.parseString(send(request(API + path).GET().build()));
    }

    private static String text(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }

    private <T> void reply(CompletableFuture<T> future, BiConsumer<T, Throwable> done) {
        future.whenComplete((value, error) -> {
            if (!plugin.isEnabled()) return;
            Bukkit.getScheduler().runTask(plugin, () ->
                    done.accept(value, error == null ? null : error.getCause() == null ? error : error.getCause()));
        });
    }

    private HttpRequest.Builder request(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60))
                .header("User-Agent", "Hotwired/" + plugin.getDescription().getVersion());
    }

    private String send(HttpRequest request) {
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 404) throw new IllegalStateException("not found on Modrinth");
            if (response.statusCode() != 200) throw new IllegalStateException("Modrinth answered HTTP " + response.statusCode());
            return response.body();
        } catch (IOException e) {
            throw new IllegalStateException("could not reach Modrinth", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted", e);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String hash(Path file, String algorithm) {
        try (var in = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance(algorithm);
            byte[] buffer = new byte[65536];
            for (int read; (read = in.read(buffer)) > 0; ) digest.update(buffer, 0, read);
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException e) {
            throw new IllegalStateException("could not hash " + file.getFileName(), e);
        }
    }
}
