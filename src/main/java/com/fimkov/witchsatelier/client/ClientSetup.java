package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.InkwellBlock;
import com.fimkov.witchsatelier.client.dev.SmokeClient;
import com.fimkov.witchsatelier.client.dev.VisualCheck;
import com.fimkov.witchsatelier.client.fx.GlowParticle;
import com.fimkov.witchsatelier.client.fx.SpellFxClient;
import com.fimkov.witchsatelier.client.fx.WaterParticle;
import com.fimkov.witchsatelier.client.model.ClothMotion;
import com.fimkov.witchsatelier.client.model.WitchModels;
import com.fimkov.witchsatelier.client.portal.GapModel;
import com.fimkov.witchsatelier.client.portal.GapRenderer;
import com.fimkov.witchsatelier.client.portal.WindowwayClient;
import com.fimkov.witchsatelier.entity.GlyphArrow;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.item.InkwellItem;
import com.fimkov.witchsatelier.item.PalmQuireItem;
import com.fimkov.witchsatelier.item.SearneedleItem;
import com.fimkov.witchsatelier.item.WoodcruorWandItem;
import com.fimkov.witchsatelier.item.artifact.Awakening;
import com.fimkov.witchsatelier.network.ModNetwork;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.registry.ModParticles;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

public final class ClientSetup {
    private ClientSetup() {}

    private static IClientItemExtensions armorModel(ModelLayerLocation loc) {
        return new IClientItemExtensions() {
            private HumanoidModel<?> model;

            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity,
                    ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                if (model == null) model = WitchModels.bake(loc);
                return model;
            }

            @Override
            public void setupModelAnimations(LivingEntity entity, ItemStack stack,
                    EquipmentSlot slot, Model m, float limbSwing, float limbSwingAmount,
                    float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
                float flare = entity.isFallFlying() ? 1 : 0;
                if (m instanceof HumanoidModel<?> hm) ClothMotion.apply(hm, entity, limbSwing, limbSwingAmount, ageInTicks, flare);
            }
        };
    }

    private static IClientItemExtensions hatModel(ModelLayerLocation loc) {
        return new IClientItemExtensions() {
            private HumanoidModel<?> model;

            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                if (model == null) model = WitchModels.bake(loc);
                return model;
            }

            @Override
            public void setupModelAnimations(LivingEntity entity, ItemStack stack, EquipmentSlot slot, Model m, float limbSwing,
                                             float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
                if (m instanceof HumanoidModel<?> hm) com.fimkov.witchsatelier.client.model.HatSway.apply(hm, entity, partialTick, ageInTicks);
            }
        };
    }

    /** The ink as the glass shows it: lit, not the deep pen colour, so a dark ink still reads as a body of colour. */
    static int inkGlow(InkType t) {
        return switch (t) {
            case CONJURING -> 0xFF7656E0;
            case WATERPROOF -> 0xFF2FB4C6;
            case INVISIBLE -> 0xFFE4DEFF;
            case LASTING -> 0xFFE59A34;
            case BLOOD -> 0xFFDC3040;
            case CHALK -> 0xFFEBDDF3;
            case SEARED -> 0xFF9A6A3C;
        };
    }

    static int inkTint(InkType t) {
        return switch (t) {
            case CONJURING -> 0xFF2A1858;
            case WATERPROOF -> 0xFF0E5A66;
            case INVISIBLE -> 0xFFB9B0E6;
            case LASTING -> 0xFF7A4612;
            case BLOOD -> 0xFF7A0A14;
            case CHALK -> 0xFFB9A3C8;
            case SEARED -> 0xFF2A1408;
        };
    }

    public static int nibTint(InkType t) {
        return switch (t) {
            case CONJURING -> 0xFF6A45E0;
            case WATERPROOF -> 0xFF22B3C4;
            case INVISIBLE -> 0xFFE2DCFF;
            case LASTING -> 0xFFC07A2C;
            case BLOOD -> 0xFFC0142A;
            case CHALK -> 0xFFD8C8E0;
            case SEARED -> 0xFFFF6A1A;
        };
    }

    /** On any shoes: how worn the flight glyph on them is. */
    private static void soleLines(ItemStack stack, java.util.List<Component> lines) {
        if (com.fimkov.witchsatelier.glyph.page.ToolGlyphs.carries(stack) && com.fimkov.witchsatelier.glyph.page.ToolGlyphs.wearOf(stack) > 0)
            lines.add(Component.translatable("tooltip.witchsatelier.tool_wear",
                    Math.round(100 * com.fimkov.witchsatelier.glyph.page.ToolGlyphs.fade(stack))).withStyle(ChatFormatting.GRAY));
        if (com.fimkov.witchsatelier.glyph.page.PageKind.of(stack) != com.fimkov.witchsatelier.glyph.page.PageKind.BOOTS) return;
        if (com.fimkov.witchsatelier.item.attire.SoleWear.of(stack) > 0)
            lines.add(Component.translatable("tooltip.witchsatelier.sole_wear",
                    Math.round(100 * com.fimkov.witchsatelier.item.attire.SoleWear.fade(stack))).withStyle(ChatFormatting.GRAY));
    }

    /** On shoes that carry a flight glyph, how far the habit of the wind has come. */
    private static void windHabitLine(ItemStack stack, java.util.List<Component> lines) {
        if (SoaringClient.windHabit <= 0 || com.fimkov.witchsatelier.glyph.page.PageKind.of(stack) != com.fimkov.witchsatelier.glyph.page.PageKind.BOOTS) return;
        var pages = stack.get(ModComponents.GLYPH_PAGES.get());
        boolean glyph = pages != null && !pages.pages().isEmpty() && !pages.page(0).isEmpty();
        if (!glyph) return;
        Component line = SoaringClient.windHabit >= com.fimkov.witchsatelier.spell.SoaringSpeed.HABIT_FULL
                ? Component.translatable("tooltip.witchsatelier.wind_habit.whole")
                : Component.translatable("tooltip.witchsatelier.wind_habit",
                        String.format(java.util.Locale.ROOT, "%.1f", SoaringClient.windHabit / 1000),
                        String.format(java.util.Locale.ROOT, "%.0f", com.fimkov.witchsatelier.spell.SoaringSpeed.HABIT_FULL / 1000));
        lines.add(line.copy().withStyle(ChatFormatting.GRAY));
    }

    public static void init(IEventBus modBus) {
        ModNetwork.client = ClientGlyphs.INSTANCE;
        com.fimkov.witchsatelier.network.RecruitPayloads.client = com.fimkov.witchsatelier.client.fx.RecruitScene::accept;

        if (System.getProperty("witchsatelier.visualcheck") != null) VisualCheck.init();
        if (System.getProperty("witchsatelier.smoke") != null) SmokeClient.init();
        PalmQuireItem.clientOpener = hand -> { if (!com.fimkov.witchsatelier.glyph.Underwater.refuses(Minecraft.getInstance().player)) Minecraft.getInstance().setScreen(new PageScreen(hand)); };
        com.fimkov.witchsatelier.block.PenBenchBlock.clientOpener = pos -> Minecraft.getInstance().setScreen(new PenBenchScreen(pos));
        com.fimkov.witchsatelier.block.DrawingSheetBlock.clientOpener = pos -> { if (!com.fimkov.witchsatelier.glyph.Underwater.refuses(Minecraft.getInstance().player)) Minecraft.getInstance().setScreen(new PageScreen(pos)); };
        IEventBus game = NeoForge.EVENT_BUS;
        game.addListener(ClientDrawing::onInteract);
        game.addListener(ClientKeys::onInteract);
        game.addListener(BlockStamp::onInteract);
        game.addListener(com.fimkov.witchsatelier.client.fx.DrawnBolts::onLeave);
        game.addListener(com.fimkov.witchsatelier.client.fx.DrawnFx::onClientTick);
        game.addListener(com.fimkov.witchsatelier.client.fx.SpellFxClient::onClientTick);
        BrushbuddyRider.init(game);
        BrushbuddyPrints.init(game);
        modBus.addListener(PushCharges::registerLayer);
        modBus.addListener(com.fimkov.witchsatelier.client.fx.ForgettingFade::registerLayer);
        game.addListener(ClientDrawing::onClientTick);
        game.addListener(StrangerShow::tick);
        game.addListener(net.neoforged.bus.api.EventPriority.LOWEST, StrangerShow::render);
        game.addListener(StrangerShow::hideHand);
        game.addListener(StrangerShow::holdPosition);
        game.addListener(StrangerShow::protectStage);
        game.addListener(StrangerShow::lens);
        // the dusk grade goes over the world first, then the scene's light on top of it
        game.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, StrangerShow::grade);
        game.addListener(GlowstonePath::tick);
        game.addListener(GlowstonePath::render);
        game.addListener(StrangerMagic::tick);
        game.addListener(StrangerMagic::render);
        game.addListener(LightStreaks::tick);
        game.addListener(LightStreaks::render);
        game.addListener(ClientDrawing::onScroll);
        game.addListener(TraceGuide::onScroll);
        game.addListener(UnreadSmoke::onTick);
        game.addListener(BlockStamp::onScroll);
        game.addListener(BlockStamp::renderBar);
        game.addListener(GlyphRenderer::onRenderLevel);
        game.addListener(PlateMeshes::onRenderLevel);
        game.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) -> { PlateMeshes.endFrame(); InkMeshes.endFrame(); });
        game.addListener(PennantRibbons::onRenderLevel);
        game.addListener(SpellFxClient::render);
        game.addListener(com.fimkov.witchsatelier.client.fx.FlightTrail::render);
        game.addListener(com.fimkov.witchsatelier.client.fx.FlightTrail::tick);
        // the heel seal's push widens the view for a breath, as speed does (scaled by the FOV effects option)
        game.addListener((net.neoforged.neoforge.client.event.ComputeFovModifierEvent e) -> {
            Minecraft mc = Minecraft.getInstance();
            float k = SoaringClient.dashFov(mc.getTimer().getGameTimeDeltaPartialTick(false));
            if (k != 0) e.setNewFovModifier(e.getNewFovModifier() * (1 + 0.2f * k * mc.options.fovEffectScale().get().floatValue()));
        });
        // what is drawn round a window's far end is drawn again into its far side, seen through the window
        com.fimkov.witchsatelier.client.portal.FarLook.add(GlyphRenderer::drawFar);
        com.fimkov.witchsatelier.client.portal.FarLook.add(SpellFxClient::drawFar);
        com.fimkov.witchsatelier.client.fx.PassageStarsSky.init(game);
        com.fimkov.witchsatelier.client.fx.LabyrinthAir.init(modBus, game);
        game.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { ClientGlyphs.INSTANCE.reset(); SoaringClient.windHabit = 0; PlateMeshes.clear(); });
        game.addListener((net.neoforged.neoforge.event.level.LevelEvent.Unload e) -> { if (e.getLevel().isClientSide()) PlateMeshes.clear(); });
        game.addListener((ClientPlayerNetworkEvent.Clone e) -> PenPoses.clear());
        game.addListener((net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent e) -> {
            if (e.getLevel().isClientSide()) PenPoses.forget(e.getEntity().getId());
        });
        game.addListener(ClientKeys::onClientTick);
        game.addListener(WindowwayClient::onClientTickPre);
        game.addListener(WindowwayClient::onClientTick);
        game.addListener(WindowwayClient::onClone);
        game.addListener(WindowwayClient::onScreenOpening);
        game.addListener(WindowwayClient::onLevelUnload);
        game.addListener(WindowwayClient::onLoggingOut);
        game.addListener(WindowwayClient::onFramePre);
        game.addListener(WindowwayClient::onRenderLevel);
        game.addListener(WindowwayClient::onGuiPre);
        game.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, WindowwayClient::onFramePost);
        game.addListener(WindowwayClient::onMovementInput);
        game.addListener(WindowwayClient::onScreenRender);
        modBus.addListener(WindowwayClient::registerShaders);
        // after the windows: the mist lies over what is seen through them too
        MistClient.register(game, modBus);
        modBus.addListener(SpellFxClient::registerShaders);
        game.addListener(HandsRenderer::onClientTick);
        PenDetach.init(modBus);
        BorrowshadeClient.register(game, modBus);
        game.addListener(HandsRenderer::onRenderHand);
        BookAnim.init(modBus, game);
        PenMotion.init(game);
        modBus.addListener((RegisterColorHandlersEvent.Block e) -> e.register(
                (state, level, pos, tint) -> tint == 0 ? inkGlow(state.getValue(InkwellBlock.INK)) : -1,
                ModBlocks.INKWELL.get()));
        modBus.addListener((RegisterColorHandlersEvent.Block e) -> e.register(
                (state, level, pos, tint) -> tint == 0 ? inkGlow(state.getValue(InkwellBlock.INK)) : -1,
                ModBlocks.INK_VIAL.get()));
        modBus.addListener(GapModel::colours);
        modBus.addListener(GapModel::wrap);
        modBus.addListener(InkwellModels::registerAdditional);
        modBus.addListener(InkwellModels::wrap);
        Gadgets.register(modBus);
        com.fimkov.witchsatelier.windowway.ThrownThrough.clientFrames = WindowwayClient::frames;
        modBus.addListener((RegisterColorHandlersEvent.Item e) -> e.register((stack, tint) -> {
            if (tint != 0) return -1;
            var c = InkwellItem.contents(stack);
            return c == null ? -1 : inkGlow(c.type());
        }, ModItems.INKWELL.get()));
        modBus.addListener((RegisterColorHandlersEvent.Item e) -> e.register((stack, tint) -> {
            var c = tint == 0 ? InkwellItem.contents(stack) : null;
            return c == null ? -1 : inkGlow(c.type());
        }, ModItems.INK_VIAL.get()));

        modBus.addListener((RegisterColorHandlersEvent.Item e) -> e.register((stack, tint) -> {
            if (tint != 1) return -1;
            if (stack.getItem() instanceof WoodcruorWandItem) return 0xFF6A1E24;
            var nib = InkPenItem.loaded(stack);
            if (nib == null) return stack.getItem() instanceof SearneedleItem ? 0xFFFF7A2A : 0xFFC8CED8;
            return nibTint(stack.getItem() instanceof SearneedleItem ? InkType.SEARED : nib.type());
        }, ModItems.INK_PEN.get(), ModItems.WOODCRUOR_WAND.get(), ModItems.SEARNEEDLE.get()));
        modBus.addListener(ClientKeys::register);
        modBus.addListener((RegisterParticleProvidersEvent e) -> {
            e.registerSpriteSet(ModParticles.DROPLET.get(), s -> new WaterParticle.Provider(s, WaterParticle.Kind.DROPLET));
            e.registerSpriteSet(ModParticles.MIST.get(), s -> new WaterParticle.Provider(s, WaterParticle.Kind.MIST));
            e.registerSpriteSet(ModParticles.HAZE.get(), com.fimkov.witchsatelier.client.fx.HazeParticle.Provider::new);
            e.registerSpriteSet(ModParticles.MOTE.get(), s -> new GlowParticle.Provider(s, GlowParticle.Kind.MOTE));
            e.registerSpriteSet(ModParticles.SPARK.get(), s -> new GlowParticle.Provider(s, GlowParticle.Kind.SPARK));
            e.registerSpriteSet(ModParticles.RUNE.get(), s -> new GlowParticle.Provider(s, GlowParticle.Kind.RUNE));
            com.fimkov.witchsatelier.client.fx.DrawnFx.registerProviders(e);
        });
        modBus.addListener((RegisterClientExtensionsEvent e) -> {
            e.registerItem(new PenAnimation(), ModItems.INK_PEN.get(), ModItems.WOODCRUOR_WAND.get(), ModItems.SEARNEEDLE.get());
            e.registerItem(new IClientItemExtensions() {
                private PennantItemRenderer renderer;

                @Override
                public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                    if (renderer == null) renderer = new PennantItemRenderer();
                    return renderer;
                }
            }, ModItems.CAPTURE_PENNANT.get());
            e.registerItem(hatModel(WitchModels.HAT), ModItems.APPRENTICE_HAT.get());
            e.registerItem(hatModel(WitchModels.WITCH_HAT), ModItems.WITCH_HAT.get());
            e.registerItem(hatModel(WitchModels.BRIMHAT_HAT), ModItems.BRIMHAT_HAT.get());
            e.registerItem(hatModel(com.fimkov.witchsatelier.client.model.StrangerAttire.HAT), ModItems.IGUIN_HAT.get());
            e.registerItem(com.fimkov.witchsatelier.client.model.StrangerAttire.cloakExtension(), ModItems.IGUIN_CLOAK.get());
            // an opened window's wall, hit from behind: vanilla asks its shape with no one in it (empty there) for the
            // crack particles and fails on an empty shape, so the wall makes no cracks rather than crash the game
            e.registerBlock(new net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions() {
                @Override
                public boolean addHitEffects(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level,
                                             net.minecraft.world.phys.HitResult target, net.minecraft.client.particle.ParticleEngine manager) {
                    return target instanceof net.minecraft.world.phys.BlockHitResult hit && state.getShape(level, hit.getBlockPos()).isEmpty();
                }
            }, ModBlocks.WINDOWWAY_GAP.get());
            e.registerItem(com.fimkov.witchsatelier.client.model.MantleModels.extension(), ModItems.MIRROR_MANTLE.get());
        });
        NeoForge.EVENT_BUS.addListener(SoaringClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(FlightTilt::onPre);
        NeoForge.EVENT_BUS.addListener(FlightTilt::onPost);
        NeoForge.EVENT_BUS.addListener(PennantItemRenderer::onPre);
        NeoForge.EVENT_BUS.addListener(PennantItemRenderer::onPost);
        NeoForge.EVENT_BUS.addListener((ItemTooltipEvent e) -> {
            var id = BuiltInRegistries.ITEM.getKey(e.getItemStack().getItem());
            String desc = "item." + id.getNamespace() + "." + id.getPath() + ".desc";
            if (id.getNamespace().equals(WitchsAtelier.MODID) && e.getItemStack().getItem() instanceof BlockItem
                    && I18n.exists(desc))
                e.getToolTip().add(Component.translatable(desc).withStyle(ChatFormatting.GRAY));
            windHabitLine(e.getItemStack(), e.getToolTip());
            soleLines(e.getItemStack(), e.getToolTip());
            if (com.fimkov.witchsatelier.item.attire.GearWear.of(e.getItemStack()) > 0)
                e.getToolTip().add(Component.translatable("tooltip.witchsatelier.gear_wear",
                        Math.round(100 * com.fimkov.witchsatelier.item.attire.GearWear.fade(e.getItemStack()))).withStyle(ChatFormatting.GRAY));
            if (Awakening.dormant(e.getItemStack()))
                e.getToolTip().add(Math.min(1, e.getToolTip().size()), Component.translatable("tooltip.witchsatelier.dormant")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
        });
        modBus.addListener((EntityRenderersEvent.AddLayers e) -> {
            for (var skin : e.getSkins()) {
                if (e.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer pr) { pr.addLayer(new SoleSeals<>(pr)); pr.addLayer(new GearSeals<>(pr)); pr.addLayer(new BrushbuddyRider(pr, e.getContext())); }
            }

        });
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) ->
                {
                    e.registerEntityRenderer(ModEntities.STRANGER.get(), StrangerRenderer::new);
                    e.registerEntityRenderer(ModEntities.BRUSHBUDDY.get(), BrushbuddyRenderer::new);
                    e.registerEntityRenderer(ModEntities.BRIMHAT.get(), BrimhatRenderer::new);
                    e.registerEntityRenderer(ModEntities.LABYRINTH_DRAGON.get(), LabyrinthDragonRenderer::new);
                    e.registerEntityRenderer(ModEntities.WATER_HORSE.get(), WaterHorseRenderer::new);
                    e.registerBlockEntityRenderer(ModBlocks.STATUE_BE.get(), StatueRenderer::new);
                    e.registerBlockEntityRenderer(ModBlocks.PEN_BENCH_BE.get(), PenBenchRenderer::new);
                    e.registerBlockEntityRenderer(ModBlocks.WASHING_BARREL_BE.get(), WashingBarrelRenderer::new);
                    e.registerBlockEntityRenderer(ModBlocks.PLANTED_RAINCLEAVER_BE.get(), PlantedRaincleaverRenderer::new);
                    e.registerBlockEntityRenderer(ModBlocks.STAR_BLOCK_BE.get(), StarBlockRenderer::new);
                    e.registerBlockEntityRenderer(ModBlocks.WINDOWWAY_GAP_BE.get(), GapRenderer::new);
                    e.registerBlockEntityRenderer(ModBlocks.CLOUD_BE.get(), CloudRenderer::new);
                    e.registerBlockEntityRenderer(ModBlocks.GLYPH_PLATE_BE.get(), GlyphPlateRenderer::new);
                    e.registerBlockEntityRenderer(ModBlocks.DRAWING_SHEET_BE.get(), DrawingSheetRenderer::new);
                    e.registerEntityRenderer(ModEntities.GLYPH_ARROW.get(), ctx -> new ArrowRenderer<GlyphArrow>(ctx) {
                        @Override
                        public ResourceLocation getTextureLocation(GlyphArrow a) {
                            return ResourceLocation.withDefaultNamespace("textures/entity/projectiles/arrow.png");
                        }
                    });
                    e.registerEntityRenderer(ModEntities.KNIGHT_MORALIS.get(), KnightMoralisRenderer::new);
                    e.registerEntityRenderer(net.minecraft.world.entity.EntityType.SMALL_FIREBALL, com.fimkov.witchsatelier.client.fx.DrawnBolts.Renderer::new);
                });
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions e) -> {
            e.registerLayerDefinition(WitchModels.HAT, WitchModels::pointedHat);
            e.registerLayerDefinition(WitchModels.WITCH_HAT, WitchModels::witchHat);
            e.registerLayerDefinition(WitchModels.BRIMHAT_HAT, WitchModels::brimhatHat);
            StrangerRenderer.registerLayers(e);
            e.registerLayerDefinition(BrimhatRenderer.LAYER, BrimhatRenderer::layer);
            e.registerLayerDefinition(com.fimkov.witchsatelier.client.model.BrushbuddyModel.LAYER, com.fimkov.witchsatelier.client.model.BrushbuddyModel::layer);
            e.registerLayerDefinition(WaterHorseModel.LAYER, WaterHorseModel::layer);
            e.registerLayerDefinition(KnightMoralisRenderer.LAYER, KnightMoralisRenderer::layer);
            e.registerLayerDefinition(WitchModels.CAPELET, WitchModels::capelet);
            e.registerLayerDefinition(WitchModels.MANTLE, WitchModels::mantle);
            com.fimkov.witchsatelier.client.model.MantleModels.registerLayers(e);
        });
    }
}
