package com.fimkov.witchsatelier.compat.create;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.windowway.WindowwayGapBlockEntity;
import com.simibubi.create.api.behaviour.movement.MovementBehaviour;
import com.simibubi.create.api.contraption.BlockMovementChecks;
import com.simibubi.create.api.stress.BlockStressValues;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Everything Witch's Atelier adds when Create is installed. Only {@link WitchsAtelier} calls in here, and only after
 * checking that Create is loaded, so no Create class is touched without it.
 */
public final class CreateCompat {
    public static final String MODID = "create";

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(WitchsAtelier.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(WitchsAtelier.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, WitchsAtelier.MODID);

    public static final DeferredBlock<GlyphPressBlock> GLYPH_PRESS = BLOCKS.registerBlock("glyph_press", GlyphPressBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.ANDESITE).mapColor(MapColor.PODZOL)
                    .strength(1.5f).noOcclusion());
    public static final DeferredItem<BlockItem> GLYPH_PRESS_ITEM = ITEMS.registerSimpleBlockItem(GLYPH_PRESS);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GlyphPressBlockEntity>> GLYPH_PRESS_BE =
            BLOCK_ENTITIES.register("glyph_press", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new GlyphPressBlockEntity(CreateCompat.GLYPH_PRESS_BE.get(), pos, state), GLYPH_PRESS.get()).build(null));

    private CreateCompat() {}

    public static void init(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        modBus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> {
            registerStress();
            // a Glyph Plate keeps its spell going while it rides a contraption
            MovementBehaviour.REGISTRY.register(ModBlocks.GLYPH_PLATE.get(), new PlateMovement());
            // a wall an open Windowway hollows is taken along, and can be moved, if the wall is and can (the window shuts:
            // see ContraptionMixin); the hollow by itself is nothing to stand on, and would be left behind as a hole
            BlockMovementChecks.registerMovementNecessaryCheck((state, level, pos) ->
                    state.is(ModBlocks.WINDOWWAY_GAP.get()) && level.getBlockEntity(pos) instanceof WindowwayGapBlockEntity gap
                            && BlockMovementChecks.isMovementNecessary(gap.original(), level, pos)
                            ? BlockMovementChecks.CheckResult.SUCCESS : BlockMovementChecks.CheckResult.PASS);
            BlockMovementChecks.registerMovementAllowedCheck((state, level, pos) ->
                    state.is(ModBlocks.WINDOWWAY_GAP.get()) && level.getBlockEntity(pos) instanceof WindowwayGapBlockEntity gap
                            && BlockMovementChecks.isMovementAllowed(gap.original(), level, pos)
                            ? BlockMovementChecks.CheckResult.SUCCESS : BlockMovementChecks.CheckResult.PASS);
        }));
        modBus.addListener(CreateCompat::fillTab);
        modBus.addListener((RegisterGameTestsEvent e) -> {
            e.register(GlyphPressGameTests.class);
            e.register(PlateMovementGameTests.class);
            e.register(ContraptionInkGameTests.class);
        });
        if (FMLEnvironment.dist == Dist.CLIENT) GlyphPressClient.init(modBus);
    }

    /** It loads the shaft as much as a Mechanical Press does, following Create's own (configurable) value for it. */
    private static void registerStress() {
        Block press = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(MODID, "mechanical_press"));
        BlockStressValues.IMPACTS.register(GLYPH_PRESS.get(),
                () -> press == Blocks.AIR ? 8.0 : BlockStressValues.getImpact(press));
    }

    private static void fillTab(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == ModItems.TAB.getKey()) e.accept(GLYPH_PRESS_ITEM.get());
    }

    /** The press item when Create is installed (so the JEI and EMI info lists can name it without touching Create). */
    public static Item pressItem() {
        return GLYPH_PRESS_ITEM.get();
    }
}
