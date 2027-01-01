package com.fimkov.witchsatelier.glyph;

import com.fimkov.witchsatelier.compat.Ships;
import com.fimkov.witchsatelier.glyph.model.SignType;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.storage.GlyphLevelData;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.glyph.surface.StrokeState;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.windowway.WindowwayService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Takes the ink off a set of blocks another mod is about to move ({@link #lift}) and draws it on them again where they
 * were put ({@link Lifted#settle}): a Sable ship built or taken apart, a Create contraption.
 * <p>
 * The rule for a glyph at the edge: ink goes with the block it is on. A glyph all of whose ink rides keeps running (a
 * ship) or wakes again with the time it had left (a contraption). A line that crosses onto a block left behind is cut
 * at the edge; the spell it belonged to ends, and what is left of it on either side is read again, so a side that still
 * holds a whole glyph lights up and any other goes dark. Glyphs linked to one another are parted the same way. A
 * Windowway all of whose ink goes onto a ship, or off one, stays open and keeps its place in the network; on a
 * contraption, or cut, it shuts and is forgotten, and its ink opens a new one once on land.
 */
public final class GlyphCarry {
    private GlyphCarry() {}

    /** Ticks after the blocks are set down before their ink is read again: the blocks are all there by then. */
    private static final int READ_AFTER = 2;

    /** What a glyph read again takes up from the spell it was: {ticks left, ticks of rest left, ticks of burst used}. */
    private record Rest(int[] left, long until) {}

    private static final Map<ResourceKey<Level>, Map<Long, Rest>> RESUME = new HashMap<>();

    /**
     * Ticks a client needs to see blocks go onto a ship or off it. The news about ink would be drawn at once and the
     * ink would leave its blocks, or hang in the air where they are yet to come, so it is held back this long.
     */
    private static final int SEEN_AFTER = 2;

    /** News for clients held back (see {@link #SEEN_AFTER}); the server's own ink is already where it belongs. */
    private record News(long due, Runnable tell) {}

    private static final Map<ResourceKey<Level>, List<News>> NEWS = new HashMap<>();

    private static void tellLater(ServerLevel level, int ticks, Runnable tell) {
        NEWS.computeIfAbsent(level.dimension(), k -> new ArrayList<>()).add(new News(level.getGameTime() + ticks, tell));
    }

    static void tick(ServerLevel level) {
        List<News> all = NEWS.get(level.dimension());
        if (all == null || all.isEmpty()) return;
        long now = level.getGameTime();
        List<News> due = new ArrayList<>();
        all.removeIf(n -> n.due <= now && due.add(n));
        due.forEach(n -> n.tell.run());
    }

    /** Tells clients of ink set down, as it is by now: some of it may have been rubbed out or have changed since. */
    private static void tellSettled(ServerLevel level, Map<SurfacePlane, List<InkStroke>> added, Collection<ActiveSpell> spells) {
        GlyphLevelData data = GlyphLevelData.get(level);
        Map<Long, byte[]> wear = new HashMap<>();
        added.forEach((plane, strokes) -> {
            List<InkStroke> now = new ArrayList<>();
            for (InkStroke s : strokes) {
                InkStroke is = data.get(s.id());
                if (is == null) continue;
                now.add(is);
                byte[] w = data.wear(s.id());
                if (w != null) wear.put(s.id(), w);
            }
            GlyphService.sendAdded(level, null, plane, now);
        });
        GlyphService.sendWear(level, wear);
        for (ActiveSpell s : spells) if (!s.stopped()) GlyphService.tellLit(level, s);
        if (spells.stream().anyMatch(s -> WindowwayService.frameOf(s) != null)) WindowwayService.sync(level);
    }

    /** One line, or the part of one, that rides. */
    private static final class Piece {
        SurfacePlane plane;
        double[] uv;
        /** The stroke it comes from: its ink, author, width, and its state and colour. */
        InkStroke like;
        int version;
        byte[] wear;
        UUID key;
        /** Read again without a new cast's misfires and marks, as lit ink is when the world wakes. */
        boolean wake;
        /** Read again as ink just drawn. */
        boolean read;
        int[] left;
        /** The spell it belongs to, which rides along running. */
        ActiveSpell spell;
        /** The Windowway it is part of, one that is shut for now. */
        UUID window;
    }

    /** The ink taken off some blocks. */
    public static final class Lifted {
        private final List<Piece> pieces = new ArrayList<>();
        private final Set<ActiveSpell> spells = new HashSet<>();

        public boolean isEmpty() {
            return pieces.isEmpty();
        }

        /** Moves it, off the world: into the coordinates a contraption keeps its blocks in. */
        public Lifted moved(Turn turn) {
            for (Piece p : pieces) move(p, turn);
            return this;
        }

        /**
         * Draws it where {@code turn} puts it. {@code there} tells whether the block at a position is the one the ink
         * was on (a contraption may lose blocks on landing): ink on any other is gone. Null when all are.
         */
        public void settle(ServerLevel level, Turn turn, Predicate<BlockPos> there) {
            GlyphLevelData data = GlyphLevelData.get(level);
            Map<SurfacePlane, List<InkStroke>> added = new LinkedHashMap<>();
            Map<SurfacePlane, List<InkStroke>> wake = new LinkedHashMap<>(), read = new LinkedHashMap<>();
            Map<ActiveSpell, Set<Long>> of = new LinkedHashMap<>();
            Map<ActiveSpell, SurfacePlane> on = new HashMap<>();
            Map<UUID, Set<Long>> windows = new HashMap<>();
            for (Piece whole : pieces) {
                move(whole, turn);
                for (Piece p : there == null ? List.of(whole) : cut(whole, there)) {
                    InkStroke s = InkStroke.of(data.newId(), p.uv, p.like.ink(), p.like.author(), p.like.state(), p.like.color(), p.like.width());
                    data.add(p.plane, s);
                    data.setVersion(s.id(), p.version);
                    if (p.wear != null) data.setWear(s.id(), p.wear);
                    if (p.key != null) data.setKey(List.of(s.id()), p.key);
                    added.computeIfAbsent(p.plane, k -> new ArrayList<>()).add(s);
                    if (p.window != null) windows.computeIfAbsent(p.window, k -> new HashSet<>()).add(s.id());
                    if (p.spell != null) {
                        of.computeIfAbsent(p.spell, k -> new HashSet<>()).add(s.id());
                        on.put(p.spell, p.plane);
                    } else if (p.wake) {
                        wake.computeIfAbsent(p.plane, k -> new ArrayList<>()).add(s);
                        resume(level, s.id(), p.left);
                    } else if (s.state() == StrokeState.ACTIVE) {
                        GlyphService.relightLater(level, s.id());
                    } else if (p.read) {
                        read.computeIfAbsent(p.plane, k -> new ArrayList<>()).add(s);
                    }
                }
            }
            of.forEach((spell, ids) -> {
                spell.carried(level, turn, on.get(spell), ids);
                WindowwayService.carried(level, spell, turn);
            });
            windows.forEach((wid, ids) -> WindowwayService.inkCarried(level, wid, ids, turn));
            if (!added.isEmpty()) {
                // aboard, ink told of before the ship itself is not seen yet; ashore it would hang in the air
                List<ActiveSpell> spells = List.copyOf(of.keySet());
                if (Ships.onShip(level, turn.to())) tellSettled(level, added, spells);
                else tellLater(level, SEEN_AFTER, () -> tellSettled(level, added, spells));
            }
            wake.values().forEach(s -> GlyphService.rereadLater(level, s, READ_AFTER, true));
            read.values().forEach(s -> GlyphService.rereadLater(level, s, READ_AFTER, false));
            pieces.clear();
        }

        public ListTag save() {
            ListTag list = new ListTag();
            for (Piece p : pieces) {
                CompoundTag t = InkStroke.of(0, p.uv, p.like.ink(), p.like.author(), p.like.state(), p.like.color(), p.like.width()).save();
                t.put("plane", p.plane.save());
                t.putInt("v", p.version);
                if (p.wear != null) t.putByteArray("wear", p.wear);
                if (p.key != null) t.putUUID("key", p.key);
                if (p.wake) t.putBoolean("wake", true);
                if (p.read) t.putBoolean("read", true);
                if (p.left != null) t.putIntArray("left", p.left);
                list.add(t);
            }
            return list;
        }

        public static Lifted load(ListTag list) {
            Lifted out = new Lifted();
            for (Tag raw : list) {
                CompoundTag t = (CompoundTag) raw;
                Piece p = new Piece();
                p.like = InkStroke.load(t);
                if (p.like.size() == 0) continue;
                p.uv = p.like.absolute();
                p.plane = SurfacePlane.load(t.getCompound("plane"));
                p.version = t.getInt("v");
                byte[] w = t.getByteArray("wear");
                if (w.length == p.like.size()) p.wear = w;
                if (t.hasUUID("key")) p.key = t.getUUID("key");
                p.wake = t.getBoolean("wake");
                p.read = t.getBoolean("read");
                int[] left = t.getIntArray("left");
                if (left.length == 3) p.left = left;
                out.pieces.add(p);
            }
            return out;
        }
    }

    private static void move(Piece p, Turn turn) {
        SurfacePlane to = turn.plane(p.plane, p.plane.blockAt(p.uv[0], p.uv[1]));
        for (int i = 0; i + 1 < p.uv.length; i += 2) {
            Pt at = to.toUV(turn.place(p.plane.toWorld(p.uv[i], p.uv[i + 1], 0)));
            p.uv[i] = at.x();
            p.uv[i + 1] = at.y();
        }
        p.plane = to;
    }

    /** The parts of a line on blocks that are there; a line cut is read again with the rest of its glyph. */
    private static List<Piece> cut(Piece p, Predicate<BlockPos> there) {
        int n = p.uv.length / 2;
        boolean[] on = new boolean[n];
        boolean all = true;
        for (int i = 0; i < n; i++) all &= on[i] = there.test(p.plane.blockAt(p.uv[i * 2], p.uv[i * 2 + 1]));
        return all ? List.of(p) : runs(p, on, true);
    }

    /** The stretches of {@code p} whose points are all {@code want} in {@code on}. */
    private static List<Piece> runs(Piece p, boolean[] on, boolean want) {
        List<Piece> out = new ArrayList<>();
        int from = -1;
        for (int i = 0; i <= on.length; i++) {
            boolean in = i < on.length && on[i] == want;
            if (in && from < 0) from = i;
            if (in || from < 0) continue;
            // a single point is all that is left of a line: not worth keeping, unless it was a dot
            if (i - from >= 2 || on.length == 1) {
                Piece q = new Piece();
                q.plane = p.plane;
                q.uv = Arrays.copyOfRange(p.uv, from * 2, i * 2);
                q.like = p.like;
                q.version = p.version;
                q.wear = p.wear == null ? null : Arrays.copyOfRange(p.wear, from, i);
                q.key = p.key;
                q.wake = p.wake;
                q.read = p.read;
                q.left = p.left;
                q.spell = p.spell;
                out.add(q);
            }
            from = -1;
        }
        return out;
    }

    /**
     * Takes the ink off {@code blocks}, which are about to be moved but still stand. Spells that cannot ride end now,
     * while the blocks they hold can still be put back. With {@code running}, a spell all of whose ink rides goes along
     * as it is; without, it ends too and is taken up again from its ink. {@code ship}: the blocks go onto a ship or off one.
     */
    public static Lifted lift(ServerLevel level, Set<BlockPos> blocks, boolean running, boolean ship) {
        Lifted out = new Lifted();
        AppleShows.blocksGone(level, blocks);
        shutWindows(level, blocks);
        GlyphLevelData data = GlyphLevelData.get(level);
        if (blocks.isEmpty() || data.ids().isEmpty()) return out;

        // in the order it was drawn, which a glyph's reading may lean on
        Map<Long, boolean[]> riding = riding(data, blocks);
        Set<Long> parted = new HashSet<>();
        riding.forEach((id, on) -> {
            for (boolean b : on) if (!b) parted.add(id);
        });

        Set<ActiveSpell> carried = new HashSet<>(), ended = new HashSet<>();
        for (ActiveSpell s : GlyphService.activeSpells(level)) {
            if (s.plane == null || s.handheld || s.strokes.isEmpty()) continue;
            boolean any = false, all = true;
            for (long id : s.strokes) {
                if (data.get(id) == null) continue;
                boolean rides = riding.containsKey(id);
                any |= rides;
                all &= rides && !parted.contains(id);
            }
            boolean window = s.program.centerSign() == SignType.WINDOW;
            if (!any && !(window && WindowwayService.hollows(s, blocks))) continue;
            if (running && all && (!window || ship && WindowwayService.rides(s, blocks)) && s.ridesWith(blocks)) carried.add(s);
            else ended.add(s);
        }
        Set<Long> brokenChains = new HashSet<>();
        for (ActiveSpell s : GlyphService.activeSpells(level)) if (s.chain != 0 && !carried.contains(s)) brokenChains.add(s.chain);
        for (ActiveSpell s : GlyphService.activeSpells(level)) {
            if (s.chain == 0 || !brokenChains.contains(s.chain)) continue;
            // only a chain some of whose glyphs ride is parted
            if (carried.contains(s) || ended.contains(s) || touches(s.chain, carried, ended)) ended.add(s);
        }
        carried.removeAll(ended);

        Map<Long, int[]> woken = new HashMap<>();
        for (ActiveSpell s : ended) {
            int[] left = s.left();
            boolean any = s.strokes.stream().anyMatch(riding::containsKey);
            for (long id : s.strokes) if (data.get(id) != null) woken.put(id, left);
            GlyphService.stopSpell(level, s, false, any ? WindowwayService.Reason.ERASED : WindowwayService.Reason.RECAST);
        }
        Map<Long, ActiveSpell> spellOf = new HashMap<>();
        for (ActiveSpell s : carried) {
            s.lift(level, blocks);
            WindowwayService.lift(level, s);
            for (long id : s.strokes) spellOf.put(id, s);
            out.spells.add(s);
        }

        boolean pending = GlyphService.readsPending();
        Map<SurfacePlane, List<InkStroke>> stay = new LinkedHashMap<>(), wake = new LinkedHashMap<>(), read = new LinkedHashMap<>();
        Map<Long, byte[]> stayWear = new HashMap<>();
        for (Map.Entry<Long, boolean[]> e : riding.entrySet()) {
            long id = e.getKey();
            InkStroke s = data.get(id);
            SurfacePlane plane = data.planeOf(id);
            Piece p = new Piece();
            if (running && ship && !parted.contains(id) && !woken.containsKey(id)) {
                if (!spellOf.containsKey(id)) p.window = WindowwayService.windowOf(level, id);
            } else WindowwayService.inkTaken(level, id);
            p.plane = plane;
            p.uv = s.absolute();
            p.like = s;
            p.version = data.version(id);
            byte[] w = data.wear(id);
            p.wear = w != null && w.length == s.size() ? w.clone() : null;
            p.key = data.keyOf(List.of(id));
            p.spell = spellOf.get(id);
            p.wake = woken.containsKey(id);
            p.left = woken.get(id);
            // ink whose reading was still to come, or that a cut leaves another drawing
            p.read = s.state() == StrokeState.IDLE && !p.wake && (parted.contains(id) || pending || GlyphService.toReread(level, id));
            boolean[] on = e.getValue();
            if (!parted.contains(id)) {
                out.pieces.add(p);
                continue;
            }
            out.pieces.addAll(runs(p, on, true));
            for (Piece q : runs(p, on, false)) {
                InkStroke left = InkStroke.of(data.newId(), q.uv, s.ink(), s.author(), s.state(), s.color(), s.width());
                data.add(plane, left);
                data.setVersion(left.id(), q.version);
                if (q.key != null) data.setKey(List.of(left.id()), q.key);
                if (q.wear != null) {
                    data.setWear(left.id(), q.wear);
                    stayWear.put(left.id(), q.wear);
                }
                stay.computeIfAbsent(plane, k -> new ArrayList<>()).add(left);
                if (q.wake) {
                    wake.computeIfAbsent(plane, k -> new ArrayList<>()).add(left);
                    resume(level, left.id(), q.left);
                } else if (left.state() == StrokeState.ACTIVE) GlyphService.relightLater(level, left.id());
                else if (q.read) read.computeIfAbsent(plane, k -> new ArrayList<>()).add(left);
            }
        }
        // what an ended spell keeps on blocks that stay
        for (Map.Entry<Long, int[]> e : woken.entrySet()) {
            if (riding.containsKey(e.getKey())) continue;
            wake.computeIfAbsent(data.planeOf(e.getKey()), k -> new ArrayList<>()).add(data.get(e.getKey()));
            resume(level, e.getKey(), e.getValue());
        }
        stay.forEach((plane, strokes) -> GlyphService.sendAdded(level, null, plane, strokes));
        GlyphService.sendWear(level, stayWear);
        // not GlyphService#removeStrokes: that reads every spell it touches again, and these are looked after here
        for (long id : riding.keySet()) data.remove(id);
        long[] gone = riding.keySet().stream().mapToLong(Long::longValue).toArray();
        if (gone.length > 0) {
            // (a contraption shows no ink on the way: off it comes at once)
            if (!ship) GlyphService.sendRemoved(level, gone);
            else tellLater(level, SEEN_AFTER, () -> GlyphService.sendRemoved(level, gone));
        }
        wake.values().forEach(s -> GlyphService.rereadLater(level, s, READ_AFTER, true));
        read.values().forEach(s -> GlyphService.rereadLater(level, s, READ_AFTER, false));
        return out;
    }

    /**
     * Puts back the wall of windows with no ink of their own (cast from a page or an arrow) that hollow {@code blocks},
     * and any hollow a window left there: whoever moves the blocks must find the wall itself, or it is lost.
     */
    private static void shutWindows(ServerLevel level, Set<BlockPos> blocks) {
        for (ActiveSpell s : GlyphService.activeSpells(level))
            if (s.strokes.isEmpty() && WindowwayService.hollows(s, blocks)) GlyphService.stopSpell(level, s, false, WindowwayService.Reason.ERASED);
        WindowwayService.healStray(level, blocks);
    }

    private static boolean touches(long chain, Collection<ActiveSpell> a, Collection<ActiveSpell> b) {
        return a.stream().anyMatch(s -> s.chain == chain) || b.stream().anyMatch(s -> s.chain == chain);
    }

    /** For each line with ink on {@code blocks}, which of its points are. */
    private static Map<Long, boolean[]> riding(GlyphLevelData data, Set<BlockPos> blocks) {
        int[] min = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, max = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (BlockPos p : blocks) for (Direction.Axis a : Direction.Axis.VALUES) {
            min[a.ordinal()] = Math.min(min[a.ordinal()], p.get(a));
            max[a.ordinal()] = Math.max(max[a.ordinal()], p.get(a));
        }
        Map<Long, boolean[]> out = new TreeMap<>();
        for (long id : data.ids()) {
            SurfacePlane plane = data.planeOf(id);
            int across = plane.face().getAxis().ordinal();
            if (plane.layer() < min[across] || plane.layer() > max[across]) continue;
            InkStroke s = data.get(id);
            // most ink of a world is nowhere near: told by its box, before any of its points is looked up
            Pt a = plane.toUV(new Vec3(min[0], min[1], min[2])), b = plane.toUV(new Vec3(max[0] + 1, max[1] + 1, max[2] + 1));
            if (!s.touchesSquare(Math.min(a.x(), b.x()), Math.min(a.y(), b.y()), Math.max(a.x(), b.x()), Math.max(a.y(), b.y()))) continue;
            boolean[] on = null;
            for (int i = 0; i < s.size(); i++) {
                BlockPos at = plane.blockAt(s.u(i), s.v(i));
                if (!blocks.contains(at)) continue;
                if (on == null) on = new boolean[s.size()];
                on[i] = true;
            }
            if (on != null) out.put(id, on);
        }
        return out;
    }

    private static void resume(ServerLevel level, long id, int[] left) {
        if (left == null) return;
        long now = level.getGameTime();
        Map<Long, Rest> m = RESUME.computeIfAbsent(level.dimension(), k -> new HashMap<>());
        m.values().removeIf(r -> r.until < now);
        m.put(id, new Rest(left, now + 200));
    }

    /** A glyph was read again and cast: it takes up where the spell it was left off. */
    static void resumed(ServerLevel level, ActiveSpell spell) {
        Map<Long, Rest> m = RESUME.get(level.dimension());
        if (m == null || m.isEmpty()) return;
        int[] left = null;
        for (long id : spell.strokes) {
            Rest r = m.remove(id);
            if (r != null) left = r.left;
        }
        if (left != null) spell.takeUp(left);
    }

    static void clearLevel(ResourceKey<Level> dim) {
        NEWS.remove(dim);
        RESUME.remove(dim);
    }
}
