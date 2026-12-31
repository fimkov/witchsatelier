package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.entity.DragonProbe;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Mood;
import com.fimkov.witchsatelier.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.function.Consumer;

import static com.fimkov.witchsatelier.gametest.DragonGameTests.*;

/** The labyrinth dragon on its wings: when it takes to them, whom it reaches, and that nothing leaves it hanging in the air. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class DragonFlightGameTests {
    private DragonFlightGameTests() {}

    private static final String BATCH = "labyrinth_dragon_flies";

    /** Watches a flight tick by tick: never inside anything, never off its ground, never hanging in one place. */
    private static final class Watch {
        final GameTestHelper h;
        final LabyrinthDragonEntity d;
        final Vec3[] been = new Vec3[16];
        int t, up, rose, warned;
        double high;

        Watch(GameTestHelper h, LabyrinthDragonEntity d) {
            // it flies a little over the border of the template, and where nothing ticks it would stand still in the air
            net.minecraft.world.level.ChunkPos a = new net.minecraft.world.level.ChunkPos(h.absolutePos(new BlockPos(-16, 0, -16))), b = new net.minecraft.world.level.ChunkPos(h.absolutePos(new BlockPos(63, 0, 63)));
            net.minecraft.world.level.ChunkPos.rangeClosed(a, b).forEach(c -> h.getLevel().setChunkForced(c.x, c.z, true));
            this.h = h;
            this.d = d;
        }

        void tick() {
            t++;
            if (d.act() == Act.RISE && warned == 0) warned = t;
            Vec3 p = h.relativeVec(d.position());
            high = Math.max(high, p.y);
            if (!DragonProbe.flying(d)) { up = 0; return; }
            if (rose == 0) rose = t;
            if (Math.abs(p.x - 24) > 26.5 || Math.abs(p.z - 24) > 26.5) h.fail("it leaves its ground: " + tell(h, d));
            if (!h.getLevel().noCollision(d, d.getBoundingBox().deflate(0.1))) h.fail("it is in a wall: " + tell(h, d));
            Vec3 was = been[up % been.length];
            been[up++ % been.length] = p;
            if (up > 30 && was.distanceTo(p) < 1.6) h.fail("it hangs in one place: " + was.distanceTo(p) + " in " + been.length + " ticks, " + tell(h, d) + java.util.Arrays.stream(been).map(v -> String.format(" (%.1f %.1f %.1f)", v.x, v.y, v.z)).reduce("", String::concat));
        }
    }

    private static void round(GameTestHelper h, ServerPlayer p, int t, double far, double y, double pace) {
        double a = t * pace / far;
        at(h, p, 24.5 + Math.cos(a) * far, y, 24.5 + Math.sin(a) * far, false);
    }

    /** Seen for the first time while it is on the wing, over nothing at all or between walls: its body is where it is, and not a thought takes for ever. */
    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 100)
    public static void firstSeenOnTheWingItIsWhole(GameTestHelper h) {
        for (int walls = 0; walls < 2; walls++) for (int i = 0; i < 40; i++) {
            boolean rock = walls == 1;
            var m = new com.fimkov.witchsatelier.client.model.DragonMotion(i);
            var ground = new com.fimkov.witchsatelier.client.model.DragonMotion.Ground() {
                @Override
                public float top(double x, double z, double from) {
                    return -10000;
                }

                @Override
                public boolean block(int x, int y, int z, float[] box) {
                    for (int k = 0; k < 3; k++) {
                        box[k] = 0;
                        box[k + 3] = 1;
                    }
                    return rock;
                }
            };
            double x = -1516.43 + i * 0.37, y = 146.27 + i * 0.113, z = 462.72 + i * 0.29;
            for (int t = 0; t < 30; t++) {
                m.update(1250 + t, x + t * 0.6, y, z, 80 + i * 9, false, LabyrinthDragonEntity.Act.NONE, 58 + t, false, LabyrinthDragonEntity.Mood.HUNTING, null, ground);
                for (float f : m.bones) if (!(Math.abs(f) < 60)) {
                    h.fail("its body flew apart after " + t + " ticks: " + f + (rock ? " in the rock" : " over nothing"));
                    return;
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = TOWN, batch = BATCH, skyAccess = true, timeoutTicks = 1500)
    public static void itFliesAfterWhomNoLeapReaches(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 8.5, 0);
        ServerPlayer p = witch(h, 24.5, 44, 34.5);
        Watch w = new Watch(h, d);
        h.onEachTick(() -> {
            w.tick();
            if (p.getHealth() == 20) at(h, p, 24.5, 44, 34.5, false);
        });
        h.startSequence().thenWaitUntil(() -> { if (p.getHealth() == 20) h.fail("it should have her: " + tell(h, d) + ", as high as " + w.high); }).thenExecute(() -> {
            if (w.rose == 0 || w.rose - w.warned < 30) h.fail("she had no warning of it: " + w.warned + " " + w.rose);
            if (d.act() != Act.SNATCH) h.fail("struck by " + d.act());
            if (p.getHealth() < 9) h.fail("that is more than a heavy knock: " + p.getHealth());
            WitchsAtelier.LOGGER.info("[dragon] flying it had her after {} ticks, {} after it rose, at dive {}; {} left", w.t, w.t - w.rose, DragonProbe.dives(d), p.getHealth());
            p.setGameMode(GameType.SPECTATOR);
        }).thenWaitUntil(() -> { if (DragonProbe.flying(d) || !d.onGround()) h.fail("it should land: " + tell(h, d)); }).thenExecute(() -> end(h, d, p));
    }

    @GameTest(template = TOWN, batch = BATCH, skyAccess = true, timeoutTicks = 2400)
    public static void itReachesWhoeverCirclesOverTheCity(GameTestHelper h) {
        town(h);
        LabyrinthDragonEntity d = dragon(h, 3.5, 1, 3.5, 0);
        ServerPlayer p = witch(h, 24.5, 1, 1.5);
        Watch w = new Watch(h, d);
        h.runAfterDelay(5, () -> DragonProbe.cost(d));
        h.onEachTick(() -> {
            w.tick();
            if (p.getHealth() == 20) round(h, p, w.t, 17, 40, 0.3);
        });
        h.startSequence().thenWaitUntil(() -> { if (p.getHealth() == 20) h.fail("it should have her: " + tell(h, d) + ", dives " + DragonProbe.dives(d)); }).thenExecute(() -> {
            double[] cost = DragonProbe.cost(d);
            if (DragonProbe.longest(d) == 0) h.fail("it never flew");
            if (cost[0] > 0.6) h.fail("too dear: " + cost[0]);
            WitchsAtelier.LOGGER.info("[dragon] circling she was struck after {} ticks at dive {}; {} ms a tick, {} at most in {}", w.t, DragonProbe.dives(d), String.format("%.3f", cost[0]), String.format("%.3f", cost[1]), DragonProbe.dearest(d));
            end(h, d, p);
        });
    }

    /** She turns aside as soon as it dives, no faster than plain shoes go. */
    @GameTest(template = TOWN, batch = "zz0", skyAccess = true, timeoutTicks = 2600)
    public static void zz0dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz0", skyAccess = true, timeoutTicks = 2600)
    public static void zz1dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz0", skyAccess = true, timeoutTicks = 2600)
    public static void zz2dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz0", skyAccess = true, timeoutTicks = 2600)
    public static void zz3dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz0", skyAccess = true, timeoutTicks = 2600)
    public static void zz4dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz0", skyAccess = true, timeoutTicks = 2600)
    public static void zz5dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz0", skyAccess = true, timeoutTicks = 2600)
    public static void zz6dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz0", skyAccess = true, timeoutTicks = 2600)
    public static void zz7dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz0", skyAccess = true, timeoutTicks = 2600)
    public static void zz8dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz0", skyAccess = true, timeoutTicks = 2600)
    public static void zz9dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz0", skyAccess = true, timeoutTicks = 2600)
    public static void zz10dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz0", skyAccess = true, timeoutTicks = 2600)
    public static void zz11dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz1", skyAccess = true, timeoutTicks = 2600)
    public static void zz12dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz1", skyAccess = true, timeoutTicks = 2600)
    public static void zz13dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz1", skyAccess = true, timeoutTicks = 2600)
    public static void zz14dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz1", skyAccess = true, timeoutTicks = 2600)
    public static void zz15dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz1", skyAccess = true, timeoutTicks = 2600)
    public static void zz16dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz1", skyAccess = true, timeoutTicks = 2600)
    public static void zz17dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz1", skyAccess = true, timeoutTicks = 2600)
    public static void zz18dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz1", skyAccess = true, timeoutTicks = 2600)
    public static void zz19dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz1", skyAccess = true, timeoutTicks = 2600)
    public static void zz20dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz1", skyAccess = true, timeoutTicks = 2600)
    public static void zz21dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz1", skyAccess = true, timeoutTicks = 2600)
    public static void zz22dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = "zz1", skyAccess = true, timeoutTicks = 2600)
    public static void zz23dive(GameTestHelper h) { aDiveIsTurnedAwayFrom(h); }

    @GameTest(template = TOWN, batch = BATCH, skyAccess = true, timeoutTicks = 3600)
    public static void aDiveIsTurnedAwayFrom(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 8.5, 0);
        ServerPlayer p = witch(h, 24.5, 44, 34.5);
        Watch w = new Watch(h, d);
        Vec3[] go = {new Vec3(24.5, 44, 28.5), Vec3.ZERO};
        int[] dives = {0};
        h.onEachTick(() -> {
            w.tick();
            if (DragonProbe.dives(d) > dives[0]) {
                dives[0]++;
                Vec3 on = d.getDeltaMovement().multiply(1, 0, 1).normalize(), side = new Vec3(-on.z, 0, on.x);
                if (side.dot(new Vec3(24.5, 0, 24.5).subtract(go[0])) < 0) side = side.scale(-1);
                go[1] = side.scale(0.3);
            }
            if (d.act() == Act.DIVE || d.act() == Act.SNATCH) go[0] = go[0].add(go[1]);
            at(h, p, go[0].x, go[0].y, go[0].z, false);
            // on the ground between two flights it may well claw at who comes that low
            if (d.act() != Act.SNATCH) p.setHealth(20);
            if (p.getHealth() < 20) h.fail("she turned off, and yet it had her in dive " + dives[0] + ": " + tell(h, d));
        });
        h.startSequence().thenWaitUntil(() -> { if (dives[0] < 3) h.fail("it should have dived three times, not " + dives[0] + ": " + tell(h, d)); })
                .thenIdle(45).thenExecute(() -> end(h, d, p));
    }

    @GameTest(template = TOWN, batch = BATCH, skyAccess = true, timeoutTicks = 2600)
    public static void outOfBreathItLandsAndRests(GameTestHelper h) {
        town(h);
        LabyrinthDragonEntity d = dragon(h, 3.5, 1, 3.5, 0);
        ServerPlayer p = witch(h, 24.5, 44, 24.5);
        Watch w = new Watch(h, d);
        int[] down = {0}, up = {0};
        h.onEachTick(() -> {
            w.tick();
            p.setHealth(20);
            round(h, p, w.t, 15, 44, 0.45);
            boolean flies = DragonProbe.flying(d);
            if (w.rose > 0 && down[0] == 0 && !flies) down[0] = w.t;
            if (down[0] > 0 && up[0] == 0 && flies) up[0] = w.t;
        });
        h.startSequence().thenWaitUntil(() -> { if (down[0] == 0) h.fail("it should land some time: " + tell(h, d) + ", aloft " + DragonProbe.aloft(d)); }).thenExecute(() -> {
            if (!d.onGround()) h.fail("it did not land, it fell: " + tell(h, d));
            if (down[0] - w.rose < 200 || down[0] - w.rose > 440) h.fail("aloft for " + (down[0] - w.rose));
            if (!DragonProbe.winded(d)) h.fail("it should be out of breath");
        }).thenWaitUntil(() -> { if (up[0] == 0) h.fail("rested, it should rise again: " + tell(h, d)); }).thenExecute(() -> {
            if (up[0] - down[0] < 400) h.fail("it rested only " + (up[0] - down[0]));
            WitchsAtelier.LOGGER.info("[dragon] aloft for {} ticks, {} on the ground before the next", down[0] - w.rose, up[0] - down[0]);
            end(h, d, p);
        });
    }

    /** She comes down behind a house while it flies, and is not to be seen after: it lands near there, looks about, and lets her go. */
    @GameTest(template = TOWN, batch = BATCH, skyAccess = true, timeoutTicks = 2400)
    public static void whoeverHidesUnderItsFlightIsLookedForOnFoot(GameTestHelper h) {
        town(h);
        LabyrinthDragonEntity d = dragon(h, 3.5, 1, 3.5, 0);
        ServerPlayer p = witch(h, 31.5, 44, 31.5);
        Watch w = new Watch(h, d);
        int[] hid = {0}, landed = {0};
        h.onEachTick(() -> {
            w.tick();
            p.setHealth(20);
            if (hid[0] == 0) {
                at(h, p, 31.5, 44, 31.5, false);
                if (DragonProbe.aloft(d) < 60) return;
                hid[0] = w.t;
                at(h, p, 31.5, 1, 31.5, true);
            } else if (w.t == hid[0] + 6) p.setGameMode(GameType.SPECTATOR);
            if (hid[0] > 0 && landed[0] == 0 && !DragonProbe.flying(d) && d.onGround()) landed[0] = w.t;
            if (hid[0] > 0 && w.t > hid[0] + 8 && DragonProbe.plan(d).equals("SKY")) h.fail("nobody is in the air: " + tell(h, d));
        });
        h.startSequence().thenWaitUntil(() -> { if (landed[0] == 0) h.fail("it should land: " + tell(h, d)); }).thenExecute(() -> {
            Vec3 at = h.relativeVec(d.position());
            if (landed[0] - hid[0] > 220) h.fail("it took " + (landed[0] - hid[0]) + " to come down");
            if (Math.hypot(at.x - 31.5, at.z - 31.5) > 20) h.fail("it landed far from where she did: " + at);
            WitchsAtelier.LOGGER.info("[dragon] down {} ticks after her, {} blocks from there", landed[0] - hid[0], Math.round(Math.hypot(at.x - 31.5, at.z - 31.5)));
        }).thenWaitUntil(() -> { if (DragonProbe.after(d, p) || d.mood() == Mood.HUNTING) h.fail("it should let her go in time: " + tell(h, d)); })
                .thenExecute(() -> end(h, d, p));
    }

    /** Whatever befalls it up there, it comes down. */
    private static void struckInTheAir(GameTestHelper h, Consumer<LabyrinthDragonEntity> what, Consumer<LabyrinthDragonEntity> then) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 8.5, 0);
        ServerPlayer p = witch(h, 24.5, 46, 34.5);
        int[] t = {0};
        h.onEachTick(() -> {
            if (t[0] == 0) round(h, p, d.tickCount, 12, 46, 0.4);
            p.setHealth(20);
            if (t[0] > 0) t[0]++;
        });
        h.startSequence().thenWaitUntil(() -> { if (DragonProbe.aloft(d) < 70) h.fail("not up yet: " + tell(h, d)); }).thenExecute(() -> {
            t[0] = 1;
            p.setGameMode(GameType.SPECTATOR);
            what.accept(d);
        }).thenWaitUntil(() -> { if (!d.onGround() || DragonProbe.flying(d)) h.fail("it hangs in the air: " + tell(h, d)); }).thenExecute(() -> {
            if (t[0] > 320) h.fail("it took " + t[0] + " ticks to come down");
            WitchsAtelier.LOGGER.info("[dragon] down after {} ticks, {} health, {}", t[0], d.getHealth(), d.act());
            then.accept(d);
            end(h, d, p);
        });
    }

    @GameTest(template = TOWN, batch = BATCH, skyAccess = true, timeoutTicks = 1500)
    public static void turnedToStoneItFallsOutOfTheAir(GameTestHelper h) {
        struckInTheAir(h, LabyrinthDragonEntity::stiffen, d -> { if (d.getHealth() >= 300 || d.getHealth() < 250 || !d.isAlive()) h.fail("the fall should hurt it a little: " + d.getHealth()); });
    }

    @GameTest(template = TOWN, batch = BATCH, skyAccess = true, timeoutTicks = 1500)
    public static void asleepItFallsAndTheFallWakesIt(GameTestHelper h) {
        struckInTheAir(h, d -> d.act(Act.SLEEP), d -> { if (d.act() != Act.WAKE && !d.asleep()) h.fail("it should have slept until it came down: " + d.act()); });
    }

    @GameTest(template = TOWN, batch = BATCH, skyAccess = true, timeoutTicks = 1500)
    public static void dazzledItComesDown(GameTestHelper h) {
        struckInTheAir(h, d -> { if (d.getTarget() == null) h.fail("it has no aim"); d.setTarget(null); }, d -> {});
    }

    @GameTest(template = TOWN, batch = BATCH, skyAccess = true, timeoutTicks = 1500)
    public static void withNobodyLeftItComesDown(GameTestHelper h) {
        struckInTheAir(h, LabyrinthDragonEntity::forget, d -> {});
    }

    @GameTest(template = TOWN, batch = BATCH, skyAccess = true, timeoutTicks = 1500)
    public static void deadItFallsOutOfTheAir(GameTestHelper h) {
        struckInTheAir(h, d -> d.hurt(d.damageSources().genericKill(), 10000), d -> { if (d.isAlive()) h.fail("it should be dead"); });
    }

    /** Written away in mid flight and read again, it comes down and must rest as if it had landed. */
    @GameTest(template = TOWN, batch = BATCH, skyAccess = true, timeoutTicks = 1500)
    public static void aRestartInTheAirDoesNotLeaveItThere(GameTestHelper h) {
        town(h);
        LabyrinthDragonEntity d = dragon(h, 3.5, 1, 3.5, 0);
        ServerPlayer p = witch(h, 24.5, 46, 24.5);
        LabyrinthDragonEntity[] again = {null};
        int[] t = {0};
        h.onEachTick(() -> { if (++t[0] > 0 && again[0] == null) round(h, p, t[0], 12, 46, 0.4); p.setHealth(20); });
        h.startSequence().thenWaitUntil(() -> { if (DragonProbe.aloft(d) < 70) h.fail("not up yet: " + tell(h, d)); }).thenExecute(() -> {
            CompoundTag kept = d.saveWithoutId(new CompoundTag());
            d.discard();
            p.setGameMode(GameType.SPECTATOR);
            again[0] = ModEntities.LABYRINTH_DRAGON.get().create(h.getLevel());
            again[0].load(kept);
            h.getLevel().addFreshEntity(again[0]);
            t[0] = 0;
        }).thenWaitUntil(() -> { if (!again[0].onGround()) h.fail("it hangs in the air: " + tell(h, again[0])); }).thenExecute(() -> {
            if (t[0] > 200) h.fail("it took " + t[0]);
            if (again[0].act() == Act.FLY || again[0].getHealth() < 300) h.fail("it should have glided down: " + tell(h, again[0]) + " " + again[0].getHealth());
        }).thenIdle(3).thenExecute(() -> {
            if (DragonProbe.launch(again[0], p.position()) || !DragonProbe.winded(again[0])) h.fail("it should still be out of breath");
            end(h, again[0], p);
        });
    }

    /** A cave of a city: a roof of rock over it, pillars up to that, and she flies among them. */
    @GameTest(template = TOWN, batch = BATCH, skyAccess = true, timeoutTicks = 2600)
    public static void itFliesIntoNothing(GameTestHelper h) {
        town(h);
        box(h, 0, 46, 0, 47, 46, 47, Blocks.OBSIDIAN);
        for (int[] c : new int[][]{{14, 14}, {31, 30}}) box(h, c[0], 1, c[1], c[0] + 3, 45, c[1] + 3, Blocks.OBSIDIAN);
        LabyrinthDragonEntity d = dragon(h, 3.5, 1, 3.5, 0);
        ServerPlayer p = witch(h, 24.5, 33, 24.5);
        DragonProbe.eager(d);
        Watch w = new Watch(h, d);
        int[] flown = {0};
        h.onEachTick(() -> {
            w.tick();
            p.setHealth(20);
            round(h, p, w.t, 20, 33, 0.5);
            if (DragonProbe.flying(d)) flown[0]++;
        });
        h.startSequence().thenWaitUntil(() -> { if (flown[0] < 500) h.fail("it should have flown longer: " + flown[0] + " " + tell(h, d)); }).thenExecute(() -> {
            WitchsAtelier.LOGGER.info("[dragon] among pillars it dived {} times in {} ticks of flight", DragonProbe.dives(d), flown[0]);
            end(h, d, p);
        });
    }

    /** Bound or badly hurt it stays on the ground. */
    @GameTest(template = TOWN, batch = BATCH, skyAccess = true, timeoutTicks = 200)
    public static void badlyHurtItCannotFly(GameTestHelper h) {
        ground(h);
        LabyrinthDragonEntity d = dragon(h, 24.5, 1, 24.5, 0);
        h.runAfterDelay(10, () -> {
            d.mood(Mood.HURT);
            Vec3 to = h.absoluteVec(new Vec3(24.5, 40, 40.5));
            if (DragonProbe.launch(d, to)) h.fail("so hurt it should not rise");
            d.mood(Mood.HUNTING);
            if (!DragonProbe.launch(d, to)) h.fail("it should rise from open ground");
            end(h, d);
        });
    }
}
