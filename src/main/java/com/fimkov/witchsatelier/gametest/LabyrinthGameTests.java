package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.DragonBreak;
import com.fimkov.witchsatelier.entity.DragonProbe;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.world.labyrinth.CityBlocks;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthGenerator;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan.Spot;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthSeal;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** The endless labyrinth: its plans for many seeds, and one whole city in the world. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class LabyrinthGameTests {
    private LabyrinthGameTests() {}

    private static final String BATCH = "labyrinth", ANY = "dragon_town";
    private static final int[] DX = {1, -1, 0, 0}, DZ = {0, 0, 1, -1};

    private static ServerLevel labyrinth(GameTestHelper h) {
        ServerLevel l = h.getLevel().getServer().getLevel(LabyrinthDragonEntity.LABYRINTH);
        if (l == null) h.fail("there is no labyrinth dimension");
        return l;
    }

    @GameTest(template = ANY, batch = BATCH, timeoutTicks = 1200)
    public static void aLabyrinthComesFromItsSeedAlone(GameTestHelper h) {
        LabyrinthPlan a = LabyrinthPlan.make(77), b = LabyrinthPlan.make(77), c = LabyrinthPlan.make(78);
        int other = 0;
        for (int x = 0; x < LabyrinthPlan.SIZE; x++) for (int z = 0; z < LabyrinthPlan.SIZE; z++) for (int y = LabyrinthPlan.BOTTOM; y < LabyrinthPlan.TOP; y++) {
            if (a.at(x, y, z) != b.at(x, y, z)) h.fail("one seed gave two cities, at " + x + " " + y + " " + z);
            if (a.at(x, y, z) != c.at(x, y, z)) other++;
        }
        if (other < 500000) h.fail("two seeds gave nearly the same city: " + other);
        if (!a.food.equals(b.food) || !a.arrivals.equals(b.arrivals) || !a.respawns.equals(b.respawns) || !a.held.equals(b.held) || !a.laid.equals(b.laid) || !a.streets.equals(b.streets) || !a.shafts.equals(b.shafts))
            h.fail("one seed gave two sets of places");
        h.succeed();
    }

    /** For a dozen seeds, all that later work and the people in it rely on. */
    @GameTest(template = ANY, batch = BATCH, timeoutTicks = 2400)
    public static void everyLabyrinthHasWhatItNeeds(GameTestHelper h) {
        double most = 0, all = 0;
        int n = 14;
        for (int seed = 100; seed < 100 + n; seed++) {
            long t = System.nanoTime();
            LabyrinthPlan p = LabyrinthPlan.make(seed * 0x5DEECE66DL);
            double ms = (System.nanoTime() - t) / 1e6;
            most = Math.max(most, ms);
            all += ms;
            check(h, p, "seed " + seed + ": ");
        }
        WitchsAtelier.LOGGER.info("[labyrinth] a plan takes {} ms on the average, {} at the most", Math.round(all / n), Math.round(most));
        h.succeed();
    }

    private static void check(GameTestHelper h, LabyrinthPlan p, String at) {
        if (p.arrivals.size() < 6 || p.respawns.size() < 8 || p.food.size() < 18) h.fail(at + "too few places: " + p.arrivals.size() + " " + p.respawns.size() + " " + p.food.size());
        if (p.food.stream().mapToInt(LabyrinthPlan.Food::points).sum() < 350) h.fail(at + "too little to eat");
        List<Spot> places = new ArrayList<>(p.arrivals);
        places.addAll(p.respawns);
        p.food.forEach(f -> places.add(f.at()));
        places.add(p.bed);
        // up the whole stair to the spell and past it, and in every gate
        places.addAll(p.climb);
        for (var g : p.gates) places.add(new Spot(g.x() - DX[g.side()] * 5, g.y(), g.z() - DZ[g.side()] * 5));
        for (Spot s : places) if (!p.walked(s)) h.fail(at + "nobody can walk to " + s);
        for (Spot s : p.arrivals) {
            if (Math.hypot(s.x() - p.bed.x(), s.z() - p.bed.z()) < 60) h.fail(at + "people come in beside the dragon at " + s);
            boolean roof = false;
            for (int y = s.y() + 2; y < s.y() + 30; y++) roof |= p.at(s.x(), y, s.z()) != CityBlocks.AIR;
            if (!roof) h.fail(at + "people come in under the open at " + s);
        }
        // the mason has been over every wall
        List<String> kinds = CityBlocks.names();
        for (int x = 0; x < LabyrinthPlan.SIZE; x++) for (int z = 0; z < LabyrinthPlan.SIZE; z++) for (int y = LabyrinthPlan.BOTTOM; y < LabyrinthPlan.TOP; y++) {
            short b = p.at(x, y, z);
            if (b != CityBlocks.SPELL_FACE && (kinds.get(b).endsWith("concrete") || kinds.get(b).endsWith("terracotta"))) h.fail(at + "a wall was left undressed at " + x + " " + y + " " + z);
        }
        // nothing hangs in the air that would fall as soon as somebody touches it
        for (int x = 0; x < LabyrinthPlan.SIZE; x++) for (int z = 0; z < LabyrinthPlan.SIZE; z++) for (int y = LabyrinthPlan.BOTTOM + 1; y < LabyrinthPlan.TOP; y++)
            if (LabyrinthGenerator.state(p.at(x, y, z)).getBlock() instanceof net.minecraft.world.level.block.Fallable && CityBlocks.kind(p.at(x, y - 1, z)) != CityBlocks.Kind.SOLID)
                h.fail(at + kinds.get(p.at(x, y, z)) + " hangs over nothing at " + x + " " + y + " " + z);
        // one drawing, on whole stone that is nowhere else, with nothing before it; and the stair leads by under it, a person's height below
        java.util.Set<Spot> under = new java.util.HashSet<>();
        for (var piece : LabyrinthSeal.pieces(p.face.side())) for (int i = 0; i < piece.p().length; i += 3) {
            int[] b = piece.block(i, p.face);
            if (p.at(b[0], b[1], b[2]) != CityBlocks.SPELL_FACE) h.fail(at + "the spell's stone has a hole");
            if (p.at(b[0] + DX[piece.way()], b[1], b[2] + DZ[piece.way()]) != CityBlocks.AIR) h.fail(at + "something stands before the spell");
            under.add(new Spot(b[0], b[1], b[2]));
        }
        int[] middle = LabyrinthSeal.middle(p.face);
        for (int x = 0; x < LabyrinthPlan.SIZE; x++) for (int z = 0; z < LabyrinthPlan.SIZE; z++) for (int y = LabyrinthPlan.BOTTOM; y < LabyrinthPlan.TOP; y++)
            if (p.at(x, y, z) == CityBlocks.SPELL_FACE && (Math.hypot(x - middle[0], z - middle[2]) > LabyrinthSeal.PILLAR + 0.5 || y < middle[1] - 40)) h.fail(at + "the spell's stone is found at " + x + " " + y + " " + z);
        if (under.size() < 80) h.fail(at + "the drawing covers only " + under.size() + " blocks");
        Spot foot = p.climb.get(0), before = p.climb.stream().filter(s -> s.y() > p.face.y() - 12).min(java.util.Comparator.comparingDouble(s -> Math.hypot(s.x() - p.face.x() - 2 * DX[p.face.side()], s.z() - p.face.z() - 2 * DZ[p.face.side()]))).get();
        if (before.y() - foot.y() < 45) h.fail(at + "the spell is only " + (before.y() - foot.y()) + " over its place");
        double below = p.face.y() + 0.5 - LabyrinthSeal.RADIUS - before.y();
        if (below < 0 || below > 2.5) h.fail(at + "the drawing begins " + below + " over the stair");
        // two minutes even at a run from anywhere people come in, by the shortest way there is and the gates' too
        double[] far = p.onFoot(before, p.arrivals);
        double least = java.util.Arrays.stream(far).min().orElse(0), longest = java.util.Arrays.stream(far).max().orElse(0);
        if (least < 680 || longest > 1100) h.fail(at + "it is " + least + " to " + longest + " blocks to the spell");
        WitchsAtelier.LOGGER.info("[labyrinth] {}{} to {} blocks on foot to the spell, {} to {} s at a walk, {} at the least at a run", at, Math.round(least), Math.round(longest), Math.round(least / 4.317), Math.round(longest / 4.317), Math.round(least / 5.612));
        String flaw = p.flaw();
        if (flaw != null) h.fail(at + flaw);
        for (var held : p.held) if (p.at(held.x(), held.y(), held.z()) != CityBlocks.of(held.block())) h.fail(at + "something stands in the place of a " + held.block());
        // the dragon gets from each place of its rounds to all others in legs it can find a way over
        java.util.Set<Spot> led = new java.util.HashSet<>(List.of(p.rounds.get(0)));
        for (int was = 0; was != led.size(); ) {
            was = led.size();
            for (Spot a : List.copyOf(led)) for (Spot b : p.rounds) if (Math.hypot(a.x() - b.x(), a.z() - b.z()) < 40) led.add(b);
        }
        if (led.size() < p.rounds.size() || p.rounds.size() < 40) h.fail(at + "the dragon's rounds fall apart: " + led.size() + " of " + p.rounds.size());
        if (p.homes.size() < 250) h.fail(at + "too few houses can be entered: " + p.homes.size());
        if (p.gates.size() < 4) h.fail(at + "gates are missing");
        for (int i = 0; i < p.gates.size(); i++) {
            var g = p.gates.get(i);
            var o = p.gates.get(g.pair());
            if (o.pair() != i || o.side() != (g.side() ^ 1) || o.y() != g.y() || o.wide() != g.wide() || o.high() != g.high() || (g.side() < 2 ? o.z() != g.z() : o.x() != g.x())) h.fail(at + "gate " + i + " has no partner opposite");
        }
        // the dragon's body fits everywhere along the middle of the wide streets
        for (List<Spot> road : p.streets) for (int i = 0; i + 1 < road.size(); i++) {
            Spot a = road.get(i), b = road.get(i + 1);
            int len = Math.abs(a.x() - b.x()) + Math.abs(a.z() - b.z()), y = a.y();
            for (int s = 0; s <= len; s++) {
                int x = a.x() + Integer.signum(b.x() - a.x()) * s, z = a.z() + Integer.signum(b.z() - a.z()) * s;
                int found = Integer.MIN_VALUE;
                for (int k = 3; k >= -3 && found == Integer.MIN_VALUE; k--) if (fits(p, x, y + k, z)) found = y + k;
                if (found == Integer.MIN_VALUE) h.fail(at + "the dragon is stuck in a street at " + x + " " + y + " " + z);
                y = found;
            }
        }
        // rock all round, above and below
        for (int i = 0; i < LabyrinthPlan.SIZE; i++) for (int k = LabyrinthPlan.BOTTOM; k < LabyrinthPlan.TOP; k++) for (int[] c : new int[][]{{0, i}, {LabyrinthPlan.SIZE - 1, i}, {i, 0}, {i, LabyrinthPlan.SIZE - 1}}) if (!rock(p.at(c[0], k, c[1]))) h.fail(at + "a hole in the outer wall at " + c[0] + " " + k + " " + c[1]);
        for (int x = 0; x < LabyrinthPlan.SIZE; x++) for (int z = 0; z < LabyrinthPlan.SIZE; z++) if (!rock(p.at(x, LabyrinthPlan.TOP - 1, z)) || !rock(p.at(x, LabyrinthPlan.BOTTOM, z))) h.fail(at + "a hole above or below " + x + " " + z);
    }

    private static boolean rock(short b) {
        return b == CityBlocks.ROCK || b == CityBlocks.CRAG || b == CityBlocks.DEEP_ROCK || b == CityBlocks.VAULT || b == CityBlocks.GLEAM;
    }

    /** Five by five and seven high, with something under it. */
    private static boolean fits(LabyrinthPlan p, int x, int y, int z) {
        boolean stands = false;
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) {
            for (int k = 0; k < 7; k++) if (p.at(x + a, y + k, z + b) != CityBlocks.AIR) return false;
            stands |= p.at(x + a, y - 1, z + b) != CityBlocks.AIR;
        }
        return stands;
    }

    /** What the plan thinks can be walked through and stood on is so of the real blocks. */
    @GameTest(template = ANY, batch = BATCH, timeoutTicks = 600)
    public static void theLabyrinthKnowsItsBlocks(GameTestHelper h) {
        for (int s = 0; s < 3; s++) LabyrinthPlan.make(900 + s);
        List<String> names = CityBlocks.names();
        for (short i = 0; i < names.size(); i++) {
            BlockState b = LabyrinthGenerator.state(i);
            VoxelShape shape = b.getCollisionShape(h.getLevel(), BlockPos.ZERO);
            boolean ok = switch (CityBlocks.kind(i)) {
                case AIR, PASS -> shape.isEmpty();
                case SOLID -> shape.max(net.minecraft.core.Direction.Axis.Y) > 0.9;
                case HALF -> shape.max(net.minecraft.core.Direction.Axis.Y) == 0.5;
                case LADDER -> b.getBlock() instanceof LadderBlock;
                case WATER -> !b.getFluidState().isEmpty();
                case SMALL -> !shape.isEmpty();
            };
            if (!ok) h.fail(names.get(i) + " is not " + CityBlocks.kind(i));
        }
        h.succeed();
    }

    /** Every chunk of a city, made in any order, is the plan's; the dragon finds its way round it; and what it took. */
    @GameTest(template = ANY, batch = BATCH, timeoutTicks = 12000)
    public static void aWholeLabyrinthStandsInTheWorld(GameTestHelper h) {
        ServerLevel l = labyrinth(h);
        // the test world is kept from run to run, so one is taken that no earlier build has made; every failure is logged with it
        RandomSource any = RandomSource.create();
        Cell cell = new Cell(any.nextInt(4000) - 2000, any.nextInt(4000) - 2000);
        WitchsAtelier.LOGGER.info("[labyrinth] standing in {}", cell);
        LabyrinthPlan p = Labyrinths.plan(l, cell);
        BlockPos corner = cell.corner();
        LabyrinthGenerator g = (LabyrinthGenerator) l.getChunkSource().getGenerator();
        g.chunks.set(0);
        g.chunkNanos.set(0);
        List<int[]> order = new ArrayList<>();
        for (int x = 0; x < LabyrinthPlan.CHUNKS; x++) for (int z = 0; z < LabyrinthPlan.CHUNKS; z++) order.add(new int[]{x, z});
        RandomSource r = RandomSource.create(5);
        for (int i = order.size() - 1; i > 0; i--) { int j = r.nextInt(i + 1); int[] t = order.get(i); order.set(i, order.get(j)); order.set(j, t); }
        long t = System.nanoTime();
        for (int[] c : order) l.setChunkForced((corner.getX() >> 4) + c[0], (corner.getZ() >> 4) + c[1], true);
        // the test world is kept: whatever comes of this, the city does not stay loaded in it, nor its plan
        Runnable free = () -> {
            for (int[] c : order) l.setChunkForced((corner.getX() >> 4) + c[0], (corner.getZ() >> 4) + c[1], false);
            try { Files.deleteIfExists(g.file(cell)); } catch (IOException e) { WitchsAtelier.LOGGER.warn("[labyrinth] plan not cleared", e); }
        };
        h.runAfterDelay(11980, free);
        try {
            stands(h, l, cell, p, g, order, t);
        } catch (RuntimeException | Error e) {
            free.run();
            throw e;
        }
        LabyrinthDragonEntity walker = ModEntities.LABYRINTH_DRAGON.get().create(l);
        walker.moveTo(Vec3.atBottomCenterOf(cell.pos(p.bed)));
        double[] farthest = {0};
        h.startSequence().thenWaitUntil(() -> {
            // light as through the open in the streets, dark in the rooms; and the things that were left lie there
            if (l.getBrightness(LightLayer.SKY, cell.pos(p.bed)) != 15) h.fail("the court is dark: " + l.getBrightness(LightLayer.SKY, cell.pos(p.bed)));
            int frames = l.getEntitiesOfClass(ItemFrame.class, new AABB(Vec3.atLowerCornerOf(corner), Vec3.atLowerCornerOf(corner.offset(288, 160, 288)))).size();
            if (frames != p.laid.size()) h.fail(frames + " things lie about, not " + p.laid.size());
        }).thenExecute(() -> {
            try {
                holds(h, l, cell, p);
            } catch (RuntimeException | Error e) {
                free.run();
                throw e;
            }
            // left to itself in its city the dragon goes about in all of it, not only about its bed
            Labyrinths.settle(walker, p, cell);
            l.addFreshEntity(walker);
        }).thenWaitUntil(() -> {
            farthest[0] = Math.max(farthest[0], Math.hypot(walker.getX() - corner.getX() - p.bed.x(), walker.getZ() - corner.getZ() - p.bed.z()));
            if (farthest[0] < 80) h.fail("the dragon keeps to its court: " + Math.round(farthest[0]) + " blocks off at the most, " + DragonProbe.plan(walker));
        }).thenExecute(() -> {
            WitchsAtelier.LOGGER.info("[labyrinth] the dragon was {} blocks from its bed after {} ticks", Math.round(farthest[0]), walker.tickCount);
            walker.discard();
            try {
                blast(h, l, outerWall(l, corner));
            } finally {
                free.run();
            }
        }).thenSucceed();
    }

    private static void stands(GameTestHelper h, ServerLevel l, Cell cell, LabyrinthPlan p, LabyrinthGenerator g, List<int[]> order, long t) {
        BlockPos corner = cell.corner();
        for (int[] c : order) l.getChunk((corner.getX() >> 4) + c[0], (corner.getZ() >> 4) + c[1]);
        double ms = (System.nanoTime() - t) / 1e6;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int[] c : order) {
            LevelChunk chunk = l.getChunk((corner.getX() >> 4) + c[0], (corner.getZ() >> 4) + c[1]);
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = LabyrinthPlan.BOTTOM; y < LabyrinthPlan.TOP; y++) {
                BlockState want = LabyrinthGenerator.state(p.at(c[0] * 16 + x, y, c[1] * 16 + z));
                at.set(corner.getX() + c[0] * 16 + x, y, corner.getZ() + c[1] * 16 + z);
                BlockState is = chunk.getBlockState(at);
                if (is != want) h.fail("not as planned at " + at + ": " + is + " for " + want);
            }
        }
        WitchsAtelier.LOGGER.info("[labyrinth] {} chunks in {} ms, {} ms of it to fill one; rock beside it {} ms a chunk", order.size(), Math.round(ms),
                String.format("%.2f", g.chunkNanos.get() / 1e6 / Math.max(1, g.chunks.get())), String.format("%.3f", g.rockNanos.get() / 1e6 / Math.max(1, g.rocks.get())));
        // round the ring and down every wide street, by its own search
        for (List<Spot> road : p.streets) {
            Vec3 from = null;
            for (int i = 0; i + 1 < road.size(); i++) {
                Vec3 a = Vec3.atBottomCenterOf(cell.pos(road.get(i))), b = Vec3.atBottomCenterOf(cell.pos(road.get(i + 1)));
                double len = a.distanceTo(b);
                if (from == null) from = a;
                for (int k = 1, n = (int) Math.ceil(len / 45); k <= n; k++) {
                    Vec3 to = a.lerp(b, k / (double) n);
                    // steps do not climb evenly: the street's own height there, not that of a cellar under it
                    int px = (int) Math.floor(to.x) - corner.getX(), pz = (int) Math.floor(to.z) - corner.getZ(), y = (int) Math.max(a.y, b.y) + 7;
                    while (p.at(px, y - 1, pz) == CityBlocks.AIR) y--;
                    to = new Vec3(to.x, y, to.z);
                    double way = DragonProbe.way(l, from, to);
                    if (way < 0) h.fail("the dragon finds no way from " + from.subtract(Vec3.atLowerCornerOf(corner)) + " to " + to.subtract(Vec3.atLowerCornerOf(corner)));
                    from = to;
                }
            }
        }
        // the rock holds against everything
        LabyrinthDragonEntity d = ModEntities.LABYRINTH_DRAGON.get().create(l);
        for (Block b : new Block[]{ModBlocks.LABYRINTH_ROCK.get(), ModBlocks.LABYRINTH_DEEP_ROCK.get(), ModBlocks.LABYRINTH_CRAG.get(), ModBlocks.LABYRINTH_VAULT.get(), ModBlocks.LABYRINTH_GLEAM.get()}) {
            BlockState s = b.defaultBlockState();
            if (s.getDestroySpeed(l, corner) >= 0 || b.getExplosionResistance() < 1000000 || !s.is(DragonBreak.SPARED) || BuiltInRegistries.ITEM.containsKey(BuiltInRegistries.BLOCK.getKey(b))) h.fail(b + " can be broken or had");
        }
        BlockPos wall = outerWall(l, corner);
        if (!rock(p.at(wall.getX() - corner.getX(), wall.getY(), wall.getZ() - corner.getZ()))) h.fail("the outer wall is not of rock");
        if (DragonBreak.may(l, wall, d, true)) h.fail("the dragon breaks the outer wall");
        // nearly every house is one to the dragon: where it makes out none, whoever hides is safe for good
        List<Spot> missed = new ArrayList<>(p.homes);
        missed.removeIf(s -> DragonProbe.house(d, Vec3.atBottomCenterOf(cell.pos(s))));
        WitchsAtelier.LOGGER.info("[labyrinth] the dragon makes out {} of {} houses", p.homes.size() - missed.size(), p.homes.size());
        if (missed.size() * 100 > p.homes.size() * 12) h.fail("the dragon does not know " + missed.size() + " of " + p.homes.size() + " houses for houses, as at " + missed.get(0));
    }

    /** The first block of the outer wall there, which is hollowed here and there. */
    private static BlockPos outerWall(ServerLevel l, BlockPos corner) {
        BlockPos wall = corner.offset(LabyrinthPlan.WALL - 1, 70, 144);
        while (l.getBlockState(wall).isAir()) wall = wall.west();
        return wall;
    }

    /** Last of all, for it takes the house beside the wall with it. */
    private static void blast(GameTestHelper h, ServerLevel l, BlockPos wall) {
        BlockState before = l.getBlockState(wall);
        l.explode(null, wall.getX() + 1.5, wall.getY(), wall.getZ(), 12, net.minecraft.world.level.Level.ExplosionInteraction.TNT);
        if (l.getBlockState(wall) != before) h.fail("the outer wall was blown up");
    }

    private static void holds(GameTestHelper h, ServerLevel l, Cell cell, LabyrinthPlan p) {
        BlockPos corner = cell.corner();
        for (var held : p.held) {
            BlockPos pos = corner.offset(held.x(), held.y(), held.z());
            var be = l.getBlockEntity(pos);
            if (be == null) h.fail(held.block() + " holds nothing at " + pos);
            if (held.block().startsWith("barrel") && ((BarrelBlockEntity) be).getItem(0).getCount() != held.items().get(0).count()) h.fail("a barrel is empty");
            if (held.block().equals("decorated_pot") && !held.items().isEmpty() && ((DecoratedPotBlockEntity) be).getTheItem().getCount() != held.items().get(0).count()) h.fail("a pot is empty");
        }
        int dark = 0;
        for (Spot s : p.arrivals) if (l.getBrightness(LightLayer.SKY, cell.pos(s)) < 15) dark++;
        if (dark < p.arrivals.size()) h.fail("people come in under the open");
    }

    /** With more labyrinths lived in at once than plans are kept at hand, each is still drawn up only once. */
    @GameTest(template = ANY, batch = BATCH, timeoutTicks = 2400)
    public static void manyLabyrinthsAtOnceAreEachDrawnUpOnce(GameTestHelper h) {
        ServerLevel l = labyrinth(h);
        LabyrinthGenerator g = (LabyrinthGenerator) l.getChunkSource().getGenerator();
        RandomSource any = RandomSource.create();
        Cell first = new Cell(any.nextInt(4000) + 3000, any.nextInt(4000));
        List<Object> people = new ArrayList<>();
        List<Cell> cells = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            people.add(new Object());
            cells.add(new Cell(first.x() + i, first.z()));
        }
        List<java.util.concurrent.CompletableFuture<LabyrinthPlan>> plans = new ArrayList<>();
        for (int i = 0; i < 8; i++) plans.add(Labyrinths.planFor(people.get(i), l, cells.get(i)));
        for (int round = 0; round < 40; round++) for (int i = 0; i < 8; i++) {
            if (Labyrinths.planFor(people.get(i), l, cells.get(i)) != plans.get(i)) h.fail("a plan is drawn up twice while somebody waits for it");
            // and so for the chunks round them, which ask the generator itself
            if (g.plan(cells.get(i)) != plans.get(i)) h.fail("a plan somebody holds is drawn up again");
        }
        for (int i = 0; i < 8; i++) {
            plans.get(i).join();
            if (g.plan(cells.get(i)) != plans.get(i)) h.fail("a finished plan somebody holds is drawn up again");
        }
        // a plan kept with the world is taken from there, not drawn up by whatever this build would make of the seed
        Cell other = new Cell(first.x() + 20, first.z());
        try {
            Files.copy(g.file(cells.get(3)), g.file(other));
            LabyrinthPlan kept = g.plan(other).join(), was = plans.get(3).join();
            if (kept.seed != was.seed || !kept.food.equals(was.food) || !kept.held.equals(was.held) || !kept.face.equals(was.face) || !kept.streets.equals(was.streets) || kept.walkable() != was.walkable()) h.fail("a kept plan came back another");
            for (int x = 0; x < LabyrinthPlan.SIZE; x++) for (int z = 0; z < LabyrinthPlan.SIZE; z++) for (int y = LabyrinthPlan.BOTTOM; y < LabyrinthPlan.TOP; y++) if (kept.at(x, y, z) != was.at(x, y, z)) h.fail("a kept plan came back with another block");
            for (Cell c : cells) Files.deleteIfExists(g.file(c));
            Files.deleteIfExists(g.file(other));
        } catch (IOException e) {
            h.fail("a plan is not kept: " + e);
        }
        java.lang.ref.Reference.reachabilityFence(people);
        h.succeed();
    }

    /** It storms outside; under the rock nobody notices, neither the haze nor the dragon's eyes. */
    @GameTest(template = ANY, batch = "labyrinth_weather", timeoutTicks = 600)
    public static void noWeatherComesIntoTheLabyrinth(GameTestHelper h) {
        ServerLevel l = labyrinth(h), out = h.getLevel().getServer().overworld();
        out.setWeatherParameters(0, 6000, true, true);
        h.startSequence().thenWaitUntil(() -> { if (out.getThunderLevel(1) < 0.9 || out.getSkyDarken() < 3) h.fail("no storm outside"); }).thenExecute(() -> {
            float rain = l.getRainLevel(1), thunder = l.getThunderLevel(1);
            int dark = l.getSkyDarken();
            out.setWeatherParameters(6000, 0, false, false);
            if (rain > 0 || thunder > 0 || dark > 0) h.fail("the storm came into the labyrinth: " + rain + " " + thunder + " " + dark);
        }).thenIdle(110).thenSucceed();
    }

    /** Two labyrinths of one world are not alike, and a dragon is told only to those in its own. */
    @GameTest(template = ANY, batch = BATCH, timeoutTicks = 600)
    public static void labyrinthsAreAllTheirOwn(GameTestHelper h) {
        Cell a = new Cell(0, 0), b = new Cell(1, 0);
        if (a.seed(5) == b.seed(5) || a.seed(5) == a.seed(6) || new Cell(0, 1).seed(5) == b.seed(5)) h.fail("two labyrinths have one seed");
        if (!Cell.at(a.corner()).equals(a) || !Cell.at(-0.5, 3).equals(new Cell(-1, 0)) || !Cell.at(new BlockPos(-1, 0, 1024)).equals(new Cell(-1, 1))) h.fail("a place is counted to the wrong labyrinth");
        if ((a.corner().getX() & 15) != 0 || (a.corner().getZ() & 15) != 0) h.fail("a city does not begin with a chunk");
        ServerLevel l = labyrinth(h);
        LabyrinthDragonEntity d = ModEntities.LABYRINTH_DRAGON.get().create(l);
        @SuppressWarnings("removal") var p = h.makeMockServerPlayerInLevel();
        d.setPos(500, 60, 500);
        p.setPos(520, 60, 540);
        boolean near = d.broadcastToPlayer(p);
        p.setPos(1500, 60, 500);
        boolean far = d.broadcastToPlayer(p);
        h.getLevel().getServer().getPlayerList().remove(p);
        if (!near || far) h.fail("the dragon is told to the wrong people: " + near + " " + far);
        h.succeed();
    }
}
