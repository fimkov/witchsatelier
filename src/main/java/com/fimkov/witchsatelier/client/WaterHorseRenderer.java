package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.WaterHorseEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.AbstractHorseRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws the Water Horse see-through, back faces culled (so its far side never shows through and nothing z-fights), from a
 * flipbook of 32 frames in which the water runs back along the body, down the legs into the foam at the hooves and out
 * along mane and tail. It keeps a little light of its own, so it does not go dark at night or in a cave.
 */
public class WaterHorseRenderer extends AbstractHorseRenderer<WaterHorseEntity, WaterHorseModel> {
    static final int FRAMES = 32, TICKS_PER_FRAME = 2;
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[FRAMES];

    static {
        for (int i = 0; i < FRAMES; i++)
            TEXTURES[i] = ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, String.format("textures/entity/water_horse/flow_%02d.png", i));
    }

    public WaterHorseRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new WaterHorseModel(ctx.bakeLayer(WaterHorseModel.LAYER)), 1.1f);
    }

    @Override
    public ResourceLocation getTextureLocation(WaterHorseEntity entity) {
        return TEXTURES[Math.floorMod(entity.tickCount / TICKS_PER_FRAME + entity.getId() * 5, FRAMES)];
    }

    @Override
    protected RenderType getRenderType(WaterHorseEntity entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        if (!bodyVisible && !translucent) return glowing ? RenderType.outline(getTextureLocation(entity)) : null;
        return RenderType.entityTranslucentCull(getTextureLocation(entity));
    }

    @Override
    protected int getBlockLightLevel(WaterHorseEntity entity, BlockPos pos) {
        return Math.max(6, super.getBlockLightLevel(entity, pos));
    }
}
