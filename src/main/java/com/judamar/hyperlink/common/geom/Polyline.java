package com.judamar.hyperlink.common.geom;

/** The x and z of one segment's points, in route order (y is irrelevant on a map). */
public record Polyline(int[] xs, int[] zs) {}
