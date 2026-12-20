package dev.boattrainer.core;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class MigrationBackupTest {
    @TempDir Path root;
    @Test void snapshotsAllLegacyFilesAndReusesOnlyCompleteUnchangedBackup() throws Exception {
        Files.createDirectories(root.resolve("laps")); Files.createDirectories(root.resolve("exports"));
        Files.writeString(root.resolve("tracks.json"), "original course configs");
        Files.writeString(root.resolve("settings.json"), "original preferences");
        Files.writeString(root.resolve("laps/record.json"), "original telemetry");
        Files.writeString(root.resolve("exports/record.csv"), "original CSV");
        Path backup = MigrationBackup.ensure(root);
        assertEquals("original course configs", Files.readString(backup.resolve("tracks.json")));
        assertEquals("original preferences", Files.readString(backup.resolve("settings.json")));
        assertEquals("original telemetry", Files.readString(backup.resolve("laps/record.json")));
        assertEquals("original CSV", Files.readString(backup.resolve("exports/record.csv")));
        assertTrue(Files.exists(backup.resolve("backup.json")));
        assertEquals(backup, MigrationBackup.ensure(root));
        Files.writeString(root.resolve("tracks.json"), "updated course configs with more data");
        Path updated = MigrationBackup.ensure(root);
        assertNotEquals(backup, updated);
        assertEquals("original course configs", Files.readString(backup.resolve("tracks.json")));
        assertEquals("updated course configs with more data", Files.readString(updated.resolve("tracks.json")));
    }
    @Test void missingBackupFileForcesFreshSnapshotInsteadOfAcceptingDamagedBackup() throws Exception {
        Files.writeString(root.resolve("tracks.json"), "original");
        Path backup = MigrationBackup.ensure(root); Files.delete(backup.resolve("tracks.json"));
        Path replacement = MigrationBackup.ensure(root);
        assertNotEquals(backup, replacement); assertEquals("original", Files.readString(replacement.resolve("tracks.json")));
    }
}
