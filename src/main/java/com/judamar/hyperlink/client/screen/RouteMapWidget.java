package com.judamar.hyperlink.client.screen;

import com.judamar.hyperlink.client.xaero.RouteDraw;
import com.judamar.hyperlink.common.geom.DashCache;
import com.judamar.hyperlink.common.geom.LineCache;
import com.judamar.hyperlink.common.geom.MapProjection;
import com.judamar.hyperlink.common.geom.Polyline;
import com.judamar.hyperlink.common.geom.RouteLines;
import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Msg;
import com.judamar.hyperlink.common.model.Route;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.RotationAxis;

/** The panel's own schematic map: one route, one dimension, no terrain, so it needs no Xaero's. */
public final class RouteMapWidget {
    private static final int MARGIN = 10;
    private static final float[] ARROW = {0, -5, 4, 4, 0, 2, -4, 4};
    private static final int[] WHITE = {0xFF, 0xFF, 0xFF, 0xFF};

    private int x;
    private int y;
    private int width;
    private int height;
    private int background = 0x80000000;
    private int radius; // blocks around the player; 0 fits the whole route
    private boolean hideWhenEmpty;
    private final LineCache cache = new LineCache();
    private Optional<Route> route = Optional.empty();
    private Dimension dimension = Dimension.OVERWORLD;
    private float[] quads = new float[0];
    private float[] squares = new float[0];
    private final DashCache dashes = new DashCache();

    public RouteMapWidget(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    /** The HUD minimap: a square that follows the player, with nothing drawn when the route has no line here. */
    public void placeOnHud(int x, int y, int size, int radius, int opacityPercent) {
        this.x = x;
        this.y = y;
        this.width = size;
        this.height = size;
        this.radius = radius;
        this.background = (opacityPercent * 255 / 100) << 24;
        this.hideWhenEmpty = true;
    }

    public void show(Optional<Route> route, Dimension dimension) {
        this.route = route;
        this.dimension = dimension;
    }

    public void render(DrawContext context, TextRenderer text, float tickDelta) {
        List<Polyline> lines = route.map(r -> cache.get(r, dimension)).orElse(List.of());
        boolean empty = true;
        for (Polyline line : lines) if (line.xs().length > 0) empty = false;
        if (empty && hideWhenEmpty) return;
        context.fill( x, y, x + width, y + height, background);
        if (empty) {
            context.drawCenteredTextWithShadow(text, Text.translatable(Msg.GUI_MAP_EMPTY),
                    x + width / 2, y + height / 2 - 4, 0xAAAAAA);
            return;
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        boolean here = player != null && Dimension.fromWorldId(player.getWorld().getRegistryKey().getValue().toString())
                .filter(dimension::equals).isPresent();
        MapProjection map = radius > 0 && here
                ? new MapProjection(player.getX(), player.getZ(), Math.min(width, height) / (2.0 * radius), x, y, width, height)
                : MapProjection.fit(lines,
                here ? OptionalDouble.of(player.getX()) : OptionalDouble.empty(),
                here ? OptionalDouble.of(player.getZ()) : OptionalDouble.empty(), x, y, width, height, MARGIN);

        MatrixStack matrices = context.getMatrices();
        context.enableScissor(x, y, x + width, y + height);
        if (route.get().status() == Route.Status.DRAFT) {
            dashes.update(lines, map.scale());
            drawLines(context, map, dashes.dashes(), RouteDraw.DRAFT);
        } else {
            drawLines(context, map, lines, RouteDraw.LINE);
        }
        drawPoints(context, text, map, lines);
        if (here && map.contains(map.screenX(player.getX()), map.screenY(player.getZ()))) {
            matrices.push();
            matrices.translate(map.screenX(player.getX()), map.screenY(player.getZ()), 0);
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(player.getYaw(tickDelta) + 180));
            RouteDraw.submit(matrices.peek().getPositionMatrix(), ARROW, ARROW.length, ARROW, 0, WHITE);
            matrices.pop();
        }
        context.disableScissor();
    }

    /** Quads are in blocks around the map's centre; the matrix does the zoom. */
    private void drawLines(DrawContext context, MapProjection map, List<Polyline> lines, int[] colour) {
        MatrixStack matrices = context.getMatrices();
        int floats = 0;
        for (Polyline line : lines) floats += RouteLines.maxFloats(line);
        if (quads.length < floats) quads = new float[floats];
        int end = 0;
        double halfWidth = RouteDraw.LINE_WIDTH_PX / 2.0 / map.scale();
        for (Polyline line : lines) {
            double view = Math.max(width, height) / 2.0 / map.scale();
            end = RouteLines.lineQuads(line, map.centerX(), map.centerZ(), halfWidth, -view, -view, view, view, quads, end);
        }
        matrices.push();
        matrices.translate(map.screenX(map.centerX()), map.screenY(map.centerZ()), 0);
        matrices.scale((float) map.scale(), (float) map.scale(), 1);
        RouteDraw.submit(matrices.peek().getPositionMatrix(), quads, end, quads, 0, colour);
        matrices.pop();
    }

    /** Small squares on the points (one draw call), "I" and "F" on the ends: told apart without colour. */
    private void drawPoints(DrawContext context, TextRenderer text, MapProjection map, List<Polyline> lines) {
        MatrixStack matrices = context.getMatrices();
        int drawnX = Integer.MIN_VALUE;
        int drawnY = Integer.MIN_VALUE;
        int firstX = 0;
        int firstY = 0;
        int lastX = 0;
        int lastY = 0;
        boolean any = false;
        int end = 0;
        for (Polyline line : lines) {
            if (squares.length < end + 8 * line.xs().length) squares = java.util.Arrays.copyOf(squares, end + 8 * line.xs().length);
            for (int i = 0; i < line.xs().length; i++) {
                int sx = (int) Math.round(map.screenX(line.xs()[i]));
                int sy = (int) Math.round(map.screenY(line.zs()[i]));
                if (!any) {
                    firstX = sx;
                    firstY = sy;
                    any = true;
                }
                lastX = sx;
                lastY = sy;
                if (!map.contains(sx, sy)) continue;
                // skip the squares that would cover the previous one
                if (Math.abs((long) sx - drawnX) < 3 && Math.abs((long) sy - drawnY) < 3) continue;
                end = RouteLines.markerQuad(sx, sy, 0, 0, 1.5, squares, end);
                drawnX = sx;
                drawnY = sy;
            }
        }
        if (end > 0) RouteDraw.submit(matrices.peek().getPositionMatrix(), squares, end, squares, 0, WHITE);
        if (!any) return;
        if (map.contains(firstX, firstY)) context.drawTextWithShadow(text, "I", firstX - 1, firstY - 9, 0x3DDC84);
        if (map.contains(lastX, lastY)) context.drawTextWithShadow(text, "F", lastX - 2, lastY + 2, 0xFF4D4D);
    }

    /** Drops the route held for drawing: on leaving the world. */
    public void clear() {
        route = Optional.empty();
        cache.clear();
        dashes.clear();
    }
}
