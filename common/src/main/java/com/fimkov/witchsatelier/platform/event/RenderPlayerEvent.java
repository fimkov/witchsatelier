package com.fimkov.witchsatelier.platform.event;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.player.Player;

public final class RenderPlayerEvent {
    private RenderPlayerEvent() {}

    public static final class Pre extends CancellableEvent {
        private final Player entity;
        private final PlayerRenderer renderer;
        private final float partialTick;
        private final PoseStack poseStack;
        private final MultiBufferSource multiBufferSource;
        private final int packedLight;

        public Pre(Player entity, PlayerRenderer renderer, float partialTick, PoseStack poseStack, MultiBufferSource multiBufferSource, int packedLight) {
            this.entity = entity;
            this.renderer = renderer;
            this.partialTick = partialTick;
            this.poseStack = poseStack;
            this.multiBufferSource = multiBufferSource;
            this.packedLight = packedLight;
        }

        public Player getEntity() { return entity; }

        public PlayerRenderer getRenderer() { return renderer; }

        public float getPartialTick() { return partialTick; }

        public PoseStack getPoseStack() { return poseStack; }

        public MultiBufferSource getMultiBufferSource() { return multiBufferSource; }

        public int getPackedLight() { return packedLight; }
    }

    public static final class Post {
        private final Player entity;
        private final PlayerRenderer renderer;
        private final float partialTick;
        private final PoseStack poseStack;
        private final MultiBufferSource multiBufferSource;
        private final int packedLight;

        public Post(Player entity, PlayerRenderer renderer, float partialTick, PoseStack poseStack, MultiBufferSource multiBufferSource, int packedLight) {
            this.entity = entity;
            this.renderer = renderer;
            this.partialTick = partialTick;
            this.poseStack = poseStack;
            this.multiBufferSource = multiBufferSource;
            this.packedLight = packedLight;
        }

        public Player getEntity() { return entity; }

        public PlayerRenderer getRenderer() { return renderer; }

        public float getPartialTick() { return partialTick; }

        public PoseStack getPoseStack() { return poseStack; }

        public MultiBufferSource getMultiBufferSource() { return multiBufferSource; }

        public int getPackedLight() { return packedLight; }
    }
}
