package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.fx.SpellFxClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * The heel seal's pushes under the crosshair while she soars: three small green marks, filled when a push is ready,
 * filling from the bottom while it comes back. Shown only while one is spent or filling, and a moment after.
 */
public final class PushCharges {
    private PushCharges() {}

    private static float shown;

    public static void registerLayer(RegisterGuiLayersEvent e) {
        e.registerAbove(VanillaGuiLayers.CROSSHAIR, ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "push_charges"), PushCharges::render);
    }

    private static void render(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        boolean on = p != null && SpellFxClient.soaring(p) && !SpellFxClient.soarHover(p) && !mc.options.hideGui
                && (SoaringClient.charges() < 3 || SoaringClient.sinceSpent() < 50);
        // eases in and out rather than popping
        shown = Mth.clamp(shown + (on ? 0.15f : -0.08f), 0, 1);
        if (shown <= 0) return;
        float c = SoaringClient.charges();
        int cx = g.guiWidth() / 2, y = g.guiHeight() / 2 + 10;
        int a = (int) (shown * 255) << 24;
        for (int i = 0; i < 3; i++) {
            int x = cx - 10 + i * 8;
            float fill = Mth.clamp(c - i, 0, 1);
            g.fill(x - 1, y - 1, x + 5, y + 5, a | 0x1F4D42);
            g.fill(x, y, x + 4, y + 4, (int) (shown * 120) << 24 | 0x0E2620);
            int fh = Math.round(fill * 4);
            if (fh > 0) g.fill(x, y + 4 - fh, x + 4, y + 4, a | (fill >= 1 ? 0x7CFF6E : 0x3FB98A));
        }
    }
}
