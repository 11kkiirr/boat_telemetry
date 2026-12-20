package dev.boattrainer.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

final class StorageFiles {
    static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private StorageFiles() { }
    static void write(Path path, String content) throws IOException { write(path, content, true); }
    /** Migration publishes complete files without replacing anything the player already has. */
    static void writeNew(Path path, String content) throws IOException { write(path, content, false); }
    static void copyNew(Path source, Path destination) throws IOException {
        if (Files.exists(destination)) return;
        Files.createDirectories(destination.getParent());
        Path temp = destination.resolveSibling(destination.getFileName() + "." + UUID.randomUUID() + ".tmp");
        try {
            Files.copy(source, temp);
            try { Files.move(temp, destination); }
            catch (FileAlreadyExistsException ignored) { }
        } finally { Files.deleteIfExists(temp); }
    }
    static void replace(Path temp, Path path) throws IOException {
        try { Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
        catch (AtomicMoveNotSupportedException e) { Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING); }
    }
    private static void write(Path path, String content, boolean replace) throws IOException {
        if (!replace && Files.exists(path)) return;
        Files.createDirectories(path.getParent());
        Path temp = path.resolveSibling(path.getFileName() + "." + UUID.randomUUID() + ".tmp");
        try {
            Files.writeString(temp, content, StandardCharsets.UTF_8);
            if (!replace) {
                try { Files.move(temp, path); }
                catch (FileAlreadyExistsException ignored) { }
            } else {
                replace(temp, path);
            }
        } finally { Files.deleteIfExists(temp); }
    }
}
