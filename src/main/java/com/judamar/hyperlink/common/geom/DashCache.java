package com.judamar.hyperlink.common.geom;

import java.util.List;

/**
 * The dashes and end markers of a draft for one (lines, zoom) pair, so a frame that changes neither allocates nothing.
 * {@code lines} must be a list that stays the same object while the draft does, such as {@link LineCache#get}'s.
 */
public final class DashCache {
    private List<Polyline> source;
    private double scale = Double.NaN;
    private List<Polyline> ends = List.of();
    private List<Polyline> dashes = List.of();

    public void update(List<Polyline> lines, double pixelsPerBlock) {
        if (lines == source && Double.compare(pixelsPerBlock, scale) == 0) return;
        source = lines;
        scale = pixelsPerBlock;
        // a draft segment may still be empty or a single point: nothing to draw there
        ends = lines.stream().filter(line -> line.xs().length >= 2).toList();
        dashes = RouteLines.dashed(ends, pixelsPerBlock);
    }

    /** The polylines with at least two points: where the start and end markers go. */
    public List<Polyline> ends() {
        return ends;
    }

    public List<Polyline> dashes() {
        return dashes;
    }

    public void clear() {
        source = null;
        scale = Double.NaN;
        ends = List.of();
        dashes = List.of();
    }
}
