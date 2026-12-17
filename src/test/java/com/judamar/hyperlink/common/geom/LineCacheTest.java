package com.judamar.hyperlink.common.geom;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Route;
import java.util.List;
import org.junit.jupiter.api.Test;

class LineCacheTest {
    private static Route withVersion(Route r, int version) {
        return new Route(r.id(), r.name(), r.authorUuid(), r.status(), version, r.createdAt(), r.updatedAt(), r.segments());
    }

    @Test
    void sameKeyReturnsSameInstance() {
        LineCache c = new LineCache();
        Route r = vacasetasStorage();
        List<Polyline> first = c.get(r, Dimension.NETHER);
        assertSame(first, c.get(r, Dimension.NETHER));
    }

    @Test
    void newVersionRecomputes() {
        LineCache c = new LineCache();
        Route r = vacasetasStorage();
        List<Polyline> first = c.get(r, Dimension.NETHER);
        assertNotSame(first, c.get(withVersion(r, r.version() + 1), Dimension.NETHER));
    }

    @Test
    void otherDimensionRecomputes() {
        LineCache c = new LineCache();
        Route r = vacasetasStorage();
        List<Polyline> nether = c.get(r, Dimension.NETHER);
        List<Polyline> end = c.get(r, Dimension.END);
        assertNotSame(nether, end);
        assertEquals(0, nether.get(0).xs()[0] - 15);
        assertEquals(0, end.get(0).xs()[0]);
    }

    @Test
    void clearForgets() {
        LineCache c = new LineCache();
        Route r = vacasetasStorage();
        List<Polyline> first = c.get(r, Dimension.NETHER);
        c.clear();
        assertNotSame(first, c.get(r, Dimension.NETHER));
    }

    /** A draft keeps its version while it is edited: a newer copy has to be noticed anyway. */
    @Test
    void newCopyWithSameVersionRecomputes() {
        LineCache c = new LineCache();
        Route r = vacasetasStorage();
        List<Polyline> first = c.get(r, Dimension.NETHER);
        assertNotSame(first, c.get(withVersion(r, r.version()), Dimension.NETHER));
    }
}
