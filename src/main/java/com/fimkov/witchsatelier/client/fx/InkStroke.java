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
 * Callers fill the shared scratch arrays and call {@link #emit} on the render thread; nothing is allocated.
 */
final class InkStroke {
    private InkStroke() {}

    static final int MAX_POINTS = 8;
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
}
