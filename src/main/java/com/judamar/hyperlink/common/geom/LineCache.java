package com.judamar.hyperlink.common.geom;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Route;
import java.util.List;

/** Remembers the polylines for one (route, dimension) so the render path allocates nothing per frame. */
public final class LineCache {
    private Route cached; // by identity: a draft changes without changing its version
    private Dimension dim;
    private List<Polyline> lines = List.of();

    public List<Polyline> get(Route route, Dimension dimension) {
        if (route != cached || dimension != dim) {
            lines = RouteLines.forDimension(route, dimension);
            cached = route;
            dim = dimension;
        }
        return lines;
    }

    public void clear() {
        cached = null;
        lines = List.of();
    }
}
