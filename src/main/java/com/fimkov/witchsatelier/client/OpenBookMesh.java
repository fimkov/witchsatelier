package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.page.DrawingPoses;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.WritableBookItem;
import net.minecraft.world.item.WrittenBookItem;
import org.joml.Vector3f;

/**
 * A book held open: two boards and their page blocks hinged on the spine, the right half folding over onto the left as it
 * closes, and a leaf that turns over with a soft curl. Drawn in the book's own frame: x across the spread (the spine at 0,
 * the right page towards +x), y out of the pages, z towards the reader; in blocks.
 */
public final class OpenBookMesh {
    private OpenBookMesh() {}

    /** A texture region, in 0..1. */
    record Uv(float u0, float v0, float u1, float v1) {
        static Uv px16(float u0, float v0, float u1, float v1) {
            return new Uv(u0 / 16f, v0 / 16f, u1 / 16f, v1 / 16f);
        }

        float u(float f) {
            return u0 + (u1 - u0) * f;
        }

        float v(float f) {
            return v0 + (v1 - v0) * f;
        }
    }

    /**
     * One book's measure and texture: half the spread's width {@code w}, the page height {@code h}, the page block's
     * thickness {@code t} and the board's {@code c}.
     */
    public record Spec(ResourceLocation tex, float w, float h, float t, float c, Uv coverOut, Uv coverIn, Uv coverEdge,
                       Uv pageL, Uv pageR, Uv pageEdge, Uv spine, Uv ribbon, boolean grimoire) {
        Spec scaled(float k) {
            return new Spec(tex, w * k, h * k, t * k, c * k, coverOut, coverIn, coverEdge, pageL, pageR, pageEdge, spine, ribbon, grimoire);
        }
    }

    private static ResourceLocation tex(String path) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/" + path + ".png");
    }

    static final Spec PALM_QUIRE = new Spec(tex("item/palm_quire_parts"), 0.125f, 0.19f, 0.02f, 0.008f,
            Uv.px16(0, 0, 8, 11), Uv.px16(0, 0.5f, 8, 10.5f), Uv.px16(0, 11, 8, 12),
            Uv.px16(16, 0, 8, 11), Uv.px16(8, 0, 16, 11), Uv.px16(8, 11, 16, 13), Uv.px16(0, 11, 8, 12), Uv.px16(0, 12, 8, 13), false);
    static final Spec WITCH_GRIMOIRE = new Spec(tex("item/witch_grimoire_3d"), 0.22f, 0.30f, 0.04f, 0.013f,
            Uv.px16(0, 0, 8, 8), Uv.px16(0, 11, 8, 16), Uv.px16(11, 11, 16, 12),
            Uv.px16(8, 0, 12, 8), Uv.px16(12, 0, 16, 8), Uv.px16(0, 8, 8, 10), Uv.px16(0, 10, 8, 11), Uv.px16(10, 8, 11, 16), true);
    static final Spec GRIMOIRE = new Spec(tex("item/grimoire_3d"), 0.2f, 0.28f, 0.042f, 0.012f,
            Uv.px16(0, 0, 8, 8), Uv.px16(0.6f, 0.6f, 7.4f, 7.4f), Uv.px16(0, 0, 8, 1),
            Uv.px16(8, 0, 16, 8), Uv.px16(16, 0, 8, 8), Uv.px16(0, 8, 8, 12), Uv.px16(0, 0, 8, 1), Uv.px16(8, 8, 10, 16), true);
    /** Any other book: a written book, a book and quill, a mod's guide. */
    static final Spec PLAIN = new Spec(tex("entity/open_book_plain"), 0.17f, 0.23f, 0.028f, 0.01f,
            Uv.px16(0, 0, 8, 8), Uv.px16(0, 11, 8, 16), Uv.px16(11, 11, 16, 12),
            Uv.px16(8, 0, 12, 8), Uv.px16(12, 0, 16, 8), Uv.px16(0, 8, 8, 10), Uv.px16(0, 10, 8, 11), Uv.px16(10, 8, 11, 16), false);

    /** The book's look when held open, or null when the stack is no book one reads by holding it open. */
    public static Spec spec(ItemStack st) {
        if (st.isEmpty()) return null;
        if (st.is(ModItems.PALM_QUIRE.get())) return PALM_QUIRE;
        if (st.is(ModItems.WITCH_GRIMOIRE.get())) return WITCH_GRIMOIRE;
        if (st.is(ModItems.GRIMOIRE.get())) return GRIMOIRE;
        return DrawingPoses.readable(st) ? PLAIN : null;
    }

    /** Another mod's item that by its name is a book (a guide, a journal...). */
    static boolean bookish(ItemStack st) {
        return PageKind.of(st) == null && !(st.getItem() instanceof WrittenBookItem) && !(st.getItem() instanceof WritableBookItem)
                && DrawingPoses.readable(st);
    }

    // ---- geometry -------------------------------------------------------------------------------------------------

    /** How far the boards tip up out of flat when the book lies open, in degrees: a held book sags into a shallow V. */
    static final float VEE = 9f;

    /** The right half's fold: 0 open, 180 shut. */
    static float fold(float open) {
        float o = Math.max(0, open);
        return (1 - o) * (180 - 2 * VEE);
    }

    /**
     * The turning leaf's cross-section at {@code s} (0 at the spine, 1 at its free edge), in the book's x/y. {@code q} is
     * how far it has gone over (0..1), {@code dir} 1 from right to left, -1 back.
     */
    static float[] leaf(Spec b, float q, int dir, float s) {
        float e = q * q * (3 - 2 * q);
        float alpha = dir > 0 ? Mth.lerp(e, VEE, 180 - VEE) : Mth.lerp(e, 180 - VEE, VEE);
        // the free edge trails the part near the spine, most in mid-turn: a soft curl, not a stiff board
        float curl = -dir * Mth.sin(Mth.PI * q) * 62f;
        int n = 8;
        float len = b.w() * 0.97f, seg = len / n;
        float x = 0.004f, y = 0.002f;
        int upto = Math.round(s * n);
        for (int i = 0; i < upto; i++) {
            float a = (alpha + curl * (float) Math.pow((i + 0.5f) / n, 1.4f)) * Mth.DEG_TO_RAD;
            x += Mth.cos(a) * seg;
            y += Mth.sin(a) * seg;
        }
        return new float[]{x, y};
    }

    /** A point on the right page (u, v in -1..1 across it, v up the page away from the reader), lifted by {@code up}. */
    static Vector3f onRightPage(Spec b, float u, float v, float up) {
        float x = b.w() * (0.52f + 0.4f * Mth.clamp(u, -1.2f, 1.2f));
        float a = VEE * Mth.DEG_TO_RAD;
        float z = -b.h() * 0.42f * Mth.clamp(v, -1.2f, 1.2f);
        return new Vector3f(x * Mth.cos(a) - up * Mth.sin(a), x * Mth.sin(a) + up * Mth.cos(a), z);
    }

    /** The same on the left page, u running from its outer edge (-1) to the spine (1). */
    static Vector3f onLeftPage(Spec b, float u, float v, float up) {
        Vector3f r = onRightPage(b, -u, v, up);
        return new Vector3f(-r.x, r.y, r.z);
    }

    /** Where the hand under the book bears it: under the board of the side it holds ({@code side} -1 left, 1 right). */
    static Vector3f underBoard(Spec b, int side) {
        float a = VEE * Mth.DEG_TO_RAD;
        float x = b.w() * 0.78f, y = -b.t() - b.c() - 0.012f;
        return new Vector3f(side * (x * Mth.cos(a) - y * Mth.sin(a)), x * Mth.sin(a) + y * Mth.cos(a), b.h() * 0.3f);
    }

    // ---- drawing --------------------------------------------------------------------------------------------------

    private static final class Out {
        final VertexConsumer vc;
        final PoseStack.Pose pose;
        final int light;

        Out(VertexConsumer vc, PoseStack.Pose pose, int light) {
            this.vc = vc;
            this.pose = pose;
            this.light = light;
        }

        void vert(Vector3f p, float u, float v, Vector3f n) {
            vc.addVertex(pose, p.x, p.y, p.z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n.x, n.y, n.z);
        }

        /** A quad facing {@code n}: wound counter-clockwise seen from that side, whichever way the corners were given. */
        void quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d, Uv uv, Vector3f n) {
            Vector3f ab = new Vector3f(b).sub(a), ac = new Vector3f(c).sub(a);
            if (ab.cross(ac).dot(n) >= 0) {
                vert(a, uv.u0, uv.v0, n); vert(b, uv.u1, uv.v0, n); vert(c, uv.u1, uv.v1, n); vert(d, uv.u0, uv.v1, n);
            } else {
                vert(d, uv.u0, uv.v1, n); vert(c, uv.u1, uv.v1, n); vert(b, uv.u1, uv.v0, n); vert(a, uv.u0, uv.v0, n);
            }
        }

        /** A box turned by {@code deg} about the spine (the z axis). */
        void box(float deg, float x0, float y0, float z0, float x1, float y1, float z1, Uv top, Uv bottom, Uv side, Uv end) {
            float a = deg * Mth.DEG_TO_RAD, ca = Mth.cos(a), sa = Mth.sin(a);
            Vector3f[] p = new Vector3f[8];
            for (int i = 0; i < 8; i++) {
                float x = (i & 1) == 0 ? x0 : x1, y = (i & 2) == 0 ? y0 : y1, z = (i & 4) == 0 ? z0 : z1;
                p[i] = new Vector3f(x * ca - y * sa, x * sa + y * ca, z);
            }
            Vector3f up = new Vector3f(-sa, ca, 0), right = new Vector3f(ca, sa, 0);
            // top and bottom: u along x, v along z (the texture's top at the far edge)
            quad(p[2], p[3], p[7], p[6], top, up);
            quad(p[0], p[1], p[5], p[4], bottom, new Vector3f(up).negate());
            // the long edges (towards and away from the reader) and the two ends across the spread
            quad(p[4], p[5], p[7], p[6], side, new Vector3f(0, 0, 1));
            quad(p[0], p[1], p[3], p[2], side, new Vector3f(0, 0, -1));
            quad(p[1], p[5], p[7], p[3], end, right);
            quad(p[0], p[4], p[6], p[2], end, new Vector3f(right).negate());
        }
    }

    /**
     * Draws the book: {@code open} 0 shut .. 1 open (a little past 1 lays it flatter, as a spring overshoots), a leaf
     * turning when {@code turn} is in 0..1 (going over in {@code dir}).
     */
    public static void render(PoseStack ps, MultiBufferSource buffers, int light, Spec b, float open, float turn, int dir, float[] ribbon) {
        Out o = new Out(buffers.getBuffer(RenderType.entityCutout(b.tex())), ps.last(), light);
        float w = b.w(), h = b.h() / 2, t = b.t(), c = b.c(), g = 0.006f, lip = 0.008f;
        float vee = VEE * Math.min(1, Math.max(0, open)) + (open > 1 ? (1 - open) * 20 : 0);
        float rightDeg = vee + fold(open);
        // the left half stays on the hand, tipped up by the vee; the right one swings over onto it as the book shuts
        o.box(-vee, -w - lip, -t - c, -h - lip, 0, -t, h + lip, b.coverIn(), b.coverOut(), b.coverEdge(), b.coverEdge());
        o.box(-vee, -w, -t, -h, -g, 0, h, b.pageL(), b.coverIn(), b.pageEdge(), b.pageEdge());
        o.box(rightDeg, 0, -t - c, -h - lip, w + lip, -t, h + lip, b.coverIn(), b.coverOut(), b.coverEdge(), b.coverEdge());
        o.box(rightDeg, g, -t, -h, w, 0, h, b.pageR(), b.coverIn(), b.pageEdge(), b.pageEdge());
        spine(o, b, -vee, rightDeg, h + lip);
        if (ribbon != null) ribbon(o, b, ribbon);
        if (turn > 0 && turn < 1 && open > 0.6f) leafQuads(o, b, turn, dir, h);
    }

    /** The spine: a band round the hinge from the left board's back to the right one's. */
    private static void spine(Out o, OpenBookMesh.Spec b, float fromDeg, float toDeg, float h) {
        float r = b.t() + b.c() + 0.002f;
        int n = 6;
        for (int i = 0; i < n; i++) {
            float a0 = (fromDeg + (toDeg - fromDeg) * i / n - 90) * Mth.DEG_TO_RAD;
            float a1 = (fromDeg + (toDeg - fromDeg) * (i + 1) / n - 90) * Mth.DEG_TO_RAD;
            float sag = 0.006f * Mth.sin(Mth.PI * (i + 0.5f) / n);
            Vector3f p0 = new Vector3f(Mth.cos(a0) * (r + sag), Mth.sin(a0) * (r + sag), -h);
            Vector3f p1 = new Vector3f(Mth.cos(a1) * (r + sag), Mth.sin(a1) * (r + sag), -h);
            Vector3f p2 = new Vector3f(p1.x, p1.y, h), p3 = new Vector3f(p0.x, p0.y, h);
            float am = (a0 + a1) / 2;
            o.quad(p0, p1, p2, p3, b.spine(), new Vector3f(Mth.cos(am), Mth.sin(am), 0));
            o.quad(p0, p1, p2, p3, b.spine(), new Vector3f(-Mth.cos(am), -Mth.sin(am), 0));
        }
    }

    /** The ribbon bookmark along its points (x, y, z in turn): a flat strip, its width across the spread. */
    private static void ribbon(Out o, Spec b, float[] p) {
        int n = p.length / 3;
        float half = BookRibbon.WIDTH * b.w() / 0.22f / 2;
        Vector3f[] l = new Vector3f[n], r = new Vector3f[n];
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - 1), c = Math.min(n - 1, i + 1);
            Vector3f along = new Vector3f(p[c * 3] - p[a * 3], p[c * 3 + 1] - p[a * 3 + 1], p[c * 3 + 2] - p[a * 3 + 2]);
            if (along.lengthSquared() < 1e-9f) along.set(0, 0, 1);
            along.normalize();
            Vector3f across = new Vector3f(1, 0, 0).sub(new Vector3f(along).mul(along.x));
            if (across.lengthSquared() < 1e-6f) across.set(0, 1, 0);
            across.normalize().mul(half);
            Vector3f at = new Vector3f(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]);
            l[i] = new Vector3f(at).sub(across);
            r[i] = new Vector3f(at).add(across);
        }
        for (int i = 0; i + 1 < n; i++) {
            Uv uv = new Uv(b.ribbon().u0(), b.ribbon().v(i / (float) (n - 1)), b.ribbon().u1(), b.ribbon().v((i + 1) / (float) (n - 1)));
            Vector3f e1 = new Vector3f(r[i]).sub(l[i]), e2 = new Vector3f(l[i + 1]).sub(l[i]);
            Vector3f nrm = e1.cross(e2);
            if (nrm.lengthSquared() < 1e-12f) nrm.set(0, 1, 0);
            nrm.normalize();
            o.quad(l[i], r[i], r[i + 1], l[i + 1], uv, nrm);
            o.quad(l[i], r[i], r[i + 1], l[i + 1], uv, new Vector3f(nrm).negate());
        }
    }

    private static void leafQuads(Out o, Spec b, float q, int dir, float h) {
        int n = 8;
        float[] prev = leaf(b, q, dir, 0);
        for (int i = 1; i <= n; i++) {
            float[] p = leaf(b, q, dir, i / (float) n);
            Vector3f a = new Vector3f(prev[0], prev[1], -h + 0.004f), bb = new Vector3f(p[0], p[1], -h + 0.004f);
            Vector3f c = new Vector3f(p[0], p[1], h - 0.004f), d = new Vector3f(prev[0], prev[1], h - 0.004f);
            float dx = p[0] - prev[0], dy = p[1] - prev[1], len = Mth.sqrt(dx * dx + dy * dy);
            Vector3f nUp = new Vector3f(-dy / len, dx / len, 0);
            float s0 = (i - 1) / (float) n, s1 = i / (float) n;
            // the face that lay up on the right page shows that page; its back is the next spread's left page
            Uv front = new Uv(b.pageR().u(s0), b.pageR().v0(), b.pageR().u(s1), b.pageR().v1());
            Uv back = new Uv(b.pageL().u(1 - s0), b.pageL().v0(), b.pageL().u(1 - s1), b.pageL().v1());
            o.quad(a, bb, c, d, front, nUp);
            o.quad(a, bb, c, d, back, new Vector3f(nUp).negate());
            prev = p;
        }
    }
}
