package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphStamp;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.platform.event.InputEvent;
import com.fimkov.witchsatelier.platform.event.RenderGuiEvent;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * The creative glyph stamp on the world: with a glyph picked (see {@link GlyphPicker}) and a pen in hand, the glyph shows
 * faintly where the player looks, upright as the tracing guide stands, the wheel sizes it and the use key stamps it.
 * The picker's key puts it away again.
 */
public final class BlockStamp {
    private BlockStamp() {}

    /** The glyph on the pen, while a pen is in hand in creative mode. */
    static GlyphLibrary.Recipe active() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || Minecraft.getInstance().screen != null) return null;
        GlyphLibrary.Recipe r = GlyphPicker.chosen();
        return r != null && penInHand(p) ? r : null;
    }

    static boolean penInHand(LocalPlayer p) {
        return InkPenItem.drawingPen(p.getMainHandItem()) || InkPenItem.drawingPen(p.getOffhandItem());
    }

    /** A glyph was just picked: say how it is stamped. */
    static void armed() {
        Minecraft mc = Minecraft.getInstance();
        GlyphLibrary.Recipe r = GlyphPicker.chosen();
        if (r == null) return;
        // the tool strip at the bottom of the screen says how it is worked (see renderBar)
        mc.player.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.4f, 1.3f);
    }

    /** The picker's key: opens the picker with a pen in hand, or puts the glyph on the pen away. */
    static void key() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.screen != null || !GlyphPicker.available()) return;
        if (active() != null) {
            GlyphPicker.disarm();
            p.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.5f, 1.0f);
            return;
        }
        if (penInHand(p)) mc.setScreen(new GlyphPickerScreen());
    }

    private record Aim(SurfacePlane plane, Pt at, double turn) {}

    private static Aim aim() {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.hitResult instanceof BlockHitResult bh) || bh.getType() != HitResult.Type.BLOCK || mc.player == null) return null;
        SurfacePlane plane = SurfacePlane.of(bh.getBlockPos(), bh.getDirection());
        // on a ship the block is kept in its plot: turn the look into the plot's frame so "up" matches the ship
        Vec3 look = mc.player.getLookAngle();
        var toPlot = com.fimkov.witchsatelier.compat.Ships.toPlot(mc.level, bh.getBlockPos(), 1f, true);
        if (toPlot != null) look = toPlot.apply(look);
        return new Aim(plane, plane.toUV(bh.getLocation()), TraceGuide.upAngle(plane, look) + GlyphPicker.blockTurn);
    }

    static void render(VertexConsumer vc, Matrix4f pose, Vec3 cam, float inkWidth) {
        GlyphLibrary.Recipe r = active();
        Aim aim = r == null ? null : aim();
        if (aim == null) return;
        float pulse = 0.75f + 0.25f * (float) Math.sin(Util.getMillis() / 400.0);
        int ink = ClientDrawing.currentInk().color & 0xFFFFFF;
        int argb = ((int) (0x90 * pulse) << 24) | ink;
        float w = inkWidth * BrushSize.width() / 100f;
        for (float[] st : GlyphStamp.placed(r, 0, 0, GlyphPicker.blockScale, aim.turn, GlyphPicker.leaveOpen)) {
            int n = st.length / 2;
            double[] uv = new double[n * 2];
            for (int i = 0; i < n; i++) {
                uv[i * 2] = aim.at.x() + st[i * 2];
                uv[i * 2 + 1] = aim.at.y() + st[i * 2 + 1];
            }
            GlyphRenderer.drawStroke(vc, pose, cam, aim.plane, uv, n, w, argb, 0.0014);
        }
    }

    private static long lastStamp;
    private static final HintBar BAR = new HintBar();

    static {
        BAR.bottom = 30;
    }

    /** The tool strip at the bottom of the screen while a glyph is on the pen: the glyph, its name and the keys. */
    static void renderBar(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        GlyphLibrary.Recipe r = active();
        var g = e.getGuiGraphics();
        bar(BAR, g, g.guiWidth(), g.guiHeight(), r, false);
    }

    /** The stamp's strip, for the world ({@code page} false) or a page. */
    static void bar(HintBar bar, net.minecraft.client.gui.GuiGraphics g, int w, int h, GlyphLibrary.Recipe r, boolean page) {
        Minecraft mc = Minecraft.getInstance();
        java.util.List<HintBar.Hint> hints = java.util.List.of(
                new HintBar.Hint(HintBar.key(page ? "lmb" : "rmb"), Component.translatable("hint.witchsatelier.stamp.stamp")),
                new HintBar.Hint(HintBar.key("scroll"), Component.translatable("hint.witchsatelier.stamp.size")),
                new HintBar.Hint(HintBar.key("ctrl_scroll"), Component.translatable("hint.witchsatelier.stamp.rotate")),
                new HintBar.Hint(HintBar.key("mmb"), Component.translatable(GlyphPicker.leaveOpen
                        ? "hint.witchsatelier.stamp.close_ring" : "hint.witchsatelier.stamp.open_ring")),
                new HintBar.Hint(page ? HintBar.key("rmb") : ClientKeys.GLYPH_PICKER.getTranslatedKeyMessage().getString(),
                        Component.translatable("hint.witchsatelier.stamp.put_away")));
        Component title = r == null ? Component.empty() : GlyphPicker.name(r);
        boolean forbidden = r != null && GlyphPicker.forbidden(r);
        bar.render(g, mc.font, w, h, r != null, title, hints, (gg, at) -> {
            if (r == null) return;
            var m = gg.pose().last().pose();
            float turn = page ? GlyphPicker.pageTurn : GlyphPicker.blockTurn;
            float[][] strokes = GlyphPicker.strokes(r);
            float c = (float) Math.cos(turn), s = (float) Math.sin(turn);
            float[][] turned = new float[strokes.length][];
            for (int i = 0; i < strokes.length; i++) {
                float[] p = strokes[i], q = new float[p.length];
                for (int j = 0; j + 1 < p.length; j += 2) {
                    q[j] = p[j] * c - p[j + 1] * s;
                    q[j + 1] = p[j] * s + p[j + 1] * c;
                }
                turned[i] = q;
            }
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            GlyphPicker.thin(gg.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui()), m, turned, at[0], at[1], 11f / 0.88f, 0.9f,
                    forbidden ? GlyphPicker.BLOOD : GlyphPicker.INK);
            gg.flush();
        });
    }

    static void onScroll(InputEvent.MouseScrollingEvent e) {
        if (active() == null || e.getScrollDeltaY() == 0) return;
        if (net.minecraft.client.gui.screens.Screen.hasControlDown()) GlyphPicker.blockTurn = GlyphPicker.turned(GlyphPicker.blockTurn, e.getScrollDeltaY());
        else GlyphPicker.sizeBlock(e.getScrollDeltaY());
        e.setCanceled(true);
    }

    /** The use key with a glyph on the pen stamps it where the player looks, and starts no stroke. */
    static void onInteract(InputEvent.InteractionKeyMappingTriggered e) {
        GlyphLibrary.Recipe r = active();
        if (r == null) return;
        if (e.isPickBlock()) {
            e.setCanceled(true);
            e.setSwingHand(false);
            GlyphPicker.toggleOpen();
            return;
        }
        if (!e.isUseItem()) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        Aim aim = aim();
        // a held key repeats: one stamp a press
        long now = Util.getMillis();
        if (aim == null || now - lastStamp < 300) return;
        lastStamp = now;
        Net.toServer(new Payloads.StampBlock(aim.plane, aim.at.x(), aim.at.y(), (float) aim.turn,
                GlyphPicker.blockScale, r.name(), BrushSize.width(), GlyphPicker.leaveOpen));
        Minecraft.getInstance().player.swing(e.getHand());
        Minecraft.getInstance().player.playNotifySound(SoundEvents.BOOK_PUT, SoundSource.PLAYERS, 0.6f, 1.2f);
    }
}
