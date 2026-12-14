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
                       Uv pageL, Uv pageR, Uv pageEdge, Uv spine, Uv ribbon, boolean grimoire, boolean round) {
        Spec scaled(float k) {
            return new Spec(tex, w * k, h * k, t * k, c * k, coverOut, coverIn, coverEdge, pageL, pageR, pageEdge, spine, ribbon, grimoire, round);
        }
    }

    private static ResourceLocation tex(String path) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/" + path + ".png");
    }

    /** The palm quire is round: a pad of round leaves between two round boards, bound at one edge, strapped to the palm. */
    static final Spec PALM_QUIRE = new Spec(tex("item/palm_quire_round"), 0.15f, 0.156f, 0.022f, 0.008f,
            Uv.px16(0, 0, 5.5f, 5.5f), Uv.px16(0, 8, 5.5f, 13.5f), Uv.px16(0, 6, 8, 6.25f),
            Uv.px16(11, 0, 5.5f, 5.5f), Uv.px16(5.5f, 0, 11, 5.5f), Uv.px16(0, 5.5f, 8, 6), Uv.px16(0, 6, 8, 6.25f), Uv.px16(0, 6.5f, 8, 7), false, true);
    static final Spec WITCH_GRIMOIRE = new Spec(tex("item/witch_grimoire_3d"), 0.22f, 0.30f, 0.04f, 0.013f,
            Uv.px16(0, 0, 8, 8), Uv.px16(0, 11, 8, 16), Uv.px16(11, 11, 16, 12),
            Uv.px16(8, 0, 12, 8), Uv.px16(12, 0, 16, 8), Uv.px16(0, 8, 8, 10), Uv.px16(0, 10, 8, 11), Uv.px16(10, 8, 11, 16), true, false);
    static final Spec GRIMOIRE = new Spec(tex("item/grimoire_3d"), 0.2f, 0.28f, 0.042f, 0.012f,
            Uv.px16(0, 0, 8, 8), Uv.px16(0.6f, 0.6f, 7.4f, 7.4f), Uv.px16(0, 0, 8, 1),
            Uv.px16(8, 0, 16, 8), Uv.px16(16, 0, 8, 8), Uv.px16(0, 8, 8, 12), Uv.px16(0, 0, 8, 1), Uv.px16(8, 8, 10, 16), true, false);
    /** Any other book: a written book, a book and quill, a mod's guide. */
    static final Spec PLAIN = new Spec(tex("entity/open_book_plain"), 0.17f, 0.23f, 0.028f, 0.01f,
            Uv.px16(0, 0, 8, 8), Uv.px16(0, 11, 8, 16), Uv.px16(11, 11, 16, 12),
            Uv.px16(8, 0, 12, 8), Uv.px16(12, 0, 16, 8), Uv.px16(0, 8, 8, 10), Uv.px16(0, 10, 8, 11), Uv.px16(10, 8, 11, 16), false, false);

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

    /** The left half's tip out of flat at this opening: the vee, laid flatter when the opening spring overshoots. */
    static float vee(float open) {
        return VEE * Math.min(1, Math.max(0, open)) + (open > 1 ? (1 - open) * 20 : 0);
    }

    /** The right half's turn about the spine at this opening. */
    static float rightDeg(float open) {
        return vee(open) + fold(open);
    }

    /** A round book's leaves: the circle's centre out from the spine, as a share of its radius (the rest is the binding). */
    private static final float ROUND_CENTRE = 0.92f;

    /** A round book's radius: its leaves reach from the spine to the spread's half width. */
    static float radius(Spec b) {
        return b.w() / (1 + ROUND_CENTRE);
    }

    /** How far a page reaches either way from the middle line at {@code x} out from the spine: half its height, or less on a round one. */
    static float halfHeight(Spec b, float x) {
        if (!b.round()) return b.h() / 2;
        float r = radius(b), d = x - r * ROUND_CENTRE;
        return Mth.sqrt(Math.max(0, r * r - d * d));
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

        /** A quad facing {@code n} with a texture point for each corner (u, v in turn). */
        void quad4(Vector3f a, Vector3f b, Vector3f c, Vector3f d, float[] uv, Vector3f n) {
            Vector3f ab = new Vector3f(b).sub(a), ac = new Vector3f(c).sub(a);
            if (ab.cross(ac).dot(n) >= 0) {
                vert(a, uv[0], uv[1], n); vert(b, uv[2], uv[3], n); vert(c, uv[4], uv[5], n); vert(d, uv[6], uv[7], n);
            } else {
                vert(d, uv[6], uv[7], n); vert(c, uv[4], uv[5], n); vert(b, uv[2], uv[3], n); vert(a, uv[0], uv[1], n);
            }
        }

        /** A triangle facing {@code n} (drawn as a quad with its last corner doubled). */
        void tri(Vector3f a, Vector3f b, Vector3f c, float[] ua, float[] ub, float[] uc, Vector3f n) {
            quad4(a, b, c, c, new float[]{ua[0], ua[1], ub[0], ub[1], uc[0], uc[1], uc[0], uc[1]}, n);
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
    public static void render(PoseStack ps, MultiBufferSource buffers, int light, Spec b, float open, float turn, int dir, float[][] ribbon) {
        Out o = new Out(buffers.getBuffer(RenderType.entityCutout(b.tex())), ps.last(), light);
        float w = b.w(), h = b.h() / 2, t = b.t(), c = b.c(), g = 0.006f, lip = 0.008f;
        float vee = vee(open);
        float rightDeg = rightDeg(open);
        if (b.round()) {
            renderRound(o, b, vee, rightDeg, lip);
            if (turn > 0 && turn < 1 && open > 0.6f) leafQuads(o, b, turn, dir, h);
            return;
        }
        // the left half stays on the hand, tipped up by the vee; the right one swings over onto it as the book shuts
        o.box(-vee, -w - lip, -t - c, -h - lip, 0, -t, h + lip, b.coverIn(), b.coverOut(), b.coverEdge(), b.coverEdge());
        o.box(-vee, -w, -t, -h, -g, 0, h, b.pageL(), b.coverIn(), b.pageEdge(), b.pageEdge());
        o.box(rightDeg, 0, -t - c, -h - lip, w + lip, -t, h + lip, b.coverIn(), b.coverOut(), b.coverEdge(), b.coverEdge());
        o.box(rightDeg, g, -t, -h, w, 0, h, b.pageR(), b.coverIn(), b.pageEdge(), b.pageEdge());
        spine(o, b, -vee, rightDeg, h + lip);
        if (ribbon != null) ribbon(o, b, ribbon[0], ribbon[1]);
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

    /** The bookmark: a flat cloth strip through its points, {@code across} giving its lie at each, its tail forked. */
    private static void ribbon(Out o, Spec b, float[] p, float[] across) {
        int n = p.length / 3;
        float half = BookMark.width(b) / 2;
        Vector3f[] l = new Vector3f[n], r = new Vector3f[n], m = new Vector3f[n];
        for (int i = 0; i < n; i++) {
            m[i] = new Vector3f(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]);
            Vector3f x = new Vector3f(across[i * 3], across[i * 3 + 1], across[i * 3 + 2]).mul(half);
            l[i] = new Vector3f(m[i]).sub(x);
            r[i] = new Vector3f(m[i]).add(x);
        }
        Uv rib = b.ribbon();
        for (int i = 0; i + 1 < n; i++) {
            Uv uv = new Uv(rib.u0(), rib.v(i / (float) (n - 1)), rib.u1(), rib.v((i + 1) / (float) (n - 1)));
            Vector3f nrm = normal(l[i], r[i], l[i + 1]);
            if (i + 2 < n) {
                o.quad(l[i], r[i], r[i + 1], l[i + 1], uv, nrm);
                o.quad(l[i], r[i], r[i + 1], l[i + 1], uv, new Vector3f(nrm).negate());
            } else {
                // the swallowtail: the middle of the end cut back between two points
                Vector3f along = new Vector3f(m[i + 1]).sub(m[i]);
                Vector3f notch = new Vector3f(m[i + 1]).sub(along.mul(0.85f));
                Uv a = new Uv(rib.u0(), uv.v0(), rib.u(0.5f), uv.v1()), c = new Uv(rib.u(0.5f), uv.v0(), rib.u1(), uv.v1());
                for (Vector3f side : new Vector3f[]{nrm, new Vector3f(nrm).negate()}) {
                    o.quad(l[i], m[i], notch, l[i + 1], a, side);
                    o.quad(m[i], r[i], r[i + 1], notch, c, side);
                }
            }
        }
    }

    private static Vector3f normal(Vector3f a, Vector3f b, Vector3f c) {
        Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
        if (n.lengthSquared() < 1e-12f) return new Vector3f(0, 1, 0);
        return n.normalize();
    }

    /** A round book: each half a round board and a round block of leaves, cut straight where they meet the spine. */
    private static void renderRound(Out o, Spec b, float vee, float rightDeg, float lip) {
        float t = b.t(), c = b.c(), r = radius(b), cx = r * ROUND_CENTRE;
        disc(o, -vee, -1, -t - c, -t, cx, r + lip, b.coverIn(), b.coverOut(), b.coverEdge());
        disc(o, -vee, -1, -t, 0, cx, r, b.pageL(), b.coverIn(), b.pageEdge());
        disc(o, rightDeg, 1, -t - c, -t, cx, r + lip, b.coverIn(), b.coverOut(), b.coverEdge());
        disc(o, rightDeg, 1, -t, 0, cx, r, b.pageR(), b.coverIn(), b.pageEdge());
        float bind = Mth.sqrt(Math.max(0, (r + lip) * (r + lip) - cx * cx));
        spine(o, b, -vee, rightDeg, bind);
        // the strap round the back board, that holds the quire on the palm
        float x0 = -(cx + r) - lip, x1 = -0.002f, y0 = -t - c - 0.004f, y1 = -t - c;
        o.box(-vee, x0, y0, -0.012f, x1, y1, 0.012f, b.ribbon(), b.ribbon(), b.ribbon(), b.ribbon());
    }

    /**
     * One round slab between {@code y0} and {@code y1}, its circle of radius {@code r} centred out from the spine on the
     * {@code side} (-1 left, 1 right) and cut along the spine; turned by {@code deg} about the spine. Textures map the
     * circle's square onto their regions.
     */
    private static void disc(Out o, float deg, int side, float y0, float y1, float cx, float r, Uv top, Uv bottom, Uv edge) {
        float ang = deg * Mth.DEG_TO_RAD, ca = Mth.cos(ang), sa = Mth.sin(ang);
        float max = (float) Math.acos(Mth.clamp(-cx / r, -1, 1));
        int n = 18;
        float[] xs = new float[n + 1], zs = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float th = -max + 2 * max * i / n;
            xs[i] = Math.max(0, cx + r * Mth.cos(th));
            zs[i] = r * Mth.sin(th);
        }
        Vector3f up = new Vector3f(-sa, ca, 0), down = new Vector3f(up).negate();
        for (int f = 0; f < 2; f++) {
            float y = f == 0 ? y1 : y0;
            Uv uv = f == 0 ? top : bottom;
            Vector3f nrm = f == 0 ? up : down;
            Vector3f centre = at(side * cx, y, 0, ca, sa);
            float[] cu = discUv(uv, side, cx, 0, cx, r);
            for (int i = 0; i < n; i++) {
                Vector3f p0 = at(side * xs[i], y, zs[i], ca, sa), p1 = at(side * xs[i + 1], y, zs[i + 1], ca, sa);
                o.tri(centre, p0, p1, cu, discUv(uv, side, xs[i], zs[i], cx, r), discUv(uv, side, xs[i + 1], zs[i + 1], cx, r), nrm);
            }
            Vector3f q0 = at(side * xs[n], y, zs[n], ca, sa), q1 = at(side * xs[0], y, zs[0], ca, sa);
            o.tri(centre, q0, q1, cu, discUv(uv, side, xs[n], zs[n], cx, r), discUv(uv, side, xs[0], zs[0], cx, r), nrm);
        }
        for (int i = 0; i < n; i++) {
            float thm = -max + 2 * max * (i + 0.5f) / n;
            Vector3f nrm = new Vector3f(side * Mth.cos(thm) * ca, side * Mth.cos(thm) * sa, Mth.sin(thm));
            Vector3f a0 = at(side * xs[i], y0, zs[i], ca, sa), a1 = at(side * xs[i + 1], y0, zs[i + 1], ca, sa);
            Vector3f b1 = at(side * xs[i + 1], y1, zs[i + 1], ca, sa), b0 = at(side * xs[i], y1, zs[i], ca, sa);
            Uv e = new Uv(edge.u(i / (float) n), edge.v0(), edge.u((i + 1) / (float) n), edge.v1());
            o.quad(a0, a1, b1, b0, e, nrm);
        }
        // the straight cut along the spine
        Vector3f s0 = at(side * xs[0], y0, zs[0], ca, sa), s1 = at(side * xs[n], y0, zs[n], ca, sa);
        Vector3f s2 = at(side * xs[n], y1, zs[n], ca, sa), s3 = at(side * xs[0], y1, zs[0], ca, sa);
        o.quad(s0, s1, s2, s3, edge, new Vector3f(-side * ca, -side * sa, 0));
    }

    private static Vector3f at(float x, float y, float z, float ca, float sa) {
        return new Vector3f(x * ca - y * sa, x * sa + y * ca, z);
    }

    /** A point of a round slab in its texture region: the circle's square stretched over it, mirrored on the left. */
    private static float[] discUv(Uv uv, int side, float x, float z, float cx, float r) {
        float fu = (x - (cx - r)) / (2 * r), fv = (z + r) / (2 * r);
        if (side < 0) fu = 1 - fu;
        return new float[]{uv.u(Mth.clamp(fu, 0, 1)), uv.v(Mth.clamp(fv, 0, 1))};
    }

    /** How far from the spine a leaf reaches at {@code s} along it, laid flat. */
    private static float len0(Spec b, float s) {
        return 0.004f + b.w() * 0.97f * s;
    }

    private static void leafQuads(Out o, Spec b, float q, int dir, float h) {
        int n = 8;
        float[] prev = leaf(b, q, dir, 0);
        for (int i = 1; i <= n; i++) {
            float[] p = leaf(b, q, dir, i / (float) n);
            // a round leaf is as tall at each distance from the spine as the circle there
            float h0 = Math.min(h, halfHeight(b, len0(b, (i - 1) / (float) n))) - 0.004f, h1 = Math.min(h, halfHeight(b, len0(b, i / (float) n))) - 0.004f;
            h0 = Math.max(h0, 0.001f);
            h1 = Math.max(h1, 0.001f);
            Vector3f a = new Vector3f(prev[0], prev[1], -h0), bb = new Vector3f(p[0], p[1], -h1);
            Vector3f c = new Vector3f(p[0], p[1], h1), d = new Vector3f(prev[0], prev[1], h0);
            float dx = p[0] - prev[0], dy = p[1] - prev[1], len = Mth.sqrt(dx * dx + dy * dy);
            Vector3f nUp = new Vector3f(-dy / len, dx / len, 0);
            float s0 = (i - 1) / (float) n, s1 = i / (float) n;
            // the face that lay up on the right page shows that page; its back is the next spread's left page
            if (!b.round()) {
                Uv front = new Uv(b.pageR().u(s0), b.pageR().v0(), b.pageR().u(s1), b.pageR().v1());
                Uv back = new Uv(b.pageL().u(1 - s0), b.pageL().v0(), b.pageL().u(1 - s1), b.pageL().v1());
                o.quad(a, bb, c, d, front, nUp);
                o.quad(a, bb, c, d, back, new Vector3f(nUp).negate());
            } else {
                // the round leaf's texture is cut to its outline, as the round page is
                float r = radius(b), cx = r * ROUND_CENTRE;
                float x0 = len0(b, s0), x1 = len0(b, s1);
                float[] fa = {(x0 - (cx - r)) / (2 * r), 0.5f - (h0 + 0.004f) / (2 * r)}, fb = {(x1 - (cx - r)) / (2 * r), 0.5f - (h1 + 0.004f) / (2 * r)};
                Uv f = b.pageR(), k = b.pageL();
                o.quad4(a, bb, c, d, new float[]{f.u(fa[0]), f.v(fa[1]), f.u(fb[0]), f.v(fb[1]), f.u(fb[0]), f.v(1 - fb[1]), f.u(fa[0]), f.v(1 - fa[1])}, nUp);
                o.quad4(a, bb, c, d, new float[]{k.u(1 - fa[0]), k.v(fa[1]), k.u(1 - fb[0]), k.v(fb[1]), k.u(1 - fb[0]), k.v(1 - fb[1]), k.u(1 - fa[0]), k.v(1 - fa[1])}, new Vector3f(nUp).negate());
            }
            prev = p;
        }
    }
}
