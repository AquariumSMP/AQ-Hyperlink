package com.judamar.hyperlink;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Point;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.model.Segment;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Shared fixtures. */
public final class TestRoutes {
    private TestRoutes() {}

    public static final Instant T0 = Instant.parse("2026-10-24T12:00:00Z");

    public static Point p(int x, int y, int z) {
        return new Point(x, y, z);
    }

    public static Segment seg(Dimension d, Point... points) {
        return new Segment(d, List.of(points));
    }

    /** A segment with {@code n} distinct valid points. */
    public static Segment segOf(Dimension d, int n) {
        List<Point> pts = new ArrayList<>(n);
        for (int i = 0; i < n; i++) pts.add(new Point(i, 64, 0));
        return new Segment(d, pts);
    }

    public static Route route(String name, Route.Status status, Segment... segments) {
        return new Route(UUID.randomUUID(), name, Route.NO_AUTHOR, status, 1, T0, T0, List.of(segments));
    }

    /** The ERS §10 example: Overworld -> Nether -> End, version 3. */
    public static Route vacasetasStorage() {
        return new Route(
                UUID.fromString("00000000-0000-0000-0000-0000000000a1"),
                "Vacasetas-Storage",
                Route.NO_AUTHOR,
                Route.Status.CLOSED,
                3,
                T0,
                T0,
                List.of(
                        seg(Dimension.OVERWORLD, p(100, 64, 200), p(120, 64, 240)),
                        seg(Dimension.NETHER, p(15, 70, 30), p(40, 70, 50)),
                        seg(Dimension.END, p(0, 70, 0), p(30, 70, 10))));
    }
}
