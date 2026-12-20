package dev.boattrainer.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class LibraryRelocationTest {
    @TempDir Path game;
    private Path global() { return game.resolve("boat-telemetry"); }
    private Path backups() { return global().resolve("backups"); }
    private TelemetryStore open(LibraryLoader loader, Path source, Path destination) throws Exception {
        return loader.open(global(), source, destination, "local:World", s -> fail(s)).get(5, TimeUnit.SECONDS);
    }
    private void seed(Path root, Track track, Lap lap) {
        try (var store = new TelemetryStore(root, s -> fail(s))) {
            store.load(); store.saveTrack(track); store.record(lap); store.exportCsv(lap);
        }
    }
    @Test void automaticallyRelocatesWorldLibraryWithGlobalBackupAndUnchangedOriginals() throws Exception {
        Path source = StoragePaths.previousSinglePlayer(game.resolve("saves/World"));
        Path destination = StoragePaths.singlePlayer(game, game.resolve("saves/World"));
        Track track = Fixtures.sprint(); Lap lap = Fixtures.lap(track, 4); seed(source, track, lap);
        Files.writeString(source.resolve(".legacy-imported"), "original legacy receipt");
        String original = Files.readString(TelemetryStore.trackPath(source, track));
        try (var loader = new LibraryLoader(s -> fail(s))) {
            TelemetryStore store = open(loader, source, destination);
            assertEquals(List.of(track), store.tracks()); assertEquals(lap, store.best(track));
            assertEquals(1, store.lapCount(track)); assertEquals(destination, store.root());
            assertEquals("original legacy receipt", Files.readString(destination.resolve(".legacy-imported")));
            assertEquals(Files.readString(source.resolve("exports/" + lap.id() + ".csv")),
                    Files.readString(destination.resolve("exports/" + lap.id() + ".csv")));
            assertTrue(Files.exists(destination.resolve(".storage-root-migrated")));
            Path backup;
            try (var files = Files.list(backups())) { backup = files.findFirst().orElseThrow(); }
            assertTrue(backup.getFileName().toString().startsWith("before-0.3.1-"));
            assertEquals(original, Files.readString(TelemetryStore.trackPath(backup, track)));
            assertEquals(Files.readString(TelemetryStore.lapPath(source, lap)), Files.readString(TelemetryStore.lapPath(backup, lap)));
            assertFalse(Files.exists(source.resolve("backups")));
            assertEquals(original, Files.readString(TelemetryStore.trackPath(source, track)));
            Lap improvement = Fixtures.lap(track, 3); store.record(improvement); loader.release(store);
            TelemetryStore restored = open(loader, source, destination);
            assertEquals(improvement, restored.best(track)); assertEquals(2, restored.lapCount(track));
            assertFalse(Files.exists(TelemetryStore.lapPath(source, improvement)));
            try (var files = Files.list(backups())) { assertEquals(1, files.count()); }
        }
    }
    @Test void relocatesThePreviousServerFolderIntoTheModSavesFolder() throws Exception {
        Path source = StoragePaths.previousServer(game, "play.example.org:25566");
        Path destination = StoragePaths.server(game, "play.example.org:25566");
        Track track = Fixtures.sprint(); Lap lap = Fixtures.lap(track, 4); seed(source, track, lap);
        try (var loader = new LibraryLoader(s -> fail(s))) {
            TelemetryStore store = open(loader, source, destination);
            assertEquals(lap, store.best(track)); assertEquals(1, store.lapCount(track));
            assertTrue(store.root().startsWith(game.resolve("boat-telemetry/saves/servers")));
        }
    }
    @Test void preservesDestinationCourseAndRecoversFasterBestOnlyArchiveDespiteCacheConflict() throws Exception {
        Path source = game.resolve("old"), destination = global().resolve("saves/worlds/World");
        Track old = Fixtures.sprint();
        Track current = new Track(old.id(), "Edited destination course", old.dimension(), old.revision(), old.start(), old.sectors(), old.finish());
        Lap fast = Fixtures.lap(old, 3), slow = Fixtures.lap(current, 5);
        seed(source, old, fast); Files.delete(TelemetryStore.lapPath(source, fast)); seed(destination, current, slow);
        String currentFile = Files.readString(TelemetryStore.trackPath(destination, current));
        try (var loader = new LibraryLoader(s -> fail(s))) {
            TelemetryStore store = open(loader, source, destination);
            assertEquals(List.of(current), store.tracks()); assertEquals(fast, store.best(current));
            assertEquals(2, store.lapCount(current));
            assertEquals(currentFile, Files.readString(TelemetryStore.trackPath(destination, current)));
            loader.release(store);
            assertEquals(2, open(loader, source, destination).lapCount(current));
        }
    }
    @Test void backupFailurePreventsOpeningOrWritingTheReplacementLibrary() throws Exception {
        Path source = game.resolve("old"), destination = global().resolve("saves/worlds/World");
        Track track = Fixtures.sprint(); Lap lap = Fixtures.lap(track, 4); seed(source, track, lap);
        Files.createDirectories(global()); Files.writeString(backups(), "blocked backup location");
        try (var loader = new LibraryLoader(s -> fail(s))) {
            assertThrows(ExecutionException.class, () -> open(loader, source, destination));
            assertFalse(Files.exists(destination)); assertTrue(Files.exists(TelemetryStore.lapPath(source, lap)));
        }
    }
    @Test void retriesIncompleteCopyUsingTheCompletedBackup() throws Exception {
        Path source = game.resolve("old"), destination = global().resolve("saves/worlds/World");
        Track track = Fixtures.sprint(); Lap lap = Fixtures.lap(track, 4); seed(source, track, lap);
        Files.createDirectories(destination); Files.writeString(destination.resolve("tracks"), "blocked destination");
        try (var loader = new LibraryLoader(s -> fail(s))) {
            assertThrows(ExecutionException.class, () -> open(loader, source, destination));
            assertFalse(Files.exists(destination.resolve(".storage-root-migrated")));
            Files.delete(destination.resolve("tracks"));
            TelemetryStore store = open(loader, source, destination);
            assertEquals(lap, store.best(track)); assertEquals(1, store.lapCount(track));
            try (var files = Files.list(backups())) { assertEquals(1, files.count()); }
        }
    }
    @Test void freshInstallCreatesDataOnlyInsideTheModDirectory() throws Exception {
        Path source = StoragePaths.previousSinglePlayer(game.resolve("saves/World"));
        Path destination = StoragePaths.singlePlayer(game, game.resolve("saves/World"));
        try (var loader = new LibraryLoader(s -> fail(s))) {
            TelemetryStore store = open(loader, source, destination);
            Track track = Fixtures.sprint(); store.saveTrack(track); store.record(Fixtures.lap(track, 4));
        }
        assertFalse(Files.exists(game.resolve("saves")));
        assertTrue(Files.isDirectory(destination.resolve("laps"))); assertFalse(Files.exists(backups()));
    }
}
