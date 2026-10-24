package com.judamar.hyperlink.client.xaero;

import com.judamar.hyperlink.client.state.ClientState;
import com.judamar.hyperlink.common.geom.LineCache;
import com.judamar.hyperlink.common.geom.Polyline;
import com.judamar.hyperlink.common.geom.RouteLines;
import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Route;
import com.mojang.blaze3d.systems.RenderSystem;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.registry.RegistryKey;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Draws the active route on Xaero's World Map 1.39.12. Called from {@code GuiMapMixin} just before Xaero draws
 * its map elements, where the matrix already maps "blocks from the camera" to the screen (Xaero draws the player
 * arrow at {@code playerX - cameraX}), so zoom and panning come for free. Xaero's classes are not on our
 * classpath: its private fields are read by reflection, and the first failure turns drawing off for the session.
 */
public final class XaeroWorldMap {
    private XaeroWorldMap() {}

    private static final Logger LOGGER = LoggerFactory.getLogger("hyperlink");

    private static final int LINE_WIDTH_PX = 2;
    private static final int MARKER_HALF_PX = 3;
    private static final int[] LINE = {0x19, 0xC3, 0xE6, 0xFF};
    private static final int[] START = {0x3D, 0xDC, 0x84, 0xFF};
    private static final int[] END = {0xFF, 0x4D, 0x4D, 0xFF};

    /** {@code -Dhyperlink.xaero.profile=true} logs the mean cost of a drawn frame every 600 frames (RNF-006). */
    private static final boolean PROFILE = Boolean.getBoolean("hyperlink.xaero.profile");
    private static long profileNanos;
    private static int profileFrames;

    private static volatile boolean disabled;
    private static boolean announced;
    private static Field cameraX;
    private static Field cameraZ;
    private static Field scale;
    private static Field mapProcessor;
    private static Method getMapWorld;
    private static Method getCurrentDimensionId;
    private static final LineCache CACHE = new LineCache();
    private static float[] lineQuads = new float[0];
    private static float[] markerQuads = new float[0];

    /** Never throws into Xaero's render path (CA-005.2). */
    public static void drawRoute(Object guiMap, MatrixStack matrices) {
        if (disabled) return;
        try {
            long start = PROFILE ? System.nanoTime() : 0;
            if (draw(guiMap, matrices) && PROFILE) profile(System.nanoTime() - start);
        } catch (Exception | LinkageError e) {
            disabled = true;
            LOGGER.error("Hyperlink: Xaero's World Map drawing disabled: {}", e.toString(), e);
        }
    }

    private static void profile(long nanos) {
        profileNanos += nanos;
        if (++profileFrames == 600) {
            LOGGER.info("Hyperlink: route drawing on Xaero's World Map averages {} us per frame over {} frames",
                    String.format("%.1f", profileNanos / 1_000.0 / profileFrames), profileFrames);
            profileNanos = 0;
            profileFrames = 0;
        }
    }

    /** Returns whether anything was submitted to the GPU. */
    private static boolean draw(Object guiMap, MatrixStack matrices) throws ReflectiveOperationException {
        Optional<Route> active = ClientState.catalog().active();
        if (active.isEmpty()) return false;
        resolve(guiMap.getClass());

        double zoom = scale.getDouble(guiMap);
        if (!(zoom > 0) || Double.isInfinite(zoom)) return false;
        Object mapWorld = getMapWorld.invoke(mapProcessor.get(guiMap));
        if (mapWorld == null) return false;
        Object dimensionKey = getCurrentDimensionId.invoke(mapWorld);
        if (!(dimensionKey instanceof RegistryKey<?> key)) return false;
        Optional<Dimension> dim = Dimension.fromWorldId(key.getValue().toString());
        if (dim.isEmpty()) return false;
        List<Polyline> lines = CACHE.get(active.get(), dim.get());
        if (lines.isEmpty()) return false;

        // Framebuffer pixels per local unit (one block): the matrix gives GUI pixels, the window scale gives the rest.
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        double pxPerBlock = Math.abs(matrix.m00()) * MinecraftClient.getInstance().getWindow().getScaleFactor();
        if (!(pxPerBlock > 0) || Double.isInfinite(pxPerBlock)) return false;
        double halfWidth = LINE_WIDTH_PX / 2.0 / pxPerBlock;
        double markerHalf = MARKER_HALF_PX / pxPerBlock;

        double camX = cameraX.getDouble(guiMap);
        double camZ = cameraZ.getDouble(guiMap);
        // Visible area in blocks around the camera, one extra screen on each side so a wrong guess hides nothing.
        var window = MinecraftClient.getInstance().getWindow();
        double viewX = window.getFramebufferWidth() / pxPerBlock;
        double viewZ = window.getFramebufferHeight() / pxPerBlock;
        int lineFloats = 0;
        for (Polyline line : lines) lineFloats += RouteLines.maxFloats(line);
        if (lineQuads.length < lineFloats) lineQuads = new float[lineFloats];
        if (markerQuads.length < 16 * lines.size()) markerQuads = new float[16 * lines.size()];
        int lineEnd = 0;
        int markerEnd = 0;
        for (Polyline line : lines) {
            lineEnd = RouteLines.lineQuads(line, camX, camZ, halfWidth, -viewX, -viewZ, viewX, viewZ, lineQuads, lineEnd);
            int last = line.xs().length - 1;
            markerEnd = RouteLines.markerQuad(line.xs()[0], line.zs()[0], camX, camZ, markerHalf, markerQuads, markerEnd);
            markerEnd = RouteLines.markerQuad(line.xs()[last], line.zs()[last], camX, camZ, markerHalf, markerQuads, markerEnd);
        }

        if (!announced) {
            announced = true;
            LOGGER.info("Hyperlink: drawing the active route on Xaero's World Map");
        }
        submit(matrix, lineEnd, markerEnd);
        return true;
    }

    private static void submit(Matrix4f matrix, int lineEnd, int markerEnd) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull(); // quad winding depends on the segment direction
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        buffer.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        for (int i = 0; i < lineEnd; i += 2) vertex(buffer, matrix, lineQuads[i], lineQuads[i + 1], LINE);
        // markers: start then end square of every polyline, 16 floats per pair
        for (int i = 0; i < markerEnd; i += 16) {
            for (int v = 0; v < 8; v += 2) vertex(buffer, matrix, markerQuads[i + v], markerQuads[i + v + 1], START);
            for (int v = 8; v < 16; v += 2) vertex(buffer, matrix, markerQuads[i + v], markerQuads[i + v + 1], END);
        }
        BufferRenderer.drawWithGlobalProgram(buffer.end());
        RenderSystem.enableCull();
    }

    private static void vertex(BufferBuilder buffer, Matrix4f matrix, float x, float z, int[] rgba) {
        buffer.vertex(matrix, x, z, 0).color(rgba[0], rgba[1], rgba[2], rgba[3]).next();
    }

    private static void resolve(Class<?> guiMapClass) throws ReflectiveOperationException {
        if (scale != null) return;
        cameraX = field(guiMapClass, "cameraX");
        cameraZ = field(guiMapClass, "cameraZ");
        mapProcessor = field(guiMapClass, "mapProcessor");
        Method world = mapProcessor.getType().getMethod("getMapWorld");
        Method dimensionId = world.getReturnType().getMethod("getCurrentDimensionId");
        getMapWorld = world;
        getCurrentDimensionId = dimensionId;
        scale = field(guiMapClass, "scale"); // last: it marks the whole lookup as done
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
}
