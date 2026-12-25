package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.model.QuillkitModel;
import com.fimkov.witchsatelier.entity.QuillkitEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;

/** Draws the {@link QuillkitEntity}: its coat, and the ink on its feather in the ink's own colour while there is some. */
public final class QuillkitRenderer extends MobRenderer<QuillkitEntity, QuillkitModel> {
    static final ResourceLocation[] COATS = new ResourceLocation[QuillkitEntity.Coat.values().length];
    static final ResourceLocation INK = texture("ink");

    static {
        for (var c : QuillkitEntity.Coat.values()) COATS[c.ordinal()] = texture(c.id);
    }

    static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/quillkit/" + name + ".png");
    }

    public QuillkitRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new QuillkitModel(ctx.bakeLayer(QuillkitModel.LAYER)), 0.26f);
        addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light, QuillkitEntity e, float swing, float amount,
                               float partial, float age, float yaw, float pitch) {
                if (!e.isInvisible()) ink(getParentModel(), pose, buffers, light, LivingEntityRenderer.getOverlayCoords(e, 0), e.ink());
            }
        });
    }

    static void ink(QuillkitModel model, PoseStack pose, MultiBufferSource buffers, int light, int overlay, int ink) {
        if (ink >>> 24 == 0) return;
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucentCull(INK)), light, overlay, ink);
    }

    @Override
    protected void scale(QuillkitEntity e, PoseStack pose, float partial) {
        float s = QuillkitModel.SCALE * (e.isBaby() ? 0.55f : 1);
        pose.scale(s, s, s);
    }

    @Override
    protected float getShadowRadius(QuillkitEntity e) {
        return super.getShadowRadius(e) * (e.isBaby() ? 0.55f : 1);
    }

    @Override
    public ResourceLocation getTextureLocation(QuillkitEntity e) {
        return COATS[e.coat().ordinal()];
    }
}
