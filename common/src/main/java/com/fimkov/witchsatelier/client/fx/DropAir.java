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

    /** White, going into gold at the corners: what is over her when she looks up into the light. */
    static void glare(float s, float a) {
        if (a <= 0.003f) return;
        DropStage.flat();
        float wide = DropStage.aspect();
        BufferBuilder b = begin();
        int nx = 112, ny = 64;
        for (int i = 0; i < nx; i++) for (int k = 0; k < ny; k++) for (int v = 0; v < 4; v++) {
            float x = (i + (v == 1 || v == 2 ? 1 : 0)) / (float) nx * 2 - 1, y = (k + (v > 1 ? 1 : 0)) / (float) ny * 2 - 1;
            float cloud = Mth.sin(x * 2.1f + 0.7f + 0.10f * s) * Mth.sin(y * 1.9f + 2 - 0.08f * s) + 0.5f * Mth.sin((x + y) * 3.1f + 0.13f * s), far = Mth.sqrt(x * x + y * y * 0.92f) + 0.12f * cloud;
            put(b, x * wide, y, 0, mix(mix(0xFFFCF0, 0xF8E7AE, LabyrinthFall.up(far, 0.45f, 1.05f)), 0xCB9A38, LabyrinthFall.up(far, 0.95f, 1.6f)), a);
        }
        end(b);
    }

    // ------------------------------------------------------------------------------------------------ in the space of the scene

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

    // ------------------------------------------------------------------------------------------------ the dark

    /** Something dark with a soft paler edge, of several rounds that run into one: each is where it is in the picture and how large; {@code torn} is how ragged. */
    static void dark(float s, float[][] rounds, float torn) {
        DropStage.flat();
        float wide = DropStage.aspect();
        int nx = 192, ny = 108;
        float[][] in = new float[nx + 1][ny + 1];
        for (int i = 0; i <= nx; i++) for (int k = 0; k <= ny; k++) {
            float x = (i / (float) nx * 2 - 1) * wide, y = k / (float) ny * 2 - 1, sum = 0;
            for (float[] c : rounds) {
                if (c[2] < 0.004f) continue;
                float dx = x - c[0], dy = y - c[1], a = (float) Math.atan2(dy, dx), d = Mth.sqrt(dx * dx + dy * dy) / c[2];
                // slow waves go round it
                d *= 1 + 0.050f * Mth.sin(2 * a + 1.9f * s) + 0.035f * Mth.sin(3 * a - 2.3f * s + 1) + 0.020f * Mth.sin(5 * a + 1.3f * s + 2)
                        + torn * (0.22f * Mth.sin(4 * a + 1.1f * s + 1) + 0.13f * Mth.sin(9 * a - 0.8f * s));
                sum += 1 / Math.max(0.01f, d * d * d * d);
            }
            in[i][k] = (float) Math.pow(sum, 0.25);
        }
        BufferBuilder b = begin();
        for (int i = 0; i < nx; i++) for (int k = 0; k < ny; k++) {
            if (Math.max(Math.max(in[i][k], in[i + 1][k]), Math.max(in[i][k + 1], in[i + 1][k + 1])) < 0.80f) continue;
            for (int v = 0; v < 4; v++) {
                int p = i + (v == 1 || v == 2 ? 1 : 0), q = k + (v > 1 ? 1 : 0);
                float f = in[p][q];
                put(b, (p / (float) nx * 2 - 1) * wide, q / (float) ny * 2 - 1, 0, mix(0x6A5F66, 0x0B0809, LabyrinthFall.up(f, 0.97f, 1.22f)), LabyrinthFall.up(f, 0.80f, 1.00f));
            }
        }
        end(b);
    }
}
