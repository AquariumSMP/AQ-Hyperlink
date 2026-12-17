package com.judamar.hyperlink.common.geom;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

class MapProjectionTest {
    private static final OptionalDouble NONE = OptionalDouble.empty();

    @Test
    void fits_bounding_box_with_north_up() {
        Polyline line = new Polyline(new int[] {0, 100}, new int[] {0, -50});
        MapProjection p = MapProjection.fit(List.of(line), NONE, NONE, 10, 20, 120, 120, 10);
        assertEquals(1.0, p.scale(), 1e-9); // 100 blocks into 120 - 2*10 px
        assertEquals(20.0, p.screenX(0), 1e-9);
        assertEquals(120.0, p.screenX(100), 1e-9);
        assertTrue(p.screenY(-50) < p.screenY(0), "north (-z) is up");
        assertEquals(80.0, (p.screenY(-50) + p.screenY(0)) / 2, 1e-9); // centred vertically
    }

    @Test
    void player_extends_the_box() {
        Polyline line = new Polyline(new int[] {0, 10}, new int[] {0, 0});
        MapProjection p = MapProjection.fit(List.of(line), OptionalDouble.of(200), OptionalDouble.of(0), 0, 0, 100, 100, 0);
        assertTrue(p.contains(p.screenX(200), p.screenY(0)));
        assertTrue(p.contains(p.screenX(0), p.screenY(0)));
    }

    @Test
    void single_point_is_centred_with_finite_scale() {
        Polyline one = new Polyline(new int[] {5}, new int[] {7});
        MapProjection p = MapProjection.fit(List.of(one), NONE, NONE, 0, 0, 80, 80, 4);
        assertTrue(Double.isFinite(p.scale()) && p.scale() > 0);
        assertEquals(40.0, p.screenX(5), 1e-9);
        assertEquals(40.0, p.screenY(7), 1e-9);
    }

    @Test
    void nothing_to_show_is_identity_around_origin() {
        MapProjection p = MapProjection.fit(List.of(), NONE, NONE, 0, 0, 80, 80, 4);
        assertEquals(1.0, p.scale(), 1e-9);
        assertEquals(40.0, p.screenX(0), 1e-9);
    }

    @Test
    void far_coordinates_stay_finite() {
        Polyline far = new Polyline(new int[] {-30_000_000, 30_000_000}, new int[] {-30_000_000, 30_000_000});
        MapProjection p = MapProjection.fit(List.of(far), NONE, NONE, 0, 0, 100, 100, 0);
        assertEquals(0.0, p.screenX(-30_000_000), 1e-6);
        assertEquals(100.0, p.screenY(30_000_000), 1e-6);
    }
}
