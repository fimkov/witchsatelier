package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.item.PenLook;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * A made pen drawn from its {@link PenLook}, in the units and place of the ink pen's own model (pixels, the pen standing
 * along y round x = z = 8, its nib at the bottom), so every pose that holds an ink pen holds a made one the same way:
 * the nib and its ink, the whittled body, the band and the end. Also the bare blank in a pen-maker's vise.
 */
public final class PenGeometry {
    private PenGeometry() {}

    /** Where the body runs along the pen. */
    public static final float BODY_FROM = 2.6f, BODY_TO = 14.6f;
    /** The half widths of the thinnest and the fullest body, in pixels. */
    public static final float THIN = 0.22f, FULL = 0.62f;

    static ResourceLocation mc(String path) {
        return ResourceLocation.withDefaultNamespace(path);
    }

    public static TextureAtlasSprite sprite(ResourceLocation id) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(id);
    }

    /** Whittled wood shows its pale heart: the stripped log of its kind. */
    public static ResourceLocation woodTexture(String wood) {
        if (wood.equals("silverwood")) return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "block/silverwood_log");
        return mc("block/stripped_" + wood + "_log");
    }

    public static ResourceLocation metalTexture(String metal) {
        return switch (metal) {
            case "gold" -> mc("block/gold_block");
            case "copper" -> mc("block/copper_block");
            case "leather" -> mc("block/brown_wool");
            // iron as worked metal, not the polished block
            default -> mc("block/anvil");
        };
    }

    /** Half the body's width at a point along it, {@code t} 0 at the nib end to 1 at the top, smoothly between the samples. */
    public static float halfWidth(PenLook look, float t) {
        float f = Math.clamp(t, 0, 1) * (PenLook.SAMPLES - 1);
        int i = (int) Math.floor(f);
        float a = look.radius(i), b = look.radius(i + 1), k = f - i;
        k = k * k * (3 - 2 * k);
        return THIN + (FULL - THIN) * (a + (b - a) * k);
    }

    public static VertexConsumer buffer(MultiBufferSource buffers) {
        return buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
    }

    /** The whole pen. {@code nibInk} tints the ink on the nib (ARGB). */
    public static void pen(PenLook look, PoseStack ps, MultiBufferSource buffers, int light, int overlay, int nibInk) {
        VertexConsumer vc = buffer(buffers);
        body(look, ps, vc, light, overlay, true);
        nib(look.nib(), ps, vc, light, overlay, nibInk);
        band(look, look.band(), ps, vc, light, overlay);
        end(look, look.end(), ps, vc, light, overlay);
    }

    /** A dip pen's nib on the point of the body: flat, a little wider than thick, its tip dark with ink. */
    public static void nib(String metal, PoseStack ps, VertexConsumer vc, int light, int overlay, int nibInk) {
        if (metal == null || metal.isEmpty()) return;
        TextureAtlasSprite m = sprite(metalTexture(metal));
        box(ps, vc, m, 8 - 0.36f, -0.6f, 8 - 0.12f, 8 + 0.36f, BODY_FROM + 0.15f, 8 + 0.12f, 0xFFFFFFFF, light, overlay);
        box(ps, vc, m, 8 - 0.2f, -1.1f, 8 - 0.08f, 8 + 0.2f, -0.6f, 8 + 0.08f, 0xFFFFFFFF, light, overlay);
        if (nibInk != 0) {
            TextureAtlasSprite ink = sprite(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "item/ink_tint"));
            box(ps, vc, ink, 8 - 0.26f, -1.15f, 8 - 0.15f, 8 + 0.26f, 0.2f, 8 + 0.15f, nibInk, light, overlay);
        }
    }

    /** The band round the grip, just above the nib: a ferrule and a thin ring above it. */
    public static void band(PenLook look, String band, PoseStack ps, VertexConsumer vc, int light, int overlay) {
        if (band == null || band.isEmpty() || band.equals("none")) return;
        band(look, band, look.bandAt(), ps, vc, light, overlay);
    }

    /** Where a band at {@code at} (0 the nib end to 1 the top) starts along the pen, in pixels. */
    public static float bandY(float at) {
        return BODY_FROM - 0.15f + (BODY_TO - BODY_FROM) * at;
    }

    /** A band at {@code at} along the body: a ferrule hugging the body there and a thin ring above it. */
    public static void band(PenLook look, String band, float at, PoseStack ps, VertexConsumer vc, int light, int overlay) {
        if (band == null || band.isEmpty() || band.equals("none")) return;
        float y = bandY(at), len = BODY_TO - BODY_FROM;
        float t0 = Math.max(0, (y - BODY_FROM) / len), t1 = Math.min(1, (y + 1.6f - BODY_FROM) / len);
        float w = Math.max(halfWidth(look, t0), Math.max(halfWidth(look, (t0 + t1) / 2), halfWidth(look, t1))) + 0.08f;
        TextureAtlasSprite b = sprite(metalTexture(band));
        collar(ps, vc, b, y, y + 1.05f, w, light, overlay);
        collar(ps, vc, b, y + 1.4f, y + 1.65f, w - 0.02f, light, overlay);
    }

    /** How many pieces the body is drawn in, along its length. */
    public static final int SEGMENTS = PenLook.SAMPLES * 2;

    /** Half the body's width on one face at a point along it, {@code t} 0 at the nib end to 1 at the top. */
    public static float halfSide(PenLook look, int side, float t) {
        float f = Math.clamp(t, 0, 1) * (PenLook.SAMPLES - 1);
        int i = (int) Math.floor(f);
        float a = look.radius(side, i), b = look.radius(side, i + 1), k = f - i;
        k = k * k * (3 - 2 * k);
        return THIN + (FULL - THIN) * (a + (b - a) * k);
    }

    /** Where piece {@code seg} of the body starts and ends along the pen, in pixels. */
    public static float segFrom(int seg) {
        return BODY_FROM + (BODY_TO - BODY_FROM) * seg / SEGMENTS;
    }

    /** The body alone: the bare blank in a vise, or a pen's. */
    public static void body(PenLook look, PoseStack ps, VertexConsumer vc, int light, int overlay, boolean pen) {
        body(look, ps, vc, light, overlay, -1, -1, 0);
    }

    /**
     * The body piece by piece, each face at its own width, the wood's grain running along it. Piece {@code hiSeg}
     * (with its face {@code hiSide}, or every face for -1) is drawn in {@code hiColour}, as the piece under a tool.
     */
    public static void body(PenLook look, PoseStack ps, VertexConsumer vc, int light, int overlay, int hiSeg, int hiSide, int hiColour) {
        TextureAtlasSprite wood = sprite(woodTexture(look.wood()));
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        // turned as on a lathe: each ring round the body follows the four faces' widths, an ellipse's quarter between two
        float[][] ring = new float[SEGMENTS + 1][];
        for (int j = 0; j <= SEGMENTS; j++) {
            float t = j / (float) SEGMENTS;
            ring[j] = new float[]{halfSide(look, 0, t), halfSide(look, 1, t), halfSide(look, 2, t), halfSide(look, 3, t)};
        }
        float du = 16f / FACETS;
        for (int i = 0; i < SEGMENTS; i++) {
            float y0 = segFrom(i) / 16, y1 = segFrom(i + 1) / 16;
            float v0 = (i * 32f / SEGMENTS) % 16, v1 = Math.min(16, v0 + 32f / SEGMENTS);
            float sv0 = wood.getV(v0 / 16), sv1 = wood.getV(v1 / 16);
            for (int f = 0; f < FACETS; f++) {
                double a0 = f * 2 * Math.PI / FACETS, a1 = (f + 1) * 2 * Math.PI / FACETS, am = (a0 + a1) / 2;
                int side = Math.abs(Math.cos(am)) > Math.abs(Math.sin(am)) ? (Math.cos(am) > 0 ? 0 : 1) : (Math.sin(am) > 0 ? 2 : 3);
                int c = i == hiSeg && (hiSide < 0 || hiSide == side) ? hiColour : 0xFFFFFFFF;
                float[] p00 = lathe(ring[i], a0), p01 = lathe(ring[i], a1), p10 = lathe(ring[i + 1], a0), p11 = lathe(ring[i + 1], a1);
                float rx = Math.cos(am) > 0 ? ring[i][0] : ring[i][1], rz = Math.sin(am) > 0 ? ring[i][2] : ring[i][3];
                float nx = (float) Math.cos(am) / rx, nz = (float) Math.sin(am) / rz, nl = (float) Math.sqrt(nx * nx + nz * nz);
                float su0 = wood.getU(f * du / 16), su1 = wood.getU((f + 1) * du / 16);
                vertex(vc, m, n, p11[0], y1, p11[1], su1, sv0, nx / nl, 0, nz / nl, c, light, overlay);
                vertex(vc, m, n, p01[0], y0, p01[1], su1, sv1, nx / nl, 0, nz / nl, c, light, overlay);
                vertex(vc, m, n, p00[0], y0, p00[1], su0, sv1, nx / nl, 0, nz / nl, c, light, overlay);
                vertex(vc, m, n, p10[0], y1, p10[1], su0, sv0, nx / nl, 0, nz / nl, c, light, overlay);
            }
        }
        // the end grain at both ends
        cap(vc, m, n, wood, ring[0], BODY_FROM / 16, -1, light, overlay);
        cap(vc, m, n, wood, ring[SEGMENTS], BODY_TO / 16, 1, light, overlay);
    }

    /** How many faces the turned body has round it. */
    static final int FACETS = 12;

    /** A point on a ring of the body at angle {@code a} (0 toward +x, then toward +z), in block units. */
    private static float[] lathe(float[] r, double a) {
        double c = Math.cos(a), s = Math.sin(a);
        return new float[]{(float) (8 + c * (c > 0 ? r[0] : r[1])) / 16, (float) (8 + s * (s > 0 ? r[2] : r[3])) / 16};
    }

    private static void cap(VertexConsumer vc, Matrix4f m, Matrix3f n, TextureAtlasSprite s, float[] r, float y, int up, int light, int overlay) {
        float cu = s.getU(8 / 16f), cv = s.getV(8 / 16f);
        for (int f = 0; f < FACETS; f++) {
            double a0 = f * 2 * Math.PI / FACETS, a1 = (f + 1) * 2 * Math.PI / FACETS;
            float[] p0 = lathe(r, a0), p1 = lathe(r, a1);
            float u0 = s.getU((8 + 2 * (float) Math.cos(a0)) / 16), v0 = s.getV((8 + 2 * (float) Math.sin(a0)) / 16);
            float u1 = s.getU((8 + 2 * (float) Math.cos(a1)) / 16), v1 = s.getV((8 + 2 * (float) Math.sin(a1)) / 16);
            if (up > 0) {
                vertex(vc, m, n, 0.5f, y, 0.5f, cu, cv, 0, 1, 0, 0xFFFFFFFF, light, overlay);
                vertex(vc, m, n, p1[0], y, p1[1], u1, v1, 0, 1, 0, 0xFFFFFFFF, light, overlay);
                vertex(vc, m, n, p0[0], y, p0[1], u0, v0, 0, 1, 0, 0xFFFFFFFF, light, overlay);
                vertex(vc, m, n, p0[0], y, p0[1], u0, v0, 0, 1, 0, 0xFFFFFFFF, light, overlay);
            } else {
                vertex(vc, m, n, 0.5f, y, 0.5f, cu, cv, 0, -1, 0, 0xFFFFFFFF, light, overlay);
                vertex(vc, m, n, p0[0], y, p0[1], u0, v0, 0, -1, 0, 0xFFFFFFFF, light, overlay);
                vertex(vc, m, n, p1[0], y, p1[1], u1, v1, 0, -1, 0, 0xFFFFFFFF, light, overlay);
                vertex(vc, m, n, p1[0], y, p1[1], u1, v1, 0, -1, 0, 0xFFFFFFFF, light, overlay);
            }
        }
    }

    /** A round ring of metal or leather about the pen's axis, {@code r} pixels out, from {@code y0} to {@code y1}. */
    public static void collar(PoseStack ps, VertexConsumer vc, TextureAtlasSprite s, float y0, float y1, float r, int light, int overlay) {
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        float[] rr = {r, r, r, r};
        float sv0 = s.getV(4 / 16f), sv1 = s.getV(Math.min(16, 4 + (y1 - y0) * 2) / 16);
        for (int f = 0; f < FACETS; f++) {
            double a0 = f * 2 * Math.PI / FACETS, a1 = (f + 1) * 2 * Math.PI / FACETS, am = (a0 + a1) / 2;
            float[] p0 = lathe(rr, a0), p1 = lathe(rr, a1);
            float nx = (float) Math.cos(am), nz = (float) Math.sin(am);
            float su0 = s.getU(f * 16f / FACETS / 16), su1 = s.getU((f + 1) * 16f / FACETS / 16);
            vertex(vc, m, n, p1[0], y1 / 16, p1[1], su1, sv0, nx, 0, nz, 0xFFFFFFFF, light, overlay);
            vertex(vc, m, n, p1[0], y0 / 16, p1[1], su1, sv1, nx, 0, nz, 0xFFFFFFFF, light, overlay);
            vertex(vc, m, n, p0[0], y0 / 16, p0[1], su0, sv1, nx, 0, nz, 0xFFFFFFFF, light, overlay);
            vertex(vc, m, n, p0[0], y1 / 16, p0[1], su0, sv0, nx, 0, nz, 0xFFFFFFFF, light, overlay);
        }
        cap(vc, m, n, s, rr, y0 / 16, -1, light, overlay);
        cap(vc, m, n, s, rr, y1 / 16, 1, light, overlay);
    }

    /** What tops the pen. */
    public static void end(PenLook look, String endId, PoseStack ps, VertexConsumer vc, int light, int overlay) {
        float top = halfWidth(look, 1);
        switch (endId == null ? "plain" : endId) {
            case "feather" -> {
                TextureAtlasSprite f = sprite(mc("item/feather"));
                ps.pushPose();
                ps.translate(8 / 16f, 0, 8 / 16f);
                ps.mulPose(Axis.YP.rotationDegrees(22.5f));
                ps.translate(-8 / 16f, 0, -8 / 16f);
                // the feather's picture runs corner to corner: set on its point it stands along the pen
                diamond(ps, vc, f, 8, BODY_TO + 2.2f, 3.2f, 0xFFFFFFFF, light, overlay);
                ps.popPose();
            }
            case "tassel" -> {
                TextureAtlasSprite gold = sprite(mc("block/gold_block")), cord = sprite(mc("block/red_wool"));
                float b = Math.max(0.36f, top * 0.9f);
                box(ps, vc, gold, 8 - b, BODY_TO, 8 - b, 8 + b, BODY_TO + 1.2f, 8 + b, 0xFFFFFFFF, light, overlay);
                box(ps, vc, gold, 8 - 0.2f, BODY_TO + 1.2f, 8 - 0.2f, 8 + 0.2f, BODY_TO + 1.7f, 8 + 0.2f, 0xFFFFFFFF, light, overlay);
                // the cord loops over the knob and its tassel hangs down the side of the pen, as on Coco's first wand
                box(ps, vc, cord, 8 + b, BODY_TO - 1.2f, 8 - 0.12f, 8 + b + 0.25f, BODY_TO + 1.0f, 8 + 0.12f, 0xFFFFFFFF, light, overlay);
                box(ps, vc, cord, 8 + b - 0.05f, BODY_TO - 3.0f, 8 - 0.25f, 8 + b + 0.4f, BODY_TO - 1.2f, 8 + 0.25f, 0xFFFFFFFF, light, overlay);
                box(ps, vc, gold, 8 + b - 0.08f, BODY_TO - 1.4f, 8 - 0.28f, 8 + b + 0.44f, BODY_TO - 1.1f, 8 + 0.28f, 0xFFFFFFFF, light, overlay);
            }
            case "gem" -> {
                TextureAtlasSprite gem = sprite(mc("block/amethyst_block")), gold = sprite(mc("block/gold_block"));
                box(ps, vc, gold, 8 - top, BODY_TO, 8 - top, 8 + top, BODY_TO + 0.4f, 8 + top, 0xFFFFFFFF, light, overlay);
                ps.pushPose();
                ps.translate(8 / 16f, 0, 8 / 16f);
                ps.mulPose(Axis.YP.rotationDegrees(45));
                ps.translate(-8 / 16f, 0, -8 / 16f);
                box(ps, vc, gem, 8 - 0.4f, BODY_TO + 0.4f, 8 - 0.4f, 8 + 0.4f, BODY_TO + 1.4f, 8 + 0.4f, 0xFFFFFFFF, light, overlay);
                box(ps, vc, gem, 8 - 0.22f, BODY_TO + 1.4f, 8 - 0.22f, 8 + 0.22f, BODY_TO + 2.0f, 8 + 0.22f, 0xFFFFFFFF, light, overlay);
                ps.popPose();
            }
            default -> {
                // a rounded end, sanded down from the body
                TextureAtlasSprite wood = sprite(woodTexture(look.wood()));
                box(ps, vc, wood, 8 - top * 0.75f, BODY_TO, 8 - top * 0.75f, 8 + top * 0.75f, BODY_TO + 0.5f, 8 + top * 0.75f, 0xFFE8E0D8, light, overlay);
                box(ps, vc, wood, 8 - top * 0.4f, BODY_TO + 0.5f, 8 - top * 0.4f, 8 + top * 0.4f, BODY_TO + 0.8f, 8 + top * 0.4f, 0xFFD8D0C8, light, overlay);
            }
        }
    }

    /** A box in pixels, each face taking a small patch of the sprite. */
    public static void box(PoseStack ps, VertexConsumer vc, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1,
                           int argb, int light, int overlay) {
        boxUv(ps, vc, s, x0, y0, z0, x1, y1, z1, 6, 6, 6 + Math.max(1, x1 - x0), 6 + Math.max(1, y1 - y0), argb, light, overlay);
    }

    /** A box in pixels with the sprite's patch (u0, v0)-(u1, v1), in the sprite's 16ths, on each side face. */
    static void boxUv(PoseStack ps, VertexConsumer vc, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1,
                      float u0, float v0, float u1, float v1, int argb, int light, int overlay) {
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        float a = x0 / 16, b = y0 / 16, c = z0 / 16, d = x1 / 16, e = y1 / 16, f = z1 / 16;
        float su0 = s.getU(u0 / 16), su1 = s.getU(Math.min(16, u1) / 16), sv0 = s.getV(v0 / 16), sv1 = s.getV(Math.min(16, v1) / 16);
        float cu0 = s.getU(6 / 16f), cu1 = s.getU(8 / 16f), cv0 = s.getV(6 / 16f), cv1 = s.getV(8 / 16f);
        // sides: north, south, west, east (v runs down the face, along y)
        quad(vc, m, n, d, e, c, a, e, c, a, b, c, d, b, c, su0, sv0, su1, sv1, 0, 0, -1, argb, light, overlay);
        quad(vc, m, n, a, e, f, d, e, f, d, b, f, a, b, f, su0, sv0, su1, sv1, 0, 0, 1, argb, light, overlay);
        quad(vc, m, n, a, e, c, a, e, f, a, b, f, a, b, c, su0, sv0, su1, sv1, -1, 0, 0, argb, light, overlay);
        quad(vc, m, n, d, e, f, d, e, c, d, b, c, d, b, f, su0, sv0, su1, sv1, 1, 0, 0, argb, light, overlay);
        // the end faces: the wood's cut grain
        quad(vc, m, n, a, e, c, d, e, c, d, e, f, a, e, f, cu0, cv0, cu1, cv1, 0, 1, 0, argb, light, overlay);
        quad(vc, m, n, a, b, f, d, b, f, d, b, c, a, b, c, cu0, cv0, cu1, cv1, 0, -1, 0, argb, light, overlay);
    }

    /** A box like {@link #boxUv}, with face {@code hiSide} (0 +x, 1 -x, 2 +z, 3 -z; -1 none) in {@code hiColour}. */
    static void boxSides(PoseStack ps, VertexConsumer vc, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1,
                         float u0, float v0, float u1, float v1, int argb, int hiSide, int hiColour, int light, int overlay) {
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        float a = x0 / 16, b = y0 / 16, c = z0 / 16, d = x1 / 16, e = y1 / 16, f = z1 / 16;
        float su0 = s.getU(u0 / 16), su1 = s.getU(Math.min(16, u1) / 16), sv0 = s.getV(v0 / 16), sv1 = s.getV(Math.min(16, v1) / 16);
        float cu0 = s.getU(6 / 16f), cu1 = s.getU(8 / 16f), cv0 = s.getV(6 / 16f), cv1 = s.getV(8 / 16f);
        quad(vc, m, n, d, e, c, a, e, c, a, b, c, d, b, c, su0, sv0, su1, sv1, 0, 0, -1, hiSide == 3 ? hiColour : argb, light, overlay);
        quad(vc, m, n, a, e, f, d, e, f, d, b, f, a, b, f, su0, sv0, su1, sv1, 0, 0, 1, hiSide == 2 ? hiColour : argb, light, overlay);
        quad(vc, m, n, a, e, c, a, e, f, a, b, f, a, b, c, su0, sv0, su1, sv1, -1, 0, 0, hiSide == 1 ? hiColour : argb, light, overlay);
        quad(vc, m, n, d, e, f, d, e, c, d, b, c, d, b, f, su0, sv0, su1, sv1, 1, 0, 0, hiSide == 0 ? hiColour : argb, light, overlay);
        quad(vc, m, n, a, e, c, d, e, c, d, e, f, a, e, f, cu0, cv0, cu1, cv1, 0, 1, 0, argb, light, overlay);
        quad(vc, m, n, a, b, f, d, b, f, d, b, c, a, b, c, cu0, cv0, cu1, cv1, 0, -1, 0, argb, light, overlay);
    }

    /** The whole sprite set on its corner in the x-y plane round (cx, cy), {@code r} pixels from the middle to a corner. */
    static void diamond(PoseStack ps, VertexConsumer vc, TextureAtlasSprite s, float cx, float cy, float r, int argb, int light, int overlay) {
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        float z = 8 / 16f;
        float l = (cx - r) / 16, rt = (cx + r) / 16, bot = (cy - r) / 16, top = (cy + r) / 16, mx = cx / 16, my = cy / 16;
        // bottom point: the picture's lower left corner (the quill), top point: its upper right (the tip of the vane)
        vertex(vc, m, n, mx, bot, z, s.getU0(), s.getV1(), 0, 0, 1, argb, light, overlay);
        vertex(vc, m, n, rt, my, z, s.getU1(), s.getV1(), 0, 0, 1, argb, light, overlay);
        vertex(vc, m, n, mx, top, z, s.getU1(), s.getV0(), 0, 0, 1, argb, light, overlay);
        vertex(vc, m, n, l, my, z, s.getU0(), s.getV0(), 0, 0, 1, argb, light, overlay);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Matrix3f n, float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3, float u0, float v0, float u1, float v1,
                             float nx, float ny, float nz, int argb, int light, int overlay) {
        vertex(vc, m, n, x0, y0, z0, u0, v0, nx, ny, nz, argb, light, overlay);
        vertex(vc, m, n, x1, y1, z1, u1, v0, nx, ny, nz, argb, light, overlay);
        vertex(vc, m, n, x2, y2, z2, u1, v1, nx, ny, nz, argb, light, overlay);
        vertex(vc, m, n, x3, y3, z3, u0, v1, nx, ny, nz, argb, light, overlay);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float v,
                               float nx, float ny, float nz, int argb, int light, int overlay) {
        org.joml.Vector3f nn = n.transform(new org.joml.Vector3f(nx, ny, nz));
        vc.addVertex(m, x, y, z).setColor(argb).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(nn.x, nn.y, nn.z);
    }
}
