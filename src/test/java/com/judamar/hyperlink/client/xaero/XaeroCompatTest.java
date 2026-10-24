package com.judamar.hyperlink.client.xaero;

import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.client.xaero.XaeroCompat.Verdict;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class XaeroCompatTest {
    @Test
    void absentWhenNotInstalled() {
        assertEquals(Verdict.ABSENT, XaeroCompat.verdict(Optional.empty(), "1.39.12"));
    }

    @Test
    void supportedOnlyOnTheExactVersion() {
        assertEquals(Verdict.SUPPORTED, XaeroCompat.verdict(Optional.of("1.39.12"), "1.39.12"));
    }

    @Test
    void everythingElseIsUnsupported() {
        for (String other : new String[] {"1.39.11", "1.40.0", "1.39.12-beta", ""}) {
            assertEquals(Verdict.UNSUPPORTED, XaeroCompat.verdict(Optional.of(other), "1.39.12"), other);
        }
    }

    @Test
    void warningNamesBothVersions() {
        assertEquals("Hyperlink: Xaero's World Map 1.40.0 found, expected 1.39.12; route drawing on that map is disabled",
                XaeroCompat.warning("Xaero's World Map", "1.40.0", "1.39.12"));
    }

    @Test
    void supportedVersionsAreTheOnesTheClientConfirmed() {
        assertEquals("1.39.12", XaeroCompat.WORLD_MAP_VERSION);
        assertEquals("25.2.10", XaeroCompat.MINIMAP_VERSION);
    }
}
