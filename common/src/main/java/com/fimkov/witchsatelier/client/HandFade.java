package com.fimkov.witchsatelier.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * The drawing arm made see-through towards the pen, so the ink under the hand can be read, while the sleeve stays nearly
 * solid and it is still plainly an arm that draws.
 */
final class HandFade {
    private HandFade() {}

    /** How solid the hand and the elbow are at the most see-through. */
    private static final float HAND = 0.26f, ELBOW = 0.9f;
    /** From the wrist, in blocks, where the fading starts, and how far up the arm it ends. */
    private static final float WRIST = 0.08f, REACH = 0.5f;

    /**
     * Buffers for an arm drawn in the space {@code hand} is given in.
     *
     * @param fade  0 a solid arm, 1 one as see-through as it gets
     * @param solid how solid the whole arm is by the player's own setting, 0 to 1
     */
    static MultiBufferSource over(MultiBufferSource buffers, AbstractClientPlayer p, Vector3f hand, float fade, float solid) {
        if (fade < 0.004f && solid > 0.996f) return buffers;
        float atHand = Mth.lerp(fade, 1, HAND) * solid, atElbow = Mth.lerp(fade, 1, ELBOW) * solid;
        ResourceLocation skin = p.getSkin().texture();
        // the bare arm's own type knows no transparency; any other (a sleeve's, or one of another mod's model) stays as it is
        RenderType plain = RenderType.entitySolid(skin), clear = RenderType.entityTranslucentCull(skin);
        return type -> new Faded(buffers.getBuffer(type == plain ? clear : type), new Vector3f(hand), atHand, atElbow);
    }

    private static final class Faded implements VertexConsumer {
        private final VertexConsumer to;
        private final Vector3f hand;
        private final float atHand, atElbow;
        private float alpha = 1;

        Faded(VertexConsumer to, Vector3f hand, float atHand, float atElbow) {
            this.to = to;
            this.hand = hand;
            this.atHand = atHand;
            this.atElbow = atElbow;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            alpha = Mth.lerp(Mth.clamp((hand.distance(x, y, z) - WRIST) / REACH, 0, 1), atHand, atElbow);
            to.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            to.setColor(r, g, b, Math.round(a * alpha));
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            to.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            to.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            to.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            to.setNormal(x, y, z);
            return this;
        }
    }
}
