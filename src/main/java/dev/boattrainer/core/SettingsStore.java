package dev.boattrainer.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/** Personal UI preferences stay global and are not part of shared courses. */
public final class SettingsStore implements AutoCloseable {
    private final Path path;
    private final Consumer<String> error;
    private final StorageWriter writer;
    private Settings settings = new Settings();
    private volatile boolean healthy = true;
    public SettingsStore(Path path, Consumer<String> error) {
        this.path = path; this.error = error;
        writer = new StorageWriter(message -> { healthy = false; error.accept(message); });
    }
    public void load() {
        if (!Files.exists(path)) return;
        try {
            Settings read = StorageFiles.JSON.fromJson(Files.readString(path), Settings.class);
            read.validate(); settings = read;
        } catch (Exception e) {
            healthy = false;
            error.accept("Cannot read settings.json; defaults are active. File preserved.");
        }
    }
    public Settings settings() { return settings; }
    public boolean healthy() { return healthy; }
    public void save() {
        if (!healthy) return;
        String content = StorageFiles.JSON.toJson(settings);
        writer.submit(() -> StorageFiles.write(path, content));
    }
    @Override public void close() { writer.close(); }
}
