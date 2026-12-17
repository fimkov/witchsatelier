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
 * It is built the way a Minecraft item is: out of boxes on one voxel grid ({@link #V}, a fifth of a pixel), each face
 * painted cell by cell as pixel art, with a lit edge and a shadowed edge on every face as vanilla's sticks and tools
 * have. A whittled shape is a stack of such boxes, so it steps rather than curves. The nib, the bands and the ends are
 * box-built on the same grid, and a natural branch keeps its bark, its knots and its twigs as voxels too.
 */
public final class PenGeometry {
    private PenGeometry() {}

    /** The voxel: one cell of every part, a fifth of a pixel. */
    public static final float V = 0.2f;
    /** Where the body runs along the pen. */
    public static final float BODY_FROM = 2.5f, BODY_TO = 15.5f;
    /** The half widths of the thinnest and the fullest body, in pixels. */
    public static final float THIN = 0.2f, FULL = 1.0f;
    /** How many slices of one voxel the body is stacked from, along its length. */
    public static final int SEGMENTS = Math.round((BODY_TO - BODY_FROM) / V);

    static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "item/pen/white");
    static final ResourceLocation PLUME = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "item/ink_pen_parts");

    public static TextureAtlasSprite sprite(ResourceLocation id) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(id);
    }

    /** Every cell is a flat colour on one white texel; the pixel art is in the cells. */
    public static ResourceLocation woodTexture(String wood) {
        return WHITE;
    }

    /** The colour of a wood's worked surface (as its planks), as ARGB. */
    public static int woodColour(String wood) {
        return 0xFF000000 | switch (wood == null ? "" : wood) {
            case "spruce" -> 0x8A6239;
            case "birch" -> 0xD7C185;
            case "dark_oak" -> 0x5A3C22;
            case "cherry" -> 0xE0A79B;
            case "mangrove" -> 0x8E3F35;
            case "silverwood" -> 0xD3D9E2;
            default -> 0xB8925A;
        };
    }

    /** The colour of a wood's bark (as the side of its log), as ARGB. */
    public static int barkColour(String wood) {
        return 0xFF000000 | switch (wood == null ? "" : wood) {
            case "spruce" -> 0x3E2A16;
            case "birch" -> 0xDCDAD3;
            case "dark_oak" -> 0x3F2E1A;
            case "cherry" -> 0x5E3A4C;
            case "mangrove" -> 0x5C4332;
            case "silverwood" -> 0x9EA6B4;
            default -> 0x6A5232;
        };
    }

    /** The light and dark of a metal (the ink pen's own pairs for iron and gold). */
    public static int metalColour(String metal) {
        return switch (metal == null ? "" : metal) {
            case "gold" -> 0xFFF0C45A;
            case "copper" -> 0xFFE08A5A;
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

    // ---- the body's shape on the grid

    /** How many voxels out from the axis one face of slice {@code slice} stands. */
    public static int cells(PenLook look, int side, int slice) {
        float f = Math.clamp((slice + 0.5f) / SEGMENTS, 0, 1) * (PenLook.SAMPLES - 1);
        int i = Math.min(PenLook.SAMPLES - 2, (int) Math.floor(f));
        float k = f - i;
        float r = look.radius(side, i) * (1 - k) + look.radius(side, i + 1) * k;
        return Math.max(1, Math.round((THIN + (FULL - THIN) * r) / V));
    }

    /** The profile sample a slice takes its bark from. */
    static int sampleOf(int slice) {
        return Math.clamp(Math.round((slice + 0.5f) / SEGMENTS * (PenLook.SAMPLES - 1)), 0, PenLook.SAMPLES - 1);
    }

    /** Half the body's width at a point along it (its widest face), {@code t} 0 at the nib end to 1 at the top. */
    public static float halfWidth(PenLook look, float t) {
        return Math.max(Math.max(halfSide(look, 0, t), halfSide(look, 1, t)), Math.max(halfSide(look, 2, t), halfSide(look, 3, t)));
    }

    /** Half the body's width on one face at a point along it, on the grid. */
    public static float halfSide(PenLook look, int side, float t) {
        return cells(look, side, Math.clamp((int) (t * SEGMENTS), 0, SEGMENTS - 1)) * V;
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

    // ---- cells

    /** Where a quad goes and how it is lit. */
    private record Ctx(VertexConsumer vc, Matrix4f m, Matrix3f n, int light, int overlay, float u, float v) {
        static Ctx of(PoseStack ps, VertexConsumer vc, int light, int overlay) {
            TextureAtlasSprite s = sprite(WHITE);
            return new Ctx(vc, ps.last().pose(), ps.last().normal(), light, overlay, s.getU(0.5f), s.getV(0.5f));
        }
    }

    /** The colour of cell ({@code i}, {@code j}) of face {@code face} of a box {@code ni} by {@code nj} cells on that face. */
    interface Paint {
        int at(int face, int i, int j, int ni, int nj);
    }

    /**
     * A box of {@code nx} by {@code ny} by {@code nz} voxels from ({@code x0}, {@code y0}, {@code z0}), each face painted
     * cell by cell. Faces: 0 +x and 1 -x (cells along z, then y), 2 +z and 3 -z (along x, then y), 4 +y and 5 -y (along
     * x, then z). {@code faces} is a mask of the faces to draw.
     */
    static void vbox(Ctx c, float x0, float y0, float z0, int nx, int ny, int nz, int faces, Paint p) {
        for (int f = 0; f < 6; f++) {
            if ((faces >> f & 1) == 0) continue;
            int ni = f < 2 ? nz : nx, nj = f < 4 ? ny : nz;
            for (int i = 0; i < ni; i++) for (int j = 0; j < nj; j++) {
                int col = p.at(f, i, j, ni, nj);
                if ((col >>> 24) == 0) continue;
                float a0 = i * V, a1 = a0 + V, b0 = j * V, b1 = b0 + V;
                switch (f) {
                    case 0 -> face(c, x0 + nx * V, y0 + b0, z0 + a0, x0 + nx * V, y0 + b1, z0 + a1, 1, 0, 0, col);
                    case 1 -> face(c, x0, y0 + b0, z0 + a0, x0, y0 + b1, z0 + a1, -1, 0, 0, col);
                    case 2 -> face(c, x0 + a0, y0 + b0, z0 + nz * V, x0 + a1, y0 + b1, z0 + nz * V, 0, 0, 1, col);
                    case 3 -> face(c, x0 + a0, y0 + b0, z0, x0 + a1, y0 + b1, z0, 0, 0, -1, col);
                    case 4 -> face(c, x0 + a0, y0 + ny * V, z0 + b0, x0 + a1, y0 + ny * V, z0 + b1, 0, 1, 0, col);
                    default -> face(c, x0 + a0, y0, z0 + b0, x0 + a1, y0, z0 + b1, 0, -1, 0, col);
                }
            }
        }
    }

    /** A box painted in one colour with a lit and a shadowed edge on every face, as a vanilla item's part. */
    static void vbox(Ctx c, float x0, float y0, float z0, int nx, int ny, int nz, int argb) {
        vbox(c, x0, y0, z0, nx, ny, nz, 63, (f, i, j, ni, nj) -> edged(argb, f, i, j, ni, nj));
    }

    /** A cell lit on the first edge of its face and shadowed on the last (up on the sides; the near edge on top). */
    static int edged(int argb, int f, int i, int j, int ni, int nj) {
        if (f < 4) {
            if (j == nj - 1 && nj > 1) return shade(argb, 1.12f);
            if (i == 0 && ni > 2) return shade(argb, 1.06f);
            if (i == ni - 1 && ni > 1) return shade(argb, 0.84f);
            if (j == 0 && nj > 2) return shade(argb, 0.9f);
            return argb;
        }
        if (i == 0 || j == 0) return shade(argb, 1.08f);
        if (i == ni - 1 || j == nj - 1) return shade(argb, 0.88f);
        return argb;
    }

    /** One axis-aligned face from corner ({@code x0}, {@code y0}, {@code z0}) to ({@code x1}, {@code y1}, {@code z1}), in pixels. */
    private static void face(Ctx c, float x0, float y0, float z0, float x1, float y1, float z1, float nx, float ny, float nz, int argb) {
        x0 /= 16;
        y0 /= 16;
        z0 /= 16;
        x1 /= 16;
        y1 /= 16;
        z1 /= 16;
        if (nx != 0) {
            vertex(c, x0, y0, z0, nx, ny, nz, argb);
            vertex(c, x0, y1, z0, nx, ny, nz, argb);
            vertex(c, x0, y1, z1, nx, ny, nz, argb);
            vertex(c, x0, y0, z1, nx, ny, nz, argb);
        } else if (nz != 0) {
            vertex(c, x0, y0, z0, nx, ny, nz, argb);
            vertex(c, x1, y0, z0, nx, ny, nz, argb);
            vertex(c, x1, y1, z0, nx, ny, nz, argb);
            vertex(c, x0, y1, z0, nx, ny, nz, argb);
        } else {
            vertex(c, x0, y0, z0, nx, ny, nz, argb);
            vertex(c, x0, y0, z1, nx, ny, nz, argb);
            vertex(c, x1, y0, z1, nx, ny, nz, argb);
            vertex(c, x1, y0, z0, nx, ny, nz, argb);
        }
    }

    private static void vertex(Ctx c, float x, float y, float z, float nx, float ny, float nz, int argb) {
        org.joml.Vector3f nn = c.n.transform(new org.joml.Vector3f(nx, ny, nz));
        c.vc.addVertex(c.m, x, y, z).setColor(argb).setUv(c.u, c.v).setOverlay(c.overlay).setLight(c.light).setNormal(nn.x, nn.y, nn.z);
    }

    static int hash(int a, int b, int c) {
        int h = a * 73856093 ^ b * 19349663 ^ c * 83492791;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return h & 0x7FFFFFFF;
    }

    /** A colour made lighter ({@code k} > 1) or darker. */
    static int shade(int argb, float k) {
        int r = Math.min(255, (int) ((argb >> 16 & 255) * k)), g = Math.min(255, (int) ((argb >> 8 & 255) * k)), b = Math.min(255, (int) ((argb & 255) * k));
        return argb & 0xFF000000 | r << 16 | g << 8 | b;
    }

    static int darker(int argb, float k) {
        return shade(argb, k);
    }

    /** A colour lifted towards a highlight. */
    static int mix(int argb, int hi) {
        int r = ((argb >> 16 & 255) + (hi >> 16 & 255)) / 2, g = ((argb >> 8 & 255) + (hi >> 8 & 255)) / 2, b = ((argb & 255) + (hi & 255)) / 2;
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    // ---- the body

    /** Where slice {@code seg} of the body starts along the pen, in pixels. */
    public static float segFrom(int seg) {
        return BODY_FROM + seg * V;
    }

    /** The body alone: the blank in a vise, or a pen's. */
    public static void body(PenLook look, PoseStack ps, VertexConsumer vc, int light, int overlay, boolean pen) {
        body(look, ps, vc, light, overlay, -1, -1, 0);
    }

    /** Worked wood: the plank colour with the grain in streaks along the length, a lit and a shadowed edge. */
    private static int grain(int base, int side, int across, int slice, int i, int ni) {
        int c = base;
        int h = hash(side, across, 5);
        if (h % 4 == 0 && hash(side, across, slice / 6) % 3 != 0) c = shade(c, 0.86f);
        else if (h % 7 == 1) c = shade(c, 1.05f);
        if (i == 0 && ni > 1) c = shade(c, 1.1f);
        else if (i == ni - 1 && ni > 1) c = shade(c, 0.8f);
        return c;
    }

    /** Bark: ridges along the branch and flecks, birch white with its dark marks across. */
    private static int barkCell(String wood, int side, int across, int slice, int i, int ni) {
        int base = barkColour(wood), c = base;
        if (wood.equals("birch")) {
            int h = hash(slice / 2, side, 9);
            if (h % 5 == 0 && (across + slice) % 3 != 0) c = 0xFF3A3834;
            else if (hash(side, across, slice) % 9 == 0) c = shade(base, 0.9f);
        } else {
            if (hash(side, across, 3) % 3 == 0) c = shade(base, 0.78f);
            if (hash(side, across, slice) % 11 == 0) c = shade(base, 1.22f);
        }
        if (i == 0 && ni > 1) c = shade(c, 1.12f);
        else if (i == ni - 1 && ni > 1) c = shade(c, 0.78f);
        return c;
    }

    /**
     * The body stacked slice by slice, each slice a box as wide on each face as the whittled shape puts it on the grid,
     * the steps between slices drawn where they show. Slice {@code hiSeg} (on its face {@code hiSide}, or all round for
     * -1) is lit in {@code hiColour}, as the wood under a tool.
     */
    public static void body(PenLook look, PoseStack ps, VertexConsumer vc, int light, int overlay, int hiSeg, int hiSide, int hiColour) {
        Ctx c = Ctx.of(ps, vc, light, overlay);
        String wood = look.wood();
        int base = woodColour(wood);
        int[][] w = new int[SEGMENTS][4];
        for (int j = 0; j < SEGMENTS; j++) for (int s = 0; s < 4; s++) w[j][s] = cells(look, s, j);
        for (int j = 0; j < SEGMENTS; j++) {
            int[] cj = w[j];
            int slice = j, sample = sampleOf(j);
            float y = segFrom(j);
            boolean lit = j == hiSeg;
            int hs = hiSide;
            // the four sides, each cell its own pixel
            vbox(c, 8 - cj[1] * V, y, 8 - cj[3] * V, cj[0] + cj[1], 1, cj[2] + cj[3], 0b1111, (f, i, jj, ni, nj) -> {
                int across = f < 2 ? i - cj[3] : i - cj[1];
                boolean bark = look.barkAt(f * PenLook.SAMPLES + sample);
                int col = bark ? barkCell(wood, f, across, slice, i, ni) : grain(base, f, across, slice, i, ni);
                if (lit && (hs < 0 || hs == f)) col = mix(col, hiColour);
                return col;
            });
            // the steps: the top of this slice where the next is narrower, the bottom where the last was
            int[] up = j + 1 < SEGMENTS ? w[j + 1] : null, down = j > 0 ? w[j - 1] : null;
            ledge(c, look, cj, up, y + V, true, j);
            ledge(c, look, cj, down, y, false, j);
        }
        twigs(look, c);
    }

    /** The end grain of slice cells not covered by the neighbouring slice {@code other} (null for none). */
    private static void ledge(Ctx c, PenLook look, int[] cj, int[] other, float y, boolean top, int slice) {
        int sample = sampleOf(slice);
        boolean bark = look.branch() && look.barkAt(sample) && look.barkAt(PenLook.SAMPLES + sample);
        int base = bark ? shade(barkColour(look.wood()), 0.92f) : shade(woodColour(look.wood()), 0.9f);
        for (int xi = -cj[1]; xi < cj[0]; xi++) for (int zi = -cj[3]; zi < cj[2]; zi++) {
            if (other != null && xi >= -other[1] && xi < other[0] && zi >= -other[3] && zi < other[2]) continue;
            // the rings of the end grain, in two tones
            int ring = Math.max(Math.abs(xi * 2 + 1), Math.abs(zi * 2 + 1)) / 2;
            int col = other == null && !bark && ring % 2 == 1 ? shade(base, 0.9f) : base;
            if (xi == -cj[1] || zi == -cj[3]) col = shade(col, top ? 1.1f : 0.95f);
            float x0 = 8 + xi * V, z0 = 8 + zi * V;
            face(c, x0, y, z0, x0 + V, y, z0 + V, 0, top ? 1 : -1, 0, col);
        }
    }

    // ---- twigs on a natural branch

    /** One cell of a twig: its corner in pixels and its colour. */
    public record Cell(float x, float y, float z, int colour) {}

    /** A twig's cell: two voxels, so a twig reads at a glance in the hand. */
    public static final float T = 2 * V;

    /** A twig's cells, each {x, y, z, colour} with x, y, z its corner in pixels; every cell is {@link #T} wide. */
    public static java.util.List<Cell> twigCells(PenLook look, int k) {
        java.util.List<Cell> out = new java.util.ArrayList<>();
        java.util.List<PenLook.Twig> twigs = PenLook.twigsOf(look.wood());
        if (k < 0 || k >= twigs.size()) return out;
        PenLook.Twig t = twigs.get(k);
        int slice = Math.round(t.sample() / (float) (PenLook.SAMPLES - 1) * (SEGMENTS - 1));
        // it grows from the face as the branch was cut, a voxel into any carving so it stays on
        float base = Math.max(V, cells(look, t.side(), slice) * V - V), y0 = segFrom(slice);
        int bark = look.wood().equals("birch") ? 0xFF6B5A48 : shade(barkColour(look.wood()), 1.08f);
        int n = t.length();
        for (int q = 0; q < n; q++) {
            int u = q * t.rise();
            int col = q == n - 1 ? shade(bark, 1.18f) : q == 0 ? shade(bark, 0.9f) : bark;
            cell(out, t.side(), base, y0, q, u, 0, col);
            // the climb between steps, so a twig is one line of cells
            for (int r = 1; r < t.rise(); r++) cell(out, t.side(), base, y0, q, u + r, 0, col);
        }
        int to = n - 1, tu = (n - 1) * t.rise() + t.rise();
        switch (t.tip()) {
            case "leaf" -> {
                int g = leafColour(look.wood());
                cell(out, t.side(), base, y0, to, tu, 0, g);
                cell(out, t.side(), base, y0, to + 1, tu, 0, shade(g, 0.86f));
                cell(out, t.side(), base, y0, to + 1, tu + 1, 0, shade(g, 1.15f));
                cell(out, t.side(), base, y0, to + 2, tu + 2, 0, shade(g, 1.25f));
                cell(out, t.side(), base, y0, to + 1, tu + 2, 0, g);
            }
            case "needles" -> {
                int g = leafColour(look.wood());
                cell(out, t.side(), base, y0, to + 1, tu - 1, 0, shade(g, 0.85f));
                cell(out, t.side(), base, y0, to, tu, 0, g);
                cell(out, t.side(), base, y0, to + 1, tu, 1, shade(g, 1.1f));
                cell(out, t.side(), base, y0, to + 1, tu, -1, shade(g, 0.9f));
                cell(out, t.side(), base, y0, to + 1, tu + 1, 0, shade(g, 1.2f));
            }
            case "blossom" -> {
                int pink = 0xFFF4B4D0, deep = 0xFFE07FAA;
                cell(out, t.side(), base, y0, to + 1, tu, 0, 0xFFF8E7A0);
                cell(out, t.side(), base, y0, to + 2, tu, 0, pink);
                cell(out, t.side(), base, y0, to, tu, 0, deep);
                cell(out, t.side(), base, y0, to + 1, tu + 1, 0, pink);
                cell(out, t.side(), base, y0, to + 1, tu - 1, 0, deep);
            }
            default -> {}
        }
        return out;
    }

    /**
     * One twig cell, {@code o} cells out from {@code base} pixels off the axis on face {@code side}, {@code u} cells up
     * from {@code y0}, {@code l} cells to the side (centred on the axis).
     */
    private static void cell(java.util.List<Cell> out, int side, float base, float y0, int o, int u, int l, int col) {
        float off = base + o * T, lat = 8 + l * T - T / 2, x, z;
        switch (side) {
            case 0 -> {
                x = 8 + off;
                z = lat;
            }
            case 1 -> {
                x = 8 - off - T;
                z = lat;
            }
            case 2 -> {
                x = lat;
                z = 8 + off;
            }
            default -> {
                x = lat;
                z = 8 - off - T;
            }
        }
        out.add(new Cell(x, y0 + u * T, z, col));
    }

    /** A wood's leaves on a twig. */
    static int leafColour(String wood) {
        return 0xFF000000 | switch (wood) {
            case "spruce" -> 0x3F6040;
            case "birch" -> 0x80A755;
            case "dark_oak" -> 0x4E7A26;
            case "mangrove" -> 0x6AA33A;
            case "silverwood" -> 0xC2D2E2;
            default -> 0x5E9C34;
        };
    }

    /** A twig's bounds in pixels: {x0, y0, z0, x1, y1, z1}. */
    public static float[] twigBounds(PenLook look, int k) {
        java.util.List<Cell> cs = twigCells(look, k);
        if (cs.isEmpty()) return null;
        float[] b = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (Cell q : cs) {
            b[0] = Math.min(b[0], q.x());
            b[1] = Math.min(b[1], q.y());
            b[2] = Math.min(b[2], q.z());
            b[3] = Math.max(b[3], q.x() + T);
            b[4] = Math.max(b[4], q.y() + T);
            b[5] = Math.max(b[5], q.z() + T);
        }
        return b;
    }

    private static void twigs(PenLook look, Ctx c) {
        if (!look.branch()) return;
        for (int k = 0; k < PenLook.twigsOf(look.wood()).size(); k++) {
            if (look.twigOn(k)) twig(look, k, c, 1);
        }
    }

    /** One twig, at {@code glow} 1 as it grows, brighter while the hand is over it. */
    static void twig(PenLook look, int k, Ctx c, float glow) {
        for (Cell q : twigCells(look, k)) {
            int col = glow == 1 ? q.colour() : shade(q.colour(), glow);
            // two voxels a side, lit on top, shadowed beneath and on the last edge
            vbox(c, q.x(), q.y(), q.z(), 2, 2, 2, 63, (f, i, j, ni, nj) -> f == 5 ? shade(col, 0.75f) : f == 4 ? shade(col, 1.1f)
                    : i == 1 ? shade(col, 0.88f) : col);
        }
    }

    /** A twig drawn on its own, lit by the hand over it (for the editor). */
    public static void twig(PenLook look, int k, PoseStack ps, VertexConsumer vc, int light, int overlay, float glow) {
        twig(look, k, Ctx.of(ps, vc, light, overlay), glow);
    }

    // ---- the nib

    /**
     * A dip pen's nib on the grid, as on the common ink pen: a metal holder going into the body, then the blade in
     * steps narrowing to its point, a vent hole and a slit up its middle, the point dark with ink when loaded.
     */
    public static void nib(String metal, PoseStack ps, VertexConsumer vc, int light, int overlay, int nibInk) {
        Ctx c = Ctx.of(ps, vc, light, overlay);
        int m = metalColour(metal);
        int holder = shade(m, 0.82f);
        // the holder: a square collar up into the body
        vbox(c, 8 - 2 * V, 1.5f, 8 - 2 * V, 4, 7, 4, holder);
        // the blade, row by row from the holder down to the point (widths in voxels, centred on the axis)
        int[] widths = {5, 5, 5, 5, 3, 3, 3, 3, 3, 1, 1, 1, 1};
        int ink = nibInk == 0 ? 0 : 0xFF000000 | nibInk;
        for (int r = 0; r < widths.length; r++) {
            int wv = widths[r], depth = r < 7 ? 2 : 1;
            float y = 1.5f - (r + 1) * V;
            int row = r;
            float x0 = 8 - wv * V / 2, z0 = 8 - depth * V / 2;
            vbox(c, x0, y, z0, wv, 1, depth, 63, (f, i, j, ni, nj) -> {
                int col = m;
                if (f >= 2 && f <= 3) {
                    // the front and back: the vent hole, the slit below it down the middle, the lit and shadowed edges
                    boolean mid = ni >= 3 && i == ni / 2;
                    if (mid && row == 4) return 0xFF1E1A24;
                    if (mid && row > 4 && row < 9) return 0xFF2A2430;
                    if (i == 0 && ni > 1) col = shade(m, 1.12f);
                    else if (i == ni - 1 && ni > 1) col = shade(m, 0.72f);
                } else if (f < 2) col = shade(m, 0.8f);
                if (ink != 0 && row >= 8) col = row >= 10 ? ink : mix(col, ink);
                return col;
            });
        }
    }

    // ---- bands

    /** Where a band at {@code at} (0 the nib end to 1 the top) starts along the pen, in pixels, on the grid. */
    public static float bandY(float at) {
        return segFrom(Math.clamp(Math.round(at * SEGMENTS), 0, SEGMENTS - 5));
    }

    public static void band(PenLook look, String band, PoseStack ps, VertexConsumer vc, int light, int overlay) {
        if (band == null || band.isEmpty() || band.equals("none")) return;
        band(look, band, look.bandAt(), ps, vc, light, overlay);
    }

    /** A band at {@code at} along the body: a ring of voxels a cell proud of the body, lipped at both edges. */
    public static void band(PenLook look, String band, float at, PoseStack ps, VertexConsumer vc, int light, int overlay) {
        if (band == null || band.isEmpty() || band.equals("none")) return;
        Ctx c = Ctx.of(ps, vc, light, overlay);
        int s0 = Math.clamp(Math.round(at * SEGMENTS), 0, SEGMENTS - 5), h = 0;
        for (int j = s0; j < s0 + 5; j++) for (int s = 0; s < 4; s++) h = Math.max(h, cells(look, s, j));
        h += 1;
        boolean leather = band.equals("leather");
        int m = leather ? dyed(look, metalColour(band)) : metalColour(band);
        vbox(c, 8 - h * V, segFrom(s0), 8 - h * V, 2 * h, 5, 2 * h, 63, (f, i, j, ni, nj) -> {
            if (f >= 4) return edged(shade(m, 0.95f), f, i, j, ni, nj);
            if (leather) {
                // wound leather: a stitch line round its middle
                if (j == 2) return i % 2 == 0 ? shade(m, 0.6f) : shade(m, 0.9f);
                return edged(m, f, i, j, ni, nj);
            }
            if (j == nj - 1) return shade(m, 1.18f);
            if (j == 0) return shade(m, 0.72f);
            if (i == 1) return shade(m, 1.2f);
            return edged(m, f, i, j, ni, nj);
        });
    }

    // ---- the end

    /** What tops the pen. */
    public static void end(PenLook look, String endId, PoseStack ps, VertexConsumer vc, int light, int overlay) {
        Ctx c = Ctx.of(ps, vc, light, overlay);
        int top = 0;
        for (int s = 0; s < 4; s++) top = Math.max(top, cells(look, s, SEGMENTS - 1));
        int gold = metalColour("gold");
        switch (endId == null ? "plain" : endId) {
            case "feather" -> {
                // the common ink pen's own plume, set along the top of the shaft at its slant
                knob(look, c, top);
                plume(ps, vc, BODY_TO - 5.8f, BODY_TO + 0.6f, dyed(look, 0xFFFFFFFF), light, overlay);
            }
            case "tassel" -> {
                // a ball end with a cord over it and a tassel hanging down the side, as on Coco's first wand
                int b = Math.max(2, top + 1);
                vbox(c, 8 - b * V, BODY_TO, 8 - b * V, 2 * b, 1, 2 * b, shade(gold, 0.85f));
                int ball = Math.max(2, top);
                vbox(c, 8 - ball * V, BODY_TO + V, 8 - ball * V, 2 * ball, 3, 2 * ball, gold);
                vbox(c, 8 - (ball - 1) * V, BODY_TO + 4 * V, 8 - (ball - 1) * V, 2 * (ball - 1), 1, 2 * (ball - 1), shade(gold, 1.1f));
                int cord = dyed(look, 0xFFB23A3A);
                float x = 8 + b * V;
                vbox(c, x, BODY_TO - 8 * V, 8 - V / 2, 1, 12, 1, cord);
                vbox(c, x - V, BODY_TO - 9 * V, 8 - 1.5f * V, 3, 1, 3, gold);
                vbox(c, x - V, BODY_TO - 15 * V, 8 - 1.5f * V, 3, 6, 3, 63, (f, i, j, ni, nj) -> {
                    // strands down the tassel, its ends ragged
                    int col = (i + f) % 2 == 0 ? cord : shade(cord, 0.8f);
                    if (j == 0) col = i % 2 == 0 ? shade(cord, 0.7f) : shade(cord, 0.9f);
                    return j == nj - 1 ? shade(col, 1.12f) : col;
                });
            }
            case "gem" -> {
                // an amethyst point in a gold setting
                int b = Math.max(2, top + 1);
                vbox(c, 8 - b * V, BODY_TO, 8 - b * V, 2 * b, 2, 2 * b, gold);
                int am = 0xFFA77BE0;
                Paint gem = (f, i, j, ni, nj) -> {
                    if (f == 4 || (f < 4 && i == 0)) return 0xFFD9BCFF;
                    if (f < 4 && i == ni - 1) return 0xFF6E45A8;
                    return hash(f, i, j) % 4 == 0 ? shade(am, 1.12f) : am;
                };
                vbox(c, 8 - 2 * V, BODY_TO + 2 * V, 8 - 2 * V, 4, 3, 4, 63, gem);
                vbox(c, 8 - V, BODY_TO + 5 * V, 8 - V, 2, 4, 2, 63, gem);
            }
            default -> {
                if (!look.branch()) knob(look, c, top);
            }
        }
    }

    /** A stepped knob of the body's own wood. */
    private static void knob(PenLook look, Ctx c, int top) {
        int col = look.branch() ? barkColour(look.wood()) : woodColour(look.wood());
        vbox(c, 8 - top * V, BODY_TO, 8 - top * V, 2 * top, 1, 2 * top, col);
        if (top > 1) vbox(c, 8 - (top - 1) * V, BODY_TO + V, 8 - (top - 1) * V, 2 * (top - 1), 1, 2 * (top - 1), shade(col, 1.05f));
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
        uvVertex(vc, m, n, x0 / 16, y1 / 16, 0.5f, u0, v0, argb, light, overlay);
        uvVertex(vc, m, n, x0 / 16, y0 / 16, 0.5f, u0, v1, argb, light, overlay);
        uvVertex(vc, m, n, x1 / 16, y0 / 16, 0.5f, u1, v1, argb, light, overlay);
        uvVertex(vc, m, n, x1 / 16, y1 / 16, 0.5f, u1, v0, argb, light, overlay);
        ps.popPose();
    }

    private static void uvVertex(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float v, int argb, int light, int overlay) {
        org.joml.Vector3f nn = n.transform(new org.joml.Vector3f(0, 1, 0));
        vc.addVertex(m, x, y, z).setColor(argb).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(nn.x, nn.y, nn.z);
    }

    // ---- small things

    /** A plain box in pixels, one flat colour with lit and shadowed faces: for shavings and other small bits. */
    public static void box(PoseStack ps, VertexConsumer vc, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1,
                           int argb, int light, int overlay) {
        Ctx c = Ctx.of(ps, vc, light, overlay);
        face(c, x1, y0, z0, x1, y1, z1, 1, 0, 0, argb);
        face(c, x0, y0, z0, x0, y1, z1, -1, 0, 0, shade(argb, 0.85f));
        face(c, x0, y0, z1, x1, y1, z1, 0, 0, 1, argb);
        face(c, x0, y0, z0, x1, y1, z0, 0, 0, -1, shade(argb, 0.9f));
        face(c, x0, y1, z0, x1, y1, z1, 0, 1, 0, shade(argb, 1.08f));
        face(c, x0, y0, z0, x1, y0, z1, 0, -1, 0, shade(argb, 0.8f));
    }
}
