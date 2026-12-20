package dev.boattrainer.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class LegacyMigrationTest {
    @TempDir Path root;
    private void library(Path legacy, Track track, String owner, Track other, String otherOwner) throws Exception {
        Files.createDirectories(legacy);
        JsonArray tracks = new JsonArray();
        JsonObject first = StorageFiles.JSON.toJsonTree(track).getAsJsonObject(); first.addProperty("world", owner); tracks.add(first);
        JsonObject second = StorageFiles.JSON.toJsonTree(other).getAsJsonObject(); second.addProperty("world", otherOwner); tracks.add(second);
        JsonObject file = new JsonObject(); file.addProperty("schemaVersion", 1); file.add("tracks", tracks);
        Files.writeString(legacy.resolve("tracks.json"), StorageFiles.JSON.toJson(file));
    }
    private void recording(Path path, Lap lap) throws Exception {
        StorageFiles.write(path, StorageFiles.JSON.toJson(new TelemetryStore.LapFile(1, lap)));
    }
    @Test void matchingLegacyDataAndBestOnlyArchivesMigrateWithoutTouchingOriginals() throws Exception {
        Path legacy = root.resolve("old"), target = root.resolve("new");
        Track track = Fixtures.sprint(), other = Fixtures.sprint();
        library(legacy, track, "local:World", other, "server:other.example");
        Lap lap = Fixtures.lap(track, 4), record = Fixtures.lap(track, 2), foreign = Fixtures.lap(other, 1);
        recording(legacy.resolve("laps/run.json"), lap); recording(legacy.resolve("bests/best.json"), record);
        recording(legacy.resolve("laps/foreign.json"), foreign);
        Files.createDirectories(legacy.resolve("exports")); Files.writeString(legacy.resolve("exports/" + lap.id() + ".csv"), "original CSV");
        String original = Files.readString(legacy.resolve("tracks.json"));
        var errors = new ArrayList<String>();
        LegacyMigration.migrate(legacy, target, "local:World", errors::add);
        LegacyMigration.migrate(legacy, target, "local:World", errors::add);
        try (var store = new TelemetryStore(target, s -> fail(s))) {
            store.load(); assertEquals(List.of(track), store.tracks()); assertEquals(record, store.best(track));
            assertEquals(2, store.lapCount(track)); assertNull(store.best(other));
        }
        assertTrue(errors.isEmpty(), errors.toString());
        assertEquals(original, Files.readString(legacy.resolve("tracks.json")));
        assertTrue(Files.exists(legacy.resolve("laps/run.json")));
        assertEquals("original CSV", Files.readString(target.resolve("exports/" + lap.id() + ".csv")));
        assertFalse(Files.readString(TelemetryStore.trackPath(target, track)).contains("\"world\""));
    }
    @Test void existingNewerCourseAndFasterRecordArePreservedWhenImporting() throws Exception {
        Path legacy = root.resolve("old"), target = root.resolve("new");
        Track track = Fixtures.sprint(), other = Fixtures.sprint();
        library(legacy, track, "server:EXAMPLE.ORG:25565", other, "local:Elsewhere");
        recording(legacy.resolve("laps/run.json"), Fixtures.lap(track, 4));
        Track newer = new Track(track.id(), "Edited", track.dimension(), 2, track.start(), track.sectors(), track.finish());
        Lap record = Fixtures.lap(newer, 1);
        try (var store = new TelemetryStore(target, s -> fail(s))) { store.load(); store.saveTrack(newer); store.record(record); }
        LegacyMigration.migrate(legacy, target, "server:example.org", s -> fail(s));
        try (var store = new TelemetryStore(target, s -> fail(s))) {
            store.load(); assertEquals(List.of(newer), store.tracks()); assertEquals(record, store.best(newer));
            assertEquals(1, store.lapCount(track)); assertEquals(1, store.lapCount(newer));
        }
    }
    @Test void damagedFilesStayIntactAndDoNotPreventHealthyLapsFromMigrating() throws Exception {
        Path legacy = root.resolve("old"), target = root.resolve("new");
        Track track = Fixtures.sprint(); library(legacy, track, "local:World", Fixtures.sprint(), "local:Other");
        recording(legacy.resolve("laps/healthy.json"), Fixtures.lap(track, 4));
        Files.writeString(legacy.resolve("laps/damaged.json"), "broken lap");
        var errors = new ArrayList<String>();
        LegacyMigration.migrate(legacy, target, "local:World", errors::add);
        assertFalse(errors.isEmpty()); assertFalse(Files.exists(target.resolve(".legacy-imported")));
        assertEquals("broken lap", Files.readString(legacy.resolve("laps/damaged.json")));
        try (var store = new TelemetryStore(target, s -> fail(s))) { store.load(); assertEquals(1, store.lapCount(track)); }
        Files.delete(legacy.resolve("laps/damaged.json"));
        LegacyMigration.migrate(legacy, target, "local:World", s -> fail(s));
        assertTrue(Files.exists(target.resolve(".legacy-imported")));
    }
    @Test void failedBackupPreventsConversionAndLeavesLegacyConfigUntouched() throws Exception {
        Path legacy = root.resolve("old"), target = root.resolve("new");
        Track track = Fixtures.sprint(); library(legacy, track, "local:World", Fixtures.sprint(), "local:Other");
        String original = Files.readString(legacy.resolve("tracks.json"));
        Files.writeString(legacy.resolve("backups"), "blocked backup directory");
        var errors = new ArrayList<String>();
        LegacyMigration.migrate(legacy, target, "local:World", errors::add);
        assertFalse(errors.isEmpty()); assertFalse(Files.exists(TelemetryStore.trackPath(target, track)));
        assertFalse(Files.exists(target.resolve(".legacy-imported")));
        assertEquals(original, Files.readString(legacy.resolve("tracks.json")));
    }
}
