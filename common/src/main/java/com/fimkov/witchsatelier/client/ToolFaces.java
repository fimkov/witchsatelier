package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.Tiers;

import java.util.HashMap;
import java.util.Map;

/**
 * A pickaxe or shovel as the drawing screen shows it, its head large and flat towards the eye where the page's ring
 * lies: the cheek of the pick head, broad where the haft goes in and running out to its two points; or the shovel's
 * blade with its socket. The haft runs down below. Painted once a kind of head and metal, texel by texel in Minecraft
 * sized pixels, as {@link ArtifactFaces} paints the artifacts. Page units: u to the right, v up, the ring of radius 1
 * round the middle.
 */
final class ToolFaces {
    private ToolFaces() {}

    static final int K = ArtifactFaces.K;
    static final float HALF_W = ArtifactFaces.HALF_W, HALF_H = ArtifactFaces.HALF_H;

    /** A metal: its light, middle and dark shades. */
    private record Metal(int light, int mid, int dark) {}

    private static final Map<String, ArtifactFaces.Face> FACES = new HashMap<>();

    private static Metal metalOf(ItemStack stack) {
        Tier t = stack.getItem() instanceof TieredItem ti ? ti.getTier() : Tiers.IRON;
        if (t == Tiers.WOOD) return new Metal(0xFFB8945A, 0xFF8B6A3A, 0xFF5A4022);
        if (t == Tiers.STONE) return new Metal(0xFFA8A8A8, 0xFF7C7C7C, 0xFF4E4E4E);
        if (t == Tiers.GOLD) return new Metal(0xFFFFF2A0, 0xFFE8C040, 0xFF9C7418);
        if (t == Tiers.DIAMOND) return new Metal(0xFFB8FFF2, 0xFF4CD8C8, 0xFF1C8C86);
        if (t == Tiers.NETHERITE) return new Metal(0xFF847A7E, 0xFF4E4448, 0xFF2A2326);
        return new Metal(0xFFEDEDED, 0xFFBDBDBD, 0xFF7A7A7A);
    }

    static ArtifactFaces.Face render(GuiGraphics g, ItemStack stack, float cx, float cy, float r) {
        boolean shovel = stack.is(ItemTags.SHOVELS);
        Metal metal = metalOf(stack);
        String key = (shovel ? "shovel_" : "pick_") + Integer.toHexString(metal.mid());
        ArtifactFaces.Face f = FACES.get(key);
        if (f == null) {
            ResourceLocation loc = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "dynamic/tool_face_" + key);
            Minecraft.getInstance().getTextureManager().register(loc, new DynamicTexture(paint(shovel, metal)));
            f = new ArtifactFaces.Face(loc, -0.25f, -1.35f);
            FACES.put(key, f);
        }
        int w = Math.round(2 * HALF_W * K), h = Math.round(2 * HALF_H * K);
        RenderSystem.enableBlend();
        int x0 = Math.round(cx - HALF_W * r), y0 = Math.round(cy - HALF_H * r);
        g.blit(f.tex(), x0, y0, Math.round(cx + HALF_W * r) - x0, Math.round(cy + HALF_H * r) - y0, 0, 0, w, h, w, h);
        return f;
    }

    private static NativeImage paint(boolean shovel, Metal metal) {
        int w = Math.round(2 * HALF_W * K), h = Math.round(2 * HALF_H * K);
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            double u = (x + 0.5) / K - HALF_W, v = HALF_H - (y + 0.5) / K;
            px[y * w + x] = shovel ? shovel(u, v, metal) : pick(u, v, metal);
        }
        NativeImage img = new NativeImage(w, h, true);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = px[y * w + x];
            // a dark outline where the tool meets the air, as item pixels have
            if ((c >>> 24) != 0 && x > 0 && y > 0 && x < w - 1 && y < h - 1) {
                boolean rim = (px[y * w + x - 1] >>> 24) == 0 || (px[y * w + x + 1] >>> 24) == 0
                        || (px[(y - 1) * w + x] >>> 24) == 0 || (px[(y + 1) * w + x] >>> 24) == 0;
                if (rim) c = ArtifactFaces.mul(c, 0.45);
            }
            img.setPixelRGBA(x, y, c & 0xFF00FF00 | (c >> 16 & 255) | (c & 255) << 16);
        }
        return img;
    }

    /** Pixel steps of the picture: two texels each, so it reads as Minecraft pixels. */
    private static double snap(double a) {
        return Math.floor(a * K / 2) * 2 / K + 1.0 / K;
    }

    private static int speckle(double u, double v) {
        int x = (int) Math.floor(u * K / 2), y = (int) Math.floor(v * K / 2);
        int hsh = x * 73856093 ^ y * 19349663;
        hsh ^= hsh >>> 13;
        hsh *= 0x5bd1e995;
        return (hsh ^ hsh >>> 15) & 0x7FFFFFFF;
    }

    /** The haft below the head: dark wood with a grain, in pixel steps. */
    private static int haft(double u, double v, double halfWidth) {
        if (Math.abs(u) > halfWidth) return 0;
        int base = 0xFF6B4A2B;
        double k = 1 + 0.12 * (-u / halfWidth) - (speckle(u, v * 0.25) % 5 == 0 ? 0.1 : 0);
        return ArtifactFaces.mul(base, k);
    }

    /** Shading of a metal face: light from the upper left, a bright edge band along the top, a darker band below. */
    private static int steel(Metal m, double u, double v, double edge, double toward) {
        int c = edge < 0.09 ? (toward > 0 ? m.light() : m.dark()) : m.mid();
        double k = 1 + 0.06 * (-u + v) / 2;
        if (speckle(u, v) % 11 == 0) k *= 0.94;
        return ArtifactFaces.mul(c, k);
    }

    /**
     * The pick head: a broad cheek round the ring where the haft goes in, and the head running out from it as a curved
     * bar to a point either side, a little down at the tips.
     */
    private static int pick(double u, double v, Metal m) {
        u = snap(u);
        v = snap(v);
        double boss = 1.1;
        double d = Math.hypot(u, v);
        // the bar: between two arcs round a point far below, thinning to the points
        double ar = Math.hypot(u, v + 4.2);
        double reach = 2.3, t = Math.min(1, Math.abs(u) / reach);
        double thick = 0.42 * (1 - t * t) + 0.04;
        boolean bar = Math.abs(u) <= reach && Math.abs(ar - 4.55) <= thick;
        if (d <= boss) return steel(m, u, v, boss - d, v);
        if (bar) return steel(m, u, v, thick - Math.abs(ar - 4.55), ar - 4.55);
        if (v < 0 && v > -HALF_H) return haft(u, v, 0.24);
        return 0;
    }

    /** The shovel blade: broad and rounded at the top to a soft point, its socket below, the haft under it. */
    private static int shovel(double u, double v, Metal m) {
        u = snap(u);
        v = snap(v);
        double w = 1.2;
        double top = 1.32 - 0.25 * (u * u) / (w * w);
        if (Math.abs(u) <= w && v <= top && v >= -1.05) {
            double sides = w - Math.abs(u), up = top - v;
            double edge = Math.min(sides, up);
            return steel(m, u, v, edge, up < sides ? 1 : -u);
        }
        // the socket: a short band of the metal round the haft
        if (Math.abs(u) <= 0.34 && v < -1.05 && v >= -1.3) return ArtifactFaces.mul(m.dark(), 1 + 0.15 * (-u));
        if (v < -1.3) return haft(u, v, 0.22);
        return 0;
    }
}
