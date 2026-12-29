package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.model.Orientation;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.windowway.ExitCheck;
import com.fimkov.witchsatelier.windowway.FarView;
import com.fimkov.witchsatelier.windowway.PortalFrame;
import com.fimkov.witchsatelier.windowway.WindowwayNetwork;
import com.fimkov.witchsatelier.windowway.WindowwayService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Where a Windowway sets a traveller down, and the far views it sends. The crossings here are the ones that used to drop
 * her a block: out of a window drawn lower over its floor than the one she went into (a door), out of a floor window,
 * and into a floor window off its middle. Each test checks she comes out clear of every block, standing on the far
 * floor (or above it, at the height she went in), and never down in the far window's hole. Each keeps a batch of its own.
 */
@GameTestHolder(WitchsAtelier.MODID)
@PrefixGameTestTemplate(false)
public final class WindowwayExitTests {

    private record Spot(BlockPos block, Direction face, Vec3 toFace, Vec3 stand, float yaw) {
        Vec3 center() {
            return Vec3.atCenterOf(block).add(toFace);
        }
    }

    /** A window on the west wall, its middle 1.5 over the floor (whose top is at y 1). */
    private static final Spot WEST = new Spot(new BlockPos(1, 2, 5), Direction.EAST, new Vec3(0.5, 0, 0), new Vec3(1.9, 1, 5.5), 90);
    /** A door on the east wall: a window drawn low, its middle only 1.0 over the floor. */
    private static final Spot DOOR = new Spot(new BlockPos(9, 1, 5), Direction.WEST, new Vec3(-0.5, 0.5, 0), new Vec3(9.1, 1, 5.5), -90);
    /** A window on the floor. */
    private static final Spot FLOOR = new Spot(new BlockPos(5, 0, 5), Direction.UP, new Vec3(0, 0.5, 0), new Vec3(5.5, 0.05, 5.5), 0);

    private static final SignType[] LIFTS = {SignType.LEVITATION, SignType.LEVITATION};

    private static void room(GameTestHelper h) {
        for (int x = 0; x <= 10; x++) for (int z = 0; z <= 10; z++) h.setBlock(x, 0, z, Blocks.STONE);
        for (int y = 1; y <= 4; y++) {
            for (int k = 2; k <= 8; k++) {
                h.setBlock(1, y, k, Blocks.STONE);
                h.setBlock(9, y, k, Blocks.STONE);
                h.setBlock(k, y, 1, Blocks.STONE);
                h.setBlock(k, y, 9, Blocks.STONE);
            }
        }
    }

    private static void fresh(GameTestHelper h, String... marks) {
        var server = h.getLevel().getServer();
        Set<String> these = Set.of(marks);
        for (ServerLevel l : server.getAllLevels()) {
            for (ActiveSpell s : GlyphService.activeSpells(l)) if (these.contains(s.windowMark)) GlyphService.stop(l, s);
        }
        var net = WindowwayNetwork.get(server);
        for (String m : marks) for (WindowwayNetwork.Station st : net.withMark(m)) net.forget(st.wid());
    }

    @SuppressWarnings("removal")
    private static ServerPlayer witch(GameTestHelper h) {
        return h.makeMockServerPlayerInLevel();
    }

    private static void leave(GameTestHelper h, ServerPlayer... players) {
        for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
    }

    private static SurfacePlane plane(GameTestHelper h, Spot s) {
        return SurfacePlane.of(h.absolutePos(s.block()), s.face());
    }

    private static Pt uv(GameTestHelper h, Spot s) {
        return plane(h, s).toUV(h.absoluteVec(s.center()));
    }

    /** A plain window, which pairs with its witch's next plain one. */
    private static List<InkStroke> bare(GameTestHelper h, Spot s, ServerPlayer who) {
        return GlyphService.inscribe(h.getLevel(), plane(h, s), new GlyphSketch(uv(h, s), 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1).strokes, who);
    }

    /** A window with a mark. */
    private static List<InkStroke> marked(GameTestHelper h, Spot s, ServerPlayer who, SignType... signs) {
        GlyphSketch g = new GlyphSketch(uv(h, s), 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1);
        for (int k = 0; k < signs.length; k++) g.signs(signs[k], 1, Orientation.OUTWARD, 0.4, 90 + k * 360.0 / signs.length);
        return GlyphService.inscribe(h.getLevel(), plane(h, s), g.strokes, InkType.CONJURING, who);
    }

    private static PortalFrame frame(GameTestHelper h, Spot s) {
        SurfacePlane p = plane(h, s);
        Vec3 c = h.absoluteVec(s.center());
        ActiveSpell sp = GlyphService.activeSpells(h.getLevel()).stream()
                .filter(x -> p.equals(x.plane) && x.program.origin().distanceTo(c) < 1.5).findFirst().orElse(null);
        PortalFrame f = sp == null ? null : WindowwayService.frameOf(sp);
        if (f == null) h.fail("no open window at " + s.block() + " facing " + s.face() + (sp == null ? " (no spell)" : ""));
        return f;
    }

    private static void wipe(GameTestHelper h, List<?>... inks) {
        List<Long> ids = new ArrayList<>();
        for (List<?> l : inks) for (Object o : l) ids.add(((InkStroke) o).id());
        GlyphService.eraseStrokes(h.getLevel(), ids);
    }

    /** Steps into a window from its front, her middle a tenth of a block past its plane, as her client tells it. */
    private static void stepInto(GameTestHelper h, ServerPlayer p, Spot s) {
        Vec3 a = h.absoluteVec(s.stand());
        p.teleportTo(h.getLevel(), a.x, a.y, a.z, s.yaw(), 0);
        WindowwayService.handleCross(p, frame(h, s).id(), WindowwayService.ANY_LINK);
    }

    /**
     * She came out of {@code exit}: in front of it, clear of every block, her feet no lower than the floor (top at y 1)
     * and, with {@code onFloor}, standing right on it.
     */
    private static void cameOutClear(GameTestHelper h, ServerPlayer p, Spot exit, boolean onFloor, String what) {
        Vec3 rel = p.position().subtract(h.absoluteVec(Vec3.ZERO));
        PortalFrame f = frame(h, exit);
        Vec3 mid = p.position().add(0, p.getBbHeight() / 2, 0);
        if (mid.distanceTo(f.center()) > 3) h.fail(what + ": she did not come out of the far window; she is at " + rel);
        if (!h.getLevel().noCollision(p, p.getBoundingBox())) h.fail(what + ": set down inside a block, at " + rel + "; she would fall through it");
        if (rel.y < 1 - 1e-6) h.fail(what + ": set down below the floor, at " + rel + "; she would drop a block");
        if (f.n().y > 0.5 && f.side(p.position()) < -1e-6) h.fail(what + ": her feet are down in the floor window's hole, at " + rel);
        if (Math.abs(f.n().y) < 0.5 && f.side(mid) < -0.06) h.fail(what + ": left in the hole behind the window, at " + rel);
        if (onFloor && Math.abs(rel.y - 1) > 1e-3) h.fail(what + ": she should stand on the far floor, not at height " + rel.y);
    }

    /** Through a plain window into a plain door drawn lower: the crossing leads half a block into the floor. */
    @GameTest(template = "empty", timeoutTicks = 80, batch = "ww_exit_door_plain")
    public static void plainDoorSetsHerOnItsFloor(GameTestHelper h) {
        room(h);
        ServerPlayer witch = witch(h);
        var a = bare(h, WEST, witch);
        var b = bare(h, DOOR, witch);
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    if (frame(h, WEST).link() != frame(h, DOOR).id()) h.fail("the window and the door should pair");
                    stepInto(h, witch, WEST);
                    cameOutClear(h, witch, DOOR, true, "window to door");
                })
                .thenExecuteAfter(10, () -> {
                    // and back the other way she keeps the height she went in at, half a block over the floor
                    stepInto(h, witch, DOOR);
                    cameOutClear(h, witch, WEST, false, "door to window");
                    wipe(h, a, b);
                    leave(h, witch);
                })
                .thenSucceed();
    }

    /**
     * Crossings her client already made (a player on a server): where it set her down a little off the server's own
     * spot, in front of the far window and free, the server follows her there without telling her client anything;
     * where it set her down a block off, she is put where the server would. And stepping straight back through the
     * other window, while the first crossing still cools down, is taken all the same: her client already has her
     * through, and dropping its word would leave the server with her on the wrong side.
     */
    @GameTest(template = "empty", timeoutTicks = 80, batch = "ww_exit_carried")
    public static void aCarriedCrossingIsFollowed(GameTestHelper h) {
        room(h);
        ServerPlayer witch = witch(h);
        var a = bare(h, WEST, witch);
        var b = bare(h, DOOR, witch);
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    PortalFrame west = frame(h, WEST), door = frame(h, DOOR);
                    if (west.link() != door.id()) h.fail("the window and the door should pair");
                    // into the window, her client setting her down a third of a block nearer the room than the server would
                    Vec3 feet = carriedInto(h, witch, WEST, west, door, new Vec3(-0.3, 0, 0.1), true);
                    if (witch.position().distanceTo(feet) > 1e-6)
                        h.fail("a crossing her client made to nearly the server's spot should be followed there, not corrected; she is at "
                                + witch.position() + ", her client set her at " + feet);
                    cameOutClear(h, witch, DOOR, true, "window to door, carried");
                    // and straight back through the door, at once, her client setting her down a block off
                    Vec3 far = carriedInto(h, witch, DOOR, door, west, new Vec3(1.0, 0, 0), false);
                    if (witch.position().distanceTo(far) < 0.5)
                        h.fail("a crossing her client set down a block off should be put right, not followed; she is at " + witch.position());
                    cameOutClear(h, witch, WEST, false, "door to window, carried");
                    wipe(h, a, b);
                    leave(h, witch);
                })
                .thenSucceed();
    }

    /** A crossing the server makes with no word of her speed from her client keeps the speed of her last step. */
    @GameTest(template = "empty", timeoutTicks = 80, batch = "ww_exit_speed")
    public static void aLateWordKeepsHerSpeed(GameTestHelper h) {
        room(h);
        ServerPlayer witch = witch(h);
        var a = bare(h, WEST, witch);
        var b = bare(h, DOOR, witch);
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    PortalFrame west = frame(h, WEST), door = frame(h, DOOR);
                    if (west.link() != door.id()) h.fail("the window and the door should pair");
                    Vec3 step = west.n().scale(-0.9);
                    witch.setDeltaMovement(Vec3.ZERO);
                    witch.setKnownMovement(step);
                    stepInto(h, witch, WEST);
                    cameOutClear(h, witch, DOOR, true, "window to door, with no word from her client");
                    Vec3 want = PortalFrame.mapDir(west, door, step), got = witch.getDeltaMovement();
                    if (got.distanceTo(want) > 1e-3) h.fail("she should come out moving " + want + ", not " + got);
                    wipe(h, a, b);
                    leave(h, witch);
                })
                .thenSucceed();
    }

    /**
     * Her client asks for a crossing a step ahead: asked too late for where the window looks now she is left alone, not
     * pushed back from a window she has not reached; asked rightly she is taken from where she stands in front of it.
     */
    @GameTest(template = "empty", timeoutTicks = 80, batch = "ww_exit_ahead")
    public static void anEarlyAskTakesHerOrLeavesHer(GameTestHelper h) {
        room(h);
        ServerPlayer witch = witch(h);
        var a = bare(h, WEST, witch);
        var b = bare(h, DOOR, witch);
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    PortalFrame west = frame(h, WEST), door = frame(h, DOOR);
                    if (west.link() != door.id()) h.fail("the window and the door should pair");
                    Vec3 near = h.absoluteVec(WEST.stand().add(1.1, 0, 0)), step = west.n().scale(-0.25);
                    witch.teleportTo(h.getLevel(), near.x, near.y, near.z, WEST.yaw(), 0);
                    witch.setDeltaMovement(Vec3.ZERO);
                    // no room at the door: it will not take her
                    for (int x = 7; x <= 8; x++) for (int y = 1; y <= 4; y++) for (int z = 3; z <= 7; z++) h.setBlock(x, y, z, Blocks.STONE);
                    Vec3 mid = near.add(0, witch.getBbHeight() / 2, 0);
                    WindowwayService.askedAhead(witch, west.id(), west.link(), new WindowwayService.Report(mid, step, null));
                    if (witch.position().distanceTo(near) > 1e-6 || witch.getDeltaMovement().lengthSqr() > 1e-9)
                        h.fail("a refused early ask should leave her as she was; she is at " + witch.position() + " moving " + witch.getDeltaMovement());
                    for (int x = 7; x <= 8; x++) for (int y = 1; y <= 4; y++) for (int z = 3; z <= 7; z++) h.setBlock(x, y, z, Blocks.AIR);
                    WindowwayService.askedAhead(witch, west.id(), west.link(), new WindowwayService.Report(mid, step, null));
                    cameOutClear(h, witch, DOOR, true, "asked ahead");
                    Vec3 want = PortalFrame.mapDir(west, door, step), got = witch.getDeltaMovement();
                    if (got.distanceTo(want) > 1e-3) h.fail("she should come out moving " + want + ", not " + got);
                    wipe(h, a, b);
                    leave(h, witch);
                })
                .thenSucceed();
    }

    /**
     * Steps her into {@code s}, her middle a tenth of a block past its plane, and has her client say it carried her
     * through to where the server would set her down, moved by {@code off}. Returns where her client set her down.
     */
    private static Vec3 carriedInto(GameTestHelper h, ServerPlayer p, Spot s, PortalFrame from, PortalFrame to, Vec3 off, boolean free) {
        Vec3 a = h.absoluteVec(s.stand());
        p.teleportTo(h.getLevel(), a.x, a.y, a.z, s.yaw(), 0);
        Vec3 mid = p.position().add(0, p.getBbHeight() / 2, 0);
        Vec3 own = ExitCheck.find(h.getLevel(), p, ExitCheck.arrival(from, to, mid, p.getBbHeight()), to.n());
        if (own == null) h.fail("no room to come out of " + to.id());
        Vec3 feet = own.add(off);
        if (free && !ExitCheck.free(h.getLevel(), p, feet)) h.fail("the spot her client picks should be free: " + feet);
        WindowwayService.handleCross(p, from.id(), from.link(), true, new WindowwayService.Report(mid, Vec3.ZERO, feet));
        return feet;
    }

    /** A Sill and its Kin drawn as a door: she comes out standing on the floor, not dropped half a block onto it. */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "ww_exit_door_marked")
    public static void markedDoorSetsHerOnItsFloor(GameTestHelper h) {
        room(h);
        fresh(h, "LEVITATION*2");
        ServerPlayer witch = witch(h);
        var a = marked(h, WEST, witch, LIFTS);
        List<InkStroke> b = new ArrayList<>();
        h.startSequence()
                .thenExecuteAfter(2, () -> b.addAll(marked(h, DOOR, witch, LIFTS)))
                .thenExecuteAfter(WindowwayService.SETTLE_TICKS + 3, () -> {
                    if (frame(h, WEST).link() != frame(h, DOOR).id()) h.fail("the Sill should look at its Kin, the door");
                    stepInto(h, witch, WEST);
                    cameOutClear(h, witch, DOOR, true, "Sill to door");
                    wipe(h, a, b);
                    leave(h, witch);
                })
                .thenSucceed();
    }

    /** Walking into a wall window and up out of a floor window: her feet used to come out most of a block down in the hole. */
    @GameTest(template = "empty", timeoutTicks = 80, batch = "ww_exit_floor_plain")
    public static void outOfAPlainFloorWindowSheStandsOnIt(GameTestHelper h) {
        room(h);
        ServerPlayer witch = witch(h);
        var a = bare(h, WEST, witch);
        var b = bare(h, FLOOR, witch);
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    if (frame(h, WEST).link() != frame(h, FLOOR).id()) h.fail("the wall and floor windows should pair");
                    stepInto(h, witch, WEST);
                    cameOutClear(h, witch, FLOOR, false, "wall to floor");
                    wipe(h, a, b);
                    leave(h, witch);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 100, batch = "ww_exit_floor_marked")
    public static void outOfAMarkedFloorWindowSheStandsOnIt(GameTestHelper h) {
        room(h);
        fresh(h, "LEVITATION*2");
        ServerPlayer witch = witch(h);
        var a = marked(h, WEST, witch, LIFTS);
        List<InkStroke> b = new ArrayList<>();
        h.startSequence()
                .thenExecuteAfter(2, () -> b.addAll(marked(h, FLOOR, witch, LIFTS)))
                .thenExecuteAfter(WindowwayService.SETTLE_TICKS + 3, () -> {
                    if (frame(h, WEST).link() != frame(h, FLOOR).id()) h.fail("the Sill should look at its Kin on the floor");
                    stepInto(h, witch, WEST);
                    cameOutClear(h, witch, FLOOR, false, "Sill to floor Kin");
                    wipe(h, a, b);
                    leave(h, witch);
                })
                .thenSucceed();
    }

    /**
     * Dropping into a floor window a block and more off its middle: out of the wall window that is low on the wall,
     * where her feet used to be set inside the floor, and through it she fell to the block below.
     */
    @GameTest(template = "empty", timeoutTicks = 80, batch = "ww_exit_into_floor")
    public static void intoAFloorWindowOffItsMiddle(GameTestHelper h) {
        room(h);
        ServerPlayer witch = witch(h);
        var a = bare(h, WEST, witch);
        var b = bare(h, FLOOR, witch);
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    PortalFrame floor = frame(h, FLOOR);
                    if (floor.link() != frame(h, WEST).id()) h.fail("the wall and floor windows should pair");
                    for (double off : new double[]{-1.2, 1.2}) {
                        // her middle a tenth of a block down through the floor window, off its middle along its up
                        Vec3 mid = floor.center().add(floor.v().scale(off)).subtract(0, 0.1, 0);
                        witch.teleportTo(h.getLevel(), mid.x, mid.y - witch.getBbHeight() / 2, mid.z, 0, 90);
                        WindowwayService.handleCross(witch, floor.id(), WindowwayService.ANY_LINK);
                        cameOutClear(h, witch, WEST, false, "floor (" + off + ") to wall");
                        // the crossing cools down for a moment; the next one is let through as a fresh step
                        WindowwayService.forgetCooldown(witch);
                    }
                    wipe(h, a, b);
                    leave(h, witch);
                })
                .thenSucceed();
    }

    // ---- far views ----------------------------------------------------------------------------------------------

    /**
     * A window whose far side is 1200 blocks off is sent as a snapshot to whoever stands before it, kept up as blocks
     * change there, and dropped when she leaves; a pair of windows in the same room, whose far sides her client has, is
     * never sent.
     */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "ww_far_view", required = false)
    public static void farViewOnlyForAnUnseenPartner(GameTestHelper h) {
        room(h);
        fresh(h, "EYE*2");
        ServerLevel level = h.getLevel();
        ServerPlayer owner = witch(h), traveller = witch(h), builder = witch(h);
        BlockPos o = h.absolutePos(BlockPos.ZERO).offset(1200, 0, 0);
        int cx = (o.getX() + 9) >> 4, cz = (o.getZ() + 5) >> 4;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) level.setChunkForced(cx + dx, cz + dz, true);
        for (int x = 3; x <= 10; x++) for (int y = 0; y <= 5; y++) for (int z = 1; z <= 9; z++) {
            boolean wall = x == 9 && y >= 1 && y <= 4 && z >= 2 && z <= 8;
            level.setBlockAndUpdate(o.offset(x, y, z), y == 0 || wall ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        BlockPos farBlock = o.offset(9, 2, 5);
        SurfacePlane farPlane = SurfacePlane.of(farBlock, Direction.WEST);
        Vec3 farCenter = Vec3.atCenterOf(farBlock).add(-0.5, 0, 0);
        GlyphSketch fs = new GlyphSketch(farPlane.toUV(farCenter), 2.0).ring(0, 362).centerSign(SignType.WINDOW, 1.1);
        fs.signs(SignType.EYE, 1, Orientation.OUTWARD, 0.4, 90).signs(SignType.EYE, 1, Orientation.OUTWARD, 0.4, 270);
        var far = GlyphService.inscribe(level, farPlane, fs.strokes, InkType.CONJURING, owner);
        List<InkStroke> near = new ArrayList<>(), pair = new ArrayList<>();
        Spot north = new Spot(new BlockPos(5, 2, 1), Direction.SOUTH, new Vec3(0, 0, 0.5), new Vec3(5.5, 1, 1.9), 180);
        Spot south = new Spot(new BlockPos(5, 2, 9), Direction.NORTH, new Vec3(0, 0, -0.5), new Vec3(5.5, 1, 9.1), 0);
        long[] watched = {-1}, plain = {-1, -1};
        int[] parts = {0};
        FarView.includeMockPlayers = true;
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    WindowwayNetwork.Station sill = WindowwayNetwork.get(level.getServer()).sill("EYE*2");
                    if (sill == null) h.fail("the far Sill should open");
                    WindowwayService.discover(level.getServer(), traveller.getUUID(), sill.wid());
                    near.addAll(marked(h, WEST, traveller, SignType.EYE, SignType.EYE));
                    pair.addAll(bare(h, north, builder));
                    pair.addAll(bare(h, south, builder));
                })
                .thenExecuteAfter(WindowwayService.SETTLE_TICKS + 3, () -> {
                    PortalFrame w = frame(h, WEST);
                    WindowwayNetwork.Station sill = WindowwayNetwork.get(level.getServer()).sill("EYE*2");
                    if (sill == null || w.link() != sill.frameId()) h.fail("the visitor should look at the far Sill");
                    watched[0] = w.id();
                    plain[0] = frame(h, north).id();
                    plain[1] = frame(h, south).id();
                    // in the middle of the room, in front of all three windows
                    Vec3 a = h.absoluteVec(new Vec3(5.5, 1, 5.5));
                    traveller.teleportTo(level, a.x, a.y, a.z, 90, 0);
                    level.getChunkSource().move(traveller);
                })
                .thenWaitUntil(() -> {
                    var st = FarView.stats(traveller.getUUID());
                    for (var s : st) if (s.window() == plain[0] || s.window() == plain[1]) h.fail("a window whose far side her client has needs no far view");
                    var mine = st.stream().filter(s -> s.window() == watched[0]).findFirst().orElse(null);
                    if (mine == null || !mine.complete()) h.fail("the far view of the window onto the far Sill should be sent whole: " + st);
                    if (mine.sections() < 20 || mine.bytes() <= 0) h.fail("too little of the far side was sent: " + mine);
                    parts[0] = mine.parts();
                })
                .thenExecute(() -> level.setBlockAndUpdate(o.offset(6, 1, 5), Blocks.GOLD_BLOCK.defaultBlockState()))
                .thenWaitUntil(() -> {
                    var mine = FarView.stats(traveller.getUUID()).stream().filter(s -> s.window() == watched[0]).findFirst().orElse(null);
                    if (mine == null || mine.parts() <= parts[0] || !mine.complete()) h.fail("a block changed on the far side should be sent again");
                })
                .thenExecute(() -> {
                    Vec3 a = h.absoluteVec(new Vec3(5.5, 1, 60.5));
                    traveller.teleportTo(level, a.x, a.y, a.z, 0, 0);
                    level.getChunkSource().move(traveller);
                })
                .thenWaitUntil(() -> {
                    if (FarView.stats(traveller.getUUID()).stream().anyMatch(s -> s.window() == watched[0])) h.fail("walking off, the far view should be dropped");
                })
                .thenExecute(() -> {
                    FarView.includeMockPlayers = false;
                    for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) level.setChunkForced(cx + dx, cz + dz, false);
                    wipe(h, far, near, pair);
                    leave(h, owner, traveller, builder);
                })
                .thenSucceed();
    }
}
