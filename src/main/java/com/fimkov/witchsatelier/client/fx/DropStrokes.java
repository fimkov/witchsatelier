package com.fimkov.witchsatelier.client.fx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/**
 * What {@link DropScene} draws by hand, flat over the picture: white strokes on black (specks and bubbles, a cape, the great seal, his
 * eye), and dark on light the drop and the glare. Places are from the middle, 1 is half the picture's height.
 */
final class DropStrokes {
    private static final int CHALK = 0xF4F2F4;
    private final BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    private final float px = 2f / Minecraft.getInstance().getMainRenderTarget().height, wide = DropStage.aspect();
    /** How much of everything drawn from here on is there. */
    float all = 1;

    static DropStrokes begin() {
        DropStage.flat();
        return new DropStrokes();
    }

    void end() {
        MeshData mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        FxGlState.settle();
    }

    // ------------------------------------------------------------------------------------------------ the pen

    static float hash(float a) {
        return Mth.frac(Mth.sin(a * 12.9898f + 4.1f) * 43758.547f);
    }

    /** Smooth and random along a line, 0 to 1. */
    static float noise(float x, float seed) {
        int i = Mth.floor(x);
        float f = x - i;
        f = f * f * (3 - 2 * f);
        return Mth.lerp(f, hash(i + seed * 57.3f), hash(i + 1 + seed * 57.3f));
    }

    private void put(float x, float y, int rgb, float a) {
        b.addVertex(x, y, 0).setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Math.round(Mth.clamp(a * all, 0, 1) * 255));
    }

    void rect(float x0, float y0, float x1, float y1, int low, float lowA, int high, float highA) {
        put(x0, y0, low, lowA);
        put(x1, y0, low, lowA);
        put(x1, y1, high, highA);
        put(x0, y1, high, highA);
    }

    void fill(int rgb, float a) {
        if (a > 0.003f) rect(-wide, -1, wide, 1, rgb, a, rgb, a);
    }

    interface Way {
        void at(float u, float[] out);
    }

    private final float[] at = new float[2], next = new float[2];

    /**
     * One stroke along a way, {@code w} its half breadth. It swells and thins, runs out at both ends, and with {@code gaps} above 0
     * lifts off the paper here and there. Only what lies between {@code from} and {@code to} of it is there yet.
     */
    void stroke(Way way, int n, float w, int rgb, float a, float seed, float gaps, float from, float to, boolean round) {
        if (to <= from) return;
        float lx = 0, ly = 0, la = 0;
        float[] l = new float[8];
        for (int i = 0; i <= n; i++) {
            float u = Mth.lerp(i / (float) n, from, to);
            way.at(u, at);
            way.at(u + 0.002f, next);
            float x = at[0], y = at[1], tx = next[0] - x, ty = next[1] - y, len = Mth.sqrt(tx * tx + ty * ty);
            if (len > 1e-7f) {
                lx = -ty / len;
                ly = tx / len;
            }
            float ends = round ? 1 : Mth.sqrt(Mth.clamp(Math.min(u - from, to - u) * 7, 0, 1)), swell = 0.35f + 1.1f * noise(u * n * 0.16f, seed);
            float half = w * swell * (0.25f + 0.75f * ends), now = a * (gaps <= 0 ? 1 : Mth.clamp((noise(u * n * 0.11f + 7, seed + 3) - gaps) * 6, 0, 1));
            // thinner than the screen can show: fainter instead
            if (half < px * 0.45f) {
                now *= half / (px * 0.45f);
                half = px * 0.45f;
            }
            float out = half + px;
            float[] c = {x - lx * out, y - ly * out, x - lx * half, y - ly * half, x + lx * half, y + ly * half, x + lx * out, y + ly * out};
            if (i > 0 && (now > 0 || la > 0)) for (int k = 0; k < 3; k++) {
                float ka = k == 0 ? 0 : 1, kb = k == 2 ? 0 : 1;
                put(l[k * 2], l[k * 2 + 1], rgb, la * ka);
                put(l[k * 2 + 2], l[k * 2 + 3], rgb, la * kb);
                put(c[k * 2 + 2], c[k * 2 + 3], rgb, now * kb);
                put(c[k * 2], c[k * 2 + 1], rgb, now * ka);
            }
            l = c;
            la = now;
        }
    }

    private void chalk(Way way, int n, float w, float a, float seed, float gaps) {
        stroke(way, n, w, CHALK, a, seed, gaps, 0, 1, false);
    }

    /** A ring as a hand draws it: not quite round, and gone over more than once. */
    void ring(float x, float y, float rx, float ry, float w, float a, float seed, float gaps, float turn) {
        int n = (int) Mth.clamp(rx * 160, 12, 110);
        stroke((u, o) -> {
            float t = u * 1.04f * Mth.TWO_PI + turn, r = 1 + 0.035f * (noise(u * 6, seed) - 0.5f) * 2 + 0.02f * (u - 0.5f);
            o[0] = x + Mth.cos(t) * rx * r;
            o[1] = y + Mth.sin(t) * ry * r;
        }, n, w, CHALK, a, seed, gaps, 0, 1, true);
    }

    // ------------------------------------------------------------------------------------------------ in the dark

    /** Specks and bubbles, slowly rising past; {@code sink} is how fast one goes down among them. */
    void motes(float s, float sink, float a, int salt) {
        for (int i = 0; i < 90; i++) {
            float h = hash(i + salt), g = hash(i * 1.7f + 11 + salt), k = hash(i * 2.3f + 29 + salt), near = 0.35f + g * g * 1.3f;
            float x = ((h * 2.4f + 0.03f * s * (k - 0.5f) + 0.012f * Mth.sin(s * 0.7f + i)) % 2.4f - 1.2f) * wide;
            float y = Mth.positiveModulo(k * 2.6f + s * sink * near + 0.02f * Mth.sin(s * 0.5f + i * 2), 2.6f) - 1.3f;
            float on = a * (0.35f + 0.65f * noise(s * 0.6f + i, 5));
            if (i % 5 != 0) {
                float r = 0.0016f + 0.0026f * g;
                rect(x - r, y - r, x + r, y + r, CHALK, on * 0.8f, CHALK, on * 0.8f);
            } else bubble(x, y, (0.007f + 0.022f * g * g) * (1 + 0.06f * Mth.sin(s * 1.3f + i)), on, i + salt);
        }
    }

    /** A swarm of them close together, drifting across as one. */
    void swarm(float s, float a) {
        for (int i = 0; i < 46; i++) {
            float h = hash(i + 300), g = hash(i * 1.3f + 311), k = hash(i * 2.1f + 333), t = (h * 2 - 1), thick = 0.30f * (1 - t * t * 0.8f);
            float x = t * 1.25f + 0.05f * s + 0.02f * Mth.sin(s * 0.8f + i), y = 0.22f * Mth.sin(t * 2.6f + 0.6f) + (g + k - 1) * thick + 0.05f * s;
            bubble(x, y, 0.006f + 0.030f * g * g * k, a * (0.5f + 0.5f * k), i + 40);
        }
    }

    private void bubble(float x, float y, float r, float a, float seed) {
        ring(x, y, r, r * 0.94f, 0.0011f, a, seed, 0.18f, seed);
        if (r > 0.013f) {
            ring(x + r * 0.08f, y - r * 0.05f, r * 0.72f, r * 0.7f, 0.0008f, a * 0.7f, seed + 2, 0.42f, seed * 2);
            stroke((u, o) -> {
                float t = 2.0f + u * 1.1f;
                o[0] = x + Mth.cos(t) * r * 0.8f;
                o[1] = y + Mth.sin(t) * r * 0.8f;
            }, 8, 0.0022f, CHALK, a, seed, 0, 0, 1, false);
        }
    }

    /** An empty cape, tumbling: nothing of it but its outline, a few folds, and the fringe along its hem. */
    void cape(float s, float x, float y, float size, float a) {
        float turn = -0.25f + 0.16f * s + 0.10f * Mth.sin(s * 0.8f), over = 0.80f + 0.20f * Mth.cos(s * 0.55f), c = Mth.cos(turn), d = Mth.sin(turn);
        // the hem swings after the collar, late
        java.util.function.BiFunction<Float, Float, float[]> cloth = (u, v) -> {
            float t = u * 2 - 1, breathe = 0.09f * Mth.sin(s * 1.1f - v * 1.6f + t * 1.3f), half = 0.16f + 0.72f * (float) Math.pow(v, 0.8) + breathe * v;
            float px = t * half * over + 0.10f * v * Mth.sin(s * 0.9f - 1.2f * v), py = 0.42f - v * (0.86f - 0.22f * t * t * v) + 0.07f * v * Mth.sin(t * 5.5f + s * 0.8f);
            return new float[]{x + size * (px * c - py * d), y + size * (px * d + py * c)};
        };
        for (int side = 0; side < 2; side++) for (int twice = 0; twice < 2; twice++) {
            float u = side, off = twice * 0.018f, of = 3 + side;
            chalk((v, o) -> copy(cloth.apply(Math.abs(u - off - 0.012f * noise(v * 9, of)), v), o), 40, 0.0018f - 0.0007f * twice, a, 11 + side + twice * 5, 0.20f + 0.2f * twice);
        }
        for (int i = 0; i < 4; i++) {
            float u = 0.24f + 0.17f * i, of = i;
            stroke((v, o) -> copy(cloth.apply(u + 0.03f * Mth.sin(v * 5 + of), v), o), 30, 0.0011f, CHALK, a * 0.75f, 21 + i, 0.36f, 0.10f + 0.12f * hash(i), 0.95f - 0.35f * hash(i + 5), false);
        }
        for (int row = 0; row < 2; row++) {
            float v = 1 - row * 0.05f;
            chalk((u, o) -> copy(cloth.apply(u, v), o), 60, 0.0018f - row * 0.0007f, a, 31 + row, 0.18f + 0.2f * row);
        }
        for (int i = 0; i < 46; i++) {
            float u = (i + 0.4f * hash(i)) / 46, l = 0.05f + 0.07f * hash(i + 9), lean = 0.5f * (hash(i + 3) - 0.5f) + 0.25f * Mth.sin(s * 1.3f + i * 0.4f);
            float[] p = cloth.apply(u, 0.985f), q = cloth.apply(u, 0.90f);
            float dx = p[0] - q[0], dy = p[1] - q[1], n = Mth.sqrt(dx * dx + dy * dy) + 1e-5f;
            float ux = dx / n, uy = dy / n;
            chalk((k, o) -> {
                o[0] = p[0] + size * l * (ux * k - uy * lean * k * k);
                o[1] = p[1] + size * l * (uy * k + ux * lean * k * k);
            }, 5, 0.0014f, a * 0.9f, i, 0);
        }
        // the collar, and a cord that trails up from it
        float[] top = cloth.apply(0.5f, 0f);
        for (int i = 0; i < 3; i++) ring(top[0], top[1], size * (0.17f - 0.02f * i), size * (0.055f + 0.012f * i), 0.0014f, a * 0.8f, 50 + i, 0.3f, turn + i);
        for (int i = 0; i < 2; i++) {
            float off = i * 0.02f;
            chalk((u, o) -> {
                o[0] = top[0] + size * (off + 0.10f * u + 0.13f * u * Mth.sin(u * 7 - s * 1.0f));
                o[1] = top[1] + size * (0.04f + 0.62f * u);
            }, 30, 0.0012f, a * 0.7f, 60 + i, 0.33f);
        }
    }

    // ------------------------------------------------------------------------------------------------ he comes

    /** The black goes grey towards the bottom, as if something shone under it. */
    void dusk(float a) {
        rect(-wide, -1, wide, -0.05f, 0x9A939C, 0.72f * a, 0x9A939C, 0);
    }

    /** One long stroke of light that runs across high over them. */
    void streak(float s, float a) {
        for (int i = 0; i < 4; i++) {
            float off = i * 0.004f - 0.006f, seed = 80 + i;
            stroke((u, o) -> {
                o[0] = Mth.lerp(u, -wide, wide);
                o[1] = 0.80f + 0.03f * u + off + 0.004f * noise(u * 20, seed);
            }, 90, 0.0032f, CHALK, a, seed, 0.38f, Mth.clamp(s * 1.3f - 0.55f, 0, 1), Mth.clamp(s * 1.3f, 0, 1), false);
        }
    }

    /** The great wheel of his seal, spokes and blades and rings in rings, turning very slowly; drawn as far as {@code drawn}. */
    void wheel(float s, float x, float y, float r, float drawn, float a) {
        float turn = 0.075f * s;
        float[] rings = {1, 0.965f, 0.93f, 0.865f, 0.84f, 0.42f, 0.38f};
        for (int i = 0; i < rings.length; i++) {
            float q = rings[i] * r, seed = 100 + i;
            for (int twice = 0; twice < (i < 3 ? 2 : 1); twice++) {
                float off = twice * 0.007f;
                stroke((u, o) -> {
                    float t = turn + seed + u * Mth.TWO_PI, k = q + off + r * 0.012f * (noise(u * 14, seed) - 0.5f);
                    o[0] = x + Mth.cos(t) * k;
                    o[1] = y + Mth.sin(t) * k * 0.985f;
                }, 130, i < 2 ? 0.0026f : 0.0015f, CHALK, a * (i > 4 ? 0.7f : 1), seed + twice, i < 2 ? 0.16f : 0.30f, 0, Mth.clamp(drawn * 1.4f - i * 0.05f, 0, 1), true);
            }
        }
        // the ladder between the rims
        for (int i = 0; i < 72; i++) {
            float t = turn + i * Mth.TWO_PI / 72, l = i % 3 == 0 ? 0.84f : 0.90f;
            if (hash(i + 7) < 0.2f || i / 72f > drawn * 1.3f) continue;
            line(x + Mth.cos(t) * r * l, y + Mth.sin(t) * r * l, x + Mth.cos(t + 0.012f) * r * 0.995f, y + Mth.sin(t + 0.012f) * r * 0.995f, 0.0014f, a * 0.8f, i);
        }
        // blades that stand out from it, each drawn round once and again
        for (int i = 0; i < 21; i++) {
            float t = turn + i * Mth.TWO_PI / 21 + 0.09f * hash(i), l = r * (0.24f + 0.22f * hash(i + 4)), w = r * (0.030f + 0.022f * hash(i + 8)), on = Mth.clamp(drawn * 2.2f - 0.5f - i * 0.05f, 0, 1);
            float cx = x + Mth.cos(t) * (r * 1.0f + l * 0.36f), cy = y + Mth.sin(t) * (r * 1.0f + l * 0.36f), dx = Mth.cos(t + 0.12f * (hash(i + 2) - 0.5f)), dy = Mth.sin(t);
            for (int twice = 0; twice < 2; twice++) {
                float k = 1 - 0.28f * twice;
                stroke((u, o) -> {
                    float q = u * Mth.TWO_PI, along = Mth.cos(q) * l * 0.5f * (1 - 0.1f * (1 - k)), across = Mth.sin(q) * w * k * (1 - 0.35f * Mth.cos(q));
                    o[0] = cx + dx * along - dy * across;
                    o[1] = cy + dy * along + dx * across;
                }, 34, 0.0018f, CHALK, a * (1 - 0.35f * twice), 130 + i + twice * 20, 0.14f + 0.2f * twice, 0, on, true);
            }
            line(cx - dx * l * 0.7f, cy - dy * l * 0.7f, cx + dx * l * 0.62f, cy + dy * l * 0.62f, 0.0012f, a * 0.7f * on, 160 + i);
        }
        // and what lies within: rings of all sizes, signs in them
        for (int i = 0; i < 34; i++) {
            float t = turn * -0.6f + i * 2.399f, d = r * (0.46f + 0.33f * hash(i + 14)), q = r * (0.035f + 0.085f * hash(i + 31) * hash(i + 33)), on = a * Mth.clamp(drawn * 2 - 0.7f - i * 0.03f, 0, 1);
            float cx = x + Mth.cos(t) * d, cy = y + Mth.sin(t) * d;
            ring(cx, cy, q, q * 0.93f, 0.0014f, on, 200 + i, 0.2f, i);
            ring(cx, cy, q * 0.55f, q * 0.5f, 0.0012f, on * 0.8f, 220 + i, 0.3f, i * 2);
            if (i % 3 == 0) line(cx - q, cy - q * 0.3f, cx + q * 0.9f, cy + q * 0.4f, 0.0012f, on * 0.8f, i);
        }
        for (int i = 0; i < 9; i++) {
            float t = turn + i * Mth.TWO_PI / 9;
            line(x + Mth.cos(t) * r * 0.42f, y + Mth.sin(t) * r * 0.42f, x + Mth.cos(t + 0.18f) * r * 0.83f, y + Mth.sin(t + 0.18f) * r * 0.83f, 0.0011f, a * 0.55f * Mth.clamp(drawn * 2 - 1, 0, 1), 240 + i);
        }
    }

    void line(float x0, float y0, float x1, float y1, float w, float a, float seed) {
        float bx = (hash(seed) - 0.5f) * 0.06f * (y1 - y0), by = (hash(seed) - 0.5f) * -0.06f * (x1 - x0);
        chalk((u, o) -> {
            float k = 4 * u * (1 - u);
            o[0] = Mth.lerp(u, x0, x1) + bx * k;
            o[1] = Mth.lerp(u, y0, y1) + by * k;
        }, 10, w, a, seed, 0);
    }

    /** His eye, so near that there is nothing else: ring in ring, and light that streams out of it past her. {@code in} is how near it has come. */
    void eye(float s, float in, float a) {
        float x = 0.03f, y = 0.10f + 0.02f * Mth.sin(s * 0.9f), z = 0.72f + 0.42f * in, narrow = 1 - 0.30f * (float) Math.exp(-2.6f * Math.max(0, s - 0.55f)) * up(s, 0.35f, 0.55f) * Mth.cos(7 * Math.max(0, s - 0.55f));
        // broad grey blades first, behind everything
        for (int i = 0; i < 30; i++) {
            float t = i * 2.399f + 0.3f, out = 0.62f + 0.5f * Mth.frac(hash(i) + s * 0.42f), l = 0.7f + 0.7f * hash(i + 5), w = 0.030f + 0.075f * hash(i + 9), on = a * 0.52f * Mth.clamp((out - 0.6f) * 6, 0, 1);
            if (Mth.sin(t) > 0.55f && i % 2 == 0) continue;
            blade(x + Mth.cos(t) * out * z, y + Mth.sin(t) * out * z, t + 0.10f * (hash(i + 3) - 0.5f), l * z, w * z, on, i);
        }
        float[] r = {0.055f, 0.075f, 0.155f, 0.17f, 0.25f, 0.265f, 0.335f, 0.35f, 0.43f, 0.455f, 0.475f};
        for (int i = 0; i < r.length; i++) {
            float q = r[i] * z * (i < 2 ? narrow : i < 6 ? Mth.lerp(0.4f, 1, narrow) : 1), seed = 300 + i;
            ring(x, y, q * 1.04f, q, i % 2 == 0 ? 0.0052f : 0.0026f, a, seed, i % 2 == 0 ? 0.17f : 0.36f, seed + (i % 2 == 0 ? 0.12f : -0.09f) * s);
            // the rings are of many short strokes that go round after one another
            for (int k = 0; k < (i > 3 ? 7 : 3); k++) {
                float from = hash(seed + k * 3) * Mth.TWO_PI + (k % 2 == 0 ? 0.35f : 0.22f) * s, len = 0.3f + 0.8f * hash(seed + k), d = q * (1.03f + 0.10f * hash(k + seed * 2));
                chalk((u, o) -> {
                    o[0] = x + Mth.cos(from + u * len) * d * 1.04f;
                    o[1] = y + Mth.sin(from + u * len) * d;
                }, 16, 0.0075f * hash(seed + k + 1) + 0.0015f, a, seed + k, 0.08f);
            }
        }
        // the lids: a few heavy strokes from corner to corner
        for (int i = 0; i < 22; i++) {
            int side = i % 2 == 0 ? 1 : -1;
            float off = i / 2 * 0.013f, seed = 340 + i, h = hash(seed + 2), lift = 0.10f * (hash(seed + 5) - 0.5f), from = i < 4 ? 0 : 0.55f * h, to = i < 4 ? 1 : from + 0.45f;
            chalk((u, o) -> {
                // past the corners each runs on across the other
                float t = (from + (to - from) * u) * 2.5f - 1.25f, bow = 1 - (0.88f + 0.24f * h) * t * t;
                o[0] = x + z * (0.95f * t + 0.5f * off * t);
                o[1] = y + z * (side * (0.52f + off * 1.5f) * bow + (0.16f + lift) * t + 0.05f * (noise(u * 5 + 0.3f * s, seed) - 0.5f));
            }, 60, (0.013f - off * 0.05f) * (0.35f + 0.9f * hash(seed)), a, seed, 0.16f + off);
        }
        // light out of it, streaming past
        for (int i = 0; i < 150; i++) {
            float t = i * 2.399f + 0.2f * (hash(i + 60) - 0.5f), run = Mth.frac(hash(i + 71) + s * (0.55f + 0.5f * hash(i + 77))), from = (0.5f + 1.7f * run * run) * z, l = (0.10f + 0.75f * run) * (0.4f + hash(i + 80)), on = a * Mth.clamp(run * 5, 0, 1) * Mth.clamp((1 - run) * 4, 0, 1);
            float bend = 0.22f * (hash(i + 90) - 0.5f);
            chalk((u, o) -> {
                float d = from + l * u, q = t + bend * u;
                o[0] = x + Mth.cos(q) * d * 1.15f;
                o[1] = y + Mth.sin(q) * d;
            }, 12, (0.0016f + 0.0065f * hash(i + 85) * hash(i + 86)) * (0.6f + run), on, 400 + i, 0.05f);
        }
        // the rods under the eye, seen from below, with their beads
        for (int i = 0; i < 8; i++) {
            float t = -Mth.HALF_PI + (i - 3.5f) * 0.29f + 0.16f * (hash(i + 540) - 0.5f) + 0.05f * Mth.sin(s * 1.1f - i * 0.5f), l = 0.22f + 0.42f * hash(i + 550);
            blade(x + Mth.cos(t) * 0.5f * z, y + Mth.sin(t) * 0.5f * z, t, l * 1.2f * z, 0.045f * z, a * 0.55f, i);
            float ax = x + Mth.cos(t) * 0.56f * z, ay = y + Mth.sin(t) * 0.56f * z, bx = ax + Mth.cos(t) * l * z, by = ay + Mth.sin(t) * l * z;
            for (int e = -1; e <= 1; e += 2) {
                float w0 = 0.018f * z * e, w1 = 0.040f * z * e;
                line(ax - Mth.sin(t) * w0, ay + Mth.cos(t) * w0, bx - Mth.sin(t) * w1, by + Mth.cos(t) * w1, 0.0040f, a, 500 + i * 2 + e);
            }
            ring(bx + Mth.cos(t) * 0.05f * z, by + Mth.sin(t) * 0.05f * z, 0.062f * z, 0.060f * z, 0.0036f, a, 520 + i, 0.1f, i);
        }
    }

    private void blade(float x, float y, float t, float l, float w, float a, float seed) {
        int n = 14;
        float c = Mth.cos(t), d = Mth.sin(t), was = 0;
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n, now = w * Mth.sin(Mth.PI * (float) Math.pow(u, 0.7)) * (0.75f + 0.5f * noise(u * 5, seed));
            if (i > 0) {
                float p = (i - 1) / (float) n * l, q = u * l;
                put(x + c * p - d * was, y + d * p + c * was, 0xC4C0C6, a);
                put(x + c * p + d * was, y + d * p - c * was, 0xC4C0C6, a);
                put(x + c * q + d * now, y + d * q - c * now, 0xC4C0C6, a);
                put(x + c * q - d * now, y + d * q + c * now, 0xC4C0C6, a);
            }
            was = now;
        }
    }

    // ------------------------------------------------------------------------------------------------ in the light

    /** White, going into gold and brown clouds at the corners. */
    void glare(float s, float a) {
        int nx = 32, ny = 20;
        for (int i = 0; i < nx; i++) for (int k = 0; k < ny; k++) for (int v = 0; v < 4; v++) {
            float x = ((i + (v == 1 || v == 2 ? 1 : 0)) / (float) nx * 2 - 1), y = (k + (v > 1 ? 1 : 0)) / (float) ny * 2 - 1;
            float cloud = noise(x * 2.3f + 5 + 0.05f * s, 3) + noise(y * 2.1f + 9 - 0.04f * s, 4) + noise((x + y) * 2.7f + 20, 6) + noise((x - y) * 3.1f + 30 + 0.05f * s, 8) - 2;
            float far = Mth.sqrt(x * x + y * y * 0.92f) + 0.20f * cloud;
            put(x * wide, y, mix(mix(0xFFFDF4, 0xF6E2A2, up(far, 0.72f, 1.12f)), 0xB07C1E, up(far, 1.08f, 1.46f)), a);
        }
    }

    static int mix(int a, int b, float k) {
        k = Mth.clamp(k, 0, 1);
        return (int) Mth.lerp(k, a >> 16 & 255, b >> 16 & 255) << 16 | (int) Mth.lerp(k, a >> 8 & 255, b >> 8 & 255) << 8 | (int) Mth.lerp(k, a & 255, b & 255);
    }

    private static float up(float t, float a, float b) {
        return LabyrinthFall.up(t, a, b);
    }

    /** Dust between her and the light: small dark flecks, or bright ones. */
    void dust(float s, int n, int rgb, float a) {
        for (int i = 0; i < n; i++) {
            float h = hash(i + 700), g = hash(i + 717), k = hash(i + 733), r = 0.0018f + 0.0045f * g * g;
            float x = (Mth.frac(h + 0.006f * s * (g - 0.3f)) * 2 - 1) * wide, y = Mth.frac(k - 0.012f * s * (0.4f + g)) * 2 - 1, t = i + s * (0.3f + h);
            float c = Mth.cos(t) * r, d = Mth.sin(t) * r * 0.6f, on = a * (0.4f + 0.6f * g);
            put(x + c, y + d, rgb, on);
            put(x - d, y + c, rgb, on);
            put(x - c, y - d, rgb, on);
            put(x + d, y - c, rgb, on);
        }
    }

    /**
     * The drop as she sees it come: dark, heavy, its edge soft and never still, grey where the glare comes round it. {@code tail} is
     * how far a smaller one behind it has come away, 0 for none.
     */
    void drop(float s, float x, float y, float r, float tail, float tx, float ty, float a) {
        if (r <= 0.001f) return;
        int n = 72, rings = 9;
        float[] far = {0, 0.55f, 0.74f, 0.82f, 0.88f, 0.94f, 1.0f, 1.10f, 1.17f, 1.25f}, thick = {1, 1, 1, 1, 1, 0.98f, 0.93f, 0.80f, 0.36f, 0};
        float[][] p = new float[rings + 1][(n + 1) * 2];
        for (int k = 0; k <= rings; k++) for (int i = 0; i <= n; i++) {
            float t = i % n * Mth.TWO_PI / n;
            float edge = 1 + 0.050f * Mth.sin(2 * t + 1.1f * s) + 0.038f * Mth.sin(3 * t - 1.5f * s + 1) + 0.018f * Mth.sin(5 * t + 1.9f * s + 2) + 0.010f * Mth.sin(9 * t - 1.3f * s);
            // drawn out towards what is left behind
            float dx = tx - x, dy = ty - y, d = Mth.sqrt(dx * dx + dy * dy) + 1e-4f, along = Math.max(0, (Mth.cos(t) * dx + Mth.sin(t) * dy) / d);
            edge += tail * (float) Math.pow(along, 7) * Math.max(0, d / r - 0.75f);
            p[k][i * 2] = x + Mth.cos(t) * r * edge * far[k];
            p[k][i * 2 + 1] = y + Mth.sin(t) * r * edge * far[k];
        }
        for (int k = 0; k < rings; k++) for (int i = 0; i < n; i++) {
            int in = tone(far[k]), out = tone(far[k + 1]);
            put(p[k][i * 2], p[k][i * 2 + 1], in, thick[k] * a);
            put(p[k][i * 2 + 2], p[k][i * 2 + 3], in, thick[k] * a);
            put(p[k + 1][i * 2 + 2], p[k + 1][i * 2 + 3], out, thick[k + 1] * a);
            put(p[k + 1][i * 2], p[k + 1][i * 2 + 1], out, thick[k + 1] * a);
        }
    }

    private static int tone(float far) {
        return mix(mix(0x060506, 0x1C1A1F, up(far, 0.6f, 0.95f)), 0x5D5864, up(far, 0.95f, 1.2f));
    }

    private static void copy(float[] from, float[] to) {
        to[0] = from[0];
        to[1] = from[1];
    }
}
