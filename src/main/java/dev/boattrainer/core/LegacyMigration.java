package dev.boattrainer.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Read-only access to the old global library. Only the matching world's courses are imported. */
public final class LegacyMigration {
    private LegacyMigration() { }
    private record LegacyTrack(String id, String name, String world, String dimension, int revision,
                               Gate start, List<Gate> sectors, Gate finish) {
        Track portable() { return new Track(id, name, dimension, revision, start, sectors, finish); }
    }
    private record LegacyLibrary(int schemaVersion, List<LegacyTrack> tracks) { }
    public static void migrate(Path legacyRoot, Path destination, String legacyWorld, Consumer<String> error) {
        Path marker = destination.resolve(".legacy-imported");
        Path library = legacyRoot.resolve("tracks.json");
        if (Files.exists(marker) || !Files.exists(library)) return;
        try {
            Path backup = MigrationBackup.ensure(legacyRoot);
            LegacyLibrary source = StorageFiles.JSON.fromJson(Files.readString(library), LegacyLibrary.class);
            if (source.schemaVersion() != 1 || source.tracks() == null) throw new IOException("Unsupported legacy library");
            boolean complete = true;
            Set<String> trackIds = new HashSet<>(), lapIds = new HashSet<>();
            for (LegacyTrack track : source.tracks()) if (sameWorld(track.world(), legacyWorld)) {
                try {
                    Track portable = track.portable();
                    trackIds.add(portable.id());
                    StorageFiles.writeNew(TelemetryStore.trackPath(destination, portable),
                            StorageFiles.JSON.toJson(new TelemetryStore.TrackFile(2, portable)));
                } catch (Exception e) { complete = false; report(error, e); }
            }
            for (String directory : List.of("laps", "bests")) {
                Path folder = legacyRoot.resolve(directory);
                if (!Files.isDirectory(folder)) continue;
                try (var files = Files.list(folder)) {
                    for (Path path : files.filter(p -> Files.isRegularFile(p, java.nio.file.LinkOption.NOFOLLOW_LINKS) && p.toString().endsWith(".json")).toList()) {
                        try {
                            TelemetryStore.LapFile file = StorageFiles.JSON.fromJson(Files.readString(path), TelemetryStore.LapFile.class);
                            if (file.schemaVersion() != 1 || file.lap() == null) throw new IOException("Invalid legacy recording: " + path.getFileName());
                            Lap lap = file.lap();
                            if (!trackIds.contains(lap.trackId())) continue;
                            lapIds.add(lap.id());
                            // Best-only archives become ordinary durable laps too; no cached record is lost.
                            StorageFiles.writeNew(TelemetryStore.lapPath(destination, lap), StorageFiles.JSON.toJson(file));
                        } catch (Exception e) { complete = false; report(error, e); }
                    }
                }
            }
            for (String id : lapIds) {
                Path csv = legacyRoot.resolve("exports").resolve(id + ".csv");
                try {
                    if (Files.isRegularFile(csv)) StorageFiles.writeNew(destination.resolve("exports").resolve(id + ".csv"), Files.readString(csv));
                } catch (Exception e) { complete = false; report(error, e); }
            }
            if (complete) StorageFiles.writeNew(marker, StorageFiles.JSON.toJson(new Receipt(1, 2,
                    backup.getFileName().toString(), System.currentTimeMillis())));
        } catch (Exception e) {
            report(error, e);
        }
    }
    private record Receipt(int sourceFormat, int targetFormat, String backupFolder, long importedAt) { }
    private static void report(Consumer<String> error, Exception e) {
        error.accept("Legacy import incomplete; original files preserved: " + e.getMessage());
    }
    private static boolean sameWorld(String a, String b) {
        if (a == null || b == null) return false;
        if (a.startsWith("server:") && b.startsWith("server:"))
            return StoragePaths.canonicalServerAddress(a.substring(7)).equals(StoragePaths.canonicalServerAddress(b.substring(7)));
        return a.equals(b);
    }
}
