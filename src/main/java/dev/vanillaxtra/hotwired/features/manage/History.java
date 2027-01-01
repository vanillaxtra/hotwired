package dev.vanillaxtra.hotwired.features.manage;

import dev.vanillaxtra.hotwired.HotwiredPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.logging.Level;
import java.util.stream.Stream;

/** What Hotwired changed, newest first. Kept in history.log so it survives a restart. Main thread only. */
public final class History {
    private static final int KEPT = 15;

    public record Change(LocalDateTime when, String what) {
        public String ago() {
            long minutes = Math.max(0, Duration.between(when, LocalDateTime.now()).toMinutes());
            if (minutes < 1) return "just now";
            if (minutes < 60) return minutes + " min ago";
            if (minutes < 48 * 60) return minutes / 60 + " h ago";
            return minutes / (24 * 60) + " days ago";
        }
    }

    private final HotwiredPlugin hotwired;
    private final Path file;
    private final Deque<Change> changes = new ArrayDeque<>();

    public History(HotwiredPlugin hotwired) {
        this.hotwired = hotwired;
        this.file = hotwired.getDataFolder().toPath().resolve("history.log");
        if (!Files.exists(file)) return;
        try (Stream<String> lines = Files.lines(file)) {
            lines.forEach(line -> {
                int space = line.indexOf(' ');
                if (space < 0) return;
                try {
                    remember(new Change(LocalDateTime.parse(line.substring(0, space)), line.substring(space + 1)));
                } catch (DateTimeParseException e) {
                    // Someone edited the file.
                }
            });
        } catch (IOException | java.io.UncheckedIOException e) {
            hotwired.getLogger().log(Level.WARNING, "Could not read history.log", e);
        }
    }

    public List<Change> recent() {
        return List.copyOf(changes);
    }

    void add(String what) {
        Change change = new Change(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS), what);
        remember(change);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, change.when() + " " + what.replace('\n', ' ') + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            hotwired.getLogger().log(Level.WARNING, "Could not write history.log", e);
        }
    }

    private void remember(Change change) {
        changes.addFirst(change);
        if (changes.size() > KEPT) changes.removeLast();
    }
}
