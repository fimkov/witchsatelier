package com.fimkov.witchsatelier.windowway;

import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.world.labyrinth.Labyrinths;
import com.fimkov.witchsatelier.world.labyrinth.MistWindows;
import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.advancement.MagicTrigger;
import com.fimkov.witchsatelier.compat.Ships;
import com.fimkov.witchsatelier.glyph.Turn;
import com.fimkov.witchsatelier.glyph.storage.GlyphLevelData;
import com.fimkov.witchsatelier.glyph.surface.InkStroke;
import com.fimkov.witchsatelier.glyph.surface.StrokeState;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.network.Payloads;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.spell.ActiveSpell;
import com.fimkov.witchsatelier.spell.SpellProgram;
import com.fimkov.witchsatelier.windowway.WindowwayNetwork.Role;
import com.fimkov.witchsatelier.windowway.WindowwayNetwork.Station;
import com.fimkov.witchsatelier.platform.Events;
import com.fimkov.witchsatelier.platform.event.SetupEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Windowways: a Window drawn on a wall opens onto another. A plain Window joins the next plain Window its witch draws,
 * as it always has. A Window named by signs around it joins the network (see {@link WindowwayNetwork}): it opens onto
 * its mark's Sill, wherever and in whatever dimension that is, and a page held up before it turns it, for a little
 * while, toward the Sill of the mark drawn on the page.
 */
public final class WindowwayService {
    private WindowwayService() {}

    /**
     * Why a window is closing. Only ink that is gone makes the network forget the window; a window that is only being
     * read again, its ink untouched ({@code RECAST}), keeps its place, its name and its id.
     */
    public enum Reason { ERASED, PAUSED, SHUTDOWN, RECAST }

    private enum Kind {
        /** No mark: pairs with its witch's next plain window, as Windowways always have. */
        BARE,
        /** Marked and drawn in ink: a lasting place in the network. */
        STATION,
        /** Marked but cast from a page: it only ever visits. */
        PAGE,
        /** Marked, but its witch or the world keeps too many windows already: a quiet rim. */
        INERT
    }

    /** Passed as the expected link when the caller does not know which way the window looked. */
    public static final long ANY_LINK = Long.MIN_VALUE;

    /** Set in the frame id of every window that does not last: plain ones and those cast from pages. */
    public static final long TRANSIENT = 1L << 62;

    public static final int RETUNE_EVERY = 5, SETTLE_TICKS = 10, HOLD_AFTER_CROSS = 60, HOLD_AFTER_LEAVE = 10, BACK_LINK_TICKS = 200;
    public static final double TUNE_NEAR = 0.3, TUNE_FAR = 4, SEEN_RANGE = 6, SEAMLESS = 96, FAR = 1000;
    public static final int SEEN_TICKS = 40;

    public static final TagKey<EntityType<?>> BLOCKED = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "windowway_blocked"));

    /** Registered on the main thread during common setup; read as on when not yet there. */
    public static GameRules.Key<GameRules.BooleanValue> acrossDimensions, discovery;

    public static void register() {
        Events.on(SetupEvent.Common.class, e -> e.enqueueWork(() -> {
            if (acrossDimensions == null) acrossDimensions = GameRules.register("witchsatelierWindowwaysAcrossDimensions",
                    GameRules.Category.MISC, GameRules.BooleanValue.create(true));
            if (discovery == null) discovery = GameRules.register("witchsatelierWindowwayDiscovery",
                    GameRules.Category.MISC, GameRules.BooleanValue.create(true));
        }));
    }

    private static boolean rule(MinecraftServer server, GameRules.Key<GameRules.BooleanValue> key) {
        return key == null || server.getGameRules().getBoolean(key);
    }

    private static final class Open {
        final ActiveSpell spell;
        final ServerLevel level;
        final Kind kind;
        final UUID owner;
        final UUID wid;
        final String mark;
        /** Where the window is seen; in a ship's wall that is where the ship was when last looked at ({@link #see}). */
        PortalFrame frame;
        /** In the wall of a ship that is not loaded: it is not to be found until the ship is. */
        boolean away;
        /** When the wall is hollowed again after it was carried off, or -1. */
        long hollowAt = -1;
        final Set<BlockPos> gaps = new HashSet<>();

        long standing = -1;
        long linkedAt = Long.MIN_VALUE / 4;
        /** When a witch last went through; things carried across do not count, or a stream of them would hold a window forever. */
        long lastCross = Long.MIN_VALUE / 4;
        /** True while the window is first opening: where it looks then is no turn, and no one waits for it to settle. */
        boolean opening = true;

        UUID tuner;
        String tunedMark;
        long tunedTo = -1, tunerLeftAt = -1;

        long backTo = -1, backUntil;

        final Map<UUID, Integer> near = new HashMap<>();
        UUID refusedWho;
        String refusedMark;
        long refusedAt = Long.MIN_VALUE / 4;

        Open(ActiveSpell spell, ServerLevel level, Kind kind, UUID wid, PortalFrame frame) {
            this.spell = spell;
            this.level = level;
            this.kind = kind;
            this.owner = spell.caster;
            this.wid = wid;
            this.mark = spell.windowMark == null ? "" : spell.windowMark;
            this.frame = frame;
        }

        boolean marked() {
            return kind == Kind.STATION || kind == Kind.PAGE;
        }

        /** Its frame as it is at this moment: a ship moves at the start of every tick of its level. */
        PortalFrame see() {
            if (frame.aboard() || Ships.frames != null) {
                PortalFrame now = Ships.seen(level, frame, 1f);
                away = now == frame && frame.aboard();
                frame = now;
            }
            return frame;
        }
    }

    /** Where a link leads: a window that is open now, or a Sill known to the network that is not lit at the moment. */
    public record Dest(ServerLevel level, PortalFrame frame, Station station, boolean live) {}

    private record Back(long to, long until) {}

    private static final Map<ResourceKey<Level>, Map<Long, Open>> OPEN = new HashMap<>();
    private static final Map<Long, Open> BY_SPELL = new HashMap<>();
    private static final Map<Long, Back> PENDING_BACK = new HashMap<>();
    /** Windows whose look changed since their dimension was last told, by dimension. */
    private static final Map<ResourceKey<Level>, Set<Long>> MOVED = new HashMap<>();
    /** Players too far off to be told of a turn as it happened; they hear the whole of their dimension a little later. */
    private static final Set<UUID> OWED = new HashSet<>();
    /** When someone last went through a window; a refusal is no crossing and sets none, so it never lets her by. */
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();
    /** The window someone last went through, so word of that crossing coming from her client after it is known for it. */
    private static final Map<UUID, Long> THROUGH = new HashMap<>();
    /**
     * Crossings the server saw a player make before her client's word of them came, which wait a moment for it: her
     * client most likely stepped her through already, and the server then only follows her there instead of telling
     * her client where she is a round trip later.
     */
    private static final Map<UUID, Awaited> AWAITED = new HashMap<>();
    /** Where a player's (or a ridden mount's) middle was when a window last saw her, and when that was. */
    private static final Map<UUID, Vec3> LAST = new HashMap<>();
    private static final Map<UUID, Long> LAST_AT = new HashMap<>();
    /** Where each player near a window stood at the end of the last tick, kept for this tick however many windows she is near. */
    private static final Map<UUID, Vec3> STEP = new HashMap<>();

    private static Map<Long, Open> of(ServerLevel level) {
        return OPEN.computeIfAbsent(level.dimension(), k -> new LinkedHashMap<>());
    }

    private static Open find(long frameId) {
        for (Map<Long, Open> m : OPEN.values()) {
            Open o = m.get(frameId);
            if (o != null) return o;
        }
        return null;
    }

    public static List<PortalFrame> frames(ServerLevel level) {
        List<PortalFrame> out = new ArrayList<>();
        for (Open o : of(level).values()) out.add(o.see());
        return out;
    }

    public static PortalFrame frame(ServerLevel level, long id) {
        Open o = of(level).get(id);
        return o == null ? null : o.see();
    }

    /** As {@link #frame}, with what players are told of it besides: its colour, and whether it is {@link #SHUT}. */
    public static PortalFrame shown(ServerLevel level, long id) {
        Open o = of(level).get(id);
        if (o == null) return null;
        o.see();
        return look(level.getServer(), o);
    }

    /** The frame of the window a glyph opened, or null while it is shut. */
    public static PortalFrame frameOf(ActiveSpell spell) {
        Open o = BY_SPELL.get(spell.id);
        return o == null ? null : o.see();
    }

    /** The network entry of the window a glyph opened, or null for a plain, paged or quiet window. */
    public static Station stationOf(ServerLevel level, ActiveSpell spell) {
        Open o = BY_SPELL.get(spell.id);
        return o == null || o.wid == null ? null : WindowwayNetwork.get(level.getServer()).station(o.wid);
    }

    /** Whether the window a glyph opened is held toward another Sill by a page. */
    public static boolean tuned(ActiveSpell spell) {
        Open o = BY_SPELL.get(spell.id);
        return o != null && o.tuner != null;
    }

    private static Vec3 upFor(ServerLevel level, ActiveSpell spell, Vec3 center, Vec3 n) {
        if (Math.abs(n.y) < 0.5) return new Vec3(0, 1, 0);
        Player p = spell.caster == null ? null : level.getPlayerByUUID(spell.caster);
        Vec3 look = p == null ? new Vec3(0, 0, -1) : p.getLookAngle();
        var aboard = Ships.toPlot(level, BlockPos.containing(center.subtract(n.scale(0.3))), 1f, true);
        if (aboard != null) look = aboard.apply(look);
        Direction d = Direction.getNearest(look.x, 0, look.z);
        return new Vec3(d.getStepX(), 0, d.getStepZ());
    }

    public static void open(ServerLevel level, ActiveSpell spell) {
        if (spell.plane == null || BY_SPELL.containsKey(spell.id)) return;
        SurfacePlane plane = spell.plane;
        Vec3 n = plane.normal();
        Vec3 center = spell.program.origin().subtract(n.scale(0.05));
        double radius = spell.program.radius();
        String mark = spell.windowMark == null ? "" : spell.windowMark;
        long passing = spell.id | TRANSIENT;
        // a window waking with the world (lit ink read again, untouched since) is the window the network knows by its
        // ink, whatever the reader makes of its signs now: a reader that changed with an update, or reads the strokes in
        // another order, would otherwise forget it and enter it anew, and its mark's Sill and Kin would go to whichever
        // of its windows woke first
        if (spell.quiet && !spell.fromPage && !spell.strokes.isEmpty()) {
            Station known = WindowwayNetwork.get(level.getServer()).station(GlyphLevelData.get(level).windowIdOf(spell.strokes));
            if (known != null && !known.mark().equals(mark) && known.dim().equals(level.dimension()) && find(known.frameId()) == null) {
                mark = known.mark();
                spell.windowMark = mark;
            }
        }

        if (mark.isEmpty()) {
            Open me = new Open(spell, level, Kind.BARE, null, PortalFrame.of(passing, center, upFor(level, spell, center, n), n, radius, -1));
            put(me);
            pair(level, me);
            me.opening = false;
            sync(level);
            return;
        }
        MinecraftServer server = level.getServer();
        if (spell.fromPage || spell.strokes.isEmpty()) {
            Open me = new Open(spell, level, Kind.PAGE, null, PortalFrame.of(passing, center, upFor(level, spell, center, n), n, radius, -1));
            put(me);
            relink(server, mark);
            me.opening = false;
            sync(level);
            return;
        }

        WindowwayNetwork net = WindowwayNetwork.get(server);
        GlyphLevelData data = GlyphLevelData.get(level);
        prune(server, mark);
        UUID wid = data.windowIdOf(spell.strokes);
        Station st = net.station(wid);
        if (st != null && (!st.mark().equals(mark) || !st.dim().equals(level.dimension()) || find(st.frameId()) != null)) {
            if (find(st.frameId()) == null) {
                net.forget(st.wid());
                relink(server, st.mark());
            }
            st = null;
            wid = null;
        }
        boolean blood = spell.drawnInBlood(level), gated = spell.program.has(SpellProgram.TREAD);
        Vec3 up;
        if (st != null) {
            up = st.up();
            st = net.update(st.wid(), spell.strokes, center, n, radius, blood, gated);
        } else {
            up = upFor(level, spell, center, n);
            UUID fresh = wid != null && net.station(wid) == null ? wid : UUID.randomUUID();
            st = net.seal(fresh, level.dimension(), spell.strokes, center, up, n, radius, spell.caster, mark, blood, gated);
        }
        if (st == null) {
            put(new Open(spell, level, Kind.INERT, null, PortalFrame.of(passing, center, up, n, radius, -1)));
            sync(level);
            return;
        }
        data.setWindowId(spell.strokes, st.wid());
        Open me = new Open(spell, level, Kind.STATION, st.wid(), PortalFrame.of(st.frameId(), center, up, n, radius, -1));
        put(me);
        Back back = PENDING_BACK.remove(me.frame.id());
        if (back != null && level.getGameTime() < back.until()) {
            me.backTo = back.to();
            me.backUntil = back.until();
        }
        relink(server, mark);
        me.opening = false;
        sync(level);
    }

    private static void put(Open o) {
        o.see();
        of(o.level).put(o.frame.id(), o);
        BY_SPELL.put(o.spell.id, o);
    }

    /** Called when the ink of a lit window changes without changing what it is, so the network keeps up with its strokes. */
    public static void restrung(ServerLevel level, ActiveSpell spell) {
        Open o = BY_SPELL.get(spell.id);
        if (o == null || o.kind != Kind.STATION) return;
        WindowwayNetwork net = WindowwayNetwork.get(level.getServer());
        Station st = net.station(o.wid);
        if (st == null || st.strokes().equals(spell.strokes)) return;
        // ink traced over in blood makes a window private, and plain ink added to a blood one makes it public again
        boolean blood = spell.drawnInBlood(level);
        net.update(o.wid, spell.strokes, st.center(), st.n(), st.radius(), blood, st.gated());
        GlyphLevelData.get(level).setWindowId(spell.strokes, o.wid);
        if (blood != st.blood()) sync(level);
    }

    /** Whether a window can go along open when {@code blocks}, which hold all its ink, go onto a ship or off one. */
    public static boolean rides(ActiveSpell spell, Set<BlockPos> blocks) {
        Open o = BY_SPELL.get(spell.id);
        return o != null && blocks.containsAll(o.gaps);
    }

    /** The wall of an open window is about to be carried off, and must be whole for it. */
    public static void lift(ServerLevel level, ActiveSpell spell) {
        Open o = BY_SPELL.get(spell.id);
        if (o == null) return;
        closeGaps(level, o);
        o.hollowAt = -1;
    }

    /** How long after its wall was set down a window hollows it again: nothing of a ship may change while it is taken apart. */
    private static final int HOLLOW_AFTER = 2;

    /** It was set down: the window is open where it is now, looking where it looked. */
    public static void carried(ServerLevel level, ActiveSpell spell, Turn turn) {
        Open o = BY_SPELL.get(spell.id);
        if (o == null) return;
        PortalFrame was = o.frame.kept();
        o.frame = PortalFrame.of(was.id(), turn.place(was.center()), turn.turn(was.v()), turn.turn(was.n()), was.radius(), was.link());
        o.see();
        o.hollowAt = o.frame.link() < 0 ? -1 : level.getGameTime() + HOLLOW_AFTER;
        if (o.wid == null) return;
        WindowwayNetwork.get(level.getServer()).move(o.wid, spell.strokes, o.frame);
        GlyphLevelData.get(level).setWindowId(spell.strokes, o.wid);
    }

    /** Ink of a window that is shut for now was carried along with a ship: the network knows it by its new strokes. */
    public static void inkCarried(ServerLevel level, UUID wid, Set<Long> strokes, Turn turn) {
        WindowwayNetwork net = WindowwayNetwork.get(level.getServer());
        Station st = net.station(wid);
        if (st == null) return;
        net.move(wid, strokes, Ships.seen(level, PortalFrame.of(st.frameId(), turn.place(st.center()), turn.turn(st.up()), turn.turn(st.n()), st.radius(), -1), 1f));
        GlyphLevelData.get(level).setWindowId(strokes, wid);
    }

    /** The lasting name of the window {@code stroke} is part of, when the network knows it. */
    public static UUID windowOf(ServerLevel level, long stroke) {
        UUID wid = GlyphLevelData.get(level).windowIdOf(List.of(stroke));
        return WindowwayNetwork.get(level.getServer()).station(wid) == null ? null : wid;
    }

    private static void pair(ServerLevel level, Open me) {
        Open partner = null;
        for (Open other : of(level).values()) {
            if (other != me && other.kind == Kind.BARE && other.frame.link() < 0 && Objects.equals(other.owner, me.owner)) partner = other;
        }
        if (partner != null) link(level, me, partner);
    }

    private static void link(ServerLevel level, Open a, Open b) {
        a.frame = a.frame.withLink(b.frame.id());
        b.frame = b.frame.withLink(a.frame.id());
        openGaps(level, a);
        openGaps(level, b);
        for (Open o : List.of(a, b)) {
            Vec3 c = o.frame.center();
            level.playSound(null, c.x, c.y, c.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.2f, 0.5f);
            level.playSound(null, c.x, c.y, c.z, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.4f, 1.8f);
        }
    }

    /** Whether the window a glyph opened hollows any of {@code blocks}. */
    public static boolean hollows(ActiveSpell spell, Set<BlockPos> blocks) {
        Open o = BY_SPELL.get(spell.id);
        if (o != null) for (BlockPos p : o.gaps) if (blocks.contains(p)) return true;
        return false;
    }

    /** Puts back the wall in any of {@code blocks} hollowed by a window that is gone (it would do so itself within a second). */
    public static void healStray(ServerLevel level, Set<BlockPos> blocks) {
        for (BlockPos p : blocks)
            if (level.getBlockState(p).is(ModBlocks.WINDOWWAY_GAP.get()) && !ownsGap(level, p) && level.getBlockEntity(p) instanceof WindowwayGapBlockEntity be)
                level.setBlock(p, be.original(), 2 | 16);
    }

    /**
     * Ink that is being carried off with its blocks: a window the network still knows by it (shut, waiting for its
     * chunk to wake) is forgotten, for it is not there any more.
     */
    public static void inkTaken(ServerLevel level, long stroke) {
        UUID wid = GlyphLevelData.get(level).windowIdOf(List.of(stroke));
        if (wid == null) return;
        WindowwayNetwork net = WindowwayNetwork.get(level.getServer());
        Station st = net.station(wid);
        if (st == null) return;
        net.forget(wid);
        relink(level.getServer(), st.mark());
        sync(level);
    }

    public static void close(ServerLevel level, long spellId, Reason reason) {
        Open me = BY_SPELL.remove(spellId);
        if (me == null) return;
        of(me.level).remove(me.frame.id());
        closeGaps(me.level, me);
        if (me.kind == Kind.BARE) {
            Open partner = me.frame.link() >= 0 ? of(me.level).get(me.frame.link()) : null;
            if (partner != null && partner.kind == Kind.BARE) {
                partner.frame = partner.frame.withLink(-1);
                closeGaps(me.level, partner);
                pair(me.level, partner);
            }
        } else {
            MinecraftServer server = me.level.getServer();
            if (me.kind == Kind.STATION && reason == Reason.ERASED) {
                WindowwayNetwork.get(server).forget(me.wid);
                GlyphLevelData.get(me.level).setWindowId(me.spell.strokes, null);
                PENDING_BACK.remove(me.frame.id());
            }
            relink(server, me.mark);
        }
        sync(me.level);
    }

    /**
     * Brings every open window bearing a mark up to date with the network, and lets go of every window that was
     * looking at a place that is gone.
     */
    private static void relink(MinecraftServer server, String mark) {
        for (Map<Long, Open> m : OPEN.values()) {
            for (Open o : List.copyOf(m.values())) {
                if (!o.marked()) continue;
                if (o.mark.equals(mark)) o.standing = standingOf(server, o);
                if (o.tuner != null && dest(server, o.tunedTo) == null) untune(o);
                if (o.backTo >= 0 && dest(server, o.backTo) == null) o.backTo = -1;
                refresh(o);
            }
        }
    }

    private static long standingOf(MinecraftServer server, Open o) {
        WindowwayNetwork net = WindowwayNetwork.get(server);
        Station sill = net.sill(o.mark);
        if (o.kind == Kind.PAGE) return sill == null || !answers(server, sill, o.owner) ? -1 : sill.frameId();
        Station me = net.station(o.wid);
        if (me == null) return -1;
        if (me.role() == Role.SILL) {
            Station kin = net.kin(o.mark);
            return kin == null ? -1 : kin.frameId();
        }
        if (sill == null) return -1;
        // drawing another witch's mark is not finding her Sill: a stranger's window opens onto it only once she has
        if (me.role() == Role.VISITOR && !sill.owner().equals(me.owner()) && !answers(server, sill, me.owner())) return -1;
        return sill.frameId();
    }

    /**
     * A witch has found a window, by standing by it or coming out of it. Her pages answer to it from then on, and so
     * do the windows she drew bearing its mark.
     */
    public static void discover(MinecraftServer server, UUID who, UUID wid) {
        WindowwayNetwork net = WindowwayNetwork.get(server);
        if (who == null || wid == null || net.knows(who, wid)) return;
        net.discover(who, wid);
        Station st = net.station(wid);
        if (st != null) relink(server, st.mark());
    }

    /** Whether a Sill answers a witch's page: her own always do, others once she has stood by them or come through. */
    private static boolean answers(MinecraftServer server, Station sill, UUID who) {
        if (who != null && sill.owner().equals(who)) return true;
        if (!rule(server, discovery)) return true;
        return who != null && WindowwayNetwork.get(server).knows(who, sill.wid());
    }

    private static long target(Open o) {
        if (o.kind == Kind.INERT) return -1;
        if (o.tuner != null) return o.tunedTo;
        if (o.backTo >= 0) return o.backTo;
        return o.standing;
    }

    private static void refresh(Open o) {
        if (o.backTo >= 0 && o.level.getGameTime() >= o.backUntil) o.backTo = -1;
        long want = target(o);
        if (want != o.frame.link()) setLink(o, want);
    }

    /** Every change of where a marked window looks goes through here; it starts the settling time. */
    private static void setLink(Open o, long link) {
        boolean was = o.frame.link() >= 0;
        o.frame = o.frame.withLink(link);
        // a window opening onto its place has not turned: no one has seen it look anywhere else
        o.linkedAt = o.opening ? o.level.getGameTime() - SETTLE_TICKS : o.level.getGameTime();
        if (link < 0) closeGaps(o.level, o);
        else if (o.gaps.isEmpty() && o.hollowAt < 0) openGaps(o.level, o);
        Vec3 c = o.frame.center();
        if (link >= 0) o.level.playSound(null, c.x, c.y, c.z, ModSounds.WINDOWWAY_TUNE.get(), SoundSource.BLOCKS, was ? 0.8f : 1f, was ? 1.1f : 0.9f);
        MOVED.computeIfAbsent(o.level.dimension(), k -> new java.util.LinkedHashSet<>()).add(o.frame.id());
    }

    private static void untune(Open o) {
        o.tuner = null;
        o.tunedMark = null;
        o.tunedTo = -1;
        o.tunerLeftAt = -1;
    }

    public static boolean ownsGap(ServerLevel level, BlockPos pos) {
        for (Open o : of(level).values()) if (o.gaps.contains(pos)) return true;
        return false;
    }

    private static boolean hollowing;

    /**
     * Whether a block of wall is being stood in for by a window's gap just now. The block is not told it is being
     * removed then (see {@code LevelChunkHollowMixin}): the window only hollows it for a while, and a block that pulls
     * down its fellows when one of them goes, as Twilight Forest's giant blocks do, would take the rest of the wall.
     */
    public static boolean hollowing() {
        return hollowing;
    }

    private static void openGaps(ServerLevel level, Open o) {
        PortalFrame f = o.frame.kept();
        BlockPos c = BlockPos.containing(f.center().subtract(f.n().scale(0.5)));
        int R = (int) Math.ceil(f.radius()) + 1;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-R, -R, -R), c.offset(R, R, R))) {
            if (!f.opens(Vec3.atCenterOf(p).add(f.n().scale(0.5)))) continue;
            BlockState st = level.getBlockState(p);
            // a hole of its own from before, saved with a ship that was not there to have its wall put back
            if (f != o.frame && st == WindowwayGapBlock.facing(f.n()) && !ownsGap(level, p)) {
                o.gaps.add(p.immutable());
                continue;
            }
            if (st.isAir() || st.is(ModBlocks.WINDOWWAY_GAP.get()) || st.hasBlockEntity() || st.getDestroySpeed(level, p) < 0) continue;
            if (!gapAllowed(level, p, o.spell.caster)) continue;
            BlockPos at = p.immutable();
            hollowing = true;
            try {
                level.setBlock(at, WindowwayGapBlock.facing(f.n()), 2 | 16);
            } finally {
                hollowing = false;
            }
            if (level.getBlockEntity(at) instanceof WindowwayGapBlockEntity be) {
                be.setOriginal(st);
                level.sendBlockUpdated(at, st, level.getBlockState(at), 2);
            }
            o.gaps.add(at);
        }
    }

    /**
     * Whether a window of {@code caster} may hollow the wall block at {@code pos}. With the author here, claim mods are
     * asked through a place event (the gap is set in the wall's place). Not a break event: this mod's own break
     * listener would take that for a real break and wipe the window's ink on that block. An author who is away is let through: the gap only lies under the window's own
     * ink, which the claim mods were asked about when it was drawn (see {@link GlyphService#handleDraw}), and it puts
     * the wall back by itself. Refusing would shut every station window whose author is offline.
     */
    private static boolean gapAllowed(ServerLevel level, BlockPos pos, UUID caster) {
        if (caster == null || level.getPlayerByUUID(caster) == null) return true;
        return com.fimkov.witchsatelier.spell.Earthworks.mayChange(level, pos, caster, false);
    }

    private static void closeGaps(ServerLevel level, Open o) {
        if (!o.gaps.isEmpty()) o.see();
        // of a ship that is gone no block may be touched: it is hollow still when it comes back, and heals itself then
        if (!o.away) for (BlockPos p : o.gaps) {
            if (level.getBlockEntity(p) instanceof WindowwayGapBlockEntity be) {
                BlockState back = be.original();
                level.setBlock(p, back, 2 | 16);
            }
        }
        o.gaps.clear();
    }

    /**
     * Every open window that looks out at {@code pos} in {@code level}: its far window there is joined back to it, not
     * shut, and neither end drawn in blood (a private window keeps its sounds too), with {@code pos} in front of that
     * far window and within {@code reach} of it. Hands on the window and the far window it looks out of.
     */
    /** What {@link #lookingAt} hands on: the near window, the level it stands in, and the far window it looks out of. */
    interface Looking {
        void accept(ServerLevel nearLevel, PortalFrame near, PortalFrame far);
    }

    static void lookingAt(ServerLevel level, Vec3 pos, double reach, Looking each) {
        MinecraftServer server = level.getServer();
        for (Map<Long, Open> m : OPEN.values()) {
            for (Open o : m.values()) {
                PortalFrame f = o.frame;
                if (f == null || o.away || f.link() < 0 || f.has(PortalFrame.SHUT)) continue;
                Dest d = dest(server, f.link());
                if (d == null || d.level() != level || !d.live()) continue;
                PortalFrame far = d.frame().by(pos);
                if (far.has(PortalFrame.SHUT) || far.side(pos) <= 0 || far.center().distanceToSqr(pos) > reach * reach) continue;
                if (d.station() != null && d.station().blood()) continue;
                Station mine = WindowwayNetwork.get(server).byFrame(f.id());
                if (mine != null && mine.blood()) continue;
                each.accept(o.level, f, far);
            }
        }
    }

    /** Where a link leads, or null when nothing is there any more. */
    public static Dest dest(MinecraftServer server, long frameId) {
        if (frameId < 0) return null;
        Open o = find(frameId);
        Station st = (frameId & TRANSIENT) == 0 ? WindowwayNetwork.get(server).byFrame(frameId) : null;
        if (o != null) {
            PortalFrame f = o.see();
            return new Dest(o.level, f, st, !o.away);
        }
        if (st == null) return null;
        ServerLevel level = server.getLevel(st.dim());
        if (level == null) return null;
        return new Dest(level, Ships.seen(level, st.frame(), 1f), st, false);
    }

    /**
     * Whether a place will take someone in: all its ink still burns (which the network can tell while its chunk is
     * not loaded), it is not held shut by a Tread, no labyrinth lies between, and if it is drawn in blood only its own
     * witch may come.
     */
    public static boolean valid(Dest d, Entity who, ServerLevel from) {
        return valid(d, who, from, false);
    }

    /** As {@link #valid(Dest, Entity, ServerLevel)}; with {@code anyone} set, whether it would take in its own witch. */
    private static boolean valid(Dest d, Entity who, ServerLevel from, boolean anyone) {
        if (d == null) return false;
        if (d.level() != from && !rule(from.getServer(), acrossDimensions)) return false;
        if (Labyrinths.sealed(from, who == null ? null : who.position(), d.level(), d.frame().center())) return false;
        Station st = d.station();
        // a ship that is not loaded is nowhere to come out on
        if (st == null || (d.frame().aboard() && !d.live())) return d.live();
        Open live = d.live() ? find(d.frame().id()) : null;
        Set<Long> strokes = live != null ? live.spell.strokes : st.strokes();
        if (strokes.isEmpty()) return false;
        GlyphLevelData data = GlyphLevelData.get(d.level());
        for (long id : strokes) {
            InkStroke s = data.get(id);
            if (s == null || s.state() != StrokeState.ACTIVE) return false;
        }
        if (st.gated() && (live == null || live.spell.waiting())) return false;
        return anyone || !st.blood() || (who instanceof Player && st.owner().equals(who.getUUID()));
    }

    public static void tick(ServerLevel level) {
        MinecraftServer server = level.getServer();
        long now = level.getGameTime();
        if (level.dimension() == Level.OVERWORLD && now % 100 == 37) sweep(server);
        STEP.clear();
        Map<Long, Open> open = of(level);
        if (!open.isEmpty()) {
            boolean retune = now % RETUNE_EVERY == 0;
            List<Runnable> later = new ArrayList<>();
            for (Open o : List.copyOf(open.values())) {
                if (open.get(o.frame.id()) != o) continue;
                if (o.frame.aboard() || Ships.frames != null) sail(level, o, now);
                if (!level.shouldTickBlocksAt(BlockPos.containing(o.frame.kept().center()))) continue;
                if (o.hollowAt >= 0 && now >= o.hollowAt) {
                    o.hollowAt = -1;
                    if (o.frame.link() >= 0 && o.gaps.isEmpty()) openGaps(level, o);
                }
                if (o.marked()) {
                    if (retune) {
                        restrung(level, o.spell);
                        retune(level, o, now);
                        lookAround(level, o);
                    } else if (o.backTo >= 0 && now >= o.backUntil) {
                        refresh(o);
                    }
                }
                if (o.frame.link() < 0) continue;
                if (o.kind == Kind.BARE) carryBare(level, o, now);
                else carryMarked(level, o, now, later);
            }
            for (Runnable r : later) r.run();
            if (now % 200 == 0) {
                COOLDOWN.values().removeIf(t -> now - t > 100);
                THROUGH.keySet().retainAll(COOLDOWN.keySet());
                AWAITED.values().removeIf(a -> now - a.at() > 100);
                LAST_AT.values().removeIf(t -> now - t > 100);
                LAST.keySet().retainAll(LAST_AT.keySet());
                OWED.removeIf(id -> server.getPlayerList().getPlayer(id) == null);
                PENDING_BACK.values().removeIf(b -> now >= b.until());
            }
        }
        Set<Long> moved = MOVED.remove(level.dimension());
        if (moved != null) tellTurns(level, moved);
        if (now % OWED_EVERY == 0 && !OWED.isEmpty()) {
            for (ServerPlayer p : level.players()) if (OWED.contains(p.getUUID())) syncTo(p);
        }
    }

    /** Keeps the frame of a window in step with its ship, and those who look at it told whether the ship is there. */
    private static void sail(ServerLevel level, Open o, long now) {
        boolean away = o.away;
        PortalFrame f = o.see();
        if (away != o.away) {
            for (Map<Long, Open> m : OPEN.values()) for (Open at : m.values())
                if (at.frame.link() == f.id()) MOVED.computeIfAbsent(at.level.dimension(), k -> new java.util.LinkedHashSet<>()).add(at.frame.id());
        }
        if (now % BERTH_EVERY != 0) return;
        if (o.wid != null && f.aboard() && !o.away) {
            WindowwayNetwork net = WindowwayNetwork.get(level.getServer());
            Station st = net.station(o.wid);
            if (st != null && (st.berth() == null || st.berth().center().distanceTo(f.center()) > 0.5 || st.berth().n().dot(f.n()) < 0.99 || st.berth().v().dot(f.v()) < 0.99))
                net.move(o.wid, st.strokes(), f);
        }
        // a ship left somewhere comes back into the world, with its window, when someone stands before one that leads there
        Dest d = f.link() < 0 || o.away ? null : dest(level.getServer(), f.link());
        if (d == null || !d.frame().aboard() || d.live() || Labyrinths.sealed(level, f.center(), d.level(), d.frame().center())) return;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.position().distanceToSqr(f.center()) > FarView.WATCH_RANGE * FarView.WATCH_RANGE) continue;
            ChunkPos at = new ChunkPos(BlockPos.containing(d.frame().center()));
            d.level().getChunkSource().addRegionTicket(FarView.TICKET, at, FarView.TICKET_RADIUS, at);
            return;
        }
    }

    private static final int BERTH_EVERY = 10;

    /** How near a window a player must be to be told at once that it turned. */
    public static final double TELL_RANGE = 160;
    private static final int OWED_EVERY = 40;

    /** Tells those near each window where it looks now; those further off are owed a whole sync. */
    private static void tellTurns(ServerLevel level, Set<Long> moved) {
        MinecraftServer server = level.getServer();
        Map<Long, Open> here = of(level);
        long now = level.getGameTime();
        for (long id : moved) {
            Open o = here.get(id);
            if (o == null) continue;
            Told told = told(server, o, here);
            int age = (int) Math.max(0, Math.min(Integer.MAX_VALUE, now - o.linkedAt));
            Vec3 c = o.frame.center();
            for (ServerPlayer p : level.players()) {
                if (p.position().distanceToSqr(c) > TELL_RANGE * TELL_RANGE) {
                    OWED.add(p.getUUID());
                    continue;
                }
                UUID me = p.getUUID();
                Net.toPlayer(p, new Payloads.WindowwayLink(id, o.frame.link(), told.frameFor(me).flags(),
                        java.util.Optional.ofNullable(told.farFor(me)), age));
            }
        }
    }

    private static void carryBare(ServerLevel level, Open o, long now) {
        Open to = of(level).get(o.frame.link());
        if (to == null || o.away) return;
        to.see();
        if (to.away) return;
        PortalFrame f = o.frame;
        AABB box = new AABB(f.center(), f.center()).inflate(f.radius() + 2);
        // one search of the box for players and everything else (two before)
        List<Entity> around = level.getEntities((Entity) null, box.inflate(FAST), Entity::isAlive);
        if (around.isEmpty()) return;
        for (Entity en : around) {
            if (!(en instanceof ServerPlayer p) || !p.isAlive() || p.isPassenger() || p.isSpectator()) continue;
            Vec3 cur = p.position().add(0, p.getBbHeight() / 2, 0);
            Vec3 prev = Ships.along(level, f, stepped(p, cur, now));
            Vec3 was = awaited(f, p, cur, now);
            if (was != null) {
                crossBare(level, p, o, to, was);
                continue;
            }
            Long cd = COOLDOWN.get(p.getUUID());
            if (prev == null || (cd != null && now - cd < 6) || prev.distanceTo(cur) > FAST || !crossed(f, prev, cur)) continue;
            if (!await(f, p, prev, now)) crossBare(level, p, o, to, prev);
        }
        for (Entity e : around) {
            if (e instanceof Player || !e.isAlive() || e.isPassenger() || !near(e, box)) continue;
            Long cd = COOLDOWN.get(e.getUUID());
            if (cd != null && now - cd < 4) continue;
            Vec3 prev = Ships.along(level, f, new Vec3(e.xo, e.yo + e.getBbHeight() / 2, e.zo));
            Vec3 cur = e.position().add(0, e.getBbHeight() / 2, 0);
            if (!crossed(f, prev, cur)) continue;
            carry(level, e, f, to.frame);
            COOLDOWN.put(e.getUUID(), now);
        }
    }

    private static void carryMarked(ServerLevel level, Open o, long now, List<Runnable> later) {
        PortalFrame f = o.frame;
        boolean misty = misty(o);
        if (misty) MistWindows.tick(level, f);
        Double back = backOf(o);
        AABB box = new AABB(f.center(), f.center()).inflate(f.radius() + 2);
        // wide enough to have seen, the tick before, whoever comes in falling or flying as fast as anyone can
        AABB wide = box.inflate(FAST);
        // one search of the box for players, their mounts and everything else (three before)
        List<Entity> around = level.getEntities((Entity) null, wide, Entity::isAlive);
        if (around.isEmpty()) return;
        for (Entity en : around) {
            if (!(en instanceof ServerPlayer p) || !p.isAlive() || p.isPassenger() || p.isSpectator()) continue;
            Vec3 cur = p.position().add(0, p.getBbHeight() / 2, 0);
            Vec3 prev = Ships.along(level, f, stepped(p, cur, now));
            Vec3 was = awaited(f, p, cur, now);
            if (was != null) {
                cross(level, p, o, ANY_LINK, false, was);
                continue;
            }
            // no cooldown here: the server saw her go in from the front this very tick, so she is either taken (at
            // once, or as soon as her client's word of it is in) or set back out, never left in the wall; a refusal
            // sets no cooldown, and a crossing moves her off this plane
            if (prev == null || prev.distanceTo(cur) > FAST) continue;
            if (crossed(f, prev, cur)) {
                // one it turns away is turned away at once; one it takes may be in her client's hands already
                if (!takes(level, o, p, now) || !await(f, p, prev, now)) cross(level, p, o, ANY_LINK, false, prev);
                continue;
            }
            // to one it turns away it is a wall to all of her, not to her middle only: she is stopped where the front
            // of her meets the plane, so on a floor window her feet do not sink into the hole before she is held up
            Vec3 lead = f.n().normalize().scale(clear(f, p) - (CLEAR - 0.3));
            if (crossed(f, prev.subtract(lead), cur.subtract(lead)) && !takes(level, o, p, now)) refused(level, o, p, prev);
            // and from behind: the hole the window is drawn over is no way round it, she is stopped at its back as at a wall
            else if (back != null && crossedBack(f, back, prev.add(lead), cur.add(lead)) && !takes(level, o, p, now)) refusedBehind(level, o, p, back, prev);
        }
        // a mount carries no one across, so one that bears someone the window turns away is turned away with her
        for (Entity v : around) {
            if (!v.isAlive() || !v.isVehicle() || v.isPassenger() || v.getPassengersAndSelf().noneMatch(r -> r instanceof ServerPlayer)) continue;
            Vec3 cur = v.position().add(0, v.getBbHeight() / 2, 0);
            Vec3 prev = Ships.along(level, f, stepped(v, cur, now));
            Vec3 lead = f.n().normalize().scale(clear(f, v) - (CLEAR - 0.3));
            if (prev == null || prev.distanceTo(cur) > FAST) continue;
            boolean behind = !crossed(f, prev.subtract(lead), cur.subtract(lead));
            if (behind && (back == null || !crossedBack(f, back, prev.add(lead), cur.add(lead)))) continue;
            List<ServerPlayer> turned = new ArrayList<>();
            for (Entity rider : v.getIndirectPassengers()) {
                if (rider instanceof ServerPlayer sp && !takes(level, o, sp, now)) turned.add(sp);
            }
            if (turned.isEmpty()) continue;
            if (v instanceof LivingEntity || v instanceof VehicleEntity) {
                bounce(level, o, v, prev, now);
                continue;
            }
            // a seat that something else moves (a contraption, a modded chair) cannot be held back: she is knocked off it
            Vec3 moved = cur.subtract(prev);
            for (ServerPlayer sp : turned) {
                Vec3 mid = sp.position().add(0, sp.getBbHeight() / 2, 0);
                sp.stopRiding();
                if (behind) refusedBehind(level, o, sp, back, mid.subtract(moved));
                else refused(level, o, sp, mid.subtract(moved));
            }
        }
        Station from = o.wid == null ? null : WindowwayNetwork.get(level.getServer()).station(o.wid);
        boolean shut = from != null && from.blood();
        for (Entity e : around) {
            if (e instanceof Player || !e.isAlive() || e.isPassenger() || e.isVehicle() || !near(e, box)) continue;
            Long cd = COOLDOWN.get(e.getUUID());
            if (cd != null && now - cd < 4) continue;
            Vec3 prev = Ships.along(level, f, new Vec3(e.xo, e.yo + e.getBbHeight() / 2, e.zo));
            Vec3 cur = e.position().add(0, e.getBbHeight() / 2, 0);
            boolean thrown = e instanceof Projectile;
            if (!crossed(f, prev, cur)) {
                // thrown at the back of the hole, it glances off there just as it would off the front
                if (thrown && back != null && crossedBack(f, back, prev, cur) && !carries(level, o, e, shut, now)) bounce(level, o, e, prev, now);
                continue;
            }
            // what is thrown at a window that will not carry it glances off: an ender pearl lands nowhere behind the wall
            if (shut || e.getType().is(BLOCKED)) {
                if (thrown) bounce(level, o, e, prev, now);
                continue;
            }
            if (misty) {
                Vec3 out = now - o.linkedAt < SETTLE_TICKS ? null : MistWindows.out(level, f, e, thrown ? 1.2 : 0);
                if (out != null) {
                    COOLDOWN.put(e.getUUID(), now);
                    place(e, out, new float[]{e.getYRot(), e.getXRot()}, e.getDeltaMovement(), f);
                } else if (thrown) bounce(level, o, e, prev, now);
                continue;
            }
            Dest d = dest(level.getServer(), f.link());
            if (now - o.linkedAt < SETTLE_TICKS || !valid(d, e, level)
                    || (d.level() != level && !e.canChangeDimensions(level, d.level()))) {
                if (thrown) bounce(level, o, e, prev, now);
                continue;
            }
            Vec3 at = ExitCheck.arrival(f, d.frame(), cur, e.getBbHeight());
            arriving(d.level(), at, e.getId());
            Vec3 feet = ExitCheck.find(d.level(), e, at, d.frame());
            if (feet == null) {
                if (thrown) bounce(level, o, e, prev, now);
                continue;
            }
            COOLDOWN.put(e.getUUID(), now);
            Vec3 vel = PortalFrame.mapDir(f, d.frame(), Ships.speedAt(level, f, e, e.getDeltaMovement()));
            float[] yp = thrown && vel.lengthSqr() > 1e-8 ? ThrownThrough.flightRot(vel) : PortalFrame.look(f, d.frame(), e.getLookAngle());
            if (d.level() == level) {
                // thrown things and items each client carries itself; creatures it is told of
                if (!thrown && !(e instanceof net.minecraft.world.entity.item.ItemEntity)) WatchedCrossing.tell(level, e, f, d.frame());
                place(e, feet, yp, vel, d.frame());
            } else {
                later.add(() -> {
                    if (!e.isAlive() || e.level() != level) return;
                    Entity moved = e.changeDimension(new DimensionTransition(d.level(), feet, vel, yp[0], yp[1], DimensionTransition.DO_NOTHING));
                    if (moved != null) {
                        moved.setDeltaMovement(Ships.out(d.level(), d.frame(), moved, vel));
                        COOLDOWN.put(moved.getUUID(), now);
                    }
                });
            }
        }
    }

    /**
     * Whether a thing is near enough a window for it to look whether it went through. A thing in flight may have gone
     * a few blocks past the plane in its tick, flying on into the hole (see {@link ThrownThrough}): it is looked for
     * as far off as anyone falling.
     */
    private static boolean near(Entity e, AABB box) {
        return e instanceof Projectile || e.getBoundingBox().intersects(box);
    }

    /** Asks for the far end to be loaded before anyone is set down there. */
    private static void arriving(ServerLevel level, Vec3 at, int who) {
        ChunkPos cp = new ChunkPos(BlockPos.containing(at));
        level.getChunkSource().addRegionTicket(TicketType.POST_TELEPORT, cp, 1, who);
        level.getChunk(cp.x, cp.z);
    }

    /**
     * Sets a thing down past a window, its look and speed turned with it. Its new place goes out to clients at once:
     * arrows and thrown things are otherwise told where they are only once a second, and would fly on from the wall.
     * {@code speed} is how fast it goes for someone at the window {@code to} it comes out of.
     */
    private static void place(Entity e, Vec3 feet, float[] yp, Vec3 speed, PortalFrame to) {
        e.teleportTo(feet.x, feet.y, feet.z);
        Vec3 vel = Ships.out(e.level(), to, e, speed);
        // a thing in flight faces the way it flies, kept another way than a creature's look
        if (e instanceof Projectile && vel.lengthSqr() > 1e-8) yp = ThrownThrough.flightRot(vel);
        e.setYRot(yp[0]);
        e.setXRot(yp[1]);
        e.setYHeadRot(yp[0]);
        e.setDeltaMovement(vel);
        e.hurtMarked = true;
        e.hasImpulse = true;
        e.setOldPosAndRot();
    }

    /**
     * Turns a marked window toward the Sill of a page held up before it, and back to where it stands once the page is
     * gone. The first witch to hold up a page keeps the window until she has gone and those who follow her are through.
     */
    private static void retune(ServerLevel level, Open o, long now) {
        MinecraftServer server = level.getServer();
        if (o.spell.waiting()) return;
        if (o.tuner != null) {
            ServerPlayer t = server.getPlayerList().getPlayer(o.tuner);
            boolean present = t != null && t.serverLevel() == level && inTuningSpot(o.frame, t) && o.tunedMark.equals(WindowMark.held(t));
            if (present) o.tunerLeftAt = -1;
            else if (o.tunerLeftAt < 0) o.tunerLeftAt = now;
            boolean hold = present || now - o.tunerLeftAt < HOLD_AFTER_LEAVE || now - o.lastCross < HOLD_AFTER_CROSS;
            if (hold && dest(server, o.tunedTo) != null) return;
            untune(o);
            refresh(o);
        }
        PortalFrame f = o.frame;
        ServerPlayer best = null;
        String bestMark = "";
        double bestD = Double.MAX_VALUE;
        AABB box = new AABB(f.center(), f.center()).inflate(f.radius() + TUNE_FAR + 1);
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, box, p -> p.isAlive() && !p.isSpectator())) {
            if (!inTuningSpot(f, p)) continue;
            String m = WindowMark.held(p);
            if (m.isEmpty()) continue;
            double d = p.position().distanceToSqr(f.center());
            if (d < bestD) { bestD = d; best = p; bestMark = m; }
        }
        if (best == null) return;
        Station sill = WindowwayNetwork.get(server).sill(bestMark);
        if (sill != null && (sill.frameId() == f.id() || sill.frameId() == f.link())) return;
        if (sill == null || !answers(server, sill, best.getUUID()) || !valid(dest(server, sill.frameId()), best, level)) {
            if (best.getUUID().equals(o.refusedWho) && bestMark.equals(o.refusedMark) && now - o.refusedAt < 40) return;
            o.refusedWho = best.getUUID();
            o.refusedMark = bestMark;
            o.refusedAt = now;
            refused(level, o, null, null);
            return;
        }
        o.tuner = best.getUUID();
        o.tunedMark = bestMark;
        o.tunedTo = sill.frameId();
        o.tunerLeftAt = -1;
        o.backTo = -1;
        refresh(o);
    }

    private static boolean inTuningSpot(PortalFrame f, Player p) {
        Vec3 c = p.position().add(0, p.getBbHeight() / 2, 0);
        double side = f.side(c);
        return side >= TUNE_NEAR && side <= TUNE_FAR && f.inPlane(c) <= f.radius() + 1;
    }

    /** A Sill a witch has stood by for a while answers her pages from then on. */
    private static void lookAround(ServerLevel level, Open o) {
        if (o.kind != Kind.STATION) return;
        WindowwayNetwork net = WindowwayNetwork.get(level.getServer());
        Station st = net.station(o.wid);
        if (st == null || st.role() != Role.SILL) return;
        Vec3 c = o.frame.center();
        Set<UUID> here = new HashSet<>();
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, new AABB(c, c).inflate(SEEN_RANGE),
                p -> p.isAlive() && !p.isSpectator() && p.position().distanceTo(c) <= SEEN_RANGE)) {
            UUID id = p.getUUID();
            here.add(id);
            if (net.knows(id, o.wid)) continue;
            if (o.near.merge(id, RETUNE_EVERY, Integer::sum) >= SEEN_TICKS) {
                discover(level.getServer(), id, o.wid);
                o.near.remove(id);
            }
        }
        o.near.keySet().retainAll(here);
    }

    /** Forgets windows whose ink has all gone dark while no one was there to see it close. */
    private static void sweep(MinecraftServer server) {
        WindowwayNetwork net = WindowwayNetwork.get(server);
        List<Station> stale = new ArrayList<>();
        for (Station s : net.all()) if (stale(server, s)) stale.add(s);
        for (Station s : stale) {
            net.forget(s.wid());
            relink(server, s.mark());
        }
    }

    private static void prune(MinecraftServer server, String mark) {
        WindowwayNetwork net = WindowwayNetwork.get(server);
        for (Station s : net.withMark(mark)) if (stale(server, s)) net.forget(s.wid());
    }

    private static boolean stale(MinecraftServer server, Station s) {
        if (find(s.frameId()) != null) return false;
        ServerLevel level = server.getLevel(s.dim());
        if (level == null) return false;
        GlyphLevelData data = GlyphLevelData.get(level);
        for (long id : s.strokes()) {
            InkStroke st = data.get(id);
            if (st != null && st.state() == StrokeState.ACTIVE) return false;
        }
        return true;
    }

    public static boolean crossed(PortalFrame f, Vec3 prev, Vec3 cur) {
        double a = f.side(prev), b = f.side(cur);
        if (!(a >= 0 && b < 0)) return false;
        double t = a / (a - b);
        Vec3 hit = prev.add(cur.subtract(prev).scale(t));
        return f.inOpening(hit);
    }

    /**
     * How far behind a window's plane the back of the hole it opened lies, as a side: the far faces of the blocks it
     * opened. Null while it has opened none, when there is no hole to come at from behind.
     */
    private static Double backOf(Open o) {
        if (o.gaps.isEmpty()) return null;
        PortalFrame f = o.frame.kept();
        Vec3 n = f.n();
        double half = (Math.abs(n.x) + Math.abs(n.y) + Math.abs(n.z)) / 2;
        double back = 0;
        for (BlockPos g : o.gaps) back = Math.min(back, f.side(Vec3.atCenterOf(g)) - half);
        return back;
    }

    private static final double FLUSH = 1e-4;

    /** Whether a path from behind a window comes up out of the back of its hole, {@code back} being where that lies. */
    static boolean crossedBack(PortalFrame f, double back, Vec3 prev, Vec3 cur) {
        // one who stood flush against the back of the wall beside the hole is behind it, rounding or no rounding
        double a = f.side(prev) - back, b = f.side(cur) - back;
        if (!(a <= FLUSH && b > FLUSH)) return false;
        Vec3 hit = prev.add(cur.subtract(prev).scale(a / (a - b)));
        return f.inOpening(hit.subtract(f.n().scale(back)));
    }

    /** Whether a marked window would carry a thing across now, as far as what it is and where the window looks go. */
    private static boolean carries(ServerLevel level, Open o, Entity e, boolean shut, long now) {
        if (shut || e.getType().is(BLOCKED) || now - o.linkedAt < SETTLE_TICKS) return false;
        if (misty(o)) return MistWindows.out(level, o.frame, e, 0) != null;
        Dest d = dest(level.getServer(), o.frame.link());
        return valid(d, e, level) && (d.level() == level || e.canChangeDimensions(level, d.level()));
    }

    private static void carry(ServerLevel level, Entity e, PortalFrame from, PortalFrame to) {
        Vec3 feet = ExitCheck.find(level, e, ExitCheck.arrival(from, to, e.position().add(0, e.getBbHeight() / 2, 0), e.getBbHeight()), to);
        if (feet == null) return;
        float[] yp = PortalFrame.look(from, to, e.getLookAngle());
        place(e, feet, yp, PortalFrame.mapDir(from, to, Ships.speedAt(level, from, e, e.getDeltaMovement())), to);
    }

    /**
     * What a player's client says of a crossing it made: the middle of her it carried across ({@code from}, null if it
     * did not step her through), how fast she was going, and where it set her feet down. The server goes by what it
     * knows itself and uses these only when they agree with it, so a client can make a crossing smooth but cannot steer
     * one. For a window in a ship's wall {@code from} and {@code feet} are given where the ship's blocks are kept (a
     * client has the ship where it was a moment ago), and {@code vel} is how fast she went for someone at the window.
     */
    public record Report(Vec3 from, Vec3 vel, Vec3 feet) {
        static final Report NONE = new Report(null, null, null);
    }

    public static void handleCross(ServerPlayer player, long id) {
        handleCross(player, id, ANY_LINK, false);
    }

    public static void handleCross(ServerPlayer player, long id, long expectedLink) {
        handleCross(player, id, expectedLink, false);
    }

    public static void handleCross(ServerPlayer player, long id, long expectedLink, boolean carried) {
        handleCross(player, id, expectedLink, carried, Report.NONE);
    }

    /** Who is asking ahead of her step just now, while that is looked into. */
    private static ServerPlayer asking;

    /** A player's client asks for a crossing she is about to make: as {@link #handleCross}, but she is not pushed back when it is refused. */
    public static void askedAhead(ServerPlayer player, long id, long expectedLink, Report report) {
        asking = player;
        try {
            handleCross(player, id, expectedLink, false, report);
        } finally {
            asking = null;
        }
    }

    /**
     * A player's client saw her go through a window. {@code expectedLink} is where the window looked on her screen;
     * if it has turned since, or has only just turned, she is not taken. {@code carried} says whether her client
     * already set her down on the far side; if not, or if she is set down somewhere else, she is told where she is.
     */
    public static void handleCross(ServerPlayer player, long id, long expectedLink, boolean carried, Report report) {
        ServerLevel level = player.serverLevel();
        if (report == null) report = Report.NONE;
        long now = level.getGameTime();
        UUID me = player.getUUID();
        // the server saw her go in a moment ago and has waited for this: it goes by where it saw her in front then
        Awaited seen = AWAITED.get(me);
        if (seen != null && seen.window() == id) {
            AWAITED.remove(me);
            // a wait left from before she went off some other way (a pearl, a teleport) says nothing about this report
            if (now - seen.at() > AWAIT_TICKS + 2) seen = null;
        } else {
            seen = null;
        }
        // where her client already stepped her through, she is taken or turned away here, never left to find out from
        // the server's movement checks that it still has her on the near side
        Open o = of(level).get(id);
        if (o == null) {
            if (carried) stay(player);
            return;
        }
        o.see();
        if (o.frame.link() < 0) {
            if (carried) refused(level, o, player, cameFrom(o.frame, player, now), true);
            return;
        }
        Long cd = COOLDOWN.get(me);
        if (cd != null && now - cd < 6) {
            if (Objects.equals(THROUGH.get(me), id)) {
                // the server took her through this very window just now, before this word of it came: it is done
                WitchsAtelier.LOGGER.debug("[windowway] {} at {}: already through", player.getGameProfile().getName(), id);
                return;
            }
            // the cooldown keeps the server's own watch from taking her straight back; a step her client made is not
            // held up, and neither is one the server saw itself and was only waiting to hear about
            if (!carried && seen == null) return;
        }
        // whatever her client says, she goes in only from the front; from behind the wall there is nothing to cross
        Vec3 was = seen != null ? PortalFrame.moved(o.frame.kept(), o.frame, seen.was()) : cameFrom(o.frame, player, now);
        if (was == null) {
            if (carried) refused(level, o, player, null, true);
            return;
        }
        if (o.kind == Kind.BARE) {
            Open to = of(level).get(o.frame.link());
            if (to != null) crossBare(level, player, o, to, was, carried, report);
            else if (carried) refused(level, o, player, was, true);
            return;
        }
        cross(level, player, o, expectedLink, carried, was, report);
    }

    /**
     * A crossing the server saw before her client's word of it came: the window, where she stood in front of it the
     * tick before (by the window as it is kept, which a ship does not carry off meanwhile), and when.
     */
    private record Awaited(long window, Vec3 was, long at) {}

    /** How many ticks the server waits for a client's word of a crossing it saw first before it makes the crossing itself. */
    static final int AWAIT_TICKS = 2;

    /**
     * Whether the server waits for her client's word of the crossing it just saw her make through {@code f}: it does
     * when her client can send that word, which comes right behind the step the server saw, so a server tick that falls
     * between the two does not turn a crossing her client made into a set-back. Notes the crossing if so.
     */
    private static boolean await(PortalFrame f, ServerPlayer p, Vec3 was, long now) {
        if (!hearsCrossings(p)) return false;
        AWAITED.put(p.getUUID(), new Awaited(f.id(), PortalFrame.moved(f, f.kept(), was), now));
        return true;
    }

    /**
     * Where she stood in front of {@code f} before a crossing the server has waited for long enough, with no word of it
     * from her client: the server then makes it itself, if she is still in past the plane. Null while it waits, or with
     * none to make.
     */
    private static Vec3 awaited(PortalFrame f, ServerPlayer p, Vec3 cur, long now) {
        Awaited a = AWAITED.get(p.getUUID());
        if (a == null || a.window() != f.id() || now - a.at() < AWAIT_TICKS) return null;
        AWAITED.remove(p.getUUID());
        return now - a.at() <= AWAIT_TICKS + 2 && f.side(cur) < 0 ? PortalFrame.moved(f.kept(), f, a.was()) : null;
    }

    /** Whether a player's client tells of the crossings it sees: a client with this mod, not a stand-in for one. */
    private static boolean hearsCrossings(ServerPlayer p) {
        try {
            return p.connection != null && p.connection.hasChannel(Payloads.PortalCross.TYPE);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Notes a crossing someone makes: the window, when the server made it on its own watch ({@code report} is none),
     * so word of that same crossing from her client after it is not taken for another.
     */
    private static void through(ServerPlayer player, PortalFrame f, Report report) {
        if (report == Report.NONE) THROUGH.put(player.getUUID(), f.id());
        else THROUGH.remove(player.getUUID());
    }

    /** Tells her client where she is: it stepped her through a window the server could not take her through. */
    private static void stay(ServerPlayer who) {
        who.connection.teleport(who.getX(), who.getY(), who.getZ(), who.getYRot(), who.getXRot());
        Ships.tellPlace(who);
    }

    /** How far in front of a window's plane a client may step her through, to have the far side up before her eye reaches it. */
    public static final double EARLY = 0.12;

    /**
     * The middle of her a crossing carries across: the one her client carried, if it is where the server has her give or
     * take a step and lies in the opening; else where the server sees her go through ({@link #inWindow}).
     */
    private static Vec3 carriedFrom(PortalFrame f, ServerPlayer player, Vec3 was, Report r) {
        Vec3 from = r.from();
        if (from != null && Double.isFinite(from.x) && Double.isFinite(from.y) && Double.isFinite(from.z)) {
            from = PortalFrame.moved(f.kept(), f, from);
            Vec3 mid = player.position().add(0, player.getBbHeight() / 2, 0);
            double side = f.side(from);
            if (from.distanceTo(mid) <= 0.75 && side <= EARLY && side >= -REACH && f.inOpening(from.subtract(f.n().scale(side)))) return from;
        }
        return inWindow(f, player, was);
    }

    /**
     * Her speed going in, for someone at the window: as her client tells it, when that is a speed anyone can have. With no word from her client (a
     * connection held up just then, so the server makes the crossing itself) it is the last step her client made: the
     * server's own idea of a player's speed is next to nothing, and she would drop to a standstill in the window.
     */
    private static Vec3 speedOf(PortalFrame f, ServerPlayer player, Report r) {
        Vec3 v = r.vel();
        if (v != null && Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z) && v.length() <= FAST) return v;
        Vec3 step = player.getKnownMovement(), own = player.getDeltaMovement();
        return Ships.speedAt(player.level(), f, player, step.lengthSqr() > own.lengthSqr() && step.length() <= FAST ? step : own);
    }

    /** How far from where the server would set her down her client may have set her, for the server to go by it. */
    static final double AGREE = 0.6;

    /**
     * Where her client set her down, if it stepped her through ({@code carried}) to near where the server would set her,
     * {@code feet}: to a spot she fits, in front of the far window {@code to}, and no further into its hole than the
     * server's own. The server then sets her down there too and tells her client nothing, so neither her view nor her
     * step is broken by a correction that would come a round trip later. Null where she must be told where she is.
     */
    private static Vec3 agreed(ServerLevel there, ServerPlayer player, PortalFrame to, boolean carried, Report r, Vec3 feet) {
        Vec3 at = carried ? r.feet() : null;
        double height = player.getBbHeight();
        if (at != null && to.aboard()) at = PortalFrame.movedFeet(to.kept(), to, at, height);
        // never more than she is wide: free() checks only where she lands, and a narrower step cannot pass a wall
        double agree = Math.min(AGREE, player.getBbWidth());
        if (at == null || !Double.isFinite(at.x) || !Double.isFinite(at.y) || !Double.isFinite(at.z) || at.distanceTo(feet) > agree) return null;
        PortalFrame on = to.upright() ? to.kept() : to;
        Vec3 down = PortalFrame.movedFeet(to, on, at, height);
        Vec3 n = on.n();
        if (n.y > 0.5) {
            // out of a floor window her feet are not down in its hole
            if (on.side(down) < -1e-4) return null;
        } else if (n.y < -0.5) {
            // out of a ceiling window her head is not up in its hole
            if (on.side(down.add(0, height, 0)) < -1e-4) return null;
        } else {
            Vec3 mid = new Vec3(0, height / 2, 0);
            if (to.side(at.add(mid)) < Math.min(0, to.side(feet.add(mid))) - 1e-3) return null;
        }
        return ExitCheck.free(there, player, at, to) ? at : null;
    }

    /** How far past a window's plane a client may say she is with nothing else to show she came from the front: a stride. */
    static final double STRIDE = 0.5;
    /** How far past the plane she may be when the server saw her in front of it a tick ago: more than any step, less than the wall. */
    static final double REACH = 1.5;

    /**
     * Where someone who says she went into a window was in front of it, or null if she was not: on the far side of the
     * wall, she stays there. She is in front if her middle is; or no more than a step behind the plane and seen in front
     * of it a moment ago; or, seen nowhere, no more than a stride in, as far as a client can step ahead of the server.
     */
    private static Vec3 cameFrom(PortalFrame f, ServerPlayer player, long now) {
        Vec3 c = player.position().add(0, player.getBbHeight() / 2, 0);
        double side = f.side(c);
        if (side >= 0) return c;
        Vec3 was = LAST.get(player.getUUID());
        Long at = LAST_AT.get(player.getUUID());
        if (at != null && at < now) was = Ships.along(player.level(), f, was);
        if (was != null && at != null && now - at <= 2 && was.distanceTo(c) <= FAST && f.side(was) >= 0
                && (side >= -REACH || crossed(f, was, c))) return was;
        return side >= -STRIDE ? c.add(f.n().scale(1e-3 - side)) : null;
    }

    /**
     * Where someone stood at the end of the last tick, the same for every window she is near, or null if no window saw
     * her then: a place noted long ago, before she went off and came back by another way, is no step. Notes where she
     * is now.
     */
    private static Vec3 stepped(Entity p, Vec3 cur, long now) {
        UUID id = p.getUUID();
        if (!STEP.containsKey(id)) {
            Long at = LAST_AT.get(id);
            STEP.put(id, at != null && now - at <= 2 ? LAST.get(id) : null);
        }
        seen(p, cur, now);
        return STEP.get(id);
    }

    private static void seen(Entity p, Vec3 mid, long now) {
        LAST.put(p.getUUID(), mid);
        LAST_AT.put(p.getUUID(), now);
    }

    /** For GameTests: lets someone who just went through go through again at once. */
    public static void forgetCooldown(Entity e) {
        COOLDOWN.remove(e.getUUID());
    }

    /** How far anyone moves in a tick, at most, falling or flying, for it still to be a step and not a leap elsewhere. */
    static final double FAST = 5;

    /** Whether a window would take her in now, as far as who she is and where it looks go. */
    private static boolean takes(ServerLevel level, Open o, ServerPlayer who, long now) {
        return now - o.linkedAt >= SETTLE_TICKS && (misty(o) ? MistWindows.out(level, o.frame, who, 0) != null : valid(dest(level.getServer(), o.frame.link()), who, level));
    }

    /** Whether it looks out of a labyrinth it is drawn in: then it leads into the mist, and out of that in the same city. */
    private static boolean misty(Open o) {
        if (!o.marked() || o.frame.link() < 0 || o.level.dimension() != LabyrinthDragonEntity.LABYRINTH) return false;
        Dest d = dest(o.level.getServer(), o.frame.link());
        return d != null && Labyrinths.sealed(o.level, o.frame.center(), d.level(), d.frame().center());
    }

    /**
     * Sets back something a window would not carry where it was a tick ago, in front, stopped short or, if thrown,
     * glancing off the plane; whoever steers it is told, as her client moves it.
     */
    private static void bounce(ServerLevel level, Open o, Entity e, Vec3 prevMid, long now) {
        PortalFrame f = o.frame;
        Vec3 n = f.n().normalize();
        Vec3 v = e.getDeltaMovement();
        Vec3 feet = prevMid.subtract(0, e.getBbHeight() / 2, 0);
        e.setPos(feet.x, feet.y, feet.z);
        double into = v.dot(n);
        e.setDeltaMovement(e instanceof Projectile ? v.subtract(n.scale(2 * into)).scale(0.5) : v.subtract(n.scale(into)));
        e.hurtMarked = true;
        e.hasImpulse = true;
        seen(e, prevMid, now);
        if (e.getControllingPassenger() instanceof ServerPlayer driver) driver.connection.send(new ClientboundMoveVehiclePacket(e));
        thud(level, o, now);
    }

    /** The dull knock of a window turning someone away, no oftener than a few times a second. */
    private static void thud(ServerLevel level, Open o, long now) {
        if (now - o.refusedAt < 6) return;
        o.refusedAt = now;
        Vec3 c = o.frame.center();
        level.playSound(null, c.x, c.y, c.z, ModSounds.WINDOWWAY_REFUSE.get(), SoundSource.BLOCKS, 0.8f, 1f);
        Net.toNear(level, c, 64, new Payloads.WindowwayRefuse(o.frame.id(), -1, false));
    }

    /**
     * Where a player stands relative to a window she is crossing, or null if she is not in it. {@code was}, where she
     * stood in front of it before, lets one who came in too fast to be seen in the opening be carried from where her
     * path went through it.
     */
    private static Vec3 inWindow(PortalFrame f, ServerPlayer player, Vec3 was) {
        Vec3 c = player.position().add(0, player.getBbHeight() / 2, 0);
        double side = f.side(c);
        if (side < -2.5 && was != null && crossed(f, was, c)) {
            double a = f.side(was);
            Vec3 hit = was.add(c.subtract(was).scale(a / (a - side)));
            return hit.subtract(f.n().scale(0.05));
        }
        if (Math.abs(side) > 2.5 || f.inPlane(c) > f.radius() + 1.5) return null;
        Vec3 onPlane = c.subtract(f.n().scale(side));
        if (!f.inOpening(onPlane)) return null;
        return side > -0.05 ? onPlane.subtract(f.n().scale(0.05)) : c;
    }

    private static void crossBare(ServerLevel level, ServerPlayer player, Open o, Open to, Vec3 was) {
        crossBare(level, player, o, to, was, false, Report.NONE);
    }

    private static void crossBare(ServerLevel level, ServerPlayer player, Open o, Open to, Vec3 was, boolean carried, Report report) {
        PortalFrame f = o.frame;
        to.see();
        Vec3 c = to.away ? null : carriedFrom(f, player, was, report);
        if (c == null) {
            if (carried || to.away) refused(level, o, player, was, carried);
            return;
        }
        long now = level.getGameTime();
        double h = player.getBbHeight() / 2;
        Vec3 arrival = ExitCheck.arrival(f, to.frame, c, player.getBbHeight());
        level.getChunkSource().addRegionTicket(TicketType.POST_TELEPORT, new ChunkPos(BlockPos.containing(arrival)), 1, player.getId());
        Vec3 feet = ExitCheck.find(level, player, arrival, to.frame);
        if (feet == null) {
            // a plain window has no say over who comes, but it sets no one down inside a wall or a floor either
            refused(level, o, player, was, carried);
            return;
        }
        COOLDOWN.put(player.getUUID(), now);
        through(player, f, report);
        float[] yp = PortalFrame.look(f, to.frame, player.getLookAngle());
        Vec3 vel = PortalFrame.mapDir(f, to.frame, speedOf(f, player, report));
        Vec3 agreed = agreed(level, player, to.frame, carried, report, feet);
        boolean quiet = agreed != null;
        logSetDown(player, f, carried, report, feet, quiet);
        if (quiet) feet = agreed;
        WatchedCrossing.tell(level, player, f, to.frame);
        setDown(level, level, player, feet, yp, quiet, to.frame);
        seen(player, feet.add(0, h, 0), now);
        player.setDeltaMovement(vel);
        if (!quiet) player.hurtMarked = true;
        player.resetFallDistance();
        MagicTrigger.fire(player, "windowway");
    }

    /** One debug line per crossing a player makes: whether her client was only followed, or told where she is. */
    private static void logSetDown(ServerPlayer player, PortalFrame f, boolean carried, Report report, Vec3 feet, boolean quiet) {
        if (!WitchsAtelier.LOGGER.isDebugEnabled()) return;
        String off = carried && report.feet() != null ? String.format("her client's feet %.3f off", feet.distanceTo(report.feet())) : "not carried by her client";
        WitchsAtelier.LOGGER.debug("[windowway] {} through {}: {} ({})", player.getGameProfile().getName(), f.id(), quiet ? "quiet" : "teleport", off);
    }

    /**
     * Sets a crossing player down. When her client already stepped her through to this very spot ({@code quiet}) the
     * server only follows her there and tells her client nothing, so her view and her speed run on unbroken; else she
     * is told where she is, across a dimension if need be.
     */
    private static void setDown(ServerLevel level, ServerLevel there, ServerPlayer player, Vec3 feet, float[] yp, boolean quiet, PortalFrame to) {
        if (there != level) {
            player.teleportTo(there, feet.x, feet.y, feet.z, yp[0], yp[1]);
        } else if (quiet) {
            player.moveTo(feet.x, feet.y, feet.z, yp[0], yp[1]);
            player.setYHeadRot(yp[0]);
            player.connection.resetPosition();
            level.getChunkSource().move(player);
        } else {
            player.connection.teleport(feet.x, feet.y, feet.z, yp[0], yp[1]);
            player.setYHeadRot(yp[0]);
            level.getChunkSource().move(player);
        }
        Ships.out(there, to, player, Vec3.ZERO);
        if (!quiet) Ships.tellPlace(player);
    }

    /** {@code was} is where she was in front of the window before she went in; she is set back there if it will not take her. */
    private static boolean cross(ServerLevel level, ServerPlayer player, Open o, long expectedLink, boolean carried, Vec3 was) {
        return cross(level, player, o, expectedLink, carried, was, Report.NONE);
    }

    private static boolean cross(ServerLevel level, ServerPlayer player, Open o, long expectedLink, boolean carried, Vec3 was, Report report) {
        PortalFrame f = o.frame;
        Vec3 c = carriedFrom(f, player, was, report);
        if (c == null) {
            // in past the plane, yet nowhere the window can carry her from: it is a wall to her, not a hole
            if (carried || f.side(player.position().add(0, player.getBbHeight() / 2, 0)) < 0) refused(level, o, player, was, carried);
            return false;
        }
        MinecraftServer server = level.getServer();
        long now = level.getGameTime();
        if (misty(o)) {
            Vec3 out = now - o.linkedAt < SETTLE_TICKS ? null : MistWindows.out(level, f, player, 0);
            if (out == null) {
                refused(level, o, player, was, carried);
                return false;
            }
            COOLDOWN.put(player.getUUID(), now);
            through(player, f, report);
            Vec3 speed = speedOf(f, player, report);
            MistWindows.lead(player, f, out, speed);
            seen(player, out.add(0, player.getBbHeight() / 2, 0), now);
            player.setDeltaMovement(speed);
            o.lastCross = now;
            return true;
        }
        Dest d = dest(server, f.link());
        boolean stale = expectedLink != ANY_LINK && expectedLink != f.link();
        if (stale || now - o.linkedAt < SETTLE_TICKS || !valid(d, player, level)) {
            WitchsAtelier.LOGGER.debug("[windowway] {} turned away at {}: {}", player.getGameProfile().getName(), f.id(),
                    stale ? "stale link" : now - o.linkedAt < SETTLE_TICKS ? "still settling" : d == null ? "nothing there" : "not taking her in");
            refused(level, o, player, was, carried);
            return false;
        }
        double h = player.getBbHeight() / 2;
        ServerLevel there = d.level();
        Vec3 arrival = ExitCheck.arrival(f, d.frame(), c, player.getBbHeight());
        arriving(there, arrival, player.getId());
        Vec3 feet = ExitCheck.find(there, player, arrival, d.frame());
        if (feet == null) {
            WitchsAtelier.LOGGER.debug("[windowway] {} turned away at {}: no room at {}", player.getGameProfile().getName(), f.id(), arrival);
            refused(level, o, player, was, carried);
            return false;
        }
        COOLDOWN.put(player.getUUID(), now);
        through(player, f, report);
        float[] yp = PortalFrame.look(f, d.frame(), player.getLookAngle());
        Vec3 vel = PortalFrame.mapDir(f, d.frame(), speedOf(f, player, report));
        // her client stepped through ahead of us, to about this spot: nothing to tell it, at any distance; into
        // another dimension she is always moved there by the server
        Vec3 agreed = there == level ? agreed(there, player, d.frame(), carried, report, feet) : null;
        boolean quiet = agreed != null;
        logSetDown(player, f, carried, report, feet, quiet);
        if (quiet) feet = agreed;
        if (there == level) WatchedCrossing.tell(level, player, f, d.frame());
        setDown(level, there, player, feet, yp, quiet, d.frame());
        seen(player, feet.add(0, h, 0), now);
        player.setDeltaMovement(vel);
        if (!quiet) player.hurtMarked = true;
        player.resetFallDistance();
        o.lastCross = now;
        if (d.station() != null) discover(server, player.getUUID(), d.station().wid());
        openBack(d, f.id(), now);
        MagicTrigger.fire(player, "windowway");
        if (there != level || f.center().distanceTo(d.frame().center()) > FAR) MagicTrigger.fire(player, "windowway_far");
        return true;
    }

    /** A window that looks nowhere of its own turns back toward where the traveller came from, for a little while. */
    private static void openBack(Dest d, long from, long now) {
        Open t = find(d.frame().id());
        if (t == null) {
            if (d.station() != null) PENDING_BACK.put(d.frame().id(), new Back(from, now + BACK_LINK_TICKS));
            return;
        }
        if (!t.marked() || t.standing >= 0 || t.tuner != null || (t.backTo >= 0 && t.backTo != from)) return;
        t.backTo = from;
        t.backUntil = now + BACK_LINK_TICKS;
        refresh(t);
    }

    /**
     * A window will not take someone: a dull knock, and whoever was halfway in is set back out in front. This is the
     * one place a refusal is made known, so whatever else should show it belongs here. To one it turns away a window is
     * as good as a wall: however often she walks into it, the server sets her back on the near side of its plane, to a
     * spot she fits; {@code was}, where she stood in front of it before, is null for someone who did not come from the
     * front, and she is left where she is.
     */
    private static void refused(ServerLevel level, Open o, ServerPlayer who, Vec3 was) {
        refused(level, o, who, was, false);
    }

    /**
     * The same; {@code carried} says her client already stepped her through, so she is told where she is even when she
     * is not set back: her client has her on the far side.
     */
    private static void refused(ServerLevel level, Open o, ServerPlayer who, Vec3 was, boolean carried) {
        PortalFrame f = o.frame;
        if (who != null && who == asking) {
            // she is not at the window yet: only her client hears of it, and she is turned away if she goes on into it
            if (hearsCrossings(who)) Net.toPlayer(who, new Payloads.WindowwayRefuse(f.id(), who.getId(), true));
            return;
        }
        Vec3 c = f.center();
        long now = level.getGameTime();
        if (now - o.refusedAt >= 6 || who == null) {
            level.playSound(null, c.x, c.y, c.z, ModSounds.WINDOWWAY_REFUSE.get(), SoundSource.BLOCKS, 0.8f, 1f);
            Net.toNear(level, c, 64, new Payloads.WindowwayRefuse(f.id(), who == null ? -1 : who.getId(), false));
        }
        if (who == null) return;
        o.refusedAt = now;
        double h = who.getBbHeight() / 2;
        double side = f.side(who.position().add(0, h, 0));
        if (side < clear(f, who)) {
            // only someone half way in from the front is set back out; whoever is behind the wall stays there
            Vec3 back = was == null ? null : outFront(level, f, who, side, was);
            if (back == null) {
                if (carried) stay(who);
                return;
            }
            // her client may have stepped through ahead and turned her as if she had come out at the far end; the
            // plain teleport keeps whatever way her client faces, so she is told outright which way she faces here
            who.connection.teleport(back.x, back.y, back.z, who.getYRot(), who.getXRot());
            Ships.tellPlace(who);
            seen(who, back.add(0, h, 0), now);
        } else if (carried) {
            stay(who);
        }
        who.setDeltaMovement(f.n().scale(0.25));
        who.hurtMarked = true;
    }

    /**
     * A window will not take someone who comes at the back of its hole: the same knock, and she is set back out behind
     * the wall, to a spot she fits, else where she stood a moment ago, {@code was}; never through to the front.
     */
    private static void refusedBehind(ServerLevel level, Open o, ServerPlayer who, double back, Vec3 was) {
        PortalFrame f = o.frame;
        long now = level.getGameTime();
        thud(level, o, now);
        double h = who.getBbHeight() / 2;
        Vec3 n = f.n().normalize();
        double side = f.side(who.position().add(0, h, 0)), clear = clear(f, who);
        if (side > back - clear) {
            Vec3 to = null;
            for (double out : new double[]{clear, clear + 0.25, clear + 0.65, clear + 1.15}) {
                Vec3 at = who.position().add(n.scale(back - out - side));
                if (ExitCheck.free(level, who, at, f)) { to = at; break; }
                Vec3 up = at.add(0, 0.01, 0);
                if (ExitCheck.free(level, who, up, f)) { to = up; break; }
            }
            if (to == null && was != null && f.side(was) <= back - clear + 1e-3) {
                Vec3 before = was.subtract(0, h, 0);
                if (level.noCollision(who, who.getDimensions(who.getPose()).makeBoundingBox(before))) to = before;
            }
            if (to != null) {
                who.connection.teleport(to.x, to.y, to.z, who.getYRot(), who.getXRot());
                Ships.tellPlace(who);
                seen(who, to.add(0, h, 0), now);
            }
        }
        who.setDeltaMovement(n.scale(-0.25));
        who.hurtMarked = true;
    }

    /** How far in front of a window's plane a turned-away traveller is set: the whole of her clear of the opening. */
    static final double CLEAR = 0.35;

    /**
     * How far her middle must stand off a window's plane for all of her to be in front of it: {@link #CLEAR} on a wall,
     * where she is as deep as she is wide; on a floor or a ceiling half her height and a little more, or her feet or
     * her head would be left down or up in the hole.
     */
    static double clear(PortalFrame f, Entity who) {
        Vec3 n = f.n().normalize();
        double half = (Math.abs(n.x) + Math.abs(n.z)) * who.getBbWidth() / 2 + Math.abs(n.y) * who.getBbHeight() / 2;
        return Math.max(CLEAR, half + CLEAR - 0.3);
    }

    /**
     * Where to set someone a window turned away, by her feet: straight back out along the window's front until she fits,
     * else where she stood before she went in. Never behind the plane, never inside a block.
     */
    private static Vec3 outFront(ServerLevel level, PortalFrame f, ServerPlayer who, double side, Vec3 was) {
        Vec3 n = f.n().normalize();
        double clear = clear(f, who);
        for (double out : new double[]{clear, clear + 0.25, clear + 0.65, clear + 1.15}) {
            Vec3 at = who.position().add(n.scale(out - side));
            if (ExitCheck.free(level, who, at, f)) return at;
            Vec3 up = at.add(0, 0.01, 0);
            if (ExitCheck.free(level, who, up, f)) return up;
        }
        double h = who.getBbHeight() / 2;
        if (f.side(was) < 0) return null;
        Vec3 before = was.subtract(0, h, 0);
        // she stood there a moment ago, so it held her, water or no water
        return level.noCollision(who, who.getDimensions(who.getPose()).makeBoundingBox(before)) ? before : null;
    }


    /** The colour a window's rim shows: its mark's for a marked window, -1 for a plain one. */
    public static int tint(long frameId) {
        Open o = find(frameId);
        return o == null || o.mark.isEmpty() ? -1 : WindowMark.tint(o.mark);
    }

    public static final int STATION = PortalFrame.STATION, VISITOR = PortalFrame.VISITOR, SHUT = PortalFrame.SHUT, TUNED = PortalFrame.TUNED;

    /**
     * What a client needs to know about a window beyond its frame, as {@link #STATION} and friends. A window onto a
     * blood Sill is not shut for being blood: only its witch may go through, and each client is told so for itself.
     */
    private static int flags(MinecraftServer server, Open o) {
        int f = 0;
        Station st = o.wid == null ? null : WindowwayNetwork.get(server).station(o.wid);
        if (o.kind == Kind.STATION || o.kind == Kind.INERT) f |= STATION;
        if (o.kind == Kind.PAGE || (st != null && st.role() == Role.VISITOR)) f |= VISITOR;
        if (o.tuner != null) f |= TUNED;
        if (o.marked() && o.frame.link() >= 0 && !opens(dest(server, o.frame.link()), o)) f |= SHUT;
        if (!o.marked() && find(o.frame.link()) instanceof Open far && far.away) f |= SHUT;
        if (misty(o)) f |= PortalFrame.MIST;
        return f;
    }

    /** Whether that place would take anyone in from this window at all. */
    private static boolean opens(Dest d, Open o) {
        return valid(d, null, o.level, true) && !Labyrinths.sealed(o.level, o.frame.center(), d.level(), d.frame().center());
    }

    /**
     * One window as clients are told of it: its frame, the far end they cannot find among the windows of their own
     * dimension, and, when it looks at a Sill drawn in blood, the one witch who may see where that is. Everyone else
     * sees the window shut and is not told where it leads.
     */
    private record Told(PortalFrame frame, FarFrame far, UUID privateTo) {
        PortalFrame frameFor(UUID viewer) {
            return privateTo == null || privateTo.equals(viewer) ? frame : frame.withLook(frame.tint(), frame.flags() | SHUT);
        }

        FarFrame farFor(UUID viewer) {
            return privateTo == null || privateTo.equals(viewer) ? far : null;
        }
    }

    private static Told told(MinecraftServer server, Open o, Map<Long, Open> here) {
        long link = o.frame.link();
        Dest d = link < 0 ? null : dest(server, link);
        UUID privateTo = o.marked() && d != null && d.station() != null && d.station().blood() ? d.station().owner() : null;
        // of what a window full of mist would look at nobody is told
        FarFrame far = d == null || here.containsKey(link) || misty(o) ? null : new FarFrame(o.frame.id(), d.level().dimension(), look(server, d));
        return new Told(look(server, o), far, privateTo);
    }

    /** A window near a player that she can see through, and where it leads. */
    public record Seeing(PortalFrame frame, Dest dest) {}

    /**
     * The windows within {@code range} of a player's eye, with her in front of them, that look somewhere she may see:
     * not shut, and not onto a blood Sill of someone else's.
     */
    public static List<Seeing> seenBy(ServerPlayer p, double range) {
        ServerLevel level = p.serverLevel();
        MinecraftServer server = level.getServer();
        Map<Long, Open> here = of(level);
        List<Seeing> out = new ArrayList<>();
        Vec3 eye = p.getEyePosition();
        for (Open o : here.values()) {
            PortalFrame f = o.see();
            if (o.away || f.link() < 0 || f.center().distanceTo(eye) > range || f.side(eye) < -0.5) continue;
            if (told(server, o, here).frameFor(p.getUUID()).has(SHUT)) continue;
            Dest d = dest(server, f.link());
            if (d != null) out.add(new Seeing(f, d));
        }
        return out;
    }

    /** A window's frame as a client is shown it: with its colour and what kind of window it is. */
    private static PortalFrame look(MinecraftServer server, Open o) {
        return o.frame.withLook(o.mark.isEmpty() ? -1 : WindowMark.tint(o.mark), flags(server, o));
    }

    private static PortalFrame look(MinecraftServer server, Dest d) {
        Open o = d.live() ? find(d.frame().id()) : null;
        if (o != null) return look(server, o);
        Station st = d.station();
        return st == null ? d.frame() : d.frame().withLook(WindowMark.tint(st.mark()), st.role() == Role.VISITOR ? VISITOR : STATION);
    }

    private static List<Told> toldOf(ServerLevel level) {
        MinecraftServer server = level.getServer();
        Map<Long, Open> here = of(level);
        List<Told> out = new ArrayList<>();
        for (Open o : here.values()) out.add(told(server, o, here));
        return out;
    }

    private static Payloads.WindowwaySync syncFor(List<Told> all, UUID viewer) {
        List<PortalFrame> frames = new ArrayList<>(all.size());
        List<FarFrame> far = new ArrayList<>();
        for (Told t : all) {
            frames.add(t.frameFor(viewer));
            FarFrame ff = t.farFor(viewer);
            if (ff != null) far.add(ff);
        }
        return new Payloads.WindowwaySync(frames, far);
    }

    public static void sync(ServerLevel level) {
        MOVED.remove(level.dimension());
        List<Told> all = toldOf(level);
        boolean same = all.stream().allMatch(t -> t.privateTo() == null);
        Payloads.WindowwaySync shared = same ? syncFor(all, null) : null;
        for (ServerPlayer p : level.players()) {
            OWED.remove(p.getUUID());
            Net.toPlayer(p, same ? shared : syncFor(all, p.getUUID()));
        }
    }

    public static void syncTo(ServerPlayer player) {
        OWED.remove(player.getUUID());
        Net.toPlayer(player, syncFor(toldOf(player.serverLevel()), player.getUUID()));
    }

    /** Shuts every window of a level that is going away; the network keeps them all. */
    public static void closeAll(ServerLevel level) {
        Map<Long, Open> open = OPEN.remove(level.dimension());
        MOVED.remove(level.dimension());
        if (open == null) return;
        for (Open o : open.values()) {
            closeGaps(level, o);
            BY_SPELL.remove(o.spell.id);
        }
    }
}
