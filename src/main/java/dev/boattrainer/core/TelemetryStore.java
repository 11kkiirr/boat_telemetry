package dev.boattrainer.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** All persisted names are generated UUIDs; display names never become paths. */
public final class TelemetryStore implements AutoCloseable {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path root;
    private final Consumer<String> error;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Boat Telemetry storage");
        thread.setDaemon(true);
        return thread;
    });
    private final List<Track> tracks = new ArrayList<>();
    private final List<Lap> history = new ArrayList<>();
    private final Map<String, Lap> bestLaps = new HashMap<>();
    private Settings settings = new Settings();
    private volatile boolean healthy = true;

    public TelemetryStore(Path root, Consumer<String> error) {
        this.root = root;
        this.error = error;
    }
    private record TrackFile(int schemaVersion, List<Track> tracks) { }
    private record LapFile(int schemaVersion, Lap lap) { }

    public void load() {
        try {
            Files.createDirectories(root.resolve("laps"));
            Files.createDirectories(root.resolve("bests"));
            Files.createDirectories(root.resolve("exports"));
        }
        catch (IOException e) { fail("Cannot create telemetry directory: " + e.getMessage()); return; }
        if (Files.exists(root.resolve("settings.json"))) {
            try {
                Settings read = GSON.fromJson(Files.readString(root.resolve("settings.json")), Settings.class);
                read.validate();
                settings = read;
            } catch (Exception e) { fail("Cannot read settings.json; defaults are active. File preserved."); }
        }
        if (Files.exists(root.resolve("tracks.json"))) {
            try {
                TrackFile file = GSON.fromJson(Files.readString(root.resolve("tracks.json")), TrackFile.class);
                if (file.schemaVersion != 1 || file.tracks == null) throw new IOException("Unsupported schema");
                tracks.addAll(file.tracks);
            } catch (Exception e) { fail("Cannot read tracks.json; original file preserved. Restore it before saving tracks."); }
        }
        try (var files = Files.list(root.resolve("bests"))) {
            for (Path path : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                try {
                    LapFile file = GSON.fromJson(Files.readString(path), LapFile.class);
                    if (file.schemaVersion != 1 || file.lap == null) throw new IOException("Unsupported schema");
                    bestLaps.merge(key(file.lap), file.lap, (a, b) -> a.duration() <= b.duration() ? a : b);
                } catch (Exception e) { error.accept("Skipped unreadable archived best: " + path.getFileName()); }
            }
        } catch (IOException e) { fail("Cannot read archived bests: " + e.getMessage()); }
        try (var files = Files.list(root.resolve("laps"))) {
            // Keep the latest 100 recordings in memory. Older recordings remain on disk.
            List<Path> paths = files.filter(p -> p.toString().endsWith(".json"))
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed()).limit(100).toList();
            for (Path path : paths) {
                try {
                    LapFile file = GSON.fromJson(Files.readString(path), LapFile.class);
                    if (file.schemaVersion != 1 || file.lap == null) throw new IOException("Unsupported schema");
                    history.add(file.lap);
                    bestLaps.merge(key(file.lap), file.lap, (a, b) -> a.duration() <= b.duration() ? a : b);
                } catch (Exception e) { error.accept("Skipped unreadable recording: " + path.getFileName()); }
            }
        } catch (IOException e) { fail("Cannot read lap history: " + e.getMessage()); }
        history.sort(Comparator.comparingLong(Lap::recordedAt).reversed());
    }

    public List<Track> tracks() { return List.copyOf(tracks); }
    public Settings settings() { return settings; }
    public Path root() { return root; }
    public boolean healthy() { return healthy; }
    public List<Lap> laps(Track track) {
        if (track == null) return List.of();
        List<Lap> laps = new ArrayList<>(history.stream()
                .filter(l -> l.trackId().equals(track.id()) && l.revision() == track.revision()).toList());
        Lap best = best(track);
        if (best != null && laps.stream().noneMatch(l -> l.id().equals(best.id()))) laps.add(best);
        return List.copyOf(laps);
    }
    private static String key(Lap lap) { return lap.trackId() + "-r" + lap.revision(); }
    public Lap best(Track track) { return track == null ? null : bestLaps.get(track.id() + "-r" + track.revision()); }
    public void saveTrack(Track track) {
        // Never overwrite a damaged library with an empty in-memory copy.
        if (!healthy) { error.accept("Storage needs attention; track was not saved."); return; }
        tracks.removeIf(t -> t.id().equals(track.id()));
        tracks.add(track);
        String content = GSON.toJson(new TrackFile(1, tracks));
        submit(() -> atomicWrite(root.resolve("tracks.json"), content));
    }
    public void saveSettings() {
        if (!healthy) return;
        String content = GSON.toJson(settings);
        submit(() -> atomicWrite(root.resolve("settings.json"), content));
    }
    public void record(Lap lap) {
        history.addFirst(lap);
        if (history.size() > 100) history.removeLast();
        submit(() -> atomicWrite(root.resolve("laps").resolve(lap.recordedAt() + "-" + lap.id() + ".json"),
                GSON.toJson(new LapFile(1, lap))));
        Lap best = bestLaps.get(key(lap));
        if (best == null || lap.duration() < best.duration()) {
            bestLaps.put(key(lap), lap);
            submit(() -> atomicWrite(root.resolve("bests").resolve(key(lap) + ".json"), GSON.toJson(new LapFile(1, lap))));
        }
    }
    public Path exportCsv(Lap lap) {
        Path output = root.resolve("exports").resolve(lap.id() + ".csv");
        submit(() -> {
            Path temp = output.resolveSibling(output.getFileName() + ".tmp");
            try (BufferedWriter out = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                out.write("time_s,x_m,y_m,z_m,speed_mps,speed_kmh,yaw_deg,drift_deg,yaw_rate_deg_s,left,right,forward,backward,collision,sector\n");
                for (Sample sample : lap.samples()) {
                    int sector = 1;
                    while (sector < lap.splits().size() && sample.time() > lap.splits().get(sector - 1)) sector++;
                    out.write(String.format(Locale.ROOT, "%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.3f,%.3f,%.3f,%b,%b,%b,%b,%b,%d%n",
                            sample.time(), sample.position().x(), sample.position().y(), sample.position().z(),
                            sample.speed(), sample.speed() * 3.6, sample.yaw(), sample.drift(), sample.yawRate(),
                            sample.left(), sample.right(), sample.forward(), sample.backward(), sample.collision(), sector));
                }
            }
            move(temp, output);
        });
        return output;
    }
    private static void atomicWrite(Path path, String content) throws IOException {
        Path temp = path.resolveSibling(path.getFileName() + "." + UUID.randomUUID() + ".tmp");
        try { Files.writeString(temp, content, StandardCharsets.UTF_8); move(temp, path); }
        finally { Files.deleteIfExists(temp); }
    }
    private static void move(Path from, Path to) throws IOException {
        try { Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
        catch (AtomicMoveNotSupportedException e) { Files.move(from, to, StandardCopyOption.REPLACE_EXISTING); }
    }
    private interface IoTask { void run() throws Exception; }
    private void submit(IoTask task) {
        writer.submit(() -> { try { task.run(); } catch (Exception e) { fail("Telemetry save failed: " + e.getMessage()); } });
    }
    private void fail(String message) { healthy = false; error.accept(message); }
    @Override public void close() {
        writer.shutdown();
        try {
            if (!writer.awaitTermination(15, TimeUnit.SECONDS)) error.accept("Telemetry writes have not finished before shutdown.");
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
