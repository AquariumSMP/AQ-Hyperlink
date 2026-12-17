package com.judamar.hyperlink.common.geom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import org.junit.jupiter.api.Test;

class DashCacheTest {
    private final List<Polyline> lines = List.of(new Polyline(new int[] {0, 100}, new int[] {0, 0}),
            new Polyline(new int[] {5}, new int[] {5}));

    @Test
    void keepsOnlyLinesWithTwoPointsAndReusesTheResult() {
        DashCache cache = new DashCache();
        cache.update(lines, 1);
        assertEquals(1, cache.ends().size());
        List<Polyline> dashes = cache.dashes();
        cache.update(lines, 1);
        assertSame(dashes, cache.dashes());
        cache.update(lines, 4);
        assertNotSame(dashes, cache.dashes());
        cache.clear();
        assertEquals(0, cache.ends().size());
    }
}
