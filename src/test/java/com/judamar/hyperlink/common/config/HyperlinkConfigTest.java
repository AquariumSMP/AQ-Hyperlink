package com.judamar.hyperlink.common.config;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HyperlinkConfigTest {
    private final List<String> warnings = new ArrayList<>();

    private HyperlinkConfig parse(String json) {
        return HyperlinkConfig.parse(json, warnings::add);
    }

    @Test
    void defaultsAreTheErsProposal() {
        assertEquals(new HyperlinkConfig(5.0, 10), HyperlinkConfig.DEFAULTS);
    }

    @Test
    void readsBothValues() {
        assertEquals(new HyperlinkConfig(8, 20), parse("{\"arrivalRadius\":8,\"noticeSeconds\":20}"));
        assertTrue(warnings.isEmpty());
    }

    @Test
    void emptyObjectIsTheDefaultsWithoutWarnings() {
        assertEquals(HyperlinkConfig.DEFAULTS, parse("{}"));
        assertTrue(warnings.isEmpty());
    }

    @Test
    void notAnObjectIsTheDefaultsWithOneWarning() {
        for (String bad : new String[] {"{ not json", "[]", "", "42", "null"}) {
            warnings.clear();
            assertEquals(HyperlinkConfig.DEFAULTS, parse(bad), bad);
            assertEquals(1, warnings.size(), bad);
        }
    }

    @Test
    void outOfRangeValuesAreClampedWithAWarning() {
        assertEquals(1.0, parse("{\"arrivalRadius\":-3}").arrivalRadius());
        assertEquals(64.0, parse("{\"arrivalRadius\":1e9}").arrivalRadius());
        assertEquals(1, parse("{\"noticeSeconds\":0}").noticeSeconds());
        assertEquals(60, parse("{\"noticeSeconds\":1000000000000}").noticeSeconds());
        assertEquals(4, warnings.size());
    }

    @Test
    void wrongTypesFallBackToTheDefaultOfThatKey() {
        HyperlinkConfig c = parse("{\"arrivalRadius\":\"big\",\"noticeSeconds\":\"ten\"}");
        assertEquals(HyperlinkConfig.DEFAULTS, c);
        assertEquals(2, warnings.size());
        assertEquals(new HyperlinkConfig(7, 10), parse("{\"arrivalRadius\":7,\"noticeSeconds\":null}"));
    }

    @Test
    void loadCreatesAMissingFileWithTheDefaults(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("config").resolve("hyperlink.json");
        assertEquals(HyperlinkConfig.DEFAULTS, HyperlinkConfig.load(file, warnings::add));
        assertTrue(Files.isRegularFile(file));
        assertEquals(HyperlinkConfig.DEFAULTS, HyperlinkConfig.load(file, warnings::add));
        assertTrue(warnings.isEmpty());
    }

    @Test
    void loadReadsAnExistingFile(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("hyperlink.json");
        Files.writeString(file, "{\"arrivalRadius\":3.5,\"noticeSeconds\":4}");
        assertEquals(new HyperlinkConfig(3.5, 4), HyperlinkConfig.load(file, warnings::add));
    }

    @Test
    void loadOfADirectoryOrAnUnwritablePathIsTheDefaultsWithAWarning(@TempDir Path dir) throws IOException {
        assertEquals(HyperlinkConfig.DEFAULTS, HyperlinkConfig.load(dir, warnings::add));
        assertEquals(1, warnings.size());
        Path blocker = dir.resolve("blocker");
        Files.writeString(blocker, "x");
        warnings.clear();
        assertEquals(HyperlinkConfig.DEFAULTS, HyperlinkConfig.load(blocker.resolve("hyperlink.json"), warnings::add));
        assertEquals(1, warnings.size());
    }
}
