package com.fimkov.witchsatelier.world.labyrinth;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.MapCodec;
import net.minecraft.Util;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

/** Copies each chunk out of its city's {@link LabyrinthPlan}; between the cities there is nothing but rock. */
public final class LabyrinthGenerator extends ChunkGenerator {
    public static final MapCodec<LabyrinthGenerator> CODEC = Biome.CODEC.fieldOf("biome").xmap(LabyrinthGenerator::new, g -> g.biome).stable();
    /** So many plans are kept at hand, some seven megabytes each. */
    private static final int KEPT = 5;

    private final Holder<Biome> biome;
    private volatile long seed;
    private final Map<Labyrinths.Cell, CompletableFuture<LabyrinthPlan>> plans = new LinkedHashMap<>(16, 0.75f, true);

    /** What generating took so far, for the test that watches it. */
    public final AtomicLong chunks = new AtomicLong(), chunkNanos = new AtomicLong(), rockNanos = new AtomicLong(), rocks = new AtomicLong();

    private LabyrinthGenerator(Holder<Biome> biome) {
        super(new FixedBiomeSource(biome));
        this.biome = biome;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    /** Called once when the world is opened, before any chunk: this is where the world's seed is learnt. No structure is ever placed here. */
    @Override
    public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> sets, RandomState random, long seed) {
        this.seed = seed;
        synchronized (plans) { plans.clear(); }
        return ChunkGeneratorStructureState.createForFlat(random, seed, biomeSource, Stream.empty());
    }

    public CompletableFuture<LabyrinthPlan> plan(Labyrinths.Cell cell) {
        synchronized (plans) {
            var known = plans.get(cell);
            if (known != null && !known.isCompletedExceptionally()) return known;
            long own = cell.seed(seed);
            var made = CompletableFuture.supplyAsync(() -> {
                long t = System.nanoTime();
                LabyrinthPlan plan = LabyrinthPlan.make(own);
                WitchsAtelier.LOGGER.info("Labyrinth {} {} drawn up in {} ms: {} houses, {}", cell.x(), cell.z(), (System.nanoTime() - t) / 1000000, plan.houses, plan.quarters);
                return plan;
            }, Util.backgroundExecutor());
            plans.put(cell, made);
            if (plans.size() > KEPT) plans.remove(plans.keySet().iterator().next());
            return made;
        }
    }

    // ------------------------------------------------------------------------------------------------ blocks

    private static volatile BlockState[] states = new BlockState[0];

    /** The block state of a plan's number. */
    public static BlockState state(short id) {
        BlockState[] all = states;
        if (id >= all.length) states = all = CityBlocks.names().stream().map(LabyrinthGenerator::parse).toArray(BlockState[]::new);
        return all[id];
    }

    private static BlockState parse(String name) {
        try {
            return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), name, false).blockState();
        } catch (CommandSyntaxException e) {
            throw new IllegalStateException("No such block for the labyrinth: " + name, e);
        }
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
        int x = chunk.getPos().getMinBlockX(), z = chunk.getPos().getMinBlockZ();
        Labyrinths.Cell cell = Labyrinths.Cell.at(x, z);
        BlockPos corner = cell.corner();
        int cx = x - corner.getX() >> 4, cz = z - corner.getZ() >> 4;
        if (cx < 0 || cz < 0 || cx >= LabyrinthPlan.CHUNKS || cz >= LabyrinthPlan.CHUNKS)
            return CompletableFuture.supplyAsync(() -> {
                long t = System.nanoTime();
                for (int k = 0; k < chunk.getSectionsCount(); k++) whole(chunk, k, k < 3 ? ModBlocks.LABYRINTH_DEEP_ROCK.get().defaultBlockState() : ModBlocks.LABYRINTH_ROCK.get().defaultBlockState());
                heights(chunk);
                rockNanos.addAndGet(System.nanoTime() - t);
                rocks.incrementAndGet();
                return chunk;
            }, Util.backgroundExecutor());
        return plan(cell).thenApplyAsync(plan -> {
            long t = System.nanoTime();
            copy(plan, chunk, corner, cx, cz);
            chunkNanos.addAndGet(System.nanoTime() - t);
            chunks.incrementAndGet();
            return chunk;
        }, Util.backgroundExecutor());
    }

    /** One block through a whole section, which then holds nothing but the name of it. */
    private void whole(ChunkAccess chunk, int k, BlockState what) {
        if (what.isAir()) return;
        LevelChunkSection old = chunk.getSection(k);
        chunk.getSections()[k] = new LevelChunkSection(new net.minecraft.world.level.chunk.PalettedContainer<>(net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY, what,
                net.minecraft.world.level.chunk.PalettedContainer.Strategy.SECTION_STATES), old.getBiomes());
    }

    private void copy(LabyrinthPlan plan, ChunkAccess chunk, BlockPos corner, int cx, int cz) {
        for (int k = 0; k < chunk.getSectionsCount(); k++) {
            int y0 = chunk.getMinBuildHeight() + k * 16;
            if (y0 < LabyrinthPlan.BOTTOM) { whole(chunk, k, ModBlocks.LABYRINTH_DEEP_ROCK.get().defaultBlockState()); continue; }
            if (y0 >= LabyrinthPlan.TOP) { whole(chunk, k, ModBlocks.LABYRINTH_ROCK.get().defaultBlockState()); continue; }
            LabyrinthPlan.Part from = plan.part(cx, y0 - LabyrinthPlan.BOTTOM >> 4, cz);
            if (from.whole()) { whole(chunk, k, state(from.at(0, 0, 0))); continue; }
            LevelChunkSection section = chunk.getSection(k);
            section.acquire();
            try {
                for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                    short b = from.at(x, y, z);
                    if (b != CityBlocks.AIR) section.setBlockState(x, y, z, state(b), false);
                }
            } finally {
                section.release();
            }
        }
        heights(chunk);
        for (LabyrinthPlan.Held h : plan.held) if (h.x() >> 4 == cx && h.z() >> 4 == cz) chunk.setBlockEntityNbt(holding(h, corner));
        if (chunk instanceof ProtoChunk proto) for (LabyrinthPlan.Laid l : plan.laid) if (l.x() >> 4 == cx && l.z() >> 4 == cz) proto.addEntity(lying(l, corner));
    }

    private static void heights(ChunkAccess chunk) {
        Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG));
    }

    private static CompoundTag holding(LabyrinthPlan.Held h, BlockPos corner) {
        CompoundTag tag = new CompoundTag();
        String block = h.block().replaceAll("\\[.*", "");
        tag.putString("id", "minecraft:" + block);
        tag.putInt("x", corner.getX() + h.x());
        tag.putInt("y", h.y());
        tag.putInt("z", corner.getZ() + h.z());
        if (block.equals("decorated_pot")) {
            if (!h.items().isEmpty()) tag.put("item", stack(h.items().get(0)));
            return tag;
        }
        ListTag items = new ListTag();
        for (int i = 0; i < h.items().size(); i++) {
            if (h.items().get(i).count() == 0) continue;
            CompoundTag one = stack(h.items().get(i));
            one.putByte("Slot", (byte) i);
            items.add(one);
        }
        tag.put("Items", items);
        return tag;
    }

    private static CompoundTag stack(LabyrinthPlan.Stack s) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:" + s.item());
        tag.putInt("count", s.count());
        return tag;
    }

    /** A thing on a table is an item in a frame nobody sees. */
    private static CompoundTag lying(LabyrinthPlan.Laid l, BlockPos corner) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:item_frame");
        int x = corner.getX() + l.x(), z = corner.getZ() + l.z();
        ListTag pos = new ListTag();
        pos.add(DoubleTag.valueOf(x + 0.5));
        pos.add(DoubleTag.valueOf(l.y() + 0.03125));
        pos.add(DoubleTag.valueOf(z + 0.5));
        tag.put("Pos", pos);
        tag.putInt("TileX", x);
        tag.putInt("TileY", l.y());
        tag.putInt("TileZ", z);
        tag.putByte("Facing", (byte) Direction.UP.get3DDataValue());
        tag.putBoolean("Invisible", true);
        tag.putByte("ItemRotation", (byte) l.turn());
        tag.put("Item", stack(new LabyrinthPlan.Stack(l.item(), 1)));
        return tag;
    }

    // ------------------------------------------------------------------------------------------------ what other generators do besides

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {}

    @Override
    public void applyCarvers(WorldGenRegion level, long seed, RandomState random, BiomeManager biomes, StructureManager structures, ChunkAccess chunk, GenerationStep.Carving step) {}

    @Override
    public void buildSurface(WorldGenRegion level, StructureManager structures, RandomState random, ChunkAccess chunk) {}

    @Override
    public void spawnOriginalMobs(WorldGenRegion level) {}

    @Override
    public int getGenDepth() {
        return 160;
    }

    @Override
    public int getSeaLevel() {
        return -63;
    }

    @Override
    public int getMinY() {
        return 0;
    }

    private BlockState block(int x, int y, int z) {
        Labyrinths.Cell cell = Labyrinths.Cell.at(x, z);
        BlockPos c = cell.corner();
        int px = x - c.getX(), pz = z - c.getZ();
        if (px < 0 || pz < 0 || px >= LabyrinthPlan.SIZE || pz >= LabyrinthPlan.SIZE) return (y < 48 ? ModBlocks.LABYRINTH_DEEP_ROCK : ModBlocks.LABYRINTH_ROCK).get().defaultBlockState();
        return state(plan(cell).join().at(px, y, pz));
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        for (int y = Math.min(level.getMaxBuildHeight(), 160) - 1; y >= level.getMinBuildHeight(); y--) if (type.isOpaque().test(block(x, y, z))) return y + 1;
        return level.getMinBuildHeight();
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        BlockState[] column = new BlockState[level.getHeight()];
        for (int k = 0; k < column.length; k++) column[k] = block(x, level.getMinBuildHeight() + k, z);
        return new NoiseColumn(level.getMinBuildHeight(), column);
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos) {
        Labyrinths.Cell cell = Labyrinths.Cell.at(pos);
        info.add("Labyrinth " + cell.x() + " " + cell.z() + ", " + pos.subtract(cell.corner()).toShortString());
    }
}
