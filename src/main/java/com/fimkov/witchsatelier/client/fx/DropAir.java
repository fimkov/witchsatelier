package com.fimkov.witchsatelier.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** What is round the figures of {@link DropScene}: bubbles, specks, the wheel of his seal, his light, the glare, and the drop itself. */
final class DropAir {
    private DropAir() {}

    private static final ResourceLocation BUBBLE = ResourceLocation.withDefaultNamespace("textures/particle/bubble.png");

    static float hash(float a) {
        return Mth.frac(Mth.sin(a * 12.9898f + 4.1f) * 43758.547f);
    }

    private static BufferBuilder begin() {
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    private static void end(BufferBuilder b) {
        MeshData mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        FxGlState.settle();
    }

    private static void put(BufferBuilder b, float x, float y, float z, int rgb, float a) {
        b.addVertex(x, y, z).setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Math.round(Mth.clamp(a, 0, 1) * 255));
    }

    static int mix(int a, int b, float k) {
        k = Mth.clamp(k, 0, 1);
        return (int) Mth.lerp(k, a >> 16 & 255, b >> 16 & 255) << 16 | (int) Mth.lerp(k, a >> 8 & 255, b >> 8 & 255) << 8 | (int) Mth.lerp(k, a & 255, b & 255);
    }

    // ------------------------------------------------------------------------------------------------ flat over the picture

    static void fill(int rgb, float a) {
        if (a <= 0.003f) return;
        DropStage.flat();
        float w = DropStage.aspect();
        BufferBuilder b = begin();
        put(b, -w, -1, 0, rgb, a);
        put(b, w, -1, 0, rgb, a);
        put(b, w, 1, 0, rgb, a);
        put(b, -w, 1, 0, rgb, a);
        end(b);
    }

    /** Light that spreads from there: full within {@code r} of it by half, and gone at {@code r}. */
    static void glow(float x, float y, float r, int rgb, float a) {
        if (a <= 0.003f || r <= 0) return;
        DropStage.flat();
        BufferBuilder b = begin();
        int n = 48, rings = 20;
        for (int k = 0; k < rings; k++) {
            float r0 = k / (float) rings, r1 = (k + 1) / (float) rings, a0 = a * soft(r0), a1 = a * soft(r1);
            for (int i = 0; i < n; i++) {
                float c0 = Mth.cos(i * Mth.TWO_PI / n) * r, s0 = Mth.sin(i * Mth.TWO_PI / n) * r, c1 = Mth.cos((i + 1) * Mth.TWO_PI / n) * r, s1 = Mth.sin((i + 1) * Mth.TWO_PI / n) * r;
                put(b, x + c0 * r0, y + s0 * r0, 0, rgb, a0);
                put(b, x + c1 * r0, y + s1 * r0, 0, rgb, a0);
                put(b, x + c1 * r1, y + s1 * r1, 0, rgb, a1);
                put(b, x + c0 * r1, y + s0 * r1, 0, rgb, a1);
            }
        }
        end(b);
    }

    /** Her eyelids, so far open: from above and below, round, dark, with a soft edge of lashes' shade. */
    static void lids(float open, float tilt) {
        if (open >= 1.02f) return;
        DropStage.flat();
        float wide = DropStage.aspect();
        BufferBuilder b = begin();
        int n = 48;
        for (int side = -1; side <= 1; side += 2) for (int i = 0; i < n; i++) {
            float[] x = new float[2], y = new float[2];
            for (int k = 0; k < 2; k++) {
                float u = (i + k) / (float) n * 2 - 1;
                x[k] = u * wide;
                // the upper lid does most of the way
                float mid = -0.12f * (1 - open), half = side > 0 ? 1.62f * open : 1.45f * open;
                y[k] = mid + tilt * u + side * (half * (1 - 0.42f * u * u) - 0.05f);
            }
            float soft = side * (0.05f + 0.22f * open), end = side * 2.6f;
            put(b, x[0], y[0], 0, 0x0A0504, 0);
            put(b, x[1], y[1], 0, 0x0A0504, 0);
            put(b, x[1], y[1] + soft, 0, 0x0A0504, 1);
            put(b, x[0], y[0] + soft, 0, 0x0A0504, 1);
            put(b, x[0], y[0] + soft, 0, 0x0A0504, 1);
            put(b, x[1], y[1] + soft, 0, 0x0A0504, 1);
            put(b, x[1], end, 0, 0x000000, 1);
            put(b, x[0], end, 0, 0x000000, 1);
        }
        end(b);
    }

    private static float soft(float r) {
        float k = 1 - r;
        return k * k * (3 - 2 * k);
    }

    /** White, going into gold at the corners: what is over her when she looks up into the light. */
    static void glare(float s, float a) {
        if (a <= 0.003f) return;
        DropStage.flat();
        float wide = DropStage.aspect();
        BufferBuilder b = begin();
        int nx = 40, ny = 26;
        for (int i = 0; i < nx; i++) for (int k = 0; k < ny; k++) for (int v = 0; v < 4; v++) {
            float x = (i + (v == 1 || v == 2 ? 1 : 0)) / (float) nx * 2 - 1, y = (k + (v > 1 ? 1 : 0)) / (float) ny * 2 - 1;
            float cloud = Mth.sin(x * 2.1f + 0.7f + 0.10f * s) * Mth.sin(y * 1.9f + 2 - 0.08f * s) + 0.5f * Mth.sin((x + y) * 3.1f + 0.13f * s), far = Mth.sqrt(x * x + y * y * 0.92f) + 0.12f * cloud;
            put(b, x * wide, y, 0, mix(mix(0xFFFCF0, 0xF8E7AE, LabyrinthFall.up(far, 0.45f, 1.05f)), 0xCB9A38, LabyrinthFall.up(far, 0.95f, 1.6f)), a);
        }
        end(b);
    }

    // ------------------------------------------------------------------------------------------------ in the space of the scene

    /** Bubbles going up past her, each a dot picture as the game has them; {@code sinks} is how fast she goes down among them. */
    static void bubbles(DropStage.Eye eye, float s, float sinks, float a, boolean before) {
        if (a <= 0.003f) return;
        DropStage.space(eye);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, BUBBLE);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        Vector3f way = new Vector3f(eye.to()).sub(eye.at()).normalize(), right = new Vector3f(way).cross(eye.up()).normalize(), up = new Vector3f(right).cross(way);
        float mid = eye.at().distance(eye.to());
        for (int i = 0; i < 90; i++) {
            float h = hash(i + 3), g = hash(i * 1.7f + 11), k = hash(i * 2.3f + 29), size = 0.014f + 0.032f * g * g * g;
            // a few strings of small ones, the rest each by itself
            float x = i % 3 == 0 ? (hash(i / 9 + 50) - 0.5f) * 9 + 0.25f * (h - 0.5f) : (h - 0.5f) * 13, z = i % 3 == 0 ? (hash(i / 9 + 70) - 0.6f) * 8 + 0.25f * (g - 0.5f) : (g - 0.62f) * 13;
            float y = Mth.positiveModulo(k * 8 + s * (sinks + 0.25f + 5 * size), 8) - 4, wind = 0.10f * Mth.sin(s * 0.9f + i * 1.9f);
            Vector3f p = new Vector3f(x + wind, y, z + 0.10f * Mth.cos(s * 0.8f + i));
            float off = new Vector3f(p).sub(eye.at()).dot(way);
            if (off < 0.9f || off < mid != before) continue;
            float on = a * Mth.clamp(off - 0.9f, 0, 1) * Mth.clamp(1.6f - off / 9, 0.10f, 1) * Mth.clamp((4 - Math.abs(y)) * 1.5f, 0, 1);
            // the game's own is a bright blue: here there is no light to make it so
            int c = 0xF0A078;
            for (int v = 0; v < 4; v++) {
                float u = v == 1 || v == 2 ? 1 : 0, w = v > 1 ? 0 : 1;
                Vector3f q = new Vector3f(p).add(new Vector3f(right).mul((u * 2 - 1) * size)).add(new Vector3f(up).mul((1 - w * 2) * size));
                b.addVertex(q.x, q.y, q.z).setUv(u, w).setColor(c >> 16 & 255, c >> 8 & 255, c & 255, Math.round(on * 255));
            }
        }
        end(b);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
    }

    /** Small square specks that hang in the glare and turn over slowly. */
    static void specks(DropStage.Eye eye, float s, float a, int rgb) {
        if (a <= 0.003f) return;
        DropStage.space(eye);
        BufferBuilder b = begin();
        for (int i = 0; i < 70; i++) {
            float h = hash(i + 700), g = hash(i + 717), k = hash(i + 733), size = 0.010f + 0.016f * g;
            Vector3f p = new Vector3f((h - 0.5f) * 11 + 0.3f * Mth.sin(s * 0.3f + i), Mth.positiveModulo(k * 7 + 0.10f * s * (0.4f + g), 7) - 3, (hash(i + 751) - 0.5f) * 10);
            float off = p.distance(eye.at());
            if (off < 1.2f) continue;
            float t = i + s * (0.4f + h), c = Mth.cos(t) * size, d = Mth.sin(t) * size, e = Mth.sin(t * 0.7f + 2) * size, on = a * Mth.clamp(off - 1.2f, 0, 1) * (0.35f + 0.5f * g);
            put(b, p.x + c, p.y + d, p.z, rgb, on);
            put(b, p.x - d, p.y + c, p.z + e, rgb, on);
            put(b, p.x - c, p.y - d, p.z, rgb, on);
            put(b, p.x + d, p.y - c, p.z - e, rgb, on);
        }
        end(b);
    }

    // ------------------------------------------------------------------------------------------------ his seal

    /** A pen for what is drawn on a plane of its own in space: {@code px} is how much of it one dot of the screen covers. */
    private record Pen(BufferBuilder b, float px, float a, float drawn) {
        void line(float x0, float y0, float x1, float y1, float w, float on) {
            float dx = x1 - x0, dy = y1 - y0, l = Mth.sqrt(dx * dx + dy * dy);
            if (l < 1e-6f || on <= 0) return;
            float nx = -dy / l, ny = dx / l, half = Math.max(w, px * 0.45f), out = half + px, c = a * on * Math.min(1, w / (px * 0.45f));
            float[] o = {-out, -half, half, out}, t = {0, c, c, 0};
            for (int k = 0; k < 3; k++) {
                put(b, x0 + nx * o[k], y0 + ny * o[k], 0, 0xD3DDF0, t[k]);
                put(b, x0 + nx * o[k + 1], y0 + ny * o[k + 1], 0, 0xD3DDF0, t[k + 1]);
                put(b, x1 + nx * o[k + 1], y1 + ny * o[k + 1], 0, 0xD3DDF0, t[k + 1]);
                put(b, x1 + nx * o[k], y1 + ny * o[k], 0, 0xD3DDF0, t[k]);
            }
        }

        /** A ring, as far as it is drawn yet. */
        void ring(float x, float y, float r, float w, float on, float from) {
            int n = (int) Mth.clamp(r * 40, 14, 200);
            for (int i = 0; i < n; i++) {
                if (i / (float) n > drawn) break;
                float t0 = from + i * Mth.TWO_PI / n, t1 = from + (i + 1) * Mth.TWO_PI / n;
                line(x + Mth.cos(t0) * r, y + Mth.sin(t0) * r, x + Mth.cos(t1) * r, y + Mth.sin(t1) * r, w, on);
            }
        }

        void ray(float t, float r0, float r1, float w, float on) {
            line(Mth.cos(t) * r0, Mth.sin(t) * r0, Mth.cos(t) * r1, Mth.sin(t) * r1, w, on);
        }
    }

    /** The great wheel of his seal, of radius {@code r}, flat in the space {@code at}: rings, spokes, small signs, and blades that stand out from it. */
    static void seal(DropStage.Eye eye, Matrix4f at, float r, float s, float drawn, float a) {
        if (a <= 0.003f) return;
        Matrix4f m = new Matrix4f(eye.view()).mul(at);
        DropStage.space(eye);
        RenderSystem.getModelViewStack().set(m);
        RenderSystem.applyModelViewMatrix();
        float off = -m.transformPosition(new Vector3f()).z, px = off / eye.focal(Minecraft.getInstance().getMainRenderTarget().height);
        BufferBuilder b = begin();
        Pen p = new Pen(b, px, a, drawn);
        float w = 0.0042f * r, turn = 0.060f * s, in = -0.045f * s;
        for (float[] c : new float[][]{{1, 1.6f, 1}, {0.965f, 0.7f, 0.8f}, {0.80f, 1.0f, 0.9f}, {0.52f, 1.0f, 0.9f}, {0.49f, 0.6f, 0.7f}, {0.17f, 1.0f, 0.9f}, {0.09f, 0.8f, 0.9f}}) p.ring(0, 0, c[0] * r, c[1] * w, c[2], turn + c[0] * 5);
        for (int i = 0; i < 48; i++) if (i / 48f < drawn) p.ray(turn + i * Mth.TWO_PI / 48, (i % 4 == 0 ? 0.80f : 0.925f) * r, 0.965f * r, 0.6f * w, 0.7f);
        // between the spokes a sign each, of a circle, a stroke and a hook
        for (int i = 0; i < 12; i++) {
            float t = turn + (i + 0.5f) * Mth.TWO_PI / 12, d = 0.865f * r, q = 0.034f * r, x = Mth.cos(t) * d, y = Mth.sin(t) * d, cx = Mth.cos(t), cy = Mth.sin(t), on = Mth.clamp(drawn * 14 - i, 0, 1);
            if (i % 3 != 1) p.ring(x, y, q * (i % 2 == 0 ? 1 : 0.6f), 0.6f * w, on, t);
            p.line(x - cx * q * 1.4f, y - cy * q * 1.4f, x + cx * q * 1.4f, y + cy * q * 1.4f, 0.6f * w, on);
            float side = i % 2 == 0 ? 1 : -1;
            p.line(x + cx * q * 1.4f, y + cy * q * 1.4f, x + (cx * 0.7f - cy * side) * q, y + (cy * 0.7f + cx * side) * q, 0.6f * w, on);
        }
        // a star of long chords, and circles where they cross
        for (int i = 0; i < 9; i++) {
            float t0 = in + i * Mth.TWO_PI / 9, t1 = in + (i + 4) * Mth.TWO_PI / 9, l = Mth.clamp(drawn * 1.6f - 0.4f, 0, 1), x0 = Mth.cos(t0) * 0.80f * r, y0 = Mth.sin(t0) * 0.80f * r;
            p.line(x0, y0, Mth.lerp(l, x0, Mth.cos(t1) * 0.80f * r), Mth.lerp(l, y0, Mth.sin(t1) * 0.80f * r), 0.55f * w, 0.55f);
            float t = in + (i + 0.5f) * Mth.TWO_PI / 9, x = Mth.cos(t) * 0.655f * r, y = Mth.sin(t) * 0.655f * r;
            p.ring(x, y, 0.075f * r, 0.7f * w, 0.8f, t);
            p.ring(x, y, 0.035f * r, 0.5f * w, 0.7f, -t);
        }
        for (int i = 0; i < 18; i++) {
            float t = turn + i * Mth.TWO_PI / 18, l = (i % 3 == 0 ? 0.34f : 0.20f) * r * Mth.clamp(drawn * 3 - 1.4f - i * 0.03f, 0, 1), h = 0.024f * r, cx = Mth.cos(t), cy = Mth.sin(t);
            if (l <= 0) continue;
            float x0 = cx * r * 1.02f, y0 = cy * r * 1.02f, xm = cx * (r * 1.02f + l * 0.35f), ym = cy * (r * 1.02f + l * 0.35f), x1 = cx * (r * 1.02f + l), y1 = cy * (r * 1.02f + l);
            for (int side = -1; side <= 1; side += 2) {
                p.line(x0, y0, xm - cy * h * side, ym + cx * h * side, 0.7f * w, 0.9f);
                p.line(xm - cy * h * side, ym + cx * h * side, x1, y1, 0.7f * w, 0.9f);
            }
        }
        end(b);
    }

    // ------------------------------------------------------------------------------------------------ the drop

    /** A drop of radius {@code r} there: dark and glossy, slowly trembling, and drawn out by {@code tail} of its radius towards {@code from}. */
    record Drop(Vector3f at, float r, Vector3f from, float tail, float s) {
        /** Where its skin is, seen from its middle that way. */
        Vector3f skin(Vector3f way) {
            Vector3f to = new Vector3f(from).sub(at);
            if (to.lengthSquared() < 1e-8f) to.set(0, 1, 0);
            to.normalize();
            float along = way.dot(to), a = Mth.sin(2.6f * s), b = Mth.sin(3.3f * s + 1.1f);
            // now longer, now flatter, and a slower wave that goes round it
            float wave = 0.055f * a * (1.5f * along * along - 0.5f) + 0.030f * b * (way.x * way.z * 2 + way.x * way.y) + 0.018f * Mth.sin(3.9f * s + 4 * way.x + 2 * way.z);
            Vector3f p = new Vector3f(way).mul(r * (1 + wave));
            float h = Math.max(0, along), pull = h * h * h;
            return p.add(new Vector3f(to).mul(r * tail * pull * pull)).sub(new Vector3f(way).sub(new Vector3f(to).mul(along)).mul(r * 0.75f * Mth.clamp(tail, 0, 1) * h * h * h)).add(at);
        }

        private Vector3f normal(Vector3f way) {
            Vector3f side = Math.abs(way.y) < 0.9f ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0), u = new Vector3f(way).cross(side).normalize().mul(0.03f), v = new Vector3f(way).cross(u);
            Vector3f a = skin(new Vector3f(way).add(u).normalize()).sub(skin(new Vector3f(way).sub(u).normalize())), b = skin(new Vector3f(way).add(v).normalize()).sub(skin(new Vector3f(way).sub(v).normalize()));
            Vector3f n = a.cross(b).normalize();
            return n.dot(way) < 0 ? n.negate() : n;
        }

        /** {@code sun} is where its one highlight comes from. */
        void draw(Vector3f eye, Vector3f sun) {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            int nu = 72, nv = 40;
            Vector3f[][] p = new Vector3f[nu + 1][nv + 1];
            int[][] c = new int[nu + 1][nv + 1];
            for (int i = 0; i <= nu; i++) for (int j = 0; j <= nv; j++) {
                float t = i % nu * Mth.TWO_PI / nu, f = j * Mth.PI / nv;
                Vector3f way = new Vector3f(Mth.cos(t) * Mth.sin(f), Mth.cos(f), Mth.sin(t) * Mth.sin(f)), n = normal(way);
                p[i][j] = skin(way);
                Vector3f to = new Vector3f(eye).sub(p[i][j]).normalize();
                // almost black; only where one looks along it does the glare come round
                float edge = (float) Math.pow(1 - Mth.clamp(n.dot(to), 0, 1), 3.5), under = Math.max(0, n.dot(sun));
                c[i][j] = mix(mix(0x070506, 0x1A1310, under), 0xA9803A, 0.60f * edge);
            }
            BufferBuilder b = begin();
            for (int i = 0; i < nu; i++) for (int j = 0; j < nv; j++) {
                corner(b, p[i][j], c[i][j]);
                corner(b, p[i + 1][j], c[i + 1][j]);
                corner(b, p[i + 1][j + 1], c[i + 1][j + 1]);
                corner(b, p[i][j + 1], c[i][j + 1]);
            }
            // the highlight lies on the skin and bends with it
            Vector3f h = new Vector3f(eye).sub(at).normalize().add(new Vector3f(sun).normalize()).normalize(), u = new Vector3f(h).cross(0, 1, 0.01f).normalize(), v = new Vector3f(h).cross(u).normalize();
            int n = 28;
            for (int k = 0; k < 4; k++) for (int i = 0; i < n; i++) {
                float a0 = i * Mth.TWO_PI / n, a1 = (i + 1) * Mth.TWO_PI / n, k0 = k / 4f, k1 = (k + 1) / 4f;
                corner(b, spot(h, u, v, a0, k0), 0xFFF9E4);
                corner(b, spot(h, u, v, a1, k0), 0xFFF9E4);
                corner(b, spot(h, u, v, a1, k1), 0xFFF9E4);
                corner(b, spot(h, u, v, a0, k1), 0xFFF9E4);
            }
            end(b);
        }

        private Vector3f spot(Vector3f h, Vector3f u, Vector3f v, float a, float k) {
            Vector3f way = new Vector3f(h).add(new Vector3f(u).mul(Mth.cos(a) * k * 0.15f)).add(new Vector3f(v).mul(Mth.sin(a) * k * 0.075f)).normalize();
            return skin(way).sub(at).mul(1.012f).add(at);
        }

        private static void corner(BufferBuilder b, Vector3f p, int c) {
            put(b, p.x, p.y, p.z, c, 1);
        }
    }
}
