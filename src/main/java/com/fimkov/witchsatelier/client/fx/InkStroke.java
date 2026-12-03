package com.fimkov.witchsatelier.client.fx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;

/**
 * Lays one ink stroke into a vertex buffer: a ribbon along the points {@link #P} (x, y, z each), half as wide as
 * {@link #W} at each point, turned about its own line to face the camera. Across it three flat bands: an ink edge
 * of fixed thickness either side and a light core between, which thins away before the ink does, so the points are
 * ink only. No texture: every vertex samples one white texel of the particle atlas.
 * <p>
 * {@link #emitGlow} lays a soft light round the same line instead: a band either side, from the stroke's edge out
 * to nothing, for an additive buffer (the glyph light under the ink).
 * <p>
 * Callers fill the shared scratch arrays and call {@link #emit} on the render thread; nothing is allocated.
 */
final class InkStroke {
    private InkStroke() {}

    static final int MAX_POINTS = 13;
    static final float[] P = new float[MAX_POINTS * 3];
    static final float[] W = new float[MAX_POINTS];

    // the previous point's four band edges: left, left core, right core, right (x, y, z each)
    private static final float[] PREV = new float[12];
    private static final float[] CUR = new float[12];

    /**
     * Emits points {@code 0..n-1}. With {@code m} null the points are relative to the camera and go straight into the
     * buffer (particles); otherwise they are in {@code m}'s space, where the camera sits at {@code cx, cy, cz}, and the
     * vertices carry an overlay and a normal too (entity buffers).
     */
    static void emit(VertexConsumer vc, Matrix4f m, int n, float cx, float cy, float cz, float edge,
                     int ink, int core, float u, float v, int light) {
        if (n < 2) return;
        for (int k = 0; k < n; k++) {
            int a = Math.max(0, k - 1) * 3, b = Math.min(n - 1, k + 1) * 3, c = k * 3;
            float tx = P[b] - P[a], ty = P[b + 1] - P[a + 1], tz = P[b + 2] - P[a + 2];
            float vx = cx - P[c], vy = cy - P[c + 1], vz = cz - P[c + 2];
            // side = tangent x toward-camera: across the stroke, in the plane facing the camera
            float sx = ty * vz - tz * vy, sy = tz * vx - tx * vz, sz = tx * vy - ty * vx;
            float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (sl < 1e-7f) {
                sx = 0;
                sy = 1;
                sz = 0;
                sl = 1;
            }
            float w = W[k], wc = Math.max(0, w - edge);
            float ox = sx / sl, oy = sy / sl, oz = sz / sl;
            float px = P[c], py = P[c + 1], pz = P[c + 2];
            CUR[0] = px - ox * w; CUR[1] = py - oy * w; CUR[2] = pz - oz * w;
            CUR[3] = px - ox * wc; CUR[4] = py - oy * wc; CUR[5] = pz - oz * wc;
            CUR[6] = px + ox * wc; CUR[7] = py + oy * wc; CUR[8] = pz + oz * wc;
            CUR[9] = px + ox * w; CUR[10] = py + oy * w; CUR[11] = pz + oz * w;
            if (k > 0) {
                band(vc, m, 0, 3, ink, u, v, light);
                if (W[k] > edge || W[k - 1] > edge) band(vc, m, 3, 6, core, u, v, light);
                band(vc, m, 6, 9, ink, u, v, light);
            }
            System.arraycopy(CUR, 0, PREV, 0, 12);
        }
    }

    /** One quad between the previous and the current point, from band edge {@code s0} to {@code s1}. */
    private static void band(VertexConsumer vc, Matrix4f m, int s0, int s1, int argb, float u, float v, int light) {
        vert(vc, m, PREV, s0, argb, u, v, light);
        vert(vc, m, PREV, s1, argb, u, v, light);
        vert(vc, m, CUR, s1, argb, u, v, light);
        vert(vc, m, CUR, s0, argb, u, v, light);
    }

    private static void vert(VertexConsumer vc, Matrix4f m, float[] at, int i, int argb, float u, float v, int light) {
        if (m == null) {
            vc.addVertex(at[i], at[i + 1], at[i + 2]).setUv(u, v).setColor(argb).setLight(light);
        } else {
            vc.addVertex(m, at[i], at[i + 1], at[i + 2]).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light).setNormal(0, 1, 0);
        }
    }

    /**
     * A soft glow round points {@code 0..n-1}: from just inside the stroke's edge (colour {@code argb}, its alpha
     * included) out {@code spread} further to clear. {@code m} null: particle vertices relative to the camera;
     * otherwise position and colour only (an additive {@code POSITION_COLOR} buffer) in {@code m}'s space.
     */
    static void emitGlow(VertexConsumer vc, Matrix4f m, int n, float cx, float cy, float cz, float spread,
                         int argb, float u, float v, int light) {
        if (n < 2 || (argb >>> 24) == 0) return;
        int clear = argb & 0xFFFFFF;
        for (int k = 0; k < n; k++) {
            int a = Math.max(0, k - 1) * 3, b = Math.min(n - 1, k + 1) * 3, c = k * 3;
            float tx = P[b] - P[a], ty = P[b + 1] - P[a + 1], tz = P[b + 2] - P[a + 2];
            float vx = cx - P[c], vy = cy - P[c + 1], vz = cz - P[c + 2];
            float sx = ty * vz - tz * vy, sy = tz * vx - tx * vz, sz = tx * vy - ty * vx;
            float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (sl < 1e-7f) {
                sx = 0;
                sy = 1;
                sz = 0;
                sl = 1;
            }
            float ox = sx / sl, oy = sy / sl, oz = sz / sl;
            float w = W[k] * 0.6f, wo = W[k] + spread * (0.35f + 0.65f * Math.min(1, W[k] / Math.max(1e-4f, spread) * 4));
            float px = P[c], py = P[c + 1], pz = P[c + 2];
            CUR[0] = px - ox * wo; CUR[1] = py - oy * wo; CUR[2] = pz - oz * wo;
            CUR[3] = px - ox * w; CUR[4] = py - oy * w; CUR[5] = pz - oz * w;
            CUR[6] = px + ox * w; CUR[7] = py + oy * w; CUR[8] = pz + oz * w;
            CUR[9] = px + ox * wo; CUR[10] = py + oy * wo; CUR[11] = pz + oz * wo;
            if (k > 0) {
                soft(vc, m, 0, 3, clear, argb, u, v, light);
                soft(vc, m, 9, 6, clear, argb, u, v, light);
            }
            System.arraycopy(CUR, 0, PREV, 0, 12);
        }
    }

    /** One quad of glow from band edge {@code out} (clear) to {@code in} (lit). */
    private static void soft(VertexConsumer vc, Matrix4f m, int out, int in, int clear, int lit, float u, float v, int light) {
        glowVert(vc, m, PREV, out, clear, u, v, light);
        glowVert(vc, m, PREV, in, lit, u, v, light);
        glowVert(vc, m, CUR, in, lit, u, v, light);
        glowVert(vc, m, CUR, out, clear, u, v, light);
    }

    private static void glowVert(VertexConsumer vc, Matrix4f m, float[] at, int i, int argb, float u, float v, int light) {
        if (m == null) vc.addVertex(at[i], at[i + 1], at[i + 2]).setUv(u, v).setColor(argb).setLight(light);
        else vc.addVertex(m, at[i], at[i + 1], at[i + 2]).setColor(argb);
    }

    private static final float[] HP = new float[MAX_POINTS * 3], HW = new float[MAX_POINTS];

    /**
     * Hatching inside the stroke just laid from points {@code 0..n-1} (still in {@link #P} and {@link #W}): {@code count}
     * short slanted pen lines across it between {@code from} and {@code to} along its length (0 tail, 1 head), each
     * as long as the stroke is wide there, in ink only, as an etching shades a flame. Same buffer conventions as
     * {@link #emit}.
     */
    static void hatch(VertexConsumer vc, Matrix4f m, int n, float cx, float cy, float cz, float from, float to, int count,
                      float lineWidth, float slant, int ink, float u, float v, int light) {
        if (n < 2 || count <= 0) return;
        System.arraycopy(P, 0, HP, 0, n * 3);
        System.arraycopy(W, 0, HW, 0, n);
        for (int h = 0; h < count; h++) {
            float f = (from + (to - from) * (h + 0.5f) / count) * (n - 1);
            int k = Math.min(n - 2, (int) f);
            float q = f - k;
            int a = k * 3, b = a + 3;
            float px = HP[a] + (HP[b] - HP[a]) * q, py = HP[a + 1] + (HP[b + 1] - HP[a + 1]) * q, pz = HP[a + 2] + (HP[b + 2] - HP[a + 2]) * q;
            float half = (HW[k] + (HW[k + 1] - HW[k]) * q) * 0.72f;
            if (half < lineWidth * 1.5f) continue;
            float tx = HP[b] - HP[a], ty = HP[b + 1] - HP[a + 1], tz = HP[b + 2] - HP[a + 2];
            float tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (tl < 1e-6f) continue;
            tx /= tl; ty /= tl; tz /= tl;
            float vx = cx - px, vy = cy - py, vz = cz - pz;
            float sx = ty * vz - tz * vy, sy = tz * vx - tx * vz, sz = tx * vy - ty * vx;
            float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (sl < 1e-7f) continue;
            sx /= sl; sy /= sl; sz /= sl;
            float lx = (sx + tx * slant) * half, ly = (sy + ty * slant) * half, lz = (sz + tz * slant) * half;
            P[0] = px - lx; P[1] = py - ly; P[2] = pz - lz;
            P[3] = px; P[4] = py; P[5] = pz;
            P[6] = px + lx; P[7] = py + ly; P[8] = pz + lz;
            W[0] = lineWidth * 0.3f;
            W[1] = lineWidth;
            W[2] = lineWidth * 0.3f;
            emit(vc, m, 3, cx, cy, cz, lineWidth * 1.01f, ink, ink, u, v, light);
        }
    }
}
