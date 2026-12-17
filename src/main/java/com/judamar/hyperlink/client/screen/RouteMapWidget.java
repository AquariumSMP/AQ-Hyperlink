package com.judamar.hyperlink.client.screen;

import com.judamar.hyperlink.client.xaero.RouteDraw;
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
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.network.ClientPlayerEntity;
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

    public void render(MatrixStack matrices, TextRenderer text, float tickDelta) {
        List<Polyline> lines = route.map(r -> cache.get(r, dimension)).orElse(List.of());
        boolean empty = lines.stream().allMatch(line -> line.xs().length == 0);
        if (empty && hideWhenEmpty) return;
        DrawableHelper.fill(matrices, x, y, x + width, y + height, background);
        if (empty) {
            DrawableHelper.drawCenteredTextWithShadow(matrices, text, Text.translatable(Msg.GUI_MAP_EMPTY),
                    x + width / 2, y + height / 2 - 4, 0xAAAAAA);
            return;
        }
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        boolean here = player != null && Dimension.fromWorldId(player.world.getRegistryKey().getValue().toString())
                .filter(dimension::equals).isPresent();
        MapProjection map = radius > 0 && here
                ? new MapProjection(player.getX(), player.getZ(), Math.min(width, height) / (2.0 * radius), x, y, width, height)
                : MapProjection.fit(lines,
                here ? OptionalDouble.of(player.getX()) : OptionalDouble.empty(),
                here ? OptionalDouble.of(player.getZ()) : OptionalDouble.empty(), x, y, width, height, MARGIN);

        DrawableHelper.enableScissor(x, y, x + width, y + height);
        if (route.get().status() == Route.Status.DRAFT) {
            drawLines(matrices, map, RouteLines.dashed(lines, map.scale()), RouteDraw.DRAFT);
        } else {
            drawLines(matrices, map, lines, RouteDraw.LINE);
        }
        drawPoints(matrices, text, map, lines);
        if (here && map.contains(map.screenX(player.getX()), map.screenY(player.getZ()))) {
            matrices.push();
            matrices.translate(map.screenX(player.getX()), map.screenY(player.getZ()), 0);
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(player.getYaw(tickDelta) + 180));
            RouteDraw.submit(matrices.peek().getPositionMatrix(), ARROW, ARROW.length, ARROW, 0, WHITE);
            matrices.pop();
        }
        DrawableHelper.disableScissor();
    }

    /** Quads are in blocks around the map's centre; the matrix does the zoom. */
    private void drawLines(MatrixStack matrices, MapProjection map, List<Polyline> lines, int[] colour) {
        int floats = 0;
        for (Polyline line : lines) floats += RouteLines.maxFloats(line);
        if (quads.length < floats) quads = new float[floats];
        int end = 0;
        double halfWidth = RouteDraw.LINE_WIDTH_PX / 2.0 / map.scale();
        for (Polyline line : lines) {
            end = RouteLines.lineQuads(line, map.centerX(), map.centerZ(), halfWidth, quads, end);
        }
        matrices.push();
        matrices.translate(map.screenX(map.centerX()), map.screenY(map.centerZ()), 0);
        matrices.scale((float) map.scale(), (float) map.scale(), 1);
        RouteDraw.submit(matrices.peek().getPositionMatrix(), quads, end, quads, 0, colour);
        matrices.pop();
    }

    /** Small squares on the points, "I" and "F" on the ends: told apart without colour. */
    private void drawPoints(MatrixStack matrices, TextRenderer text, MapProjection map, List<Polyline> lines) {
        int drawnX = Integer.MIN_VALUE;
        int drawnY = Integer.MIN_VALUE;
        int[] first = null;
        int[] last = null;
        for (Polyline line : lines) {
            for (int i = 0; i < line.xs().length; i++) {
                int sx = (int) Math.round(map.screenX(line.xs()[i]));
                int sy = (int) Math.round(map.screenY(line.zs()[i]));
                if (first == null) first = new int[] {sx, sy};
                last = new int[] {sx, sy};
                // one draw call per square: skip the ones that would cover the previous one
                if (Math.abs((long) sx - drawnX) < 3 && Math.abs((long) sy - drawnY) < 3) continue;
                DrawableHelper.fill(matrices, sx - 1, sy - 1, sx + 2, sy + 2, 0xFFFFFFFF);
                drawnX = sx;
                drawnY = sy;
            }
        }
        if (first == null) return;
        text.drawWithShadow(matrices, "I", first[0] - 1, first[1] - 9, 0x3DDC84);
        text.drawWithShadow(matrices, "F", last[0] - 2, last[1] + 2, 0xFF4D4D);
    }
}
