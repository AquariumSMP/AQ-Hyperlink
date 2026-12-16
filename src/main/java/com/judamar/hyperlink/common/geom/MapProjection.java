package com.judamar.hyperlink.common.geom;

import java.util.List;
import java.util.OptionalDouble;

/** World x/z to screen pixels: everything fits in the box, uniformly scaled, north (-z) up. */
public record MapProjection(double centerX, double centerZ, double scale, int boxX, int boxY, int boxW, int boxH) {
    private static final double MIN_SPAN_BLOCKS = 16;

    public static MapProjection fit(List<Polyline> lines, OptionalDouble playerX, OptionalDouble playerZ,
                                    int boxX, int boxY, int boxW, int boxH, int margin) {
        double minX = Double.POSITIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;
        for (Polyline line : lines) {
            for (int i = 0; i < line.xs().length; i++) {
                minX = Math.min(minX, line.xs()[i]);
                maxX = Math.max(maxX, line.xs()[i]);
                minZ = Math.min(minZ, line.zs()[i]);
                maxZ = Math.max(maxZ, line.zs()[i]);
            }
        }
        if (minX > maxX) {
            return new MapProjection(playerX.orElse(0), playerZ.orElse(0), 1, boxX, boxY, boxW, boxH);
        }
        if (playerX.isPresent() && playerZ.isPresent()) {
            minX = Math.min(minX, playerX.getAsDouble());
            maxX = Math.max(maxX, playerX.getAsDouble());
            minZ = Math.min(minZ, playerZ.getAsDouble());
            maxZ = Math.max(maxZ, playerZ.getAsDouble());
        }
        double scale = Math.min(Math.max(1, boxW - 2 * margin) / Math.max(MIN_SPAN_BLOCKS, maxX - minX),
                Math.max(1, boxH - 2 * margin) / Math.max(MIN_SPAN_BLOCKS, maxZ - minZ));
        return new MapProjection((minX + maxX) / 2, (minZ + maxZ) / 2, scale, boxX, boxY, boxW, boxH);
    }

    public double screenX(double worldX) {
        return boxX + boxW / 2.0 + (worldX - centerX) * scale;
    }

    public double screenY(double worldZ) {
        return boxY + boxH / 2.0 + (worldZ - centerZ) * scale;
    }

    public boolean contains(double sx, double sy) {
        return sx >= boxX && sx <= boxX + boxW && sy >= boxY && sy <= boxY + boxH;
    }
}
