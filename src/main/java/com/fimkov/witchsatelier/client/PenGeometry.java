package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.item.PenLook;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
 * along y round x = z = 8, its nib at the bottom), so every pose that holds an ink pen holds a made one the same way.
 * <p>
 * It keeps the common ink pen's proportions and its clean look: a short dip-pen nib in a metal holder, a full grip body
 * stepping down at the band to a slim shaft, and the pen's own lavender plume along the top. Surfaces are smooth
 * turned rings with soft normals; colours come from a small palette laid over two quiet textures (a light wood grain
 * that runs along the pen, and a smooth one for metal and cord), so every part has the same texel feel.
 */
public final class PenGeometry {
    private PenGeometry() {}

    /** Where the body runs along the pen. */
    public static final float BODY_FROM = 2.5f, BODY_TO = 15.5f;
    /** The half widths of the thinnest and the fullest body, in pixels. */
    public static final float THIN = 0.2f, FULL = 0.8f;
    /** How many faces a turned surface has round it. */
    static final int FACETS = 16;
    /** How many pieces the body is drawn in, along its length. */
    public static final int SEGMENTS = PenLook.SAMPLES * 2;

    static final ResourceLocation GRAIN = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "item/pen/grain");
    static final ResourceLocation SMOOTH = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "item/pen/smooth");
    static final ResourceLocation PLUME = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "item/ink_pen_parts");
    static final ResourceLocation INK = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "item/ink_tint");

    public static TextureAtlasSprite sprite(ResourceLocation id) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(id);
    }

    /** Every wood shares one light grain, coloured by {@link #woodColour}. */
    public static ResourceLocation woodTexture(String wood) {
        return GRAIN;
    }

    /** The colour of a wood's turned surface, as ARGB. */
    public static int woodColour(String wood) {
        return 0xFF000000 | switch (wood == null ? "" : wood) {
            case "spruce" -> 0x94683F;
            case "birch" -> 0xE6D3A2;
            case "dark_oak" -> 0x5E3E25;
            case "cherry" -> 0xD9A196;
            case "mangrove" -> 0x9C4A3C;
            case "silverwood" -> 0xD7DBE4;
            default -> 0xC79C60;
        };
    }

    /** The light and dark of a metal (the ink pen's own pairs for iron and gold). */
    public static int metalColour(String metal) {
        return switch (metal == null ? "" : metal) {
            case "gold" -> 0xFFF0C45A;
            case "copper" -> 0xFFE39468;
            case "leather" -> 0xFF845233;
            default -> 0xFFD6DCE8;
        };
    }

    /** What a dye makes of a part's own colour: the dye's, a touch softened so it sits with the rest. */
    static int dyed(PenLook look, int own) {
        PenLook.Part d = look.dye().isEmpty() ? null : PenLook.find(PenLook.DYES, look.dye());
        if (d == null) return own;
        int c = d.colour();
        int r = (c >> 16 & 255) * 7 / 8 + 32, g = (c >> 8 & 255) * 7 / 8 + 32, b = (c & 255) * 7 / 8 + 32;
        return 0xFF000000 | Math.min(255, r) << 16 | Math.min(255, g) << 8 | Math.min(255, b);
    }

    /** Half the body's width at a point along it (its widest face), {@code t} 0 at the nib end to 1 at the top. */
    public static float halfWidth(PenLook look, float t) {
        return Math.max(Math.max(halfSide(look, 0, t), halfSide(look, 1, t)), Math.max(halfSide(look, 2, t), halfSide(look, 3, t)));
    }

    /** Half the body's width on one face at a point along it, smoothly between the samples. */
    public static float halfSide(PenLook look, int side, float t) {
        float f = Math.clamp(t, 0, 1) * (PenLook.SAMPLES - 1);
        int i = Math.min(PenLook.SAMPLES - 2, (int) Math.floor(f));
        float k = f - i;
        // a Catmull-Rom curve through the samples: a turned line, not a staircase
        float p0 = look.radius(side, i - 1), p1 = look.radius(side, i), p2 = look.radius(side, i + 1), p3 = look.radius(side, i + 2);
        float r = 0.5f * (2 * p1 + (-p0 + p2) * k + (2 * p0 - 5 * p1 + 4 * p2 - p3) * k * k + (-p0 + 3 * p1 - 3 * p2 + p3) * k * k * k);
        r = Math.clamp(r, Math.min(p1, p2) - 0.03f, Math.max(p1, p2) + 0.03f);
        return THIN + (FULL - THIN) * Math.clamp(r, 0, 1);
    }

    public static VertexConsumer buffer(MultiBufferSource buffers) {
        return buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
    }

    /** The whole pen. {@code nibInk} tints the ink on the nib (ARGB), 0 for a dry nib. */
    public static void pen(PenLook look, PoseStack ps, MultiBufferSource buffers, int light, int overlay, int nibInk) {
        VertexConsumer vc = buffer(buffers);
        body(look, ps, vc, light, overlay, true);
        nib(look.nib(), ps, vc, light, overlay, nibInk);
        band(look, look.band(), ps, vc, light, overlay);
        end(look, look.end(), ps, vc, light, overlay);
    }

    // ---- the nib

    /**
     * A dip pen's nib, as on the common ink pen: a short metal holder going into the body, then the nib itself, a
     * shallow curved blade tapering to its point, with a slit up the middle ending in a small round vent hole. The
     * lower half is dark with ink when the pen is loaded.
     */
    public static void nib(String metal, PoseStack ps, VertexConsumer vc, int light, int overlay, int nibInk) {
        if (metal == null || metal.isEmpty()) return;
        TextureAtlasSprite s = sprite(SMOOTH);
        int c = metalColour(metal);
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        // the holder: a short round collar the body closes over
        collar(ps, vc, s, 1.55f, BODY_FROM + 0.3f, 0.4f, 0.4f, c, light, overlay);
        // the blade, ring by ring from its shoulder to its point
        int rings = 10;
        float top = 1.6f, tip = -1.1f;
        float[][] ring = new float[rings + 1][];
        float[] ys = new float[rings + 1];
        for (int j = 0; j <= rings; j++) {
            float k = j / (float) rings; // 0 at the shoulder, 1 at the point
            ys[j] = top + (tip - top) * k;
            float w = 0.38f * (float) Math.pow(1 - k, 0.75) + 0.025f, d = 0.2f * (float) Math.pow(1 - k, 0.9) + 0.02f;
            ring[j] = new float[]{w, w, d, d};
        }
        for (int j = 0; j < rings; j++) shell(m, n, vc, s, ring[j], ring[j + 1], ys[j], ys[j + 1], c, light, overlay, 0, 8);
        cap(vc, m, n, s, ring[rings], tip / 16, -1, c, light, overlay);
        // the ink it was dipped in, a skin over the lower half
        if (nibInk != 0) {
            TextureAtlasSprite ink = sprite(INK);
            for (int j = rings / 2; j < rings; j++) {
                float[] a = grow(ring[j], 0.025f), b = grow(ring[j + 1], 0.025f);
                shell(m, n, vc, ink, a, b, ys[j], ys[j + 1], nibInk, light, overlay, 0, 8);
            }
        }
        // the slit, front and back, and the vent hole it runs up to
        int dark = 0xFF1E1A24;
        float vent = 0.75f;
        for (int face = -1; face <= 1; face += 2) {
            for (int j = 0; j < rings; j++) {
                if (ys[j + 1] > vent) continue;
                float ya = Math.min(ys[j], vent), yb = ys[j + 1];
                float za = 8 + face * (depthAt(ring, ys, ya) + 0.012f), zb = 8 + face * (depthAt(ring, ys, yb) + 0.012f);
                flat(m, n, vc, s, 8 - 0.035f, ya, za, 8 + 0.035f, yb, zb, face, dark, light, overlay);
            }
            float vz = 8 + face * (depthAt(ring, ys, vent) + 0.014f);
            disc(m, n, vc, s, 8, vent, vz, 0.085f, face, dark, light, overlay);
        }
    }

    private static float depthAt(float[][] ring, float[] ys, float y) {
        for (int j = 0; j + 1 < ys.length; j++) {
            if (y <= ys[j] && y >= ys[j + 1]) {
                float k = (ys[j] - y) / (ys[j] - ys[j + 1]);
                return ring[j][2] + (ring[j + 1][2] - ring[j][2]) * k;
            }
        }
        return ring[ring.length - 1][2];
    }

    private static float[] grow(float[] r, float by) {
        return new float[]{r[0] + by, r[1] + by, r[2] + by, r[3] + by};
    }

    // ---- the band

    /** Where a band at {@code at} (0 the nib end to 1 the top) starts along the pen, in pixels. */
    public static float bandY(float at) {
        return BODY_FROM - 0.15f + (BODY_TO - BODY_FROM) * at;
    }

    public static void band(PenLook look, String band, PoseStack ps, VertexConsumer vc, int light, int overlay) {
        if (band == null || band.isEmpty() || band.equals("none")) return;
        band(look, band, look.bandAt(), ps, vc, light, overlay);
    }

    /** A band at {@code at} along the body: a ferrule hugging the body there, a fine lip at each edge. */
    public static void band(PenLook look, String band, float at, PoseStack ps, VertexConsumer vc, int light, int overlay) {
        if (band == null || band.isEmpty() || band.equals("none")) return;
        float y = bandY(at), len = BODY_TO - BODY_FROM, h = 1.0f;
        float w = 0;
        for (int i = 0; i <= 4; i++) w = Math.max(w, halfWidth(look, Math.clamp((y + h * i / 4 - BODY_FROM) / len, 0, 1)));
        w += 0.07f;
        TextureAtlasSprite s = sprite(SMOOTH);
        int c = band.equals("leather") ? dyed(look, metalColour(band)) : metalColour(band);
        collar(ps, vc, s, y, y + h, w, w, c, light, overlay);
        if (!band.equals("leather")) {
            collar(ps, vc, s, y, y + 0.14f, w + 0.05f, w + 0.05f, c, light, overlay);
            collar(ps, vc, s, y + h - 0.14f, y + h, w + 0.05f, w + 0.05f, c, light, overlay);
        } else {
            // leather is wound: a fine stitch line round its middle
            collar(ps, vc, s, y + h / 2 - 0.05f, y + h / 2 + 0.05f, w + 0.02f, w + 0.02f, darker(c, 0.7f), light, overlay);
        }
    }

    // ---- the body

    /** Where piece {@code seg} of the body starts and ends along the pen, in pixels. */
    public static float segFrom(int seg) {
        return BODY_FROM + (BODY_TO - BODY_FROM) * seg / SEGMENTS;
    }

    /** The body alone: the blank in a vise, or a pen's. */
    public static void body(PenLook look, PoseStack ps, VertexConsumer vc, int light, int overlay, boolean pen) {
        body(look, ps, vc, light, overlay, -1, -1, 0);
    }

    /**
     * The body turned ring by ring, each ring following the four faces' widths (an ellipse's quarter between two), the
     * grain running along it. Piece {@code hiSeg} (on its face {@code hiSide}, or all round for -1) is lit in
     * {@code hiColour}, as the wood under a tool.
     */
    public static void body(PenLook look, PoseStack ps, VertexConsumer vc, int light, int overlay, int hiSeg, int hiSide, int hiColour) {
        TextureAtlasSprite wood = sprite(GRAIN);
        int c = woodColour(look.wood());
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        float[][] ring = new float[SEGMENTS + 1][];
        for (int j = 0; j <= SEGMENTS; j++) {
            float t = j / (float) SEGMENTS;
            ring[j] = new float[]{halfSide(look, 0, t), halfSide(look, 1, t), halfSide(look, 2, t), halfSide(look, 3, t)};
        }
        for (int i = 0; i < SEGMENTS; i++) {
            float y0 = segFrom(i), y1 = segFrom(i + 1);
            // the grain: one texel along per piece, the texture's height every sixteen pieces
            float v0 = i % 16, v1 = v0 + 1;
            int hi = i == hiSeg ? hiSide : -2;
            shellLit(m, n, vc, wood, ring[i], ring[i + 1], y0, y1, c, light, overlay, v0, v1, hi, hiColour);
        }
        int end = darker(c, 0.9f);
        cap(vc, m, n, wood, ring[0], BODY_FROM / 16, -1, end, light, overlay);
        cap(vc, m, n, wood, ring[SEGMENTS], BODY_TO / 16, 1, end, light, overlay);
    }

    // ---- the end

    /** What tops the pen. */
    public static void end(PenLook look, String endId, PoseStack ps, VertexConsumer vc, int light, int overlay) {
        float top = halfWidth(look, 1);
        TextureAtlasSprite s = sprite(SMOOTH);
        int gold = metalColour("gold");
        switch (endId == null ? "plain" : endId) {
            case "feather" -> {
                // the common ink pen's own plume, set along the top of the shaft at its slant
                knob(look, ps, vc, top, light, overlay);
                plume(ps, vc, BODY_TO - 5.8f, BODY_TO + 0.6f, dyed(look, 0xFFFFFFFF), light, overlay);
            }
            case "tassel" -> {
                // a ball end with a cord over it and a tassel hanging down the side, as on Coco's first wand
                float b = Math.max(0.34f, top + 0.06f);
                collar(ps, vc, s, BODY_TO, BODY_TO + 0.25f, b, b, gold, light, overlay);
                dome(ps, vc, s, BODY_TO + 0.25f, b * 0.95f, 0.75f, gold, light, overlay);
                int cord = dyed(look, 0xFFB23A3A);
                float x = b + 0.12f;
                ps.pushPose();
                ps.translate(x / 16, 0, 0);
                collar(ps, vc, s, BODY_TO - 1.6f, BODY_TO + 0.5f, 0.07f, 0.07f, cord, light, overlay);
                collar(ps, vc, s, BODY_TO - 1.9f, BODY_TO - 1.6f, 0.16f, 0.16f, gold, light, overlay);
                cone(ps, vc, s, BODY_TO - 3.4f, BODY_TO - 1.9f, 0.3f, 0.14f, cord, light, overlay);
                ps.popPose();
            }
            case "gem" -> {
                // an amethyst point in a gold setting
                float b = Math.max(0.3f, top + 0.04f);
                collar(ps, vc, s, BODY_TO, BODY_TO + 0.45f, b, b, gold, light, overlay);
                collar(ps, vc, s, BODY_TO + 0.35f, BODY_TO + 0.5f, b + 0.06f, b + 0.06f, gold, light, overlay);
                crystal(ps, vc, s, BODY_TO + 0.45f, 0.36f, 0.3f, 1.5f, 0xFFB48CEA, light, overlay);
            }
            default -> knob(look, ps, vc, top, light, overlay);
        }
    }

    /** A rounded knob of the body's own wood. */
    private static void knob(PenLook look, PoseStack ps, VertexConsumer vc, float top, int light, int overlay) {
        dome(ps, vc, sprite(GRAIN), BODY_TO, top, Math.max(0.35f, top * 0.9f), woodColour(look.wood()), light, overlay);
    }

    /** The plume from the ink pen's own picture, standing from {@code y0} to {@code y1} at its slant. */
    static void plume(PoseStack ps, VertexConsumer vc, float y0, float y1, int argb, int light, int overlay) {
        TextureAtlasSprite p = sprite(PLUME);
        ps.pushPose();
        ps.translate(0.5f, 0, 0.5f);
        ps.mulPose(com.mojang.math.Axis.YP.rotationDegrees(22.5f));
        ps.translate(-0.5f, 0, -0.5f);
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        float h = y1 - y0, x0 = 8 - h / 2, x1 = 8 + h / 2;
        float u0 = p.getU(6 / 16f), u1 = p.getU(1), v0 = p.getV(0), v1 = p.getV(1);
        // seen from either side, so lit as from above rather than by one face's normal
        vertex(vc, m, n, x0 / 16, y1 / 16, 0.5f, u0, v0, 0, 1, 0, argb, light, overlay);
        vertex(vc, m, n, x0 / 16, y0 / 16, 0.5f, u0, v1, 0, 1, 0, argb, light, overlay);
        vertex(vc, m, n, x1 / 16, y0 / 16, 0.5f, u1, v1, 0, 1, 0, argb, light, overlay);
        vertex(vc, m, n, x1 / 16, y1 / 16, 0.5f, u1, v0, 0, 1, 0, argb, light, overlay);
        ps.popPose();
    }

    // ---- turned surfaces

    /** A round ring about the pen's axis from {@code y0} to {@code y1}, {@code r0} out at the bottom and {@code r1} at the top. */
    public static void collar(PoseStack ps, VertexConsumer vc, TextureAtlasSprite s, float y0, float y1, float r0, float r1, int argb,
                              int light, int overlay) {
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        float[] a = {r0, r0, r0, r0}, b = {r1, r1, r1, r1};
        shell(m, n, vc, s, a, b, y0, y1, argb, light, overlay, 4, 4 + Math.min(12, (y1 - y0) * 3.5f));
        cap(vc, m, n, s, a, y0 / 16, -1, argb, light, overlay);
        cap(vc, m, n, s, b, y1 / 16, 1, argb, light, overlay);
    }

    /** A cone from {@code r0} at {@code y0} to {@code r1} at {@code y1}, closed at both ends. */
    static void cone(PoseStack ps, VertexConsumer vc, TextureAtlasSprite s, float y0, float y1, float r0, float r1, int argb, int light, int overlay) {
        collar(ps, vc, s, y0, y1, r0, r1, argb, light, overlay);
    }

    /** A dome on {@code y}, {@code r} wide at its foot and {@code h} high. */
    static void dome(PoseStack ps, VertexConsumer vc, TextureAtlasSprite s, float y, float r, float h, int argb, int light, int overlay) {
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        int steps = 5;
        for (int j = 0; j < steps; j++) {
            double a0 = j * Math.PI / 2 / steps, a1 = (j + 1) * Math.PI / 2 / steps;
            float ra = (float) Math.cos(a0) * r + 0.01f, rb = (float) Math.cos(a1) * r + 0.01f;
            float ya = y + (float) Math.sin(a0) * h, yb = y + (float) Math.sin(a1) * h;
            shell(m, n, vc, s, new float[]{ra, ra, ra, ra}, new float[]{rb, rb, rb, rb}, ya, yb, argb, light, overlay, 4 + j, 5 + j);
        }
    }

    /** A crystal point: a short cone down to a waist and a long one up to its tip, cut in six facets. */
    static void crystal(PoseStack ps, VertexConsumer vc, TextureAtlasSprite s, float y, float r, float below, float above, int argb, int light, int overlay) {
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        float waist = y + below;
        for (int f = 0; f < 6; f++) {
            double a0 = f * Math.PI / 3, a1 = (f + 1) * Math.PI / 3, am = (a0 + a1) / 2;
            float x0 = 8 + (float) Math.cos(a0) * r, z0 = 8 + (float) Math.sin(a0) * r, x1 = 8 + (float) Math.cos(a1) * r, z1 = 8 + (float) Math.sin(a1) * r;
            float nx = (float) Math.cos(am), nz = (float) Math.sin(am);
            int lit = f % 2 == 0 ? argb : darker(argb, 0.86f);
            float u0 = s.getU(0.3f), u1 = s.getU(0.7f), v0 = s.getV(0.3f), v1 = s.getV(0.7f);
            // up to the tip
            vertex(vc, m, n, 0.5f, (waist + above) / 16, 0.5f, u0, v0, nx * 0.8f, 0.6f, nz * 0.8f, lit, light, overlay);
            vertex(vc, m, n, 0.5f, (waist + above) / 16, 0.5f, u1, v0, nx * 0.8f, 0.6f, nz * 0.8f, lit, light, overlay);
            vertex(vc, m, n, x1 / 16, waist / 16, z1 / 16, u1, v1, nx * 0.8f, 0.6f, nz * 0.8f, lit, light, overlay);
            vertex(vc, m, n, x0 / 16, waist / 16, z0 / 16, u0, v1, nx * 0.8f, 0.6f, nz * 0.8f, lit, light, overlay);
            // down into the setting
            vertex(vc, m, n, x0 / 16, waist / 16, z0 / 16, u0, v0, nx * 0.8f, -0.6f, nz * 0.8f, lit, light, overlay);
            vertex(vc, m, n, x1 / 16, waist / 16, z1 / 16, u1, v0, nx * 0.8f, -0.6f, nz * 0.8f, lit, light, overlay);
            vertex(vc, m, n, 0.5f, y / 16, 0.5f, u1, v1, nx * 0.8f, -0.6f, nz * 0.8f, lit, light, overlay);
            vertex(vc, m, n, 0.5f, y / 16, 0.5f, u0, v1, nx * 0.8f, -0.6f, nz * 0.8f, lit, light, overlay);
        }
    }

    /** A point on a ring at angle {@code a} (0 toward +x, then toward +z), in block units. */
    private static float[] lathe(float[] r, double a) {
        double c = Math.cos(a), s = Math.sin(a);
        return new float[]{(float) (8 + c * (c > 0 ? r[0] : r[1])) / 16, (float) (8 + s * (s > 0 ? r[2] : r[3])) / 16};
    }

    /** The soft normal of a ring at angle {@code a}: the ellipse's, tilted by the slope between two rings. */
    private static float[] normal(float[] r, float[] other, float dy, double a) {
        double c = Math.cos(a), s = Math.sin(a);
        float rx = c > 0 ? r[0] : r[1], rz = s > 0 ? r[2] : r[3];
        float ox = c > 0 ? other[0] : other[1], oz = s > 0 ? other[2] : other[3];
        float nx = (float) c / Math.max(0.01f, rx), nz = (float) s / Math.max(0.01f, rz);
        float l = (float) Math.sqrt(nx * nx + nz * nz);
        nx /= l;
        nz /= l;
        // the slope: where the next ring is narrower the surface leans that way
        float dr = ((ox - rx) * (float) Math.abs(c) + (oz - rz) * (float) Math.abs(s));
        float ny = dy == 0 ? 0 : -dr / dy;
        float k = (float) Math.sqrt(1 + ny * ny);
        return new float[]{nx / k, ny / k, nz / k};
    }

    private static void shell(Matrix4f m, Matrix3f n, VertexConsumer vc, TextureAtlasSprite s, float[] a, float[] b, float y0, float y1,
                              int argb, int light, int overlay, float v0, float v1) {
        shellLit(m, n, vc, s, a, b, y0, y1, argb, light, overlay, v0, v1, -2, 0);
    }

    /**
     * One band of a turned surface between ring {@code a} at {@code y0} and ring {@code b} at {@code y1} (pixels),
     * the sprite's u running round it once. {@code hiSide} lights one face's quarter (0 +x, 1 -x, 2 +z, 3 -z), -1 all
     * round, -2 none.
     */
    private static void shellLit(Matrix4f m, Matrix3f n, VertexConsumer vc, TextureAtlasSprite s, float[] a, float[] b, float y0, float y1,
                                 int argb, int light, int overlay, float v0, float v1, int hiSide, int hiColour) {
        float sv0 = s.getV(Math.min(16, v1) / 16), sv1 = s.getV(Math.min(16, v0) / 16);
        float dy = y1 - y0;
        for (int f = 0; f < FACETS; f++) {
            double a0 = f * 2 * Math.PI / FACETS, a1 = (f + 1) * 2 * Math.PI / FACETS, am = (a0 + a1) / 2;
            int c = argb;
            if (hiSide != -2) {
                int side = Math.abs(Math.cos(am)) > Math.abs(Math.sin(am)) ? (Math.cos(am) > 0 ? 0 : 1) : (Math.sin(am) > 0 ? 2 : 3);
                if (hiSide == -1 || hiSide == side) c = mix(argb, hiColour);
            }
            float[] p00 = lathe(a, a0), p01 = lathe(a, a1), p10 = lathe(b, a0), p11 = lathe(b, a1);
            float[] n00 = normal(a, b, dy, a0), n01 = normal(a, b, dy, a1), n10 = normal(b, a, -dy, a0), n11 = normal(b, a, -dy, a1);
            float su0 = s.getU(f / (float) FACETS), su1 = s.getU((f + 1) / (float) FACETS);
            vertex(vc, m, n, p11[0], y1 / 16, p11[1], su1, sv0, n11[0], n11[1], n11[2], c, light, overlay);
            vertex(vc, m, n, p01[0], y0 / 16, p01[1], su1, sv1, n01[0], n01[1], n01[2], c, light, overlay);
            vertex(vc, m, n, p00[0], y0 / 16, p00[1], su0, sv1, n00[0], n00[1], n00[2], c, light, overlay);
            vertex(vc, m, n, p10[0], y1 / 16, p10[1], su0, sv0, n10[0], n10[1], n10[2], c, light, overlay);
        }
    }

    private static void cap(VertexConsumer vc, Matrix4f m, Matrix3f n, TextureAtlasSprite s, float[] r, float y, int up, int argb, int light, int overlay) {
        float cu = s.getU(0.5f), cv = s.getV(0.5f);
        for (int f = 0; f < FACETS; f++) {
            double a0 = f * 2 * Math.PI / FACETS, a1 = (f + 1) * 2 * Math.PI / FACETS;
            float[] p0 = lathe(r, a0), p1 = lathe(r, a1);
            float u0 = s.getU(0.5f + 0.12f * (float) Math.cos(a0)), v0 = s.getV(0.5f + 0.12f * (float) Math.sin(a0));
            float u1 = s.getU(0.5f + 0.12f * (float) Math.cos(a1)), v1 = s.getV(0.5f + 0.12f * (float) Math.sin(a1));
            float[] q0 = up > 0 ? p1 : p0, q1 = up > 0 ? p0 : p1;
            float qu0 = up > 0 ? u1 : u0, qv0 = up > 0 ? v1 : v0, qu1 = up > 0 ? u0 : u1, qv1 = up > 0 ? v0 : v1;
            vertex(vc, m, n, 0.5f, y, 0.5f, cu, cv, 0, up, 0, argb, light, overlay);
            vertex(vc, m, n, q0[0], y, q0[1], qu0, qv0, 0, up, 0, argb, light, overlay);
            vertex(vc, m, n, q1[0], y, q1[1], qu1, qv1, 0, up, 0, argb, light, overlay);
            vertex(vc, m, n, q1[0], y, q1[1], qu1, qv1, 0, up, 0, argb, light, overlay);
        }
    }

    /** A thin flat strip facing +z ({@code face} 1) or -z (-1), from (x0, y0, z0) to (x1, y1, z1) in pixels. */
    private static void flat(Matrix4f m, Matrix3f n, VertexConsumer vc, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1,
                             float z1, int face, int argb, int light, int overlay) {
        float u = s.getU(0.5f), v = s.getV(0.5f);
        vertex(vc, m, n, x0 / 16, y0 / 16, z0 / 16, u, v, 0, 0, face, argb, light, overlay);
        vertex(vc, m, n, x0 / 16, y1 / 16, z1 / 16, u, v, 0, 0, face, argb, light, overlay);
        vertex(vc, m, n, x1 / 16, y1 / 16, z1 / 16, u, v, 0, 0, face, argb, light, overlay);
        vertex(vc, m, n, x1 / 16, y0 / 16, z0 / 16, u, v, 0, 0, face, argb, light, overlay);
    }

    /** A small round spot facing +z or -z, centred at (x, y, z) pixels. */
    private static void disc(Matrix4f m, Matrix3f n, VertexConsumer vc, TextureAtlasSprite s, float x, float y, float z, float r, int face,
                             int argb, int light, int overlay) {
        float u = s.getU(0.5f), v = s.getV(0.5f);
        for (int f = 0; f < 8; f++) {
            double a0 = f * Math.PI / 4, a1 = (f + 1) * Math.PI / 4;
            vertex(vc, m, n, x / 16, y / 16, z / 16, u, v, 0, 0, face, argb, light, overlay);
            vertex(vc, m, n, (x + (float) Math.cos(a0) * r) / 16, (y + (float) Math.sin(a0) * r) / 16, z / 16, u, v, 0, 0, face, argb, light, overlay);
            vertex(vc, m, n, (x + (float) Math.cos(a1) * r) / 16, (y + (float) Math.sin(a1) * r) / 16, z / 16, u, v, 0, 0, face, argb, light, overlay);
            vertex(vc, m, n, (x + (float) Math.cos(a1) * r) / 16, (y + (float) Math.sin(a1) * r) / 16, z / 16, u, v, 0, 0, face, argb, light, overlay);
        }
    }

    // ---- small things

    static int darker(int argb, float k) {
        int r = (int) ((argb >> 16 & 255) * k), g = (int) ((argb >> 8 & 255) * k), b = (int) ((argb & 255) * k);
        return argb & 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** A colour lifted towards a highlight. */
    static int mix(int argb, int hi) {
        int r = ((argb >> 16 & 255) + (hi >> 16 & 255)) / 2, g = ((argb >> 8 & 255) + (hi >> 8 & 255)) / 2, b = ((argb & 255) + (hi & 255)) / 2;
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** A plain box in pixels, each face taking a small patch of the sprite: for shavings and other small bits. */
    public static void box(PoseStack ps, VertexConsumer vc, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1,
                           int argb, int light, int overlay) {
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        float a = x0 / 16, b = y0 / 16, c = z0 / 16, d = x1 / 16, e = y1 / 16, f = z1 / 16;
        float u0 = s.getU(0.2f), u1 = s.getU(0.6f), v0 = s.getV(0.2f), v1 = s.getV(0.6f);
        quad(vc, m, n, d, e, c, a, e, c, a, b, c, d, b, c, u0, v0, u1, v1, 0, 0, -1, argb, light, overlay);
        quad(vc, m, n, a, e, f, d, e, f, d, b, f, a, b, f, u0, v0, u1, v1, 0, 0, 1, argb, light, overlay);
        quad(vc, m, n, a, e, c, a, e, f, a, b, f, a, b, c, u0, v0, u1, v1, -1, 0, 0, argb, light, overlay);
        quad(vc, m, n, d, e, f, d, e, c, d, b, c, d, b, f, u0, v0, u1, v1, 1, 0, 0, argb, light, overlay);
        quad(vc, m, n, a, e, c, d, e, c, d, e, f, a, e, f, u0, v0, u1, v1, 0, 1, 0, argb, light, overlay);
        quad(vc, m, n, a, b, f, d, b, f, d, b, c, a, b, c, u0, v0, u1, v1, 0, -1, 0, argb, light, overlay);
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
