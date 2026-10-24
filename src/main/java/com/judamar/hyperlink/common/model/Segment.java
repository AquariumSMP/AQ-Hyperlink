package com.judamar.hyperlink.common.model;

import java.util.List;

public record Segment(Dimension dimension, List<Point> points) {
    public Segment {
        points = List.copyOf(points);
    }
}
