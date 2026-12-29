package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.entity.BrushbuddyEntity;
import com.fimkov.witchsatelier.entity.DragonProbe;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.entity.StrangerRun;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.storage.GlyphLevelData;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.world.labyrinth.ArchWall;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthGates;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths.Cell;
import com.fimkov.witchsatelier.world.labyrinth.Passages;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The way into the labyrinth: the Stranger's run, his passage, coming to again inside, the gates, and coming home. */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class LabyrinthWayGameTests {
    private LabyrinthWayGameTests() {}

    static final String TOWN = "dragon_town", BATCH = "labyrinth_way";

    // ------------------------------------------------------------------------------------------------ set up

    static MinecraftServer server(GameTestHelper h) {
        return h.getLevel().getServer();
    }

    static LabyrinthLives lives(GameTestHelper h) {
        return LabyrinthLives.of(server(h));
    }

    static ServerLevel lab(GameTestHelper h) {
        return LabyrinthLives.labyrinth(server(h));
    }

    private static void box(GameTestHelper h, int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++)
            h.getLevel().setBlock(h.absolutePos(new BlockPos(x, y, z)), b.defaultBlockState(), 2);
    }

    /** Three houses with lanes between them, and what people have about their houses. */
    private static void houses(GameTestHelper h) {
        box(h, 0, 0, 0, 47, 0, 47, Blocks.STONE);
        box(h, 18, 1, 16, 26, 5, 24, Blocks.STONE_BRICKS);
        box(h, 32, 1, 10, 40, 5, 20, Blocks.SPRUCE_PLANKS);
        box(h, 30, 1, 30, 40, 5, 40, Blocks.BRICKS);
        box(h, 28, 0, 22, 34, 0, 27, Blocks.FARMLAND);
        box(h, 28, 1, 22, 34, 1, 27, Blocks.WHEAT);
        box(h, 27, 1, 20, 31, 1, 20, Blocks.STONE_PRESSURE_PLATE);
        box(h, 27, 1, 28, 31, 1, 28, Blocks.TRIPWIRE);
        h.setBlock(29, 1, 25, Blocks.TORCH);
    }

    private static List<BlockState> all(GameTestHelper h) {
        List<BlockState> out = new ArrayList<>();
        for (int x = 0; x < 48; x++) for (int y = 0; y < 12; y++) for (int z = 0; z < 48; z++) out.add(h.getLevel().getBlockState(h.absolutePos(new BlockPos(x, y, z))));
        return out;
    }

    static ServerPlayer join(MinecraftServer server, ServerLevel level, UUID id) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(id, "way-" + id.toString().substring(0, 6)), false);
        ServerPlayer p = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
        Connection c = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(c);
        server.getPlayerList().placeNewPlayer(c, p, cookie);
        return p;
    }

    static ServerPlayer player(GameTestHelper h, Vec3 at) {
        ServerPlayer p = join(server(h), h.getLevel(), UUID.randomUUID());
        p.setGameMode(GameType.SURVIVAL);
        p.setInvulnerable(true);
        p.teleportTo(h.getLevel(), at.x, at.y, at.z, 0, 0);
        return p;
    }

    static void out(GameTestHelper h, ServerPlayer... who) {
        for (ServerPlayer p : who) {
            ServerPlayer now = server(h).getPlayerList().getPlayer(p.getUUID());
            if (now != null) server(h).getPlayerList().remove(now);
        }
    }

    static ServerPlayer now(GameTestHelper h, ServerPlayer p) {
        return server(h).getPlayerList().getPlayer(p.getUUID());
    }

    /** A wall with an open passage in it and those people a step before it. */
    static final class Visit {
        final GameTestHelper h;
        final ArchWall wall;
        final LabyrinthLives.Ready ready;
        final List<ServerPlayer> people = new ArrayList<>();
        Passages.Passage passage;

        Visit(GameTestHelper h, int n) {
            this.h = h;
            box(h, 0, 0, 0, 47, 0, 47, Blocks.STONE);
            box(h, 10, 1, 10, 20, 5, 12, Blocks.STONE_BRICKS);
            wall = new ArchWall(h.absolutePos(new BlockPos(15, 1, 13)), Direction.SOUTH);
            if (!ArchWall.fits(h.getLevel(), wall.floor(), wall.face())) h.fail("a passage should fit on a plain wall");
            ready = lives(h).ready(server(h));
            for (int i = 0; i < n; i++) people.add(player(h, wall.before(2.5)));
        }

        /** Asked every tick until the passage can be walked into. */
        void opens() {
            boolean there = ready.tick();
            if (!there) slowly(4);
            if (passage == null && there) passage = Passages.open(h.getLevel(), wall, Passages.Kind.IN, ready, 400);
            if (passage == null || !passage.open()) h.fail("the passage is not open yet");
        }

        void walk(ServerPlayer p) {
            step(p, wall);
        }

        LabyrinthLives.Life life() {
            return lives(h).at(ready.cell);
        }

        void done() {
            if (life() != null) lives(h).end(life(), LabyrinthLives.Cause.COMMAND);
            for (ServerPlayer p : people) out(h, p);
        }
    }

    /** One step on into the wall, as far as the wall lets her, and the word of her client that she walks on. */
    private static void step(ServerPlayer p, ArchWall wall) {
        if (p.level().dimension() == LabyrinthDragonEntity.LABYRINTH && wall.floor().distSqr(p.blockPosition()) > 400) return;
        Vec3 to = wall.before(0.31), by = to.subtract(p.position());
        if (by.length() > 0.02) p.setPos(p.position().add(by.scale(Math.min(1, 0.2 / by.length()))));
        presses(p, wall);
    }

    private static void presses(ServerPlayer p, ArchWall wall) {
        for (Passages.Passage one : Passages.in(p.serverLevel())) if (one.wall.equals(wall)) Passages.push(p, one.id);
    }

    static boolean inside(ServerPlayer p) {
        return p != null && p.level().dimension() == LabyrinthDragonEntity.LABYRINTH;
    }

    private static void home(GameTestHelper h, Visit v, ServerPlayer was) {
        ServerPlayer p = now(h, was);
        if (inside(p)) h.fail("still in the labyrinth");
        if (p.level() != h.getLevel() || p.position().distanceTo(v.wall.before(1.3)) > 3) h.fail("not home where she went in, but " + p.position().distanceTo(v.wall.before(1.3)) + " off");
    }

    // ------------------------------------------------------------------------------------------------ he turns up and runs

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 200, skyAccess = true)
    public static void heTurnsUpOnlyForThoseHeKnows(GameTestHelper h) {
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(5, 1, 5)));
        int without = 0, with = 0, nights = 4000;
        for (int n = 0; n < nights; n++) if (StrangerRun.wanted(h.getLevel(), p, n)) without++;
        p.getPersistentData().putBoolean(StrangerEntity.GIFT_TAG, true);
        for (int n = 0; n < nights; n++) if (StrangerRun.wanted(h.getLevel(), p, n)) with++;
        double chance = ServerConfig.get(ServerConfig.LABYRINTH_CHANCE), rate = with / (double) nights;
        boolean nobed = StrangerRun.athome(h.getLevel(), p);
        p.setRespawnPosition(h.getLevel().dimension(), h.absolutePos(new BlockPos(9, 1, 9)), 0, true, false);
        var chunk = h.getLevel().getChunkAt(h.absolutePos(new BlockPos(9, 1, 9)));
        long lived = chunk.getInhabitedTime();
        chunk.setInhabitedTime(100);
        boolean fresh = StrangerRun.athome(h.getLevel(), p);
        chunk.setInhabitedTime(30000);
        boolean home = StrangerRun.athome(h.getLevel(), p);
        chunk.setInhabitedTime(lived);
        out(h, p);
        if (without > 0) h.fail("he turned up for somebody who never had his book");
        if (Math.abs(rate - chance) > 0.03) h.fail("he turns up on " + rate + " of the nights, not on " + chance);
        if (nobed || fresh || !home) h.fail("her settlement is known wrongly: " + nobed + " " + fresh + " " + home);
        h.succeed();
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_spots", timeoutTicks = 200, skyAccess = true)
    public static void heFindsACornerAndAWall(GameTestHelper h) {
        houses(h);
        List<BlockState> before = all(h);
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(12.5, 1, 27.5)));
        int came = 0;
        for (int i = 0; i < 12; i++) {
            p.setYRot(i * 30);
            p.setYHeadRot(i * 30);
            StrangerEntity s = StrangerRun.appear(p);
            if (s == null) continue;
            came++;
            Vec3 to = s.getEyePosition().subtract(p.getEyePosition()).normalize();
            ArchWall wall = s.run().goal();
            boolean fits = ArchWall.fits(h.getLevel(), wall.floor(), wall.face());
            double off = s.distanceTo(p), seen = p.getViewVector(1).dot(to);
            s.discard();
            if (off < 10 || off > 34) h.fail("he stands " + off + " off");
            if (seen > 0.8) h.fail("he appeared before her eyes");
            if (!fits) h.fail("that is no wall for a passage");
        }
        out(h, p);
        if (came < 8) h.fail("between houses he should find his place nearly always, did " + came + " times of 12");
        if (!before.equals(all(h))) h.fail("he changed something by turning up");
        h.succeed();
    }

    private static StrangerEntity stands(GameTestHelper h, ServerPlayer p, Vec3 at, ArchWall wall) {
        StrangerEntity s = ModEntities.STRANGER.get().create(h.getLevel());
        Vec3 v = h.absoluteVec(at);
        s.moveTo(v.x, v.y, v.z, 90, 0);
        s.debugSeat(StrangerEntity.STANDING, true);
        s.setOnGround(true);
        StrangerRun.begin(s, p, wall);
        h.getLevel().addFreshEntity(s);
        return s;
    }

    /** The tests' ticks are hundreds a second, and drawing up a city takes its time all the same. */
    private static boolean ready(StrangerEntity s) {
        if (s.run().ready()) return true;
        if (s.runPhase() == StrangerRun.Phase.LOOK) s.run().debugPatience();
        slowly(30);
        return false;
    }

    static void slowly(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void lookAt(ServerPlayer p, Vec3 at) {
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, at);
    }

    /** The whole of it: noticed he runs, keeps ahead, opens the arch and is gone in it; she follows and is in the labyrinth; no block is another. */
    @GameTest(template = TOWN, batch = "labyrinth_way_chase", timeoutTicks = 24000, skyAccess = true)
    public static void heRunsAndSheFollowsHimIn(GameTestHelper h) {
        houses(h);
        // behind the far house, out of sight
        ArchWall wall = new ArchWall(h.absolutePos(new BlockPos(41, 1, 35)), Direction.EAST);
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(6.5, 1, 27.5)));
        List<BlockState> before = all(h);
        StrangerEntity s = stands(h, p, new Vec3(22.5, 1, 27.5), wall);
        double[] least = {99}, most = {0}, fast = {0};
        int[] hits = {0}, looked = {0}, ran = {0};
        Vec3[] was = {s.position()};
        List<Vec3> trail = new ArrayList<>();
        boolean[] ready = {false}, met = {false};
        h.onEachTick(() -> {
            if (inside(now(h, p)) || !(ready[0] |= ready(s))) return;
            if (s.isAlive()) {
                lookAt(p, s.getEyePosition());
                double d = s.distanceTo(p);
                if (s.runPhase() == StrangerRun.Phase.RUN) {
                    ran[0]++;
                    least[0] = Math.min(least[0], d);
                    most[0] = Math.max(most[0], d);
                    fast[0] = Math.max(fast[0], s.position().subtract(was[0]).horizontalDistance());
                    if (s.over() != 0) looked[0]++;
                    if (ran[0] % 30 == 0 && s.hurt(h.getLevel().damageSources().playerAttack(p), 100)) hits[0]++;
                }
                was[0] = s.position();
                if (trail.isEmpty() || trail.get(trail.size() - 1).distanceTo(s.position()) > 0.5) trail.add(s.position());
            }
            met[0] |= s.runPhase() == StrangerRun.Phase.MEET;
            // she runs after him the way he went, as fast as somebody sprinting and leaping
            if (s.runPhase().ordinal() > StrangerRun.Phase.MEET.ordinal() || !s.isAlive()) {
                Vec3 to = trail.isEmpty() ? wall.before(0.31) : trail.get(0);
                if (!s.isAlive() && trail.size() <= 1) to = wall.before(0.31);
                Vec3 by = to.subtract(p.position());
                if (by.length() < 0.6 && !trail.isEmpty()) trail.remove(0);
                if (by.length() > 0.01) p.setPos(p.position().add(by.scale(Math.min(1, 0.29 / by.length()))));
                presses(p, wall);
            }
        });
        h.startSequence().thenWaitUntil(() -> { if (!inside(now(h, p))) h.fail("she is not in the labyrinth: he " + s.runPhase() + " " + h.relativeVec(s.position()) + ", she " + h.relativeVec(p.position())); }).thenExecute(() -> {
            WitchsAtelier.LOGGER.info("[trace] chase: ran {} ticks, gap {} to {}, fastest {}, looked back {} ticks", ran[0], least[0], most[0], fast[0], looked[0]);
            boolean same = before.equals(all(h));
            var life = lives(h).lifeOf(p.getUUID());
            if (life != null) lives(h).end(life, LabyrinthLives.Cause.COMMAND);
            if (!same) h.fail("something was changed by the chase or the passage");
            if (hits[0] > 0) h.fail("he can be hurt while he runs");
            if (s.isAlive()) h.fail("he should have gone in first");
            if (least[0] < 1.5) h.fail("he let himself be caught: " + least[0]);
            if (most[0] > 24) h.fail("he ran out of sight: " + most[0]);
            if (looked[0] < 5) h.fail("he never looked back");
            if (!met[0]) h.fail("he did not hold her eye before he ran");
        }).thenIdle(20).thenExecute(() -> { out(h, p); if (!before.equals(all(h))) h.fail("the passage left something"); }).thenSucceed();
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_alone", timeoutTicks = 24000, skyAccess = true)
    public static void notFollowingHimChangesNothing(GameTestHelper h) {
        houses(h);
        ArchWall wall = new ArchWall(h.absolutePos(new BlockPos(41, 1, 35)), Direction.EAST);
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(6.5, 1, 27.5)));
        List<BlockState> before = all(h);
        int lives = lives(h).all().size();
        StrangerEntity s = stands(h, p, new Vec3(22.5, 1, 27.5), wall);
        Vec3 at = p.position();
        boolean[] ran = {false}, waited = {false};
        h.onEachTick(() -> {
            if (!s.isAlive()) return;
            lookAt(p, s.getEyePosition());
            ran[0] |= s.runPhase() == StrangerRun.Phase.RUN;
            waited[0] |= s.runPhase() == StrangerRun.Phase.WAIT;
        });
        h.startSequence().thenWaitUntil(() -> { if (s.isAlive()) h.fail("he is still there, " + s.runPhase()); }).thenIdle(60).thenExecute(() -> {
            boolean lately = lives(h).lately(p.getUUID(), 1000000), here = p.level() == h.getLevel() && p.position().distanceTo(at) < 0.1;
            out(h, p);
            if (!ran[0] || !waited[0]) h.fail("he should run and wait for her: " + ran[0] + " " + waited[0]);
            if (!before.equals(all(h))) h.fail("something was changed");
            if (!here || lately || lives(h).all().size() != lives) h.fail("something happened to her who stayed: " + here + " " + lately);
            if (!Passages.in(h.getLevel()).isEmpty()) h.fail("a passage opened for nobody");
        }).thenSucceed();
    }

    private interface Gone { void go(ServerPlayer p); }

    /** She is suddenly no longer there while he runs, or while he draws: he goes his way, and his arch shuts by itself. */
    private static void without(GameTestHelper h, StrangerRun.Phase when, Gone how) {
        houses(h);
        ArchWall wall = new ArchWall(h.absolutePos(new BlockPos(22, 1, 25)), Direction.SOUTH);
        // far enough from him not to be shooed, near enough to his wall not to fall behind
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(11.5, 1, 31.5)));
        List<BlockState> before = all(h);
        StrangerEntity s = stands(h, p, new Vec3(16.5, 1, 40.5), wall);
        Cell[] cell = {null};
        h.startSequence().thenWaitUntil(() -> { if (!ready(s)) h.fail("no labyrinth is ready yet"); })
                .thenExecute(() -> s.hurt(h.getLevel().damageSources().playerAttack(p), 1)).thenWaitUntil(() -> {
            if (!s.isAlive()) h.fail("he is gone already");
            if (s.runPhase() != when || when == StrangerRun.Phase.DRAW && s.run().passage() == null) h.fail("he is not so far: " + s.runPhase());
        }).thenExecute(() -> {
            for (var one : Passages.in(h.getLevel())) cell[0] = one.leadsTo();
            how.go(p);
        }).thenWaitUntil(() -> { if (s.isAlive()) h.fail("he is still there, " + s.runPhase()); })
                .thenWaitUntil(() -> { if (!Passages.in(h.getLevel()).isEmpty()) h.fail("his arch is still there"); }).thenExecute(() -> {
            out(h, p);
            if (!before.equals(all(h))) h.fail("something was changed");
            LabyrinthLives.Ready next = lives(h).ready(server(h));
            lives(h).release(next);
            if (cell[0] != null && !cell[0].equals(next.cell)) h.fail("the labyrinth nobody went into is wasted: " + cell[0] + ", next is " + next.cell);
        }).thenSucceed();
    }

    private static void dies(ServerPlayer p) {
        p.setInvulnerable(false);
        p.die(p.damageSources().generic());
        p.setHealth(0);
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_quits", timeoutTicks = 24000, skyAccess = true)
    public static void sheQuitsWhileHeDraws(GameTestHelper h) {
        without(h, StrangerRun.Phase.DRAW, p -> out(h, p));
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_quits_early", timeoutTicks = 24000, skyAccess = true)
    public static void sheQuitsWhileHeRuns(GameTestHelper h) {
        without(h, StrangerRun.Phase.RUN, p -> out(h, p));
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_dies", timeoutTicks = 24000, skyAccess = true)
    public static void sheDiesWhileHeDraws(GameTestHelper h) {
        without(h, StrangerRun.Phase.DRAW, LabyrinthWayGameTests::dies);
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_elsewhere", timeoutTicks = 24000, skyAccess = true)
    public static void sheIsInAnotherWorldWhileHeDraws(GameTestHelper h) {
        without(h, StrangerRun.Phase.DRAW, p -> p.teleportTo(server(h).getLevel(Level.END), 0.5, 80, 0.5, 0, 0));
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_far", timeoutTicks = 24000, skyAccess = true)
    public static void sheIsFarAwayWhileHeRuns(GameTestHelper h) {
        without(h, StrangerRun.Phase.RUN, p -> p.setPos(p.getX() + 3000, p.getY() + 60, p.getZ()));
    }

    /** She never turns round to him: he goes again, and the night is not used up. */
    @GameTest(template = TOWN, batch = "labyrinth_way_unnoticed", timeoutTicks = 4000, skyAccess = true)
    public static void unnoticedHeMayComeAgain(GameTestHelper h) {
        houses(h);
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(12.5, 1, 27.5)));
        List<BlockState> before = all(h);
        long night = Math.floorDiv(h.getLevel().getDayTime(), 24000L);
        StrangerEntity s = StrangerRun.appear(p);
        if (s == null) h.fail("he found no place");
        Vec3[] at = {s.position()};
        int[] moved = {0};
        h.onEachTick(() -> {
            if (s.isAlive() && s.position().distanceTo(at[0]) > 1) moved[0]++;
            at[0] = s.position();
            // away from him, wherever he is
            Vec3 to = p.getEyePosition().subtract(s.position());
            p.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
            p.setYHeadRot(p.getYRot());
        });
        h.startSequence().thenWaitUntil(() -> { if (s.isAlive()) h.fail("he is still there, " + s.runPhase()); }).thenExecute(() -> {
            WitchsAtelier.LOGGER.info("[trace] unnoticed: he tried {} other places", moved[0]);
            boolean used = lives(h).ranOn(p.getUUID(), night);
            out(h, p);
            if (used) h.fail("a night she never saw him in is used up");
            if (moved[0] == 0) h.fail("he never tried a better place");
            if (!before.equals(all(h))) h.fail("something was changed");
        }).thenSucceed();
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_trapped", timeoutTicks = 600, skyAccess = true)
    public static void walledInHeIsSimplyGone(GameTestHelper h) {
        houses(h);
        box(h, 21, 1, 26, 23, 3, 28, Blocks.GLASS);
        box(h, 22, 1, 27, 22, 2, 27, Blocks.AIR);
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(14.5, 1, 27.5)));
        List<BlockState> before = all(h);
        StrangerEntity s = stands(h, p, new Vec3(22.5, 1, 27.5), new ArchWall(h.absolutePos(new BlockPos(41, 1, 35)), Direction.EAST));
        s.hurt(h.getLevel().damageSources().playerAttack(p), 5);
        h.startSequence().thenWaitUntil(() -> { if (s.isAlive()) h.fail("he is still in there, " + s.runPhase()); }).thenExecute(() -> {
            out(h, p);
            if (!before.equals(all(h))) h.fail("he broke out");
        }).thenSucceed();
    }

    // ------------------------------------------------------------------------------------------------ in

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 24000, skyAccess = true)
    public static void aGroupGoesIntoOneLabyrinth(GameTestHelper h) {
        Visit v = new Visit(h, 4);
        ServerPlayer a = v.people.get(0), b = v.people.get(1), stands = v.people.get(2), passes = v.people.get(3);
        stands.setPos(v.wall.before(0.31));
        var wolf = EntityType.WOLF.create(h.getLevel());
        wolf.tame(a);
        wolf.setPos(v.wall.before(3));
        h.getLevel().addFreshEntity(wolf);
        passes.setPos(v.wall.before(0.31).add(-4, 0, 0));
        h.startSequence().thenWaitUntil(v::opens).thenExecuteFor(20, () -> {
            v.walk(a);
            // along the wall, brushing it, straight past the arch
            passes.setPos(passes.position().add(0.4, 0, 0));
        }).thenExecute(() -> {
            if (!inside(a)) h.fail("the first did not get in");
            Vec3 eye = a.getEyePosition(), far = eye.add(Vec3.directionFromRotation(0, a.getYRot()).scale(24));
            double open = lab(h).clip(new net.minecraft.world.level.ClipContext(eye, far, net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, a)).getLocation().distanceTo(eye);
            WitchsAtelier.LOGGER.info("[trace] arrival: sees {} blocks far", open);
            if (open < 7) h.fail("the first she sees of the labyrinth is a wall " + open + " off");
            if (lab(h).getEntitiesOfClass(net.minecraft.world.entity.animal.Wolf.class, a.getBoundingBox().inflate(6), w -> a.getUUID().equals(w.getOwnerUUID())).size() != 1) h.fail("her dog did not follow her in");
            if (inside(passes)) h.fail("she who only walked past was pulled in");
            // knocked against the open arch by somebody else
            stands.setPos(v.wall.before(0.8));
        }).thenExecuteFor(20, () -> {
            v.walk(b);
            if (stands.position().distanceTo(v.wall.foot()) > 0.4) stands.setPos(stands.position().add(v.wall.before(0.31).subtract(stands.position()).scale(0.4)));
        }).thenExecute(() -> {
            if (!inside(b)) h.fail("the second did not get in");
            if (inside(stands)) h.fail("she who only stood there was pulled in");
            if (!Cell.at(a.getX(), a.getZ()).equals(Cell.at(b.getX(), b.getZ())) || lives(h).lifeOf(a.getUUID()) != lives(h).lifeOf(b.getUUID())) h.fail("they are in two labyrinths");
            LabyrinthPlan plan = Labyrinths.plan(lab(h), v.ready.cell);
            double least = plan.arrivals.stream().mapToDouble(s -> v.ready.cell.pos(s).distSqr(a.blockPosition())).min().orElse(999);
            if (least > 64) h.fail("she did not come to a place of the plan");
            if (!lab(h).noCollision(a, a.getBoundingBox().deflate(0.02)) || !lab(h).noCollision(b, b.getBoundingBox().deflate(0.02))) h.fail("they came out inside something");
        }).thenWaitUntil(() -> {
            if (!(lab(h).getEntity(v.life().dragon() == null ? UUID.randomUUID() : v.life().dragon()) instanceof LabyrinthDragonEntity d)) h.fail("no dragon yet");
            else if (d.act() != LabyrinthDragonEntity.Act.SLEEP || d.position().distanceTo(Vec3.atBottomCenterOf(v.ready.cell.pos(Labyrinths.plan(lab(h), v.ready.cell).bed))) > 4) h.fail("it should sleep on its bed");
        }).thenWaitUntil(() -> { if (!v.life().drawn()) h.fail("the spell is not drawn"); }).thenExecute(() -> oneDrawing(h, v))
                .thenWaitUntil(() -> { if (!v.passage.gone()) h.fail("the passage is still open"); }).thenExecuteFor(20, () -> {
            stands.setPos(v.wall.before(stands.position().distanceTo(v.wall.foot()) > 0.8 ? 0.31 : 1));
            if (inside(stands)) h.fail("a passage that is shut let her in");
        }).thenExecute(() -> oneDrawing(h, v)).thenExecute(v::done).thenSucceed();
    }

    /** High up in the most open air of a column of the city, whose edges go up into the rock. */
    private static double over(LabyrinthPlan plan, double x, double z) {
        int best = 0, top = 0, run = 0;
        for (int y = 40; y < 125; y++) {
            boolean free = true;
            for (int a = -3; a <= 3; a++) for (int b = -1; b <= 1; b++) free &= plan.at((int) x + a, y, (int) z + b) == com.fimkov.witchsatelier.world.labyrinth.CityBlocks.AIR;
            run = free ? run + 1 : 0;
            if (run > best) { best = run; top = y; }
        }
        return top - 3;
    }

    /** Its city is larger than what is awake about one witch: it wakes, and comes under her wherever over it she hangs. */
    @GameTest(template = TOWN, batch = "labyrinth_way_flies", timeoutTicks = 24000, skyAccess = true)
    public static void theDragonComesUnderWhoeverFliesOverTheCity(GameTestHelper h) {
        Visit v = new Visit(h, 1);
        ServerPlayer p = v.people.get(0);
        int[] t = {0}, leg = {0}, still = {0}, worst = {0};
        Vec3[] was = {Vec3.ZERO};
        double[][] at = {{40, 40}, {245, 60}, {235, 240}, {50, 235}, {144, 90}};
        StringBuilder out = new StringBuilder();
        h.startSequence().thenWaitUntil(v::opens).thenWaitUntil(() -> { v.walk(p); if (!inside(p)) h.fail("not in yet"); })
                .thenWaitUntil(() -> { if (v.life().dragon() == null || !(lab(h).getEntity(v.life().dragon()) instanceof LabyrinthDragonEntity)) h.fail("no dragon yet"); })
                .thenWaitUntil(() -> {
                    Vec3 up = Vec3.atLowerCornerOf(v.ready.cell.corner()).add(at[leg[0]][0], over(Labyrinths.plan(lab(h), v.ready.cell), at[leg[0]][0], at[leg[0]][1]), at[leg[0]][1]);
                    p.setPos(up.add(Math.sin(t[0] * 0.05) * 2, 0, 0));
                    lab(h).getChunkSource().move(p);
                    p.setOnGround(false);
                    t[0]++;
                    if (!(lab(h).getEntity(v.life().dragon()) instanceof LabyrinthDragonEntity d)) {
                        // what is read from the disk takes its own time, however fast the test runs
                        slowly(20);
                        h.fail("it is not there to know of her after " + t[0]);
                        return;
                    }
                    double off = Math.hypot(d.getX() - p.getX(), d.getZ() - p.getZ());
                    still[0] = d.position().distanceTo(was[0]) > 3 || off < 24 ? 0 : still[0] + 1;
                    if (still[0] == 0) was[0] = d.position();
                    worst[0] = Math.max(worst[0], still[0]);
                    if (still[0] % 200 == 199) WitchsAtelier.LOGGER.info("[dragon] it stands about: leg {}, {} off, {} {} at {}", leg[0], Math.round(off), DragonProbe.plan(d), d.act(), d.position().subtract(Vec3.atLowerCornerOf(v.ready.cell.corner())));
                    if (off > 22) h.fail("leg " + leg[0] + ", " + t[0] + " ticks: " + Math.round(off) + " off, " + DragonProbe.plan(d) + " " + d.act() + " at " + d.position().subtract(Vec3.atLowerCornerOf(v.ready.cell.corner())) + ", still for " + still[0]);
                    out.append(t[0]).append(' ');
                    t[0] = 0;
                    if (++leg[0] < at.length) h.fail("on to the next");
                }).thenExecute(() -> {
                    WitchsAtelier.LOGGER.info("[dragon] under her over five corners of the city after {}ticks; it never stood longer than {}", out, worst[0]);
                    if (worst[0] > 260) h.fail("it stood about for " + worst[0] + " ticks");
                }).thenExecute(v::done).thenSucceed();
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 24000, skyAccess = true)
    public static void aBrushbuddySmellsTheSpell(GameTestHelper h) {
        Visit v = new Visit(h, 1);
        ServerPlayer p = v.people.get(0);
        BrushbuddyEntity[] q = {null};
        h.startSequence().thenWaitUntil(v::opens).thenWaitUntil(() -> { v.walk(p); if (!inside(p)) h.fail("not in yet"); }).thenWaitUntil(() -> { if (!v.life().drawn()) h.fail("the spell is not drawn"); }).thenExecute(() -> {
            q[0] = ModEntities.BRUSHBUDDY.get().create(lab(h));
            q[0].tame(p);
            q[0].setPos(p.position());
            lab(h).addFreshEntity(q[0]);
        }).thenWaitUntil(() -> {
            Vec3 to = LabyrinthLives.spellAt(lab(h), q[0].position()).subtract(q[0].position());
            float want = (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90;
            if (q[0].act() != BrushbuddyEntity.Act.SNIFF || Math.abs(net.minecraft.util.Mth.wrapDegrees(q[0].getYRot() - want)) > 15) h.fail("it has not turned its nose to the spell yet: " + q[0].act() + " " + q[0].getYRot() + " for " + want + ", lived " + q[0].tickCount + ", on ground " + q[0].onGround() + ", " + q[0].distanceTo(p) + " from her, removed " + q[0].getRemovalReason() + ", at " + q[0].position() + ", chunk ticks " + lab(h).isPositionEntityTicking(q[0].blockPosition()));
        }).thenExecute(v::done).thenSucceed();
    }

    /** All the ink in the whole labyrinth is the one drawing, every line of it once. */
    private static void oneDrawing(GameTestHelper h, Visit v) {
        Vec3 corner = Vec3.atLowerCornerOf(v.ready.cell.corner());
        AABB all = new AABB(corner.x, -64, corner.z, corner.x + LabyrinthPlan.SIZE, 320, corner.z + LabyrinthPlan.SIZE);
        List<Long> found = GlyphService.inkWhere(lab(h), all::contains), his = v.life().ink();
        int lines = com.fimkov.witchsatelier.world.labyrinth.LabyrinthSeal.pieces(Labyrinths.plan(lab(h), v.ready.cell).face.side()).size();
        if (his.size() != lines || !java.util.Set.copyOf(found).equals(java.util.Set.copyOf(his))) h.fail("there should be one drawing of " + lines + " lines: he drew " + his.size() + ", and there are " + found.size());
    }

    /** Everything that is kept is read again from what was written, as after a stop, and goes on from there. */
    @GameTest(template = TOWN, batch = "labyrinth_way_restart", timeoutTicks = 24000, skyAccess = true)
    public static void aRestartInTheMiddleKeepsEverything(GameTestHelper h) {
        Visit v = new Visit(h, 1);
        ServerPlayer p = v.people.get(0);
        h.startSequence().thenWaitUntil(v::opens).thenWaitUntil(() -> { v.walk(p); if (!inside(p)) h.fail("not in yet"); })
                .thenWaitUntil(() -> { if (!v.life().drawn() || v.life().dragon() == null) h.fail("not all there yet"); }).thenExecute(() -> {
            var reg = server(h).registryAccess();
            CompoundTag kept = lives(h).save(new CompoundTag(), reg);
            LabyrinthLives again = LabyrinthLives.load(kept, reg);
            if (!again.save(new CompoundTag(), reg).equals(kept)) h.fail("something is lost in keeping it");
            server(h).overworld().getDataStorage().set("witchsatelier_labyrinth_lives", again);
        }).thenExecuteFor(100, () -> LabyrinthLives.hold(lab(h), v.ready.cell.pos(Labyrinths.plan(lab(h), v.ready.cell).bed), 2)).thenWaitUntil(() -> {
            LabyrinthLives.hold(lab(h), v.ready.cell.pos(Labyrinths.plan(lab(h), v.ready.cell).bed), 2);
            if (v.life() == null || lab(h).getEntity(v.life().dragon()) == null) h.fail("the dragon is not there");
        }).thenExecute(() -> {
            if (!inside(p) || v.life() == null || v.life().ending()) h.fail("the labyrinth ended with the restart");
            if (lab(h).getEntities(ModEntities.LABYRINTH_DRAGON.get(), d -> Cell.at(d.getX(), d.getZ()).equals(v.ready.cell)).size() != 1) h.fail("there should still be one dragon");
            oneDrawing(h, v);
            GlyphService.eraseStrokes(lab(h), v.life().ink());
        }).thenWaitUntil(() -> home(h, v, p)).thenExecute(v::done).thenSucceed();
    }

    // ------------------------------------------------------------------------------------------------ death

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 24000, skyAccess = true)
    public static void whoDiesInsideComesToInside(GameTestHelper h) {
        Visit v = new Visit(h, 1);
        ServerPlayer first = v.people.get(0);
        BlockPos bed = h.absolutePos(new BlockPos(30, 1, 30));
        first.setRespawnPosition(h.getLevel().dimension(), bed, 40, true, false);
        first.getInventory().add(new ItemStack(Items.DIAMOND, 7));
        h.startSequence().thenWaitUntil(v::opens).thenWaitUntil(() -> { v.walk(first); if (!inside(first)) h.fail("not in yet"); }).thenExecute(() -> {
            int mercy = ServerConfig.get(ServerConfig.LABYRINTH_MERCY);
            for (int i = 1; i <= mercy; i++) {
                ServerPlayer p = now(h, first);
                Vec3 fell = p.position();
                p.setInvulnerable(false);
                p.die(lab(h).damageSources().generic());
                p.setHealth(0);
                ServerPlayer again = server(h).getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
                if (!inside(again) || !Cell.at(again.getX(), again.getZ()).equals(v.ready.cell)) h.fail("she came to somewhere else");
                LabyrinthPlan plan = Labyrinths.plan(lab(h), v.ready.cell);
                if (plan.respawns.stream().noneMatch(s -> v.ready.cell.pos(s).distSqr(again.blockPosition()) < 4)) h.fail("that is no place of the plan");
                if (again.position().distanceTo(Vec3.atBottomCenterOf(v.ready.cell.pos(plan.bed))) < 60) h.fail("she came to beside the dragon");
                if (!bed.equals(again.getRespawnPosition()) || again.getRespawnDimension() != h.getLevel().dimension() || !again.isRespawnForced()) h.fail("her own bed was touched");
                if (i == 1) {
                    var there = lab(h).getEntitiesOfClass(ItemEntity.class, AABB.ofSize(fell, 12, 12, 12), e -> e.getItem().is(Items.DIAMOND));
                    if (there.isEmpty()) h.fail("her things should lie where she fell");
                    else if (there.get(0).getAge() != Short.MIN_VALUE) h.fail("her things will vanish");
                    if (again.getInventory().countItem(Items.DIAMOND) != 0) h.fail("she kept them as well");
                }
            }
        }).thenWaitUntil(() -> {
            now(h, first).setOnGround(true);
            if (v.life().door(first.getUUID()) == null) h.fail("no way home after so many deaths");
        }).thenIdle(Passages.OPEN + 2).thenExecute(() -> {
            // straight before it: a step that slides in along the wall counts only with the word of her client, and she has none
            now(h, first).setPos(v.life().door(first.getUUID()).before(1.2));
        }).thenExecuteFor(200, () -> { if (inside(now(h, first))) {
            ServerPlayer p = now(h, first);
            ArchWall door = v.life().door(first.getUUID());
            if (p.position().distanceTo(door.foot()) > 2) p.setPos(door.before(1.2));
            else step(p, door);
        } }).thenExecute(() -> {
            ServerPlayer p = now(h, first);
            if (inside(p)) WitchsAtelier.LOGGER.info("[trace] the way home does not lead home: she is " + p.position().subtract(v.life().door(first.getUUID()).foot()) + " off it, facing " + v.life().door(first.getUUID()).face() + ", open " + Passages.in(lab(h)).stream().map(q -> q.wall + " " + q.kind + " " + q.open()).toList());
        }).thenWaitUntil(() -> { if (v.life() != null) h.fail("the labyrinth nobody is in is still there"); })
                .thenExecute(v::done).thenSucceed();
    }

    // ------------------------------------------------------------------------------------------------ the spell goes, whichever way

    private interface Undo { void to(ServerLevel lab, LabyrinthLives.Life life, BlockPos face, Direction out); }

    private static void ends(GameTestHelper h, Undo undo) {
        Visit v = new Visit(h, 1);
        ServerPlayer p = v.people.get(0);
        UUID[] dragon = {null};
        h.startSequence().thenWaitUntil(v::opens).thenWaitUntil(() -> { v.walk(p); if (!inside(p)) h.fail("not in yet"); })
                .thenWaitUntil(() -> { if (!v.life().drawn() || v.life().dragon() == null) h.fail("not all there yet"); }).thenIdle(20).thenExecute(() -> {
            if (v.life().ending()) h.fail("it ended by itself");
            p.getInventory().add(new ItemStack(Items.EMERALD, 5));
            ItemEntity lost = new ItemEntity(lab(h), p.getX(), p.getY(), p.getZ(), new ItemStack(Items.DIAMOND, 3));
            lost.setNeverPickUp();
            lab(h).addFreshEntity(lost);
            // rubble of the city, and nobody's
            lab(h).addFreshEntity(new ItemEntity(lab(h), p.getX(), p.getY(), p.getZ(), new ItemStack(Items.COBBLED_DEEPSLATE, 64)));
            for (ItemEntity i : lab(h).getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3))) i.setNeverPickUp();
            dragon[0] = v.life().dragon();
            LabyrinthPlan plan = Labyrinths.plan(lab(h), v.ready.cell);
            Direction out = switch (plan.face.side()) { case 0 -> Direction.EAST; case 1 -> Direction.WEST; case 2 -> Direction.SOUTH; default -> Direction.NORTH; };
            BlockPos face = v.ready.cell.corner().offset(plan.face.x(), plan.face.y(), plan.face.z());
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) lab(h).getChunk((face.getX() >> 4) + x, (face.getZ() >> 4) + z);
            undo.to(lab(h), v.life(), face, out);
        }).thenWaitUntil(() -> home(h, v, p)).thenExecute(() -> {
            if (p.getInventory().countItem(Items.EMERALD) != 5 || p.getInventory().countItem(Items.DIAMOND) != 3) h.fail("she did not bring everything: " + p.getInventory().countItem(Items.EMERALD) + " " + p.getInventory().countItem(Items.DIAMOND));
            if (p.getInventory().countItem(Items.COBBLED_DEEPSLATE) > 0) h.fail("the rubble came home with her");
            if (v.life() != null || lab(h).getEntity(dragon[0]) != null) h.fail("the labyrinth or its dragon is still there");
            if (!lives(h).lately(p.getUUID(), 1000)) h.fail("it should be known that she was in one");
        }).thenExecute(v::done).thenSucceed();
    }

    /** Something is there to be undone: one of the lines he drew, by its middle. */
    private static Vec3 on(ServerLevel lab, LabyrinthLives.Life life, int line) {
        var data = com.fimkov.witchsatelier.glyph.storage.GlyphLevelData.get(lab);
        long id = life.ink().get(line);
        var s = data.get(id);
        return data.planeOf(id).toWorld(s.u(s.size() / 2), s.v(s.size() / 2), 0);
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 24000, skyAccess = true)
    public static void washedOffTheSpellIsGone(GameTestHelper h) {
        ends(h, (lab, life, face, out) -> GlyphService.washArea(lab, on(lab, life, 60), 2, java.util.Set.of()));
    }

    /** One wipe with a rag, over one of the small signs in its middle. */
    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 24000, skyAccess = true)
    public static void wipedOnceTheSpellIsGone(GameTestHelper h) {
        ends(h, (lab, life, face, out) -> {
            Vec3 at = on(lab, life, life.ink().size() / 2);
            var data = com.fimkov.witchsatelier.glyph.storage.GlyphLevelData.get(lab);
            var plane = data.planeOf(life.ink().get(life.ink().size() / 2));
            var uv = plane.toUV(at);
            ServerPlayer p = lab.players().stream().filter(o -> life.people().contains(o.getUUID())).findFirst().get();
            ItemStack held = p.getMainHandItem();
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(com.fimkov.witchsatelier.registry.ModItems.RAG.get()));
            p.setPos(at.add(plane.normal().scale(1.5)).add(0, -1.4, 0));
            GlyphService.handleErase(p, plane, uv.x(), uv.y(), GlyphService.RAG_RADIUS);
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, held);
        });
    }

    /** One block of the stone any line runs over is enough. */
    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 24000, skyAccess = true)
    public static void brokenTheSpellIsGone(GameTestHelper h) {
        ends(h, (lab, life, face, out) -> {
            Vec3 on = on(lab, life, 0);
            BlockPos at = BlockPos.containing(on.subtract(com.fimkov.witchsatelier.glyph.storage.GlyphLevelData.get(lab).planeOf(life.ink().get(0)).normal().scale(0.5)));
            lab.removeBlock(at, false);
            GlyphService.onBlocksRemoved(lab, List.of(at));
        });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 24000, skyAccess = true)
    public static void blownUpTheSpellIsGone(GameTestHelper h) {
        ends(h, (lab, life, face, out) -> {
            Vec3 at = Vec3.atCenterOf(face.relative(out));
            lab.explode(null, at.x, at.y, at.z, 5, Level.ExplosionInteraction.TNT);
        });
    }

    /** The dragon's blow at somebody before the drawing goes through its stone; any other blow spares it. */
    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 24000, skyAccess = true)
    public static void theDragonSmashesTheSpellWhenLured(GameTestHelper h) {
        ends(h, (lab, life, face, out) -> {
            LabyrinthDragonEntity d = (LabyrinthDragonEntity) lab.getEntity(life.dragon());
            Vec3 at = Vec3.atCenterOf(face).relative(out, 0.5);
            com.fimkov.witchsatelier.entity.DragonBreak.blow(lab, d, at, 3, 20, 0, false);
            if (!lab.getBlockState(face).is(com.fimkov.witchsatelier.entity.DragonBreak.SPELL)) h.fail("a blow meant for nobody there broke the spell's stone");
            if (com.fimkov.witchsatelier.entity.DragonBreak.blow(lab, d, at, 3, 20, 0, true) == 0) h.fail("it does not get through the spell's stone");
        });
    }

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 24000, skyAccess = true)
    public static void whoWasAwayComesHomeLater(GameTestHelper h) {
        Visit v = new Visit(h, 3);
        ServerPlayer p = v.people.get(0), away = v.people.get(1), dead = v.people.get(2);
        ServerPlayer[] back = {null};
        Entity[] sat = {null, null};
        h.startSequence().thenWaitUntil(v::opens).thenExecuteFor(70, () -> { for (ServerPlayer one : v.people) if (!inside(one)) v.walk(one); }).thenExecute(() -> {
            for (ServerPlayer one : v.people) if (!inside(one)) h.fail("not all are in");
            sat[0] = sits(h, away);
            sat[1] = sits(h, dead);
            out(h, away);
            dead.setInvulnerable(false);
            dead.die(lab(h).damageSources().generic());
            dead.setHealth(0);
        }).thenIdle(40).thenExecute(() -> {
            if (v.life().ending()) h.fail("the labyrinth ended because one went offline");
            lives(h).end(v.life(), LabyrinthLives.Cause.SPELL_GONE);
        }).thenWaitUntil(() -> home(h, v, p)).thenExecute(() -> {
            if (!lives(h).awaited(away.getUUID()) || !lives(h).awaited(dead.getUUID())) h.fail("those away and the dead are forgotten");
            back[0] = join(server(h), lab(h), away.getUUID());
            if (!inside(back[0])) h.fail("this test should bring her back where she left");
            ServerPlayer woke = server(h).getPlayerList().respawn(dead, false, Entity.RemovalReason.KILLED);
            if (inside(woke)) h.fail("she came to in a labyrinth that is over");
        }).thenWaitUntil(() -> { home(h, v, away); home(h, v, dead); }).thenIdle(10).thenExecute(() -> {
            if (dogs(h, away) != 1 || dogs(h, dead) != 1) h.fail("their dogs, told to sit, were left in there: " + dogs(h, away) + " " + dogs(h, dead) + ", " + sat[0].getRemovalReason() + " " + sat[1].getRemovalReason() + " at " + sat[0].position());
            if (lives(h).awaited(away.getUUID()) || lives(h).awaited(dead.getUUID())) h.fail("they are home, and still awaited");
        }).thenExecute(v::done).thenSucceed();
    }

    /** A dog of hers that sits where she is. */
    private static Entity sits(GameTestHelper h, ServerPlayer whose) {
        var wolf = EntityType.WOLF.create(whose.serverLevel());
        wolf.tame(whose);
        wolf.setOrderedToSit(true);
        wolf.setPos(whose.position());
        whose.serverLevel().addFreshEntity(wolf);
        if (!whose.serverLevel().areEntitiesLoaded(wolf.chunkPosition().toLong())) WitchsAtelier.LOGGER.info("[trace] a dog sits where the entities are not read yet");
        return wolf;
    }

    private static int dogs(GameTestHelper h, ServerPlayer whose) {
        ServerPlayer p = now(h, whose);
        return p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Wolf.class, p.getBoundingBox().inflate(8), w -> p.getUUID().equals(w.getOwnerUUID())).size();
    }

    /** What she dropped and the dog she left sitting are far off and not loaded any more when she leaves, the last one, by herself. */
    @GameTest(template = TOWN, batch = "labyrinth_way_left_behind", timeoutTicks = 24000, skyAccess = true)
    public static void whatSheLeftFarOffComesHomeToo(GameTestHelper h) {
        Visit v = new Visit(h, 1);
        ServerPlayer first = v.people.get(0);
        first.getInventory().add(new ItemStack(Items.DIAMOND, 7));
        BlockPos[] fell = {null};
        int view = server(h).getPlayerList().getViewDistance();
        h.startSequence().thenWaitUntil(v::opens).thenWaitUntil(() -> { v.walk(first); if (!inside(first)) h.fail("not in yet"); })
                .thenWaitUntil(() -> { if (!v.life().drawn() || v.life().dragon() == null) h.fail("not all there yet"); }).thenExecute(() -> {
            sits(h, first);
            fell[0] = first.blockPosition();
        }).thenIdle(60).thenExecute(() -> {
            server(h).getPlayerList().setViewDistance(3);
            first.setInvulnerable(false);
            first.die(lab(h).damageSources().generic());
            first.setHealth(0);
            ServerPlayer p = server(h).getPlayerList().respawn(first, false, Entity.RemovalReason.KILLED);
            // what the game does when her client asks to come to again
            p.connection.player = p;
            p.setInvulnerable(true);
            BlockPos far = Labyrinths.plan(lab(h), v.ready.cell).respawns.stream().map(v.ready.cell::pos).max(java.util.Comparator.comparingDouble(b -> b.distSqr(fell[0]))).get();
            p.teleportTo(lab(h), far.getX() + 0.5, far.getY(), far.getZ() + 0.5, 0, 0);
            lab(h).getChunkSource().move(p);
        }).thenWaitUntil(() -> {
            if (lab(h).getChunkSource().getChunkNow(fell[0].getX() >> 4, fell[0].getZ() >> 4) != null || lab(h).areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(fell[0]))) {
                slowly(2);
                h.fail("that place is still loaded: chunk " + (lab(h).getChunkSource().getChunkNow(fell[0].getX() >> 4, fell[0].getZ() >> 4) != null) + ", she is " + Math.sqrt(fell[0].distSqr(now(h, first).blockPosition())) + " off, " + lab(h).getChunkSource().getChunkDebugData(new net.minecraft.world.level.ChunkPos(fell[0])) + ", tickets " + lab(h).getChunkSource().chunkMap.getDistanceManager().getDebugStatus());
            }
        }).thenExecute(() -> lives(h).leave(now(h, first))).thenWaitUntil(() -> {
            home(h, v, first);
            if (v.life() != null) h.fail("the labyrinth nobody is in is still there");
        }).thenIdle(10).thenExecute(() -> {
            server(h).getPlayerList().setViewDistance(view);
            if (now(h, first).getInventory().countItem(Items.DIAMOND) != 7) h.fail("what she dropped is lost: " + now(h, first).getInventory().countItem(Items.DIAMOND));
            if (dogs(h, first) != 1) h.fail("her dog is lost");
        }).thenExecute(v::done).thenSucceed();
    }

    /** Beyond the world's border nobody could live: no labyrinth is made there. */
    @GameTest(template = TOWN, batch = "labyrinth_way_border", timeoutTicks = 200, skyAccess = true)
    public static void noLabyrinthLiesBeyondTheBorder(GameTestHelper h) {
        var border = lab(h).getWorldBorder();
        double size = border.getSize(), x = border.getCenterX(), z = border.getCenterZ();
        Cell only = new Cell(-1, 1);
        BlockPos c = only.corner();
        border.setCenter(c.getX() + LabyrinthPlan.SIZE / 2.0, c.getZ() + LabyrinthPlan.SIZE / 2.0);
        border.setSize(LabyrinthPlan.SIZE + 20);
        LabyrinthLives.Ready there = lives(h).ready(server(h));
        border.setSize(LabyrinthPlan.SIZE - 20);
        LabyrinthLives.Ready none = lives(h).ready(server(h));
        border.setCenter(x, z);
        border.setSize(size);
        lives(h).release(there);
        lives(h).release(none);
        if (there != null && !there.cell.equals(only)) h.fail("a labyrinth beyond the border: " + there.cell);
        if (none != null) h.fail("a labyrinth where there is no room for one: " + none.cell);
        h.succeed();
    }

    /** Turned off in the middle: everybody comes home, and no passage takes anybody any more. */
    @GameTest(template = TOWN, batch = "labyrinth_way_off", timeoutTicks = 24000, skyAccess = true)
    public static void turnedOffItLetsEverybodyOut(GameTestHelper h) {
        Visit v = new Visit(h, 2);
        ServerPlayer p = v.people.get(0), late = v.people.get(1);
        h.startSequence().thenWaitUntil(v::opens).thenWaitUntil(() -> { v.walk(p); if (!inside(p)) h.fail("not in yet"); })
                .thenExecute(() -> ServerConfig.LABYRINTH_OPEN.set(false)).thenIdle(30).thenExecuteFor(20, () -> v.walk(late)).thenExecute(() -> {
            ServerConfig.LABYRINTH_OPEN.set(true);
            home(h, v, p);
            if (inside(late)) h.fail("she got in though it is turned off");
        }).thenExecute(v::done).thenSucceed();
    }

    // ------------------------------------------------------------------------------------------------ the gates

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 24000, skyAccess = true)
    public static void outOfOneGateIsInAtTheOther(GameTestHelper h) {
        Visit v = new Visit(h, 1);
        ServerPlayer p = v.people.get(0);
        int[] dx = {1, -1, 0, 0}, dz = {0, 0, 1, -1};
        LabyrinthPlan.Gate[] g = {null, null};
        Vec3[] at = {null};
        Snowball[] thrown = {null};
        h.startSequence().thenWaitUntil(v::opens).thenWaitUntil(() -> { v.walk(p); if (!inside(p)) h.fail("not in yet"); }).thenExecute(() -> {
            LabyrinthPlan plan = Labyrinths.plan(lab(h), v.ready.cell);
            g[0] = plan.gates.get(0);
            g[1] = plan.gates.get(g[0].pair());
            p.teleportTo(lab(h), v.ready.cell.corner().getX() + g[0].x() + 0.5 - dx[g[0].side()] * 3, g[0].y(), v.ready.cell.corner().getZ() + g[0].z() + 0.5 - dz[g[0].side()] * 3, 77, 11);
            // her client's next step would do this
            lab(h).getChunkSource().move(p);
        }).thenWaitUntil(() -> {
            BlockPos far = v.ready.cell.pos(new LabyrinthPlan.Spot(g[1].x(), g[1].y(), g[1].z()));
            if (lab(h).getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null || !lab(h).isPositionEntityTicking(p.blockPosition())) {
                slowly(4);
                h.fail("the other side is not loaded");
            }
        }).thenIdle(20).thenExecuteFor(40, () -> {
            BlockPos c = v.ready.cell.corner();
            if (LabyrinthGates.deep(g[0], c, p.position()) < 0 || LabyrinthGates.deep(g[0], c, p.position()) > 40) return;
            at[0] = p.position();
            p.setPos(p.position().add(-dx[g[0].side()] * 0.2, 0, -dz[g[0].side()] * 0.2));
        }).thenExecute(() -> {
            BlockPos c = v.ready.cell.corner();
            double deep = LabyrinthGates.deep(g[1], c, p.position());
            if (deep > LabyrinthGates.DEEP || deep < -2) h.fail("she is not at the gate opposite, " + deep + " deep in it");
            if (Math.abs(p.getYRot() - 77) > 0.1 || Math.abs(p.getXRot() - 11) > 0.1) h.fail("she was turned about");
            if (!lab(h).noCollision(p)) h.fail("she is in the wall");
            // and back, thrown
            Snowball s = new Snowball(EntityType.SNOWBALL, lab(h));
            s.setPos(c.getX() + g[1].x() + 0.5 - dx[g[1].side()] * 4.5, g[1].y() + 3, c.getZ() + g[1].z() + 0.5 - dz[g[1].side()] * 4.5);
            s.setDeltaMovement(-dx[g[1].side()] * 0.7, 0.1, -dz[g[1].side()] * 0.7);
            lab(h).addFreshEntity(s);
            thrown[0] = s;
        }).thenIdle(6).thenExecute(() -> {
            BlockPos c = v.ready.cell.corner();
            double deep = LabyrinthGates.deep(g[0], c, thrown[0].position());
            if (Math.abs(deep) > 12) h.fail("what was thrown did not come out: " + deep);
            if (thrown[0].getDeltaMovement().horizontalDistance() < 0.4) h.fail("it lost its speed");
        }).thenExecute(v::done).thenSucceed();
    }
}
