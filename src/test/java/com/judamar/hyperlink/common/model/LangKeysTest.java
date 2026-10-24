package com.judamar.hyperlink.common.model;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class LangKeysTest {
    private static JsonObject lang(String file) throws Exception {
        try (var in = LangKeysTest.class.getResourceAsStream("/assets/hyperlink/lang/" + file)) {
            assertNotNull(in, file + " missing");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static int check(Class<?> keys, String prefix, JsonObject lang) throws Exception {
        int checked = 0;
        for (Field f : keys.getFields()) {
            if (!Modifier.isStatic(f.getModifiers()) || f.getType() != String.class) continue;
            String key = (String) f.get(null);
            assertTrue(key.startsWith(prefix), key);
            assertTrue(lang.has(key) && !lang.get(key).getAsString().isBlank(), "no es_es text for " + key);
            checked++;
        }
        return checked;
    }

    @Test
    void every_error_key_has_a_spanish_text() throws Exception {
        int checked = check(Errors.class, "hyperlink.error.", lang("es_es.json"));
        assertTrue(checked >= 25, "expected the full Errors key set, found " + checked);
    }

    @Test
    void every_message_key_has_a_spanish_text() throws Exception {
        int checked = check(Msg.class, "hyperlink.msg.", lang("es_es.json"));
        assertTrue(checked >= 13, "expected the full Msg key set, found " + checked);
    }

    @Test
    void other_languages_fall_back_to_spanish() throws Exception {
        JsonObject es = lang("es_es.json");
        JsonObject en = lang("en_us.json");
        assertEquals(es.size(), en.size());
        for (var e : es.entrySet()) {
            JsonElement other = en.get(e.getKey());
            assertEquals(e.getValue(), other, "en_us differs from es_es for " + e.getKey());
        }
    }
}
