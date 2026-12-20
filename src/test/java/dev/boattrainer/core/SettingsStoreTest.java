package dev.boattrainer.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SettingsStoreTest {
    @TempDir Path root;
    @Test void personalPreferencesSurviveRestartOutsideSharedLibrary() {
        Path path = root.resolve("boat-telemetry/settings.json");
        try (var settings = new SettingsStore(path, s -> fail(s))) {
            settings.load(); settings.settings().kmh = false; settings.save();
        }
        try (var settings = new SettingsStore(path, s -> fail(s))) {
            settings.load(); assertFalse(settings.settings().kmh); assertTrue(settings.healthy());
        }
    }
    @Test void damagedPreferencesArePreservedAndDefaultsStayUsable() throws Exception {
        Path path = root.resolve("settings.json"); Files.writeString(path, "damaged preferences");
        var errors = new ArrayList<String>();
        try (var settings = new SettingsStore(path, errors::add)) {
            settings.load(); assertFalse(settings.healthy()); assertTrue(settings.settings().kmh); settings.save();
        }
        assertEquals("damaged preferences", Files.readString(path)); assertEquals(1, errors.size());
    }
}
