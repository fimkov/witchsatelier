package com.fimkov.witchsatelier.compat;

import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.windowway.ExitCheck;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import com.fimkov.witchsatelier.windowway.WindowwayNetwork;
import com.fimkov.witchsatelier.windowway.WindowwayService;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Windowways on Sable ships: open under way, and carrying whoever goes through them. Registered as {@link ShipGameTests} is. */
@PrefixGameTestTemplate(false)
public final class ShipWindowTests {
    private static final String NAMESPACE = ShipGameTests.NAMESPACE;

    /** A ship that is a deck with a wall on it, a window in the wall looking east along the deck, and its pair on land. */
    private static final class Voyage {
        final GameTestHelper h;
        final ServerLevel level;
        final SurfacePlane sails, stays;
        final List<BlockPos> blocks = new ArrayList<>();
        final BlockPos middle;
        ServerSubLevel ship;
        BlockPos kept;
        long shore, aboard;
        String mark;

        Voyage(GameTestHelper h) {
            this.h = h;
            level = h.getLevel();
            // whatever a test that failed left behind
            for (ActiveSpell s : List.copyOf(GlyphService.activeSpells(level))) if (WindowwayService.frameOf(s) != null) GlyphService.eraseStrokes(level, List.copyOf(s.strokes));
            var net = WindowwayNetwork.get(level.getServer());
            for (var s : List.copyOf(net.withMark("COLUMN*2"))) net.forget(s.wid());
            // the walls a test is shut in: a ship that turns would jam between them
            for (BlockPos p : BlockPos.betweenClosed(h.absolutePos(new BlockPos(-2, 0, -2)), h.absolutePos(new BlockPos(12, 14, 12))))
                if (level.getBlockState(p).is(Blocks.BARRIER)) level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
            for (int x = 1; x <= 6; x++) for (int z = 2; z <= 8; z++) plank(x, 1, z);
            for (int y = 2; y <= 6; y++) for (int z = 2; z <= 8; z++) {
                plank(1, y, z);
                h.setBlock(10, y - 1, z, Blocks.STONE_BRICKS);
            }
            middle = h.absolutePos(new BlockPos(1, 4, 5));
            sails = SurfacePlane.of(middle, Direction.EAST);
            stays = SurfacePlane.of(h.absolutePos(new BlockPos(10, 3, 5)), Direction.WEST);
            java.util.UUID who = java.util.UUID.randomUUID();
            ShipGameTests.marked(h, sails, h.absoluteVec(new Vec3(2, 4, 5.5)), who);
            ShipGameTests.marked(h, stays, h.absoluteVec(new Vec3(10, 3, 5.5)), who);
        }

        private void plank(int x, int y, int z) {
            h.setBlock(x, y, z, Blocks.OAK_PLANKS);
            blocks.add(h.absolutePos(new BlockPos(x, y, z)));
        }

        void launch() {
            ActiveSpell a = ShipGameTests.windowOn(h, sails), b = ShipGameTests.windowOn(h, stays);
            if (a == null || b == null) h.fail("both windows should be lit, not " + a + " and " + b + " of " + GlyphService.activeSpells(level).stream().map(s -> s.program.summary() + " on " + s.plane).toList() + " for " + sails + " and " + stays);
            mark = a.windowMark;
            aboard = WindowwayService.frameOf(a).id();
            shore = WindowwayService.frameOf(b).id();
            if (ship().link() != shore) h.fail("the windows should look at one another first: " + a.program.summary() + " '" + mark + "', " + b.program.summary() + " '" + b.windowMark + "' " + ship());
            BlockPos lo = h.absolutePos(new BlockPos(1, 1, 2)), hi = h.absolutePos(new BlockPos(6, 6, 8));
            ship = SubLevelAssemblyHelper.assembleBlocks(level, middle, blocks, new BoundingBox3i(BlockPos.min(lo, hi), BlockPos.max(lo, hi)));
            kept = ship.getPlot().getCenterBlock();
        }

        PortalFrame ship() {
            return WindowwayService.shown(level, aboard);
        }

        PortalFrame shore() {
            return WindowwayService.shown(level, shore);
        }

        /** How fast it goes (blocks a second) and turns, kept up every tick. */
        Vec3 speed = NONE, spin = NONE;
        private final java.util.TreeMap<Long, List<Runnable>> later = new java.util.TreeMap<>();

        /** As the helper's own, which loses count when many are asked for at once from one that is being run. */
        void after(int ticks, Runnable r) {
            later.computeIfAbsent(level.getGameTime() + ticks, k -> new ArrayList<>()).add(r);
        }

        private void tick() {
            if (ship != null && !ship.isRemoved()) {
                var body = SubLevelContainer.getContainer(level).physicsSystem().getPhysicsHandle(ship);
                Vector3d v = body.getLinearVelocity(new Vector3d()), w = body.getAngularVelocity(new Vector3d());
                body.addLinearAndAngularVelocity(new Vector3d(speed.x, speed.y, speed.z).sub(v), new Vector3d(spin.x, spin.y, spin.z).sub(w));
            }
            while (!later.isEmpty() && later.firstKey() <= level.getGameTime()) later.pollFirstEntry().getValue().forEach(Runnable::run);
        }

        int hollow(BlockPos round) {
            int n = 0;
            for (BlockPos p : BlockPos.betweenClosed(round.offset(-4, -4, -4), round.offset(4, 4, 4)))
                if (level.getBlockState(p).is(ModBlocks.WINDOWWAY_GAP.get())) n++;
            return n;
        }

        /** Fails unless both windows are open onto one another, the ship's where its wall is now. */
        void open(String when) {
            PortalFrame f = ship(), g = shore();
            if (f == null || g == null) h.fail(when + ": a window is gone");
            if (f.link() != shore || g.link() != aboard) h.fail(when + ": the windows should look at one another, " + f + " and " + g);
            if (f.has(PortalFrame.SHUT) || g.has(PortalFrame.SHUT)) h.fail(when + ": no window should be shut");
            if (!f.aboard()) h.fail(when + ": the window should be on the ship");
            Vec3 wall = ship.logicalPose().transformPosition(Vec3.atCenterOf(kept));
            if (f.center().distanceTo(wall) > 1.2) h.fail(when + ": the window is " + f.center().distanceTo(wall) + " from its wall");
            if (hollow(kept) == 0 || hollow(h.absolutePos(new BlockPos(10, 3, 5))) == 0) h.fail(when + ": both walls should be hollowed");
            if (WindowwayNetwork.get(level.getServer()).withMark(mark).size() != 2) h.fail(when + ": two stations, not "
                    + WindowwayNetwork.get(level.getServer()).withMark(mark).size());
        }

        void end() {
            if (!ship.isRemoved()) ShipGameTests.sinkShip(h, new ShipGameTests.Deck(ship, kept));
            GlyphService.eraseArea(level, h.absoluteVec(new Vec3(5, 3, 5)), 14);
        }
    }

    private static final Vec3 NONE = Vec3.ZERO, CLIMB = new Vec3(0.3, 2.5, 0);

    /** Launches the ship, sends it off as told, and hands it over under way. */
    private static void voyage(GameTestHelper h, Vec3 speed, Vec3 spin, Consumer<Voyage> then) {
        Voyage v = new Voyage(h);
        h.onEachTick(v::tick);
        v.after(20, () -> {
            v.launch();
            v.speed = speed;
            v.spin = spin;
        });
        v.after(50, () -> {
            v.open("under way");
            then.accept(v);
        });
    }

    /** Lying still, the window stays open through becoming a ship's, and through the ship being taken apart, turned. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 200, skyAccess = true, batch = "window1")
    public static void aWindowStaysOpenOnAShipAndOffIt(GameTestHelper h) {
        voyage(h, NONE, NONE, v -> {
            ShipGameTests.land(h, new ShipGameTests.Deck(v.ship, v.kept), v.middle, Rotation.NONE);
            v.after(10, () -> {
                PortalFrame f = v.ship(), g = v.shore();
                if (f == null || f.link() != v.shore || g.link() != v.aboard) h.fail("the windows should still look at one another on land: " + f);
                if (f.aboard()) h.fail("the window should be on no ship");
                if (f.center().distanceTo(h.absoluteVec(new Vec3(2, 4, 5.5))) > 0.3) h.fail("the window should be back where it was, is at " + f.center());
                if (v.hollow(v.middle) == 0) h.fail("its wall should be hollowed");
                if (WindowwayNetwork.get(v.level.getServer()).withMark(v.mark).size() != 2) h.fail("two stations still");
                GlyphService.eraseArea(v.level, h.absoluteVec(new Vec3(5, 3, 5)), 14);
                v.after(5, () -> {
                    for (BlockPos p : v.blocks) if (!v.level.getBlockState(p).is(Blocks.OAK_PLANKS)) h.fail("the ship's blocks should all be back, not " + v.level.getBlockState(p));
                    if (!WindowwayNetwork.get(v.level.getServer()).withMark(v.mark).isEmpty()) h.fail("rubbed out, no station should be left");
                    h.succeed();
                });
            });
        });
    }

    /** Climbing and turning, it stays open where the ship is, tick after tick. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 400, skyAccess = true, batch = "window2")
    public static void aWindowStaysOpenUnderWay(GameTestHelper h) {
        voyage(h, CLIMB, new Vec3(0.15, 0.6, 0), v -> underWay(v, v.ship().center(), v.ship().n()));
    }

    private static void underWay(Voyage v, Vec3 was, Vec3 faced) {
        v.open("turning");
        if (v.ship().center().distanceTo(was) < 4 || v.ship().n().dot(faced) > 0.7) {
            v.after(7, () -> underWay(v, was, faced));
            return;
        }
        v.end();
        v.h.succeed();
    }

    /** What a traveller through the window did, for one that starts {@code out} blocks in front of {@code from}, its middle on the axis. */
    private static void sent(Voyage v, Entity e, PortalFrame from, double speed) {
        Vec3 at = from.center().add(from.n().scale(1.0));
        e.moveTo(at.x, at.y - e.getBbHeight() / 2, at.z, 0, 0);
        e.xo = e.getX(); e.yo = e.getY(); e.zo = e.getZ();
        Vec3 pace = Ships.pace(v.level, from, at);
        e.setDeltaMovement(from.n().scale(-speed).add(pace));
        e.setNoGravity(true);
        v.level.addFreshEntity(e);
    }

    /** Things and creatures sent through keep their speed against the window, whichever end the ship is at. */
    private static void carries(GameTestHelper h, Vec3 speed, Vec3 spin, boolean board, java.util.function.Function<ServerLevel, Entity> made, boolean thrown) {
        voyage(h, speed, spin, v -> {
            Entity e = made.apply(v.level);
            PortalFrame from = board ? v.shore() : v.ship();
            sent(v, e, from, 0.3);
            Vec3[] before = new Vec3[1];
            int[] came = {-1};
            for (int t = 1; t <= 14; t++) {
                int tick = t;
                v.after(t, () -> {
                    if (came[0] >= 0) return;
                    PortalFrame to = board ? v.ship() : v.shore();
                    Vec3 mid = e.getBoundingBox().getCenter();
                    if (mid.distanceTo(to.center()) > 3 || to.side(mid) < 0) return;
                    came[0] = tick;
                    Vec3 rel = Ships.speedAt(v.level, to, e, e.getDeltaMovement());
                    if (rel.dot(to.n()) < 0.15) h.fail("it should come out of the window at its own pace, comes at " + rel + " from one facing " + to.n());
                    if (rel.subtract(to.n().scale(rel.dot(to.n()))).length() > 0.2) h.fail("it should come straight out, comes at " + rel + " from one facing " + to.n());
                    if (to.inPlane(mid) > 0.7) h.fail("it should come out of the window's middle, is " + to.inPlane(mid) + " off");
                    boolean rides = Sable.HELPER.getTrackingSubLevel(e) == v.ship;
                    if (board && !thrown && !rides) h.fail("it should ride the ship");
                    if (!board && rides) h.fail("it should have left the ship");
                });
            }
            v.after(16, () -> {
                if (came[0] < 0) h.fail("it should have gone through, is at " + e.position() + ", windows at " + v.ship().center() + " and " + v.shore().center());
                e.discard();
                v.end();
                h.succeed();
            });
        });
    }

    private static Entity item(ServerLevel level) {
        return new ItemEntity(level, 0, 0, 0, new ItemStack(Items.APPLE));
    }

    private static Entity arrow(ServerLevel level) {
        return new Arrow(EntityType.ARROW, level);
    }

    private static Entity pig(ServerLevel level) {
        return EntityType.PIG.create(level);
    }

    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 160, skyAccess = true, batch = "window3")
    public static void anItemGoesAboard(GameTestHelper h) {
        carries(h, CLIMB, NONE, true, ShipWindowTests::item, false);
    }

    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 160, skyAccess = true, batch = "window4")
    public static void anItemComesAshore(GameTestHelper h) {
        carries(h, CLIMB, NONE, false, ShipWindowTests::item, false);
    }

    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 160, skyAccess = true, batch = "window5")
    public static void anArrowFliesAboardATurningShip(GameTestHelper h) {
        carries(h, CLIMB, new Vec3(0, 0.5, 0), true, ShipWindowTests::arrow, true);
    }

    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 160, skyAccess = true, batch = "window6")
    public static void anArrowFliesAshoreFromATurningShip(GameTestHelper h) {
        carries(h, CLIMB, new Vec3(0, 0.5, 0), false, ShipWindowTests::arrow, true);
    }

    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 160, skyAccess = true, batch = "window7")
    public static void aPigGoesAboard(GameTestHelper h) {
        carries(h, CLIMB, NONE, true, ShipWindowTests::pig, false);
    }

    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 160, skyAccess = true, batch = "window8")
    public static void aPigComesAshore(GameTestHelper h) {
        carries(h, CLIMB, NONE, false, ShipWindowTests::pig, false);
    }

    /** A witch's client steps her aboard and back ashore; the server follows, to the spot, the ship's or the land's, she stands on. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 160, skyAccess = true, batch = "window9")
    public static void aWitchWalksAboardAndAshore(GameTestHelper h) {
        voyage(h, CLIMB, new Vec3(0, 0.4, 0), v -> {
            ServerPlayer p = ShipGameTests.witch(h, InkType.CONJURING);
            // (known to the chunks, as the server has it when it moves her, and to nobody else)
            v.level.getChunkSource().addEntity(p);
            step(v, p, v.shore(), v.ship());
            if (Sable.HELPER.getTrackingSubLevel(p) != v.ship) h.fail("she should ride the ship");
            Vec3 feet = v.ship.logicalPose().transformPositionInverse(p.position());
            // she went in with her middle just under the window's: her feet come out a block above the deck
            if (Math.abs(feet.y - (v.kept.getY() - 1)) > 0.35) h.fail("she should come out a block above the deck, at " + (v.kept.getY() - 1) + ", is at " + feet.y);
            v.after(10, () -> {
                WindowwayService.forgetCooldown(p);
                step(v, p, v.ship(), v.shore());
                if (Sable.HELPER.getTrackingSubLevel(p) != null) h.fail("ashore she should ride no ship");
                v.level.getChunkSource().removeEntity(p);
                v.end();
                h.succeed();
            });
        });
    }

    /** She walks through {@code from} at a walking pace and a slant, and comes out of {@code to} with the same pace and slant. */
    private static void step(Voyage v, ServerPlayer p, PortalFrame from, PortalFrame to) {
        GameTestHelper h = v.h;
        double half = p.getBbHeight() / 2;
        Vec3 mid = from.center().add(from.u().scale(0.3)).subtract(from.v().scale(0.1)).subtract(from.n().scale(0.1));
        Vec3 look = from.n().scale(-1).add(from.u().scale(0.4)).normalize();
        p.moveTo(mid.x, mid.y - half, mid.z, (float) Math.toDegrees(Math.atan2(-look.x, look.z)), 0);
        Vec3 vel = from.n().scale(-0.2).add(from.u().scale(0.08));
        Vec3 feet = ExitCheck.find(v.level, p, ExitCheck.arrival(from, to, mid, p.getBbHeight()), to);
        if (feet == null) h.fail("there should be room for her at " + to.center());
        WindowwayService.handleCross(p, from.id(), to.id(), true, new WindowwayService.Report(PortalFrame.moved(from, from.kept(), mid), vel,
                PortalFrame.movedFeet(to, to.kept(), feet, p.getBbHeight())));
        if (p.position().distanceTo(feet) > 1e-3) h.fail("she should be set down at " + feet + ", is at " + p.position());
        if (to.side(p.position().add(0, half, 0)) < -0.2) h.fail("she should stand before the far window");
        if (p.getDeltaMovement().distanceTo(PortalFrame.mapDir(from, to, vel)) > 1e-3) h.fail("she should keep her step, goes at " + p.getDeltaMovement());
        Vec3 want = PortalFrame.mapDir(from, to, look);
        if (p.getLookAngle().dot(want) < 0.97) h.fail("she should look " + want + ", looks " + p.getLookAngle());
    }

    /** The ship is unloaded: the link is kept, and the window on land is shut meanwhile. */
    @GameTest(template = "empty", templateNamespace = NAMESPACE, timeoutTicks = 200, skyAccess = true, batch = "window10")
    public static void aWindowKeepsItsPlaceWhileItsShipIsAway(GameTestHelper h) {
        voyage(h, NONE, NONE, v -> {
            var net = WindowwayNetwork.get(v.level.getServer());
            SubLevelContainer.getContainer(v.level).removeSubLevel(v.ship, dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason.UNLOADED);
            v.after(15, () -> {
                if (net.withMark(v.mark).size() != 2) h.fail("both stations should be kept, not " + net.withMark(v.mark).size());
                PortalFrame g = v.shore();
                if (g == null || g.link() != v.aboard) h.fail("the window on land should still look at the ship's: " + g);
                if (!g.has(PortalFrame.SHUT)) h.fail("the window on land should be shut while the ship is away");
                GlyphService.eraseArea(v.level, h.absoluteVec(new Vec3(5, 3, 5)), 14);
                // (the ship is not coming back here: its ink goes too)
                GlyphService.eraseStrokes(v.level, GlyphService.inkWhere(v.level, at -> at.distanceToSqr(Vec3.atCenterOf(v.kept)) < 400));
                h.succeed();
            });
        });
    }
}
