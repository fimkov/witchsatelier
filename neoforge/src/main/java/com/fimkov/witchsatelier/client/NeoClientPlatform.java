package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.platform.event.InputEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

public final class NeoClientPlatform implements ClientPlatform {
    @Override
    public BakedModel additionalModel(ResourceLocation id) {
        return Minecraft.getInstance().getModelManager().getModel(ModelResourceLocation.standalone(id));
    }

    @Override
    public BakedModel changed(BakedModel base, @Nullable Supplier<List<BakedQuad>> quads, @Nullable ItemOverrides overrides) {
        return new BakedModelWrapper<>(base) {
            @Override
            public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType layer) {
                if (quads == null) return super.getQuads(state, side, random, data, layer);
                return side != null ? List.of() : quads.get();
            }

            @Override
            public ItemOverrides getOverrides() { return overrides != null ? overrides : super.getOverrides(); }
        };
    }

    @Override
    public Iterable<RenderType> layers(BakedModel model, BlockState state, RandomSource random) {
        return model.getRenderTypes(state, random, ModelData.EMPTY);
    }

    @Override
    public List<BakedQuad> quads(BakedModel model, @Nullable BlockState state, @Nullable Direction side, RandomSource random, @Nullable RenderType layer) {
        return model.getQuads(state, side, random, ModelData.EMPTY, layer);
    }

    @Override
    public RenderType entityLayer(RenderType terrain) { return RenderTypeHelper.getEntityRenderType(terrain, false); }

    @Override
    public void render(PoseStack.Pose pose, VertexConsumer out, @Nullable BlockState state, BakedModel model, float r, float g, float b, int light, int overlay, @Nullable RenderType layer) {
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose, out, state, model, r, g, b, light, overlay, ModelData.EMPTY, layer);
    }

    @Override
    public void tesselate(BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos, PoseStack pose, VertexConsumer out, RandomSource random, long seed) {
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().tesselateBlock(level, model, state, pos, pose, out, true, random, seed,
                OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
    }

    @Override
    public BakedModel transform(PoseStack pose, BakedModel model, ItemDisplayContext context, boolean leftHand) {
        return ClientHooks.handleCameraTransforms(pose, model, context, leftHand);
    }

    @Override
    public BakedQuad moved(BakedQuad q, int[] vertices, Direction side) {
        return new BakedQuad(vertices, q.getTintIndex(), side, q.getSprite(), q.isShade(), q.hasAmbientOcclusion());
    }

    @Override
    public TextureAtlasSprite dust(BlockState state, ClientLevel level, BlockPos pos) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getTexture(state, level, pos);
    }

    @Override
    public void particles(LightTexture light, Camera camera, float partialTick, Frustum seen) {
        Minecraft.getInstance().particleEngine.render(light, camera, partialTick, seen, type -> true);
    }

    @Override
    public ResourceLocation armorTexture(LivingEntity wearer, ItemStack stack, ArmorMaterial.Layer layer, boolean inner, EquipmentSlot slot) {
        return ClientHooks.getArmorTexture(wearer, stack, layer, inner, slot);
    }

    @Override
    public int defaultDye(ItemStack stack) { return IClientItemExtensions.of(stack).getDefaultDyeColor(stack); }

    @Override
    public int armorTint(ItemStack stack, LivingEntity wearer, ArmorMaterial.Layer layer, int index, int fallback) {
        return IClientItemExtensions.of(stack).getArmorLayerTintColor(stack, wearer, layer, index, fallback);
    }

    @Override
    public InputEvent.InteractionKeyMappingTriggered click(int button, KeyMapping key, InteractionHand hand) {
        var e = ClientHooks.onClickInput(button, key, hand);
        var ours = new InputEvent.InteractionKeyMappingTriggered(e.isAttack(), e.isUseItem(), e.isPickBlock(), e.getHand(), e.shouldSwingHand());
        ours.setCanceled(e.isCanceled());
        return ours;
    }
}
