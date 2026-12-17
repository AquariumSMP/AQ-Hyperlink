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

    private static final int MAX_DASHES = 2000;

    /** The dashes to stroke for a draft on a map: 4 px long, 3 px apart, but never under 2 blocks (points are ints). */
    public static List<Polyline> dashed(List<Polyline> lines, double pixelsPerBlock) {
        List<Polyline> out = new ArrayList<>();
        for (Polyline line : lines) {
            out.addAll(dashes(line, Math.max(2, 4 / pixelsPerBlock), Math.max(2, 3 / pixelsPerBlock)));
        }
        return out;
    }

    /** Cuts a line into pieces of length {@code dash} separated by {@code gap} blocks, following its corners. */
    public static List<Polyline> dashes(Polyline line, double dash, double gap) {
        int[] xs = line.xs();
        int[] zs = line.zs();
        if (xs.length < 2) return List.of();
        double total = 0;
        for (int i = 1; i < xs.length; i++) total += Math.hypot((double) xs[i] - xs[i - 1], (double) zs[i] - zs[i - 1]);
        // shortcut: a very long line gets longer dashes instead of millions of them; clip to the view if that shows
        double stretch = Math.max(1, total / (MAX_DASHES * (dash + gap)));
        dash *= stretch;
        gap *= stretch;

        List<Polyline> out = new ArrayList<>();
        List<int[]> piece = new ArrayList<>();
        piece.add(new int[] {xs[0], zs[0]});
        boolean on = true;
        double left = dash; // blocks to the next cut
        for (int i = 1; i < xs.length; i++) {
            double dx = (double) xs[i] - xs[i - 1];
            double dz = (double) zs[i] - zs[i - 1];
            double length = Math.hypot(dx, dz);
            double done = 0;
            while (length - done > left) {
                done += left;
                int[] cut = {(int) Math.round(xs[i - 1] + dx * done / length), (int) Math.round(zs[i - 1] + dz * done / length)};
                if (on) {
                    piece.add(cut);
                    emit(piece, out);
                }
                piece.clear();
                on = !on;
                if (on) piece.add(cut);
                left = on ? dash : gap;
            }
            left -= length - done;
            if (on) piece.add(new int[] {xs[i], zs[i]});
        }
        if (on) emit(piece, out);
        return out;
    }

    private static void emit(List<int[]> piece, List<Polyline> out) {
        if (piece.size() < 2) return;
        out.add(new Polyline(piece.stream().mapToInt(p -> p[0]).toArray(), piece.stream().mapToInt(p -> p[1]).toArray()));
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

    /**
     * Like {@link #lineQuads} for Xaero's Minimap, where the map is rotated and zoomed around its centre and shows a
     * square or a circle: a block at offset {@code (dx, dz)} from the player lands at
     * {@code x' = (ps*dx - pc*dz)*zoom, y' = (pc*dx + ps*dz)*zoom} (Xaero's own formula for its radar elements),
     * and everything outside {@code |x'| <= halfW, |y'| <= halfH} (or the circle of radius {@code halfW}) is cut off.
     * {@code halfWidth} is in the same output units. A cut end gets no cap, so the line stops on the edge.
     */
    public static int minimapQuads(Polyline line, double camX, double camZ, double ps, double pc, double zoom,
                                   double halfWidth, boolean circle, double halfW, double halfH, float[] out, int at) {
        int[] xs = line.xs();
        int[] zs = line.zs();
        int n = xs.length;
        double mergeBelow = 4 * halfWidth * halfWidth;
        double[] t = new double[2];
        double ax = 0;
        double ay = 0;
        for (int i = 0; i < n; i++) {
            double dx = xs[i] - camX;
            double dz = zs[i] - camZ;
            double bx = (ps * dx - pc * dz) * zoom;
            double by = (pc * dx + ps * dz) * zoom;
            if (i == 0) {
                ax = bx;
                ay = by;
                continue;
            }
            double sx = bx - ax;
            double sy = by - ay;
            double d2 = sx * sx + sy * sy;
            if (!(d2 > 0) || (d2 < mergeBelow && i < n - 1)) continue; // also drops NaN
            if (clip(ax, ay, sx, sy, circle, halfW, halfH, t)) {
                double len = Math.sqrt(d2);
                double dirX = sx / len * halfWidth;
                double dirY = sy / len * halfWidth;
                double nx = -dirY;
                double ny = dirX;
                double startCap = t[0] == 0 ? 1 : 0;
                double endCap = t[1] == 1 ? 1 : 0;
                double x0 = ax + sx * t[0] - dirX * startCap;
                double y0 = ay + sy * t[0] - dirY * startCap;
                double x1 = ax + sx * t[1] + dirX * endCap;
                double y1 = ay + sy * t[1] + dirY * endCap;
                at = put(out, at, x0 + nx, y0 + ny);
                at = put(out, at, x1 + nx, y1 + ny);
                at = put(out, at, x1 - nx, y1 - ny);
                at = put(out, at, x0 - nx, y0 - ny);
            }
            ax = bx;
            ay = by;
        }
        return at;
    }

    /** The marker square for {@link #minimapQuads}, or nothing if its centre is outside the shape. */
    public static int minimapMarker(int x, int z, double camX, double camZ, double ps, double pc, double zoom,
                                    double halfSize, boolean circle, double halfW, double halfH, float[] out, int at) {
        double dx = x - camX;
        double dz = z - camZ;
        double mx = (ps * dx - pc * dz) * zoom;
        double my = (pc * dx + ps * dz) * zoom;
        boolean inside = circle ? mx * mx + my * my <= halfW * halfW : Math.abs(mx) <= halfW && Math.abs(my) <= halfH;
        if (!inside) return at;
        at = put(out, at, mx - halfSize, my - halfSize);
        at = put(out, at, mx + halfSize, my - halfSize);
        at = put(out, at, mx + halfSize, my + halfSize);
        return put(out, at, mx - halfSize, my + halfSize);
    }

    /** The part {@code [t[0], t[1]]} of {@code a + t*s}, {@code 0 <= t <= 1}, inside the shape; false if none. */
    private static boolean clip(double ax, double ay, double sx, double sy, boolean circle,
                                double halfW, double halfH, double[] t) {
        t[0] = 0;
        t[1] = 1;
        if (circle) {
            double a = sx * sx + sy * sy;
            double b = 2 * (ax * sx + ay * sy);
            double c = ax * ax + ay * ay - halfW * halfW;
            double disc = b * b - 4 * a * c;
            if (!(disc >= 0)) return false;
            double root = Math.sqrt(disc);
            t[0] = Math.max(0, (-b - root) / (2 * a));
            t[1] = Math.min(1, (-b + root) / (2 * a));
            return t[0] <= t[1];
        }
        return slab(ax, sx, halfW, t) && slab(ay, sy, halfH, t);
    }

    /** One axis of Liang-Barsky: narrows {@code t} to where {@code |a + t*s| <= half}. */
    private static boolean slab(double a, double s, double half, double[] t) {
        if (s == 0) return Math.abs(a) <= half;
        double u = (-half - a) / s;
        double v = (half - a) / s;
        t[0] = Math.max(t[0], Math.min(u, v));
        t[1] = Math.min(t[1], Math.max(u, v));
        return t[0] <= t[1];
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
