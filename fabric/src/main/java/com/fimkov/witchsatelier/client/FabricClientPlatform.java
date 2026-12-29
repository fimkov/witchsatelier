package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.InputEvent;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.FastColor;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

public final class FabricClientPlatform implements ClientPlatform {
    @Override
    public BakedModel additionalModel(ResourceLocation id) {
        BakedModel m = Minecraft.getInstance().getModelManager().getModel(id);
        return m != null ? m : Minecraft.getInstance().getModelManager().getMissingModel();
    }

    @Override
    public BakedModel changed(BakedModel base, @Nullable Supplier<List<BakedQuad>> quads, @Nullable ItemOverrides overrides) {
        return new Changed(base, quads, overrides);
    }

    private record Changed(BakedModel base, @Nullable Supplier<List<BakedQuad>> quads, @Nullable ItemOverrides overrides) implements SeparateModel.ByPlace {
        /** As on NeoForge: what has a look of its own there is not changed. */
        @Override
        public BakedModel in(ItemDisplayContext place) { return base instanceof SeparateModel.ByPlace m ? m.in(place) : this; }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
            if (quads == null) return base.getQuads(state, side, random);
            return side != null ? List.of() : quads.get();
        }

        @Override
        public boolean useAmbientOcclusion() { return base.useAmbientOcclusion(); }

        @Override
        public boolean isGui3d() { return base.isGui3d(); }

        @Override
        public boolean usesBlockLight() { return base.usesBlockLight(); }

        @Override
        public boolean isCustomRenderer() { return base.isCustomRenderer(); }

        @Override
        public TextureAtlasSprite getParticleIcon() { return base.getParticleIcon(); }

        @Override
        public ItemTransforms getTransforms() { return base.getTransforms(); }

        @Override
        public ItemOverrides getOverrides() { return overrides != null ? overrides : base.getOverrides(); }
    }

    @Override
    public Iterable<RenderType> layers(BakedModel model, BlockState state, RandomSource random) {
        return List.of(ItemBlockRenderTypes.getChunkRenderType(state));
    }

    @Override
    public List<BakedQuad> quads(BakedModel model, @Nullable BlockState state, @Nullable Direction side, RandomSource random, @Nullable RenderType layer) {
        return model.getQuads(state, side, random);
    }

    @Override
    public RenderType entityLayer(RenderType terrain) {
        return terrain == RenderType.translucent() ? Sheets.translucentCullBlockSheet() : Sheets.cutoutBlockSheet();
    }

    @Override
    public void render(PoseStack.Pose pose, VertexConsumer out, @Nullable BlockState state, BakedModel model, float r, float g, float b, int light, int overlay, @Nullable RenderType layer) {
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose, out, state, model, r, g, b, light, overlay);
    }

    @Override
    public void tesselate(BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos, PoseStack pose, VertexConsumer out, RandomSource random, long seed) {
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().tesselateBlock(level, model, state, pos, pose, out, true, random, seed, OverlayTexture.NO_OVERLAY);
    }

    @Override
    public BakedModel transform(PoseStack pose, BakedModel model, ItemDisplayContext context, boolean leftHand) {
        BakedModel there = model instanceof SeparateModel.ByPlace m ? m.in(context) : model;
        there.getTransforms().getTransform(context).apply(leftHand, pose);
        return there;
    }

    @Override
    public BakedQuad moved(BakedQuad q, int[] vertices, Direction side) {
        return new BakedQuad(vertices, q.getTintIndex(), side, q.getSprite(), q.isShade());
    }

    @Override
    public TextureAtlasSprite dust(BlockState state, ClientLevel level, BlockPos pos) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(state);
    }

    /** As the game draws them, but only those in view: it draws all there are. */
    @Override
    public void particles(LightTexture light, Camera camera, float partialTick, Frustum seen) {
        light.turnOnLightLayer();
        RenderSystem.enableDepthTest();
        Minecraft.getInstance().particleEngine.particles.forEach((sheet, all) -> {
            if (sheet == ParticleRenderType.NO_RENDER || all.isEmpty()) return;
            RenderSystem.setShader(GameRenderer::getParticleShader);
            BufferBuilder out = sheet.begin(Tesselator.getInstance(), Minecraft.getInstance().getTextureManager());
            if (out == null) return;
            for (Particle p : all) if (seen.isVisible(p.getRenderBoundingBox(partialTick))) p.render(out, camera, partialTick);
            MeshData mesh = out.build();
            if (mesh != null) BufferUploader.drawWithShader(mesh);
        });
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        light.turnOffLightLayer();
    }

    @Override
    public ResourceLocation armorTexture(LivingEntity wearer, ItemStack stack, ArmorMaterial.Layer layer, boolean inner, EquipmentSlot slot) {
        ResourceLocation own = stack.getItem().getArmorTexture(stack, wearer, slot, layer, inner);
        return own != null ? own : layer.texture(inner);
    }

    @Override
    public int defaultDye(ItemStack stack) {
        return stack.is(ItemTags.DYEABLE) ? FastColor.ARGB32.opaque(DyedItemColor.getOrDefault(stack, DyedItemColor.LEATHER_COLOR)) : -1;
    }

    @Override
    public int armorTint(ItemStack stack, LivingEntity wearer, ArmorMaterial.Layer layer, int index, int fallback) {
        return layer.dyeable() ? fallback : -1;
    }

    @Override
    public InputEvent.InteractionKeyMappingTriggered click(int button, KeyMapping key, InteractionHand hand) {
        return FabricEvents.tell(new InputEvent.InteractionKeyMappingTriggered(button == 0, button == 1, button == 2, hand, true));
    }
}
