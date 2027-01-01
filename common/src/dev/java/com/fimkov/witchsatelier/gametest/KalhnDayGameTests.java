package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.world.kalhn.KalhnFolk;
import com.fimkov.witchsatelier.client.dev.KalhnSite;
import com.fimkov.witchsatelier.entity.TownWitchEntity;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.TreeMap;

/** A whole day of the mock of Kalhn: everyone gets up, goes where they are to be, comes home and sleeps. Only when asked for by name. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class KalhnDayGameTests {
    private KalhnDayGameTests() {}

    private static final int DAYS = 1;
    private static final int X = 6000, Z = 6000;

    @GameTest(template = "empty", batch = "kalhn", timeoutTicks = 26000 * DAYS)
    public static void theTownLivesThroughADay(GameTestHelper h) {
        if (!System.getProperty("witchsatelier.tests", "").contains("KalhnDay")) { h.succeed(); return; }
        ServerLevel l = h.getLevel();
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) l.setChunkForced((X >> 4) + x, (Z >> 4) + z, true);
        l.setDayTime(22900);
        KalhnFolk.Settled f = KalhnSite.settled(l, X, Z);
        long[] ran = {0, System.nanoTime()};
        TownWitchEntity.lifted = 0;
        java.util.Map<TownWitchEntity, net.minecraft.world.phys.Vec3> was = new java.util.HashMap<>();
        java.util.Map<TownWitchEntity, net.minecraft.world.phys.Vec3> stood = new java.util.HashMap<>();
        java.util.Map<TownWitchEntity, Long> since = new java.util.HashMap<>();
        java.util.Map<TownWitchEntity, net.minecraft.world.phys.Vec3> last = new java.util.HashMap<>();
        int[] lifts = {0}, stuck = {0};
        java.util.Set<TownWitchEntity> held = new java.util.HashSet<>();
        // what a tick costs, by day and by night, in microseconds of work
        long[] cost = new long[4];
        java.util.Set<TownWitchEntity> gone = new java.util.HashSet<>(), fell = new java.util.HashSet<>();
        h.onEachTick(() -> {
            long day = ran[0] / 24000, t = ran[0]++ % 24000;
            if (day < DAYS - 1 && t >= 17500) { if (t % 1000 == 500) WitchsAtelier.LOGGER.info("[kalhn day] day {} is over, lifted {}, up {}", day, TownWitchEntity.lifted, f.all().stream().filter(e -> !e.isSleeping()).count()); l.setDayTime(22900 + t); return; }
            l.setDayTime(22900 + t);
            if (t == 2500 || t == 12000 || t == 16000 || t == 17400) cost[t == 2500 ? 0 : t == 12000 ? 1 : t == 16000 ? 2 : 3] = java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime() / 1000;
            // where the awake are, once round the town from the east by the south, near the tower and further down
            if (t % 2000 == 0) {
                int[][] on = new int[2][8];
                int asleep = 0;
                for (TownWitchEntity e : f.all()) {
                    if (e.isSleeping()) { asleep++; continue; }
                    double x = e.getX() - X, z = e.getZ() - Z;
                    on[x * x + z * z < 30 * 30 ? 0 : 1][(int) Math.floor((Math.atan2(z, x) + Math.PI * 2) / Math.PI * 4) % 8]++;
                }
                WitchsAtelier.LOGGER.info("[kalhn day] t {} on the square {}, in the streets round it {}, asleep {}", t, java.util.Arrays.toString(on[0]), java.util.Arrays.toString(on[1]), asleep);
            }
            if (TownWitchEntity.lifted > lifts[0]) {
                lifts[0] = TownWitchEntity.lifted;
                for (TownWitchEntity e : f.all()) if (last.containsKey(e) && last.get(e).distanceTo(e.position()) > 1.2) WitchsAtelier.LOGGER.info("[kalhn day] t {} LIFTED from {}, {} others there: {} {}", t, last.get(e), f.all().stream().filter(o -> o != e && last.containsKey(o) && last.get(o).distanceTo(last.get(e)) < 1.2).count(), e.child() ? "child" : "grown", e.state());
            }
            for (TownWitchEntity e : f.all()) last.put(e, e.position());
            // long before one has to be helped: whoever has not got on for six seconds, and what is round them there
            if (t % 20 == 0) for (TownWitchEntity e : f.all()) {
                if (!e.state().matches(".*stuck=([2-9]|\\d\\d).*")) held.remove(e);
                else if (held.add(e)) {
                    WitchsAtelier.LOGGER.info("[kalhn day] t {} HELD at {}, others {}: {} {}", t, e.position().subtract(X, 0, Z), f.all().stream().filter(o -> o != e && o.distanceTo(e) < 1.5).map(o -> o.position().subtract(X, 0, Z) + (o.child() ? " child" : "")).toList(), e.child() ? "child" : "grown", e.state());
                    around(l, e.blockPosition());
                }
            }
            // nobody stands about on the way to somewhere
            if (t % 20 == 0) for (TownWitchEntity e : f.all()) {
                String s = e.state();
                boolean waits = e.isSleeping() || s.contains("there=true") || !e.isAlive();
                if (waits || !stood.containsKey(e) || stood.get(e).distanceTo(e.position()) > 3) { stood.put(e, e.position()); since.put(e, t); }
                else if ((24000 + t - since.get(e)) % 24000 == 1500) WitchsAtelier.LOGGER.info("[kalhn day] t {} STANDS for 1500: {} {}", t, e.child() ? "child" : "grown", s);
                else if ((24000 + t - since.get(e)) % 24000 == 3000) { stuck[0]++; WitchsAtelier.LOGGER.info("[kalhn day] t {} STUCK for 3000: {} {}", t, e.child() ? "child" : "grown", s); }
            }
            if (t % 1000 == 0) {
                TreeMap<Integer, int[]> by = new TreeMap<>();
                for (TownWitchEntity e : f.all()) {
                    int[] n = by.computeIfAbsent(e.stop().what(), k -> new int[3]);
                    n[0]++;
                    if (e.isSleeping()) n[1]++;
                    if (e.distanceToSqr(e.stop().at().getCenter()) < 9) n[2]++;
                }
                StringBuilder s = new StringBuilder();
                by.forEach((k, n) -> s.append(' ').append(k).append(':').append(n[0]).append('/').append(n[1]).append('/').append(n[2]));
                WitchsAtelier.LOGGER.info("[kalhn day] t {} clock {} lifted {} what:people/asleep/there{} ({} s)", t, TownWitchEntity.clock(l), TownWitchEntity.lifted, s, (System.nanoTime() - ran[1]) / 1_000_000_000L);
            }
            for (TownWitchEntity e : f.all()) if (t < 17500 && !e.isAlive() && gone.add(e)) WitchsAtelier.LOGGER.info("[kalhn day] t {} DEAD {} by {}", t, e.state(), e.getLastDamageSource());
            if (t % 20 == 0) for (TownWitchEntity e : f.all()) if (e.getY() < 66 && fell.add(e)) {
                WitchsAtelier.LOGGER.info("[kalhn day] t {} FELL {}", t, e.state());
                for (int y = 90; y > 60; y--) WitchsAtelier.LOGGER.info("[kalhn day]    y{} {}", y, l.getBlockState(new net.minecraft.core.BlockPos(e.getBlockX(), y, e.getBlockZ())));
            }
            // people of an earlier run that was cut short would lie in the beds
            if (t < 600 && t % 20 == 0) for (TownWitchEntity e : l.getEntitiesOfClass(TownWitchEntity.class, new net.minecraft.world.phys.AABB(X - 130, 0, Z - 130, X + 130, 300, Z + 130))) if (!f.all().contains(e)) e.discard();
            if (t == 5) {
                // the town in the world is the one of the plan, and everybody can get to all their places in it
                var plan = com.fimkov.witchsatelier.world.kalhn.KalhnPlan.get();
                var b = com.fimkov.witchsatelier.world.kalhn.KalhnPlan.bounds(0, 0);
                int other = 0;
                for (var p : net.minecraft.core.BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
                    var q = p.offset(X, 0, Z);
                    double one = com.fimkov.witchsatelier.entity.TownWays.floor(plan, p), two = com.fimkov.witchsatelier.entity.TownWays.floor(l, q);
                    if (Double.isNaN(one) || one == two) continue;
                    if (other++ < 30) WitchsAtelier.LOGGER.info("[kalhn day] OTHER {} floor {} is {}: {} / {} on {} / {}", p.toShortString(), one, two, plan.getBlockState(p), l.getBlockState(q), plan.getBlockState(p.below()), l.getBlockState(q.below()));
                }
                WitchsAtelier.LOGGER.info("[kalhn day] {} floors other than planned", other);
                int full = 0, bare = 0;
                for (var p : net.minecraft.core.BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
                    if (!l.getBlockState(p.offset(X, 0, Z)).is(net.minecraft.world.level.block.Blocks.CHEST)) continue;
                    if (l.getBlockEntity(p.offset(X, 0, Z)) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity c && c.getLootTable() != null) full++; else bare++;
                }
                WitchsAtelier.LOGGER.info("[kalhn day] {} chests with a table, {} without", full, bare);
                h.assertTrue(bare == 0 && full > 80, bare + " chests of the town are empty, " + full + " are not");
            }
            if (t == 700) h.assertTrue(f.all().stream().filter(TownWitchEntity::isSleeping).count() > f.all().size() / 2, "they do not sleep at night");
            if (t == 3400) for (TownWitchEntity e : f.all()) was.put(e, e.position());
            if (t == 3700) for (TownWitchEntity e : f.all()) if (e.position().distanceTo(was.get(e)) < 1 && e.stop().what() != 8 && e.distanceToSqr(e.stop().at().getCenter()) > 9) {
                WitchsAtelier.LOGGER.info("[kalhn day] STUCK {} y {}", e.state(), e.getY());
                around(l, e.blockPosition());
            }
            if (t % 1000 == 500 && t > 3000 && t < 11000 || t == 17500) for (TownWitchEntity e : f.all()) {
                int w = e.stop().what();
                boolean fixed = w != TownWitchEntity.ABOUT && w != TownWitchEntity.FOLLOW && w != TownWitchEntity.LAMPS && w != TownWitchEntity.PLAY;
                if (fixed && !e.isSleeping() && e.distanceToSqr(e.stop().at().getCenter()) > 4) WitchsAtelier.LOGGER.info("[kalhn day] t {} late: {} {} at {}", t, e.child() ? "child" : "grown", e.state(), e.position());
            }
            if (t == 17500 && day == DAYS - 1) {
                WitchsAtelier.LOGGER.info("[kalhn day] {} people, a tick costs {} us by day, {} us by night", f.all().size(), (cost[1] - cost[0]) / 9500, (cost[3] - cost[2]) / 1400);
                long up = f.all().stream().filter(e -> !e.isSleeping()).count();
                for (TownWitchEntity e : f.all()) e.discard();
                for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) l.setChunkForced((X >> 4) + x, (Z >> 4) + z, false);
                h.assertTrue(gone.isEmpty(), gone.size() + " of them died");
                h.assertTrue(stuck[0] == 0, stuck[0] + " times somebody stood stuck on the way");
                h.assertTrue(up == 0, up + " of " + f.all().size() + " are not in bed by night");
                h.assertTrue(TownWitchEntity.lifted < 3, TownWitchEntity.lifted + " times one of them could not walk on");
                h.succeed();
            }
        });
    }

    /** The blocks round a place, layer by layer, for the log. */
    private static void around(ServerLevel l, net.minecraft.core.BlockPos p) {
        for (int y = 2; y >= -1; y--) for (int z = -2; z <= 2; z++) {
            StringBuilder row = new StringBuilder();
            for (int x = -2; x <= 2; x++) row.append(String.format("%-28s", l.getBlockState(p.offset(x, y, z)).toString().replaceAll("Block\\{minecraft:([a-z_]+)\\}(\\[.*(half=[a-z]+|type=[a-z]+).*)?.*", "$1 $3")));
            WitchsAtelier.LOGGER.info("[kalhn day]   y{} z{} {}", y, z, row);
        }
    }

    /** A dozen worlds: each has a sea for the town. Only when asked for by name. */
    @GameTest(template = "empty", batch = "kalhnplaces", timeoutTicks = 400)
    public static void everyWorldHasAPlaceForIt(GameTestHelper h) {
        if (!System.getProperty("witchsatelier.tests", "").contains("KalhnDay")) { h.succeed(); return; }
        long none = java.util.stream.LongStream.range(0, 12).parallel().filter(i -> {
            long t = System.nanoTime();
            var s = com.fimkov.witchsatelier.world.kalhn.KalhnPlace.tried(h.getLevel(), i * 7919 + 1, java.nio.file.Path.of("nowhere"));
            WitchsAtelier.LOGGER.info("[kalhn day] PLACE {} {} m off, {} ({} ms)", i, s == null ? -1 : (int) Math.hypot(s.cx(), s.cz()), s, (System.nanoTime() - t) / 1_000_000);
            return s == null;
        }).count();
        h.assertTrue(none == 0, none + " worlds have none");
        h.succeed();
    }

    /** The alleys the Stranger runs into: enough of them, all round the town, each narrow and long enough for the mist. */
    @GameTest(template = "empty", batch = "kalhnalleys", timeoutTicks = 4000)
    public static void theTownHasAlleys(GameTestHelper h) {
        com.fimkov.witchsatelier.world.kalhn.KalhnPlan.get();
        h.succeedWhen(() -> {
            var all = com.fimkov.witchsatelier.world.kalhn.KalhnAlley.known();
            h.assertTrue(all != null, "the town is not worked out yet");
            for (var a : all) {
                WitchsAtelier.LOGGER.info("[kalhn day] ALLEY from {} to {}, {} long", a.mouth(), a.at(1), String.format("%.1f", a.length()));
                h.assertTrue(a.length() > 11 && a.length() < 45, "an alley is " + a.length() + " long");
                h.assertTrue(a.in(a.mouth()) < 0.1 && Math.abs(a.in(a.at(0.6)) - 0.6) < 0.1, "how far in one is is known wrongly");
            }
            h.assertTrue(all.size() >= 12, "only " + all.size() + " alleys");
        });
    }

    /** Every door of the town can be gone through: there is room on both sides of it, and one gets there on foot. */
    @GameTest(template = "empty", batch = "kalhndoors", timeoutTicks = 400)
    public static void everyDoorLeadsSomewhere(GameTestHelper h) {
        var plan = com.fimkov.witchsatelier.world.kalhn.KalhnPlan.get();
        var b = com.fimkov.witchsatelier.world.kalhn.KalhnPlan.bounds(0, 0);
        var reach = com.fimkov.witchsatelier.entity.TownWays.flood(plan, new net.minecraft.core.BlockPos(0, 69, 72), 200);
        int doors = 0, bad = 0;
        for (var p : net.minecraft.core.BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
            var s = plan.getBlockState(p);
            if (!(s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock) || s.getValue(net.minecraft.world.level.block.DoorBlock.HALF) != net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) continue;
            doors++;
            var in = s.getValue(net.minecraft.world.level.block.DoorBlock.FACING);
            StringBuilder why = new StringBuilder();
            for (var d : new net.minecraft.core.Direction[]{in, in.getOpposite()}) {
                boolean ok = false;
                for (int dy = -1; dy <= 1; dy++) ok |= reach.contains(p.relative(d).above(dy).asLong());
                // and no wall a step behind it
                boolean two = false;
                for (int dy = -2; dy <= 2; dy++) for (var e : new net.minecraft.core.BlockPos[]{p.relative(d, 2), p.relative(d).relative(d.getClockWise()), p.relative(d).relative(d.getCounterClockWise())}) two |= reach.contains(e.above(dy).asLong());
                if (!ok || !two) why.append(d == in ? " inside" : " outside").append(ok ? " narrow" : " shut").append(" (").append(plan.getBlockState(p.relative(d)).getBlock().getName().getString()).append(", then ").append(plan.getBlockState(p.relative(d, 2)).getBlock().getName().getString()).append(")");
            }
            if (why.isEmpty()) continue;
            bad++;
            WitchsAtelier.LOGGER.info("[kalhn day] DOOR {} {} in to {}:{}", p.toShortString(), s.getBlock().getName().getString(), in, why);
        }
        int panes = 0, loose = 0, hung = 0, chests = 0, barrels = 0;
        java.util.Map<Integer, Integer> tower = new java.util.TreeMap<>();
        for (long k : reach) { var p = net.minecraft.core.BlockPos.of(k); if (p.getY() > 97 && Math.hypot(p.getX() + 0.5, p.getZ() + 0.5) < 9) tower.merge(p.getY(), 1, Integer::sum); }
        for (var p : net.minecraft.core.BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
            var s = plan.getBlockState(p);
            if (s.is(net.minecraft.world.level.block.Blocks.CHEST)) chests++;
            if (s.is(net.minecraft.world.level.block.Blocks.BARREL)) barrels++;
            if (s.getBlock() instanceof net.minecraft.world.level.block.LanternBlock && plan.getBlockState(s.getValue(net.minecraft.world.level.block.LanternBlock.HANGING) ? p.above() : p.below()).isAir() || s.is(net.minecraft.world.level.block.Blocks.GLOWSTONE)) { hung++; WitchsAtelier.LOGGER.info("[kalhn day] LAMP in the air at {}", p.toShortString()); }
            if (!(s.getBlock() instanceof net.minecraft.world.level.block.IronBarsBlock pane)) continue;
            panes++;
            boolean[] on = new boolean[4];
            for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) { var q = plan.getBlockState(p.relative(d)); on[d.get2DDataValue()] = pane.attachsTo(q, q.isFaceSturdy(plan, p.relative(d), d.getOpposite())); }
            // a rail goes round corners
            int sides = 0;
            for (boolean o : on) if (o) sides++;
            if (!(on[0] && on[2] || on[1] && on[3] || s.is(net.minecraft.world.level.block.Blocks.IRON_BARS) && sides > 1)) { loose++; WitchsAtelier.LOGGER.info("[kalhn day] PANE loose at {}: {} {} {} {}", p.toShortString(), plan.getBlockState(p.north()), plan.getBlockState(p.east()), plan.getBlockState(p.south()), plan.getBlockState(p.west())); }
        }
        WitchsAtelier.LOGGER.info("[kalhn day] {} panes, {} loose, {} lamps in the air, {} chests, {} barrels, tower {}", panes, loose, hung, chests, barrels, tower);
        WitchsAtelier.LOGGER.info("[kalhn day] {} doors, {} lead nowhere, {} cells on foot", doors, bad, reach.size());
        for (String s : com.fimkov.witchsatelier.world.kalhn.KalhnPlan.get().bare()) { hung++; WitchsAtelier.LOGGER.info("[kalhn day] BARE {}", s); }
        // what is to be found in the chests
        var site = new net.minecraft.core.BlockPos(X + 700, 0, Z);
        java.util.Map<String, Integer> tables = new java.util.TreeMap<>();
        for (String t : new String[]{"kalhn_home", "kalhn_study", "kalhn_trader", "kalhn_tower", "kalhn_barrel"}) {
            var table = h.getLevel().getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "chests/" + t)));
            int things = 0;
            for (int n = 0; n < 40; n++) things += table.getRandomItems(new net.minecraft.world.level.storage.loot.LootParams.Builder(h.getLevel()).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, site.getCenter()).create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST)).size();
            tables.put(t, things);
        }
        WitchsAtelier.LOGGER.info("[kalhn day] stacks in 40 chests: {}", tables);
        h.assertTrue(tables.values().stream().allMatch(n -> n >= 20), "a chest of the town has nothing in it: " + tables);
        int blind = com.fimkov.witchsatelier.world.kalhn.KalhnPlan.get().town.blind();
        for (String q : com.fimkov.witchsatelier.world.kalhn.KalhnPlan.get().town.sizes()) WitchsAtelier.LOGGER.info("[kalhn day] HOUSE {}", q);
        // rooms one can live in, and people enough to live in them
        var town = com.fimkov.witchsatelier.world.kalhn.KalhnPlan.get();
        var cramped = town.town.cramped();
        for (String q : cramped) WitchsAtelier.LOGGER.info("[kalhn day] CRAMPED {}", q);
        h.assertTrue(cramped.isEmpty(), cramped.size() + " houses are too small, shut or low");
        var shut = com.fimkov.witchsatelier.world.kalhn.KalhnHomeLook.shut(town);
        for (String q : shut) WitchsAtelier.LOGGER.info("[kalhn day] SHUT {}", q);
        h.assertTrue(shut.isEmpty(), shut.size() + " upper floors cannot be walked to");
        var flaws = com.fimkov.witchsatelier.world.kalhn.KalhnHomeLook.flaws(town);
        for (String q : flaws) WitchsAtelier.LOGGER.info("[kalhn day] FLAW {}", q);
        h.assertTrue(flaws.isEmpty(), flaws.size() + " flaws in the houses, the first: " + (flaws.isEmpty() ? "" : flaws.get(0)));
        h.assertTrue(town.folk.size() >= 150, "only " + town.folk.size() + " people");
        var astray = town.folk.astray();
        for (String q : astray) WitchsAtelier.LOGGER.info("[kalhn day] ASTRAY {}", q);
        h.assertTrue(astray.isEmpty(), astray.size() + " places cannot be walked to by those who are to go there");
        h.assertTrue(blind == 0, blind + " windows look at a wall");
        h.assertTrue(loose == 0, loose + " panes stand loose");
        h.assertTrue(hung == 0, hung + " lamps hang in the air");
        h.assertTrue(chests > 80, "only " + chests + " chests");
        h.assertTrue(tower.keySet().stream().mapToInt(i -> i).max().orElse(0) >= 62 + 129, "one cannot get up the tower: " + tower);
        h.assertTrue(doors > 100, "only " + doors + " doors");
        h.assertTrue(bad == 0, bad + " doors lead nowhere");
        h.succeed();
    }

    /** Turned off there is no town, except where its people live already. */
    @GameTest(template = "empty", batch = "kalhnoff", timeoutTicks = 100)
    public static void turnedOffThereIsNoTown(GameTestHelper h) {
        var site = new com.fimkov.witchsatelier.world.kalhn.KalhnPlace.Site(77, 0, 0, net.minecraft.core.BlockPos.ZERO, 0, 0, 0);
        var on = com.fimkov.witchsatelier.config.ServerConfig.KALHN;
        var was = com.fimkov.witchsatelier.world.kalhn.KalhnPlace.debugSite(site, false);
        boolean there = com.fimkov.witchsatelier.world.kalhn.KalhnPlace.of(77) != null;
        on.set(false);
        boolean off = com.fimkov.witchsatelier.world.kalhn.KalhnPlace.of(77) != null;
        com.fimkov.witchsatelier.world.kalhn.KalhnPlace.debugSite(site, true);
        boolean lived = com.fimkov.witchsatelier.world.kalhn.KalhnPlace.of(77) != null;
        on.set(true);
        com.fimkov.witchsatelier.world.kalhn.KalhnPlace.debugSite(was, false);
        h.assertTrue(there, "turned on it is not there");
        h.assertTrue(!off, "turned off it is there");
        h.assertTrue(lived, "turned off its people have no town any more");
        h.succeed();
    }
}
