package com.judamar.hyperlink.common.model;

public record Point(int x, int y, int z) {
    public static final int MAX_HORIZONTAL = 30_000_000;
    public static final int MIN_Y = -64;
    public static final int MAX_Y = 319;

    public Point {
        if (Math.abs((long) x) > MAX_HORIZONTAL || Math.abs((long) z) > MAX_HORIZONTAL || y < MIN_Y || y > MAX_Y) {
            throw new InvalidRouteException(Errors.POINT_OUT_OF_RANGE);
        }
    }
}
