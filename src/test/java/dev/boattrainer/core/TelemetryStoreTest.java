package dev.boattrainer.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class TelemetryStoreTest {
    @TempDir Path root;
    @Test void recordingsAndPortableCoursesSurviveRestart() throws Exception {
        List<String> errors = new ArrayList<>();
        Track track = Fixtures.sprint();
        Lap lap = Fixtures.lap(track, 4);
        Path csv;
        try (var store = new TelemetryStore(root, errors::add)) {
            store.load();
            store.saveTrack(track);
            store.record(lap);
            csv = store.exportCsv(lap);
        }
        try (var reloaded = new TelemetryStore(root, errors::add)) {
            reloaded.load();
            assertEquals(List.of(track), reloaded.tracks());
            assertEquals(List.of(lap), reloaded.laps(track));
            assertTrue(reloaded.healthy());
        }
        assertTrue(errors.isEmpty(), errors.toString());
        List<String> lines = Files.readAllLines(csv);
        assertEquals(lap.samples().size() + 1, lines.size());
        assertTrue(lines.getFirst().contains("speed_mps,speed_kmh"));
        assertEquals(15, lines.get(1).split(",").length);
        assertEquals(lines.getFirst().split(",").length, lines.get(1).split(",").length);
    }
    @Test void corruptedLibraryIsPreservedAndNeverOverwritten() throws Exception {
        Track track = Fixtures.sprint();
        Files.createDirectories(root.resolve("tracks"));
        Path path = TelemetryStore.trackPath(root, track);
        Files.writeString(path, "broken original data");
        List<String> errors = new ArrayList<>();
        try (var store = new TelemetryStore(root, errors::add)) {
            store.load();
            assertFalse(store.healthy());
            store.saveTrack(track);
        }
        assertEquals("broken original data", Files.readString(path));
        assertFalse(errors.isEmpty());
    }
    @Test void corruptLapDoesNotHideValidRecordings() throws Exception {
        Track track = Fixtures.sprint();
        try (var store = new TelemetryStore(root, s -> {})) {
            store.load(); store.record(Fixtures.lap(track, 4));
        }
        Files.writeString(root.resolve("laps/9999999999999-corrupt.json"), "bad");
        List<String> errors = new ArrayList<>();
        try (var store = new TelemetryStore(root, errors::add)) {
            store.load();
            assertEquals(1, store.laps(track).size());
            assertTrue(store.healthy());
        }
        assertEquals(1, errors.size());
    }
    @Test void revisionsDoNotShareTimingHistory() {
        Track track = Fixtures.sprint();
        try (var store = new TelemetryStore(root, s -> {})) {
            store.load(); store.record(Fixtures.lap(track, 4));
            Track edited = new Track(track.id(), track.name(), track.dimension(), 2, track.start(), track.sectors(), track.finish());
            assertTrue(store.laps(edited).isEmpty());
        }
    }
    @Test void recordSurvivesRecentHistoryLimitAndRestart() {
        Track track = Fixtures.sprint();
        Lap original = Fixtures.lap(track, 4);
        Lap best = new Lap(original.id(), original.trackId(), 1, 1000, original.duration(), original.splits(), original.samples());
        try (var store = new TelemetryStore(root, s -> { throw new AssertionError(s); })) {
            store.load();
            store.record(best);
            for (int i = 1; i <= 101; i++) {
                Lap lap = Fixtures.lap(track, 5 + i * 0.01);
                store.record(new Lap(lap.id(), lap.trackId(), 1, 1000 + i, lap.duration(), lap.splits(), lap.samples()));
            }
            assertEquals(102, store.lapCount(track));
            assertEquals(best, store.best(track));
            assertEquals(101, store.laps(track).size());
        }
        try (var reloaded = new TelemetryStore(root, s -> { throw new AssertionError(s); })) {
            reloaded.load();
            assertEquals(102, reloaded.lapCount(track));
            assertEquals(best, reloaded.best(track));
            assertEquals(101, reloaded.laps(track).size());
            assertTrue(reloaded.laps(track).contains(best));
        }
    }
    @Test void movingLibraryToAnotherFolderNeedsNoIdentityEdits() throws Exception {
        Path original = root.resolve("world-a"), copied = root.resolve("server-b");
        Track track = Fixtures.sprint(); Lap record = Fixtures.lap(track, 4);
        try (var store = new TelemetryStore(original, this::noError)) {
            store.load(); store.saveTrack(track); store.record(record);
        }
        String course = Files.readString(TelemetryStore.trackPath(original, track));
        assertFalse(course.contains("\"world\"")); assertFalse(course.contains("\"server\""));
        assertTrue(course.contains("minecraft:overworld"));
        try (var files = Files.walk(original)) {
            for (Path source : files.toList()) {
                Path target = copied.resolve(original.relativize(source));
                if (Files.isDirectory(source)) Files.createDirectories(target); else Files.copy(source, target);
            }
        }
        try (var receiver = new TelemetryStore(copied, this::noError)) {
            receiver.load();
            assertEquals(List.of(track), receiver.tracks()); assertEquals(record, receiver.best(track));
            receiver.record(Fixtures.lap(track, 2)); assertEquals(2, receiver.lapCount(track));
        }
        try (var unchanged = new TelemetryStore(original, this::noError)) {
            unchanged.load(); assertEquals(record, unchanged.best(track)); assertEquals(1, unchanged.lapCount(track));
        }
        assertFalse(Files.exists(copied.resolve("settings.json")));
    }
    @Test void importedOlderFastLapSupersedesExistingRecordCacheBeyondViewerLimit() throws Exception {
        Track track = Fixtures.sprint(); Lap record = Fixtures.lap(track, 2);
        Lap older = new Lap(record.id(), record.trackId(), 1, 1, record.duration(), record.splits(), record.samples());
        try (var store = new TelemetryStore(root, this::noError)) {
            store.load(); store.saveTrack(track);
            for (int i = 0; i < 105; i++) store.record(Fixtures.lap(track, 4 + i));
        }
        StorageFiles.write(TelemetryStore.lapPath(root, older), StorageFiles.JSON.toJson(new TelemetryStore.LapFile(1, older)));
        try (var reloaded = new TelemetryStore(root, this::noError)) {
            reloaded.load(); assertEquals(older, reloaded.best(track)); assertEquals(106, reloaded.lapCount(track));
            assertEquals(101, reloaded.laps(track).size());
        }
    }
    @Test void bestOnlyArchiveRemainsAValidDurableReferenceWithoutDoubleCounting() throws Exception {
        Track track = Fixtures.sprint(); Lap lap = Fixtures.lap(track, 3);
        try (var store = new TelemetryStore(root, this::noError)) { store.load(); store.record(lap); }
        Files.delete(TelemetryStore.lapPath(root, lap));
        try (var store = new TelemetryStore(root, this::noError)) {
            store.load(); assertEquals(lap, store.best(track)); assertEquals(1, store.lapCount(track));
            store.record(lap); assertEquals(1, store.lapCount(track));
        }
    }
    private void noError(String message) { fail(message); }
}
