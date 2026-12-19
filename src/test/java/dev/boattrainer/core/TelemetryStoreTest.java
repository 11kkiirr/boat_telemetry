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
    @Test void recordingsTracksAndSettingsSurviveRestart() throws Exception {
        List<String> errors = new ArrayList<>();
        Track track = Fixtures.sprint();
        Lap lap = Fixtures.lap(track, 4);
        Path csv;
        try (var store = new TelemetryStore(root, errors::add)) {
            store.load();
            store.saveTrack(track);
            store.record(lap);
            store.settings().kmh = false;
            store.saveSettings();
            csv = store.exportCsv(lap);
        }
        try (var reloaded = new TelemetryStore(root, errors::add)) {
            reloaded.load();
            assertEquals(List.of(track), reloaded.tracks());
            assertEquals(List.of(lap), reloaded.laps(track));
            assertFalse(reloaded.settings().kmh);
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
        Files.writeString(root.resolve("tracks.json"), "broken original data");
        List<String> errors = new ArrayList<>();
        try (var store = new TelemetryStore(root, errors::add)) {
            store.load();
            assertFalse(store.healthy());
            store.saveTrack(Fixtures.sprint());
        }
        assertEquals("broken original data", Files.readString(root.resolve("tracks.json")));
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
            Track edited = new Track(track.id(), track.name(), track.world(), track.dimension(), 2, track.start(), track.sectors(), track.finish());
            assertTrue(store.laps(edited).isEmpty());
        }
    }
    @Test void archivedBestSurvivesRecentHistoryLimitAndRestart() {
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
            assertEquals(best, store.best(track));
            assertEquals(101, store.laps(track).size());
        }
        try (var reloaded = new TelemetryStore(root, s -> { throw new AssertionError(s); })) {
            reloaded.load();
            assertEquals(best, reloaded.best(track));
            assertEquals(101, reloaded.laps(track).size());
            assertTrue(reloaded.laps(track).contains(best));
        }
    }
}
