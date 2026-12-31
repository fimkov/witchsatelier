package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.entity.BrushbuddyEntity;
import com.fimkov.witchsatelier.entity.DragonProbe;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.entity.StrangerRun;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthGates;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthPlan;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths.Cell;
import com.fimkov.witchsatelier.world.labyrinth.Mists;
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

/** The way into the labyrinth: the Stranger's run, the mist, coming to again inside, the gates, and coming home. */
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
        // the walls round every test would pen him in, and he runs far
        BlockPos from = h.absolutePos(BlockPos.ZERO), to = h.absolutePos(new BlockPos(47, 47, 47));
        net.minecraft.gametest.framework.StructureUtils.removeBarriers(net.minecraft.world.phys.AABB.encapsulatingFullBlocks(from, to), h.getLevel());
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
        h.getLevel().getChunkSource().move(p);
        // her own hold on the ground is only worked off in a server's spare time, of which these ticks leave none: he would stand frozen
        h.onEachTick(() -> { if (h.getTick() % 20 == 0 && now(h, p) == p && p.serverLevel() == h.getLevel()) around(h, p); });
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

    /** Somebody deep in the mist, running along a lane after somebody who is not there, and the city he leads to. */
    static final class Visit {
        final GameTestHelper h;
        final LabyrinthLives.Ready ready;
        final List<ServerPlayer> people = new ArrayList<>();
        final java.util.Map<UUID, Vec3> from = new java.util.HashMap<>();

        Visit(GameTestHelper h, int n) {
            this.h = h;
            box(h, 0, 0, 0, 47, 0, 47, Blocks.STONE);
            ready = lives(h).ready(server(h));
            for (int i = 0; i < n; i++) people.add(player(h, h.absoluteVec(new Vec3(3, 1, 20.5 + 2 * i))));
        }

        /** Asked every tick until the city is drawn up. */
        void opens() {
            if (ready.planned()) return;
            slowly(4);
            h.fail("the city is not drawn up yet");
        }

        /** One step on in the mist; at the end of the lane she begins it again. */
        void walk(ServerPlayer p) {
            if (inside(p)) return;
            Mists.Mist m = Mists.of(p);
            if (m.thick() < 0.5f || m.spent()) m.debugLate();
            Mists.follows(p, ready);
            Vec3 to = p.position().add(0.28, 0, 0);
            if (h.relativeVec(to).x > 45) to = to.add(-42, 0, 0);
            p.setPos(to);
            from.put(p.getUUID(), to);
            slowly(1);
        }

        LabyrinthLives.Life life() {
            return lives(h).at(ready.cell);
        }

        void done() {
            if (life() != null) lives(h).end(life(), LabyrinthLives.Cause.COMMAND);
            for (ServerPlayer p : people) out(h, p);
        }
    }

    static boolean inside(ServerPlayer p) {
        return p != null && p.level().dimension() == LabyrinthDragonEntity.LABYRINTH;
    }

    private static void home(GameTestHelper h, Visit v, ServerPlayer was) {
        ServerPlayer p = now(h, was);
        if (inside(p)) h.fail("still in the labyrinth");
        double off = p.position().distanceTo(v.from.get(was.getUUID()));
        if (p.level() != h.getLevel() || off > 3) h.fail("not home where she went in, but " + off + " off");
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
        out(h, p);
        if (without > 0) h.fail("he turned up for somebody who never had his book");
        if (Math.abs(rate - chance) > 0.03) h.fail("he turns up on " + rate + " of the days, not on " + chance);
        h.succeed();
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_spots", timeoutTicks = 200, skyAccess = true)
    public static void heFindsACorner(GameTestHelper h) {
        houses(h);
        List<BlockState> before = all(h);
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(12.5, 1, 27.5)));
        h.startSequence().thenWaitUntil(() -> loaded(h, p)).thenExecute(() -> {
            int came = 0;
            for (int i = 0; i < 12; i++) {
                p.setYRot(i * 30);
                p.setYHeadRot(i * 30);
                StrangerEntity s = StrangerRun.appear(p);
                if (s == null) continue;
                came++;
                Vec3 to = s.getEyePosition().subtract(p.getEyePosition()).normalize();
                double off = s.distanceTo(p), seen = p.getViewVector(1).dot(to);
                s.discard();
                if (off < 10 || off > 34) h.fail("he stands " + off + " off");
                if (seen > 0.8) h.fail("he appeared before her eyes");
            }
            out(h, p);
            if (came < 8) h.fail("between houses he should find his place nearly always, did " + came + " times of 12");
            if (!before.equals(all(h))) h.fail("he changed something by turning up");
        }).thenSucceed();
    }

    /** A test server loads hardly anything round a player, and he runs a good way. */
    private static void around(GameTestHelper h, ServerPlayer p) {
        LabyrinthLives.hold(h.getLevel(), p.blockPosition(), 8);
    }

    /** The ground round her is loaded only some ticks after she is there. */
    private static void loaded(GameTestHelper h, ServerPlayer p) {
        slowly(5);
        around(h, p);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (!h.getLevel().isPositionEntityTicking(p.blockPosition().offset(x * 16, 0, z * 16))) h.fail("not all is loaded yet, as " + x + " " + z);
    }

    private static StrangerEntity stands(GameTestHelper h, ServerPlayer p, Vec3 at) {
        StrangerEntity s = ModEntities.STRANGER.get().create(h.getLevel());
        Vec3 v = h.absoluteVec(at);
        s.moveTo(v.x, v.y, v.z, 90, 0);
        s.debugSeat(StrangerEntity.STANDING, true);
        s.setOnGround(true);
        StrangerRun.begin(s, p);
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

    /**
     * Lets that much time go by, as a server does that is ahead of its ticks: with loading chunks. While somebody only sleeps in its
     * ticks it is behind, and then loads nothing at all.
     */
    static void slowly(int ms) {
        MinecraftServer server = com.fimkov.witchsatelier.platform.Platform.INSTANCE.server();
        long till = System.nanoTime() + ms * 1000000L;
        while (System.nanoTime() < till) {
            boolean any = false;
            for (ServerLevel level : server.getAllLevels()) any |= level.getChunkSource().pollTask();
            if (!any) java.util.concurrent.locks.LockSupport.parkNanos(500000);
        }
    }

    private static void lookAt(ServerPlayer p, Vec3 at) {
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, at);
    }

    /** Somebody who runs after him as fast as she can, over everything, and what is seen of him meanwhile. */
    private static final class Chase {
        final GameTestHelper h;
        final ServerPlayer p;
        final StrangerEntity s;
        final double pace;
        double least = 99, most, jump;
        int ran, slips, looked;
        boolean met, ready;
        float thickest;
        /** How she went in the last tick at home, and where. */
        Vec3 way = Vec3.ZERO, at;
        private Vec3 was;
        private StrangerRun.Phase phase;
        /** Where no barriers are left. */
        private final java.util.Set<net.minecraft.world.level.ChunkPos> opened = new java.util.HashSet<>();

        Chase(GameTestHelper h, ServerPlayer p, StrangerEntity s, double pace) {
            this.h = h;
            this.p = p;
            this.s = s;
            this.pace = pace;
        }

        boolean runs() {
            return s.runPhase().ordinal() > StrangerRun.Phase.MEET.ordinal();
        }

        void tick(boolean on) {
            if (now(h, p) == p && !inside(p) && h.getTick() % 5 == 0) {
                around(h, p);
                open();
            }
            if (inside(now(h, p)) || !(ready |= s.run().leadsTo().debugNever || ready(s))) return;
            thickest = Math.max(thickest, Mists.thick(p));
            if (s.isAlive()) {
                lookAt(p, s.getEyePosition());
                met |= s.runPhase() == StrangerRun.Phase.MEET;
                boolean hidden = s.gone(0);
                if (s.runPhase() == StrangerRun.Phase.SLIP && phase != StrangerRun.Phase.SLIP) slips++;
                phase = s.runPhase();
                if (runs() && !hidden) {
                    ran++;
                    least = Math.min(least, s.distanceTo(p));
                    most = Math.max(most, s.distanceTo(p));
                    if (was != null) jump = Math.max(jump, s.position().subtract(was).horizontalDistance());
                    if (s.over() != 0) looked++;
                }
                was = hidden ? null : s.position();
            }
            if (on && runs()) {
                Vec3 by = s.isAlive() ? s.position().subtract(p.position()).multiply(1, 0, 1) : way;
                // in the thick of it she only runs on
                if (Mists.thick(p) > 0.6f && way.lengthSqr() > 0) by = way;
                step(by.normalize().scale(pace));
            }
        }

        /**
         * Takes away the barriers other tests left standing round theirs, wherever the chase may lead: they would pen him in, and she, who
         * is set on top of whatever is in her way, would walk forty blocks over his head and come down upon him as she steps off.
         */
        private void open() {
            ServerLevel level = h.getLevel();
            net.minecraft.world.level.ChunkPos mid = p.chunkPosition();
            for (int x = mid.x - 8; x <= mid.x + 8; x++) for (int z = mid.z - 8; z <= mid.z + 8; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null || !opened.add(chunk.getPos())) continue;
                for (int i = 0; i < chunk.getSectionsCount(); i++) {
                    if (!chunk.getSection(i).maybeHas(b -> b.is(Blocks.BARRIER))) continue;
                    BlockPos from = chunk.getPos().getBlockAt(0, net.minecraft.core.SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i)), 0);
                    for (BlockPos at : BlockPos.betweenClosed(from, from.offset(15, 15, 15)))
                        if (chunk.getBlockState(at).is(Blocks.BARRIER)) level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }

        void step(Vec3 by) {
            way = by;
            Vec3 to = p.position().add(by);
            int y = h.getLevel().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, net.minecraft.util.Mth.floor(to.x), net.minecraft.util.Mth.floor(to.z));
            p.setPos(to.x, y, to.z);
            // what her client's move would do
            h.getLevel().getChunkSource().move(p);
            // these players see two chunks far; whoever really plays has more ground than that about them
            if (h.getTick() % 20 == 0) LabyrinthLives.hold(h.getLevel(), p.blockPosition(), 7);
            at = p.position();
        }

        public String toString() {
            return String.format("pace %.2f: ran %d ticks, gap %.1f to %.1f, fastest %.2f, slipped %d times, looked back %d ticks, thickest %.2f", pace, ran, least, most, jump, slips, looked, thickest);
        }
    }

    /** She runs after him at that pace until she is in the city, or for so many ticks when she is too fast to be taken. */
    private static void chased(GameTestHelper h, double pace) {
        houses(h);
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(6.5, 1, 27.5)));
        List<BlockState> before = all(h);
        Chase c = new Chase(h, p, stands(h, p, new Vec3(17.5, 1, 27.5)), pace);
        int[] hits = {0};
        boolean[] in = {false};
        h.onEachTick(() -> {
            c.tick(true);
            if (c.s.isAlive() && c.ran % 60 == 59 && c.s.hurt(h.getLevel().damageSources().generic(), 100)) hits[0]++;
            if (c.runs()) slowly(20);
            in[0] |= inside(now(h, p));
            if (!in[0] && !c.s.isAlive() && Mists.thick(p) == 0) h.fail("he is gone without her: " + c);
        });
        h.startSequence().thenWaitUntil(() -> { if (!inside(now(h, p))) h.fail("she is not in the labyrinth: he " + c.s.runPhase() + " " + h.relativeVec(c.s.position()) + ", she " + h.relativeVec(p.position()) + ", " + c); }).thenExecute(() -> {
            WitchsAtelier.LOGGER.info("[trace] chase {}", c);
            var life = lives(h).lifeOf(p.getUUID());
            Vec3 on = c.way.normalize(), eyes = p.position();
            double free = 0;
            // neither a wall nor a drop
            while (free < 40 && lab(h).noCollision(p, p.getBoundingBox().deflate(0.01).move(on.scale(free))) && !lab(h).noCollision(p, p.getBoundingBox().deflate(0.01).move(on.scale(free)).move(0, -0.3, 0))) free += 0.25;
            double floor = eyes.y - Math.floor(eyes.y + 0.001);
            float yaw = p.getYRot();
            WitchsAtelier.LOGGER.info("[trace] arrival at pace {}: {} blocks free ahead of her", pace, free);
            if (life != null) lives(h).end(life, LabyrinthLives.Cause.COMMAND);
            if (!before.equals(all(h))) h.fail("something was changed by the chase");
            if (hits[0] > 0) h.fail("he can be hurt while he runs");
            if (c.least < 2) h.fail("he let himself be caught: " + c);
            if (c.most > 60) h.fail("he ran out of sight: " + c);
            if (c.jump > 0.75) h.fail("he was seen to jump: " + c);
            if (pace < 0.4 && c.looked < 5) h.fail("he never looked back");
            if (!c.met) h.fail("he did not hold her eye before he ran");
            // some two seconds at a sprint would do no harm, but whoever is faster needs more; no city has less than 23 any way one runs
            if (free < Math.min(23, pace * 72) - 1) h.fail("her way is at its end after " + free);
            if (Math.abs(floor) > 0.01) h.fail("the ground is " + floor + " higher or lower there");
            // she turns after him all the while, some degrees a tick, and may have done so once more in the tick she crossed
            if (Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw - looks[0])) > 5) h.fail("she was turned about from " + looks[0] + " to " + yaw);
        }).thenIdle(80).thenExecute(() -> { out(h, p); if (!before.equals(all(h))) h.fail("it left something"); }).thenSucceed();
        h.onEachTick(() -> { if (!inside(now(h, p))) looks[0] = p.getYRot(); });
    }

    /** The way she looked last at home, in the one chase that is on. */
    private static final float[] looks = {0};

    @GameTest(template = TOWN, batch = "labyrinth_way_chase", timeoutTicks = 24000, skyAccess = true)
    public static void sprintingAfterHimSheIsInTheCity(GameTestHelper h) {
        chased(h, 0.28);
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_chase_fast", timeoutTicks = 24000, skyAccess = true)
    public static void fasterThanHisLegsSheDoesNotCatchHim(GameTestHelper h) {
        chased(h, 0.5);
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_chase_horse", timeoutTicks = 24000, skyAccess = true)
    public static void asFastAsAHorseSheDoesNotCatchHim(GameTestHelper h) {
        chased(h, 0.7);
    }

    /** On wings she does not get him either, and is not set down in the city in full flight. */
    @GameTest(template = TOWN, batch = "labyrinth_way_chase_wings", timeoutTicks = 24000, skyAccess = true)
    public static void onWingsSheDoesNotCatchHim(GameTestHelper h) {
        houses(h);
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(6.5, 1, 27.5)));
        Chase c = new Chase(h, p, stands(h, p, new Vec3(17.5, 1, 27.5)), 1.4);
        h.onEachTick(() -> {
            if (c.runs()) {
                p.getAbilities().flying = true;
                slowly(20);
            }
            c.tick(true);
        });
        h.startSequence().thenWaitUntil(() -> { if (c.ran < 400 && c.s.isAlive()) h.fail("not long enough yet"); }).thenExecute(() -> {
            WitchsAtelier.LOGGER.info("[trace] wings {}", c);
            boolean in = inside(now(h, p));
            c.s.discard();
            out(h, p);
            if (in) h.fail("she was set down in a street in full flight");
            if (c.ran < 100) h.fail("he was gone at once: " + c);
            if (c.least < 2 || c.jump > 0.75) h.fail("he was caught, or seen to jump: " + c);
            if (c.thickest > 0.5f) h.fail("she cannot see where she flies: " + c.thickest);
        }).thenSucceed();
    }

    private interface Then { void go(Chase c); }

    /** She runs after him into the thick of the mist, and then does something else: she stays home, the mist goes, and nothing is another. */
    private static void stays(GameTestHelper h, Then then) {
        houses(h);
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(6.5, 1, 27.5)));
        List<BlockState> before = all(h);
        Chase c = new Chase(h, p, stands(h, p, new Vec3(17.5, 1, 27.5)), 0.28);
        Cell cell = c.s.run().leadsTo().cell;
        boolean[] deep = {false};
        h.onEachTick(() -> {
            deep[0] |= Mists.thick(p) > 0.8f;
            c.tick(!deep[0]);
            if (deep[0]) then.go(c);
            if (c.runs()) slowly(20);
        });
        h.startSequence().thenWaitUntil(() -> { if (!deep[0]) h.fail("she is not in the thick of it yet: " + c); }).thenIdle(220).thenExecute(() -> {
            if (Mists.thick(p) > 0) h.fail("the mist is still there: " + Mists.thick(p));
        }).thenWaitUntil(() -> { if (c.s.isAlive()) h.fail("he is still there, " + c.s.runPhase()); }).thenIdle(20).thenExecute(() -> {
            boolean in = inside(now(h, p)), lately = lives(h).lately(p.getUUID(), 1000000);
            float thick = Mists.thick(p);
            out(h, p);
            if (in || lately || lives(h).at(cell) != null) h.fail("she was taken against her will");
            if (thick > 0) h.fail("the mist came back by itself");
            if (!before.equals(all(h))) h.fail("something was changed");
        }).thenSucceed();
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_stops", timeoutTicks = 24000, skyAccess = true)
    public static void whoStopsInTheMistStaysHome(GameTestHelper h) {
        stays(h, c -> { });
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_turns", timeoutTicks = 24000, skyAccess = true)
    public static void whoTurnsBackInTheMistStaysHome(GameTestHelper h) {
        Vec3[] back = {null};
        stays(h, c -> {
            if (back[0] == null) back[0] = c.way.scale(-1);
            c.step(back[0]);
        });
    }

    /** The city does not get ready: the mist waits, then it thins, and he is gone. */
    @GameTest(template = TOWN, batch = "labyrinth_way_late", timeoutTicks = 24000, skyAccess = true)
    public static void notReadyInTimeNothingHappens(GameTestHelper h) {
        houses(h);
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(6.5, 1, 27.5)));
        Chase c = new Chase(h, p, stands(h, p, new Vec3(17.5, 1, 27.5)), 0.28);
        c.s.run().leadsTo().debugNever = true;
        h.onEachTick(() -> { c.tick(true); if (c.runs()) slowly(20); });
        h.startSequence().thenWaitUntil(() -> { if (c.s.isAlive()) h.fail("he still runs: " + c); }).thenWaitUntil(() -> { if (Mists.thick(p) > 0) h.fail("the mist is still there"); }).thenExecute(() -> {
            WitchsAtelier.LOGGER.info("[trace] never ready {}", c);
            boolean in = inside(now(h, p));
            out(h, p);
            if (in) h.fail("she is in a city that was not ready");
            if (c.thickest < 0.4f || c.thickest > 0.9f) h.fail("the mist should come up and wait: " + c);
        }).thenSucceed();
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_alone", timeoutTicks = 24000, skyAccess = true)
    public static void notFollowingHimChangesNothing(GameTestHelper h) {
        houses(h);
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(6.5, 1, 27.5)));
        List<BlockState> before = all(h);
        int lives = lives(h).all().size();
        StrangerEntity s = stands(h, p, new Vec3(22.5, 1, 27.5));
        Vec3 at = p.position();
        boolean[] ran = {false}, waited = {false};
        float[] mist = {0};
        h.onEachTick(() -> {
            mist[0] = Math.max(mist[0], Mists.thick(p));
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
            if (mist[0] > 0) h.fail("the mist came up for somebody who stands there");
        }).thenSucceed();
    }

    /** Two run after him, a third stands by, a fourth goes about her own way near them: the two are in one city, near each other. */
    @GameTest(template = TOWN, batch = "labyrinth_way_two", timeoutTicks = 24000, skyAccess = true)
    public static void whoChasesTogetherIsThereTogether(GameTestHelper h) {
        houses(h);
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(6.5, 1, 27.5))), q = player(h, h.absoluteVec(new Vec3(3.5, 1, 29.5)));
        ServerPlayer by = player(h, h.absoluteVec(new Vec3(12.5, 1, 32.5))), walks = player(h, h.absoluteVec(new Vec3(10.5, 1, 36.5)));
        Chase c = new Chase(h, p, stands(h, p, new Vec3(17.5, 1, 27.5)), 0.28);
        Chase d = new Chase(h, q, c.s, 0.27);
        float[] mist = {0};
        h.onEachTick(() -> {
            c.tick(true);
            d.tick(true);
            if (c.runs()) slowly(20);
            double a = by.tickCount * 0.04;
            walks.setPos(h.absoluteVec(new Vec3(10.5 + 4 * Math.cos(a), 1, 36.5 + 4 * Math.sin(a))));
            mist[0] = Math.max(mist[0], Math.max(Mists.thick(by), Mists.thick(walks)));
        });
        h.startSequence().thenWaitUntil(() -> { if (!inside(now(h, p)) || !inside(now(h, q))) h.fail("not both are in: " + c + "; " + d); }).thenExecute(() -> {
            var one = lives(h).lifeOf(p.getUUID());
            boolean same = one == lives(h).lifeOf(q.getUUID()), others = inside(now(h, by)) || inside(now(h, walks));
            double off = p.distanceTo(q);
            WitchsAtelier.LOGGER.info("[trace] two: {} apart over there", off);
            lives(h).end(one, LabyrinthLives.Cause.COMMAND);
            if (!same) h.fail("they are in two labyrinths");
            if (off > 45) h.fail("they are " + off + " apart");
            if (others || mist[0] > 0.3f) h.fail("those who only were near got into it: " + mist[0]);
        }).thenIdle(80).thenExecute(() -> out(h, p, q, by, walks)).thenSucceed();
    }

    /** Of two who run after him the one is faster and comes near him: he is not caught by her either, and leads both. */
    @GameTest(template = TOWN, batch = "labyrinth_way_faster", timeoutTicks = 24000, skyAccess = true)
    public static void norDoesAFasterFriendCatchHim(GameTestHelper h) {
        houses(h);
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(6.5, 1, 27.5))), q = player(h, h.absoluteVec(new Vec3(2.5, 1, 29.5)));
        Chase c = new Chase(h, p, stands(h, p, new Vec3(17.5, 1, 27.5)), 0.24), d = new Chase(h, q, c.s, 0.5);
        h.onEachTick(() -> {
            c.tick(true);
            // not before he is off
            d.tick(c.ran > 20);
            if (c.runs()) slowly(20);
        });
        h.startSequence().thenWaitUntil(() -> { if (!inside(now(h, p)) || !inside(now(h, q))) h.fail("not both are in: " + c + "; " + d); }).thenExecute(() -> {
            WitchsAtelier.LOGGER.info("[trace] faster: {}; {}", c, d);
            var one = lives(h).lifeOf(p.getUUID());
            boolean same = one == lives(h).lifeOf(q.getUUID());
            lives(h).end(one, LabyrinthLives.Cause.COMMAND);
            if (!same) h.fail("they are in two labyrinths");
            if (c.least < 2 || d.least < 2) h.fail("he let himself be caught: " + c + "; " + d);
            if (d.jump > 0.75) h.fail("he was seen to jump: " + d);
        }).thenIdle(80).thenExecute(() -> out(h, p, q)).thenSucceed();
    }

    /** She he came for stops, and her friend runs on: he leads the friend, and the one who stopped stays home. */
    @GameTest(template = TOWN, batch = "labyrinth_way_friend", timeoutTicks = 24000, skyAccess = true)
    public static void whoRunsOnAloneIsLedOn(GameTestHelper h) {
        houses(h);
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(6.5, 1, 27.5))), q = player(h, h.absoluteVec(new Vec3(3.5, 1, 29.5)));
        Chase c = new Chase(h, p, stands(h, p, new Vec3(17.5, 1, 27.5)), 0.28), d = new Chase(h, q, c.s, 0.28);
        boolean[] in = {false};
        h.onEachTick(() -> {
            c.tick(c.ran < 70);
            d.tick(true);
            if (c.runs()) slowly(20);
            in[0] |= inside(now(h, q));
            if (!in[0] && !c.s.isAlive() && Mists.thick(q) == 0) h.fail("he is gone without her: " + d);
        });
        h.startSequence().thenWaitUntil(() -> { if (!inside(now(h, q))) h.fail("the friend is not in: he " + c.s.runPhase() + ", " + d); }).thenIdle(100).thenExecute(() -> {
            WitchsAtelier.LOGGER.info("[trace] friend: {}; {}", c, d);
            boolean stayed = !inside(now(h, p));
            float mist = Mists.thick(p);
            lives(h).end(lives(h).lifeOf(q.getUUID()), LabyrinthLives.Cause.COMMAND);
            if (!stayed || mist > 0) h.fail("she who stopped was taken along: " + mist);
            if (d.least < 2) h.fail("he let himself be caught: " + d);
        }).thenIdle(80).thenExecute(() -> out(h, p, q)).thenSucceed();
    }

    /** While she runs after him one runs the same way far under the ground, one on the road with her back to him, and one strolls along and sees him: about none of them is any mist. */
    @GameTest(template = TOWN, batch = "labyrinth_way_same_way", timeoutTicks = 24000, skyAccess = true)
    public static void goingTheSameWayTakesNobody(GameTestHelper h) {
        houses(h);
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(6.5, 1, 27.5)));
        ServerPlayer below = player(h, h.absoluteVec(new Vec3(6.5, -5, 27.5))), blind = player(h, h.absoluteVec(new Vec3(4.5, 1, 29.5))), strolls = player(h, h.absoluteVec(new Vec3(4.5, 1, 25.5)));
        Chase c = new Chase(h, p, stands(h, p, new Vec3(17.5, 1, 27.5)), 0.28);
        float[] most = {0, 0, 0};
        Vec3[] was = {p.position()};
        h.onEachTick(() -> {
            c.tick(true);
            if (!c.runs() || inside(now(h, p))) return;
            slowly(20);
            Vec3 by = p.position().subtract(was[0]).multiply(1, 0, 1);
            was[0] = p.position();
            below.setPos(below.position().add(by));
            blind.setPos(p.position().add(-2, 0, 2));
            strolls.setPos(strolls.position().add(by.scale(0.75)));
            // he is behind the one's back, and before the other's eyes
            lookAt(blind, blind.getEyePosition().scale(2).subtract(c.s.getEyePosition()));
            lookAt(below, c.s.getEyePosition());
            lookAt(strolls, c.s.getEyePosition());
            ServerPlayer[] all = {below, blind, strolls};
            for (int i = 0; i < 3; i++) most[i] = Math.max(most[i], Mists.thick(all[i]));
        });
        h.startSequence().thenWaitUntil(() -> { if (!inside(now(h, p))) h.fail("she is not in: " + c); }).thenExecute(() -> {
            boolean others = inside(now(h, below)) || inside(now(h, blind)) || inside(now(h, strolls));
            lives(h).end(lives(h).lifeOf(p.getUUID()), LabyrinthLives.Cause.COMMAND);
            if (others || most[0] + most[1] + most[2] > 0) h.fail("mist came up about somebody who was not after him: below " + most[0] + ", with her back to him " + most[1] + ", strolling " + most[2]);
        }).thenIdle(80).thenExecute(() -> out(h, p, below, blind, strolls)).thenSucceed();
    }

    /** Whoever is on a horse of hers comes on it. */
    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 24000, skyAccess = true)
    public static void onHerHorseSheComesOnIt(GameTestHelper h) {
        Visit v = new Visit(h, 1);
        ServerPlayer p = v.people.get(0);
        var horse = EntityType.HORSE.create(h.getLevel());
        horse.setTamed(true);
        horse.setOwnerUUID(p.getUUID());
        horse.setNoAi(true);
        horse.setPos(p.position());
        h.getLevel().addFreshEntity(horse);
        h.startSequence().thenWaitUntil(v::opens).thenExecute(() -> p.startRiding(horse, true)).thenWaitUntil(() -> {
            if (inside(p)) return;
            Mists.Mist m = Mists.of(p);
            if (m.thick() < 0.5f || m.spent()) m.debugLate();
            Mists.follows(p, v.ready);
            Vec3 to = horse.position().add(0.4, 0, 0);
            if (h.relativeVec(to).x > 45) to = to.add(-42, 0, 0);
            horse.setPos(to);
            horse.positionRider(p);
            slowly(1);
            h.fail("not in yet");
        }).thenExecute(() -> {
            if (!(p.getVehicle() instanceof net.minecraft.world.entity.animal.horse.Horse there) || there.level() != lab(h) || !there.isTamed()) h.fail("she is not on her horse: " + p.getVehicle());
            if (!lab(h).noCollision(p.getVehicle(), p.getVehicle().getBoundingBox().deflate(0.02))) h.fail("it stands in a wall");
        }).thenExecute(v::done).thenSucceed();
    }

    private interface Gone { void go(ServerPlayer p); }

    /** She is suddenly no longer there while he runs, or in the thick of the mist: he goes his way. */
    private static void without(GameTestHelper h, boolean deep, Gone how) {
        houses(h);
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(6.5, 1, 27.5)));
        List<BlockState> before = all(h);
        Chase c = new Chase(h, p, stands(h, p, new Vec3(17.5, 1, 27.5)), 0.28);
        Cell cell = c.s.run().leadsTo().cell;
        boolean[] gone = {false};
        h.onEachTick(() -> { if (!gone[0]) { c.tick(true); if (c.runs()) slowly(20); } });
        h.startSequence().thenWaitUntil(() -> { if (!c.runs() || Mists.thick(p) < (deep ? 0.6f : 0)) h.fail("he is not so far: " + c); }).thenExecute(() -> {
            gone[0] = true;
            how.go(p);
        }).thenWaitUntil(() -> { if (c.s.isAlive()) h.fail("he is still there, " + c.s.runPhase()); }).thenIdle(30).thenExecute(() -> {
            boolean in = inside(now(h, p));
            out(h, p);
            if (in) h.fail("she was taken in all the same");
            if (!before.equals(all(h))) h.fail("something was changed");
            LabyrinthLives.Ready next = lives(h).ready(server(h));
            lives(h).release(next);
            if (!cell.equals(next.cell)) h.fail("the labyrinth nobody went into is wasted: " + cell + ", next is " + next.cell);
        }).thenSucceed();
    }

    private static void dies(ServerPlayer p) {
        p.setInvulnerable(false);
        p.die(p.damageSources().generic());
        p.setHealth(0);
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_quits", timeoutTicks = 24000, skyAccess = true)
    public static void sheQuitsInTheMist(GameTestHelper h) {
        without(h, true, p -> out(h, p));
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_quits_early", timeoutTicks = 24000, skyAccess = true)
    public static void sheQuitsWhileHeRuns(GameTestHelper h) {
        without(h, false, p -> out(h, p));
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_dies", timeoutTicks = 24000, skyAccess = true)
    public static void sheDiesInTheMist(GameTestHelper h) {
        without(h, true, LabyrinthWayGameTests::dies);
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_elsewhere", timeoutTicks = 24000, skyAccess = true)
    public static void sheIsInAnotherWorldAtOnce(GameTestHelper h) {
        without(h, true, p -> p.teleportTo(server(h).getLevel(Level.END), 0.5, 80, 0.5, 0, 0));
    }

    @GameTest(template = TOWN, batch = "labyrinth_way_far", timeoutTicks = 24000, skyAccess = true)
    public static void sheIsFarAwayWhileHeRuns(GameTestHelper h) {
        without(h, false, p -> p.setPos(p.getX() + 3000, p.getY() + 60, p.getZ()));
    }

    /** She is far away the moment he comes, and the ground there is let go: he holds it himself until he is gone, and is not left there frozen. */
    @GameTest(template = "dragon_town", timeoutTicks = 3000, batch = "labyrinth_way_left_standing", skyAccess = true)
    public static void leftAloneHeIsNotLeftStanding(GameTestHelper h) {
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(12.5, 1, 90.5)));
        StrangerEntity[] he = {null};
        h.startSequence().thenWaitUntil(() -> loaded(h, p)).thenExecute(() -> {
            Vec3 far = h.absoluteVec(new Vec3(12.5, 1, 600.5));
            p.teleportTo(h.getLevel(), far.x, far.y, far.z, 0, 0);
            h.getLevel().getChunkSource().move(p);
        }).thenWaitUntil(() -> { if (h.getLevel().isPositionEntityTicking(h.absolutePos(new BlockPos(12, 1, 100)))) h.fail("the ground is still held"); })
                .thenExecute(() -> he[0] = stands(h, p, new Vec3(12.5, 1, 100.5)))
                .thenWaitUntil(() -> {
                    slowly(1);
                    if (he[0].isAlive()) h.fail("he is still there, " + he[0].runPhase() + ", and lived for " + he[0].tickCount);
                }).thenExecute(() -> out(h, p)).thenSucceed();
    }

    /** She never turns round to him: he goes again, and the night is not used up. */
    @GameTest(template = TOWN, batch = "labyrinth_way_unnoticed", timeoutTicks = 4000, skyAccess = true)
    public static void unnoticedHeMayComeAgain(GameTestHelper h) {
        houses(h);
        ServerPlayer p = player(h, h.absoluteVec(new Vec3(12.5, 1, 27.5)));
        List<BlockState> before = all(h);
        long night = Math.floorDiv(h.getLevel().getDayTime(), 24000L);
        StrangerEntity[] he = {null};
        Vec3[] at = {null};
        int[] moved = {0};
        h.onEachTick(() -> {
            StrangerEntity s = he[0];
            if (s == null) return;
            if (s.isAlive() && s.position().distanceTo(at[0]) > 1) moved[0]++;
            at[0] = s.position();
            // away from him, wherever he is
            Vec3 to = p.getEyePosition().subtract(s.position());
            p.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
            p.setYHeadRot(p.getYRot());
        });
        h.startSequence().thenWaitUntil(() -> loaded(h, p)).thenExecute(() -> {
            he[0] = StrangerRun.appear(p);
            if (he[0] == null) h.fail("he found no place");
            at[0] = he[0].position();
        }).thenWaitUntil(() -> { if (he[0].isAlive()) h.fail("he is still there, " + he[0].runPhase()); }).thenExecute(() -> {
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
        StrangerEntity s = stands(h, p, new Vec3(22.5, 1, 27.5));
        s.hurt(h.getLevel().damageSources().playerAttack(p), 5);
        BlockPos cage = h.absolutePos(new BlockPos(22, 1, 27));
        h.startSequence().thenWaitUntil(() -> { if (s.isAlive() && s.blockPosition().closerThan(cage, 1.5)) h.fail("he is still in there, " + s.runPhase()); }).thenExecute(() -> {
            s.discard();
            out(h, p);
            if (!before.equals(all(h))) h.fail("he broke out");
        }).thenSucceed();
    }

    // ------------------------------------------------------------------------------------------------ in

    @GameTest(template = TOWN, batch = BATCH, timeoutTicks = 24000, skyAccess = true)
    public static void aGroupGoesIntoOneLabyrinth(GameTestHelper h) {
        Visit v = new Visit(h, 2);
        ServerPlayer a = v.people.get(0), b = v.people.get(1);
        net.minecraft.world.entity.animal.Wolf[] wolf = {null};
        h.startSequence().thenWaitUntil(v::opens).thenExecute(() -> {
            wolf[0] = EntityType.WOLF.create(h.getLevel());
            wolf[0].tame(a);
            h.getLevel().addFreshEntity(wolf[0]);
        }).thenWaitUntil(() -> {
            wolf[0].setPos(a.position().add(-1.5, 0, 0));
            v.walk(a);
            if (!inside(a)) h.fail("the first did not get in");
        }).thenExecute(() -> {
            Vec3 eye = a.getEyePosition(), far = eye.add(new Vec3(1, 0, 0).scale(24));
            double open = lab(h).clip(new net.minecraft.world.level.ClipContext(eye, far, net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, a)).getLocation().distanceTo(eye);
            WitchsAtelier.LOGGER.info("[trace] arrival: {} blocks free ahead", open);
            if (open < 12) h.fail("the first she runs into is a wall " + open + " off");
            if (lab(h).getEntitiesOfClass(net.minecraft.world.entity.animal.Wolf.class, a.getBoundingBox().inflate(6), w -> a.getUUID().equals(w.getOwnerUUID())).size() != 1) h.fail("her dog did not follow her in");
        }).thenWaitUntil(() -> { v.walk(b); if (!inside(b)) h.fail("the second did not get in"); }).thenExecute(() -> {
            if (lives(h).lifeOf(a.getUUID()) == null || lives(h).lifeOf(a.getUUID()) != lives(h).lifeOf(b.getUUID())) h.fail("they are in two labyrinths");
            LabyrinthPlan plan = Labyrinths.plan(lab(h), v.ready.cell);
            if (a.position().distanceTo(Vec3.atBottomCenterOf(v.ready.cell.pos(plan.bed))) < 60) h.fail("she came in beside the dragon");
            if (!lab(h).noCollision(a, a.getBoundingBox().deflate(0.02)) || !lab(h).noCollision(b, b.getBoundingBox().deflate(0.02))) h.fail("they came out inside something");
            double way = v.ready.free(b.blockPosition(), new Vec3(1, 0, 0), 40);
            WitchsAtelier.LOGGER.info("[trace] the second has {} blocks free ahead", way);
            if (way < 14) h.fail("the second is set down before a wall " + way + " off");
        }).thenWaitUntil(() -> {
            if (!(lab(h).getEntity(v.life().dragon() == null ? UUID.randomUUID() : v.life().dragon()) instanceof LabyrinthDragonEntity d)) h.fail("no dragon yet");
            else if (d.act() != LabyrinthDragonEntity.Act.SLEEP || d.position().distanceTo(Vec3.atBottomCenterOf(v.ready.cell.pos(Labyrinths.plan(lab(h), v.ready.cell).bed))) > 4) h.fail("it should sleep on its bed");
        }).thenWaitUntil(() -> { if (!v.life().drawn()) h.fail("the spell is not drawn"); }).thenExecute(() -> oneDrawing(h, v)).thenExecute(v::done).thenSucceed();
    }

    /**
     * High up in the open air over the city, in the column nearest to that place that has enough of it: a corner may lie in the
     * rock, or under a roof so low that whoever hangs there is taken to stand.
     */
    private static Vec3 over(LabyrinthPlan plan, double x, double z) {
        for (int r = 0; r <= 40; r += 2) for (int a = -r; a <= r; a += 2) for (int b = -r; b <= r; b += 2) {
            if (Math.max(Math.abs(a), Math.abs(b)) != r) continue;
            double y = air(plan, (int) x + a, (int) z + b);
            if (y > 0) return new Vec3(x + a, y, z + b);
        }
        throw new IllegalStateException("no open air about " + x + " " + z);
    }

    /** Near the top of the most open air of a column, or -1 if that is no more than a room. */
    private static double air(LabyrinthPlan plan, int x, int z) {
        int best = 0, top = 0, run = 0;
        for (int y = 40; y < 125; y++) {
            boolean free = true;
            for (int a = -3; a <= 3; a++) for (int b = -1; b <= 1; b++) free &= plan.at(x + a, y, z + b) == com.fimkov.witchsatelier.world.labyrinth.CityBlocks.AIR;
            run = free ? run + 1 : 0;
            if (run > best) { best = run; top = y; }
        }
        return best < 24 ? -1 : top - 3;
    }

    /** Its city is larger than what is awake about one witch: it wakes, and comes under her wherever over it she hangs. */
    @GameTest(template = TOWN, batch = "labyrinth_way_flies", timeoutTicks = 24000, skyAccess = true)
    public static void theDragonComesUnderWhoeverFliesOverTheCity(GameTestHelper h) {
        Visit v = new Visit(h, 1);
        ServerPlayer p = v.people.get(0);
        int[] t = {0}, leg = {0}, still = {0}, worst = {0};
        Vec3[] was = {Vec3.ZERO}, over = {null};
        double[][] at = {{40, 40}, {245, 60}, {235, 240}, {50, 235}, {144, 90}};
        StringBuilder out = new StringBuilder();
        h.startSequence().thenWaitUntil(v::opens).thenWaitUntil(() -> { v.walk(p); if (!inside(p)) h.fail("not in yet"); })
                .thenWaitUntil(() -> { if (v.life().dragon() == null || !(lab(h).getEntity(v.life().dragon()) instanceof LabyrinthDragonEntity)) h.fail("no dragon yet"); })
                .thenWaitUntil(() -> {
                    if (over[0] == null) over[0] = over(Labyrinths.plan(lab(h), v.ready.cell), at[leg[0]][0], at[leg[0]][1]);
                    p.setPos(Vec3.atLowerCornerOf(v.ready.cell.corner()).add(over[0]).add(Math.sin(t[0] * 0.05) * 2, 0, 0));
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
                    // it does not walk where the city is not there yet, and the city takes its own time to load
                    if (still[0] > 20) slowly(5);
                    worst[0] = Math.max(worst[0], still[0]);
                    if (still[0] % 200 == 199) WitchsAtelier.LOGGER.info("[dragon] it stands about: leg {}, {} off, {} {} at {}", leg[0], Math.round(off), DragonProbe.plan(d), d.act(), d.position().subtract(Vec3.atLowerCornerOf(v.ready.cell.corner())));
                    if (off > 22) h.fail("leg " + leg[0] + ", " + t[0] + " ticks: " + Math.round(off) + " off, " + DragonProbe.plan(d) + " " + d.act() + " at " + d.position().subtract(Vec3.atLowerCornerOf(v.ready.cell.corner())) + ", still for " + still[0]);
                    out.append(t[0]).append(' ');
                    t[0] = 0;
                    over[0] = null;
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
        }).thenIdle(20).thenExecute(() -> {
            BlockPos door = v.life().door(first.getUUID());
            if (!inside(now(h, first))) h.fail("she was sent home without going there");
            WitchsAtelier.LOGGER.info("[trace] the way home gathers {} from her", Math.sqrt(door.distSqr(now(h, first).blockPosition())));
        }).thenWaitUntil(() -> {
            ServerPlayer p = now(h, first);
            if (!inside(p)) return;
            Vec3 by = Vec3.atBottomCenterOf(v.life().door(first.getUUID())).subtract(p.position());
            if (by.length() > 0.2) p.setPos(p.position().add(by.scale(Math.min(1, 0.2 / by.length()))));
            h.fail("the way home does not lead home: " + by.length() + " off it");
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
        Visit v = new Visit(h, 4);
        ServerPlayer p = v.people.get(0), away = v.people.get(1), dead = v.people.get(2), late = v.people.get(3);
        ServerPlayer[] back = {null};
        Entity[] sat = {null, null};
        h.startSequence().thenWaitUntil(v::opens).thenWaitUntil(() -> {
            for (ServerPlayer one : v.people) v.walk(one);
            for (ServerPlayer one : v.people) if (!inside(one)) h.fail("not all are in");
        }).thenExecute(() -> {
            sat[0] = sits(h, away);
            sat[1] = sits(h, dead);
            out(h, away);
            dead.setInvulnerable(false);
            dead.die(lab(h).damageSources().generic());
            dead.setHealth(0);
        }).thenIdle(40).thenExecute(() -> {
            if (v.life().ending()) h.fail("the labyrinth ended because one went offline");
            lives(h).end(v.life(), LabyrinthLives.Cause.COMMAND);
            if (Mists.told(p) < 1 || Mists.told(late) < 1) h.fail("no mist comes up about those who are to be brought home");
        }).thenIdle(5).thenExecute(() -> {
            // while it comes up about her
            late.setInvulnerable(false);
            late.die(lab(h).damageSources().generic());
            late.setHealth(0);
        }).thenWaitUntil(() -> home(h, v, p)).thenExecute(() -> {
            if (!lives(h).awaited(away.getUUID()) || !lives(h).awaited(dead.getUUID())) h.fail("those away and the dead are forgotten");
            back[0] = join(server(h), lab(h), away.getUUID());
            if (!inside(back[0])) h.fail("this test should bring her back where she left");
            ServerPlayer woke = server(h).getPlayerList().respawn(dead, false, Entity.RemovalReason.KILLED);
            if (inside(woke)) h.fail("she came to in a labyrinth that is over");
            ServerPlayer too = server(h).getPlayerList().respawn(late, false, Entity.RemovalReason.KILLED);
            if (inside(too)) h.fail("she who fell last came to in a labyrinth that is over");
            for (ServerPlayer one : List.of(p, woke, too)) if (Mists.told(one) > 0) h.fail("she is home, and the mist stays before her eyes: " + Mists.told(one));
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

    /** Turned off in the middle: everybody comes home, and no mist takes anybody any more. */
    @GameTest(template = TOWN, batch = "labyrinth_way_off", timeoutTicks = 24000, skyAccess = true)
    public static void turnedOffItLetsEverybodyOut(GameTestHelper h) {
        Visit v = new Visit(h, 2);
        ServerPlayer p = v.people.get(0), late = v.people.get(1);
        h.startSequence().thenWaitUntil(v::opens).thenWaitUntil(() -> { v.walk(p); if (!inside(p)) h.fail("not in yet"); })
                .thenExecute(() -> ServerConfig.LABYRINTH_OPEN.set(false)).thenIdle(70).thenExecuteFor(20, () -> v.walk(late)).thenExecute(() -> {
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
            lab(h).getChunkSource().move(p);
        }).thenWaitUntil(() -> {
            // where nothing moves yet, nothing thrown flies
            if (!lab(h).isPositionEntityTicking(p.blockPosition())) {
                slowly(4);
                h.fail("nothing moves at the other side yet");
            }
        }).thenExecute(() -> {
            BlockPos c = v.ready.cell.corner();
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
