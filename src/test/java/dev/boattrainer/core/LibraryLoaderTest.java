package dev.boattrainer.core;

import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class LibraryLoaderTest {
    @TempDir Path root;
    @Test void switchingLibrariesDrainsOldWritesAndRestoresEachFoldersOwnRecord() throws Exception {
        Track track = Fixtures.sprint(); Lap a = Fixtures.lap(track, 4), b = Fixtures.lap(track, 2);
        Path legacy = root.resolve("legacy"), first = root.resolve("first"), second = root.resolve("second");
        try (var loader = new LibraryLoader(s -> fail(s))) {
            TelemetryStore original = loader.open(legacy, null, first, "local:First", s -> fail(s)).get(5, TimeUnit.SECONDS);
            original.saveTrack(track); original.record(a); loader.release(original);
            TelemetryStore other = loader.open(legacy, null, second, "server:second", s -> fail(s)).get(5, TimeUnit.SECONDS);
            assertNull(other.best(track)); other.saveTrack(track); other.record(b); loader.release(other);
            TelemetryStore restored = loader.open(legacy, null, first, "local:First", s -> fail(s)).get(5, TimeUnit.SECONDS);
            assertEquals(a, restored.best(track)); assertEquals(1, restored.lapCount(track));
            TelemetryStore remote = loader.open(legacy, null, second, "server:second", s -> fail(s)).get(5, TimeUnit.SECONDS);
            assertEquals(b, remote.best(track)); assertEquals(1, remote.lapCount(track));
        }
    }
}
