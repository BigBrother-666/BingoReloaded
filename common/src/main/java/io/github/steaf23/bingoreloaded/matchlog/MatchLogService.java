package io.github.steaf23.bingoreloaded.matchlog;

import io.github.steaf23.bingoreloaded.data.config.BingoConfigurationData;
import io.github.steaf23.bingoreloaded.data.config.BingoOptions;
import io.github.steaf23.bingoreloaded.gameloop.MatchListener;
import io.github.steaf23.bingoreloaded.gameloop.phase.BingoGame;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** One ordered I/O queue per manager. Queued work must never retain the game or any platform handles. */
public final class MatchLogService implements AutoCloseable {
    private static final Pattern LOG_FILE = Pattern.compile(
            "[0-9]{4}-[0-9]{2}-[0-9]{2}_[0-9]{2}-[0-9]{2}-[0-9]{2}_.+_[a-f0-9]{12}\\.log");
    private final ExecutorService worker = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("BingoReloaded-match-logs").factory());
    private final Path root;
    private final Consumer<String> warn;
    private final Set<Path> active = new HashSet<>();
    private LocalDate lastCleanup;

    public MatchLogService(Path dataFolder, Consumer<String> warn) {
        root = dataFolder.resolve("match-logs");
        this.warn = warn;
    }

    public MatchListener open(BingoConfigurationData config, BingoGame game, String world, int target, int countdown) {
        try {
            if (!config.getOptionValue(BingoOptions.MATCH_LOG_ENABLED)) return MatchListener.NONE;
            var options = MatchLogOptions.read(config, warn);
            var journal = create(world, options, Instant.now());
            var recorder = new MatchRecorder(game, options, journal, warn);
            recorder.created(world, target, countdown);
            return recorder;
        } catch (RuntimeException e) {
            warn.accept("Could not start match log for " + world + ": " + e);
            return MatchListener.NONE;
        }
    }

    BiConsumer<MatchEvent.Time, MatchEvent> create(String world, MatchLogOptions options, Instant now) {
        var date = now.atZone(options.zone());
        String id = UUID.randomUUID().toString().substring(24);
        String stamp = date.format(DateTimeFormatter.ofPattern("uuuu-MM-dd_HH-mm-ss"));
        String safeWorld = world.replaceAll("[^\\p{L}\\p{N}_.-]", "_");
        if (safeWorld.length() > 60) safeWorld = safeWorld.substring(0, 60);
        Path path = root.resolve(date.format(DateTimeFormatter.ofPattern("uuuu/MM")))
                .resolve(stamp + "_" + safeWorld + "_" + id + ".log");
        var file = new TextFile(path);
        var journal = new MatchJournal(id, options, file);
        worker.execute(() -> {
            active.add(path);
            if (options.retentionDays() > 0 && !date.toLocalDate().equals(lastCleanup)) {
                lastCleanup = date.toLocalDate();
                prune(now.minus(options.retentionDays(), ChronoUnit.DAYS));
            }
        });
        return (time, event) -> worker.execute(() -> {
            try {
                if (!file.failed) journal.accept(time, event);
            } catch (IOException | RuntimeException e) {
                file.failed = true;
                warn.accept("Could not write match log " + path + ": " + e);
            } finally {
                if (event instanceof MatchEvent.Ended) active.remove(path);
            }
        });
    }

    private void prune(Instant cutoff) {
        try (var files = Files.find(root, 3, (path, attrs) -> attrs.isRegularFile()
                && attrs.lastModifiedTime().toInstant().isBefore(cutoff)
                && LOG_FILE.matcher(path.getFileName().toString()).matches() && !active.contains(path))) {
            for (Path path : files.toList()) Files.deleteIfExists(path);
        } catch (java.nio.file.NoSuchFileException ignored) {
            // No archive yet on first use.
        } catch (IOException | RuntimeException e) {
            warn.accept("Could not prune match logs: " + e);
        }
    }

    @Override public void close() {
        worker.shutdown();
        try {
            if (!worker.awaitTermination(10, TimeUnit.SECONDS)) warn.accept("Timed out flushing match logs");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            warn.accept("Interrupted while flushing match logs");
        }
    }

    private static final class TextFile implements MatchLogWriter {
        private final Path path;
        private boolean created;
        private boolean failed;

        TextFile(Path path) { this.path = path; }

        @Override public void append(String text) throws IOException {
            if (!created) Files.createDirectories(path.getParent());
            Files.writeString(path, text, created ? StandardOpenOption.APPEND : StandardOpenOption.CREATE_NEW);
            created = true;
        }

        @Override public void discard() throws IOException {
            if (created) Files.deleteIfExists(path);
        }
    }
}
