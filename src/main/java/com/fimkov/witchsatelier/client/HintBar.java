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
    static final int H = 26, MEDAL = 30;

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
        // the strip's width: medallion, the name, then each key cap and its word
        // on a narrow screen the strip sheds what it can spare: the name first, then the last hints
        int room = width - 16;
        while (hints.size() > 3 && width(font, title, hints) > room) hints = hints.subList(0, hints.size() - 1);
        if (width(font, title, hints) > room) title = Component.empty();
        while (hints.size() > 1 && width(font, title, hints) > room) hints = hints.subList(0, hints.size() - 1);
        int w = width(font, title, hints);
        int x0 = width / 2 - w / 2, x1 = x0 + w;
        float lift = shown;
        int y0 = Math.round(height - bottom - H - 4 + (1 - lift) * (H + 24 + bottom));
        int y1 = y0 + H;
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
        // rivets on the rails
        for (int x = x0 + MEDAL + 14; x < x1 - 6; x += 28) {
            g.fill(x, y0 - 2, x + 1, y0 - 1, 0xFFFFF0B0);
            g.fill(x, y1, x + 1, y1 + 1, 0xFFFFF0B0);
        }
        // the medallion, standing proud of the strip on its left
        int mx = x0 + 4 + MEDAL / 2, my = y0 + H / 2 - 3;
        disc(g, mx, my, MEDAL / 2 + 1, BRASS_DARK);
        disc(g, mx, my, MEDAL / 2, BRASS);
        disc(g, mx, my - 1, MEDAL / 2 - 1, BRASS_LIGHT);
        disc(g, mx, my, MEDAL / 2 - 2, BRASS);
        disc(g, mx, my, MEDAL / 2 - 4, CAP);
        if (icon != null) icon.accept(g, new int[]{mx, my});
        int x = x0 + MEDAL + 10;
        g.drawString(font, title, x, y0 + (H - 8) / 2, INK, false);
        x += title.getString().isEmpty() ? 6 : font.width(title) + 12;
        for (Hint h : hints) {
            // a thin divider, the key cap, what it does
            g.fill(x - 7, y0 + 6, x - 6, y1 - 6, 0x606B4E2E);
            int cw = capWidth(font, h.key);
            int cy = y0 + (H - 14) / 2;
            g.fill(x, cy + 1, x + cw, cy + 15, CAP_EDGE);
            g.fill(x, cy, x + cw, cy + 13, CAP_EDGE);
            g.fill(x + 1, cy + 1, x + cw - 1, cy + 12, CAP);
            g.fill(x + 1, cy + 10, x + cw - 1, cy + 12, PARCHMENT_SHADE);
            g.drawString(font, h.key, x + 4, cy + 3, INK, false);
            x += cw + 4;
            g.drawString(font, h.does, x, y0 + (H - 8) / 2, FADED, false);
            x += font.width(h.does) + 12;
        }
        g.pose().popPose();
    }

    private static int width(Font font, Component title, List<Hint> hints) {
        int w = MEDAL + 10 + (title.getString().isEmpty() ? -4 : font.width(title) + 12);
        for (Hint h : hints) w += capWidth(font, h.key) + 4 + font.width(h.does) + 12;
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
