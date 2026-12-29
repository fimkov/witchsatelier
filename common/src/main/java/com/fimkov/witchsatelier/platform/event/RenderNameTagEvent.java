package com.fimkov.witchsatelier.platform.event;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;

public final class RenderNameTagEvent {
    private final Entity entity;
    private final PoseStack poseStack;
    private final MultiBufferSource multiBufferSource;
    private final int packedLight;
    private final float partialTick;

    public RenderNameTagEvent(Entity entity, PoseStack poseStack, MultiBufferSource multiBufferSource, int packedLight, float partialTick) {
        this.entity = entity;
        this.poseStack = poseStack;
        this.multiBufferSource = multiBufferSource;
        this.packedLight = packedLight;
        this.partialTick = partialTick;
    }

    public Entity getEntity() { return entity; }

    public PoseStack getPoseStack() { return poseStack; }

    public MultiBufferSource getMultiBufferSource() { return multiBufferSource; }

    public int getPackedLight() { return packedLight; }

    public float getPartialTick() { return partialTick; }
}
