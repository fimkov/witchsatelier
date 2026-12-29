package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.block.InkwellBlock;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.item.PenLook;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Draws an ink pen made at the pen-maker's table with its own look (see {@link PenGeometry}). */
public final class CustomPenRenderer extends BlockEntityWithoutLevelRenderer {
    public CustomPenRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        PenLook look = stack.get(ModComponents.PEN_LOOK.get());
        boolean capped = InkPenItem.inkAttached(stack);
        if (look == null && capped) look = PenLook.STRANGERS;
        if (look == null) return;
        var nib = InkPenItem.loaded(stack);
        int ink = nib == null ? 0xFF3A3A44 : ClientSetup.nibTint(nib.type());
        PenGeometry.pen(look, ps, buffers, light, overlay, ink);
        if (capped) vial(ps, buffers, light, overlay);
    }

    /** The vial of ink on the pen's flared end: the very one that comes off, sunk a little into the cup. */
    private static void vial(PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        var full = ModBlocks.INK_VIAL.get().defaultBlockState().setValue(InkwellBlock.FILL, 3);
        var blocks = Minecraft.getInstance().getBlockRenderer();
        int ink = ClientSetup.inkGlow(InkType.CONJURING);
        ps.pushPose();
        ps.translate(0.5f, (PenGeometry.BODY_TO - VIAL_SUNK) / 16, 0.5f);
        ps.scale(VIAL, VIAL, VIAL);
        ps.translate(-0.5f, 0, -0.5f);
        blocks.getModelRenderer().renderModel(ps.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), full, blocks.getBlockModel(full),
                (ink >> 16 & 255) / 255f, (ink >> 8 & 255) / 255f, (ink & 255) / 255f, light, overlay, ModelData.EMPTY, null);
        ps.popPose();
    }

    /** The vial's size on the pen by its size set down, and how deep it sits in the pen, in pixels. */
    private static final float VIAL = 1 / 1.8f, VIAL_SUNK = 0.5f;
}
