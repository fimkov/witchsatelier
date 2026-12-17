package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.item.PenLook;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Draws an ink pen made at the pen-maker's table with its own look (see {@link PenGeometry}). */
public final class CustomPenRenderer extends BlockEntityWithoutLevelRenderer {
    public CustomPenRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        PenLook look = stack.get(ModComponents.PEN_LOOK.get());
        if (look == null) return;
        var nib = InkPenItem.loaded(stack);
        int ink = nib == null ? 0xFF3A3A44 : ClientSetup.nibTint(nib.type());
        PenGeometry.pen(look, ps, buffers, light, overlay, ink);
    }
}
