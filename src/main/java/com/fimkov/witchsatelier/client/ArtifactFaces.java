package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.registry.ModItems;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * A dormant artifact as the page screen shows it: the very face its glyph goes on, large and flat towards the eye where
 * the page's ring lies, with enough of the rest of the thing round it, seen a little from the front, to know it by. The
 * barrel's lid with its staves running down below it, the paving stone's top over its two halves, the saucer's inside,
 * the band round the staff, and so on.
 * <p>
 * Each is painted once, texel by texel, into a picture of its own in Minecraft-sized pixels ({@link #K} to a page radius),
 * using the mod's own block textures where the thing has them, and drawn over the page's area each frame. Page units:
 * u to the right, v up, the page's ring of radius 1 round the middle.
 */
final class ArtifactFaces {
    private ArtifactFaces() {}

    /** Texels to a page radius, and how far the picture reaches each way, in page radii. */
    static final int K = 30;
    static final float HALF_W = 2.4f, HALF_H = 1.5f;

    private interface Painter {
        int paint(double u, double v);
    }

    /** What the screen needs of one artifact: its picture and the point on its left edge where the hand holds it. */
    record Face(ResourceLocation tex, float holdU, float holdV) {}

    private static final Map<Item, Face> FACES = new HashMap<>();

    static Face face(ItemStack stack) {
        Item item = stack.getItem();
        Face f = FACES.get(item);
        if (f != null) return f;
        Painter p;
        float hu, hv;
        if (stack.is(ModItems.WASHING_BARREL.get())) { p = ArtifactFaces::barrel; hu = -1.04f; hv = -0.3f; }
        else if (stack.is(ModItems.GLOWSTONE_PATH.get())) { p = ArtifactFaces::path; hu = -1.07f; hv = -0.35f; }
        else if (stack.is(ModItems.VOID_BASIN.get())) { p = ArtifactFaces::basin; hu = -1.35f; hv = -0.35f; }
        else if (stack.is(ModItems.ARCANE_LENS.get())) { p = ArtifactFaces::lens; hu = -1.16f; hv = -0.35f; }
        else if (stack.is(ModItems.SNUGSTONE.get())) { p = ArtifactFaces::snugstone; hu = -1.5f; hv = -0.3f; }
        else if (stack.is(ModItems.RAINCLEAVER.get())) { p = ArtifactFaces::raincleaver; hu = -1.15f; hv = -0.85f; }
        else if (stack.is(ModItems.TENT_STAFF.get())) { p = ArtifactFaces::staff; hu = -1.05f; hv = -1.25f; }
        else if (stack.is(ModItems.MIRROR_MANTLE.get())) { p = ArtifactFaces::mantle; hu = -1.85f; hv = -0.5f; }
        else if (stack.is(ModItems.CAPTURE_PENNANT.get())) { p = ArtifactFaces::pennant; hu = -2.05f; hv = -0.6f; }
        else if (stack.is(ModItems.LIGHT_TRACER_BANGLE.get())) { p = ArtifactFaces::bangle; hu = -1.95f; hv = -0.45f; }
        else if (stack.is(ModItems.VAPOR_BUBBLE.get())) { p = ArtifactFaces::saucer; hu = -1.3f; hv = -0.35f; }
        else if (stack.is(ModItems.GUIDANCE_ORB.get())) { p = ArtifactFaces::orb; hu = -0.78f; hv = -1.32f; }
        else { p = ArtifactFaces::plain; hu = -1.1f; hv = -0.3f; }
        ResourceLocation loc = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID,
                "dynamic/artifact_face_" + BuiltInRegistries.ITEM.getKey(item).getPath());
        Minecraft.getInstance().getTextureManager().register(loc, new DynamicTexture(paint(p)));
        f = new Face(loc, hu, hv);
        FACES.put(item, f);
        return f;
    }

    /** Draws the artifact's face, its ring's middle at (cx, cy), r to a page radius. */
    static Face render(GuiGraphics g, ItemStack stack, float cx, float cy, float r) {
        Face f = face(stack);
        int w = Math.round(2 * HALF_W * K), h = Math.round(2 * HALF_H * K);
        RenderSystem.enableBlend();
        int x0 = Math.round(cx - HALF_W * r), y0 = Math.round(cy - HALF_H * r);
        g.blit(f.tex(), x0, y0, Math.round(cx + HALF_W * r) - x0, Math.round(cy + HALF_H * r) - y0, 0, 0, w, h, w, h);
        return f;
    }

    private static NativeImage paint(Painter p) {
        int w = Math.round(2 * HALF_W * K), h = Math.round(2 * HALF_H * K);
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            double u = (x + 0.5) / K - HALF_W, v = HALF_H - (y + 0.5) / K;
            px[y * w + x] = p.paint(u, v);
        }
        NativeImage img = new NativeImage(w, h, true);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = px[y * w + x];
            // a dark outline where the thing meets the empty air, as item pixels have
            if ((c >>> 24) != 0) {
                boolean rim = x == 0 || y == 0 || x == w - 1 || y == h - 1
                        || (px[y * w + x - 1] >>> 24) == 0 || (px[y * w + x + 1] >>> 24) == 0
                        || (px[(y - 1) * w + x] >>> 24) == 0 || (px[(y + 1) * w + x] >>> 24) == 0;
                if (rim && x > 0 && y > 0 && x < w - 1 && y < h - 1) c = mul(c, 0.45);
            }
            img.setPixelRGBA(x, y, abgr(c));
        }
        return img;
    }

    // ---- helpers --------------------------------------------------------------------------------------------------

    private static int abgr(int argb) {
        return argb & 0xFF00FF00 | (argb >> 16 & 255) | (argb & 255) << 16;
    }

    static int rgb(int r, int g, int b) {
        return 0xFF000000 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }

    private static int clamp(int c) {
        return Math.max(0, Math.min(255, c));
    }

    static int mul(int argb, double k) {
        return argb & 0xFF000000 | clamp((int) ((argb >> 16 & 255) * k)) << 16 | clamp((int) ((argb >> 8 & 255) * k)) << 8
                | clamp((int) ((argb & 255) * k));
    }

    private static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return rgb(r, g, bl);
    }

    /** A steady speckle for texel (u, v): the same every time the picture is painted. */
    private static int hash(double u, double v) {
        int x = (int) Math.floor(u * K), y = (int) Math.floor(v * K);
        int h = x * 73856093 ^ y * 19349663;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        return (h ^ h >>> 15) & 0x7FFFFFFF;
    }

    /** Light from the upper left, for a flat face: a little brighter there, a little darker to the lower right. */
    private static double lit(double u, double v, double span) {
        return 1 + 0.07 * (-u + v) / span;
    }

    private record Tex(int n, int[] px) {
        int at(double x, double y) {
            int ix = Math.floorMod((int) Math.floor(x), n), iy = Math.floorMod((int) Math.floor(y), n);
            return px[iy * n + ix];
        }
    }

    private static final Map<String, Tex> TEXTURES = new HashMap<>();

    /** One of the mod's block textures, its first frame, as ARGB pixels. */
    private static Tex tex(String name) {
        return TEXTURES.computeIfAbsent(name, n -> {
            ResourceLocation loc = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/block/" + n + ".png");
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(loc); NativeImage im = NativeImage.read(in)) {
                int size = im.getWidth();
                int[] px = new int[size * size];
                for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) px[y * size + x] = abgr(im.getPixelRGBA(x, y));
                return new Tex(size, px);
            } catch (Exception e) {
                int[] px = new int[256];
                java.util.Arrays.fill(px, 0xFF8A6A4A);
                return new Tex(16, px);
            }
        });
    }

    /** Texture pixels to a page unit: two texels of the picture to each pixel of a 16 pixel texture. */
    private static final double TP = K / 2.0;

    // ---- the faces ------------------------------------------------------------------------------------------------

    /** Washing Barrel: its round lid seen from above, the ring of stave ends round it, and the staves running down. */
    private static int barrel(double u, double v) {
        double R = 1.04, D = 0.85;
        double d = Math.hypot(u, v);
        Tex lid = tex("washing_barrel_bottom"), side = tex("washing_barrel_side");
        if (d <= R) {
            if (d > R * 0.88) {
                double a = Math.atan2(v, u);
                int stave = (int) Math.floor((a + Math.PI) / (2 * Math.PI) * 30);
                int c = side.at(stave % 2 == 0 ? 3 : 9, 6);
                double k = 1.05 + 0.18 * (-u + v) / R + (stave % 2) * 0.05;
                if (d > R * 0.97) k *= 0.8;
                return mul(c, k);
            }
            int c = lid.at((u + 4) * TP, (4 - v) * TP);
            double k = lit(u, v, R);
            if (d > R * 0.82) k *= 0.82; // the lid sits a little down in the staves
            return mul(c, k);
        }
        // the barrel's side: the lower edge of the slice at depth t passes through (u, v)
        if (v > 0) return 0;
        double lo = 0, hi = 1;
        if (!onSide(u, v, R, D, 1)) return 0;
        for (int i = 0; i < 24; i++) {
            double mid = (lo + hi) / 2;
            if (onSide(u, v, R, D, mid)) hi = mid; else lo = mid;
        }
        double t = hi, rho = R * (1 - 0.1 * t);
        double th = Math.asin(Math.max(-1, Math.min(1, u / rho)));
        int c = side.at(th / (Math.PI / 4) * 16, t * 15.99);
        double k = 0.55 + 0.45 * Math.cos(th) - 0.12 * Math.sin(th);
        if (t < 0.05) k *= 0.7;
        return mul(c, k);
    }

    private static boolean onSide(double u, double v, double R, double D, double t) {
        double rho = R * (1 - 0.1 * t);
        if (Math.abs(u) > rho) return false;
        return v >= -D * t - Math.sqrt(rho * rho - u * u);
    }

    /** Glowstone Path: the paving stone's top, its carved ring, the two halves of the slab below. */
    private static int path(double u, double v) {
        double H = 1.07, D = 0.5;
        Tex top = tex("glowstone_path_top"), side = tex("glowstone_path_side");
        if (Math.abs(u) <= H && Math.abs(v) <= H) {
            int c = top.at((u + H) / (2 * H) * 16, (H - v) / (2 * H) * 16);
            double k = lit(u, v, H);
            double e = 1.0 / K;
            if (H - v < e * 1.5 || u + H < e * 1.5) k *= 1.15;
            if (v + H < e * 1.5 || H - u < e * 1.5) k *= 0.8;
            return mul(c, k);
        }
        if (v < -H && v >= -H - D) {
            double t = (-H - v) / D, w = H * (1 - 0.08 * t);
            if (Math.abs(u) > w) return 0;
            return mul(side.at((u + w) / (2 * w) * 16, t * 15.99), 0.82 - 0.15 * t);
        }
        return 0;
    }

    /** Void Basin: looking down into the basin, its starry floor where the glyph goes, the far wall and the rim. */
    private static int basin(double u, double v) {
        double H = 1.35, D = 0.42, oy = 0.18, open = 1.12;
        Tex top = tex("void_basin_top"), inner = tex("void_basin_inner"), side = tex("void_basin_side");
        if (Math.abs(u) <= H && v <= H + oy && v >= -H + oy) {
            double dOpen = Math.hypot(u, v - oy);
            if (dOpen <= open) {
                double dFloor = Math.hypot(u, v);
                if (dFloor <= 1.04) {
                    int c = inner.at((u + 4) * TP, (4 - v) * TP);
                    return mul(c, 1.0 - 0.35 * Math.max(0, dFloor - 0.6));
                }
                // the far inside wall, in shadow
                return mul(side.at((u + 4) * TP, (v - oy) * 30), 0.45);
            }
            return mul(top.at((u + 4) * TP, (4 - v) * TP), lit(u, v, H));
        }
        if (v < -H + oy && v >= -H + oy - D) {
            double t = (-H + oy - v) / D, w = H * (1 - 0.08 * t);
            if (Math.abs(u) > w) return 0;
            return mul(side.at((u + w) / (2 * w) * 16, t * 15.99), 0.8 - 0.15 * t);
        }
        return 0;
    }

    /** Arcane Lens: the great glass in its brass frame, face on, and the frame's legs below. */
    private static int lens(double u, double v) {
        double R = 1.0, F = 1.16;
        Tex glass = tex("arcane_lens_glass"), frame = tex("arcane_lens_frame");
        double d = Math.hypot(u, v);
        if (d <= R) {
            int c = glass.at((u + 4) * TP * 0.5, (4 - v) * TP * 0.5);
            double k = 1.0 + 0.1 * (-u + v);
            double band = u + v;
            if (band > 0.55 && band < 0.78 && d < 0.88) k *= 1.25;
            if (d > 0.93) k *= 0.8;
            return mul(c, k);
        }
        if (d <= F) {
            double a = Math.atan2(v, u);
            int c = frame.at(a / Math.PI * 16, (d - R) * K);
            return mul(c, 1.0 + 0.18 * Math.sin(a + Math.PI / 4));
        }
        // the frame's own thickness, seen below and to the right
        if (Math.hypot(u - 0.03, v + 0.07) <= F) return mul(frame.at(u * K, 3), 0.5);
        // two legs down from the frame, and the foot they stand in
        for (double a : new double[]{-2.25, -0.89}) {
            double sx = Math.cos(a) * F, sy = Math.sin(a) * F;
            double ex = sx * 1.25, ey = -1.6;
            double t = (v - sy) / (ey - sy);
            if (t < 0 || t > 1) continue;
            double lx = sx + (ex - sx) * t;
            if (Math.abs(u - lx) < 0.09) return mul(frame.at(u * K, v * K), 0.85 - 0.25 * t);
        }
        if (v < -1.38 && v > -1.52 && Math.abs(u) < 1.0) return mul(frame.at(u * K, v * K), 0.7);
        return 0;
    }

    /** Snugstone: the warm round face set in the pebble, the pebble's grey rim round it and its underside. */
    private static int snugstone(double u, double v) {
        double ex = 1.55, ey = 1.22;
        double d = Math.hypot(u, v);
        int h = hash(u, v);
        if (d <= 1.0) {
            int c = mix(rgb(255, 214, 112), rgb(228, 112, 36), d * d);
            if (h % 9 == 0) c = mul(c, 0.9);
            else if (h % 13 == 0) c = mul(c, 1.08);
            return mul(c, lit(u, v, 1.4));
        }
        if (d <= 1.07) return rgb(150, 72, 30);
        double e = (u / ex) * (u / ex) + (v / ey) * (v / ey);
        if (e <= 1) {
            int c = h % 5 == 0 ? rgb(176, 166, 148) : h % 7 == 0 ? rgb(214, 204, 184) : rgb(196, 186, 166);
            return mul(c, lit(u, v, 1.5) - 0.12 * Math.max(0, Math.sqrt(e) - 0.8) / 0.2);
        }
        double e2 = (u / ex) * (u / ex) + ((v + 0.24) / ey) * ((v + 0.24) / ey);
        if (e2 <= 1 && v < 0) return h % 6 == 0 ? rgb(104, 96, 84) : rgb(122, 114, 100);
        return 0;
    }

    /** Raincleaver: the broad flat of the blade above the guard, its edges lined with the tiny linked glyphs. */
    private static int raincleaver(double u, double v) {
        double half = 1.15, guard = -1.12;
        double a = Math.abs(u);
        if (v >= guard) {
            double w = half - Math.max(0, v - 1.2) * 0.4;
            if (a > w) return 0;
            int c;
            if (a < 0.05) c = rgb(214, 242, 255);
            else if (a < 0.26) c = rgb(150, 200, 236);
            else c = mix(rgb(180, 222, 246), rgb(122, 172, 216), (a - 0.26) / (w - 0.26));
            if (a > w - 0.13) c = rgb(228, 246, 255);
            // the tiny glyphs along both edges: small rings, one after another
            double gu = a - (w - 0.3), gv = v * K % 6;
            if (Math.abs(gu) < 0.08 && (gv < 1 || (gv > 2.5 && gv < 3.5 && Math.abs(gu) > 0.04))) c = rgb(104, 152, 200);
            return mul(c, lit(u, v, 1.5));
        }
        if (v >= guard - 0.22) {
            if (a > 1.75) return 0;
            int c = v > guard - 0.05 ? rgb(150, 160, 176) : rgb(92, 102, 118);
            return mul(c, 1 - 0.15 * a / 1.75);
        }
        if (a < 0.36) {
            int c = (int) Math.floor((v + u * 0.5) * K / 3) % 2 == 0 ? rgb(104, 68, 42) : rgb(84, 54, 32);
            return mul(c, 0.8 + 0.2 * Math.cos(a / 0.36 * Math.PI / 2));
        }
        return 0;
    }

    /** Ins-tent Staff: the wrapped band round the shaft where the seal goes, between its gold rings. */
    private static int staff(double u, double v) {
        double half = 1.05, a = Math.abs(u);
        if (a > half) return 0;
        double th = Math.asin(u / half);
        double k = 0.62 + 0.38 * Math.cos(th) - 0.1 * Math.sin(th);
        int h = hash(u * 0.3, v);
        int c;
        if (Math.abs(v) <= 1.08) {
            double wrap = (v * 3 + th * 0.9) % 0.6;
            if (wrap < 0) wrap += 0.6;
            c = wrap < 0.07 ? rgb(56, 96, 44) : rgb(84, 134, 62);
            if (h % 11 == 0) c = mul(c, 1.07);
        } else if (Math.abs(v) <= 1.22) {
            c = Math.abs(v) < 1.12 || Math.abs(v) > 1.18 ? rgb(176, 132, 46) : rgb(232, 188, 76);
        } else {
            c = h % 4 == 0 ? rgb(118, 78, 44) : rgb(140, 96, 56);
        }
        return mul(c, k);
    }

    /** Mirror Mantle: the cloth laid open, its back panel where the Mirror is woven, the hood at the top. */
    private static int mantle(double u, double v) {
        double a = Math.abs(u);
        double top = a < 0.6 ? 1.42 - 0.3 * (a / 0.6) * (a / 0.6) : 1.12 + 0.06 * Math.cos(a * 2);
        if (v > top || a > 1.95) return 0;
        int c = rgb(226, 229, 238);
        double k = 1 + 0.07 * Math.sin(u * 5.2 + 0.4) - 0.04 * Math.max(0, a - 1.2);
        if (((int) Math.floor(u * K) + (int) Math.floor(v * K)) % 2 == 0) k *= 0.97;
        if (a > 1.78) c = rgb(150, 162, 184);
        if (v > top - 0.08) c = rgb(170, 180, 200);
        if (a < 0.6 && v > 1.12) k *= 0.9; // the hood's inside
        return mul(c, k * lit(u, v, 2));
    }

    /**
     * Capture Pennant: the round glyph disc on its silver-white ribbon, the ribbon hung over the bar of the gold head,
     * the diagonal of the open triangle behind it running back down to the plain gold shaft at the left.
     */
    private static int pennant(double u, double v) {
        double d = Math.hypot(u, v);
        if (d <= 1.04) return mul(rgb(214, 224, 246), lit(u, v, 1.5));
        if (d <= 1.15) return mul(rgb(150, 160, 182), 0.95 + 0.1 * Math.sin(Math.atan2(v, u) * 3));
        if (u >= -2.1 && u <= -1.94) return mul(rgb(224, 176, 64), 0.8 + 0.3 * Math.cos((u + 2.02) / 0.08 * Math.PI / 2));
        if (v >= 1.3 && v <= 1.44 && u > -1.94 && u <= 0.75) return v > 1.38 ? rgb(240, 204, 110) : rgb(190, 138, 42);
        if (Math.abs(u) <= 0.5 && v < 1.3 && v > -1.5) {
            int c = Math.abs(u) > 0.42 ? rgb(200, 206, 218) : rgb(232, 234, 242);
            return mul(c, 1 + 0.05 * Math.sin(v * 3.1));
        }
        double t = (u - 0.75) / (-1.94 - 0.75);
        if (t >= 0 && t <= 1 && Math.abs(v - (1.37 - 1.97 * t)) < 0.08) return rgb(190, 138, 42);
        return 0;
    }

    /**
     * Light Tracer Bangle: the crystal band seen from the side and a little from above, so the top of the hoop shows as an
     * oval with the inside of the far side within it; the glyph goes on the band's outer face.
     */
    private static int bangle(double u, double v) {
        double W = 2.0, hb = 0.98;
        if (Math.abs(u) > W) return 0;
        double c0 = 0.46 * Math.sqrt(Math.max(0, 1 - (u / W) * (u / W)));
        double th = Math.asin(u / W);
        if (v >= -hb - c0 && v <= hb - c0) {
            double k = 0.7 + 0.3 * Math.cos(th) - 0.12 * Math.sin(th);
            int c = mix(rgb(222, 206, 250), rgb(176, 148, 226), (hb - c0 - v) / (2 * hb));
            if (v > hb - c0 - 0.08) c = rgb(246, 240, 255);
            else if (v < -hb - c0 + 0.06) c = rgb(150, 120, 200);
            return mul(c, k);
        }
        if (v > hb - c0 && v <= hb + c0) {
            if (v > hb + c0 - 0.07) return rgb(236, 226, 255);
            return mul(mix(rgb(120, 92, 170), rgb(160, 130, 210), (v - (hb - c0)) / Math.max(0.01, 2 * c0)), 0.85 + 0.15 * Math.cos(th));
        }
        return 0;
    }

    /** Vapor Bubble: one saucer seen from above, its hollow inside where the glyph goes, the rim round it. */
    private static int saucer(double u, double v) {
        double d = Math.hypot(u, v), Ri = 1.12, Ro = 1.3;
        int h = hash(u, v);
        if (d <= Ri) {
            // the far inside wall darker, the hollow lit from the upper left
            double k = 0.92 - 0.18 * Math.max(0, v / Ri) * (d / Ri) + 0.05 * (-u / Ri);
            int c = h % 7 == 0 ? rgb(176, 132, 72) : rgb(194, 150, 84);
            return mul(c, k);
        }
        if (d <= Ro) {
            double a = Math.atan2(v, u);
            return mul(rgb(220, 176, 94), 0.95 + 0.2 * Math.sin(a + Math.PI / 4));
        }
        if (v < 0 && Math.hypot(u, v + 0.14) <= Ro) return rgb(118, 80, 42);
        return 0;
    }

    /** Guidance Orb: the glass orb face on, in its brass cup. */
    private static int orb(double u, double v) {
        double R = 1.12, d = Math.hypot(u, v);
        if (d <= R) {
            double nz = Math.sqrt(Math.max(0, 1 - d * d / (R * R)));
            double nx = u / R, ny = v / R;
            double lam = Math.max(0, -0.45 * nx + 0.5 * ny + 0.74 * nz);
            int c = mix(rgb(70, 100, 172), rgb(228, 238, 255), lam);
            if (Math.hypot(u + 0.45, v - 0.5) < 0.14) c = rgb(255, 255, 255);
            if (d > R * 0.96) c = rgb(52, 72, 140);
            return c;
        }
        if (v < -0.9 && v > -1.36 && Math.abs(u) < 0.62 + (v + 0.9) * 0.4) return mul(rgb(214, 164, 64), 0.95 - 0.2 * Math.abs(u));
        if (v <= -1.36 && v > -1.5 && Math.abs(u) < 0.85) return rgb(150, 104, 40);
        return 0;
    }

    /** Anything else: a plain wooden roundel. */
    private static int plain(double u, double v) {
        double d = Math.hypot(u, v);
        if (d > 1.1) return 0;
        return mul(rgb(170, 128, 82), lit(u, v, 1.1));
    }
}
