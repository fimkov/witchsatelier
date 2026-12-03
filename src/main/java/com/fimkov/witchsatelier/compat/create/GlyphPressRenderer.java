package com.fimkov.witchsatelier.compat.create;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import com.simibubi.create.content.kinetics.press.PressingBehaviour;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

/**
 * Draws the turning shaft, the head moving down when it stamps, and the template plate fixed under the head. The
 * press has no Flywheel visual, so this always draws it, whichever backend is on.
 */
public class GlyphPressRenderer extends KineticBlockEntityRenderer<GlyphPressBlockEntity> {
    public GlyphPressRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public boolean shouldRenderOffScreen(GlyphPressBlockEntity be) {
        return true;
    }

    @Override
    protected void renderSafe(GlyphPressBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer,
                              int light, int overlay) {
        BlockState shaft = shaft(getRotationAxisOf(be));
        renderRotatingBuffer(be, CachedBuffers.block(KINETIC_BLOCK, shaft), ms, buffer.getBuffer(getRenderType(be, shaft)), light);

        BlockState state = be.getBlockState();
        PressingBehaviour pressing = be.pressing;
        float drop = pressing == null ? 0 : pressing.getRenderedHeadOffset(partialTicks) * pressing.mode.headOffset;
        Direction facing = state.getValue(HORIZONTAL_FACING);
        CachedBuffers.partialFacing(GlyphPressClient.HEAD, state, facing)
                .translate(0, -drop, 0)
                .light(light)
                .renderInto(ms, buffer.getBuffer(RenderType.solid()));

        ItemStack template = be.template();
        if (template.isEmpty()) return;
        ms.pushPose();
        ms.translate(0.5, -drop - 0.01, 0.5);
        ms.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        ms.mulPose(Axis.XP.rotationDegrees(90));
        ms.scale(0.55f, 0.55f, 0.55f);
        Minecraft.getInstance().getItemRenderer().renderStatic(template, ItemDisplayContext.FIXED, light, overlay, ms, buffer,
                be.getLevel(), 0);
        ms.popPose();
    }
}
