package com.judamar.hyperlink.client.xaero;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import org.joml.Matrix4f;

/** The look of a route on any Xaero's map and the GL submit shared by the World Map and the Minimap bridges. */
final class RouteDraw {
    private RouteDraw() {}

    static final int LINE_WIDTH_PX = 2;
    static final int MARKER_HALF_PX = 3;
    private static final int[] LINE = {0x19, 0xC3, 0xE6, 0xFF};
    private static final int[] START = {0x3D, 0xDC, 0x84, 0xFF};
    private static final int[] END = {0xFF, 0x4D, 0x4D, 0xFF};

    /** Quads are x,y pairs in the matrix's units; {@code markers} holds start then end squares, 16 floats per pair. */
    static void submit(Matrix4f matrix, float[] lines, int lineEnd, float[] markers, int markerEnd) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull(); // quad winding depends on the segment direction
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        buffer.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        for (int i = 0; i < lineEnd; i += 2) vertex(buffer, matrix, lines[i], lines[i + 1], LINE);
        for (int i = 0; i < markerEnd; i += 16) {
            for (int v = 0; v < 8; v += 2) vertex(buffer, matrix, markers[i + v], markers[i + v + 1], START);
            for (int v = 8; v < 16; v += 2) vertex(buffer, matrix, markers[i + v], markers[i + v + 1], END);
        }
        BufferRenderer.drawWithGlobalProgram(buffer.end());
        RenderSystem.enableCull();
    }

    private static void vertex(BufferBuilder buffer, Matrix4f matrix, float x, float y, int[] rgba) {
        buffer.vertex(matrix, x, y, 0).color(rgba[0], rgba[1], rgba[2], rgba[3]).next();
    }
}
