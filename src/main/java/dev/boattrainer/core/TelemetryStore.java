package dev.boattrainer.core;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Consumer;

/** One portable world/server directory. JSON courses have no world or server identity. */
public final class TelemetryStore implements AutoCloseable {
    record TrackFile(int schemaVersion, Track track) { }
    record LapFile(int schemaVersion, Lap lap) { }
    private static final Comparator<Lap> CHRONOLOGICAL = Comparator.comparingLong(Lap::recordedAt).thenComparing(Lap::id);
    private final Path root;
    private final Consumer<String> error;
    private final StorageWriter writer;
    private final Map<String, Track> tracks = new HashMap<>();
    private final Map<String, Lap> bestLaps = new HashMap<>(), latestLaps = new HashMap<>();
    private final Map<String, Integer> counts = new HashMap<>();
    private final Set<String> seen = new HashSet<>();
    private final PriorityQueue<Lap> recent = new PriorityQueue<>(CHRONOLOGICAL);
    private volatile boolean healthy = true;
    private boolean loaded;

    public TelemetryStore(Path root, Consumer<String> error) {
        this.root = root.toAbsolutePath().normalize(); this.error = error;
        writer = new StorageWriter(this::fail);
    }
    static String key(Lap lap) { return lap.trackId() + "-r" + lap.revision(); }
    static String key(Track track) { return track.id() + "-r" + track.revision(); }
    static Path trackPath(Path root, Track track) { return root.resolve("tracks").resolve(track.id() + ".json"); }
    static Path lapPath(Path root, Lap lap) {
        return root.resolve("laps").resolve(key(lap)).resolve(lap.recordedAt() + "-" + lap.id() + ".json");
    }
    public void load() {
        if (loaded) throw new IllegalStateException("Library already loaded");
        loaded = true;
        try {
            for (String directory : List.of("tracks", "laps", "bests", "exports")) Files.createDirectories(root.resolve(directory));
        } catch (IOException e) { fail("Cannot create telemetry directory: " + e.getMessage()); return; }
        try (var files = Files.list(root.resolve("tracks"))) {
            for (Path path : files.filter(TelemetryStore::jsonFile).toList()) {
                try {
                    TrackFile file = StorageFiles.JSON.fromJson(Files.readString(path), TrackFile.class);
                    if (file.schemaVersion() != 2 || file.track() == null || !path.equals(trackPath(root, file.track())))
                        throw new IOException("Invalid course file or schema");
                    tracks.put(file.track().id(), file.track());
                } catch (Exception e) { fail("Cannot read course; original file preserved: " + path.getFileName()); }
            }
        } catch (IOException e) { fail("Cannot read courses: " + e.getMessage()); }
        // Index every valid recording, even beyond the viewer limit. Keep telemetry only for the
        // latest 100 laps and each layout's best/latest. The client runs this scan off the render thread.
        loadLaps(root.resolve("laps"), 2, false);
        loadLaps(root.resolve("bests"), 1, true);
    }
    private static boolean jsonFile(Path path) {
        return Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS) && path.getFileName().toString().endsWith(".json");
    }
    private void loadLaps(Path directory, int depth, boolean recordCache) {
        try (var files = Files.walk(directory, depth)) {
            for (Path path : files.filter(TelemetryStore::jsonFile).toList()) {
                try {
                    LapFile file = StorageFiles.JSON.fromJson(Files.readString(path), LapFile.class);
                    if (file.schemaVersion() != 1 || file.lap() == null) throw new IOException("Invalid recording schema");
                    validate(file.lap());
                    index(file.lap());
                } catch (Exception e) {
                    error.accept((recordCache ? "Skipped unreadable archived best: " : "Skipped unreadable recording: ") + path.getFileName());
                }
            }
        } catch (IOException e) { fail((recordCache ? "Cannot read archived bests: " : "Cannot read lap history: ") + e.getMessage()); }
    }
    private void validate(Lap lap) {
        Track track = tracks.get(lap.trackId());
        if (track != null && track.revision() == lap.revision() && track.sectorCount() != lap.splits().size())
            throw new IllegalArgumentException("Recording sectors do not match course revision");
    }
    private boolean index(Lap lap) {
        if (!seen.add(lap.id())) return false;
        String key = key(lap);
        counts.merge(key, 1, Integer::sum);
        bestLaps.merge(key, lap, (a, b) -> a.duration() <= b.duration() ? a : b);
        latestLaps.merge(key, lap, (a, b) -> CHRONOLOGICAL.compare(a, b) >= 0 ? a : b);
        recent.add(lap);
        if (recent.size() > 100) recent.remove();
        return true;
    }
    public List<Track> tracks() {
        return tracks.values().stream().sorted(Comparator.comparing(Track::name).thenComparing(Track::id)).toList();
    }
    public Path root() { return root; }
    public boolean healthy() { return healthy; }
    public List<Lap> laps(Track track) {
        if (track == null) return List.of();
        List<Lap> laps = new ArrayList<>(recent.stream().filter(l -> key(l).equals(key(track))).toList());
        for (Lap lap : new Lap[] {best(track), latest(track)})
            if (lap != null && laps.stream().noneMatch(l -> l.id().equals(lap.id()))) laps.add(lap);
        laps.sort(CHRONOLOGICAL.reversed());
        return List.copyOf(laps);
    }
    public Lap best(Track track) { return track == null ? null : bestLaps.get(key(track)); }
    public Lap latest(Track track) { return track == null ? null : latestLaps.get(key(track)); }
    public int lapCount(Track track) { return track == null ? 0 : counts.getOrDefault(key(track), 0); }
    public void saveTrack(Track track) {
        if (!healthy) { error.accept("Storage needs attention; track was not saved."); return; }
        tracks.put(track.id(), track);
        String content = StorageFiles.JSON.toJson(new TrackFile(2, track));
        writer.submit(() -> StorageFiles.write(trackPath(root, track), content));
    }
    public void record(Lap lap) {
        validate(lap);
        if (!index(lap)) return;
        String content = StorageFiles.JSON.toJson(new LapFile(1, lap));
        writer.submit(() -> StorageFiles.write(lapPath(root, lap), content));
        if (bestLaps.get(key(lap)) == lap)
            writer.submit(() -> StorageFiles.write(root.resolve("bests").resolve(key(lap) + ".json"), content));
    }
    public Path exportCsv(Lap lap) {
        Path output = root.resolve("exports").resolve(lap.id() + ".csv");
        writer.submit(() -> {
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
            StorageFiles.replace(temp, output);
        });
        return output;
    }
    private void fail(String message) { healthy = false; error.accept(message); }
    @Override public void close() { writer.close(); }
}
