package com.fimkov.witchsatelier.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/**
 * Lines of ink worked out once and kept: debug quads (position and colour) round an origin. They are drawn either from
 * the graphics card (a vertex buffer drawn with the same render type, shader and matrices the per-frame quads had),
 * or copied into the frame's own buffer as the per-frame quads were, only without working them out again.
 *
 * <p>A colour that changes over time (a breathing glow) is left out of the quads (they are white) and given at draw
 * time: as the shader's colour, which the shader multiplies in exactly as it would the quads' own colour, or written
 * into the copied quads.
 */
final class InkMesh implements AutoCloseable {
    static final RenderType TYPE = RenderType.debugQuads();
    private static ByteBufferBuilder scratch;

    /** Where the quads' coordinates are counted from, in whatever space the caller builds them. */
    final double ox, oy, oz;
    /** x, y, z per corner, relative to the origin. */
    private final float[] pos;
    /** ARGB per corner; null when all are white. */
    private final int[] col;
    private VertexBuffer vbo;

    private InkMesh(float[] pos, int[] col, double ox, double oy, double oz) {
        this.pos = pos;
        this.col = col;
        this.ox = ox;
        this.oy = oy;
        this.oz = oz;
    }

    /**
     * Whether a shader pack draws debug quads now. Each separate draw then costs the pack a whole program switch: the
     * many small meshes of Glyph Plates are copied into the frame's buffer instead (measured: Delta Winter 3, a hall of
     * 15 lamp plates 36 FPS per frame as before, 37 from the card, 42 copied), while the ink of a Windowway hub is still
     * cheapest from the card (48, 55 copied, 59 from the card).
     */
    static boolean packDraws() {
        var shader = GameRenderer.getPositionColorShader();
        return shader != null && shader.getClass().getName().startsWith("net.irisshaders.");
    }

    /** A builder of quads round an origin (a {@link VertexConsumer} taking only positions and colours). */
    static Builder builder(double ox, double oy, double oz) {
        return new Builder(ox, oy, oz);
    }

    static final class Builder implements VertexConsumer {
        final double ox, oy, oz;
        private float[] pos = new float[192];
        private int[] col = new int[64];
        private int n;
        private boolean white = true;

        private Builder(double ox, double oy, double oz) {
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
        }

        /** A corner at a point of the caller's space (made relative to the origin here). */
        void vertex(double x, double y, double z, int argb) {
            addVertex((float) (x - ox), (float) (y - oy), (float) (z - oz)).setColor(argb);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (n == col.length) {
                pos = java.util.Arrays.copyOf(pos, pos.length * 2);
                col = java.util.Arrays.copyOf(col, col.length * 2);
            }
            pos[n * 3] = x;
            pos[n * 3 + 1] = y;
            pos[n * 3 + 2] = z;
            col[n] = 0xFFFFFFFF;
            n++;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            int argb = a << 24 | r << 16 | g << 8 | b;
            col[n - 1] = argb;
            if (argb != 0xFFFFFFFF) white = false;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }

        /** The kept quads, or null when there are none. */
        InkMesh finish() {
            if (n < 4) return null;
            return new InkMesh(java.util.Arrays.copyOf(pos, n * 3), white ? null : java.util.Arrays.copyOf(col, n), ox, oy, oz);
        }
    }

    /**
     * Copies the quads into {@code out} as the per-frame quads were written: through {@code pose}, moved by
     * {@code dx,dy,dz} (the origin in the space of {@code pose}), in {@code argb} (white ones) or their own colours.
     */
    void emit(VertexConsumer out, Matrix4f pose, float dx, float dy, float dz, int argb) {
        float[] p = pos;
        for (int i = 0, v = 0; v < p.length; i++, v += 3) {
            out.addVertex(pose, p[v] + dx, p[v + 1] + dy, p[v + 2] + dz).setColor(col == null ? argb : col[i]);
        }
    }

    /**
     * The shader applied by the first {@link #draw} since {@link #begin} (null: none yet), and the projection it was
     * applied with. Later meshes set only the two uniforms that differ between them, the model-view matrix and the
     * colour, instead of applying the whole shader again (program, samplers, every uniform) for each mesh.
     */
    private static net.minecraft.client.renderer.ShaderInstance applied;
    private static final Matrix4f APPLIED_PROJECTION = new Matrix4f();
    /** Whether the light way is safe: a shader pack's programs keep uniforms of their own, so they are applied whole. */
    private static boolean light;

    /** Sets up the debug-quad render state; draw any number of meshes, then {@link #end}. */
    static void begin() {
        TYPE.setupRenderState();
        applied = null;
        light = !packDraws();
    }

    static void end() {
        if (applied != null) applied.clear();
        applied = null;
        RenderSystem.setShaderColor(1, 1, 1, 1);
        VertexBuffer.unbind();
        TYPE.clearRenderState();
    }

    private static final Matrix4f MV = new Matrix4f();

    /**
     * Draws the mesh from the graphics card with {@code modelView} moved to its origin ({@code dx,dy,dz} = origin in
     * the space of {@code modelView}) and the colour {@code argb} multiplied in (0xFFFFFFFF for the quads' own colours).
     */
    void draw(Matrix4f modelView, Matrix4f projection, float dx, float dy, float dz, int argb) {
        var shader = RenderSystem.getShader();
        if (shader == null) return;
        if (vbo == null) upload();
        float r = ((argb >> 16) & 0xFF) / 255f, g = ((argb >> 8) & 0xFF) / 255f, b = (argb & 0xFF) / 255f, a = (argb >>> 24) / 255f;
        RenderSystem.setShaderColor(r, g, b, a);
        MV.set(modelView).translate(dx, dy, dz);
        vbo.bind();
        if (!light || shader.MODEL_VIEW_MATRIX == null || shader.COLOR_MODULATOR == null) {
            vbo.drawWithShader(MV, projection, shader);
            return;
        }
        if (applied != shader || !APPLIED_PROJECTION.equals(projection)) {
            // what drawWithShader does, once: every uniform from the render state, then the program
            if (applied != null) applied.clear();
            shader.setDefaultUniforms(VertexFormat.Mode.QUADS, MV, projection, net.minecraft.client.Minecraft.getInstance().getWindow());
            shader.apply();
            applied = shader;
            APPLIED_PROJECTION.set(projection);
        } else {
            shader.MODEL_VIEW_MATRIX.set(MV);
            shader.MODEL_VIEW_MATRIX.upload();
            shader.COLOR_MODULATOR.set(r, g, b, a);
            shader.COLOR_MODULATOR.upload();
        }
        vbo.draw();
    }

    private void upload() {
        if (scratch == null) scratch = new ByteBufferBuilder(16384);
        BufferBuilder b = new BufferBuilder(scratch, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0, v = 0; v < pos.length; i++, v += 3) {
            b.addVertex(pos[v], pos[v + 1], pos[v + 2]).setColor(col == null ? 0xFFFFFFFF : col[i]);
        }
        MeshData data = b.buildOrThrow();
        vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
        vbo.bind();
        vbo.upload(data);
        VertexBuffer.unbind();
    }

    @Override
    public void close() {
        if (vbo != null) vbo.close();
        vbo = null;
    }
}
