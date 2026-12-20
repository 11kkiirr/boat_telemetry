package dev.boattrainer.core;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StoragePathsTest {
    private final Path game = Path.of("test-game").toAbsolutePath();
    @Test void allLibrariesLiveUnderTheModSavesDirectory() {
        assertEquals(game.resolve("boat-telemetry/saves/worlds/World"), StoragePaths.singlePlayer(game, game.resolve("saves/World")));
        assertEquals(game.resolve("boat-telemetry/saves/servers/play.example.org"), StoragePaths.server(game, "Play.Example.Org"));
        assertNotEquals(StoragePaths.singlePlayer(game, game.resolve("saves/World")),
                StoragePaths.singlePlayer(game, game.resolve("saves/Other")));
        assertNotEquals(StoragePaths.singlePlayer(game, game.resolve("saves/play.example.org")), StoragePaths.server(game, "play.example.org"));
        assertEquals(game.resolve("saves/World/boat-telemetry"), StoragePaths.previousSinglePlayer(game.resolve("saves/World")));
        assertEquals(game.resolve("saves/servers/play.example.org/boat-telemetry"), StoragePaths.previousServer(game, "Play.Example.Org"));
        assertEquals(StoragePaths.server(game, "play.example.org"), StoragePaths.server(game, "PLAY.EXAMPLE.ORG.:25565"));
        assertNotEquals(StoragePaths.server(game, "play.example.org"), StoragePaths.server(game, "play.example.org:25566"));
    }
    @Test void ipv6PortsAndUnicodeHostnamesHaveStablePortableFolders() {
        assertEquals(StoragePaths.server(game, "::1"), StoragePaths.server(game, "[::1]:25565"));
        assertNotEquals(StoragePaths.server(game, "::1"), StoragePaths.server(game, "[::1]:25566"));
        assertEquals(StoragePaths.server(game, "b\u00fccher.example"), StoragePaths.server(game, "xn--bcher-kva.example"));
        assertEquals("example.org%3A25566", StoragePaths.serverFolder("example.org:25566"));
    }
    @Test void addressTextCannotEscapeItsDirectoryOrCreateWindowsReservedNames() {
        for (String value : new String[] {"../../outside", "a/b\\c:123", "con", "con.txt", "LPT1", "host...", "%2F", "[::1]:25566", "x".repeat(300)}) {
            String name = StoragePaths.serverFolder(value);
            assertFalse(name.matches(".*[<>:\"/\\\\|?*].*"), name);
            assertFalse(name.endsWith(".") || name.endsWith(" "));
            assertTrue(name.length() <= 180);
            assertEquals(1, Path.of(name).getNameCount());
            assertTrue(StoragePaths.server(game, value).startsWith(game.resolve("boat-telemetry/saves/servers")));
        }
        assertNotEquals(StoragePaths.serverFolder("a/b"), StoragePaths.serverFolder("a%2Fb"));
        assertNotEquals(StoragePaths.serverFolder("con.txt"), StoragePaths.serverFolder("%63on.txt"));
        assertThrows(IllegalArgumentException.class, () -> StoragePaths.serverFolder(""));
    }
}
