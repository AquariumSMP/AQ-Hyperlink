package com.judamar.hyperlink.common.geom;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Point;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.model.Segment;
import java.util.ArrayList;
import java.util.List;

/**
 * Turns a route into what a 2D map draws: the polylines of one dimension (RN-006) and their line quads as
 * offsets from the map camera. Minecraft-free so it can be tested; the GL draw lives in the Xaero's bridge.
 */
public final class RouteLines {
    private RouteLines() {}

    /** One polyline per segment in {@code dim}, in route order (a route may come back to a dimension). */
    public static List<Polyline> forDimension(Route route, Dimension dim) {
        List<Polyline> lines = new ArrayList<>();
        for (Segment s : route.segments()) {
            if (s.dimension() != dim) continue;
            int n = s.points().size();
            int[] xs = new int[n];
            int[] zs = new int[n];
            for (int i = 0; i < n; i++) {
                Point p = s.points().get(i);
                xs[i] = p.x();
                zs[i] = p.z();
            }
            lines.add(new Polyline(xs, zs));
        }
        return List.copyOf(lines);
    }

    /** Floats needed to hold every quad of the line (8 per segment). */
    public static int maxFloats(Polyline line) {
        return 8 * Math.max(0, line.xs().length - 1);
    }

    /**
     * Appends one quad per segment (8 floats: four x,z corners, relative to the camera), extended by
     * {@code halfWidth} past both ends so consecutive quads overlap at the joints. Equal consecutive points
     * are skipped. The camera is subtracted in double before the cast: coordinates reach 30,000,000.
     * Returns the new write position.
     */
    public static int lineQuads(Polyline line, double camX, double camZ, double halfWidth, float[] out, int at) {
        int[] xs = line.xs();
        int[] zs = line.zs();
        for (int i = 0; i + 1 < xs.length; i++) {
            double dx = (double) xs[i + 1] - xs[i];
            double dz = (double) zs[i + 1] - zs[i];
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len == 0) continue;
            double dirX = dx / len * halfWidth;
            double dirZ = dz / len * halfWidth;
            double nx = -dirZ;
            double nz = dirX;
            double ax = xs[i] - camX - dirX;
            double az = zs[i] - camZ - dirZ;
            double bx = xs[i + 1] - camX + dirX;
            double bz = zs[i + 1] - camZ + dirZ;
            at = put(out, at, ax + nx, az + nz);
            at = put(out, at, bx + nx, bz + nz);
            at = put(out, at, bx - nx, bz - nz);
            at = put(out, at, ax - nx, az - nz);
        }
        return at;
    }

    /** One axis-aligned square of side {@code 2 * halfSize} centred on the point. */
    public static int markerQuad(int x, int z, double camX, double camZ, double halfSize, float[] out, int at) {
        double cx = x - camX;
        double cz = z - camZ;
        at = put(out, at, cx - halfSize, cz - halfSize);
        at = put(out, at, cx + halfSize, cz - halfSize);
        at = put(out, at, cx + halfSize, cz + halfSize);
        at = put(out, at, cx - halfSize, cz + halfSize);
        return at;
    }

    private static int put(float[] out, int at, double x, double z) {
        out[at] = (float) x;
        out[at + 1] = (float) z;
        return at + 2;
    }
}
