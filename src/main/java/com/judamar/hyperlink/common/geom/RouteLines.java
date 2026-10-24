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

    /** Every segment, no viewport: see the overload with a rectangle. */
    public static int lineQuads(Polyline line, double camX, double camZ, double halfWidth, float[] out, int at) {
        double inf = Double.POSITIVE_INFINITY;
        return lineQuads(line, camX, camZ, halfWidth, -inf, -inf, inf, inf, out, at);
    }

    /**
     * Appends one quad per drawn segment (8 floats: four x,z corners, relative to the camera), extended by
     * {@code halfWidth} past both ends so consecutive quads overlap at the joints. The camera is subtracted in
     * double before the cast: coordinates reach 30,000,000.
     *
     * <p>Segments whose box, grown by the line width, lies outside {@code [minX,maxX] x [minZ,maxZ]} (offsets
     * from the camera) are skipped, and runs of points closer together than the line is wide are drawn as one
     * segment: at that scale they are one dot. The last point is always reached. Equal points are skipped.
     * Returns the new write position.
     */
    public static int lineQuads(Polyline line, double camX, double camZ, double halfWidth,
                                double minX, double minZ, double maxX, double maxZ, float[] out, int at) {
        int[] xs = line.xs();
        int[] zs = line.zs();
        int n = xs.length;
        double mergeBelow = 4 * halfWidth * halfWidth; // squared: closer than twice the half width
        double reach = halfWidth * 1.5; // a cap corner can sit up to sqrt(2) * halfWidth away on an axis
        int anchor = 0;
        for (int i = 1; i < n; i++) {
            double dx = (double) xs[i] - xs[anchor];
            double dz = (double) zs[i] - zs[anchor];
            double d2 = dx * dx + dz * dz;
            if (d2 == 0) continue;
            if (d2 < mergeBelow && i < n - 1) continue;
            double ax = xs[anchor] - camX;
            double az = zs[anchor] - camZ;
            double bx = xs[i] - camX;
            double bz = zs[i] - camZ;
            anchor = i;
            if (Math.max(ax, bx) + reach < minX || Math.min(ax, bx) - reach > maxX
                    || Math.max(az, bz) + reach < minZ || Math.min(az, bz) - reach > maxZ) {
                continue;
            }
            double len = Math.sqrt(d2);
            double dirX = dx / len * halfWidth;
            double dirZ = dz / len * halfWidth;
            double nx = -dirZ;
            double nz = dirX;
            at = put(out, at, ax - dirX + nx, az - dirZ + nz);
            at = put(out, at, bx + dirX + nx, bz + dirZ + nz);
            at = put(out, at, bx + dirX - nx, bz + dirZ - nz);
            at = put(out, at, ax - dirX - nx, az - dirZ - nz);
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
