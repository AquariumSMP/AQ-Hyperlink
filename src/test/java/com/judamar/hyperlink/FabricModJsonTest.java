package com.judamar.hyperlink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class FabricModJsonTest {
    /** Dependency jars on the test classpath ship their own fabric.mod.json; pick ours by id. */
    private static JsonObject load() throws Exception {
        var urls = FabricModJsonTest.class.getClassLoader().getResources("fabric.mod.json");
        while (urls.hasMoreElements()) {
            try (Reader r = new InputStreamReader(urls.nextElement().openStream(), StandardCharsets.UTF_8)) {
                JsonObject json = JsonParser.parseReader(r).getAsJsonObject();
                if ("hyperlink".equals(json.get("id").getAsString())) return json;
            }
        }
        return fail("no fabric.mod.json with id 'hyperlink' on the classpath");
    }

    @Test
    void declares_single_jar_with_both_entrypoints_and_pinned_dependencies() throws Exception {
        JsonObject json = load();
        JsonObject entry = json.getAsJsonObject("entrypoints");
        JsonObject depends = json.getAsJsonObject("depends");

        assertEquals("hyperlink", json.get("id").getAsString());
        assertEquals("*", json.get("environment").getAsString());
        assertEquals("com.judamar.hyperlink.HyperlinkMod", entry.getAsJsonArray("main").get(0).getAsString());
        assertEquals("com.judamar.hyperlink.client.HyperlinkClient", entry.getAsJsonArray("client").get(0).getAsString());
        assertEquals(">=0.19.5", depends.get("fabricloader").getAsString());
        assertEquals("~1.19.4", depends.get("minecraft").getAsString());
        assertEquals(">=17", depends.get("java").getAsString());
        assertTrue(depends.has("fabric-api"));
    }
}
