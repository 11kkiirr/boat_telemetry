package dev.boattrainer.core;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Each writer belongs to one immutable directory, so queued writes cannot follow a server switch. */
final class StorageWriter implements AutoCloseable {
    @FunctionalInterface interface Task { void run() throws Exception; }
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Boat Telemetry storage");
        thread.setDaemon(true);
        return thread;
    });
    private final Consumer<String> error;
    StorageWriter(Consumer<String> error) { this.error = error; }
    void submit(Task task) {
        executor.submit(() -> { try { task.run(); } catch (Exception e) { error.accept("Telemetry save failed: " + e.getMessage()); } });
    }
    @Override public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(15, TimeUnit.SECONDS)) error.accept("Telemetry writes have not finished before shutdown.");
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
