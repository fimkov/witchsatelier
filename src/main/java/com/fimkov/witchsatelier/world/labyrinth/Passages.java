package com.fimkov.witchsatelier.world.labyrinth;

import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.registry.ModSounds;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The passages: an arch drawn on a wall that is dark inside and leads elsewhere for a while. There is no block of it anywhere, the
 * wall stays the wall it was; whoever walks into the arch is taken through, and nobody who only stands before it is.
 */
public final class Passages {
    private Passages() {}

    /** Ticks from the first stroke until the ring is drawn, until one can walk in, and from its shutting until nothing is left of it. */
    public static final int DRAWN = 14, OPEN = 24, SHUT = 26;
    /** Half its breadth, where one goes in. */
    public static final double HALF = 0.95;
    private static final int SEEN = 96;

    /** Where a passage leads: into a labyrinth, or home from one. */
    public enum Kind { IN, HOME }

    public static final class Passage {
        public final long id;
        public final ServerLevel level;
        public final ArchWall wall;
        public final Kind kind;
        final long born;
        long shutAt;
        /** Where one of the first kind leads. */
        final LabyrinthLives.Ready ready;
        private final Map<UUID, Long> pushing = new HashMap<>();

        private Passage(ServerLevel level, ArchWall wall, Kind kind, LabyrinthLives.Ready ready, long born, long shutAt) {
            id = ++ids;
            this.level = level;
            this.wall = wall;
            this.kind = kind;
            this.ready = ready;
            this.born = born;
            this.shutAt = shutAt;
        }

        public boolean open() {
            long now = level.getGameTime();
            return now - born >= OPEN && now < shutAt;
        }

        public boolean gone() {
            return level.getGameTime() >= shutAt;
        }

        /** The labyrinth behind one of the first kind, or null. */
        public Labyrinths.Cell leadsTo() {
            return ready == null ? null : ready.cell;
        }

        /** Ticks since its first stroke. */
        public long age() {
            return level.getGameTime() - born;
        }

        public void shut() {
            shutAt = Math.min(shutAt, level.getGameTime());
            tell(this);
        }
    }

    private static long ids;
    private static final List<Passage> ALL = new ArrayList<>();

    /** Opens a passage that shuts {@code ticks} after it can be walked into; never, if that is below 0. */
    public static Passage open(ServerLevel level, ArchWall wall, Kind kind, LabyrinthLives.Ready ready, int ticks) {
        long now = level.getGameTime();
        return add(new Passage(level, wall, kind, ready, now, ticks < 0 ? Long.MAX_VALUE : now + OPEN + ticks));
    }

    /** The other side of an open passage: it stands open already and shuts with the first. */
    static Passage behind(ServerLevel level, ArchWall wall, Passage first) {
        long left = first.shutAt - first.level.getGameTime(), now = level.getGameTime();
        return add(new Passage(level, wall, Kind.HOME, null, now - OPEN - 20, now + left));
    }

    private static Passage add(Passage p) {
        ALL.add(p);
        Vec3 at = p.wall.foot();
        if (p.level.getGameTime() == p.born) {
            p.level.playSound(null, at.x, at.y + 1.5, at.z, ModSounds.QUILL_SCRATCH.get(), SoundSource.NEUTRAL, 1f, 0.7f);
            p.level.playSound(null, at.x, at.y + 1.5, at.z, ModSounds.RING_IGNITE.get(), SoundSource.NEUTRAL, 0.8f, 0.6f);
        }
        tell(p);
        return p;
    }

    /** The player's client says she walks on against the wall there. */
    public static void push(ServerPlayer who, long id) {
        for (Passage p : ALL) if (p.id == id && p.level == who.level()) p.pushing.put(who.getUUID(), p.level.getGameTime());
    }

    public static List<Passage> in(ServerLevel level) {
        return ALL.stream().filter(p -> p.level == level).toList();
    }

    /** That labyrinth is over: both sides of the way into it shut. */
    static void shut(LabyrinthLives.Ready ready) {
        for (Passage p : ALL) if (p.ready == ready || p == ready.behind) p.shut();
    }

    static void clear() {
        ALL.clear();
    }

    private static void tell(Passage p) {
        long now = p.level.getGameTime();
        int left = p.shutAt == Long.MAX_VALUE ? Integer.MAX_VALUE : (int) (p.shutAt - now);
        Net.toNear(p.level, p.wall.foot(), SEEN, new LabyrinthPayloads.Arch(p.id, p.wall.foot(), p.wall.face(), (int) Math.min(now - p.born, 1000000), left));
    }

    static void tick() {
        ALL.removeIf(p -> {
            if (p.level.getGameTime() - SHUT < p.shutAt) return false;
            // nobody went in: that labyrinth is the next one again
            if (p.ready != null) LabyrinthLives.of(p.level.getServer()).release(p.ready);
            return true;
        });
        for (Passage p : List.copyOf(ALL)) {
            long now = p.level.getGameTime();
            Vec3 at = p.wall.foot();
            if (now - p.born == DRAWN) p.level.playSound(null, at.x, at.y + 1.2, at.z, ModSounds.WINDOWWAY.get(), SoundSource.NEUTRAL, 1f, 0.55f);
            if (now == p.shutAt) p.level.playSound(null, at.x, at.y + 1.2, at.z, SoundEvents.DEEPSLATE_PLACE, SoundSource.NEUTRAL, 1f, 0.5f);
            if ((now - p.born) % 10 == 0) tell(p);
            // the place behind it is held without a gap until the last one is through
            if (p.ready != null && now < p.shutAt) p.ready.tick();
            if (p.open()) for (ServerPlayer who : List.copyOf(p.level.players()))
                if (who.isAlive() && !who.isSpectator() && !who.isPassenger() && who.distanceToSqr(at) < 16 && entering(p, who, now)) through(p, who);
        }
    }

    /**
     * Whether she walks into the arch: she is in it, at the wall, and her client says that it is her own feet that press on against
     * it. Standing before it, being brushed along it, or being knocked or pushed into it is not going in.
     */
    private static boolean entering(Passage p, ServerPlayer who, long now) {
        Direction face = p.wall.face();
        Vec3 r = who.position().subtract(p.wall.foot());
        double off = r.x * face.getStepX() + r.z * face.getStepZ(), aside = Math.abs(r.x * face.getStepZ() - r.z * face.getStepX());
        if (off > 0.45 || off < -0.7 || aside > HALF || r.y < -0.8 || r.y > 1.4) return false;
        Long pushed = p.pushing.get(who.getUUID());
        return pushed != null && now - pushed <= 3;
    }

    private static void through(Passage p, ServerPlayer who) {
        p.pushing.remove(who.getUUID());
        LabyrinthLives lives = LabyrinthLives.of(p.level.getServer());
        if (p.kind == Kind.IN) lives.enter(who, p);
        else lives.leave(who);
    }
}
