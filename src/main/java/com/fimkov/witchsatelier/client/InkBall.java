package com.fimkov.witchsatelier.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * The glass ball of ink on the Stranger's pen, on the pen and off it. Canon (episode 1): a plain round ball, deep plum
 * with ink, one broad pink light across its upper side, a small bright glint and a lighter glow low down; no cork and no
 * neck. Painted in small cells laid over a true sphere, it is lit as a ball and not cell by cell, and its light keeps to the side
 * turned to the eye, so it slides over the glass as one walks round it.
 */
public final class InkBall {
    private InkBall() {}

    /** Cells across. */
    public static final int N = 13;
    private static final float R = N / 2f;

    private record Side(int x, int y, int z, int nx, int ny, int nz) {}

    private static final int[][] DIRS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private static final List<Side> SHELL = new ArrayList<>();

    static {
        for (int x = 0; x < N; x++) for (int y = 0; y < N; y++) for (int z = 0; z < N; z++)
            if (in(x, y, z)) for (int[] d : DIRS)
                if (!in(x + d[0], y + d[1], z + d[2])) SHELL.add(new Side(x, y, z, d[0], d[1], d[2]));
    }

    private static boolean in(int x, int y, int z) {
        float a = x + 0.5f - R, b = y + 0.5f - R, c = z + 0.5f - R;
        return a * a + b * b + c * c <= R * R + 0.2f;
    }

    /** The five tones of a ball: the deep body, the glow low in it, the pale edge, the broad light and the glint. */
    private record Tones(int deep, int glow, int edge, int light, int glint) {}

    private static final Tones CANON = new Tones(0xFF50203F, 0xFF8E3561, 0xFFBE6C92, 0xFFF0A6C3, 0xFFFFE6EF);
    private static final Tones GLASS = new Tones(0x38D9A9C0, 0x48E8BDD0, 0x80D79AB6, 0x98FBD3E2, 0xF0FFF4F8);

    private static final Tones OUTLINE = new Tones(0, 0, 0xFFD79AB6, 0xFFFBD3E2, 0xFFFFF4F8);

    private static Tones tones(int ink) {
        return new Tones(mix(ink, 0xFF120810, 0.58f), mix(ink, 0xFF120810, 0.2f), mix(ink, 0xFFFFFFFF, 0.25f), mix(ink, 0xFFFFFFFF, 0.6f), 0xFFFFF6F8);
    }

    private static int mix(int a, int b, float t) {
        int out = 0xFF000000;
        for (int s = 0; s <= 16; s += 8) out |= Math.round((a >> s & 255) * (1 - t) + (b >> s & 255) * t) << s;
        return out;
    }

    /** The ball's picture as the eye sees it: {@code x} right and {@code y} up across its face, 1 at its edge. */
    private static int paint(Tones t, float x, float y) {
        float r = (float) Math.sqrt(x * x + y * y);
        float gx = (x - 0.52f) / 0.14f, gy = (y - 0.24f) / 0.21f;
        if (gx * gx + gy * gy < 1) return t.glint;
        // the broad light: a round patch high on the left, bitten off below on the right by the dark
        float lx = x + 0.24f, ly = y - 0.4f, bx = x - 0.42f, by = y + 0.1f;
        if (lx * lx + ly * ly < 0.27f && bx * bx + by * by > 0.3f) return t.light;
        if (r > 0.86f && x < 0.45f && y > -0.6f) return t.edge;
        float wx = x - 0.12f, wy = y + 0.5f;
        if (wx * wx + wy * wy < 0.085f) return t.glow;
        return t.deep;
    }

    /**
     * Draws the ball round ({@code cx}, {@code cy}, {@code cz}), {@code size} across, all in pixels.
     *
     * @param ink  the ink's colour, or 0 for conjuring ink's own plum
     * @param fill how full it is, 0 to 1
     * @param block set down in the world, where shader packs draw all of it solid
     * @param gui  drawn flat on a screen, where the eye is straight ahead rather than at the pose's origin
     */
    public static void draw(PoseStack ps, MultiBufferSource buffers, float cx, float cy, float cz, float size, int ink, float fill, boolean gui, boolean block, int light, int overlay) {
        // a shader pack's shadows: the ball throws one from a smaller heart, or its cells would shade each other
        boolean shadow = InkCache.shadowPass();
        if (shadow) size *= 0.7f;
        Matrix4f m = ps.last().pose();
        Matrix3f back = new Matrix3f(m).invert();
        Vector3f mid = new Vector3f(cx / 16, cy / 16, cz / 16);
        // the eye, and what is up to it, in the ball's own space
        Vector3f eye = gui ? new Vector3f(0, 0, 1) : m.transformPosition(new Vector3f(mid)).negate();
        back.transform(eye).normalize();
        Vector3f up = back.transform(new Vector3f(0, gui ? -1 : 1, 0)).normalize();
        up.sub(new Vector3f(eye).mul(up.dot(eye)));
        if (up.lengthSquared() < 1e-3f) up.set(0, 0, -1).sub(new Vector3f(eye).mul(-eye.z)); // looked at from straight above
        up.normalize();
        Vector3f right = new Vector3f(up).cross(eye);
        int level = Math.round(fill * N);
        Tones wet = ink == 0 ? CANON : tones(ink);
        TextureAtlasSprite s = PenGeometry.sprite(PenGeometry.WHITE);
        Pen p = new Pen(m, ps.last().normal(), s.getU(0.5f), s.getV(0.5f), light, overlay, cx, cy, cz, size / N, shadow);
        if (level > 0) {
            VertexConsumer vc = PenGeometry.buffer(buffers);
            for (Side f : SHELL) if (f.y < level) p.side(vc, f, wet, eye, up, right);
            // the ink's own surface, seen through the empty glass above it
            float rim = (float) Math.sqrt(R * R - (level - R) * (level - R));
            if (level < N) for (int x = 0; x < N; x++) for (int z = 0; z < N; z++)
                if (Math.hypot(Math.max(0, Math.abs(x + 0.5f - R) - 0.5f), Math.max(0, Math.abs(z + 0.5f - R) - 0.5f)) < rim) p.quad(vc, new Side(x, level - 1, z, 0, 1, 0), wet.edge, 0, 1, 0, true);
        }
        if (level < N) {
            // shader packs draw what is set down as solid: there only its outline and lights are drawn, clear between
            boolean solid = block && InkMesh.packDraws();
            VertexConsumer vc = solid ? PenGeometry.buffer(buffers) : buffers.getBuffer(RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS));
            for (Side f : SHELL) if (f.y >= level) p.side(vc, f, solid ? OUTLINE : GLASS, eye, up, right);
        }
    }

    private record Pen(Matrix4f m, Matrix3f n, float u, float v, int light, int overlay, float cx, float cy, float cz, float cell, boolean all) {
        void side(VertexConsumer vc, Side f, Tones t, Vector3f eye, Vector3f up, Vector3f right) {
            float a = (f.x + 0.5f - R) / R, b = (f.y + 0.5f - R) / R, c = (f.z + 0.5f - R) / R;
            float len = (float) Math.sqrt(a * a + b * b + c * c);
            a /= len;
            b /= len;
            c /= len;
            if (!all && a * eye.x + b * eye.y + c * eye.z < -0.45f) return;
            float x = a * right.x + b * right.y + c * right.z, y = a * up.x + b * up.y + c * up.z;
            int col = paint(t, x, y);
            if (t == OUTLINE) {
                float r2 = x * x + y * y;
                if (r2 > 0.8f) col = t.edge;
                else if (col == t.edge || col == t.light && r2 < 0.42f) return; // of the broad light only its outer curve
            }
            if (col == 0) return;
            // lit as a ball, from above more than from the side: the steps between the cells must not show
            quad(vc, f, col, a * 0.5f, b * 0.5f + 0.8f, c * 0.5f, false);
        }

        void quad(VertexConsumer vc, Side f, int col, float lx, float ly, float lz, boolean level) {
            Vector3f nn = n.transform(new Vector3f(lx, ly, lz)).normalize();
            int ax = f.nx != 0 ? 0 : f.ny != 0 ? 1 : 2, sg = f.nx + f.ny + f.nz;
            for (int k = 0; k < 4; k++) {
                int i = sg > 0 ? k : 3 - k;
                int p = i == 1 || i == 2 ? 1 : 0, q = i >= 2 ? 1 : 0, o = sg > 0 ? 1 : 0;
                // the two axes after this one, in turn, so the corners run the same way round as seen from outside
                int dx = ax == 0 ? o : ax == 1 ? q : p, dy = ax == 1 ? o : ax == 2 ? q : p, dz = ax == 2 ? o : ax == 0 ? q : p;
                float x = f.x + dx - R, y = f.y + dy - R, z = f.z + dz - R;
                // the cells' corners laid out on a true sphere: shader packs light by the faces themselves, and steps
                // would show; the ink's surface stays level and ends at the glass
                float g = !level ? R / (float) Math.sqrt(x * x + y * y + z * z)
                        : Math.min(1, (float) Math.sqrt((R * R - y * y) / Math.max(1e-3f, x * x + z * z)));
                vc.addVertex(m, (cx + x * g * cell) / 16, (cy + (level ? y : y * g) * cell) / 16, (cz + z * g * cell) / 16)
                        .setColor(col).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(nn.x, nn.y, nn.z);
            }
        }
    }
}
