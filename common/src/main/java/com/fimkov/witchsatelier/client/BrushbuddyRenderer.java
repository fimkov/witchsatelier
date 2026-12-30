package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.model.BrushbuddyModel;
import com.fimkov.witchsatelier.entity.BrushbuddyEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;

/** Draws the {@link BrushbuddyEntity}: its coat, and the ink on the end of its tail in the ink's own colour while there is some. */
public final class BrushbuddyRenderer extends MobRenderer<BrushbuddyEntity, BrushbuddyModel> {
    static final ResourceLocation[] COATS = new ResourceLocation[BrushbuddyEntity.Coat.values().length];
    static final ResourceLocation INK = texture("ink");

    static {
        for (var c : BrushbuddyEntity.Coat.values()) COATS[c.ordinal()] = texture(c.id);
    }

    static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "textures/entity/brushbuddy/" + name + ".png");
    }

    public BrushbuddyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new BrushbuddyModel(ctx.bakeLayer(BrushbuddyModel.LAYER)), 0.26f);
        addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light, BrushbuddyEntity e, float swing, float amount,
                               float partial, float age, float yaw, float pitch) {
                if (!e.isInvisible()) ink(getParentModel(), pose, buffers, light, LivingEntityRenderer.getOverlayCoords(e, 0), e.ink());
            }
        });
    }

    static void ink(BrushbuddyModel model, PoseStack pose, MultiBufferSource buffers, int light, int overlay, int ink) {
        if (ink >>> 24 == 0) return;
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(INK)), light, overlay, ink);
    }

    @Override
    public void render(BrushbuddyEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        getModel().furry(entityRenderDispatcher.distanceToSqr(e) < 14 * 14);
        super.render(e, yaw, partial, pose, buffers, light);
    }

    /** The tail reaches further than the body it is told by. */
    @Override
    public boolean shouldRender(BrushbuddyEntity e, net.minecraft.client.renderer.culling.Frustum view, double x, double y, double z) {
        return super.shouldRender(e, view, x, y, z) || e.shouldRender(x, y, z) && view.isVisible(e.getBoundingBoxForCulling().inflate(1.5));
    }

    @Override
    protected void scale(BrushbuddyEntity e, PoseStack pose, float partial) {
        float s = BrushbuddyModel.SCALE * (e.isBaby() ? BrushbuddyModel.YOUNG : 1);
        pose.scale(s, s, s);
    }

    @Override
    protected float getShadowRadius(BrushbuddyEntity e) {
        return super.getShadowRadius(e) * (e.isBaby() ? BrushbuddyModel.YOUNG : 1);
    }

    @Override
    public ResourceLocation getTextureLocation(BrushbuddyEntity e) {
        return COATS[e.coat().ordinal()];
    }
}
