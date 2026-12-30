package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.config.ClientConfig;
import com.fimkov.witchsatelier.entity.TownLook;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import com.fimkov.witchsatelier.network.TradePayloads;
import com.fimkov.witchsatelier.platform.event.GuiLayers;
import com.fimkov.witchsatelier.platform.event.RegisterGuiLayersEvent;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/** What the people of Kalhn say, as subtitles over the hotbar: the name in the colour of their cloak, and the words. */
public final class TownSubtitles {
    private static final int WIDE = 250, MOST = 3, LINE = 10;

    private static final class Said {
        final int who, talk;
        final List<FormattedCharSequence> rows;
        final int width;
        final long at, until;
        /** How far up it stands and how fast it moves, on a spring. */
        float y = -7, v;

        Said(int who, int talk, List<FormattedCharSequence> rows, int width, long at, long until) { this.who = who; this.talk = talk; this.rows = rows; this.width = width; this.at = at; this.until = until; }
    }

    private static final List<Said> LINES = new ArrayList<>();
    private static long last, heardAt;
    private static int heard = -1;

    private TownSubtitles() {}

    public static void registerLayer(RegisterGuiLayersEvent e) {
        e.registerAbove(GuiLayers.CROSSHAIR, ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "town_subtitles"), (g, dt) -> {
            Minecraft mc = Minecraft.getInstance();
            // a stall draws them itself, over its counter
            if (!mc.options.hideGui && !(mc.screen instanceof StallScreen)) draw(g, g.guiHeight() - 66);
        });
    }

    public static void hear(TradePayloads.Said s) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !ClientConfig.townSubtitles()) return;
        // at a stall one hears the trader
        if (mc.screen instanceof StallScreen stall && !stall.of(s.who())) return;
        long now = Util.getMillis();
        if (s.talk() >= 0) {
            // one conversation at a time, and none over what is said to the player
            for (Said q : LINES) if (q.talk != s.talk()) return;
            // from its first line on, or not at all
            if (s.talk() != heard && (now - heardAt < 5000 || s.key().startsWith("chat") && !s.key().endsWith(".0"))) return;
            heard = s.talk();
        } else {
            LINES.removeIf(q -> q.talk >= 0);
            heard = -1;
        }
        heardAt = now;
        // whoever goes on speaking takes the place of what they said before
        LINES.removeIf(q -> q.who == s.who());
        int colour = 0xE8D6A8;
        if (mc.level.getEntity(s.who()) instanceof TownWitchEntity e) colour = bright(e.look().colours()[TownLook.CLOAK]);
        Component words = Component.translatable("talk.witchsatelier." + s.key());
        Component all = Component.translatable("talk.witchsatelier.line", Component.translatable("talk.witchsatelier.name." + s.name()).withStyle(Style.EMPTY.withColor(colour)), words);
        // rows of about the same length, rather than one word left over
        int n = Mth.positiveCeilDiv(mc.font.width(all), WIDE);
        List<FormattedCharSequence> rows = mc.font.split(all, n == 1 ? WIDE : Math.min(WIDE, mc.font.width(all) / n + 24));
        int w = 0;
        for (var r : rows) w = Math.max(w, mc.font.width(r));
        LINES.add(new Said(s.who(), s.talk(), rows, w, now, now + 1900 + words.getString().length() * 55L));
        while (LINES.size() > MOST) LINES.remove(0);
    }

    /** The colour of a cloak, light enough to be read on the dark. */
    private static int bright(int c) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        float k = 255f / Math.max(1, Math.max(r, Math.max(g, b)));
        return (int) Mth.lerp(0.28f, r * k, 255) << 16 | (int) Mth.lerp(0.28f, g * k, 255) << 8 | (int) Mth.lerp(0.28f, b * k, 255);
    }

    static void draw(GuiGraphics g, int foot) {
        long now = Util.getMillis();
        float dt = Math.min(0.1f, (now - last) / 1000f);
        last = now;
        LINES.removeIf(q -> now > q.until + 260);
        if (LINES.isEmpty()) return;
        var font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(0, 0, 600);
        float want = 0;
        for (int i = LINES.size() - 1; i >= 0; i--) {
            Said q = LINES.get(i);
            for (float d = dt; d > 0; d -= 0.01f) { float s = Math.min(d, 0.01f); q.v += ((want - q.y) * 190 - q.v * 19) * s; q.y += q.v * s; }
            int h = q.rows.size() * LINE + 5;
            float a = Mth.clamp((now - q.at) / 160f, 0, 1) * Mth.clamp((q.until + 260 - now) / 260f, 0, 1);
            // what was said before stands back a little
            float ink = i == LINES.size() - 1 ? 1 : 0.72f;
            g.pose().pushPose();
            g.pose().translate(g.guiWidth() / 2f, foot - q.y - h, 0);
            int x = q.width / 2 + 6, back = (int) (a * 0.62f * 255) << 24 | 0x120E14;
            g.fill(-x, 1, x, h - 1, back);
            g.fill(-x + 1, 0, x - 1, 1, back);
            g.fill(-x + 1, h - 1, x - 1, h, back);
            int alpha = (int) (a * ink * 255);
            // the font takes a very faint colour for a solid one
            if (alpha > 8) for (int r = 0; r < q.rows.size(); r++) g.drawString(font, q.rows.get(r), -font.width(q.rows.get(r)) / 2, 3 + r * LINE, alpha << 24 | 0xF6F0E2, true);
            g.pose().popPose();
            want += h + 2;
        }
        g.pose().popPose();
    }
}
