package com.judamar.hyperlink.common.geom;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Route;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RouteLinesTest {
    private static Polyline line(int[] xs, int[] zs) {
        return new Polyline(xs, zs);
    }

    /** The corners written as rounded "x,z" strings, sorted, so tests don't depend on corner order. */
    private static List<String> corners(float[] out, int from, int to) {
        List<String> l = new ArrayList<>();
        for (int i = from; i < to; i += 2) l.add(String.format("%.2f,%.2f", out[i], out[i + 1]));
        l.sort(null);
        return l;
    }

    @Test
    void forDimension_keepsOnlyMatchingSegments() {
        List<Polyline> nether = RouteLines.forDimension(vacasetasStorage(), Dimension.NETHER);
        assertEquals(1, nether.size());
        assertArrayEquals(new int[] {15, 40}, nether.get(0).xs());
        assertArrayEquals(new int[] {30, 50}, nether.get(0).zs());
    }

    @Test
    void forDimension_noSegmentsGivesEmpty() {
        Route onlyOverworld = route("Solo", Route.Status.CLOSED, segOf(Dimension.OVERWORLD, 3));
        assertTrue(RouteLines.forDimension(onlyOverworld, Dimension.END).isEmpty());
    }

    @Test
    void forDimension_routeRevisitingADimensionGivesEveryOccurrence() {
        Route r = route("Vuelta", Route.Status.CLOSED,
                segOf(Dimension.OVERWORLD, 2), segOf(Dimension.NETHER, 2), segOf(Dimension.OVERWORLD, 3));
        List<Polyline> ow = RouteLines.forDimension(r, Dimension.OVERWORLD);
        assertEquals(2, ow.size());
        assertEquals(2, ow.get(0).xs().length);
        assertEquals(3, ow.get(1).xs().length);
    }

    @Test
    void lineQuads_horizontalSegmentHasSquareCaps() {
        float[] out = new float[8];
        int n = RouteLines.lineQuads(line(new int[] {0, 10}, new int[] {0, 0}), 0, 0, 1, out, 0);
        assertEquals(8, n);
        assertEquals(List.of("-1.00,-1.00", "-1.00,1.00", "11.00,-1.00", "11.00,1.00"), corners(out, 0, 8));
    }

    @Test
    void lineQuads_diagonalIsPerpendicularToTheSegment() {
        float[] out = new float[8];
        RouteLines.lineQuads(line(new int[] {0, 10}, new int[] {0, 10}), 0, 0, 1, out, 0);
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (int i = 0; i < 8; i += 2) {
            assertEquals(1.0, Math.abs(out[i] - out[i + 1]) / Math.sqrt(2), 1e-4); // distance to the axis z = x
            double along = (out[i] + out[i + 1]) / Math.sqrt(2);
            min = Math.min(min, along);
            max = Math.max(max, along);
        }
        assertEquals(-1.0, min, 1e-4);
        assertEquals(10 * Math.sqrt(2) + 1, max, 1e-4);
    }

    @Test
    void lineQuads_subtractsCameraInDouble() {
        float[] out = new float[8];
        RouteLines.lineQuads(line(new int[] {29_999_999, 30_000_000}, new int[] {0, 0}), 29_999_990.5, 0, 1, out, 0);
        float minX = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        for (int i = 0; i < 8; i += 2) {
            minX = Math.min(minX, out[i]);
            maxX = Math.max(maxX, out[i]);
        }
        assertEquals(7.5, minX, 1e-3); // 8.5 - 1; a float subtraction would be off by whole blocks
        assertEquals(10.5, maxX, 1e-3);
    }

    @Test
    void lineQuads_skipsRepeatedPointsAndSinglePoints() {
        float[] out = new float[16];
        assertEquals(8, RouteLines.lineQuads(line(new int[] {0, 0, 10}, new int[] {0, 0, 0}), 0, 0, 1, out, 0));
        assertEquals(0, RouteLines.lineQuads(line(new int[] {5}, new int[] {5}), 0, 0, 1, out, 0));
    }

    @Test
    void lineQuads_appendsAtTheGivenOffset() {
        float[] out = new float[16];
        int n = RouteLines.lineQuads(line(new int[] {0, 10}, new int[] {0, 0}), 0, 0, 1, out, 0);
        int m = RouteLines.lineQuads(line(new int[] {0, 10}, new int[] {5, 5}), 0, 0, 1, out, n);
        assertEquals(16, m);
    }

    @Test
    void maxFloatsMatchesWhatIsWritten() {
        int n = 5_000;
        int[] xs = new int[n];
        int[] zs = new int[n];
        for (int i = 0; i < n; i++) {
            xs[i] = i * 3;
            zs[i] = (i % 2) * 40;
        }
        Polyline pl = line(xs, zs);
        float[] out = new float[RouteLines.maxFloats(pl)];
        assertEquals(out.length, RouteLines.lineQuads(pl, 0, 0, 1, out, 0));
    }

    @Test
    void markerQuad_isASquareAroundThePoint() {
        float[] out = new float[8];
        assertEquals(8, RouteLines.markerQuad(100, 200, 98.5, 205, 3, out, 0));
        assertEquals(List.of("-1.50,-2.00", "-1.50,-8.00", "4.50,-2.00", "4.50,-8.00"), corners(out, 0, 8));
    }

    private static int cull(Polyline line, double halfWidth, double min, double max, float[] out) {
        return RouteLines.lineQuads(line, 0, 0, halfWidth, min, min, max, max, out, 0);
    }

    @Test
    void cullsSegmentsOutsideTheRectangle() {
        Polyline square = line(new int[] {0, 100, 100, 0}, new int[] {0, 0, 100, 100});
        float[] out = new float[RouteLines.maxFloats(square)];
        assertEquals(8, cull(square, 1, -10, 10, out)); // only (0,0)-(100,0) reaches the rectangle
        Polyline far = line(new int[] {500, 600}, new int[] {500, 600});
        assertEquals(0, cull(far, 1, -10, 10, new float[8]));
    }

    @Test
    void keepsASegmentThatCrossesTheRectangleWithBothEndsOutside() {
        Polyline across = line(new int[] {-100, 100}, new int[] {0, 0});
        assertEquals(8, cull(across, 1, -10, 10, new float[8]));
    }

    @Test
    void keepsASegmentWhoseWidthJustTouchesTheRectangle() {
        Polyline edge = line(new int[] {-5, 5}, new int[] {11, 11}); // 1 block outside, halfWidth 2 reaches in
        assertEquals(8, cull(edge, 2, -10, 10, new float[8]));
    }

    @Test
    void mergesPointsCloserThanTheLineWidthButKeepsTheExtent() {
        int n = 1_001;
        int[] xs = new int[n];
        int[] zs = new int[n];
        for (int i = 0; i < n; i++) xs[i] = i;
        Polyline dense = line(xs, zs);
        float[] out = new float[RouteLines.maxFloats(dense)];
        int written = cull(dense, 10, -1e9, 1e9, out);
        assertTrue(written / 8 < 100, "quads: " + written / 8);
        float minX = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        for (int i = 0; i < written; i += 2) {
            minX = Math.min(minX, out[i]);
            maxX = Math.max(maxX, out[i]);
        }
        assertEquals(-10, minX, 1e-3);
        assertEquals(1_010, maxX, 1e-3);
    }

    @Test
    void doesNotMergeWhenThePointsAreFurtherApartThanTheLineWidth() {
        Polyline sparse = line(new int[] {0, 50, 100, 150}, new int[] {0, 0, 0, 0});
        assertEquals(3 * 8, cull(sparse, 1, -1e9, 1e9, new float[24]));
    }
}
