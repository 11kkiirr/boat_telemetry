package dev.boattrainer.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.function.Consumer;

/** Version 0.3.0 libraries move under the mod directory; source files remain untouched. */
public final class LibraryRelocation {
    private LibraryRelocation() { }
    private record Receipt(String sourceVersion, String targetVersion, String sourceDirectory,
                           String backupDirectory, long importedAt) { }

    public static void migrate(Path source, Path destination, Path backups, Consumer<String> error) {
        Path marker = destination.resolve(".storage-root-migrated");
        if (source == null || !Files.isDirectory(source) || Files.exists(marker)) return;
        try {
            Path backup = MigrationBackup.ensureLibrary(source, backups);
            // Copy the completed snapshot, so the imported files exactly match the backup.
            try (var files = Files.walk(backup)) {
                for (Path file : files.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).toList()) {
                    Path relative = backup.relativize(file);
                    if (!relative.toString().equals("backup.json")) StorageFiles.copyNew(file, destination.resolve(relative));
                }
            }
            // A pre-existing cache must not hide a faster best-only archive from the old library.
            Path bests = backup.resolve("bests");
            if (Files.isDirectory(bests)) try (var files = Files.list(bests)) {
                for (Path file : files.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)
                        && p.toString().endsWith(".json")).toList()) {
                    TelemetryStore.LapFile record;
                    try {
                        record = StorageFiles.JSON.fromJson(Files.readString(file), TelemetryStore.LapFile.class);
                        if (record == null || record.schemaVersion() != 1 || record.lap() == null)
                            throw new IllegalArgumentException("Invalid cached lap");
                    } catch (RuntimeException e) {
                        error.accept("Cannot recover cached record; original file preserved: " + file.getFileName());
                        continue;
                    }
                    StorageFiles.writeNew(TelemetryStore.lapPath(destination, record.lap()), StorageFiles.JSON.toJson(record));
                }
            }
            StorageFiles.writeNew(marker, StorageFiles.JSON.toJson(new Receipt("0.3.0", "0.3.1",
                    source.toAbsolutePath().normalize().toString(), backup.toAbsolutePath().normalize().toString(),
                    System.currentTimeMillis())));
        } catch (IOException e) {
            // Opening an empty replacement library after a failed backup would allow new writes too early.
            throw new UncheckedIOException("Cannot relocate course library; original files preserved", e);
        }
    }
}
