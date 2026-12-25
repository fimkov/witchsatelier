package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.block.InkVialBlock;
import com.fimkov.witchsatelier.block.InkwellBlock;
import com.fimkov.witchsatelier.block.InkwellBlockEntity;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.item.InkwellItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/** Draws the {@link InkVialBlock ink vial}, set down or carried: the ball off the Stranger's pen (see {@link InkBall}). */
public final class InkVialRenderer implements BlockEntityRenderer<InkwellBlockEntity> {
    public InkVialRenderer(BlockEntityRendererProvider.Context ctx) {}

    private static final float[] FILL = {0, 0.36f, 0.66f, 1};

    static int tint(InkType t) {
        return t == InkType.CONJURING ? 0 : ClientSetup.inkGlow(t);
    }

    @Override
    public void render(InkwellBlockEntity be, float partial, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        var s = be.getBlockState();
        if (!(s.getBlock() instanceof InkVialBlock)) return;
        InkBall.draw(ps, buffers, 8, InkVialBlock.SIZE / 2, 8, InkVialBlock.SIZE, tint(s.getValue(InkwellBlock.INK)), FILL[s.getValue(InkwellBlock.FILL)], false, true, light, overlay);
    }

    public static final IClientItemExtensions ITEM = new IClientItemExtensions() {
        private BlockEntityWithoutLevelRenderer renderer;

        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (renderer == null) renderer = new BlockEntityWithoutLevelRenderer(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels()) {
                @Override
                public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
                    var c = InkwellItem.contents(stack);
                    InkBall.draw(ps, buffers, 8, 8, 8, InkVialBlock.SIZE, c == null ? 0 : tint(c.type()), FILL[InkwellItem.fillLevel(stack)],
                            ctx == ItemDisplayContext.GUI, false, light, overlay);
                }
            };
            return renderer;
        }
    };
}
