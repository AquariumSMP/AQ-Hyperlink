package com.judamar.hyperlink.common.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.judamar.hyperlink.common.config.MinimapSettings.Corner;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MinimapSettingsTest {
    private final List<String> warnings = new ArrayList<>();

    @Test
    void roundTrip() {
        MinimapSettings s = new MinimapSettings(false, Corner.TOP_LEFT, 128, 64, 75);
        assertEquals(s, MinimapSettings.parse(s.toJson(), warnings::add));
        assertTrue(warnings.isEmpty());
    }

    @Test
    void badInputGivesDefaultsAndWarnings() {
        assertEquals(MinimapSettings.DEFAULTS, MinimapSettings.parse("nope", warnings::add));
        assertEquals(MinimapSettings.DEFAULTS, MinimapSettings.parse("[]", warnings::add));
        MinimapSettings s = MinimapSettings.parse("{\"corner\":\"middle\",\"size\":9999,\"zoom\":\"x\",\"enabled\":3}", warnings::add);
        assertEquals(new MinimapSettings(true, Corner.BOTTOM_RIGHT, 256, 0, 50), s);
        assertEquals(4, warnings.size() - 2);
    }

    @Test
    void cyclesWrapAndUnknownValuesRestart() {
        MinimapSettings s = MinimapSettings.DEFAULTS;
        for (int i = 0; i < 4; i++) s = s.nextCorner();
        assertEquals(Corner.BOTTOM_RIGHT, s.corner());
        assertEquals(64, MinimapSettings.parse("{\"size\":160}", warnings::add).nextSize().size());
        assertEquals(64, MinimapSettings.parse("{\"size\":100}", warnings::add).nextSize().size());
        assertFalse(s.toggled().enabled());
    }
}
