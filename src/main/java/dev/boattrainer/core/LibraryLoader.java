package dev.boattrainer.core;

import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Disk scans, migration and closing the previous writer are ordered away from the game thread. */
public final class LibraryLoader implements AutoCloseable {
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Boat Telemetry library loader"); thread.setDaemon(true); return thread;
    });
    private final Set<TelemetryStore> owned = ConcurrentHashMap.newKeySet();
    private final Consumer<String> error;
    public LibraryLoader(Consumer<String> error) { this.error = error; }
    public CompletableFuture<TelemetryStore> open(Path legacyRoot, Path previousRoot, Path root, String legacyWorld, Consumer<String> report) {
        return CompletableFuture.supplyAsync(() -> {
            TelemetryStore store = new TelemetryStore(root, report);
            owned.add(store);
            try {
                LibraryRelocation.migrate(previousRoot, root, legacyRoot.resolve("backups"), report);
                LegacyMigration.migrate(legacyRoot, root, legacyWorld, report);
                store.load();
                return store;
            } catch (RuntimeException e) {
                store.close(); owned.remove(store); throw e;
            }
        }, executor);
    }
    public void release(TelemetryStore store) {
        executor.execute(() -> { store.close(); owned.remove(store); });
    }
    @Override public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(15, TimeUnit.SECONDS)) error.accept("Telemetry library scan did not finish before shutdown.");
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        for (TelemetryStore store : owned) store.close();
        owned.clear();
    }
}
