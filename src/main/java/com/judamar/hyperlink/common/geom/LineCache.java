package com.judamar.hyperlink.common.geom;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Route;
import java.util.List;
import java.util.UUID;

/** Remembers the polylines for one (route, version, dimension) so the render path allocates nothing per frame. */
public final class LineCache {
    private UUID id;
    private int version;
    private Dimension dim;
    private List<Polyline> lines = List.of();

    public List<Polyline> get(Route route, Dimension dimension) {
        if (!route.id().equals(id) || route.version() != version || dimension != dim) {
            lines = RouteLines.forDimension(route, dimension);
            id = route.id();
            version = route.version();
            dim = dimension;
        }
        return lines;
    }

    public void clear() {
        id = null;
        lines = List.of();
    }
}
