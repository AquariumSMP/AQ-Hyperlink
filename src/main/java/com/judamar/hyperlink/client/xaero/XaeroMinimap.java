package com.judamar.hyperlink.client.xaero;

import com.judamar.hyperlink.client.state.ClientState;
import com.judamar.hyperlink.common.geom.DashCache;
import com.judamar.hyperlink.common.geom.LineCache;
import com.judamar.hyperlink.common.geom.Polyline;
import com.judamar.hyperlink.common.geom.RouteLines;
import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Route;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Draws the active route, and the draft dashed, on Xaero's Minimap 25.2.10. Called from {@code MinimapMixin} just before Xaero draws its
 * "over map" elements (waypoints, radar), which it positions with a rotation and a zoom taken from the handler's
 * private fields; we read the same fields so the line moves exactly like the waypoints. Those elements are drawn
 * outside the minimap's own clipping, so {@link RouteLines#minimapQuads} cuts the line to the shape itself.
 * Same rules as {@link XaeroWorldMap}: reflection only, the first failure turns drawing off.
 */
public final class XaeroMinimap {
    private XaeroMinimap() {}

    private static final Logger LOGGER = LoggerFactory.getLogger("hyperlink");

    private static volatile boolean disabled;
    private static boolean announced;
    private static Field minimapField;
    private static Method getOverMap;
    private static Field ps;
    private static Field pc;
    private static Field zoom;
    private static Field halfViewW;
    private static Field halfViewH;
    private static Field circle;
    private static final LineCache CACHE = new LineCache();
    private static final LineCache DRAFT_CACHE = new LineCache();
    private static final DashCache DASHES = new DashCache();
    private static float[] lineQuads = new float[0];
    private static float[] markerQuads = new float[0];

    /** Never throws into Xaero's render path. {@code dimensionKey} is the dimension the minimap is showing. */
    public static void drawRoute(Object minimapRenderer, MatrixStack matrices, Object renderPos, Object dimensionKey) {
        if (disabled) return;
        try {
            draw(minimapRenderer, matrices, renderPos, dimensionKey);
        } catch (Exception | LinkageError e) {
            disabled = true;
            LOGGER.error("Hyperlink: Xaero's Minimap drawing disabled: {}", e.toString(), e);
        }
    }

    private static void draw(Object renderer, MatrixStack matrices, Object renderPos, Object dimensionKey)
            throws ReflectiveOperationException {
        Optional<Route> active = ClientState.catalog().active();
        Optional<Route> draft = ClientState.draft();
        if ((active.isEmpty() && draft.isEmpty()) || !(renderPos instanceof Vec3d pos) || !(dimensionKey instanceof RegistryKey<?> key)) return;
        Optional<Dimension> dim = Dimension.fromWorldId(key.getValue().toString());
        if (dim.isEmpty()) return;
        List<Polyline> lines = active.map(r -> CACHE.get(r, dim.get())).orElse(List.of());
        // a draft segment may still be empty or a single point: nothing to draw there
        List<Polyline> draftLines = draft.map(r -> DRAFT_CACHE.get(r, dim.get())).orElse(List.of());
        if (lines.isEmpty() && draftLines.stream().noneMatch(line -> line.xs().length >= 2)) return;

        resolve(renderer.getClass());
        Object handler = getOverMap.invoke(minimapField.get(renderer));
        double sin = ps.getDouble(handler);
        double cos = pc.getDouble(handler);
        double scale = zoom.getDouble(handler);
        if (!(scale > 0) || Double.isInfinite(scale) || Double.isNaN(sin) || Double.isNaN(cos)) return;
        boolean round = circle.getBoolean(handler);
        double halfW = halfViewW.getInt(handler);
        double halfH = halfViewH.getInt(handler);

        // Framebuffer pixels per unit of the matrix Xaero draws its elements in.
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        double pxPerUnit = Math.abs(matrix.m00()) * MinecraftClient.getInstance().getWindow().getScaleFactor();
        if (!(pxPerUnit > 0) || Double.isInfinite(pxPerUnit)) return;
        double halfWidth = RouteDraw.LINE_WIDTH_PX / 2.0 / pxPerUnit;
        double markerHalf = RouteDraw.MARKER_HALF_PX / pxPerUnit;

        if (!announced) {
            announced = true;
            LOGGER.info("Hyperlink: drawing routes on Xaero's Minimap");
        }
        View view = new View(pos, sin, cos, scale, halfWidth, markerHalf, round, halfW, halfH);
        DASHES.update(draftLines, scale * pxPerUnit);
        submit(matrix, lines, lines, RouteDraw.LINE, view);
        submit(matrix, DASHES.dashes(), DASHES.ends(), RouteDraw.DRAFT, view);
    }

    /** What the minimap shows this frame. */
    private record View(Vec3d pos, double sin, double cos, double scale, double halfWidth, double markerHalf,
                        boolean round, double halfW, double halfH) {}

    /** Strokes {@code strokes} and marks both ends of each of {@code ends}. */
    private static void submit(Matrix4f matrix, List<Polyline> strokes, List<Polyline> ends, int[] colour, View v) {
        if (ends.isEmpty()) return;
        int lineFloats = 0;
        for (Polyline line : strokes) lineFloats += RouteLines.maxFloats(line);
        if (lineQuads.length < lineFloats) lineQuads = new float[lineFloats];
        if (markerQuads.length < 16 * ends.size()) markerQuads = new float[16 * ends.size()];
        int lineEnd = 0;
        int markerEnd = 0;
        for (Polyline line : strokes) {
            lineEnd = RouteLines.minimapQuads(line, v.pos.x, v.pos.z, v.sin, v.cos, v.scale, v.halfWidth, v.round,
                    v.halfW, v.halfH, lineQuads, lineEnd);
        }
        for (Polyline line : ends) {
            int last = line.xs().length - 1;
            markerEnd = marker(line.xs()[0], line.zs()[0], v, markerEnd);
            markerEnd = marker(line.xs()[last], line.zs()[last], v, markerEnd);
        }
        RouteDraw.submit(matrix, lineQuads, lineEnd, markerQuads, markerEnd, colour);
    }

    /** A marker pair always takes 16 floats (start, end); a marker outside the shape becomes a zero-area quad. */
    private static int marker(int x, int z, View v, int at) {
        int end = RouteLines.minimapMarker(x, z, v.pos.x, v.pos.z, v.sin, v.cos, v.scale, v.markerHalf, v.round,
                v.halfW, v.halfH, markerQuads, at);
        if (end != at) return end;
        java.util.Arrays.fill(markerQuads, at, at + 8, 0f);
        return at + 8;
    }

    private static void resolve(Class<?> rendererClass) throws ReflectiveOperationException {
        if (circle != null) return;
        Field minimap = field(rendererClass, "minimap");
        Method overMap = minimap.getType().getMethod("getOverMapRendererHandler");
        Class<?> handler = overMap.getReturnType();
        ps = field(handler, "ps");
        pc = field(handler, "pc");
        zoom = field(handler, "zoom");
        halfViewW = field(handler, "halfViewW");
        halfViewH = field(handler, "halfViewH");
        minimapField = minimap;
        getOverMap = overMap;
        circle = field(handler, "circle"); // last: it marks the whole lookup as done
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException next) {
                // keep climbing
            }
        }
        throw new NoSuchFieldException(owner.getName() + "." + name);
    }
}
