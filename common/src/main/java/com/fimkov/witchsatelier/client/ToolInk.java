package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.glyph.page.ToolGlyphs;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * The glyph on a pickaxe or shovel head, drawn small over the tool's own picture where its head is (the corner of a pick
 * head where the haft meets it, the middle of a shovel blade), on both faces of the flat item, in the hand, on the
 * ground and in the inventory. The ink fades toward the steel as the glyph wears, as on the drawing screen.
 */
public final class ToolInk {
    private ToolInk() {}

    /** Where the ring's middle sits on the 16 pixel item picture, and how many pixels a page unit is. */
    private static final float PICK_X = 11.0f, PICK_Y = 5.2f, PICK_SCALE = 2.3f;
    private static final float SHOVEL_X = 11.6f, SHOVEL_Y = 5.0f, SHOVEL_SCALE = 2.3f;
    /** Just off the faces of a flat item (it is one pixel thick round the middle). */
    private static final float FRONT = 8.52f / 16, BACK = 7.48f / 16;

    public static void render(ItemStack stack, PoseStack pose, MultiBufferSource buffers) {
        if (stack.isEmpty() || PageKind.of(stack) != PageKind.TOOL) return;
        GlyphPages gp = stack.get(ModComponents.GLYPH_PAGES.get());
        if (gp == null || gp.pages().isEmpty() || gp.page(0).isEmpty()) return;
        boolean shovel = stack.is(ItemTags.SHOVELS);
        float cx = shovel ? SHOVEL_X : PICK_X, cy = shovel ? SHOVEL_Y : PICK_Y, k = shovel ? SHOVEL_SCALE : PICK_SCALE;
        double wear = ToolGlyphs.fade(stack);
        Matrix4f m = pose.last().pose();
        VertexConsumer vc = buffers.getBuffer(RenderType.debugQuads());
        for (GlyphPages.PageStroke st : gp.page(0).strokes()) {
            if (st.ink().invisible) continue;
            float[] p = st.pts();
            int ink = worn(st.ink().color | 0xFF000000, wear);
            for (int i = 2; i + 1 < p.length; i += 2) {
                float x0 = (cx + p[i - 2] * k) / 16, y0 = 1 - (cy - p[i - 1] * k) / 16;
                float x1 = (cx + p[i] * k) / 16, y1 = 1 - (cy - p[i + 1] * k) / 16;
                segment(vc, m, x0, y0, x1, y1, FRONT, ink);
                segment(vc, m, x0, y0, x1, y1, BACK, ink);
            }
        }
    }

    /** One piece of a line a third of a pixel wide, drawn both ways round so it shows from either side. */
    private static void segment(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, float z, int argb) {
        float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-5f) return;
        float hw = 0.34f / 16 / 2, nx = -dy / len * hw, ny = dx / len * hw, ex = dx / len * hw, ey = dy / len * hw;
        float ax = x0 - ex, ay = y0 - ey, bx = x1 + ex, by = y1 + ey;
        vc.addVertex(m, ax - nx, ay - ny, z).setColor(argb);
        vc.addVertex(m, bx - nx, by - ny, z).setColor(argb);
        vc.addVertex(m, bx + nx, by + ny, z).setColor(argb);
        vc.addVertex(m, ax + nx, ay + ny, z).setColor(argb);
        vc.addVertex(m, ax + nx, ay + ny, z).setColor(argb);
        vc.addVertex(m, bx + nx, by + ny, z).setColor(argb);
        vc.addVertex(m, bx - nx, by - ny, z).setColor(argb);
        vc.addVertex(m, ax - nx, ay - ny, z).setColor(argb);
    }

    /** Ink worn by use fades toward the grey of the steel. */
    static int worn(int argb, double f) {
        if (f <= 0) return argb;
        int steel = 0xFF9A9A9A, out = argb & 0xFF000000;
        for (int sh = 0; sh <= 16; sh += 8) {
            int c = argb >> sh & 0xFF, s = steel >> sh & 0xFF;
            out |= (int) Math.round(c + (s - c) * 0.75 * f) << sh;
        }
        return out;
    }
}
