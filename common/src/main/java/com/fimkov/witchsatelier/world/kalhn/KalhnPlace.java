package com.fimkov.witchsatelier.world.kalhn;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.LevelEvent;
import com.fimkov.witchsatelier.platform.event.ServerStoppedEvent;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.saveddata.SavedData;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Where Kalhn lies in a world. There is one, in a sea without ice, a mild one if there is any, with open water all round it and a real shore to the south that a
 * ferry can go to. The place is looked for beside the game when the overworld is first loaded, only where nothing has been generated yet,
 * so that worlds from before the town get theirs too, and it is remembered.
 */
public final class KalhnPlace {
    private KalhnPlace() {}

    /** {@code cx cz}: the middle of the town; {@code pier}: the cell beside the gangway at the shore; {@code land}: where the shore begins (z). */
    public record Site(long seed, int cx, int cz, BlockPos pier, int land, int run, int floor) {
        public ChunkPos town() { return new ChunkPos(cx >> 4, cz >> 4); }

        public ChunkPos shore() { return new ChunkPos(pier.getX() >> 4, land >> 4); }
    }

    /** From the middle of the town to the cell on its landing over against the bell. */
    static final int LANDING_X = 2, LANDING_Z = 116;
    /** How near to the spawn it may be, and how far off at most. */
    private static final int NEAR = 900, FAR = 16000;
    /** Within this much a lesser sea is better than a good one beyond it. */
    private static final int EASY = 5000;
    /** The shortest and the longest way of the ferry: one is to see the town from the shore. */
    private static final int RUN_LEAST = 64, RUN_MOST = 130;
    private static final String NAME = "witchsatelier_kalhn";

    private static volatile Site here;
    private static CompletableFuture<Optional<Site>> search;

    public static BlockPos landing(int cx, int cz) { return new BlockPos(cx + LANDING_X, KalhnPlan.SEA + 2, cz + LANDING_Z); }

    /** Whether people live there already: then it is there, whatever the settings say. */
    static volatile boolean lived;

    /** The place in the world that is loaded, or null, also if there is to be none. */
    public static Site of(long seed) {
        Site s = here;
        return s != null && s.seed == seed && (lived || wanted()) ? s : null;
    }

    /** For the tests. */
    public static Site debugSite(Site s, boolean people) {
        Site was = here;
        here = s;
        lived = people;
        return was;
    }

    private static boolean wanted() { return ServerConfig.get(ServerConfig.KALHN); }

    /** Looks for it if that has not been done, as when it is turned on in a world that went without. */
    static void seek(ServerLevel l) {
        if (search == null && !data(l).sought && wanted()) open(l);
    }

    public static void register() {
        Events.on(LevelEvent.Load.class, e -> { if (e.getLevel() instanceof ServerLevel l && l.dimension() == Level.OVERWORLD) open(l); });
        Events.on(ServerStoppedEvent.class, e -> { here = null; search = null; lived = false; });
        KalhnKeeper.register();
    }

    /** A place somebody left; whichever clock gets there first, as nights are slept through and the day may be set back. */
    record Gone(CompoundTag place, long day, long time) {
        /** How long somebody new could have come, below 0 as long as it is too early. */
        long due(ServerLevel l) { return Math.max(l.getDayTime() - day, l.getGameTime() - time); }
    }

    static final class Data extends SavedData {
        Site site;
        /** Whether the search is over, whether the people live there, and when somebody was last by. */
        boolean sought, peopled;
        long last;
        /** The places of those who died, each with the time of day and of the world at which somebody new comes for it. */
        final java.util.List<Gone> gone = new java.util.ArrayList<>();

        static Data load(CompoundTag t, HolderLookup.Provider r) {
            Data d = new Data();
            d.sought = t.getBoolean("Sought");
            d.peopled = t.getBoolean("Peopled");
            d.last = t.getLong("Last");
            for (net.minecraft.nbt.Tag g : t.getList("Gone", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                CompoundTag c = (CompoundTag) g;
                d.gone.add(new Gone(c.getCompound("Place"), c.getLong("Day"), c.getLong("Time")));
            }
            if (t.contains("X")) d.site = new Site(t.getLong("Seed"), t.getInt("X"), t.getInt("Z"), BlockPos.of(t.getLong("Pier")), t.getInt("Land"), t.getInt("Run"), t.getInt("Floor"));
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
            t.putBoolean("Sought", sought);
            t.putBoolean("Peopled", peopled);
            t.putLong("Last", last);
            net.minecraft.nbt.ListTag all = new net.minecraft.nbt.ListTag();
            for (Gone g : gone) {
                CompoundTag c = new CompoundTag();
                c.put("Place", g.place);
                c.putLong("Day", g.day);
                c.putLong("Time", g.time);
                all.add(c);
            }
            t.put("Gone", all);
            if (site != null) {
                t.putLong("Seed", site.seed);
                t.putInt("X", site.cx);
                t.putInt("Z", site.cz);
                t.putLong("Pier", site.pier.asLong());
                t.putInt("Land", site.land);
                t.putInt("Run", site.run);
                t.putInt("Floor", site.floor);
            }
            return t;
        }
    }

    static Data data(ServerLevel l) { return l.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Data::new, Data::load, null), NAME); }

    private static void open(ServerLevel l) {
        Data d = data(l);
        here = d.site;
        lived = d.peopled;
        search = null;
        if (d.sought || !wanted() || !l.getServer().getWorldData().worldGenOptions().generateStructures()) return;
        search = new CompletableFuture<>();
        Search s = new Search(l);
        var to = search;
        Thread t = new Thread(() -> {
            try { to.complete(Optional.ofNullable(s.run())); }
            catch (Throwable e) { to.completeExceptionally(e); }
        }, "Kalhn search");
        t.setDaemon(true);
        t.start();
    }

    /** Takes over what the search has found, once it is through. */
    static void found(ServerLevel l) {
        if (search == null || !search.isDone()) return;
        var s = search;
        search = null;
        if (s.isCompletedExceptionally()) { s.exceptionally(e -> { WitchsAtelier.LOGGER.error("Kalhn: no place could be looked for", e); return null; }); return; }
        Data d = data(l);
        d.site = s.join().orElse(null);
        d.sought = true;
        d.setDirty();
        here = d.site;
        WitchsAtelier.LOGGER.info("Kalhn: {}", d.site == null ? "no sea for it in this world" : "lies at " + d.site.cx + " " + d.site.cz + ", its ferry at " + d.site.pier.toShortString());
    }

    /** Where it would be in an untouched world of the ordinary kind with this seed. */
    public static Site tried(ServerLevel l, long seed, Path none) {
        RegistryAccess r = l.registryAccess();
        ChunkGenerator gen = WorldPresets.createNormalWorldDimensions(r).overworld();
        RandomState random = RandomState.create(((NoiseBasedChunkGenerator) gen).generatorSettings().value(), r.lookupOrThrow(Registries.NOISE), seed);
        return new Search(gen, random, gen.createState(r.lookupOrThrow(Registries.STRUCTURE_SET), random, seed), r, LevelHeightAccessor.create(-64, 384), BlockPos.ZERO, none).run();
    }

    private static final class Search {
        private static final int STEP = 64, WIDE = 4;
        private final ChunkGenerator gen;
        private final RandomState random;
        private final ChunkGeneratorStructureState structures;
        private final RegistryAccess registries;
        private final LevelHeightAccessor high;
        private final BlockPos spawn;
        private final Long2ByteOpenHashMap seas = new Long2ByteOpenHashMap();
        private final Path regions;
        /** Whether a cold sea will do, and how many steps the sea must reach to every side of the middle. */
        private boolean cold;
        private int wide = 3;

        Search(ServerLevel l) {
            this(l.getChunkSource().getGenerator(), l.getChunkSource().randomState(), l.getChunkSource().getGeneratorState(), l.registryAccess(), l, l.getSharedSpawnPos(),
                     DimensionType.getStorageFolder(l.dimension(), l.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)).resolve("region"));
        }

        Search(ChunkGenerator gen, RandomState random, ChunkGeneratorStructureState structures, RegistryAccess registries, LevelHeightAccessor high, BlockPos spawn, Path regions) {
            this.gen = gen;
            this.random = random;
            this.structures = structures;
            this.registries = registries;
            this.high = high;
            this.spawn = spawn;
            this.regions = regions;
        }

        Site run() {
            if (gen.getSeaLevel() != KalhnPlan.SEA + 1 || gen.getBiomeSource().possibleBiomes().stream().noneMatch(b -> b.is(BiomeTags.IS_OCEAN))) return null;
            // a wide mild sea is best; where there is none, a cold one does, and then one that is hardly wider than the town
            for (int band = 0; band < 2; band++) for (int less = 0; less < 3; less++) {
                cold = less > 0;
                wide = less > 1 ? 2 : 3;
                seas.clear();
                Site s = band == 0 ? look(NEAR, EASY) : look(EASY, FAR);
                if (s != null) return s;
            }
            return null;
        }

        private Site look(int near, int far) {
            int sx = spawn.getX() >> 6, sz = spawn.getZ() >> 6;
            // a sea wide enough for the town covers some place of a wide mesh, so only those are looked at closely
            for (int r = near / STEP / WIDE; r < far / STEP / WIDE; r++) for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j += Math.abs(i) == r || r == 0 ? 1 : 2 * r) {
                int x = (sx + i * WIDE) * STEP + 8, z = (sz + j * WIDE) * STEP + 8;
                if (!sea(x, z)) continue;
                int fine = wide > 2 ? 1 : 2;
                for (int a = 0; a < WIDE * fine; a++) for (int b = 0; b < WIDE * fine; b++) {
                    Site s = at(x + (a - fine) * STEP / fine, z + (b - fine) * STEP / fine);
                    if (s != null) return s;
                }
            }
            return null;
        }

        private Holder<Biome> biome(int x, int z) { return gen.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(60), QuartPos.fromBlock(z), random.sampler()); }

        /** An ocean without ice, and a mild one if that is asked for. */
        private boolean sea(int x, int z) {
            long k = ChunkPos.asLong(x, z);
            byte b = seas.get(k);
            if (b == 0) {
                Holder<Biome> h = biome(x, z);
                b = (byte) (h.is(BiomeTags.IS_OCEAN) && !h.unwrapKey().map(q -> q.location().getPath()).orElse("").matches(cold ? ".*frozen.*" : ".*(cold|frozen).*") ? 1 : 2);
                seas.put(k, b);
            }
            return b == 1;
        }

        /** The first free cell over the ground, or over the bottom of the sea. */
        private int ground(int x, int z) { return gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, high, random); }

        private Site at(int cx, int cz) {
            if (!sea(cx, cz)) return null;
            for (int q = wide; q > 0; q--) for (int a = -q; a <= q; a++) for (int b = -q; b <= q; b += Math.abs(a) == q ? 1 : 2 * q)
                // the town is round, so where there is little sea its corners may be land
                if ((wide > 2 || a * a + b * b < 6) && !sea(cx + a * STEP, cz + b * STEP)) return null;
            // a shore over against the gate, not too far off
            int px = cx + LANDING_X, from = cz + LANDING_Z, z = from + RUN_LEAST;
            while (z < from + RUN_MOST + 24 && biome(px, z).is(BiomeTags.IS_OCEAN)) z += 8;
            if (z >= from + RUN_MOST + 24) return null;
            int land = z - 24;
            int beyond = Math.max(z + 40, from + RUN_MOST + 14);
            while (land < beyond && ground(px, land) <= KalhnPlan.SEA) land += 4;
            while (land > z - 28 && ground(px, land - 1) > KalhnPlan.SEA) land--;
            if (land >= beyond || land <= z - 28) return null;
            // it stays land, and one can walk up it
            int was = ground(px, land);
            for (int d = 3; d <= 21; d += 3) {
                int g = ground(px, land + d);
                if (g <= KalhnPlan.SEA || g > KalhnPlan.SEA + 9 || Math.abs(g - was) > 3) return null;
                was = g;
            }
            int floor = ground(px - 7, land + 4);
            if (floor <= KalhnPlan.SEA || floor > KalhnPlan.SEA + 7 || ground(px + 8, land + 9) <= KalhnPlan.SEA) return null;
            floor = Math.max(floor, KalhnPlan.SEA + 2);
            // water under the boat where it lies, as near to the shore as there is
            int pier = land - 12;
            for (int k = 0; !lies(px, pier); k++) { if (k == 5) return null; pier -= 5; }
            int run = pier - from;
            if (run < RUN_LEAST || run > RUN_MOST) return null;
            for (int s = 6; s < run; s += 12) if (ground(px + 3, from + s) > 60 || ground(px + 9, from + s) > 60) return null;
            for (int a = -112; a <= 112; a += 56) for (int b = -112; b <= 112; b += 56) if ((wide > 2 || a * a + b * b < 130 * 130) && ground(cx + a, cz + b) > 60) return null;
            // no elder guardians in the cellar, no village on the pier
            ChunkPos c = new ChunkPos(cx >> 4, cz >> 4);
            if (near(BuiltinStructureSets.OCEAN_MONUMENTS, c, 10) || near(BuiltinStructureSets.VILLAGES, new ChunkPos(px >> 4, land >> 4), 4) || !fresh(cx, cz, land)) return null;
            return new Site(structures.getLevelSeed(), cx, cz, new BlockPos(px, KalhnPlan.SEA + 2, pier), land, run, floor);
        }

        private boolean lies(int px, int z) {
            for (int a = 2; a <= 10; a += 4) for (int b = -8; b <= 8; b += 8) if (ground(px + a, z + b) > 60) return false;
            return true;
        }

        private boolean near(ResourceKey<StructureSet> of, ChunkPos c, int range) {
            return registries.registryOrThrow(Registries.STRUCTURE_SET).getHolder(of).filter(h -> structures.possibleStructureSets().contains(h) && structures.hasStructureChunkInRange(h, c.x, c.z, range)).isPresent();
        }

        /** Whether nothing there, nor so near that it already knows which structures reach it, has been generated. */
        private boolean fresh(int cx, int cz, int land) {
            int far = KalhnTown.C + 160;
            for (int x = cx - far >> 9; x <= cx + far >> 9; x++) for (int z = cz - far >> 9; z <= land + 180 >> 9; z++) if (Files.exists(regions.resolve("r." + x + "." + z + ".mca"))) return false;
            return true;
        }
    }
}
