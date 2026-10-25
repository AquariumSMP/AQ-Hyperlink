package com.judamar.hyperlink.common.notice;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Point;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.model.Segment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Decides, once per tick, whether the player just reached the end of a segment of the active route (RF-021) or
 * its destination (RF-022). A segment end fires when the player enters its radius, not while they stay inside;
 * leaving the radius or the dimension re-arms it. The destination fires once per activation.
 */
public final class ArrivalTracker {
    private final double radiusSquared;
    private UUID routeId;
    private boolean[] inside = new boolean[0];
    private boolean destinationDone;

    public ArrivalTracker(double radius) {
        this.radiusSquared = radius * radius;
    }

    public void reset() {
        routeId = null;
        inside = new boolean[0];
        destinationDone = false;
    }

    /**
     * {@code active} null means nothing is active and clears all state; {@code dim} null (a dimension the mod
     * does not know) just counts as being nowhere near any segment. When several notices fire in one tick the
     * furthest along the route is returned.
     */
    public Optional<Notice> update(Route active, Dimension dim, double x, double y, double z) {
        if (active == null) {
            reset();
            return Optional.empty();
        }
        if (!active.id().equals(routeId)) {
            reset();
            routeId = active.id();
        }
        List<Segment> segments = active.segments();
        if (inside.length != segments.size()) inside = new boolean[segments.size()];

        Notice fired = null;
        int last = segments.size() - 1;
        for (int i = 0; i <= last; i++) {
            Segment segment = segments.get(i);
            boolean now = dim != null && segment.dimension() == dim && !segment.points().isEmpty()
                    && near(segment.points().get(segment.points().size() - 1), x, y, z);
            boolean was = inside[i];
            inside[i] = now;
            if (!now) continue;
            if (i == last) {
                if (!destinationDone) {
                    destinationDone = true;
                    fired = Notice.destination(active.name());
                }
            } else if (!was) {
                Segment next = segments.get(i + 1);
                fired = Notice.segmentEnd(active.name(), i + 1, next.dimension(), next.points().get(0));
            }
        }
        return Optional.ofNullable(fired);
    }

    private boolean near(Point p, double x, double y, double z) {
        double dx = p.x() - x;
        double dy = p.y() - y;
        double dz = p.z() - z;
        return dx * dx + dy * dy + dz * dz <= radiusSquared;
    }
}
