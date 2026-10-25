package com.judamar.hyperlink.common.notice;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Point;

/** What the HUD announces: the end of a segment (with where the next one starts) or the destination. */
public record Notice(Kind kind, String routeName, int segment, Dimension nextDimension, Point next) {
    public enum Kind { SEGMENT_END, DESTINATION }

    /** {@code segment} is 1-based, as shown to the player. */
    public static Notice segmentEnd(String routeName, int segment, Dimension nextDimension, Point next) {
        return new Notice(Kind.SEGMENT_END, routeName, segment, nextDimension, next);
    }

    public static Notice destination(String routeName) {
        return new Notice(Kind.DESTINATION, routeName, 0, null, null);
    }
}
