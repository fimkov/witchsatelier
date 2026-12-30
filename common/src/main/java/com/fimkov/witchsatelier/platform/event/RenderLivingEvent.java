package com.fimkov.witchsatelier.platform.event;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;

public final class RenderLivingEvent {
    private RenderLivingEvent() {}

    public static final class Pre extends CancellableEvent {
        private final LivingEntity entity;
        private final LivingEntityRenderer<?, ?> renderer;
        private final float partialTick;
        private final PoseStack poseStack;
        private final MultiBufferSource multiBufferSource;
        private final int packedLight;

        public Pre(LivingEntity entity, LivingEntityRenderer<?, ?> renderer, float partialTick, PoseStack poseStack, MultiBufferSource multiBufferSource, int packedLight) {
            this.entity = entity;
            this.renderer = renderer;
            this.partialTick = partialTick;
            this.poseStack = poseStack;
            this.multiBufferSource = multiBufferSource;
            this.packedLight = packedLight;
        }

        public LivingEntity getEntity() { return entity; }

        public LivingEntityRenderer<?, ?> getRenderer() { return renderer; }

        public float getPartialTick() { return partialTick; }

        public PoseStack getPoseStack() { return poseStack; }

        public MultiBufferSource getMultiBufferSource() { return multiBufferSource; }

        public int getPackedLight() { return packedLight; }
    }

    public static final class Post {
        private final LivingEntity entity;
        private final LivingEntityRenderer<?, ?> renderer;
        private final float partialTick;
        private final PoseStack poseStack;
        private final MultiBufferSource multiBufferSource;
        private final int packedLight;

        public Post(LivingEntity entity, LivingEntityRenderer<?, ?> renderer, float partialTick, PoseStack poseStack, MultiBufferSource multiBufferSource, int packedLight) {
            this.entity = entity;
            this.renderer = renderer;
            this.partialTick = partialTick;
            this.poseStack = poseStack;
            this.multiBufferSource = multiBufferSource;
            this.packedLight = packedLight;
        }

        public LivingEntity getEntity() { return entity; }

        public LivingEntityRenderer<?, ?> getRenderer() { return renderer; }

        public float getPartialTick() { return partialTick; }

        public PoseStack getPoseStack() { return poseStack; }

        public MultiBufferSource getMultiBufferSource() { return multiBufferSource; }

        public int getPackedLight() { return packedLight; }
    }
}
