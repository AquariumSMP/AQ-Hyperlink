package com.judamar.hyperlink.common.model;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class LangKeysTest {
    @Test
    void every_error_key_has_a_spanish_text() throws Exception {
        JsonObject lang;
        try (var in = LangKeysTest.class.getResourceAsStream("/assets/hyperlink/lang/es_es.json")) {
            assertNotNull(in, "es_es.json missing");
            lang = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        int checked = 0;
        for (Field f : Errors.class.getFields()) {
            if (!Modifier.isStatic(f.getModifiers()) || f.getType() != String.class) continue;
            String key = (String) f.get(null);
            assertTrue(key.startsWith("hyperlink.error."), key);
            assertTrue(lang.has(key) && !lang.get(key).getAsString().isBlank(), "no es_es text for " + key);
            checked++;
        }
        assertTrue(checked >= 14, "expected the full Errors key set, found " + checked);
    }
}
