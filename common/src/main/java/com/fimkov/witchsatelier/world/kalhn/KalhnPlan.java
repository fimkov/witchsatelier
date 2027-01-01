package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.TownWays;
import com.mojang.serialization.DynamicOps;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.FluidState;

import java.lang.ref.SoftReference;

/**
 * Kalhn as it is before it stands anywhere: all its blocks, and who lives in it. It is the same town in every world, worked
 * out once when a world needs it. Read as blocks it lies round 0 0, the sea at 62.
 */
public final class KalhnPlan implements BlockGetter {
    public static final int SEA = 62;
    private static SoftReference<KalhnPlan> last = new SoftReference<>(null);

    public final KalhnTown town;
    public final KalhnFolk folk;

    private KalhnPlan() {
        long t = System.nanoTime();
        town = new KalhnTown(7);
        steps();
        folk = new KalhnFolk(this);
        // what hangs on who lives where
        KalhnFront.signs(town, folk);
        town.tables();
        WitchsAtelier.LOGGER.info("Kalhn: planned in {} ms, {}", (System.nanoTime() - t) / 1_000_000, town.count());
    }

    /**
     * A yard that lies two blocks under the street or over it, with no way in, gets a step at its edge: nobody is caught down there, and it
     * can be visited. Where it is the street that the step stands in, the street is wide there and no door is near.
     */
    private void steps() {
        KalhnTown.H any = town.houses().get(0);
        LongOpenHashSet on = TownWays.flood(this, new BlockPos(any.doorX - KalhnTown.C, SEA + any.floor + 1, any.doorZ - KalhnTown.C), 300), seen = new LongOpenHashSet();
        for (int x = 0; x < KalhnTown.N; x++) for (int z = 0; z < KalhnTown.N; z++) {
            if (town.use[KalhnTown.at(x, z)] != KalhnTown.YARD) continue;
            BlockPos p = new BlockPos(x - KalhnTown.C, SEA + 1 + Math.round(town.ground[KalhnTown.at(x, z)]), z - KalhnTown.C);
            if (Double.isNaN(TownWays.floor(this, p)) || on.contains(p.asLong()) || seen.contains(p.asLong())) continue;
            LongOpenHashSet yard = TownWays.flood(this, p, 40);
            seen.addAll(yard);
            if (yard.size() < 4) continue;
            BlockPos best = null;
            Direction to = null;
            int most = -1;
            for (long k : yard) for (Direction d : Direction.Plane.HORIZONTAL) for (int down = 0; down < 2; down++) {
                // the lower place takes the step, and it goes up towards the other
                BlockPos c = BlockPos.of(k), low = down == 0 ? c : c.relative(d).below(2), high = down == 0 ? c.relative(d).above(2) : c;
                Direction up = down == 0 ? d : d.getOpposite();
                if (!on.contains((down == 0 ? high : low).asLong()) || !(down == 0 ? yard : on).contains(low.relative(up.getOpposite()).asLong()) || !step(low, high)) continue;
                if (down == 1 && !broad(on, low, d)) continue;
                // by a wall it is least in the way
                int walls = 0;
                for (Direction e : Direction.Plane.HORIZONTAL) if (TownWays.solid(this, low.relative(e))) walls++;
                if (walls <= most) continue;
                best = low;
                to = up;
                most = walls;
            }
            if (best != null) set(best, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, to));
        }
    }

    /** Whether a step fits in the lower of these places, with level ground in both and room for a hat over them. */
    private boolean step(BlockPos low, BlockPos high) {
        for (int y = 0; y < 5; y++) if (!getBlockState(low.above(y)).isAir() || y > 1 && !getBlockState(high.above(y - 2)).isAir()) return false;
        return TownWays.floor(this, low) == low.getY() && TownWays.floor(this, high) == high.getY();
    }

    private boolean broad(LongOpenHashSet on, BlockPos p, Direction away) {
        for (int n = 1; n < 4; n++) if (!on.contains(p.relative(away, n).asLong())) return false;
        return BlockPos.betweenClosedStream(p.offset(-2, 0, -2), p.offset(2, 1, 2)).noneMatch(q -> getBlockState(q).getBlock() instanceof DoorBlock);
    }

    public static synchronized KalhnPlan get() {
        KalhnPlan p = last.get();
        if (p == null) last = new SoftReference<>(p = new KalhnPlan());
        return p;
    }

    private static volatile KalhnPlan ready;

    /** The plan if it has been worked out; otherwise that is begun beside the game, and one asks again later. */
    static KalhnPlan ifReady() {
        KalhnPlan p = ready;
        if (p == null) prepare(); else ready = null;
        return p;
    }

    private static final java.util.concurrent.atomic.AtomicBoolean AT_IT = new java.util.concurrent.atomic.AtomicBoolean();

    /** Works it out ahead of need, so that no chunk has to wait for it. */
    public static void prepare() {
        if (!AT_IT.compareAndSet(false, true)) return;
        Thread t = new Thread(() -> { try { ready = get(); } finally { AT_IT.set(false); } }, "Kalhn plan");
        t.setDaemon(true);
        t.start();
    }

    void set(BlockPos p, BlockState s) { town.set(p.getX() + KalhnTown.C, p.getY() - SEA, p.getZ() + KalhnTown.C, s); }

    /** Whether nothing is above this cell. */
    boolean open(BlockPos p) {
        for (int y = p.getY() + 1; y < SEA + KalhnTown.HIGH; y++) if (!getBlockState(new BlockPos(p.getX(), y, p.getZ())).isAir()) return false;
        return true;
    }

    @Override
    public BlockState getBlockState(BlockPos p) {
        BlockState s = town.get(p.getX() + KalhnTown.C, p.getY() - SEA, p.getZ() + KalhnTown.C);
        return s != null ? s : (p.getY() <= SEA ? Blocks.WATER : Blocks.AIR).defaultBlockState();
    }

    @Override
    public FluidState getFluidState(BlockPos p) { return getBlockState(p).getFluidState(); }

    @Override
    public BlockEntity getBlockEntity(BlockPos p) { return null; }

    @Override
    public int getHeight() { return 384; }

    @Override
    public int getMinBuildHeight() { return -64; }

    // ------------------------------------------------------------------------------------------------ into a world

    /** The cell of the pier beside the gangway when the ferry lies {@code run} blocks south of its landing at the town. */
    public BlockPos pier(int cx, int cz, int run) {
        int[] b = town.bell();
        return new BlockPos(b[0] - KalhnTown.C + cx + 2, b[1] + SEA, b[2] - KalhnTown.C + cz + run);
    }

    public static BoundingBox bounds(int cx, int cz) {
        return new BoundingBox(cx - KalhnTown.C, SEA + KalhnTown.LOW, cz - KalhnTown.C, cx - KalhnTown.C + KalhnTown.N - 1, SEA + KalhnTown.HIGH - 1, cz - KalhnTown.C + KalhnTown.N - 1);
    }

    /** The storeys with next to nothing in them, for the tests. */
    public java.util.List<String> bare() {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (KalhnTown.H h : town.houses()) for (int f = h.base; f + KalhnTown.STOREY <= h.top; f += KalhnTown.STOREY) {
            int things = 0, room = (h.x1 - h.x0 - 1) * (h.z1 - h.z0 - 1);
            for (int x = h.x0 + 1; x < h.x1; x++) for (int z = h.z0 + 1; z < h.z1; z++) { BlockState s = town.get(x, f + 1, z); if (s != null && !s.isAir()) things++; }
            if (things < Math.min(4, room / 4 + 1)) out.add((h.x0 - KalhnTown.C) + ".." + (h.x1 - KalhnTown.C) + " " + (62 + f) + " " + (h.z0 - KalhnTown.C) + ".." + (h.z1 - KalhnTown.C) + ": " + things + " things, door " + h.side + ", ground floor " + (62 + h.floor));
        }
        return out;
    }

    /** Builds what of the town lies within {@code box}, its middle at {@code cx cz}. */
    public void build(WorldGenLevel l, int cx, int cz, BoundingBox box) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int ox = cx - KalhnTown.C, oz = cz - KalhnTown.C;
        int x0 = Math.max(0, box.minX() - ox), x1 = Math.min(KalhnTown.N - 1, box.maxX() - ox), z0 = Math.max(0, box.minZ() - oz), z1 = Math.min(KalhnTown.N - 1, box.maxZ() - oz);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            // the rock goes down to the bottom of the sea
            if (town.get(x, KalhnTown.LOW, z) != null) for (int y = SEA + KalhnTown.LOW - 1; y > l.getMinBuildHeight(); y--) {
                p.set(ox + x, y, oz + z);
                if (l.getFluidState(p).isEmpty() && !l.getBlockState(p).isAir()) break;
                l.setBlock(p, Blocks.STONE.defaultBlockState(), 18);
            }
            for (int y = KalhnTown.LOW; y < KalhnTown.HIGH; y++) {
                BlockState s = town.get(x, y, z);
                if (s == null || l.getBlockState(p.set(ox + x, SEA + y, oz + z)) == s) continue;
                l.setBlock(p, s, 18);
                if ((s.is(Blocks.CHEST) || s.is(Blocks.BARREL)) && l.getBlockEntity(p) instanceof RandomizableContainerBlockEntity c)
                    c.setLootTable(ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "chests/" + town.loot(x, y, z))), l.getSeed() ^ p.asLong() * 31);
            }
        }
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = 0; y < KalhnTown.HIGH; y++) {
            BlockState s = town.get(x, y, z);
            if (s == null || !KalhnTown.joins(s)) continue;
            // the neighbours in the next chunk may not stand yet
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int a = x + d.getStepX(), b = z + d.getStepZ();
                if (a >= x0 && a <= x1 && b >= z0 && b <= z1) continue;
                BlockState n = town.get(a, y, b);
                if (n != null && !n.hasBlockEntity() && !l.getBlockState(p.set(ox + a, SEA + y, oz + b)).is(n.getBlock())) l.setBlock(p, n, 18);
            }
            p.set(ox + x, SEA + y, oz + z);
            BlockState t = Block.updateFromNeighbourShapes(s, l, p);
            if (t != s) l.setBlock(p, t, 18);
        }
        BlockPos sign = new BlockPos(cx + KalhnShop.X0 - 1, SEA + KalhnShop.ONE + 4, cz + KalhnShop.Z0 + 13);
        if (box.isInside(sign)) write(l, sign, "", "The Starry", "Sword");
    }

    /** Writes on both sides of a sign, in a world or in one that is only being made. */
    static void write(WorldGenLevel l, BlockPos at, String... lines) {
        BlockEntity e = l.getBlockEntity(at);
        if (e == null) return;
        HolderLookup.Provider r = l.registryAccess();
        SignText t = new SignText();
        for (int i = 0; i < lines.length; i++) t = t.setMessage(i, Component.literal(lines[i]));
        DynamicOps<Tag> ops = r.createSerializationContext(NbtOps.INSTANCE);
        CompoundTag tag = e.saveWithoutMetadata(r);
        Tag text = SignText.DIRECT_CODEC.encodeStart(ops, t).getOrThrow();
        tag.put("front_text", text);
        tag.put("back_text", text.copy());
        e.loadWithComponents(tag, r);
        e.setChanged();
    }
}
