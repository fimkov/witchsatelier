package com.fimkov.witchsatelier.client;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.BiConsumer;

/**
 * The atelier's tool strip at the bottom of the screen, shown while a tool is in use (the creative glyph stamp, the
 * pen-maker's table): a strip of parchment between brass rails, a round brass-rimmed medallion with the tool or glyph
 * in it, its name, and the keys that work it as little key caps with what each does.
 * <p>
 * It springs up from below when the tool comes into use and slides away after; each strip keeps its own spring.
 */
public final class HintBar {
    static final int PARCHMENT = 0xFFEFE5CB, PARCHMENT_SHADE = 0xFFDCCDA8, BRASS = 0xFFB88A3A, BRASS_LIGHT = 0xFFE6C06A,
            BRASS_DARK = 0xFF6E4E1C, INK = 0xFF3B2A1E, FADED = 0xFF7A6448, CAP = 0xFFF8F2E2, CAP_EDGE = 0xFF8C7457;
    static final int H = 26, MEDAL = 30, ROW = 17;

    /** A key and what it does. */
    public record Hint(String key, Component does) {}

    private float shown, speed;
    private long last;
    private Component lastTitle = Component.empty();
    private List<Hint> lastHints = List.of();
    private BiConsumer<GuiGraphics, int[]> lastIcon;

    /**
     * Draws the strip, springing towards {@code on}; while it slides away it keeps what it last showed. {@code icon}
     * draws the medallion's picture centred on the point it is given (may be null).
     */
    /** How far above the screen's bottom edge the strip rests: clear of the hotbar in the world. */
    public int bottom = 6;

    public void render(GuiGraphics g, Font font, int width, int height, boolean on, Component title, List<Hint> hints,
                       BiConsumer<GuiGraphics, int[]> icon) {
        on &= com.fimkov.witchsatelier.config.ClientConfig.keyHints();
        long now = Util.getMillis();
        float dt = last == 0 ? 0.016f : Math.min(0.05f, (now - last) / 1000f);
        last = now;
        for (float left = dt; left > 0; left -= 0.008f) {
            float h = Math.min(0.008f, left);
            float k = 170, c = 2 * (float) Math.sqrt(k) * 0.62f;
            speed += (k * ((on ? 1 : 0) - shown) - c * speed) * h;
            shown += speed * h;
        }
        if (on) {
            lastTitle = title;
            lastHints = hints;
            lastIcon = icon;
        }
        if (shown < 0.01f && !on) return;
        draw(g, font, width, height, lastTitle, lastHints, lastIcon);
    }

    private void draw(GuiGraphics g, Font font, int width, int height, Component title, List<Hint> hints, BiConsumer<GuiGraphics, int[]> icon) {
        // the name and the hints in a row after the medallion; on a narrow screen they wrap onto a second row (or a
        // third), so no key is ever left out
        int room = width - 16 - MEDAL - 14;
        List<List<Object>> rows = new java.util.ArrayList<>();
        List<Object> row = new java.util.ArrayList<>();
        int rowW = 0;
        if (!title.getString().isEmpty()) {
            row.add(title);
            rowW = font.width(title) + 12;
        }
        for (Hint h : hints) {
            int hw = hintWidth(font, h);
            if (!row.isEmpty() && rowW + hw > room) {
                rows.add(row);
                row = new java.util.ArrayList<>();
                rowW = 0;
            }
            row.add(h);
            rowW += hw;
        }
        if (!row.isEmpty()) rows.add(row);
        int inner = 0;
        for (List<Object> r : rows) inner = Math.max(inner, rowWidth(font, r));
        int strip = rows.size() <= 1 ? H : rows.size() * ROW + 9;
        int w = MEDAL + 10 + inner - 4;
        int x0 = width / 2 - w / 2, x1 = x0 + w;
        float lift = shown;
        int y0 = Math.round(height - bottom - strip - 4 + (1 - lift) * (strip + 24 + bottom));
        int y1 = y0 + strip;
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        // a soft shadow, then the parchment between two brass rails
        g.fill(x0 + 3, y0 + 4, x1 + 3, y1 + 4, 0x40000000);
        g.fill(x0, y0, x1, y1, PARCHMENT);
        g.fill(x0, y1 - 6, x1, y1, PARCHMENT_SHADE);
        g.fill(x0, y0 - 2, x1, y0, BRASS);
        g.fill(x0, y0 - 2, x1, y0 - 1, BRASS_LIGHT);
        g.fill(x0, y1, x1, y1 + 2, BRASS);
        g.fill(x0, y1 + 1, x1, y1 + 2, BRASS_DARK);
        g.fill(x0 - 2, y0 - 2, x0, y1 + 2, BRASS_DARK);
        g.fill(x1, y0 - 2, x1 + 2, y1 + 2, BRASS_DARK);
        for (int x = x0 + MEDAL + 14; x < x1 - 6; x += 28) {
            g.fill(x, y0 - 2, x + 1, y0 - 1, 0xFFFFF0B0);
            g.fill(x, y1, x + 1, y1 + 1, 0xFFFFF0B0);
        }
        // the medallion, standing proud of the strip on its left
        int mx = x0 + 4 + MEDAL / 2, my = y0 + strip / 2 - 3;
        disc(g, mx, my, MEDAL / 2 + 1, BRASS_DARK);
        disc(g, mx, my, MEDAL / 2, BRASS);
        disc(g, mx, my - 1, MEDAL / 2 - 1, BRASS_LIGHT);
        disc(g, mx, my, MEDAL / 2 - 2, BRASS);
        disc(g, mx, my, MEDAL / 2 - 4, CAP);
        if (icon != null) icon.accept(g, new int[]{mx, my});
        for (int ri = 0; ri < rows.size(); ri++) {
            int ry = rows.size() <= 1 ? y0 + (H - 8) / 2 : y0 + 5 + ri * ROW + (ROW - 8) / 2;
            int x = x0 + MEDAL + 10;
            boolean first = true;
            for (Object o : rows.get(ri)) {
                if (o instanceof Component t) {
                    g.drawString(font, t, x, ry, INK, false);
                    x += font.width(t) + 12;
                } else if (o instanceof Hint h) {
                    // a thin divider (not at a row's start), the key cap, what it does
                    if (!first) g.fill(x - 7, ry - 3, x - 6, ry + 10, 0x606B4E2E);
                    int cw = capWidth(font, h.key);
                    int cy = ry - 3;
                    g.fill(x, cy + 1, x + cw, cy + 15, CAP_EDGE);
                    g.fill(x, cy, x + cw, cy + 13, CAP_EDGE);
                    g.fill(x + 1, cy + 1, x + cw - 1, cy + 12, CAP);
                    g.fill(x + 1, cy + 10, x + cw - 1, cy + 12, PARCHMENT_SHADE);
                    g.drawString(font, h.key, x + 4, cy + 3, INK, false);
                    x += cw + 4;
                    g.drawString(font, h.does, x, ry, FADED, false);
                    x += font.width(h.does) + 12;
                }
                first = false;
            }
        }
        g.pose().popPose();
    }

    private static int hintWidth(Font font, Hint h) {
        return capWidth(font, h.key) + 4 + font.width(h.does) + 12;
    }

    private static int rowWidth(Font font, List<Object> row) {
        int w = 0;
        for (Object o : row) w += o instanceof Hint h ? hintWidth(font, h) : font.width((Component) o) + 12;
        return w;
    }

    private static int capWidth(Font font, String key) {
        return Math.max(13, font.width(key) + 8);
    }

    /** A filled circle of rows. */
    static void disc(GuiGraphics g, int cx, int cy, int r, int argb) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.floor(Math.sqrt(r * r - dy * dy + 0.5));
            g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, argb);
        }
    }

    /** A key's name for a cap, from the lang file. */
    public static String key(String id) {
        return Component.translatable("hint.witchsatelier.key." + id).getString();
    }
}
