package dev.boattrainer.client;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LocalizationTest {
    private Map<String, String> language(String code) throws Exception {
        try (var input = Objects.requireNonNull(getClass().getResourceAsStream(
                "/assets/boat_telemetry/lang/" + code + ".json"));
             var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader, new TypeToken<Map<String, String>>() { }.getType());
        }
    }
    @Test void ukrainianCoversEnglishKeysAndPreservesFormatArguments() throws Exception {
        var english = language("en_us"); var ukrainian = language("uk_ua");
        assertEquals(english.keySet(), ukrainian.keySet());
        var placeholder = Pattern.compile("%(?:[0-9]+\\$)?[sd]");
        for (String key : english.keySet()) {
            String translated = ukrainian.get(key);
            assertFalse(translated.isBlank(), key);
            assertEquals(placeholder.matcher(english.get(key)).results().map(m -> m.group()).toList(),
                    placeholder.matcher(translated).results().map(m -> m.group()).toList(), key);
            int count = (int) placeholder.matcher(translated).results().count();
            assertDoesNotThrow(() -> translated.formatted((Object[]) java.util.Collections.nCopies(count, "1").toArray()), key);
        }
        assertTrue(ukrainian.get("boat_telemetry.message.backwards").contains("зворотному"));
    }
}
