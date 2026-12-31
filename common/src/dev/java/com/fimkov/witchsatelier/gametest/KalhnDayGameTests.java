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

    private static final int X = 6000, Z = 6000;

    @GameTest(template = "empty", batch = "kalhn", timeoutTicks = 26000)
    public static void theTownLivesThroughADay(GameTestHelper h) {
        if (!System.getProperty("witchsatelier.tests", "").contains("KalhnDay")) { h.succeed(); return; }
        ServerLevel l = h.getLevel();
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) l.setChunkForced((X >> 4) + x, (Z >> 4) + z, true);
        l.setDayTime(22900);
        KalhnFolk.Settled f = KalhnSite.settled(l, X, Z);
        long[] ran = {0, System.nanoTime()};
        TownWitchEntity.lifted = 0;
        java.util.Map<TownWitchEntity, net.minecraft.world.phys.Vec3> was = new java.util.HashMap<>();
        java.util.Set<TownWitchEntity> gone = new java.util.HashSet<>(), fell = new java.util.HashSet<>();
        h.onEachTick(() -> {
            long t = ran[0]++;
            l.setDayTime(22900 + t);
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
            for (TownWitchEntity e : f.all()) if (t < 17500 && !e.isAlive() && gone.add(e)) WitchsAtelier.LOGGER.info("[kalhn day] t {} DEAD {}", t, e.state());
            if (t % 20 == 0) for (TownWitchEntity e : f.all()) if (e.getY() < 66 && fell.add(e)) {
                WitchsAtelier.LOGGER.info("[kalhn day] t {} FELL {}", t, e.state());
                for (int y = 90; y > 60; y--) WitchsAtelier.LOGGER.info("[kalhn day]    y{} {}", y, l.getBlockState(new net.minecraft.core.BlockPos(e.getBlockX(), y, e.getBlockZ())));
            }
            if (t == 700) h.assertTrue(f.all().stream().filter(TownWitchEntity::isSleeping).count() > f.all().size() / 2, "they do not sleep at night");
            if (t == 3400) for (TownWitchEntity e : f.all()) was.put(e, e.position());
            if (t == 3700) for (TownWitchEntity e : f.all()) if (e.position().distanceTo(was.get(e)) < 1 && e.stop().what() != 8 && e.distanceToSqr(e.stop().at().getCenter()) > 9) {
                WitchsAtelier.LOGGER.info("[kalhn day] STUCK {} y {}", e.state(), e.getY());
                for (int y = 2; y >= -1; y--) for (int z = -2; z <= 2; z++) {
                    StringBuilder row = new StringBuilder();
                    for (int x = -2; x <= 2; x++) row.append(String.format("%-28s", l.getBlockState(e.blockPosition().offset(x, y, z)).toString().replaceAll("Block\\{minecraft:([a-z_]+)\\}(\\[.*(half=[a-z]+|type=[a-z]+).*)?.*", "$1 $3")));
                    WitchsAtelier.LOGGER.info("[kalhn day]   y{} z{} {}", y, z, row);
                }
            }
            if (t % 1000 == 500 && t > 3000 && t < 11000 || t == 17500) for (TownWitchEntity e : f.all()) {
                int w = e.stop().what();
                boolean fixed = w != TownWitchEntity.ABOUT && w != TownWitchEntity.FOLLOW && w != TownWitchEntity.LAMPS && w != TownWitchEntity.PLAY;
                if (fixed && !e.isSleeping() && e.distanceToSqr(e.stop().at().getCenter()) > 4) WitchsAtelier.LOGGER.info("[kalhn day] t {} late: {} {} at {}", t, e.child() ? "child" : "grown", e.state(), e.position());
            }
            if (t == 17500) {
                long up = f.all().stream().filter(e -> !e.isSleeping()).count();
                for (TownWitchEntity e : f.all()) e.discard();
                for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) l.setChunkForced((X >> 4) + x, (Z >> 4) + z, false);
                h.assertTrue(gone.isEmpty(), gone.size() + " of them died");
                h.assertTrue(up == 0, up + " of " + f.all().size() + " are not in bed by night");
                h.assertTrue(TownWitchEntity.lifted < 3, TownWitchEntity.lifted + " times one of them could not walk on");
                h.succeed();
            }
        });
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
