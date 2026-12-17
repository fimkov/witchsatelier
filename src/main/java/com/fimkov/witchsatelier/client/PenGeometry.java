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
    public static final float THIN = 0.3f, FULL = 1.0f;

    static ResourceLocation mc(String path) {
        return ResourceLocation.withDefaultNamespace(path);
    }

    static TextureAtlasSprite sprite(ResourceLocation id) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(id);
    }

    /** Whittled wood shows its pale heart: the stripped log of its kind. */
    public static ResourceLocation woodTexture(String wood) {
        if (wood.equals("silverwood")) return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "block/silverwood_log");
        return mc("block/stripped_" + wood + "_log");
    }

    static ResourceLocation metalTexture(String metal) {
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
        TextureAtlasSprite metal = sprite(metalTexture(look.nib()));
        // a dip pen's nib: flat, a little wider than it is thick, its point dark with ink
        box(ps, vc, metal, 8 - 0.55f, -0.9f, 8 - 0.18f, 8 + 0.55f, BODY_FROM + 0.2f, 8 + 0.18f, 0xFFFFFFFF, light, overlay);
        box(ps, vc, metal, 8 - 0.3f, -1.3f, 8 - 0.12f, 8 + 0.3f, -0.9f, 8 + 0.12f, 0xFFFFFFFF, light, overlay);
        TextureAtlasSprite ink = sprite(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "item/ink_tint"));
        box(ps, vc, ink, 8 - 0.4f, -1.35f, 8 - 0.22f, 8 + 0.4f, 0.4f, 8 + 0.22f, nibInk, light, overlay);
        if (!look.band().equals("none")) {
            float w = Math.max(halfWidth(look, 0), halfWidth(look, 0.08f)) + 0.12f;
            TextureAtlasSprite band = sprite(metalTexture(look.band()));
            box(ps, vc, band, 8 - w, BODY_FROM - 0.2f, 8 - w, 8 + w, BODY_FROM + 1.1f, 8 + w, 0xFFFFFFFF, light, overlay);
            box(ps, vc, band, 8 - w + 0.06f, BODY_FROM + 1.5f, 8 - w + 0.06f, 8 + w - 0.06f, BODY_FROM + 1.8f, 8 + w - 0.06f, 0xFFFFFFFF, light, overlay);
        }
        end(look, ps, vc, light, overlay);
    }

    /** The body alone: the bare blank in a vise, or a pen's. */
    public static void body(PenLook look, PoseStack ps, VertexConsumer vc, int light, int overlay, boolean pen) {
        TextureAtlasSprite wood = sprite(woodTexture(look.wood()));
        int steps = 24;
        float len = BODY_TO - BODY_FROM;
        for (int i = 0; i < steps; i++) {
            float t0 = i / (float) steps, t1 = (i + 1) / (float) steps;
            float w = halfWidth(look, (t0 + t1) / 2);
            // the grain runs along the body: each piece takes its own strip of the log's side
            float v0 = (i * 16f / steps) % 16, v1 = v0 + 16f / steps;
            boxUv(ps, vc, wood, 8 - w, BODY_FROM + len * t0, 8 - w, 8 + w, BODY_FROM + len * t1, 8 + w,
                    6, v0, 6 + Math.max(1f, w * 2), v1, 0xFFFFFFFF, light, overlay);
        }
    }

    private static void end(PenLook look, PoseStack ps, VertexConsumer vc, int light, int overlay) {
        float top = halfWidth(look, 1);
        switch (look.end()) {
            case "feather" -> {
                TextureAtlasSprite f = sprite(mc("item/feather"));
                ps.pushPose();
                ps.translate(8 / 16f, 0, 8 / 16f);
                ps.mulPose(Axis.YP.rotationDegrees(22.5f));
                ps.translate(-8 / 16f, 0, -8 / 16f);
                // the feather's picture runs corner to corner: set on its point it stands along the pen
                diamond(ps, vc, f, 8, BODY_TO + 2.6f, 3.9f, 0xFFFFFFFF, light, overlay);
                ps.popPose();
            }
            case "tassel" -> {
                TextureAtlasSprite gold = sprite(mc("block/gold_block")), cord = sprite(mc("block/red_wool"));
                float b = Math.max(0.5f, top * 0.9f);
                box(ps, vc, gold, 8 - b, BODY_TO, 8 - b, 8 + b, BODY_TO + 1.2f, 8 + b, 0xFFFFFFFF, light, overlay);
                box(ps, vc, gold, 8 - 0.2f, BODY_TO + 1.2f, 8 - 0.2f, 8 + 0.2f, BODY_TO + 1.7f, 8 + 0.2f, 0xFFFFFFFF, light, overlay);
                // the cord loops over the knob and its tassel hangs down the side of the pen, as on Coco's first wand
                box(ps, vc, cord, 8 + b, BODY_TO - 1.2f, 8 - 0.12f, 8 + b + 0.25f, BODY_TO + 1.0f, 8 + 0.12f, 0xFFFFFFFF, light, overlay);
                box(ps, vc, cord, 8 + b - 0.1f, BODY_TO - 3.2f, 8 - 0.35f, 8 + b + 0.5f, BODY_TO - 1.2f, 8 + 0.35f, 0xFFFFFFFF, light, overlay);
                box(ps, vc, gold, 8 + b - 0.12f, BODY_TO - 1.4f, 8 - 0.38f, 8 + b + 0.52f, BODY_TO - 1.1f, 8 + 0.38f, 0xFFFFFFFF, light, overlay);
            }
            case "gem" -> {
                TextureAtlasSprite gem = sprite(mc("block/amethyst_block")), gold = sprite(mc("block/gold_block"));
                box(ps, vc, gold, 8 - top, BODY_TO, 8 - top, 8 + top, BODY_TO + 0.4f, 8 + top, 0xFFFFFFFF, light, overlay);
                ps.pushPose();
                ps.translate(8 / 16f, 0, 8 / 16f);
                ps.mulPose(Axis.YP.rotationDegrees(45));
                ps.translate(-8 / 16f, 0, -8 / 16f);
                box(ps, vc, gem, 8 - 0.55f, BODY_TO + 0.4f, 8 - 0.55f, 8 + 0.55f, BODY_TO + 1.6f, 8 + 0.55f, 0xFFFFFFFF, light, overlay);
                box(ps, vc, gem, 8 - 0.3f, BODY_TO + 1.6f, 8 - 0.3f, 8 + 0.3f, BODY_TO + 2.3f, 8 + 0.3f, 0xFFFFFFFF, light, overlay);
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
