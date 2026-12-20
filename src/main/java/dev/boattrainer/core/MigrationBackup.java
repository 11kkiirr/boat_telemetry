package dev.boattrainer.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** A complete, versioned snapshot is published before any legacy data is converted. */
public final class MigrationBackup {
    private static final String MANIFEST = "backup.json";
    private static final List<String> SOURCES = List.of("settings.json", "tracks.json", "laps", "bests", "exports");
    private record SourceFile(String path, long size, String modified) { }
    private record Manifest(int sourceFormat, int targetFormat, String sourceDirectory, String createdAt, List<SourceFile> files) { }
    private MigrationBackup() { }
    public static Path ensure(Path legacyRoot) throws IOException {
        return ensure(legacyRoot, legacyRoot.resolve("backups"), "before-0.3.0-", 1, 2, SOURCES);
    }
    public static Path ensureLibrary(Path source, Path backups) throws IOException {
        return ensure(source, backups, "before-0.3.1-", 2, 2,
                List.of("tracks", "laps", "bests", "exports", ".legacy-imported"));
    }
    private static Path ensure(Path legacyRoot, Path backups, String prefix, int sourceFormat, int targetFormat,
                               List<String> sources) throws IOException {
        String sourceDirectory = legacyRoot.toAbsolutePath().normalize().toString();
        List<SourceFile> snapshot = snapshot(legacyRoot, sources);
        Files.createDirectories(backups);
        try (var candidates = Files.list(backups)) {
            for (Path candidate : candidates.filter(p -> p.getFileName().toString().startsWith(prefix)
                    && Files.isDirectory(p)).sorted(Comparator.reverseOrder()).toList()) {
                if (matches(candidate, snapshot, sourceDirectory, sourceFormat, targetFormat)) return candidate;
            }
        }
        String timestamp = DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC).format(Instant.now());
        String name = prefix + timestamp + "-" + UUID.randomUUID().toString().substring(0, 8);
        Path staging = backups.resolve("." + name + ".partial"), destination = backups.resolve(name);
        Files.createDirectory(staging);
        for (SourceFile file : snapshot) {
            Path output = staging.resolve(file.path());
            Files.createDirectories(output.getParent());
            Files.copy(legacyRoot.resolve(file.path()), output, StandardCopyOption.COPY_ATTRIBUTES);
        }
        if (!snapshot.equals(snapshot(legacyRoot, sources))) throw new IOException("Source files changed while creating backup");
        StorageFiles.write(staging.resolve(MANIFEST), StorageFiles.JSON.toJson(new Manifest(sourceFormat, targetFormat,
                sourceDirectory, Instant.now().toString(), snapshot)));
        // A partial copy has no published name and can never be accepted as a complete backup.
        Files.move(staging, destination);
        return destination;
    }
    private static List<SourceFile> snapshot(Path root, List<String> sources) throws IOException {
        List<SourceFile> files = new ArrayList<>();
        for (String source : sources) {
            Path path = root.resolve(source);
            if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) continue;
            try (var walk = Files.walk(path)) {
                for (Path file : walk.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).toList())
                    files.add(new SourceFile(root.relativize(file).toString().replace('\\', '/'), Files.size(file),
                            Files.getLastModifiedTime(file).toString()));
            }
        }
        files.sort(Comparator.comparing(SourceFile::path));
        return List.copyOf(files);
    }
    private static boolean matches(Path backup, List<SourceFile> snapshot, String sourceDirectory, int sourceFormat, int targetFormat) {
        try {
            Manifest manifest = StorageFiles.JSON.fromJson(Files.readString(backup.resolve(MANIFEST)), Manifest.class);
            if (manifest.sourceFormat() != sourceFormat || manifest.targetFormat() != targetFormat
                    || !sourceDirectory.equals(manifest.sourceDirectory()) || !snapshot.equals(manifest.files())) return false;
            for (SourceFile file : snapshot) {
                Path path = backup.resolve(file.path()).normalize();
                if (!path.startsWith(backup) || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) != file.size()) return false;
            }
            return true;
        } catch (Exception e) { return false; }
    }
}
