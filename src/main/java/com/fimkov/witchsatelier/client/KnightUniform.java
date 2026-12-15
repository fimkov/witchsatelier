package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.fx.RiteScene;
import com.fimkov.witchsatelier.entity.KnightMoralisEntity;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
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
 * The Knights Moralis' uniform, drawn over the posed humanoid body in the model's own space, so that whatever pose the
 * knight takes (casting, binding, flying, the rite) the attire follows. As the anime dresses them: a silver helmet whose
 * front comes down to a point between the eyes, large white wings at its sides and a tall narrow red hat on top; a white
 * high collar and front closed with black frogs; a long black coat open at the front over its red lining; a red shoulder
 * mantle braided in silver; a long scarlet cape; silver shoes. The cloth (cape, mantle, coat skirt, hair) hangs on the
 * springs of {@link KnightMotion} and is kept out of the body and limbs.
 * <p>
 * Each knight wears one of three looks ({@link KnightMoralisEntity#look()}, picked at spawn by weight), all within what
 * the canon shows varying between knights:
 * <ol>
 * <li>Easthies' dress: the coat to the shins, the cape to the ground, a long ponytail forward over the shoulder;</li>
 * <li>a squad knight: the coat to the ankles, the cape to the knees, a longer mantle, hair long at the back;</li>
 * <li>the captain's dress (Vinanna): a short jacket over long flared trousers, a second pair of wings, grey hair, the
 * cape to the ground.</li>
 * </ol>
 * In flight the sylph shoes' seals light under the soles, flashing as the heels click. Textures are drawn once in code.
 */
public final class KnightUniform {
    private KnightUniform() {}

    public static final int LOOKS = 3;

    /** The look being drawn now, 1 to 3 (render thread only): set from the knight before its skin or uniform is drawn. */
    private static int cur = 1;

    private static final float PX = 1 / 16f;
    private static final boolean[] MADE = new boolean[LOOKS + 1];
    private static final ResourceLocation SEAL = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "knight_uniform/seal");

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "knight_uniform/" + look() + "/" + name);
    }

    private static int look() {
        return cur;
    }

    private static void wear(KnightMoralisEntity e) {
        cur = Mth.clamp(e.look() + 1, 1, LOOKS);
    }

    /** Makes the textures if they are not made yet and gives the knight's skin. */
    public static ResourceLocation skin(KnightMoralisEntity e) {
        wear(e);
        make();
        return tex("skin");
    }

    private static VertexConsumer cut(MultiBufferSource b, String name) {
        return b.getBuffer(RenderType.entityCutoutNoCull(tex(name)));
    }

    /** Draws the uniform over a posed humanoid, in the model's space ({@code ps} as a render layer gets it). */
    public static void draw(PoseStack ps, MultiBufferSource buffers, int light, int overlay, HumanoidModel<?> m,
                            KnightMoralisEntity e, float age) {
        wear(e);
        make();
        PoseStack.Pose pose = ps.last();
        Vector3f c = new Matrix4f(pose.pose()).invert().transformPosition(new Vector3f());
        Ctx x = new Ctx(pose, light, overlay, new Vec3(c.x, c.y, c.z));
        KnightMotion.State s = KnightMotion.of(e);
        Body b = new Body(m);
        int lk = look();

        // the head: the silver visor helmet, its white wings and the tall red hat
        helmet(x, buffers, b, s, age, lk == 3 ? 2 : 1);

        // hair: locks down past the face; a long ponytail over the shoulder (look 1), longer hair at the back (look 2)
        VertexConsumer vc = cut(buffers, "hair");
        x.box(vc, b.head, -4.45f, -5.6f, -4.2f, -3.55f, lk == 3 ? -1.5f : 1.0f, -1.6f);
        x.box(vc, b.head, 3.55f, -5.6f, -4.2f, 4.45f, lk == 3 ? -1.5f : 0.4f, -1.6f);
        if (lk != 1) x.box(vc, b.head, -4.3f, -5.6f, 3.6f, 4.3f, lk == 2 ? 2.0f : 0.5f, 4.6f);
        if (lk == 1) ponytail(x, buffers, b, s, age);

        // the high white collar
        x.box(cut(buffers, "collar"), b.body, -3.2f, -2.2f, -2.6f, 3.2f, 0.4f, 2.6f);
        // silver pointed shoes
        VertexConsumer sv = cut(buffers, "silver");
        x.box(sv, b.rLeg, -2.25f, 9.6f, -3.3f, 2.25f, 12.15f, 2.25f);
        x.box(sv, b.lLeg, -2.25f, 9.6f, -3.3f, 2.25f, 12.15f, 2.25f);

        float air = Mth.clamp(Math.abs(s.airFwd) / 8f, 0, 1) * 0.7f + 0.3f * Mth.clamp(s.pos[KnightMotion.FLY], 0, 1);
        float side = s.pos[KnightMotion.SIDE];
        // the coat's skirt, open at the front over its red lining (the captain's short jacket has none: flared trousers)
        if (lk == 3) trousers(x, cut(buffers, "trousers"), b, s);
        else hang(x, cut(buffers, "coat"), b, arc(Mth.PI + 0.32f, 3 * Mth.PI - 0.32f, 18), 4.7f, 2.9f, 11.2f,
                lk == 1 ? 9.8f : 12.2f, s.skirt, KnightMotion.SKIRT_ROWS, 0.16f, side * 0.5f, age, air * 0.6f, 0, 0);
        // the long scarlet cape from the shoulders: to the ground (1, 3) or to the knees (2)
        hang(x, cut(buffers, "cape"), b, arc(-1.85f, 1.85f, 16), 5.3f, 3.2f, -0.7f, lk == 2 ? 16.5f : 24.0f, s.cape,
                KnightMotion.CAPE_ROWS, lk == 2 ? 0.16f : 0.2f, side, age, air, 0, 0);
        // the red shoulder mantle with its silver braid, over the cape
        hang(x, cut(buffers, "mantle"), b, arc(-2.75f, 2.75f, 18), 6.9f, 3.5f, -2.1f, lk == 2 ? 8.5f : 7.2f, s.cape,
                KnightMotion.CAPE_ROWS, 0.1f, side * 0.6f, age, air * 0.5f, 0, 0.7f);
        seals(x, buffers, b, s, e, age);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // the parts

    /** The posed parts' frames and their inverses, for placing the attire and keeping the cloth out of the body. */
    private static final class Body {
        final Matrix4f head, body, rArm, lArm, rLeg, lLeg;
        final Matrix4f[] inv = new Matrix4f[5];
        final Vector3f back, right;

        Body(HumanoidModel<?> m) {
            head = part(m.head); body = part(m.body); rArm = part(m.rightArm); lArm = part(m.leftArm);
            rLeg = part(m.rightLeg); lLeg = part(m.leftLeg);
            Matrix4f[] ps = {body, rLeg, lLeg, rArm, lArm};
            for (int i = 0; i < 5; i++) inv[i] = new Matrix4f(ps[i]).invert();
            back = flat(body.transformDirection(new Vector3f(0, 0, 1)));
            right = flat(body.transformDirection(new Vector3f(1, 0, 0)));
        }

        private static Vector3f flat(Vector3f v) {
            v.y = 0;
            return v.lengthSquared() < 1e-6 ? new Vector3f(0, 0, 1) : v.normalize();
        }

        /** Pushes a point (model space, blocks) out of the torso, the legs and, if {@code arms}, the arms. */
        Vector3f keepOut(Vector3f p, boolean arms) {
            out(p, inv[0], body, 0, -1.5f, 12.6f, 4.7f, 2.75f);
            out(p, inv[1], rLeg, 0, 0, 13f, 2.75f, 2.75f);
            out(p, inv[2], lLeg, 0, 0, 13f, 2.75f, 2.75f);
            if (arms) {
                out(p, inv[3], rArm, -1, -1, 11f, 2.6f, 2.6f);
                out(p, inv[4], lArm, 1, -1, 11f, 2.6f, 2.6f);
            }
            return p;
        }

        /** Outside an upright elliptic column round x = {@code cx} of a part, from y0 to y1, radii in pixels. */
        private static void out(Vector3f p, Matrix4f inv, Matrix4f m, float cx, float y0, float y1, float rx, float rz) {
            Vector3f l = inv.transformPosition(new Vector3f(p)).mul(16);
            if (l.y < y0 || l.y > y1) return;
            float dx = (l.x - cx) / rx, dz = l.z / rz;
            float d = dx * dx + dz * dz;
            if (d >= 1) return;
            if (d < 1e-6) { dz = 1; d = 1; }
            float k = 1 / (float) Math.sqrt(d);
            l.x = cx + dx * k * rx;
            l.z = dz * k * rz;
            m.transformPosition(l.mul(PX), p);
        }
    }

    private static float[] arc(float from, float to, int n) {
        float[] a = new float[n + 1];
        for (int i = 0; i <= n; i++) a[i] = from + (to - from) * i / n;
        return a;
    }

    /**
     * A hanging sheet: columns from the points at angles {@code th} round an ellipse (rx, rz) at height {@code y0} of
     * the body, each hanging {@code len} pixels in rows bent back by the row angles {@code ang}, opening out by
     * {@code flare} and swung aside by {@code side}; in moving air a slow ripple runs down it. With {@code taper} the
     * columns close in to the middle one towards the hem (a cape's tail). Every point is kept out of the body and limbs.
     */
    private static void hang(Ctx x, VertexConsumer vc, Body b, float[] th, float rx, float rz, float y0, float len,
                             float[] ang, int rows, float flare, float side, float age, float air, float taper, float phase) {
        int na = th.length - 1;
        Vector3f[][] g = new Vector3f[na + 1][rows + 1];
        float seg = len / rows * PX;
        for (int i = 0; i <= na; i++) {
            float sn = Mth.sin(th[i]), cs = Mth.cos(th[i]);
            Vector3f p = b.body.transformPosition(new Vector3f(rx * sn * PX, y0 * PX, rz * cs * PX));
            Vector3f out = b.body.transformDirection(new Vector3f(sn, 0, cs));
            out.y = 0;
            if (out.lengthSquared() > 1e-6) out.normalize();
            g[i][0] = new Vector3f(p);
            for (int j = 0; j < rows; j++) {
                float depth = (j + 1) / (float) rows;
                float wave = air * depth;
                float backA = ang[j] + 0.1f * wave * Mth.sin(age * 0.17f - j * 0.7f + th[i] * 1.3f + phase);
                float sideA = side * depth + 0.09f * wave * Mth.sin(age * 0.21f - j * 0.8f + th[i] * 2 + phase);
                float fl = flare * depth;
                // cloth over the back is pushed back with the cape; at the sides and front it opens out
                float hx = b.back.x * Mth.sin(backA) + out.x * Mth.sin(fl) + b.right.x * Mth.sin(sideA);
                float hz = b.back.z * Mth.sin(backA) + out.z * Mth.sin(fl) + b.right.z * Mth.sin(sideA);
                float hh = hx * hx + hz * hz;
                if (hh > 0.96f) { float k = (float) Math.sqrt(0.96f / hh); hx *= k; hz *= k; hh = 0.96f; }
                float hy = (float) Math.sqrt(1 - hh);
                p = new Vector3f(p).add(hx * seg, hy * seg, hz * seg);
                b.keepOut(p, j >= 2);
                g[i][j + 1] = p;
            }
        }
        if (taper > 0) {
            int mid = na / 2;
            for (int j = 1; j <= rows; j++) {
                float k = taper * (float) Math.pow(j / (float) rows, 1.6);
                for (int i = 0; i <= na; i++) if (i != mid) g[i][j] = new Vector3f(g[i][j]).lerp(g[mid][j], k);
            }
        }
        for (int i = 0; i < na; i++)
            for (int j = 0; j < rows; j++)
                x.quad(vc, v(g[i][j]), v(g[i + 1][j]), v(g[i + 1][j + 1]), v(g[i][j + 1]),
                        (float) i / na, (float) j / rows, (float) (i + 1) / na, (float) j / rows,
                        (float) (i + 1) / na, (float) (j + 1) / rows, (float) i / na, (float) (j + 1) / rows);
    }

    private static Vec3 v(Vector3f p) {
        return new Vec3(p.x, p.y, p.z);
    }

    /** The pair (or pairs) of white wings, swept up and out from the helmet's sides; the air lays them back. */
    private static void wings(Ctx x, MultiBufferSource buffers, Matrix4f head, KnightMotion.State s, float age,
                              float y, float z, float side, float size) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(tex("wing")));
        float w = s.pos[KnightMotion.WING];
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            float stir = 0.25f * Mth.sin(age * 0.06f + sgn) * (1 - Math.min(1, Math.abs(w) * 2));
            float back = 3.2f * w, down = 2.2f * w;
            x.quad(vc, at(head, sgn * side, y + 1.4f, z - 2.2f), at(head, sgn * side, y - 1.6f, z + 2.4f),
                    at(head, sgn * (side + 3.4f * size), y - 8.8f * size + stir + down, z + 3.0f + back),
                    at(head, sgn * (side + 6.2f * size), y - 3.0f * size + stir + down * 0.5f, z - 0.6f + back * 0.7f),
                    0, 1, 0, 0.55f, 1, 0, 1, 0.45f);
        }
    }

    /**
     * The knights' head, as the anime draws it: a silver helmet over the crown of the head whose front comes down to a
     * point between the eyes, large white wings at its sides (the captain has a second, smaller pair behind), and on
     * top the tall narrow red hat, leaning back a little; its tip trails in moving air and lags behind the head.
     */
    private static void helmet(Ctx x, MultiBufferSource buffers, Body b, KnightMotion.State s, float age, int pairs) {
        VertexConsumer vc = cut(buffers, "silver");
        x.box(vc, b.head, -4.6f, -8.9f, -4.6f, 4.6f, -5.6f, 4.6f);

        vc = cut(buffers, "beak");
        Vec3 top = at(b.head, 0, -9.2f, -4.75f), left = at(b.head, -4.7f, -5.9f, -4.75f), bottom = at(b.head, 0, -3.7f, -4.9f),
                right = at(b.head, 4.7f, -5.9f, -4.75f), apex = at(b.head, 0, -6.0f, -5.7f);
        x.tri(vc, top, left, apex, 0.5f, 0, 0, 0.5f, 0.5f, 0.5f);
        x.tri(vc, left, bottom, apex, 0, 0.5f, 0.5f, 1, 0.5f, 0.5f);
        x.tri(vc, bottom, right, apex, 0.5f, 1, 1, 0.5f, 0.5f, 0.5f);
        x.tri(vc, right, top, apex, 1, 0.5f, 0.5f, 0, 0.5f, 0.5f);

        wings(x, buffers, b.head, s, age, -7.0f, 0, 4.65f, 1.25f);
        if (pairs > 1) wings(x, buffers, b.head, s, age, -6.2f, 2.6f, 4.65f, 0.8f);

        vc = cut(buffers, "crown");
        float tipP = s.pos[KnightMotion.HAT_PITCH], tipR = s.pos[KnightMotion.HAT_ROLL];
        int rings = 12, around = 16;
        float height = 15.5f;
        Vec3[][] cone = new Vec3[rings + 1][around + 1];
        for (int j = 0; j <= rings; j++) {
            float sl = (float) j / rings;
            float cy = -8.85f - height * sl;
            float cz = 0.5f + 2.2f * sl * sl + Mth.sin(tipP) * height * sl * sl * 0.6f;
            float cx = -Mth.sin(tipR) * height * sl * sl * 0.6f;
            float r = 3.7f * (float) Math.pow(1 - sl, 0.9) + 0.05f;
            for (int i = 0; i <= around; i++) {
                float an = Mth.TWO_PI * i / around;
                cone[j][i] = at(b.head, cx + r * Mth.sin(an), cy, cz + r * Mth.cos(an));
            }
        }
        x.rings(vc, cone, rings, around);
    }

    /**
     * Easthies' long ponytail in a silver holder, from behind the right ear forward over the shoulder and down the chest;
     * it swings on its own springs and is kept out of the body.
     */
    private static void ponytail(Ctx x, MultiBufferSource buffers, Body b, KnightMotion.State s, float age) {
        x.box(cut(buffers, "silver"), b.head, -4.9f, -3.4f, 0.6f, -3.3f, -1.6f, 2.6f);
        VertexConsumer vc = cut(buffers, "tail_hair");
        int n = KnightMotion.TAIL_ROWS;
        Vector3f[] c = new Vector3f[n + 1];
        c[0] = b.head.transformPosition(new Vector3f(-4.4f * PX, -2.0f * PX, 1.0f * PX));
        float side = s.pos[KnightMotion.SIDE];
        for (int j = 0; j < n; j++) {
            // it lies forward over the shoulder; moving air and a fall throw it back
            float a = s.tail[j] - 0.75f, sd = -0.12f + side * (j + 1) / n + 0.04f * Mth.sin(age * 0.09f - j);
            float hx = b.back.x * Mth.sin(a) + b.right.x * Mth.sin(sd), hz = b.back.z * Mth.sin(a) + b.right.z * Mth.sin(sd);
            float hy = (float) Math.sqrt(Math.max(0.04f, 1 - hx * hx - hz * hz));
            Vector3f p = new Vector3f(c[j]).add(hx * 3.2f * PX, hy * 3.2f * PX, hz * 3.2f * PX);
            b.keepOut(p, true);
            c[j + 1] = p;
        }
        for (int j = 0; j < n; j++) {
            float w0 = (1.3f - 0.6f * j / n) * PX, w1 = (1.3f - 0.6f * (j + 1) / n) * PX;
            for (int k = 0; k < 2; k++) {
                Vector3f d = k == 0 ? b.right : b.back;
                x.quad(vc, v(new Vector3f(c[j]).sub(d.x * w0, 0, d.z * w0)), v(new Vector3f(c[j]).add(d.x * w0, 0, d.z * w0)),
                        v(new Vector3f(c[j + 1]).add(d.x * w1, 0, d.z * w1)), v(new Vector3f(c[j + 1]).sub(d.x * w1, 0, d.z * w1)),
                        0, (float) j / n, 1, (float) j / n, 1, (float) (j + 1) / n, 0, (float) (j + 1) / n);
            }
        }
    }

    /** Long trousers flaring out below the knee, their hems trailing a little behind the stride. */
    private static void trousers(Ctx x, VertexConsumer vc, Body b, KnightMotion.State s) {
        float trail = Mth.sin(s.skirt[KnightMotion.SKIRT_ROWS - 1]) * 1.6f;
        for (Matrix4f leg : new Matrix4f[] {b.rLeg, b.lLeg}) {
            int n = 12;
            for (int i = 0; i < n; i++) {
                float a0 = Mth.TWO_PI * i / n, a1 = Mth.TWO_PI * (i + 1) / n;
                Vec3 p00 = at(leg, 2.25f * Mth.sin(a0), 5.5f, 2.25f * Mth.cos(a0)), p01 = at(leg, 2.25f * Mth.sin(a1), 5.5f, 2.25f * Mth.cos(a1));
                Vec3 h0 = at(leg, 3.3f * Mth.sin(a0), 12.3f, 3.3f * Mth.cos(a0)), h1 = at(leg, 3.3f * Mth.sin(a1), 12.3f, 3.3f * Mth.cos(a1));
                Vec3 t = new Vec3(b.back.x * trail * PX, 0, b.back.z * trail * PX);
                x.quad(vc, p00, p01, h1.add(t), h0.add(t), (float) i / n, 0, (float) (i + 1) / n, 0, (float) (i + 1) / n, 1, (float) i / n, 1);
            }
        }
    }

    /**
     * The sylph shoes' seals: in flight the halves under the soles glow, and as the heels click a ring of light opens
     * under the feet and fades.
     */
    private static void seals(Ctx x, MultiBufferSource buffers, Body b, KnightMotion.State s, KnightMoralisEntity e, float age) {
        float fly = Mth.clamp(s.pos[KnightMotion.FLY], 0, 1);
        float flash = s.sinceTakeoff < 14 ? 1 - s.sinceTakeoff / 14f : 0;
        if (fly < 0.02f && flash <= 0 || e.deathTime > 0 || RiteScene.acting(e)) return;
        VertexConsumer vc = buffers.getBuffer(RenderType.eyes(SEAL));
        float glow = Math.min(1, fly * (0.75f + 0.25f * Mth.sin(age * 0.12f)) + flash);
        int a = (int) (255 * glow);
        float spin = age * 0.03f;
        for (int k = 0; k < 2; k++) {
            Matrix4f leg = k == 0 ? b.rLeg : b.lLeg;
            float cs = Mth.cos(spin) * 2.6f, sn = Mth.sin(spin) * 2.6f;
            x.glow(vc, at(leg, -cs + sn, 12.15f, -sn - cs), at(leg, cs + sn, 12.15f, sn - cs),
                    at(leg, cs - sn, 12.15f, sn + cs), at(leg, -cs - sn, 12.15f, -sn + cs), a);
        }
        if (flash > 0) {
            float r = (3 + 9 * (1 - flash)) * PX;
            Vector3f mid = b.rLeg.transformPosition(new Vector3f(0, 12.2f * PX, 0)).add(b.lLeg.transformPosition(new Vector3f(0, 12.2f * PX, 0))).mul(0.5f);
            int fa = (int) (255 * flash * flash);
            x.glow(vc, new Vec3(mid.x - r, mid.y + 0.01, mid.z - r), new Vec3(mid.x + r, mid.y + 0.01, mid.z - r),
                    new Vec3(mid.x + r, mid.y + 0.01, mid.z + r), new Vec3(mid.x - r, mid.y + 0.01, mid.z + r), fa);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // geometry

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

        /** A surface of rings of points ({@code rows} + 1 rings of {@code around} + 1), the texture wrapped round it. */
        void rings(VertexConsumer vc, Vec3[][] g, int rows, int around) {
            for (int j = 0; j < rows; j++)
                for (int i = 0; i < around; i++)
                    quad(vc, g[j][i], g[j][i + 1], g[j + 1][i + 1], g[j + 1][i],
                            (float) i / around, (float) j / rows, (float) (i + 1) / around, (float) j / rows,
                            (float) (i + 1) / around, (float) (j + 1) / rows, (float) i / around, (float) (j + 1) / rows);
        }

        void quad(VertexConsumer vc, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                  float ua, float va, float ub, float vb, float uc, float vc_, float ud, float vd) {
            Vec3 n = b.subtract(a).cross(d.subtract(a));
            if (n.lengthSqr() < 1e-12) n = c.subtract(b).cross(a.subtract(b));
            if (n.lengthSqr() < 1e-14) n = new Vec3(0, -1, 0);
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

        /** A glowing square, added to what is under it, its brightness {@code a} of 255. */
        void glow(VertexConsumer vc, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int bright) {
            int r = bright * 150 / 255, g = bright * 225 / 255, bl = bright;
            Vec3[] q = {a, b, c, d};
            float[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
            for (int i = 0; i < 4; i++)
                vc.addVertex(pose, (float) q[i].x, (float) q[i].y, (float) q[i].z).setColor(r, g, bl, 255).setUv(uv[i][0], uv[i][1])
                        .setOverlay(overlay).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, -1, 0);
        }

        void vertex(VertexConsumer vc, Vec3 p, float u, float v, Vec3 n) {
            vc.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(255, 255, 255, 255).setUv(u, v)
                    .setOverlay(overlay).setLight(light).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // textures, made once per look

    private static int col(int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        return 0xFF000000 | b << 16 | g << 8 | r;
    }

    private static void rect(NativeImage img, int x0, int y0, int x1, int y1, int rgb) {
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) img.setPixelRGBA(x, y, col(rgb));
    }

    private static final int SKIN = 0xF0D3B8, SKIN_SH = 0xDDB89E, HAIR = 0x16131A, HAIR_HI = 0x2B2632,
            BLACK = 0x201C25, BLACK_SH = 0x16131A, BLACK_HI = 0x2E2935, RED = 0xA8232B, RED_SH = 0x7E1820, RED_HI = 0xC23A3F,
            WHITE = 0xE8E6E2, WHITE_SH = 0xC6C3BF, SILVER = 0xBCC2CA, SILVER_SH = 0x7E858F, GOLD = 0xD9A93A;

    private static void reg(String name, NativeImage img) {
        Minecraft.getInstance().getTextureManager().register(tex(name), new DynamicTexture(img));
    }

    private static void make() {
        int lk = look();
        if (MADE[lk]) return;
        MADE[lk] = true;
        if (!MADE[0]) {
            MADE[0] = true;
            Minecraft.getInstance().getTextureManager().register(SEAL, new DynamicTexture(seal()));
        }
        int hair = lk == 3 ? 0x8E8C90 : HAIR, hairHi = lk == 3 ? 0xA9A7AB : HAIR_HI;
        reg("skin", skinTex(lk, hair, hairHi));
        reg("hair", stripes(16, hair, hairHi, 5));
        reg("tail_hair", stripes(16, hair, hairHi, 3));
        reg("wing", wing());
        reg("silver", silver());
        reg("beak", beak());
        NativeImage collar = new NativeImage(16, 16, false);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) collar.setPixelRGBA(x, y, col(y >= 14 ? WHITE_SH : WHITE));
        reg("collar", collar);
        // the tall red hat, a fine pale seam down its front
        NativeImage crown = fabric(32, RED, RED_SH, RED_HI, 0, -1);
        rect(crown, 15, 0, 16, 31, 0xE7C9C6);
        reg("crown", crown);
        // the cape: plain scarlet in folds, a darker hem
        NativeImage cape = fabric(64, RED, RED_SH, RED_HI, RED_SH, 60);
        reg("cape", cape);
        reg("mantle", mantle());
        reg("coat", coat());
        reg("trousers", fabric(16, BLACK, BLACK_SH, BLACK_HI, 0, -1));
    }

    /** The shoulder mantle: red, its upper part braided in silver and grey stripes, a dark hem. */
    private static NativeImage mantle() {
        NativeImage img = fabric(32, RED, RED_SH, RED_HI, RED_SH, 30);
        int[] bands = {SILVER, SILVER_SH, RED, SILVER, SILVER_SH, RED, SILVER, SILVER_SH};
        for (int y = 2; y < 2 + bands.length; y++) rect(img, 0, y, 31, y, bands[y - 2]);
        return img;
    }

    /**
     * Cloth: soft vertical folds in three tones; with {@code trim} a band of that colour from row {@code trimAt} down,
     * a fine dark stitch above it.
     */
    private static NativeImage fabric(int n, int base, int shade, int hi, int trim, int trimAt) {
        NativeImage img = new NativeImage(n, n, false);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            int f = Math.floorMod(x + (y / (n / 4)) % 2, 8);
            int c = f == 0 || f == 7 ? shade : f == 3 || f == 4 ? hi : base;
            img.setPixelRGBA(x, y, col(c));
        }
        if (trimAt >= 0) {
            rect(img, 0, trimAt, n - 1, Math.min(n - 1, trimAt + n / 10), trim);
            rect(img, 0, trimAt - 1, n - 1, trimAt - 1, shade);
            rect(img, 0, n - 1, n - 1, n - 1, WHITE_SH);
        }
        return img;
    }

    /** The long coat's skirt: black folds, the red lining showing along the open front edges, a dark hem. */
    private static NativeImage coat() {
        NativeImage img = fabric(32, BLACK, BLACK_SH, BLACK_HI, 0, -1);
        rect(img, 0, 0, 2, 31, RED);
        rect(img, 29, 0, 31, 31, RED);
        rect(img, 3, 0, 3, 31, RED_SH);
        rect(img, 28, 0, 28, 31, RED_SH);
        rect(img, 0, 30, 31, 31, BLACK_SH);
        return img;
    }

    private static NativeImage stripes(int n, int a, int b, int every) {
        NativeImage img = new NativeImage(n, n, false);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) img.setPixelRGBA(x, y, col(x % every == 0 ? b : a));
        return img;
    }

    private static NativeImage silver() {
        NativeImage img = new NativeImage(16, 16, false);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int v = 200 - y * 3 + ((x + y) % 5 == 0 ? -18 : 0);
            img.setPixelRGBA(x, y, col(v << 16 | (v + 4) << 8 | (v + 10)));
        }
        rect(img, 0, 0, 15, 0, 0x8A9098);
        rect(img, 0, 15, 15, 15, 0x8A9098);
        return img;
    }

    private static NativeImage beak() {
        NativeImage img = new NativeImage(32, 32, false);
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            double ridge = Math.max(Math.abs(x - y), Math.abs(x + y - 31)) / 31.0;
            int v = (int) (205 - 90 * Math.min(Math.abs(x - 15.5), Math.abs(y - 15.5)) / 15.5);
            if ((x + 2 * y) % 7 == 0) v -= 22;
            v = Math.max(80, Math.min(235, v + (int) (10 * ridge)));
            img.setPixelRGBA(x, y, col(v << 16 | (v + 3) << 8 | (v + 8)));
        }
        return img;
    }

    /** The sylph seal's half, in white lines on black (it is added as light): rings, spokes and a keystone column. */
    private static NativeImage seal() {
        int n = 64;
        NativeImage img = new NativeImage(n, n, false);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
            double dx = x - 31.5, dy = y - 31.5, r = Math.sqrt(dx * dx + dy * dy), a = Math.atan2(dy, dx);
            boolean line = Math.abs(r - 28) < 1.3 || Math.abs(r - 20) < 0.9 || r < 3.5
                    || r < 20 && r > 6 && Math.abs(Math.sin(a * 3)) < 0.06 * 20 / r
                    || Math.abs(dx) < 1.2 && r < 28 && dy < 0
                    || r > 20 && r < 28 && Math.abs(Math.sin(a * 8)) < 0.12;
            int v = line ? 255 : r < 28 ? 26 : 0;
            img.setPixelRGBA(x, y, col(v << 16 | v << 8 | v));
        }
        return img;
    }

    /**
     * The body's skin: the face and hair; the white front closed with black cord frogs under the collar, the black coat
     * with gold buttons (the captain's short jacket ends at the waist in a red sash), black sleeves with white cuffs,
     * black trousers.
     */
    private static NativeImage skinTex(int lk, int hair, int hairHi) {
        NativeImage sk = new NativeImage(64, 64, true);
        int eye = lk == 1 ? 0xA3242A : lk == 2 ? 0x5B3A2E : 0x7C8188;
        rect(sk, 0, 0, 31, 15, hair);
        for (int x = 0; x < 32; x += 3) rect(sk, x, 8, x, 15, hairHi);
        rect(sk, 8, 8, 15, 15, SKIN);
        rect(sk, 8, 8, 15, 9, hair);
        rect(sk, 8, 8, 8, 14, hair);
        rect(sk, 15, 8, 15, 14, hair);
        rect(sk, 9, 11, 10, 11, HAIR);
        rect(sk, 13, 11, 14, 11, HAIR);
        rect(sk, 9, 12, 9, 12, 0xF4F0F0);
        rect(sk, 10, 12, 10, 12, eye);
        rect(sk, 13, 12, 13, 12, eye);
        rect(sk, 14, 12, 14, 12, 0xF4F0F0);
        rect(sk, 9, 13, 14, 13, SKIN_SH);
        rect(sk, 11, 14, 12, 14, 0xD9A89A);
        if (lk == 3) { rect(sk, 9, 10, 9, 10, 0xD9A89A); rect(sk, 14, 10, 14, 10, 0xD9A89A); }
        rect(sk, 16, 0, 23, 7, SKIN);

        // body: black coat round the sides and back
        rect(sk, 16, 16, 39, 31, BLACK);
        rect(sk, 16, 20, 19, 31, BLACK_SH);
        rect(sk, 28, 20, 31, 31, BLACK_SH);
        rect(sk, 35, 20, 36, 31, BLACK_HI);
        // the white front with three black frog cords, between the coat's edges
        rect(sk, 21, 20, 26, 26, WHITE);
        rect(sk, 21, 26, 26, 26, WHITE_SH);
        for (int y = 21; y <= 24; y += 3) { rect(sk, 23, y, 24, y, BLACK); rect(sk, 22, y, 22, y, 0x55505C); rect(sk, 25, y, 25, y, 0x55505C); }
        rect(sk, 20, 20, 20, 31, RED);
        rect(sk, 27, 20, 27, 31, RED);
        // gold buttons down the coat below the front
        for (int y = 28; y <= 30; y += 2) { rect(sk, 21, y, 21, y, GOLD); rect(sk, 26, y, 26, y, GOLD); }
        if (lk == 3) rect(sk, 16, 29, 39, 31, RED_SH);
        // arms: black sleeves, white cuffs, the hands
        rect(sk, 40, 16, 55, 31, BLACK);
        rect(sk, 40, 20, 43, 31, BLACK_SH);
        rect(sk, 40, 27, 55, 28, WHITE);
        rect(sk, 40, 29, 55, 31, SKIN);
        rect(sk, 48, 16, 51, 19, SKIN);
        // legs: black trousers
        rect(sk, 0, 16, 15, 31, BLACK);
        rect(sk, 0, 20, 3, 31, BLACK_SH);
        return sk;
    }

    /** A white wing of long feathers fanning from its root at the bottom left, shorter coverts over them; clear round them. */
    private static NativeImage wing() {
        int n = 128;
        NativeImage img = new NativeImage(n, n, true);
        float bx = 6, by = n - 6;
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
