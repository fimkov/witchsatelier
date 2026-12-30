package com.fimkov.witchsatelier.neoforge;

import com.fimkov.witchsatelier.platform.event.ClientPlayerNetworkEvent;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.ComputeFovModifierEvent;
import com.fimkov.witchsatelier.platform.event.EntityRenderersEvent;
import com.fimkov.witchsatelier.platform.event.InputEvent;
import com.fimkov.witchsatelier.platform.event.ItemTooltipEvent;
import com.fimkov.witchsatelier.platform.event.ModelEvent;
import com.fimkov.witchsatelier.platform.event.MovementInputUpdateEvent;
import com.fimkov.witchsatelier.platform.event.PlaySoundEvent;
import com.fimkov.witchsatelier.platform.event.RegisterColorHandlersEvent;
import com.fimkov.witchsatelier.platform.event.RegisterDimensionSpecialEffectsEvent;
import com.fimkov.witchsatelier.platform.event.RegisterGuiLayersEvent;
import com.fimkov.witchsatelier.platform.event.RegisterItemLooksEvent;
import com.fimkov.witchsatelier.platform.event.RegisterKeyMappingsEvent;
import com.fimkov.witchsatelier.platform.event.RegisterParticleProvidersEvent;
import com.fimkov.witchsatelier.platform.event.RegisterShadersEvent;
import com.fimkov.witchsatelier.platform.event.RenderFrameEvent;
import com.fimkov.witchsatelier.platform.event.RenderGuiEvent;
import com.fimkov.witchsatelier.platform.event.RenderGuiLayerEvent;
import com.fimkov.witchsatelier.platform.event.RenderHandEvent;
import com.fimkov.witchsatelier.platform.event.RenderHighlightEvent;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.fimkov.witchsatelier.platform.event.RenderLivingEvent;
import com.fimkov.witchsatelier.platform.event.RenderNameTagEvent;
import com.fimkov.witchsatelier.platform.event.RenderPlayerEvent;
import com.fimkov.witchsatelier.platform.event.ScreenEvent;
import com.fimkov.witchsatelier.platform.event.SetupEvent;
import com.fimkov.witchsatelier.platform.event.ViewportEvent;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** The events only a game with a window has. */
final class ClientBindings extends Bindings {
    ClientBindings() {
        bind(ClientPlayerNetworkEvent.LoggingOut.class, net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class, n -> new ClientPlayerNetworkEvent.LoggingOut());
        bind(ClientPlayerNetworkEvent.Clone.class, net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.Clone.class, n -> new ClientPlayerNetworkEvent.Clone(n.getOldPlayer(), n.getNewPlayer()));
        bind(ClientTickEvent.Pre.class, net.neoforged.neoforge.client.event.ClientTickEvent.Pre.class, n -> new ClientTickEvent.Pre());
        bind(ClientTickEvent.Post.class, net.neoforged.neoforge.client.event.ClientTickEvent.Post.class, n -> new ClientTickEvent.Post());
        bind(ComputeFovModifierEvent.class, net.neoforged.neoforge.client.event.ComputeFovModifierEvent.class, n -> new ComputeFovModifierEvent(n.getNewFovModifier()), (o, n) -> { n.setNewFovModifier(o.getNewFovModifier()); });
        bind(InputEvent.InteractionKeyMappingTriggered.class, net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered.class, n -> new InputEvent.InteractionKeyMappingTriggered(n.isAttack(), n.isUseItem(), n.isPickBlock(), n.getHand(), n.shouldSwingHand()), (o, n) -> { n.setSwingHand(o.shouldSwingHand()); });
        bind(InputEvent.MouseScrollingEvent.class, net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent.class, n -> new InputEvent.MouseScrollingEvent(n.getScrollDeltaX(), n.getScrollDeltaY()));
        bind(ItemTooltipEvent.class, net.neoforged.neoforge.event.entity.player.ItemTooltipEvent.class, n -> new ItemTooltipEvent(n.getItemStack(), n.getToolTip()));
        bind(MovementInputUpdateEvent.class, net.neoforged.neoforge.client.event.MovementInputUpdateEvent.class, n -> new MovementInputUpdateEvent(n.getEntity(), n.getInput()));
        bind(PlaySoundEvent.class, net.neoforged.neoforge.client.event.sound.PlaySoundEvent.class, n -> new PlaySoundEvent(n.getSound()), (o, n) -> { n.setSound(o.getSound()); });
        bind(RenderFrameEvent.Pre.class, net.neoforged.neoforge.client.event.RenderFrameEvent.Pre.class, n -> new RenderFrameEvent.Pre(n.getPartialTick()));
        bind(RenderFrameEvent.Post.class, net.neoforged.neoforge.client.event.RenderFrameEvent.Post.class, n -> new RenderFrameEvent.Post(n.getPartialTick()));
        bind(RenderGuiEvent.Pre.class, net.neoforged.neoforge.client.event.RenderGuiEvent.Pre.class, n -> new RenderGuiEvent.Pre(n.getGuiGraphics(), n.getPartialTick()));
        bind(RenderGuiEvent.Post.class, net.neoforged.neoforge.client.event.RenderGuiEvent.Post.class, n -> new RenderGuiEvent.Post(n.getGuiGraphics(), n.getPartialTick()));
        bind(RenderGuiLayerEvent.Pre.class, net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre.class, n -> new RenderGuiLayerEvent.Pre(n.getGuiGraphics(), n.getPartialTick(), n.getName()));
        bind(RenderHandEvent.class, net.neoforged.neoforge.client.event.RenderHandEvent.class, n -> new RenderHandEvent(n.getHand(), n.getPoseStack(), n.getMultiBufferSource(), n.getPackedLight(), n.getPartialTick(), n.getInterpolatedPitch(), n.getSwingProgress(), n.getEquipProgress(), n.getItemStack()));
        bind(RenderHighlightEvent.Block.class, net.neoforged.neoforge.client.event.RenderHighlightEvent.Block.class, n -> new RenderHighlightEvent.Block(n.getTarget()));
        bind(RenderLivingEvent.Pre.class, net.neoforged.neoforge.client.event.RenderLivingEvent.Pre.class, n -> new RenderLivingEvent.Pre(n.getEntity(), n.getRenderer(), n.getPartialTick(), n.getPoseStack(), n.getMultiBufferSource(), n.getPackedLight()));
        bind(RenderLivingEvent.Post.class, net.neoforged.neoforge.client.event.RenderLivingEvent.Post.class, n -> new RenderLivingEvent.Post(n.getEntity(), n.getRenderer(), n.getPartialTick(), n.getPoseStack(), n.getMultiBufferSource(), n.getPackedLight()));
        bind(RenderNameTagEvent.class, net.neoforged.neoforge.client.event.RenderNameTagEvent.class, n -> new RenderNameTagEvent(n.getEntity(), n.getPoseStack(), n.getMultiBufferSource(), n.getPackedLight(), n.getPartialTick()));
        bind(RenderPlayerEvent.Pre.class, net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre.class, n -> new RenderPlayerEvent.Pre(n.getEntity(), n.getRenderer(), n.getPartialTick(), n.getPoseStack(), n.getMultiBufferSource(), n.getPackedLight()));
        bind(RenderPlayerEvent.Post.class, net.neoforged.neoforge.client.event.RenderPlayerEvent.Post.class, n -> new RenderPlayerEvent.Post(n.getEntity(), n.getRenderer(), n.getPartialTick(), n.getPoseStack(), n.getMultiBufferSource(), n.getPackedLight()));
        bind(ScreenEvent.Opening.class, net.neoforged.neoforge.client.event.ScreenEvent.Opening.class, n -> new ScreenEvent.Opening(n.getCurrentScreen(), n.getNewScreen()), (o, n) -> { n.setNewScreen(o.getNewScreen()); });
        bind(ViewportEvent.ComputeCameraAngles.class, net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles.class, n -> new ViewportEvent.ComputeCameraAngles(n.getCamera(), n.getPartialTick(), n.getYaw(), n.getPitch(), n.getRoll()), (o, n) -> { n.setYaw(o.getYaw()); n.setPitch(o.getPitch()); n.setRoll(o.getRoll()); });
        bind(ViewportEvent.ComputeFogColor.class, net.neoforged.neoforge.client.event.ViewportEvent.ComputeFogColor.class, n -> new ViewportEvent.ComputeFogColor(n.getCamera(), n.getPartialTick(), n.getRed(), n.getGreen(), n.getBlue()), (o, n) -> { n.setRed(o.getRed()); n.setGreen(o.getGreen()); n.setBlue(o.getBlue()); });
        bind(ViewportEvent.ComputeFov.class, net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov.class, n -> new ViewportEvent.ComputeFov(n.getCamera(), n.getPartialTick(), n.getFOV()), (o, n) -> { n.setFOV(o.getFOV()); });
        bind(ViewportEvent.RenderFog.class, net.neoforged.neoforge.client.event.ViewportEvent.RenderFog.class, n -> new ViewportEvent.RenderFog(n.getCamera(), n.getPartialTick(), n.getMode(), n.getType(), n.getFogShape(), n.getNearPlaneDistance(), n.getFarPlaneDistance()), (o, n) -> { n.setFogShape(o.getFogShape()); n.setNearPlaneDistance(o.getNearPlaneDistance()); n.setFarPlaneDistance(o.getFarPlaneDistance()); });
        bind(RenderLevelStageEvent.class, net.neoforged.neoforge.client.event.RenderLevelStageEvent.class, n -> {
            RenderLevelStageEvent.Stage stage = stage(n.getStage());
            return stage == null ? null : new RenderLevelStageEvent(stage, n.getPoseStack(), n.getModelViewMatrix(), n.getProjectionMatrix(), n.getPartialTick(), n.getCamera(), n.getFrustum());
        });
        bind(ScreenEvent.Rendering.class, net.neoforged.neoforge.client.event.ScreenEvent.Render.Pre.class, n -> new ScreenEvent.Rendering(n.getScreen()));
        bind(ScreenEvent.Typed.class, net.neoforged.neoforge.client.event.ScreenEvent.CharacterTyped.Post.class, n -> new ScreenEvent.Typed(n.getScreen()));
        bind(SetupEvent.Client.class, FMLClientSetupEvent.class, n -> n::enqueueWork);
        bind(RegisterItemLooksEvent.class, RegisterClientExtensionsEvent.class, n -> (look, items) -> n.registerItem(new WornLook(look), items));
        bind(RegisterKeyMappingsEvent.class, net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent.class, n -> n::register);
        bind(RegisterDimensionSpecialEffectsEvent.class, net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent.class, n -> n::register);
        bind(RegisterParticleProvidersEvent.class, net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent.class, n -> new RegisterParticleProvidersEvent() {
            @Override
            public <T extends ParticleOptions> void registerSpriteSet(ParticleType<T> type, ParticleEngine.SpriteParticleRegistration<T> provider) {
                n.registerSpriteSet(type, provider);
            }
        });
        bind(RegisterShadersEvent.class, net.neoforged.neoforge.client.event.RegisterShadersEvent.class, n -> new RegisterShadersEvent() {
            @Override
            public ResourceProvider getResourceProvider() { return n.getResourceProvider(); }

            @Override
            public void registerShader(ResourceLocation id, VertexFormat format, Consumer<ShaderInstance> loaded) throws IOException {
                n.registerShader(new ShaderInstance(n.getResourceProvider(), id, format), loaded);
            }
        });
        bind(RegisterColorHandlersEvent.Block.class, net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block.class, n -> new RegisterColorHandlersEvent.Block() {
            @Override
            public BlockColors getBlockColors() { return n.getBlockColors(); }

            @Override
            public void register(BlockColor color, Block... blocks) { n.register(color, blocks); }
        });
        bind(RegisterColorHandlersEvent.Item.class, net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item.class, n -> n::register);
        bind(RegisterGuiLayersEvent.class, net.neoforged.neoforge.client.event.RegisterGuiLayersEvent.class, n -> new RegisterGuiLayersEvent() {
            @Override
            public void registerBelow(ResourceLocation other, ResourceLocation id, LayeredDraw.Layer layer) { n.registerBelow(other, id, layer); }

            @Override
            public void registerAbove(ResourceLocation other, ResourceLocation id, LayeredDraw.Layer layer) { n.registerAbove(other, id, layer); }

            @Override
            public void registerAboveAll(ResourceLocation id, LayeredDraw.Layer layer) { n.registerAboveAll(id, layer); }
        });
        bind(EntityRenderersEvent.RegisterLayerDefinitions.class, net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions.class, n -> n::registerLayerDefinition);
        bind(EntityRenderersEvent.RegisterRenderers.class, net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers.class, n -> new EntityRenderersEvent.RegisterRenderers() {
            @Override
            public <T extends Entity> void registerEntityRenderer(EntityType<? extends T> type, EntityRendererProvider<T> renderer) { n.registerEntityRenderer(type, renderer); }

            @Override
            public <T extends BlockEntity> void registerBlockEntityRenderer(BlockEntityType<? extends T> type, BlockEntityRendererProvider<T> renderer) { n.registerBlockEntityRenderer(type, renderer); }
        });
        bind(EntityRenderersEvent.AddLayers.class, net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers.class, n -> new EntityRenderersEvent.AddLayers() {
            @Override
            public Set<PlayerSkin.Model> getSkins() { return n.getSkins(); }

            @Override
            public @Nullable EntityRenderer<? extends Player> getSkin(PlayerSkin.Model skin) { return n.getSkin(skin); }

            @Override
            public EntityRendererProvider.Context getContext() { return n.getContext(); }
        });
        bind(ModelEvent.RegisterAdditional.class, net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional.class, n -> id -> n.register(ModelResourceLocation.standalone(id)));
        bind(ModelEvent.ModifyBakingResult.class, net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult.class, n -> new ModelEvent.ModifyBakingResult() {
            @Override
            public Map<ModelResourceLocation, BakedModel> getModels() { return n.getModels(); }

            @Override
            public @Nullable BakedModel additional(ResourceLocation model) { return n.getModels().get(ModelResourceLocation.standalone(model)); }
        });
    }

    private static @Nullable RenderLevelStageEvent.Stage stage(net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage s) {
        if (s == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_SKY) return RenderLevelStageEvent.Stage.AFTER_SKY;
        if (s == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_ENTITIES) return RenderLevelStageEvent.Stage.AFTER_ENTITIES;
        if (s == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES;
        if (s == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS;
        if (s == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_PARTICLES) return RenderLevelStageEvent.Stage.AFTER_PARTICLES;
        if (s == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_WEATHER) return RenderLevelStageEvent.Stage.AFTER_WEATHER;
        if (s == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_LEVEL) return RenderLevelStageEvent.Stage.AFTER_LEVEL;
        return null;
    }
}
