package com.fimkov.witchsatelier.registry;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.ArcaneLensBlock;
import com.fimkov.witchsatelier.block.DrawingSheetBlock;
import com.fimkov.witchsatelier.block.DrawingSheetBlockEntity;
import com.fimkov.witchsatelier.block.GlowstonePathBlock;
import com.fimkov.witchsatelier.block.GlyphPlateBlock;
import com.fimkov.witchsatelier.block.GlyphPlateBlockEntity;
import com.fimkov.witchsatelier.block.InkVialBlock;
import com.fimkov.witchsatelier.block.InkwellBlock;
import com.fimkov.witchsatelier.block.InkwellBlockEntity;
import com.fimkov.witchsatelier.block.PetrifiedBlock;
import com.fimkov.witchsatelier.block.PetrifiedClusterBlock;
import com.fimkov.witchsatelier.block.PlantedRaincleaverBlock;
import com.fimkov.witchsatelier.block.StarBlock;
import com.fimkov.witchsatelier.block.StatueBlock;
import com.fimkov.witchsatelier.block.VoidBasinBlock;
import com.fimkov.witchsatelier.block.sealed.SealedBlock;
import com.fimkov.witchsatelier.block.sealed.WashingBarrelBlock;
import com.fimkov.witchsatelier.windowway.WindowwayGapBlock;
import com.fimkov.witchsatelier.windowway.WindowwayGapBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Optional;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(WitchsAtelier.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, WitchsAtelier.MODID);

    public static final TreeGrower SILVERWOOD_GROWER = new TreeGrower(WitchsAtelier.MODID + "_silverwood", Optional.empty(),
            Optional.of(ResourceKey.create(Registries.CONFIGURED_FEATURE, ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "silverwood"))),
            Optional.empty());

    public static final DeferredBlock<RotatedPillarBlock> SILVERWOOD_LOG = BLOCKS.registerBlock("silverwood_log", RotatedPillarBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.BIRCH_LOG).mapColor(MapColor.SNOW));
    public static final DeferredBlock<LeavesBlock> SILVERWOOD_LEAVES = BLOCKS.registerBlock("silverwood_leaves", LeavesBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.BIRCH_LEAVES).mapColor(MapColor.QUARTZ));
    public static final DeferredBlock<SaplingBlock> SILVERWOOD_SAPLING = BLOCKS.registerBlock("silverwood_sapling",
            p -> new SaplingBlock(SILVERWOOD_GROWER, p), BlockBehaviour.Properties.ofFullCopy(Blocks.BIRCH_SAPLING));

    public static final DeferredBlock<InkwellBlock> INKWELL = BLOCKS.registerBlock("inkwell", InkwellBlock::new,
            BlockBehaviour.Properties.of().strength(0.3f).sound(SoundType.GLASS).noOcclusion().pushReaction(PushReaction.DESTROY));

    public static final DeferredBlock<InkVialBlock> INK_VIAL = BLOCKS.registerBlock("ink_vial", InkVialBlock::new,
            BlockBehaviour.Properties.of().strength(0.2f).sound(SoundType.GLASS).noOcclusion().pushReaction(PushReaction.DESTROY));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InkwellBlockEntity>> INKWELL_BE = BLOCK_ENTITIES.register("inkwell",
            () -> BlockEntityType.Builder.of(InkwellBlockEntity::new, INKWELL.get(), INK_VIAL.get()).build(null));


    public static final DeferredBlock<WashingBarrelBlock> WASHING_BARREL = BLOCKS.registerBlock("washing_barrel",
            WashingBarrelBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.BARREL));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WashingBarrelBlock.Entity>> WASHING_BARREL_BE =
            BLOCK_ENTITIES.register("washing_barrel", () -> BlockEntityType.Builder.of(WashingBarrelBlock.Entity::new, WASHING_BARREL.get()).build(null));

    public static final DeferredBlock<ArcaneLensBlock> ARCANE_LENS = BLOCKS.registerBlock("arcane_lens",
            ArcaneLensBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS).strength(2f).sound(SoundType.AMETHYST).noOcclusion().lightLevel(s -> 4));
    public static final DeferredBlock<VoidBasinBlock> VOID_BASIN = BLOCKS.registerBlock("void_basin",
            VoidBasinBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.CAULDRON).lightLevel(s -> 3));

    public static final DeferredBlock<GlowstonePathBlock> GLOWSTONE_PATH = BLOCKS.registerBlock("glowstone_path",
            GlowstonePathBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.SMOOTH_STONE)

                    .noOcclusion()
                    .lightLevel(st -> st.getValue(GlowstonePathBlock.LIT) ? 12 : 0));

    public static final DeferredBlock<StatueBlock> STATUE = BLOCKS.registerBlock("statue",
            StatueBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).noOcclusion().strength(1.5f, 6f));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StatueBlock.Entity>> STATUE_BE =
            BLOCK_ENTITIES.register("statue", () -> BlockEntityType.Builder.of(StatueBlock.Entity::new, STATUE.get()).build(null));

    public static final DeferredBlock<PetrifiedBlock> PETRIFIED = BLOCKS.registerBlock("petrified_stone",
            PetrifiedBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.CALCITE).strength(1.2f, 6f).sound(SoundType.AMETHYST).lightLevel(s -> 7)
                    .noOcclusion().isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false).isRedstoneConductor((s, l, p) -> false));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PetrifiedBlock.Entity>> PETRIFIED_BE =
            BLOCK_ENTITIES.register("petrified_stone", () -> BlockEntityType.Builder.of(PetrifiedBlock.Entity::new, PETRIFIED.get()).build(null));

    public static final DeferredBlock<PetrifiedClusterBlock> PETRIFIED_CLUSTER = BLOCKS.registerBlock("petrified_cluster",
            PetrifiedClusterBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.SMALL_AMETHYST_BUD).noCollission().noOcclusion().strength(0.3f).lightLevel(s -> 9));

    public static final DeferredBlock<StarBlock> STAR_BLOCK = BLOCKS.registerBlock("star_block",
            StarBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.BEDROCK).lightLevel(s -> 6).sound(SoundType.AMETHYST));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StarBlock.Entity>> STAR_BLOCK_BE =
            BLOCK_ENTITIES.register("star_block", () -> BlockEntityType.Builder.of(StarBlock.Entity::new, STAR_BLOCK.get()).build(null));

    public static final DeferredBlock<PlantedRaincleaverBlock> PLANTED_RAINCLEAVER = BLOCKS.registerBlock("planted_raincleaver",
            PlantedRaincleaverBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BARS).noOcclusion().noCollission().strength(0.6f).pushReaction(PushReaction.DESTROY));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PlantedRaincleaverBlock.Entity>> PLANTED_RAINCLEAVER_BE =
            BLOCK_ENTITIES.register("planted_raincleaver", () -> BlockEntityType.Builder.of(PlantedRaincleaverBlock.Entity::new, PLANTED_RAINCLEAVER.get()).build(null));

    public static final DeferredBlock<WindowwayGapBlock> WINDOWWAY_GAP = BLOCKS.registerBlock("windowway_gap",
            WindowwayGapBlock::new,
            BlockBehaviour.Properties.of().noCollission().noOcclusion().strength(-1f, 3600000f).noLootTable()
                    .isViewBlocking((st, l, p) -> false).isSuffocating((st, l, p) -> false).pushReaction(PushReaction.BLOCK));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WindowwayGapBlockEntity>> WINDOWWAY_GAP_BE =
            BLOCK_ENTITIES.register("windowway_gap", () -> BlockEntityType.Builder.of(WindowwayGapBlockEntity::new, WINDOWWAY_GAP.get()).build(null));

    public static final DeferredBlock<GlyphPlateBlock> GLYPH_PLATE = BLOCKS.registerBlock("glyph_plate",
            GlyphPlateBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.2f).sound(SoundType.WOOD)
                    .noCollission().noOcclusion().ignitedByLava().pushReaction(PushReaction.DESTROY)
                    .lightLevel(st -> st.getValue(GlyphPlateBlock.LIGHT)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GlyphPlateBlockEntity>> GLYPH_PLATE_BE =
            BLOCK_ENTITIES.register("glyph_plate", () -> BlockEntityType.Builder.of(GlyphPlateBlockEntity::new, GLYPH_PLATE.get()).build(null));

    public static final DeferredBlock<DrawingSheetBlock> DRAWING_SHEET = BLOCKS.registerBlock("drawing_sheet",
            DrawingSheetBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOL).strength(0.2f).sound(SoundType.WOOD)
                    .noCollission().noOcclusion().ignitedByLava().pushReaction(PushReaction.DESTROY));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DrawingSheetBlockEntity>> DRAWING_SHEET_BE =
            BLOCK_ENTITIES.register("drawing_sheet", () -> BlockEntityType.Builder.of(DrawingSheetBlockEntity::new, DRAWING_SHEET.get()).build(null));

    public static final DeferredBlock<com.fimkov.witchsatelier.block.PenBenchBlock> PEN_BENCH = BLOCKS.registerBlock("pen_bench",
            com.fimkov.witchsatelier.block.PenBenchBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5f)
                    .sound(SoundType.WOOD).noOcclusion().ignitedByLava().lightLevel(st -> 7));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.fimkov.witchsatelier.block.PenBenchBlockEntity>> PEN_BENCH_BE =
            BLOCK_ENTITIES.register("pen_bench", () -> BlockEntityType.Builder.of(com.fimkov.witchsatelier.block.PenBenchBlockEntity::new, PEN_BENCH.get()).build(null));

    /** Tetia's Cloud (see CloudBed): only ever conjured, so it has no item and drops nothing. */
    public static final DeferredBlock<com.fimkov.witchsatelier.block.CloudBlock> CLOUD = BLOCKS.registerBlock("cloud",
            com.fimkov.witchsatelier.block.CloudBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(-1f, 0f).noLootTable()
                    .sound(com.fimkov.witchsatelier.block.CloudBlock.SOUND).noOcclusion().pushReaction(PushReaction.DESTROY)
                    .isValidSpawn((st, l, p, e) -> false).isRedstoneConductor((st, l, p) -> false).isViewBlocking((st, l, p) -> false)
                    .isSuffocating((st, l, p) -> false).lightLevel(st -> st.getValue(com.fimkov.witchsatelier.block.CloudBlock.HEART) ? 6 : 0));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.fimkov.witchsatelier.block.CloudBlockEntity>> CLOUD_BE =
            BLOCK_ENTITIES.register("cloud", () -> BlockEntityType.Builder.of(com.fimkov.witchsatelier.block.CloudBlockEntity::new, CLOUD.get()).build(null));

    /** The rock the labyrinth's city lies in: looks like the stone beside it, cannot be broken or had. */
    public static final DeferredBlock<net.minecraft.world.level.block.Block> LABYRINTH_ROCK = BLOCKS.registerSimpleBlock("labyrinth_rock", labyrinth(Blocks.STONE)),
            LABYRINTH_DEEP_ROCK = BLOCKS.registerSimpleBlock("labyrinth_deep_rock", labyrinth(Blocks.DEEPSLATE)),
            LABYRINTH_CRAG = BLOCKS.registerSimpleBlock("labyrinth_crag", labyrinth(Blocks.ANDESITE)),
            LABYRINTH_GLEAM = BLOCKS.registerBlock("labyrinth_gleam", com.fimkov.witchsatelier.block.LabyrinthVaultBlock::new, labyrinth(Blocks.SEA_LANTERN).lightLevel(s -> 15));
    public static final DeferredBlock<com.fimkov.witchsatelier.block.LabyrinthVaultBlock> LABYRINTH_VAULT = BLOCKS.registerBlock("labyrinth_vault",
            com.fimkov.witchsatelier.block.LabyrinthVaultBlock::new, labyrinth(Blocks.STONE));

    /** Its woodwork, grey with age and crumbling at a touch: floor boards, shutters, the ends of the roof beams. Nothing of it can be had. */
    public static final DeferredBlock<net.minecraft.world.level.block.Block> LABYRINTH_BOARDS = BLOCKS.registerSimpleBlock("labyrinth_boards", rotten());
    public static final DeferredBlock<net.minecraft.world.level.block.TrapDoorBlock> LABYRINTH_SHUTTER = BLOCKS.registerBlock("labyrinth_shutter",
            p -> new net.minecraft.world.level.block.TrapDoorBlock(net.minecraft.world.level.block.state.properties.BlockSetType.DARK_OAK, p), rotten().noOcclusion());
    public static final DeferredBlock<com.fimkov.witchsatelier.block.LabyrinthBeamBlock> LABYRINTH_BEAM = BLOCKS.registerBlock("labyrinth_beam",
            com.fimkov.witchsatelier.block.LabyrinthBeamBlock::new, rotten().noOcclusion());

    private static BlockBehaviour.Properties rotten() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).sound(SoundType.WOOD).strength(1f).noLootTable();
    }

    private static BlockBehaviour.Properties labyrinth(net.minecraft.world.level.block.Block like) {
        return BlockBehaviour.Properties.of().mapColor(like.defaultMapColor()).sound(like.defaultBlockState().getSoundType())
                .strength(-1f, 3600000f).noLootTable().pushReaction(PushReaction.BLOCK).isValidSpawn((s, l, p, e) -> false);
    }

    private ModBlocks() {}
}
