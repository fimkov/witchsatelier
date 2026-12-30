package com.fimkov.witchsatelier.util;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Blocks a spell or an artifact puts in the world for a while: Tent Staff domes, Raincleaver pockets, Vapor Bubble
 * water, moving Lantern light, and (as {@link #hold held} blocks with no time limit) the earth walls, pillars, water and
 * light a lasting spell keeps up while it runs.
 * <p>
 * Every entry is saved with its level, so a server that crashes or is killed leaves none of them behind for good: on
 * the next load each one whose block is still the placed one is put back, as soon as its chunk is loaded. Entries are
 * kept in a hash map by position with a queue of expiry times, so setting, extending and the per-tick sweep cost the
 * same however many entries a level holds.
 */
public final class TimedBlocks {
    /** {@code until} of a held block: it stays until its spell lets it go. */
    private static final long HELD = Long.MAX_VALUE;
    private static final String NAME = "witchsatelier_timed_blocks";

    private static final class Entry {
        final long pos;
        final BlockState placed, original;
        long until;
        /** Put back only while no creature stands in the block (else wait a second and look again). */
        boolean whenClear;

        Entry(long pos, BlockState placed, BlockState original, long until) {
            this.pos = pos;
            this.placed = placed;
            this.original = original;
            this.until = until;
        }
    }

    private record Due(long until, long pos) {}

    /** One level's entries, saved with the level. */
    public static final class Data extends SavedData {
        private final Long2ObjectMap<Entry> entries = new Long2ObjectOpenHashMap<>();
        private final PriorityQueue<Due> queue = new PriorityQueue<>((a, b) -> Long.compare(a.until, b.until));
        /** Due entries whose chunk is not loaded, by chunk: put back when the chunk loads. */
        private final Long2ObjectMap<LongList> waiting = new Long2ObjectOpenHashMap<>();
        /** Chunks loaded since the last tick that have waiting entries. */
        private final LongList ready = new LongArrayList();

        private void put(Entry e) {
            entries.put(e.pos, e);
            if (e.until != HELD) queue.add(new Due(e.until, e.pos));
            setDirty();
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            ListTag list = new ListTag();
            for (Entry e : entries.values()) {
                CompoundTag t = new CompoundTag();
                t.putLong("pos", e.pos);
                t.put("placed", NbtUtils.writeBlockState(e.placed));
                t.put("original", NbtUtils.writeBlockState(e.original));
                t.putLong("until", e.until);
                if (e.whenClear) t.putBoolean("clear", true);
                list.add(t);
            }
            tag.put("entries", list);
            return tag;
        }

        private static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            Data d = new Data();
            var blocks = registries.lookupOrThrow(Registries.BLOCK);
            for (Tag raw : tag.getList("entries", Tag.TAG_COMPOUND)) {
                CompoundTag t = (CompoundTag) raw;
                long until = t.getLong("until");
                // a held block outlived its spell (the server stopped without stopping it): put it back now
                if (until == HELD) until = 0;
                Entry e = new Entry(t.getLong("pos"), NbtUtils.readBlockState(blocks, t.getCompound("placed")),
                        NbtUtils.readBlockState(blocks, t.getCompound("original")), until);
                e.whenClear = t.getBoolean("clear");
                d.put(e);
            }
            return d;
        }
    }

    private static final SavedData.Factory<Data> FACTORY = new SavedData.Factory<>(Data::new, Data::load, null);
    private static final Map<ResourceKey<Level>, Data> LOADED = new HashMap<>();

    private TimedBlocks() {}

    private static Data data(ServerLevel level) {
        Data d = LOADED.get(level.dimension());
        if (d == null) {
            d = level.getDataStorage().computeIfAbsent(FACTORY, NAME);
            LOADED.put(level.dimension(), d);
        }
        return d;
    }

    /** On level load: reads what the last run left, so the sweep puts it back. */
    public static void onLoad(ServerLevel level) {
        LOADED.remove(level.dimension());
        data(level);
    }

    /** Sets {@code state} at {@code pos} for {@code ticks}; the block that was there comes back after. */
    public static void set(ServerLevel level, BlockPos pos, BlockState state, int ticks) {
        Data d = data(level);
        long key = pos.asLong();
        Entry old = d.entries.get(key);
        BlockState original = old != null ? old.original : level.getBlockState(pos);
        level.setBlock(pos, state, 2);
        d.put(new Entry(key, state, original, level.getGameTime() + ticks));
    }

    /**
     * Puts {@code state} back at {@code pos} soon, where the block is still {@code now} (the air something left) and
     * no creature stands in it; in a chunk that is not loaded, when it loads. For blocks whose breaker is gone before
     * it could put them back itself (a knight's corridor).
     */
    public static void restoreLater(ServerLevel level, BlockPos pos, BlockState now, BlockState state) {
        Data d = data(level);
        long key = pos.asLong();
        if (d.entries.containsKey(key)) return;
        Entry e = new Entry(key, now, state, level.getGameTime() + 20);
        e.whenClear = true;
        d.put(e);
    }

    public static boolean extend(ServerLevel level, BlockPos pos, int ticks) {
        return extend(level, pos, ticks, false);
    }

    public static boolean extend(ServerLevel level, BlockPos pos, int ticks, boolean onlyCleared) {
        Data d = LOADED.get(level.dimension());
        if (d == null) return false;
        Entry e = d.entries.get(pos.asLong());
        if (e == null || e.until == HELD) return false;
        if (onlyCleared && !e.placed.isAir()) return false;
        if (level.getBlockState(pos) != e.placed) return false;
        // the queue keeps the old time: when it comes up, the sweep finds the later one and queues that
        e.until = Math.max(e.until, level.getGameTime() + ticks);
        d.setDirty();
        return true;
    }

    /**
     * Notes a block a lasting spell has just placed at {@code pos} and keeps up itself (it takes it away when it
     * stops: see {@link #release}). It is saved, so a crash does not leave it; on the next load it goes back to
     * {@code original}. A position already timed by something else is left to that entry.
     */
    public static void hold(ServerLevel level, BlockPos pos, BlockState placed, BlockState original) {
        Data d = data(level);
        long key = pos.asLong();
        if (d.entries.containsKey(key)) return;
        d.put(new Entry(key, placed, original, HELD));
    }

    /** Forgets a held block: its spell has taken it away (or left it on purpose). */
    public static void release(ServerLevel level, BlockPos pos) {
        Data d = LOADED.get(level.dimension());
        if (d == null) return;
        long key = pos.asLong();
        Entry e = d.entries.get(key);
        if (e != null && e.until == HELD) {
            d.entries.remove(key);
            d.setDirty();
        }
    }

    /**
     * Whether {@code state} at {@code pos} is a block put there for a while (timed or held), not a block of the world.
     */
    public static boolean isTemporary(ServerLevel level, BlockPos pos, BlockState state) {
        Data d = LOADED.get(level.dimension());
        if (d == null) return false;
        Entry e = d.entries.get(pos.asLong());
        return e != null && e.placed == state;
    }

    /**
     * Puts the block timed at {@code pos} back right away, as if its time were up; where its chunk is not loaded, as
     * soon as it is.
     */
    public static void clear(ServerLevel level, BlockPos pos) {
        Data d = LOADED.get(level.dimension());
        if (d == null) return;
        long key = pos.asLong();
        Entry e = d.entries.get(key);
        if (e == null) return;
        if (!level.isLoaded(pos)) {
            e.until = 0;
            d.queue.add(new Due(0, key));
            d.setDirty();
            return;
        }
        if (level.getBlockState(pos) == e.placed) level.setBlock(pos, e.original, 3);
        d.entries.remove(key);
        d.setDirty();
    }

    /** Moving blocks already followed, so a second piston firing in the same tick does not move an entry twice. */
    private static final java.util.Set<net.minecraft.world.level.block.piston.PistonMovingBlockEntity> FOLLOWED =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /**
     * A piston at {@code piston} has just moved blocks (they are moving blocks for the next two ticks): entries of the
     * blocks it took along go with them, keeping their time and still counting as conjured where they land, so they
     * still drop nothing and still go when their time is up. There they go to air (to what a timed entry already
     * there would have put back, such as the water of a Raincleaver pocket the block was pushed into), not to what was
     * under them where they were first raised: that place is left to whatever is put there next. Blocks a piston
     * breaks instead of pushing drop nothing either (see the drops listener) and their entries lapse.
     *
     * @return for each held block that moved, its old and new place, so the spell keeping it can follow it
     */
    public static List<BlockPos[]> onPistonMoved(ServerLevel level, BlockPos piston) {
        Data d = LOADED.get(level.dimension());
        if (d == null || d.entries.isEmpty()) return List.of();
        List<Entry> from = new ArrayList<>();
        List<BlockPos> to = new ArrayList<>();
        ChunkPos c = new ChunkPos(piston);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (!level.hasChunk(c.x + dx, c.z + dz)) continue;
            for (var be : level.getChunk(c.x + dx, c.z + dz).getBlockEntities().values()) {
                if (!(be instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity m) || m.isSourcePiston()
                        || m.getProgress(1) != 0 || !FOLLOWED.add(m)) continue;
                BlockPos at = m.getBlockPos();
                Entry e = d.entries.get(at.relative(m.getMovementDirection().getOpposite()).asLong());
                if (e == null || e.placed != m.getMovedState()) continue;
                from.add(e);
                to.add(at.immutable());
            }
        }
        if (from.isEmpty()) return List.of();
        // all taken up first, then all set down: in a row of pushed blocks each lands where the next one stood
        for (Entry e : from) d.entries.remove(e.pos);
        List<BlockPos[]> held = new ArrayList<>();
        for (int i = 0; i < from.size(); i++) {
            Entry e = from.get(i);
            long key = to.get(i).asLong();
            Entry there = d.entries.remove(key);
            BlockState back = there != null ? there.original : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
            d.put(new Entry(key, e.placed, back, e.until));
            if (e.until == HELD) held.add(new BlockPos[]{BlockPos.of(e.pos), to.get(i)});
        }
        d.setDirty();
        return held;
    }

    /** An entry taken up with its block by {@link #lift}. */
    public record Taken(BlockPos pos, BlockState placed, BlockState original, long until, boolean whenClear) {}

    /** Takes up the entries of {@code blocks}, which another mod is about to carry off (see {@link #settle}). */
    public static List<Taken> lift(ServerLevel level, java.util.Set<BlockPos> blocks) {
        Data d = LOADED.get(level.dimension());
        if (d == null || d.entries.isEmpty()) return List.of();
        List<Taken> out = new ArrayList<>();
        for (Entry e : List.copyOf(d.entries.values())) {
            BlockPos pos = BlockPos.of(e.pos);
            if (!blocks.contains(pos) || level.getBlockState(pos) != e.placed) continue;
            out.add(new Taken(pos, e.placed, e.original, e.until, e.whenClear));
            d.entries.remove(e.pos);
        }
        if (!out.isEmpty()) d.setDirty();
        return out;
    }

    /**
     * Sets down an entry whose block was carried to {@code to}, where it is now {@code placed}: it keeps its time and
     * still counts as conjured. A block of the world it stood in for (a deck turned to magma) went along too, turned to
     * {@code original}; what merely gave way to it (air, water, grass) stayed behind, and air comes there.
     */
    public static void settle(ServerLevel level, Taken t, BlockPos to, BlockState placed, BlockState original) {
        boolean solid = !original.isAir() && original.getFluidState().isEmpty() && !original.canBeReplaced();
        Entry e = new Entry(to.asLong(), placed, solid ? original : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), t.until);
        e.whenClear = t.whenClear;
        data(level).put(e);
    }

    /** A chunk was loaded: entries waiting in it are put back on the next tick. */
    public static void onChunkLoad(ServerLevel level, ChunkPos chunk) {
        if (!level.getServer().isSameThread()) return; // the periodic look in tick() finds it
        Data d = LOADED.get(level.dimension());
        if (d != null && d.waiting.containsKey(chunk.toLong()) && !d.ready.contains(chunk.toLong())) d.ready.add(chunk.toLong());
    }

    public static void tick(ServerLevel level) {
        Data d = LOADED.get(level.dimension());
        if (d == null) return;
        // a load event can come before the chunk counts as loaded: look at the waiting chunks again now and then
        if (!d.waiting.isEmpty() && level.getGameTime() % 100 == 0) {
            for (long chunk : d.waiting.keySet()) {
                if (level.hasChunk(ChunkPos.getX(chunk), ChunkPos.getZ(chunk)) && !d.ready.contains(chunk)) d.ready.add(chunk);
            }
        }
        if (!d.ready.isEmpty()) {
            for (long chunk : d.ready.toLongArray()) {
                LongList list = d.waiting.remove(chunk);
                if (list != null) for (long key : list) d.queue.add(new Due(0, key));
            }
            d.ready.clear();
        }
        if (d.queue.isEmpty()) return;
        long now = level.getGameTime();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        while (!d.queue.isEmpty() && d.queue.peek().until <= now) {
            Due due = d.queue.poll();
            Entry e = d.entries.get(due.pos);
            if (e == null || e.until == HELD) continue;
            if (e.until > now) {
                // extended since it was queued
                if (e.until > due.until) d.queue.add(new Due(e.until, e.pos));
                continue;
            }
            at.set(e.pos);
            if (!level.isLoaded(at)) {
                d.waiting.computeIfAbsent(ChunkPos.asLong(at), k -> new LongArrayList()).add(e.pos);
                continue;
            }
            // still being moved by a piston: it lands in a tick or two
            if (level.getBlockState(at).is(net.minecraft.world.level.block.Blocks.MOVING_PISTON)) {
                e.until = now + 3;
                d.queue.add(new Due(e.until, e.pos));
                continue;
            }
            if (e.whenClear && level.getBlockState(at) == e.placed
                    && !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(at)).isEmpty()) {
                e.until = now + 20;
                d.queue.add(new Due(e.until, e.pos));
                continue;
            }
            if (level.getBlockState(at) == e.placed) level.setBlock(at, e.original, 3);
            d.entries.remove(e.pos);
            d.setDirty();
        }
    }

    /**
     * Puts back every timed block in a loaded chunk, on a server stop (before the world is saved). Blocks in chunks
     * that are not loaded are not loaded for this: they stay saved and go back on the next load. Spells have stopped
     * by now and released their held blocks; any still held are put back too.
     */
    public static void restoreAll(ServerLevel level) {
        Data d = LOADED.get(level.dimension());
        if (d == null) return;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        List<Entry> done = new ArrayList<>();
        for (Entry e : d.entries.values()) {
            at.set(e.pos);
            if (!level.isLoaded(at)) continue;
            if (level.getBlockState(at) == e.placed) level.setBlock(at, e.original, 2);
            done.add(e);
        }
        for (Entry e : done) d.entries.remove(e.pos);
        if (!done.isEmpty()) d.setDirty();
    }

    /** The level is gone: forget its entries here (they are in its save). */
    public static void onUnload(ServerLevel level) {
        LOADED.remove(level.dimension());
    }

    /**
     * For tests: what a restart after a crash sees. The level's entries go through their save format and are read
     * back as on a fresh load (held blocks are then due), replacing the live ones.
     */
    public static void reloadAsAfterCrash(ServerLevel level) {
        Data d = data(level);
        var registries = level.registryAccess();
        Data back = Data.load(d.save(new CompoundTag(), registries), registries);
        LOADED.put(level.dimension(), back);
    }

    /** How many entries a level holds (for tests). */
    public static int size(ServerLevel level) {
        Data d = LOADED.get(level.dimension());
        return d == null ? 0 : d.entries.size();
    }
}
