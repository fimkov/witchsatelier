package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModParticles;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * The marks in a closed ring that could not be read: their ink tries to catch, once, like a damp wick, goes out grey and
 * gives off a little dull smoke along its own lines, then is plain ink again. Nothing says what the marks were taken for.
 */
public final class UnreadSmoke {
    private UnreadSmoke() {}

    /** Ticks: the ink catches, has gone grey, and is itself again. */
    private static final float CATCH = 4, ASH = 11, DONE = 34;
    /** When the smoke starts and stops. */
    private static final int SMOKE_FROM = 4, SMOKE_TO = 22;
    private static final int EMBER = 0xE89A52, GREY = 0x8F8B96, SMOKE = 0xFF9C96A6;

    /** Stroke id to the tick of its flicker. */
    private static final Map<Long, Integer> BURNING = new HashMap<>();

    static void start(long[] ids, int delay) {
        // a line drawn in several pieces is read once a piece: what already smokes is not started again
        for (long id : ids) BURNING.putIfAbsent(id, -delay);
    }

    static void clear() {
        BURNING.clear();
    }

    /** Whether the viewer sees this ink at all: invisible ink is only its author's, at work. */
    private static boolean seenByViewer(InkStroke s) {
        var me = Minecraft.getInstance().player;
        return me != null && (!s.ink().invisible || s.author().equals(me.getUUID()) && InkPenItem.showsHiddenInk(me));
    }

    static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (BURNING.isEmpty() || mc.level == null || mc.isPaused()) return;
        for (Iterator<Map.Entry<Long, Integer>> it = BURNING.entrySet().iterator(); it.hasNext(); ) {
            var b = it.next();
            ClientGlyphs.Entry en = ClientGlyphs.INSTANCE.get(b.getKey());
            int t = b.getValue() + 1;
            if (en == null || t > DONE) {
                it.remove();
                continue;
            }
            b.setValue(t);
            if (t < SMOKE_FROM || t > SMOKE_TO || !seenByViewer(en.stroke())) continue;
            // more from a longer mark, thinning out as it goes
            var rnd = mc.level.random;
            double thin = 1 - (double) (t - SMOKE_FROM) / (SMOKE_TO - SMOKE_FROM);
            double want = Mth.clamp(en.stroke().length() * 0.4, 0.4, 1.0) * (0.35 + thin);
            for (; want > 0; want--) {
                if (want < 1 && rnd.nextDouble() > want) break;
                int i = rnd.nextInt(en.stroke().size());
                Vec3 at = GlyphRenderer.seen(en.plane(), en.abs()[i * 2], en.abs()[i * 2 + 1], 0.05);
                mc.level.addParticle(Drawn.only(ModParticles.CEL_PUFF, SMOKE, 0.6f + rnd.nextFloat() * 0.3f), at.x, at.y, at.z,
                        (rnd.nextDouble() - 0.5) * 0.008, 0.018 + rnd.nextDouble() * 0.012, (rnd.nextDouble() - 0.5) * 0.008);
            }
        }
    }

    static void render(VertexConsumer vc, Matrix4f pose, Vec3 cam, double time) {
        if (BURNING.isEmpty()) return;
        float pt = (float) (time - Math.floor(time));
        for (var b : BURNING.entrySet()) {
            ClientGlyphs.Entry en = ClientGlyphs.INSTANCE.get(b.getKey());
            if (en == null || !seenByViewer(en.stroke())) continue;
            float t = b.getValue() + pt;
            if (t < 0) continue;
            float w = GlyphRenderer.inkWidth(en.stroke().width());
            float ember = t < CATCH ? smooth(t / CATCH) : 1 - smooth((t - CATCH) / (ASH - CATCH));
            float grey = t < CATCH ? 0 : t < ASH ? smooth((t - CATCH) / (ASH - CATCH)) : 1 - smooth((t - ASH) / (DONE - ASH));
            int n = en.stroke().size();
            line(vc, pose, cam, en, n, w * 3f, EMBER, 0.28f * ember, 0.0016);
            line(vc, pose, cam, en, n, w, GREY, 0.85f * grey, 0.0044);
            line(vc, pose, cam, en, n, w, EMBER, 0.9f * ember, 0.0046);
        }
    }

    private static void line(VertexConsumer vc, Matrix4f pose, Vec3 cam, ClientGlyphs.Entry en, int n, float w, int rgb, float a, double offset) {
        if (a > 0.01f) GlyphRenderer.drawStroke(vc, pose, cam, en.plane(), en.abs(), n, w, (int) (a * 255) << 24 | rgb, offset);
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }
}
