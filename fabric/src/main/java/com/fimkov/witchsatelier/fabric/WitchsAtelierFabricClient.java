package com.fimkov.witchsatelier.fabric;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.portal.GapModel;
import com.fimkov.witchsatelier.config.ClientConfig;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.ItemLook;
import com.fimkov.witchsatelier.platform.event.ClientPlayerNetworkEvent;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.ComputeFovModifierEvent;
import com.fimkov.witchsatelier.platform.event.EntityLeaveLevelEvent;
import com.fimkov.witchsatelier.platform.event.EntityRenderersEvent;
import com.fimkov.witchsatelier.platform.event.InputEvent;
import com.fimkov.witchsatelier.platform.event.ItemTooltipEvent;
import com.fimkov.witchsatelier.platform.event.LevelEvent;
import com.fimkov.witchsatelier.platform.event.LevelTickEvent;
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
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.DimensionRenderingRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.Set;
import java.util.function.Consumer;

/** The client half on Fabric. The mod listens by now; here it is told of what only a game with a window has. */
public final class WitchsAtelierFabricClient implements ClientModInitializer {
    private static ClientLevel level;

    @Override
    public void onInitializeClient() {
        ClientLink.register();
        SettingsFile.keep("witchsatelier-client", ClientConfig.SPEC);
        looks();
        models();
        ticks();
        // told by the mixins
        FabricEvents.told(ClientPlayerNetworkEvent.Clone.class, ComputeFovModifierEvent.class, InputEvent.InteractionKeyMappingTriggered.class, InputEvent.MouseScrollingEvent.class,
                MovementInputUpdateEvent.class, PlaySoundEvent.class, RenderFrameEvent.Pre.class, RenderFrameEvent.Post.class, RenderGuiEvent.Pre.class, RenderGuiEvent.Post.class,
                RenderGuiLayerEvent.Pre.class, RenderHandEvent.class, RenderHighlightEvent.Block.class, RenderLevelStageEvent.class, RenderLivingEvent.Pre.class,
                RenderLivingEvent.Post.class, RenderNameTagEvent.class, RenderPlayerEvent.Pre.class, RenderPlayerEvent.Post.class, ScreenEvent.Opening.class,
                ScreenEvent.Rendering.class, ScreenEvent.Typed.class, ViewportEvent.ComputeCameraAngles.class, ViewportEvent.ComputeFogColor.class, ViewportEvent.ComputeFov.class,
                ViewportEvent.RenderFog.class, ModelEvent.ModifyBakingResult.class);
    }

    private static void ticks() {
        FabricEvents.told(ClientTickEvent.Pre.class, ClientTickEvent.Post.class, ClientPlayerNetworkEvent.LoggingOut.class, ItemTooltipEvent.class, SetupEvent.Client.class);
        ClientTickEvents.START_CLIENT_TICK.register(mc -> FabricEvents.tell(new ClientTickEvent.Pre()));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            // Fabric does not say when a client's level comes and goes
            if (mc.level != level) {
                if (level != null) FabricEvents.tell(new LevelEvent.Unload(level));
                level = mc.level;
                if (level != null) FabricEvents.tell(new LevelEvent.Load(level));
            }
            FabricEvents.tell(new ClientTickEvent.Post());
        });
        ClientTickEvents.END_WORLD_TICK.register(l -> FabricEvents.tell(new LevelTickEvent.Post(l)));
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> mc.execute(() -> FabricEvents.tell(new ClientPlayerNetworkEvent.LoggingOut())));
        ClientEntityEvents.ENTITY_LOAD.register((e, l) -> e.onAddedToLevel());
        ClientEntityEvents.ENTITY_UNLOAD.register((e, l) -> {
            e.onRemovedFromLevel();
            FabricEvents.tell(new EntityLeaveLevelEvent(e, l));
        });
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            FabricEvents.tell(new ItemTooltipEvent(stack, lines));
            if (BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals(WitchsAtelier.MODID)) LongLines.broken(lines);
        });
        ClientLifecycleEvents.CLIENT_STARTED.register(mc -> FabricEvents.tell(SetupEvent.Client.class, (SetupEvent.Client) Runnable::run));
    }

    private static void looks() {
        FabricEvents.told(RegisterKeyMappingsEvent.class, RegisterDimensionSpecialEffectsEvent.class, RegisterParticleProvidersEvent.class, RegisterShadersEvent.class,
                RegisterGuiLayersEvent.class, RegisterItemLooksEvent.class, EntityRenderersEvent.RegisterLayerDefinitions.class, EntityRenderersEvent.RegisterRenderers.class,
                EntityRenderersEvent.AddLayers.class);
        FabricEvents.tell(RegisterKeyMappingsEvent.class, (RegisterKeyMappingsEvent) KeyBindingHelper::registerKeyBinding);
        FabricEvents.tell(RegisterDimensionSpecialEffectsEvent.class, (RegisterDimensionSpecialEffectsEvent) DimensionRenderingRegistry::registerDimensionEffects);
        FabricEvents.tell(RegisterParticleProvidersEvent.class, new RegisterParticleProvidersEvent() {
            @Override
            public <T extends ParticleOptions> void registerSpriteSet(ParticleType<T> type, ParticleEngine.SpriteParticleRegistration<T> provider) {
                ParticleFactoryRegistry.getInstance().register(type, provider::create);
            }
        });
        CoreShaderRegistrationCallback.EVENT.register(c -> FabricEvents.tell(RegisterShadersEvent.class, new RegisterShadersEvent() {
            @Override
            public ResourceProvider getResourceProvider() { return Minecraft.getInstance().getResourceManager(); }

            @Override
            public void registerShader(ResourceLocation id, VertexFormat format, Consumer<ShaderInstance> loaded) throws IOException { c.register(id, format, loaded); }
        }));
        FabricEvents.tell(RegisterGuiLayersEvent.class, ScreenLayers.REGISTER);
        FabricEvents.tell(RegisterItemLooksEvent.class, new RegisterItemLooksEvent() {
            @Override
            public void registerItem(ItemLook look, Item... items) {
                ItemLooks.add(look, items);
                // made at the first drawing: it needs the game's models
                for (Item i : items) BuiltinItemRendererRegistry.INSTANCE.register(i, (stack, mode, pose, buffers, light, overlay) -> {
                    var r = look.getCustomRenderer();
                    if (r != null) r.renderByItem(stack, mode, pose, buffers, light, overlay);
                });
            }
        });
        FabricEvents.tell(EntityRenderersEvent.RegisterLayerDefinitions.class, (EntityRenderersEvent.RegisterLayerDefinitions) (layer, made) -> EntityModelLayerRegistry.registerModelLayer(layer, made::get));
        FabricEvents.tell(EntityRenderersEvent.RegisterRenderers.class, new EntityRenderersEvent.RegisterRenderers() {
            @Override
            public <T extends Entity> void registerEntityRenderer(EntityType<? extends T> type, EntityRendererProvider<T> renderer) { EntityRendererRegistry.register(type, renderer); }

            @Override
            public <T extends BlockEntity> void registerBlockEntityRenderer(BlockEntityType<? extends T> type, BlockEntityRendererProvider<T> renderer) { BlockEntityRenderers.register(type, renderer); }
        });
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (type != EntityType.PLAYER || !(renderer instanceof PlayerRenderer pr)) return;
            // Fabric comes here once for each of the two builds, before either is among the game's renderers
            FabricEvents.tell(EntityRenderersEvent.AddLayers.class, new EntityRenderersEvent.AddLayers() {
                @Override
                public Set<PlayerSkin.Model> getSkins() { return Set.of(PlayerSkin.Model.WIDE); }

                @Override
                public @Nullable EntityRenderer<? extends Player> getSkin(PlayerSkin.Model skin) { return pr; }

                @Override
                public EntityRendererProvider.Context getContext() { return context; }
            });
        });
    }

    private static void models() {
        // NeoForge reads these layers from the model files; here a block has one, for all its parts
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderType.translucent(), ModBlocks.ARCANE_LENS.get(), ModBlocks.PETRIFIED.get(), ModBlocks.PETRIFIED_CLUSTER.get(), ModBlocks.INKWELL.get(), ModBlocks.INK_VIAL.get());
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderType.cutout(), ModBlocks.SILVERWOOD_SAPLING.get(), ModBlocks.HERB_BUNDLE.get());
        Events.on(ModelEvent.ModifyBakingResult.class, GapModel::wrap);
        FabricEvents.told(ModelEvent.RegisterAdditional.class, RegisterColorHandlersEvent.Block.class, RegisterColorHandlersEvent.Item.class);
        ModelLoadingPlugin.register(c -> FabricEvents.tell(ModelEvent.RegisterAdditional.class, (ModelEvent.RegisterAdditional) c::addModels));
        // the colours are asked for once the game has its own
        ClientLifecycleEvents.CLIENT_STARTED.register(mc -> {
            FabricEvents.tell(RegisterColorHandlersEvent.Block.class, new RegisterColorHandlersEvent.Block() {
                @Override
                public BlockColors getBlockColors() { return mc.getBlockColors(); }

                @Override
                public void register(BlockColor color, Block... blocks) { ColorProviderRegistry.BLOCK.register(color, blocks); }
            });
            FabricEvents.tell(RegisterColorHandlersEvent.Item.class, (RegisterColorHandlersEvent.Item) ColorProviderRegistry.ITEM::register);
        });
    }
}
