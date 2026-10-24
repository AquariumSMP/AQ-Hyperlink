package com.judamar.hyperlink.common.model;

import static com.judamar.hyperlink.TestRoutes.*;
import static com.judamar.hyperlink.common.model.Dimension.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Route.Status;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class RouteTest {
    private static void assertRejected(String key, Executable action) {
        assertEquals(key, assertThrows(InvalidRouteException.class, action).key());
    }

    private static Route draft(String name) {
        return route(name, Status.DRAFT);
    }

    @Test
    void name_is_trimmed() {
        assertEquals("Vacasetas-Storage", draft("  Vacasetas-Storage  ").name());
    }

    @Test
    void blank_name_rejected() {
        assertRejected(Errors.NAME_EMPTY, () -> draft(""));
        assertRejected(Errors.NAME_EMPTY, () -> draft("   "));
    }

    @Test
    void name_length_boundary() {
        assertEquals(64, draft("a".repeat(64)).name().length());
        assertRejected(Errors.NAME_TOO_LONG, () -> draft("a".repeat(65)));
    }

    @Test
    void point_range_boundaries() {
        assertDoesNotThrow(() -> new Point(30_000_000, 319, -30_000_000));
        assertDoesNotThrow(() -> new Point(-30_000_000, -64, 30_000_000));
        assertRejected(Errors.POINT_OUT_OF_RANGE, () -> new Point(30_000_001, 64, 0));
        assertRejected(Errors.POINT_OUT_OF_RANGE, () -> new Point(0, 64, -30_000_001));
        assertRejected(Errors.POINT_OUT_OF_RANGE, () -> new Point(0, 320, 0));
        assertRejected(Errors.POINT_OUT_OF_RANGE, () -> new Point(0, -65, 0));
    }

    @Test
    void closed_route_needs_a_segment() {
        assertRejected(Errors.ROUTE_EMPTY, () -> route("R", Status.CLOSED));
    }

    @Test
    void closed_segment_needs_two_points() {
        assertRejected(Errors.SEGMENT_TOO_SHORT, () -> route("R", Status.CLOSED, segOf(OVERWORLD, 1)));
        assertDoesNotThrow(() -> route("R", Status.CLOSED, segOf(OVERWORLD, 2)));
    }

    @Test
    void draft_allows_empty_and_short_segments() {
        assertDoesNotThrow(() -> route("R", Status.DRAFT));
        assertDoesNotThrow(() -> route("R", Status.DRAFT, segOf(OVERWORLD, 0)));
        assertDoesNotThrow(() -> route("R", Status.DRAFT, segOf(OVERWORLD, 1)));
    }

    @Test
    void consecutive_same_dimension_rejected() {
        for (Status s : Status.values()) {
            assertRejected(Errors.SEGMENT_SAME_DIMENSION,
                    () -> route("R", s, segOf(OVERWORLD, 2), segOf(OVERWORLD, 2)));
        }
        assertDoesNotThrow(() -> route("R", Status.CLOSED,
                segOf(OVERWORLD, 2), segOf(NETHER, 2), segOf(OVERWORLD, 2)));
    }

    @Test
    void point_cap() {
        assertDoesNotThrow(() -> route("R", Status.DRAFT, segOf(OVERWORLD, 5_000), segOf(NETHER, 5_000)));
        assertRejected(Errors.TOO_MANY_POINTS,
                () -> route("R", Status.DRAFT, segOf(OVERWORLD, 5_000), segOf(NETHER, 5_001)));
    }

    @Test
    void version_must_be_positive() {
        assertRejected(Errors.VERSION_INVALID, () -> new Route(UUID.randomUUID(), "R", Route.NO_AUTHOR,
                Status.DRAFT, 0, Instant.EPOCH, Instant.EPOCH, List.of()));
    }

    @Test
    void segment_points_are_defensively_copied() {
        var mutable = new java.util.ArrayList<Point>(List.of(p(0, 64, 0)));
        var segment = new Segment(OVERWORLD, mutable);
        mutable.add(p(1, 64, 1));
        assertEquals(1, segment.points().size());
    }

    @Test
    void dimension_ids_round_trip() {
        for (Dimension d : Dimension.values()) assertEquals(d, Dimension.fromId(d.id()).orElseThrow());
        assertEquals("nether", NETHER.id());
        assertTrue(Dimension.fromId("the_nether").isEmpty());
    }

    @Test
    void fixture_is_valid() {
        assertEquals(3, vacasetasStorage().segments().size());
    }
}
