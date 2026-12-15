package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * The knights' rite of forgetting as the taken player sees it. First, as in the manga, the knight's black seal of
 * memory erasure is brought up close before her eyes and its white glyph lights stroke by stroke (about a second and a
 * quarter); then the picture is rubbed out to white like a pencilled page
 * under an eraser, row by row in strokes going back and forth (about a second and a half), stays white for a moment,
 * and comes back softly over another second and a half. A quiet, low chime and the hush of paper go with it.
 * <p>
 * Timed by the clock, not by ticks, so a slow frame rate cannot skip it. Drawn as a GUI layer over the HUD and under
 * the action bar, so the line the server sends with it reads on the white page.
 */
public final class ForgettingFade {
    private ForgettingFade() {}

    static final long SEAL = 1_300_000_000L, IN = 1_500_000_000L, HOLD = 700_000_000L, OUT = 1_500_000_000L;
    private static final ResourceLocation SEAL_BASE = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/misc/memory_seal_base.png"),
            SEAL_GLYPH = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/misc/memory_seal_glyph.png");
    /** Warm paper white. */
    private static final int PAPER = 0xF6F1E4;
    /** Rows of eraser strokes down the screen, and how many times each is gone over. */
    private static final int ROWS = 14, PASSES = 3;
    /** Each row is rubbed for this share of the fade-in, the rows starting one after another down the page. */
    private static final float ROW_SPAN = 0.45f;

    private static long start = -1;

    /** Starts the fade from the next frame on, with its sounds. */
    public static void start() {
        start = System.nanoTime();
        var sounds = Minecraft.getInstance().getSoundManager();
        sounds.play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 0.5f, 0.3f));
        sounds.play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 0.55f, 0.35f));
    }

    public static boolean showing() {
        return start >= 0;
    }

    public static void clear() {
        start = -1;
    }

    public static void registerLayer(RegisterGuiLayersEvent e) {
        e.registerBelow(VanillaGuiLayers.OVERLAY_MESSAGE, ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "forgetting_fade"),
                ForgettingFade::render);
    }

    private static void render(GuiGraphics g, DeltaTracker dt) {
        if (start < 0) return;
        long t = System.nanoTime() - start;
        int w = g.guiWidth(), h = g.guiHeight();
        if (t < SEAL) {
            seal(g, w, h, t / (float) SEAL);
            return;
        }
        t -= SEAL;
        if (t >= IN + HOLD + OUT) {
            start = -1;
            return;
        }
        if (t < IN) rubbing(g, w, h, t / (float) IN);
        else if (t < IN + HOLD) g.fill(0, 0, w, h, paper(1f));
        else g.fill(0, 0, w, h, paper(smooth(1f - (t - IN - HOLD) / (float) OUT)));
    }

    /**
     * The picture being rubbed out, {@code k} from 0 to 1: a thin wash over everything that thickens as it goes, and
     * under it each row's eraser strokes, each pass laying more white along the row from the edge it starts at to
     * where the eraser is now. At 1 every row is fully gone over and the page is white.
     */
    private static void rubbing(GuiGraphics g, int w, int h, float k) {
        g.fill(0, 0, w, h, paper(0.35f * k * k));
        float rowH = h / (float) ROWS;
        for (int row = 0; row < ROWS; row++) {
            float begin = (1f - ROW_SPAN) * row / (ROWS - 1);
            float u = Mth.clamp((k - begin) / ROW_SPAN, 0, 1);
            if (u <= 0) continue;
            float passes = u * PASSES;
            int done = Math.min(PASSES, (int) passes);
            float along = passes - done;
            int y0 = Math.round(row * rowH), y1 = Math.round((row + 1) * rowH);
            // the strokes overlap their neighbours a little and their ends are ragged, as a hand-held eraser's are
            int jag = Math.round(rowH * 0.25f);
            y0 = Math.max(0, y0 - jag);
            y1 = Math.min(h, y1 + jag);
            if (done > 0) g.fill(0, y0, w, y1, paper(done / (float) PASSES));
            if (done >= PASSES) continue;
            float reach = smooth(along) * (w + rowH);
            float ragged = (float) Math.sin(row * 2.3 + done * 1.7) * rowH * 0.6f;
            int x = Math.round(Mth.clamp(reach + ragged, 0, w));
            boolean fromLeft = (row + done) % 2 == 0;
            int color = paper(1f / PASSES);
            if (fromLeft) g.fill(0, y0, x, y1, color);
            else g.fill(w - x, y0, w, y1, color);
        }
    }

    /**
     * The seal coming up before the eyes, {@code k} from 0 to 1: from low at the right, where the knight's hand brings
     * it, it grows to fill the middle of the view, tilting level as it comes; its glyph lights from half way, and at
     * the end a white glow from it runs into the rubbing out.
     */
    private static void seal(GuiGraphics g, int w, int h, float k) {
        float come = smooth(Math.min(1f, k / 0.55f));
        float size = h * (0.35f + 0.75f * come);
        float cx = w * (0.78f - 0.28f * come), cy = h * (0.85f - 0.33f * come);
        int sw = Math.round(size * 256 / 352f), sh = Math.round(size);
        int x = Math.round(cx - sw / 2f), y = Math.round(cy - sh * 0.36f);
        // a shadow over the world as the seal comes close
        g.fill(0, 0, w, h, (Math.round(110 * come) << 24));
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, 0);
        pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(14 * (1 - come)));
        pose.translate(-cx, -cy, 0);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(SEAL_BASE, x, y, sw, sh, 0, 0, 256, 352, 256, 352);
        float lit = Mth.clamp((k - 0.45f) / 0.4f, 0, 1);
        if (lit > 0) {
            g.setColor(1f, 1f, 1f, smooth(lit));
            g.blit(SEAL_GLYPH, x, y, sw, sh, 0, 0, 256, 352, 256, 352);
            g.setColor(1f, 1f, 1f, 1f);
        }
        pose.popPose();
        float glow = Mth.clamp((k - 0.8f) / 0.2f, 0, 1);
        if (glow > 0) g.fill(0, 0, w, h, paper(0.6f * glow * glow));
    }

    private static int paper(float alpha) {
        int a = Math.round(Mth.clamp(alpha, 0, 1) * 255);
        return a << 24 | PAPER;
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }
}
