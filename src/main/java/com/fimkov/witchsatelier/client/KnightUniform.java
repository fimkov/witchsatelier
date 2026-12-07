package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The Knights Moralis' attire, as the anime dresses them: a silver helmet with a beaked visor and white wings, a tall red
 * hood leaning back, black hair, a high white collar over a corded white front in a red coat, striped pauldrons, black
 * sleeves and robe, and a long red cape with a white trim that streams behind.
 * <p>
 * The body is the plain humanoid in {@link #SKIN}; the rest is drawn here in the model's own space from its posed parts,
 * so whatever pose the knight takes (casting, binding, the rite) the attire follows. Textures are drawn once in code.
 */
public final class KnightUniform {
    private KnightUniform() {}

    private static final float PX = 1 / 16f;
    public static final ResourceLocation SKIN = tex("skin");
    private static final ResourceLocation SILVER = tex("silver"), RED = tex("red"), CAPE = tex("cape"),
            WING = tex("wing"), STRIPES = tex("stripes"), BLACK = tex("black"), BEAK = tex("beak"), COLLAR = tex("collar");
    private static boolean made;

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "knight_uniform/" + name);
    }

    /** Makes the textures if they are not made yet; the body's skin is {@link #SKIN}. */
    public static ResourceLocation skin() {
        make();
        return SKIN;
    }

    /**
     * Draws the attire over a posed humanoid, in the model's space ({@code ps} as a render layer gets it). {@code t} is
     * seconds of the knight's life, for the wind; {@code drag} from -1 to 1 is how the air pulls on it as it rises (the
     * cape pulled down straight) or settles (the cape billowing).
     */
    public static void draw(PoseStack ps, MultiBufferSource buffers, int light, int overlay, HumanoidModel<?> m, float t, float drag) {
        make();
        PoseStack.Pose pose = ps.last();
        // the camera, in the model's space, to turn each sheet's face towards it for the light
        Vector3f c = new Matrix4f(pose.pose()).invert().transformPosition(new Vector3f());
        Vec3 cam = new Vec3(c.x, c.y, c.z);
        Matrix4f head = part(m.head), body = part(m.body), rArm = part(m.rightArm), lArm = part(m.leftArm);
        boolean raised = m.rightArm.xRot < -0.8f;
        Ctx x = new Ctx(pose, light, overlay, cam);

        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(SILVER));
        x.box(vc, head, -4.6f, -8.9f, -4.6f, 4.6f, -5.8f, 4.6f);

        // the visor: a beak of steel down the middle of the face to between the eyes
        vc = buffers.getBuffer(RenderType.entityCutoutNoCull(BEAK));
        Vec3 top = at(head, 0, -9.3f, -4.75f), left = at(head, -3.7f, -6.3f, -4.75f), bottom = at(head, 0, -3.0f, -5.0f),
                right = at(head, 3.7f, -6.3f, -4.75f), apex = at(head, 0, -6.4f, -6.1f);
        x.tri(vc, top, left, apex, 0.5f, 0, 0, 0.5f, 0.5f, 0.5f);
        x.tri(vc, left, bottom, apex, 0, 0.5f, 0.5f, 1, 0.5f, 0.5f);
        x.tri(vc, bottom, right, apex, 0.5f, 1, 1, 0.5f, 0.5f, 0.5f);
        x.tri(vc, right, top, apex, 1, 0.5f, 0.5f, 0, 0.5f, 0.5f);

        // the wings, swept up and out from the helmet's sides, stirring a little
        vc = buffers.getBuffer(RenderType.entityCutoutNoCull(WING));
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            float stir = 0.2f * Mth.sin(t * 1.2f + sgn);
            x.quad(vc, at(head, sgn * 4.65f, -6.0f, -1.6f), at(head, sgn * 4.65f, -8.9f, 3.0f),
                    at(head, sgn * 8.6f, -15.6f + stir, 2.2f), at(head, sgn * 10.2f, -9.2f + stir, -0.6f),
                    0, 1, 0, 0.55f, 1, 0, 1, 0.45f);
        }

        // the tall red hood on the helmet, leaning back
        vc = buffers.getBuffer(RenderType.entityCutoutNoCull(RED));
        int rings = 10, around = 20;
        Vec3[][] hood = new Vec3[rings + 1][around + 1];
        for (int j = 0; j <= rings; j++) {
            float sl = (float) j / rings;
            float cy = -8.6f - 9.8f * sl, cz = 0.4f + 3.2f * sl * sl, r = 4.5f * (float) Math.pow(1 - sl, 0.85) + 0.05f;
            for (int i = 0; i <= around; i++) {
                float an = Mth.TWO_PI * i / around;
                hood[j][i] = at(head, r * Mth.sin(an), cy, cz + r * Mth.cos(an));
            }
        }
        for (int j = 0; j < rings; j++)
            for (int i = 0; i < around; i++) {
                Vec3 a0 = hood[j][i], a1 = hood[j][i + 1], b1 = hood[j + 1][i + 1], b0 = hood[j + 1][i];
                Vec3 n = a1.subtract(a0).cross(b0.subtract(a0)).normalize();
                float mid = (j + 0.5f) / rings;
                Vec3 axis = at(head, 0, -8.6f - 9.8f * mid, 0.4f + 3.2f * mid * mid);
                if (n.dot(a0.subtract(axis)) < 0) n = n.reverse();
                x.vertex(vc, a0, (float) i / around, (float) j / rings, n);
                x.vertex(vc, a1, (float) (i + 1) / around, (float) j / rings, n);
                x.vertex(vc, b1, (float) (i + 1) / around, (float) (j + 1) / rings, n);
                x.vertex(vc, b0, (float) i / around, (float) (j + 1) / rings, n);
            }

        // black hair: strands down past the face and long at the back; the long black robe round the legs
        vc = buffers.getBuffer(RenderType.entityCutoutNoCull(BLACK));
        x.box(vc, head, -4.45f, -6.0f, -4.2f, -3.55f, 1.0f, -1.6f);
        x.box(vc, head, 3.55f, -6.0f, -4.2f, 4.45f, 0.4f, -1.6f);
        x.box(vc, head, -4.3f, -6.0f, 3.6f, 4.3f, 3.0f, 4.6f);
        x.tube(vc, body, 11f, 25.5f, 4.5f, 5.8f, 2.6f, 3.9f);

        vc = buffers.getBuffer(RenderType.entityCutoutNoCull(COLLAR));
        x.box(vc, body, -3.2f, -1.8f, -2.5f, 3.2f, 0.4f, 2.5f);

        // the pauldrons; on an arm raised high the plate would stand off it, so it is left off
        vc = buffers.getBuffer(RenderType.entityCutoutNoCull(STRIPES));
        if (!raised) x.box(vc, rArm, -4.3f, -2.9f, -2.8f, 1.1f, 1.2f, 2.8f);
        if (m.leftArm.xRot > -0.8f) x.box(vc, lArm, -1.1f, -2.9f, -2.8f, 4.3f, 1.2f, 2.8f);

        // the cape: from the shoulders round the back to the ankles, flaring and rippling in the wind
        vc = buffers.getBuffer(RenderType.entityCutoutNoCull(CAPE));
        int na = 14, ns = 12;
        Vec3[][] g = new Vec3[na + 1][ns + 1];
        for (int i = 0; i <= na; i++) {
            float th = -1.8f + 3.6f * i / na;
            for (int j = 0; j <= ns; j++) {
                float sl = (float) j / ns;
                float rx = 5.3f + 3.2f * sl, rz = 3.1f + 2.6f * sl;
                float wind = sl * sl;
                float px = rx * Mth.sin(th) + wind * 1.3f * Mth.sin(t * 0.9f - sl * 2.6f + th * 0.6f);
                float pz = rz * Mth.cos(th) + wind * (2.6f + 1.6f * Mth.sin(t * 1.2f - sl * 3.2f + th)) * (1 - 0.5f * drag);
                g[i][j] = at(body, px, -0.6f + sl * 24.5f + wind * 2.5f * drag, pz);
            }
        }
        for (int i = 0; i < na; i++)
            for (int j = 0; j < ns; j++)
                x.quad(vc, g[i][j], g[i + 1][j], g[i + 1][j + 1], g[i][j + 1],
                        (float) i / na, (float) j / ns, (float) (i + 1) / na, (float) j / ns,
                        (float) (i + 1) / na, (float) (j + 1) / ns, (float) i / na, (float) (j + 1) / ns);
    }

    /** A model part's own frame in the model's space, as {@link ModelPart#translateAndRotate} makes it. */
    private static Matrix4f part(ModelPart p) {
        return new Matrix4f().translate(p.x * PX, p.y * PX, p.z * PX).rotate(new Quaternionf().rotationZYX(p.zRot, p.yRot, p.xRot));
    }

    private static Vec3 at(Matrix4f m, float x, float y, float z) {
        Vector3f v = m.transformPosition(new Vector3f(x * PX, y * PX, z * PX));
        return new Vec3(v.x, v.y, v.z);
    }

    /** Where vertices go: the layer's pose, its light and overlay, and the camera to face. */
    private record Ctx(PoseStack.Pose pose, int light, int overlay, Vec3 cam) {
        /** A box in a part's pixels, each face the whole texture, its normals outward. */
        void box(VertexConsumer vc, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1) {
            Vec3[] c = new Vec3[8];
            for (int i = 0; i < 8; i++) c[i] = at(m, (i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1);
            Vec3 mid = at(m, (x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2);
            int[][] faces = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
            for (int[] f : faces) {
                Vec3 a = c[f[0]], b = c[f[1]], cc = c[f[2]], d = c[f[3]];
                Vec3 n = b.subtract(a).cross(d.subtract(a)).normalize();
                Vec3 fc = a.add(b).add(cc).add(d).scale(0.25);
                if (n.dot(fc.subtract(mid)) < 0) n = n.reverse();
                vertex(vc, a, 0, 1, n);
                vertex(vc, b, 1, 1, n);
                vertex(vc, cc, 1, 0, n);
                vertex(vc, d, 0, 0, n);
            }
        }

        /** An open tube in a part's pixels, from height y0 to y1, its ellipse growing from (rx0, rz0) to (rx1, rz1). */
        void tube(VertexConsumer vc, Matrix4f m, float y0, float y1, float rx0, float rx1, float rz0, float rz1) {
            int n = 16;
            for (int i = 0; i < n; i++) {
                float a0 = Mth.TWO_PI * i / n, a1 = Mth.TWO_PI * (i + 1) / n;
                quad(vc, at(m, rx0 * Mth.sin(a0), y0, rz0 * Mth.cos(a0)), at(m, rx0 * Mth.sin(a1), y0, rz0 * Mth.cos(a1)),
                        at(m, rx1 * Mth.sin(a1), y1, rz1 * Mth.cos(a1)), at(m, rx1 * Mth.sin(a0), y1, rz1 * Mth.cos(a0)),
                        (float) i / n, 0, (float) (i + 1) / n, 0, (float) (i + 1) / n, 1, (float) i / n, 1);
            }
        }

        void quad(VertexConsumer vc, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                  float ua, float va, float ub, float vb, float uc, float vc_, float ud, float vd) {
            Vec3 n = b.subtract(a).cross(d.subtract(a));
            if (n.lengthSqr() < 1e-12) n = c.subtract(b).cross(a.subtract(b));
            n = n.normalize();
            if (n.dot(cam.subtract(a)) < 0) n = n.reverse();
            vertex(vc, a, ua, va, n);
            vertex(vc, b, ub, vb, n);
            vertex(vc, c, uc, vc_, n);
            vertex(vc, d, ud, vd, n);
        }

        void tri(VertexConsumer vc, Vec3 a, Vec3 b, Vec3 c, float ua, float va, float ub, float vb, float uc, float vc_) {
            quad(vc, a, b, c, c, ua, va, ub, vb, uc, vc_, uc, vc_);
        }

        void vertex(VertexConsumer vc, Vec3 p, float u, float v, Vec3 n) {
            vc.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(255, 255, 255, 255).setUv(u, v)
                    .setOverlay(overlay).setLight(light).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // textures, made once

    private static int col(int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        return 0xFF000000 | b << 16 | g << 8 | r;
    }

    private static void rect(NativeImage img, int x0, int y0, int x1, int y1, int rgb) {
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) img.setPixelRGBA(x, y, col(rgb));
    }

    private static void make() {
        if (made) return;
        made = true;
        var tm = Minecraft.getInstance().getTextureManager();
        int skinC = 0xF0D3B8, hair = 0x16131A, shirt = 0xDCE0E8, cord = 0x26232B, sleeve = 0x1F1C24, red = 0xA8232B;

        NativeImage sk = new NativeImage(64, 64, true);
        // head: black hair round a pale face, red eyes under black brows
        rect(sk, 0, 0, 31, 15, hair);
        rect(sk, 8, 8, 15, 15, skinC);
        rect(sk, 8, 8, 15, 9, hair);
        rect(sk, 8, 8, 8, 14, hair);
        rect(sk, 15, 8, 15, 14, hair);
        rect(sk, 9, 11, 10, 11, hair);
        rect(sk, 13, 11, 14, 11, hair);
        rect(sk, 9, 12, 9, 12, 0xF4F0F0);
        rect(sk, 10, 12, 10, 12, 0xB0182A);
        rect(sk, 13, 12, 13, 12, 0xB0182A);
        rect(sk, 14, 12, 14, 12, 0xF4F0F0);
        rect(sk, 11, 14, 12, 14, 0xD9A89A);
        rect(sk, 16, 0, 23, 7, skinC);
        // body: red coat at the sides and back, the white corded front, a black belt and robe below
        rect(sk, 16, 16, 39, 31, red);
        rect(sk, 20, 20, 27, 31, shirt);
        // frog fastenings: three short grey cords near the collar, and a fine line down the front
        for (int y = 22; y <= 26; y += 2) rect(sk, 22, y, 25, y, 0x8A8F9A);
        rect(sk, 23, 21, 24, 21, 0x6A6F7A);
        rect(sk, 23, 27, 23, 28, 0xA3A8B2);
        rect(sk, 16, 29, 39, 31, sleeve);
        // arms: black sleeves, a white cuff, the hands
        rect(sk, 40, 16, 55, 31, sleeve);
        rect(sk, 40, 28, 55, 28, shirt);
        rect(sk, 40, 30, 55, 31, skinC);
        rect(sk, 48, 16, 51, 19, skinC);
        // legs: black
        rect(sk, 0, 16, 15, 31, sleeve);
        tm.register(SKIN, new DynamicTexture(sk));

        NativeImage silver = new NativeImage(16, 16, false);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int v = 200 - y * 3 + ((x + y) % 5 == 0 ? -18 : 0);
            silver.setPixelRGBA(x, y, col(v << 16 | (v + 4) << 8 | (v + 10)));
        }
        rect(silver, 0, 0, 15, 0, 0x8A9098);
        rect(silver, 0, 15, 15, 15, 0x8A9098);
        tm.register(SILVER, new DynamicTexture(silver));

        NativeImage beak = new NativeImage(32, 32, false);
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            double ridge = Math.max(Math.abs(x - y), Math.abs(x + y - 31)) / 31.0;
            int v = (int) (205 - 90 * Math.min(Math.abs(x - 15.5), Math.abs(y - 15.5)) / 15.5);
            if ((x + 2 * y) % 7 == 0) v -= 22;
            v = Math.max(80, Math.min(235, v + (int) (10 * ridge)));
            beak.setPixelRGBA(x, y, col(v << 16 | (v + 3) << 8 | (v + 8)));
        }
        tm.register(BEAK, new DynamicTexture(beak));

        NativeImage plain = new NativeImage(16, 16, false);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) plain.setPixelRGBA(x, y, col(x % 4 == 0 ? 0x931C24 : red));
        tm.register(RED, new DynamicTexture(plain));

        // the cape: red with folds, white trim along its edges and hem
        NativeImage cape = new NativeImage(64, 64, false);
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            double fold = Math.sin(x * 0.55) * 0.5 + 0.5;
            int r = (int) (150 + 40 * fold), g = (int) (26 + 10 * fold), b = (int) (34 + 10 * fold);
            boolean trim = y >= 58 && y <= 60 || x <= 1 || x >= 62;
            cape.setPixelRGBA(x, y, trim ? col(0xE8E6E2) : col(r << 16 | g << 8 | b));
        }
        tm.register(CAPE, new DynamicTexture(cape));

        NativeImage stripes = new NativeImage(16, 16, false);
        int[] bands = {0xE4E6EA, 0xE4E6EA, 0x9EA4AC, red, red, 0xE4E6EA, 0x9EA4AC, 0xC8CCD2};
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) stripes.setPixelRGBA(x, y, col(bands[y % bands.length]));
        tm.register(STRIPES, new DynamicTexture(stripes));

        NativeImage black = new NativeImage(16, 16, false);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) black.setPixelRGBA(x, y, col(x % 5 == 0 ? 0x2A2630 : hair));
        tm.register(BLACK, new DynamicTexture(black));

        NativeImage collar = new NativeImage(16, 16, false);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) collar.setPixelRGBA(x, y, col(y == 15 ? 0xA9B0BC : shirt));
        tm.register(COLLAR, new DynamicTexture(collar));


        tm.register(WING, new DynamicTexture(wing()));
    }

    /** A white wing of long feathers fanning from its root at the bottom left, shorter coverts over them; clear round them. */
    private static NativeImage wing() {
        int n = 128;
        NativeImage img = new NativeImage(n, n, true);
        float bx = 6, by = n - 6;
        // {angle, length, width, layer}
        float[][] feathers = new float[13][];
        for (int k = 0; k < 8; k++) feathers[k] = new float[] {0.1f + 1.3f * k / 7, 92 + 18 * Mth.sin(k * 0.8f + 0.4f), 10, 0};
        for (int k = 0; k < 5; k++) feathers[8 + k] = new float[] {0.25f + 1.1f * k / 4, 52, 13, 1};
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            int c = 0;
            for (float[] f : feathers) {
                float ca = Mth.cos(f[0]), sa = Mth.sin(f[0]);
                float dx = x - bx, dy = by - y;
                float s = (dx * ca + dy * sa) / f[1];
                float d = Math.abs(-dx * sa + dy * ca);
                if (s < 0 || s > 1) continue;
                // a feather: narrow at the root, widest past the middle, a rounded tip
                float w = f[2] * (0.35f + 0.65f * Mth.sin(Mth.PI * Math.min(1, s * 0.8f + 0.1f))) * (s > 0.9f ? (float) Math.sqrt(Math.max(0, (1 - s) / 0.1f)) : 1);
                if (d > w) continue;
                boolean edge = d > w - 1.6f || d < 0.7f;
                c = edge ? 0xB5B0AC : f[3] == 1 ? 0xFCFBF8 : 0xF1EFEB;
            }
            img.setPixelRGBA(x, y, c == 0 ? 0 : col(c));
        }
        return img;
    }
}
