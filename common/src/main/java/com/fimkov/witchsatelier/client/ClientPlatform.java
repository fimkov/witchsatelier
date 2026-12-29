package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.platform.Platform;
import com.fimkov.witchsatelier.platform.event.InputEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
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
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

/** What the client's half asks of the loader: mostly how models are drawn, which the loaders each do their own way. */
public interface ClientPlatform {
    ClientPlatform INSTANCE = Platform.load(ClientPlatform.class);

    /** One asked for in {@code ModelEvent.RegisterAdditional}. */
    BakedModel additionalModel(ResourceLocation id);

    /** {@code base} with other quads (all of them on no side) or other overrides; what is null stays. */
    BakedModel changed(BakedModel base, @Nullable Supplier<List<BakedQuad>> quads, @Nullable ItemOverrides overrides);

    /** The terrain layers a block's model is drawn in. */
    Iterable<RenderType> layers(BakedModel model, BlockState state, RandomSource random);

    /** A model's quads in one of its layers, or in all with null. */
    List<BakedQuad> quads(BakedModel model, @Nullable BlockState state, @Nullable Direction side, RandomSource random, @Nullable RenderType layer);

    /** The layer in which what lies in a terrain layer is drawn among entities. */
    RenderType entityLayer(RenderType terrain);

    void render(PoseStack.Pose pose, VertexConsumer out, @Nullable BlockState state, BakedModel model, float r, float g, float b, int light, int overlay, @Nullable RenderType layer);

    /** Draws a block's model as terrain, with the light and shade of its place. */
    void tesselate(BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos, PoseStack pose, VertexConsumer out, RandomSource random, long seed);

    /** Moves {@code pose} as the model says for {@code context}; the model to draw there. */
    BakedModel transform(PoseStack pose, BakedModel model, ItemDisplayContext context, boolean leftHand);

    /** A copy of {@code quad} with other vertices. */
    BakedQuad moved(BakedQuad quad, int[] vertices, Direction side);

    /** What the dust of a block at {@code pos} looks like. */
    TextureAtlasSprite dust(BlockState state, ClientLevel level, BlockPos pos);

    /** Draws the particles {@code seen} has in view. */
    void particles(LightTexture light, Camera camera, float partialTick, Frustum seen);

    ResourceLocation armorTexture(LivingEntity wearer, ItemStack stack, ArmorMaterial.Layer layer, boolean inner, EquipmentSlot slot);

    /** The colour an undyed piece that can be dyed is worn in. */
    int defaultDye(ItemStack stack);

    /** The colour one layer of a piece of armour is worn in; 0 for a layer that is not drawn. */
    int armorTint(ItemStack stack, LivingEntity wearer, ArmorMaterial.Layer layer, int index, int fallback);

    /** Tells the others of a click, as the game's own click would be. */
    InputEvent.InteractionKeyMappingTriggered click(int button, KeyMapping key, InteractionHand hand);
}
