package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphStamp;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.network.Payloads;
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
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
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
        mc.gui.setOverlayMessage(Component.translatable("message.witchsatelier.stamp_ready", GlyphPicker.name(r),
                ClientKeys.GLYPH_PICKER.getTranslatedKeyMessage()), false);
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
        return new Aim(plane, plane.toUV(bh.getLocation()), TraceGuide.upAngle(plane, mc.player.getLookAngle()));
    }

    static void render(VertexConsumer vc, Matrix4f pose, Vec3 cam, float inkWidth) {
        GlyphLibrary.Recipe r = active();
        Aim aim = r == null ? null : aim();
        if (aim == null) return;
        float pulse = 0.75f + 0.25f * (float) Math.sin(Util.getMillis() / 400.0);
        int ink = ClientDrawing.currentInk().color & 0xFFFFFF;
        int argb = ((int) (0x90 * pulse) << 24) | ink;
        float w = inkWidth * BrushSize.width() / 100f;
        for (float[] st : GlyphStamp.placed(r, 0, 0, GlyphPicker.blockScale, aim.turn)) {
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

    static void onScroll(InputEvent.MouseScrollingEvent e) {
        if (active() == null || e.getScrollDeltaY() == 0) return;
        GlyphPicker.sizeBlock(e.getScrollDeltaY());
        e.setCanceled(true);
    }

    /** The use key with a glyph on the pen stamps it where the player looks, and starts no stroke. */
    static void onInteract(InputEvent.InteractionKeyMappingTriggered e) {
        GlyphLibrary.Recipe r = active();
        if (r == null || !e.isUseItem()) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        Aim aim = aim();
        // a held key repeats: one stamp a press
        long now = Util.getMillis();
        if (aim == null || now - lastStamp < 300) return;
        lastStamp = now;
        PacketDistributor.sendToServer(new Payloads.StampBlock(aim.plane, aim.at.x(), aim.at.y(), (float) aim.turn,
                GlyphPicker.blockScale, r.name(), BrushSize.width()));
        Minecraft.getInstance().player.swing(e.getHand());
        Minecraft.getInstance().player.playNotifySound(SoundEvents.BOOK_PUT, SoundSource.PLAYERS, 0.6f, 1.2f);
    }
}
