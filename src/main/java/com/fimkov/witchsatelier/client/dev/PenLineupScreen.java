package com.fimkov.witchsatelier.client.dev;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * For the visual check only: pens side by side, each drawn through the item renderer exactly as a held pen is (the
 * common ink pen by its own model, made pens by theirs). {@code rows} angles one above another make a turntable sheet;
 * one row turning makes a turntable film.
 */
final class PenLineupScreen extends Screen {
    private final List<ItemStack> pens;
    private final List<Component> names;
    private final float[] yaws;
    private final boolean spin;

    PenLineupScreen(List<ItemStack> pens, List<Component> names, float[] yaws, boolean spin) {
        super(Component.empty());
        this.pens = pens;
        this.names = names;
        this.yaws = yaws;
        this.spin = spin;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fillGradient(0, 0, width, height, 0xFF2A1E15, 0xFF140E09);
        int n = pens.size(), rows = yaws.length;
        float colW = width / (float) n, top = 10, bottom = height - 16;
        float rowH = (bottom - top) / rows;
        float size = Math.min(rowH * 0.84f, colW * 2.2f);
        float t = Util.getMillis() / 1000f;
        Lighting.setupForEntityInInventory();
        for (int r = 0; r < rows; r++) {
            for (int i = 0; i < n; i++) {
                PoseStack ps = g.pose();
                ps.pushPose();
                ps.translate(colW * (i + 0.5f), top + rowH * (r + 0.5f), 150);
                ps.scale(size, -size, size);
                ps.mulPose(Axis.XP.rotationDegrees(12));
                ps.mulPose(Axis.YP.rotationDegrees(yaws[r] + (spin ? t * 40 : 0)));
                // stood up a little off upright, as a pen leans in a holder
                ps.mulPose(Axis.ZP.rotationDegrees(-8));
                ps.translate(0, 0.03f, 0);
                Minecraft.getInstance().getItemRenderer().renderStatic(pens.get(i), ItemDisplayContext.NONE, 0xF000F0, OverlayTexture.NO_OVERLAY,
                        ps, g.bufferSource(), Minecraft.getInstance().level, 0);
                ps.popPose();
            }
            g.flush();
        }
        Lighting.setupFor3DItems();
        for (int i = 0; i < n; i++) {
            Component name = names.get(i);
            g.drawString(font, name, Math.max(2, Math.round(colW * (i + 0.5f) - font.width(name) / 2f)), height - 12, i == 0 ? 0xFFD9B46A : 0xFFB8A588, false);
        }
    }
}
