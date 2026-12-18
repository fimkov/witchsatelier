package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.glyph.page.GlyphStamp;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The creative glyph stamp's picker: a bookmark tab in the screen's top left corner that opens into a slip of grimoire
 * paper listing every glyph of the library, the forbidden ones last in blood ink. Picking one folds the slip away again
 * and leaves the glyph on the pen, to be stamped where the player points (see {@link GlyphStamp}). Shown only in creative
 * mode, and folded by default so it never lies over the drawing.
 */
public final class GlyphPicker {
    private GlyphPicker() {}

    private static final int PARCHMENT = 0xFFE9DEC2, PARCHMENT_DARK = 0xFFD9C9A2, EDGE = 0xFF6B4E2E;
    static final int INK = 0xFF3B2A1E, BLOOD = 0xFF7A1E22;
    private static final int HOVER = 0x30A0602A, CHOSEN = 0x48A0602A;
    static final int MARGIN = 6, TAB_H = 14, ROW_H = 14, PANEL_W = 150, THUMB = 12;

    /** Whether the slip is open. */
    static boolean open;
    /** The glyph on the pen, ready to stamp; null when none is. */
    static GlyphLibrary.Recipe chosen;
    /** A stamp's size on a page, against the grimoire's own. */
    static float pageScale = 1f;
    /** A stamp's size in the world, blocks per glyph unit (as the tracing guide's). */
    static float blockScale = 2f;
    /** How far the stamp is turned from upright, by Ctrl and the wheel, in radians. */
    static float pageTurn, blockTurn;
    /** Whether a stamp leaves its outer ring open, to be closed by hand; the wheel's click switches it. */
    static boolean leaveOpen;

    /** Switches between a closed stamp and one left open. */
    static void toggleOpen() {
        leaveOpen = !leaveOpen;
        var p = Minecraft.getInstance().player;
        if (p != null) p.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.5f, leaveOpen ? 0.8f : 1.2f);
    }

    /** Ctrl and the wheel turn the stamp a sixteenth of a circle a notch. */
    /** Sets the world stamp's turn, for the visual check's films. */
    public static void debugBlockTurn(float turn) {
        blockTurn = turn;
    }

    /** Sets the page stamp's turn, for the visual check's films. */
    public static void debugPageTurn(float turn) {
        pageTurn = turn;
    }

    static float turned(float turn, double sy) {
        float step = (float) (Math.PI / 8);
        float t = turn + (sy > 0 ? step : -step);
        return (float) Mth.wrapDegrees(Math.toDegrees(t)) * (float) Math.PI / 180;
    }
    private static int first;
    /** How far open the slip is, 0..1 (a little past 1 as it settles), sprung toward {@link #open}. */
    private static float unfold, unfoldSpeed;
    private static long lastNanos;

    private record Row(GlyphLibrary.Recipe recipe, boolean forbidden, boolean header) {}

    private static List<Row> rows;

    private static List<Row> rows() {
        if (rows == null) {
            List<Row> out = new ArrayList<>();
            for (GlyphLibrary.Recipe r : GlyphLibrary.ALL) out.add(new Row(r, false, false));
            out.add(new Row(null, true, true));
            for (GlyphLibrary.Recipe r : GlyphLibrary.FORBIDDEN) out.add(new Row(r, true, false));
            rows = List.copyOf(out);
        }
        return rows;
    }

    /** The picker is for players in creative mode only. */
    public static boolean available() {
        var p = Minecraft.getInstance().player;
        return p != null && p.isCreative();
    }

    /** Puts the glyph on the pen away. */
    public static void disarm() {
        chosen = null;
    }

    public static GlyphLibrary.Recipe chosen() {
        if (chosen != null && !available()) chosen = null;
        return chosen;
    }

    static boolean forbidden(GlyphLibrary.Recipe r) {
        return GlyphLibrary.FORBIDDEN.contains(r);
    }

    static Component name(GlyphLibrary.Recipe r) {
        return Component.translatable("glyph.witchsatelier." + r.name());
    }

    private static final Map<String, float[][]> THUMBS = new HashMap<>();

    /** A glyph's clean strokes, thinned to every other point: the list's little pictures need no more. */
    static float[][] strokes(GlyphLibrary.Recipe r) {
        return THUMBS.computeIfAbsent(r.name(), k -> {
            List<GlyphPages.PageStroke> all = GlyphLibrary.fresh(r).strokes();
            float[][] out = new float[all.size()][];
            for (int i = 0; i < all.size(); i++) {
                float[] p = all.get(i).pts();
                int n = p.length / 2, keep = (n + 1) / 2 + (n % 2 == 0 ? 1 : 0);
                float[] q = new float[keep * 2];
                int j = 0;
                for (int s = 0; s < n && j < keep; s += 2) { q[j * 2] = p[s * 2]; q[j * 2 + 1] = p[s * 2 + 1]; j++; }
                if (j < keep) { q[j * 2] = p[(n - 1) * 2]; q[j * 2 + 1] = p[(n - 1) * 2 + 1]; j++; }
                out[i] = java.util.Arrays.copyOf(q, j * 2);
            }
            return out;
        });
    }

    /** Thin lines of a glyph, round ({@code cx}, {@code cy}) at {@code r} pixels a unit; segments only, no round joins. */
    static void thin(VertexConsumer vc, Matrix4f m, float[][] strokes, float cx, float cy, float r, float w, int argb) {
        float hw = w / 2;
        for (float[] p : strokes) {
            for (int i = 2; i + 1 < p.length; i += 2) {
                float x0 = cx + p[i - 2] * r, y0 = cy - p[i - 1] * r, x1 = cx + p[i] * r, y1 = cy - p[i + 1] * r;
                float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy);
                if (len < 1e-3f) continue;
                dx /= len; dy /= len;
                x0 -= dx * hw * 0.5f; y0 -= dy * hw * 0.5f; x1 += dx * hw * 0.5f; y1 += dy * hw * 0.5f;
                float nx = -dy * hw, ny = dx * hw;
                PageScreen.quad(vc, m, x0 - nx, y0 - ny, x0 + nx, y0 + ny, x1 + nx, y1 + ny, x1 - nx, y1 - ny, argb);
            }
        }
    }

    private static int[] tab = new int[4];
    private static int panelTop, panelBottom, shownRows;

    /** Draws the tab and, while open, the slip, at the top left of a screen {@code height} tall. */
    static void render(GuiGraphics g, Font font, int mouseX, int mouseY, int height) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0.016f : Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        // a damped spring to the open or folded slip: it unrolls, runs a touch long and settles back
        float target = open ? 1 : 0;
        for (float left = dt; left > 0; left -= 0.008f) {
            float step = Math.min(0.008f, left);
            unfoldSpeed += (180 * (target - unfold) - 20 * unfoldSpeed) * step;
            unfold += unfoldSpeed * step;
        }
        if (!open && unfold < 0) { unfold = 0; unfoldSpeed = 0; }

        g.pose().pushPose();
        g.pose().translate(0, 0, 600);
        Component label = chosen() == null ? Component.translatable("screen.witchsatelier.picker.tab")
                : Component.translatable("screen.witchsatelier.picker.tab").append(": ").append(name(chosen));
        int w = Math.min(PANEL_W, THUMB + 10 + font.width(label)), x0 = MARGIN, y0 = MARGIN;
        boolean hover = mouseX >= x0 && mouseX < x0 + w && mouseY >= y0 && mouseY < y0 + TAB_H;
        // a ribbon bookmark of the grimoire's own green, as the contents tab
        int cloth = open ? 0xFF2F5A3A : hover ? 0xFF3E7A4C : 0xFF356A43;
        g.fill(x0, y0, x0 + w, y0 + TAB_H, cloth);
        g.fill(x0, y0, x0 + w, y0 + 1, 0xFF5E9A6A);
        g.fill(x0, y0 + TAB_H - 1, x0 + w, y0 + TAB_H, 0xFF22432B);
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        // a little ring for an icon: the glyph on the pen when there is one
        float ix = x0 + 3 + THUMB / 2f, iy = y0 + TAB_H / 2f;
        if (chosen != null) thin(vc, m, strokes(chosen), ix, iy, THUMB / 2f / 0.9f, 0.8f, 0xFFEDE6C8);
        else for (int i = 0; i < 24; i++) {
            double a0 = i * Math.PI / 12, a1 = (i + 1) * Math.PI / 12;
            thin(vc, m, new float[][]{{(float) Math.cos(a0) * 0.8f, (float) Math.sin(a0) * 0.8f, (float) Math.cos(a1) * 0.8f, (float) Math.sin(a1) * 0.8f}},
                    ix, iy, THUMB / 2f, 1f, 0xFFEDE6C8);
        }
        g.flush();
        String text = font.plainSubstrByWidth(label.getString(), w - THUMB - 9);
        g.drawString(font, text, x0 + THUMB + 6, y0 + 3, 0xFFEDE6C8, false);
        tab = new int[]{x0, y0, x0 + w, y0 + TAB_H};

        if (unfold > 0.01f) renderSlip(g, font, mouseX, mouseY, height);
        g.pose().popPose();
    }

    private static void renderSlip(GuiGraphics g, Font font, int mouseX, int mouseY, int height) {
        int x0 = MARGIN, x1 = MARGIN + PANEL_W, top = MARGIN + TAB_H + 2;
        int fullBottom = height - MARGIN;
        // the slip unrolls downward from the tab
        int bottom = Math.min(height - 1, top + Math.round((fullBottom - top) * unfold));
        panelTop = top;
        panelBottom = bottom;
        g.enableScissor(x0 - 2, top, x1 + 3, bottom + 3);
        g.fill(x0 + 2, top + 2, x1 + 2, bottom + 2, 0x40000000);
        g.fill(x0, top, x1, bottom, PARCHMENT);
        g.fill(x0, top, x1, top + 1, EDGE);
        g.fill(x0, bottom - 1, x1, bottom, EDGE);
        g.fill(x0, top, x0 + 1, bottom, EDGE);
        g.fill(x1 - 1, top, x1, bottom, EDGE);
        g.fill(x0 + 1, bottom - 4, x1 - 1, bottom - 1, PARCHMENT_DARK);

        List<Row> all = rows();
        int fit = Math.max(1, (fullBottom - top - 8) / ROW_H);
        first = Mth.clamp(first, 0, Math.max(0, all.size() - fit));
        shownRows = fit;
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        int y = top + 4;
        List<int[]> texts = new ArrayList<>();
        for (int i = first; i < Math.min(all.size(), first + fit); i++, y += ROW_H) {
            Row row = all.get(i);
            if (row.header) continue;
            boolean over = mouseX >= x0 && mouseX < x1 && mouseY >= y && mouseY < y + ROW_H;
            if (row.recipe == chosen) g.fill(x0 + 2, y, x1 - 2, y + ROW_H, CHOSEN);
            else if (over) g.fill(x0 + 2, y, x1 - 2, y + ROW_H, HOVER);
            // a fill outside a managed draw ends the batch, so the buffer is taken afresh after it
            VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
            thin(vc, m, strokes(row.recipe), x0 + 4 + THUMB / 2f, y + ROW_H / 2f, THUMB / 2f / 0.88f, 0.7f, row.forbidden ? BLOOD : INK);
            texts.add(new int[]{i, y});
        }
        g.flush();
        y = top + 4;
        for (int i = first; i < Math.min(all.size(), first + fit); i++, y += ROW_H) {
            Row row = all.get(i);
            if (!row.header) continue;
            g.fill(x0 + 4, y + ROW_H - 3, x1 - 4, y + ROW_H - 2, 0x807A1E22);
            g.drawString(font, Component.translatable("screen.witchsatelier.picker.forbidden"), x0 + 5, y + 2, BLOOD, false);
        }
        for (int[] t : texts) {
            Row row = all.get(t[0]);
            String s = font.plainSubstrByWidth(name(row.recipe).getString(), PANEL_W - THUMB - 14);
            g.drawString(font, s, x0 + THUMB + 8, t[1] + 3, row.forbidden ? BLOOD : INK, false);
        }
        // where in the list the slip is: a thin mark down its right edge
        if (all.size() > fit) {
            int span = bottom - top - 10, h = Math.max(8, span * fit / all.size());
            int at = top + 5 + (span - h) * first / Math.max(1, all.size() - fit);
            g.fill(x1 - 4, at, x1 - 2, at + h, 0x806B4E2E);
        }
        g.disableScissor();
    }

    /** Whether ({@code x}, {@code y}) is on the tab or the open slip. */
    static boolean over(double x, double y) {
        if (x >= tab[0] && x < tab[2] && y >= tab[1] && y < tab[3]) return true;
        return open && x >= MARGIN && x < MARGIN + PANEL_W && y >= panelTop && y < panelBottom;
    }

    /** A click on the tab or the slip; whether it was one. */
    static boolean click(double x, double y, int button) {
        if (x >= tab[0] && x < tab[2] && y >= tab[1] && y < tab[3]) {
            open = !open;
            sound(open ? 1.3f : 1.0f);
            return true;
        }
        if (!open || x < MARGIN || x >= MARGIN + PANEL_W || y < panelTop || y >= panelBottom) return false;
        int i = first + (int) Math.floor((y - panelTop - 4) / ROW_H);
        List<Row> all = rows();
        if (i >= 0 && i < all.size() && i < first + shownRows && !all.get(i).header && button == 0) {
            GlyphLibrary.Recipe r = all.get(i).recipe;
            chosen = chosen == r ? null : r;
            // picked: the slip folds away so the drawing is clear for the stamp
            if (chosen != null) open = false;
            sound(1.5f);
        }
        return true;
    }

    /** The wheel over the slip leafs through it; whether it was over the slip. */
    static boolean scroll(double x, double y, double sy) {
        if (!open || x < MARGIN || x >= MARGIN + PANEL_W || y < panelTop || y >= panelBottom) return false;
        first = Math.max(0, first - (int) Math.signum(sy) * 3);
        return true;
    }

    private static void sound(float pitch) {
        var p = Minecraft.getInstance().player;
        if (p != null) p.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.5f, pitch);
    }

    /** Grows or shrinks the page stamp by a notch of the wheel. */
    static void sizePage(double sy) {
        pageScale = (float) Mth.clamp(pageScale * (sy > 0 ? 1.08 : 1 / 1.08), GlyphStamp.PAGE_SCALE_MIN, GlyphStamp.PAGE_SCALE_MAX);
    }

    /** Grows or shrinks the world stamp by a notch of the wheel. */
    static void sizeBlock(double sy) {
        blockScale = (float) Mth.clamp(blockScale * (sy > 0 ? 1.1 : 1 / 1.1), GlyphStamp.BLOCK_SCALE_MIN, GlyphStamp.BLOCK_SCALE_MAX);
    }

    // ---- for the visual check's films ----

    /** The middle of the tab, in screen pixels. */
    public static int[] debugTab() {
        return new int[]{MARGIN + 20, MARGIN + TAB_H / 2};
    }

    /** The middle of the named glyph's row on the open slip, the slip leafed so the row shows a little way down. */
    public static int[] debugRow(String name) {
        List<Row> all = rows();
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).recipe == null || !all.get(i).recipe.name().equals(name)) continue;
            first = Math.max(0, i - 3);
            int top = MARGIN + TAB_H + 2;
            return new int[]{MARGIN + PANEL_W / 2, top + 4 + (i - first) * ROW_H + ROW_H / 2};
        }
        return null;
    }

    public static void debugScales(float page, float block) {
        pageScale = page;
        blockScale = block;
    }
}
