package com.fimkov.witchsatelier.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * The Vapor Bubble wherever it is not in a player's hands (those draw it themselves, see {@link VaporBubble}): the two
 * saucers shut face to face as one flat round case.
 */
public final class VaporBubbleRenderer extends BlockEntityWithoutLevelRenderer {
    public VaporBubbleRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        VaporBubble.model(VaporBubble.CLOSED, stack, ps, buffers, light, false);
    }
}
