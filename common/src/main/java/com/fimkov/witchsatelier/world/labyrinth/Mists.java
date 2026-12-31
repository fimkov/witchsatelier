package com.fimkov.witchsatelier.world.labyrinth;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.world.kalhn.KalhnAlley;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The mist that comes up round whoever runs after the Stranger, and the crossing in it. It is each one's own: it thickens while she
 * follows him and thins as soon as she does not, and only where it is so thick that the ground is not seen any more is she set down
 * in the city, still running. Nothing of it is in the world. And the banks of mist that lead home from the city: whoever walks into
 * the middle of one comes out of it where she came from.
 */
public final class Mists {
    private Mists() {}

    /** Ticks of the chase before the first of it is seen, from then until it is at its thickest, and at that until she is over there. */
    public static final int CLEAR = 80, RISE = 170, DEEP = 14;
    /** How thick it gets while the city is not ready for her, and while she flies or sits in something: some blocks are still seen. */
    private static final float HELD = 0.86f, ALOFT = 0.45f;
    /** So long it stays like that for a city that does not get ready, in ticks. */
    public static final int PATIENCE = 700;
    /** So many ticks she may be held up, by a corner or a fence, before it begins to thin. */
    private static final int GRACE = 12;
    /** Slower than this nobody follows anybody, in blocks a tick. */
    public static final double WALKS = 0.09;
    /** The reach of a bank's middle, where one is on the way home, and how long one has to be in it. */
    public static final double MIDDLE = 2;
    private static final int THROUGH = 8, NEAR = 96;

    /** One player's mist. */
    public static final class Mist {
        public final UUID who;
        private LabyrinthLives.Ready ready;
        private Vec3 was, way = Vec3.ZERO;
        private double heat;
        private float thick, told = -1;
        private int deep, waited, idle, lost;
        private boolean follows, spent, soon;
        private LabyrinthLives.Place place;
        /** Where the first of them came in when the place was chosen, null for nobody yet. */
        private BlockPos beside;

        private Mist(ServerPlayer p) {
            who = p.getUUID();
            was = p.position();
        }

        /** How thick it is: 0 none, 1 nothing is seen. */
        public float thick() {
            return thick;
        }

        /** Which way she will go through an alley, and how thick the mist is where she is in it, 0 outside. */
        private Vec3 axis;
        private float into;

        /** The way she goes, in blocks a tick, evened out over some ticks. */
        public Vec3 way() {
            return way;
        }

        public double pace() {
            return way.horizontalDistance();
        }

        /** The city was not ready in time, and will not be. */
        public boolean spent() {
            return spent;
        }

        /** For the tests of what comes after: the chase has gone on for so long that it is nearly at its thickest. */
        public void debugLate() {
            spent = false;
            waited = 0;
            thick = 0.84f;
            heat = CLEAR + RISE * thick;
        }

        private boolean tick(ServerPlayer p) {
            Vec3 now = p.position(), by = now.subtract(was).multiply(1, 0, 1);
            was = now;
            // a step through a window is no step of hers
            if (by.lengthSqr() < 16) way = way.lerp(by, 0.25);
            float most = 1;
            if (!onFoot(p)) most = ALOFT;
            else if (ready == null || !ready.planned()) most = 0.5f;
            else if ((thick > 0.02f || axis != null) && !settled(p)) most = HELD;
            if (into > 0) follows = true;
            lost = follows ? 0 : lost + 1;
            // in an alley it is as thick as the place she is at, and out of it again it thins
            if (into > 0 && !spent) heat = Math.max(heat, CLEAR + RISE * Math.min(into, thick + 0.05));
            else if (axis != null) heat = Math.max(0, heat - 3);
            else if (follows && !spent) heat++;
            else if (spent || lost > GRACE) heat = Math.max(0, heat - 1.6);
            follows = false;
            heat = Math.min(heat, Math.max(CLEAR + RISE * most, CLEAR + RISE * (thick - 0.012)));
            float want = (float) Mth.clamp((heat - CLEAR) / RISE, 0, 1);
            thick = want > thick ? Math.min(want, thick + (axis != null ? 0.05f : 1f / RISE * 1.5f)) : Math.max(want, thick - 0.012f);
            if (most < 1 && thick >= most - 0.02f && ++waited > PATIENCE && !spent) {
                spent = true;
                WitchsAtelier.LOGGER.debug("Nothing was ready for {} in time: at most {}, {}, goes {}, free there {}, missing: {}", p.getGameProfile().getName(), most, place, way,
                        place == null || pace() < WALKS ? -1 : ready.free(place.at(), way.normalize(), 40), place == null ? "" : ready.missing(place));
            }
            into = 0;
            deep = thick >= 0.999f ? deep + 1 : 0;
            if (told < 0 && thick > 0 || Math.abs(thick - told) > 0.004f && (p.tickCount % 2 == 0 || thick == 0 || thick == 1)) {
                told = thick;
                tell(p, thick);
            }
            if (deep >= DEEP && lost == 0 && pace() > WALKS && place != null && ready.holds(place)) {
                double above = above(p);
                if (above >= 0 && LabyrinthLives.of(p.server).enter(p, ready, place, above, way)) return false;
            }
            return heat > 0 || thick > 0 || ++idle < 100;
        }

        /** Whether the place she would come to now, going as she does, is there and free: looked for again when her way turns. */
        private boolean settled(ServerPlayer p) {
            if (pace() < WALKS && axis == null) return place != null && ready.holds(place);
            // the street over there runs as the alley does
            Vec3 on = axis != null ? axis : way.normalize();
            // so far that she sees what comes before she is there; but one that is always changed for a better one is never loaded
            double need = Math.max(14, Mth.clamp(pace() * 100, 20, 40) - waited * 0.1);
            // chosen before anybody was in, it may be at the other end of the city from the one who is there by now
            boolean alone = ready.beside() != beside;
            if (place == null || alone || ready.free(place.at(), on, 48) < need && p.tickCount % 5 == 0) {
                LabyrinthLives.Place other = ready.place(on, p, need);
                if (other != null) place = other;
                beside = ready.beside();
            }
            if (place == null || !ready.holds(place) || ready.free(place.at(), on, 48) < Math.min(need, place.free() - 1)) return false;
            // no street of that city is long enough for somebody so fast: she may turn, or slow down, before it has to do
            return place.free() >= pace() * 45 || waited > 200;
        }
    }

    private static final Map<UUID, Mist> ALL = new HashMap<>();

    /** The mist of that one, which is none yet if she has not followed him so far. Asked for, it also watches how she goes. */
    public static Mist of(ServerPlayer p) {
        Mist m = ALL.computeIfAbsent(p.getUUID(), k -> new Mist(p));
        m.idle = 0;
        return m;
    }

    /** She is after him in this tick, and there is where he leads. */
    public static void follows(ServerPlayer p, LabyrinthLives.Ready to) {
        Mist m = of(p);
        m.follows = true;
        m.ready = to;
        if (!m.soon) Net.toPlayer(p, new LabyrinthPayloads.Soon());
        m.soon = true;
    }

    /** For somebody he will lead into an alley that runs {@code axis}: a street is made ready over there that goes on the same way. */
    public static void awaits(ServerPlayer p, LabyrinthLives.Ready to, Vec3 axis) {
        Mist m = of(p);
        m.ready = to;
        m.axis = axis;
    }

    /** Those whose clients have mist before their eyes by the last word they were sent, and how much. */
    private static final Map<UUID, Float> TOLD = new HashMap<>();

    static void tell(ServerPlayer p, float thick) {
        if (thick > 0) TOLD.put(p.getUUID(), thick);
        else TOLD.remove(p.getUUID());
        Net.toPlayer(p, new LabyrinthPayloads.Mist(thick));
    }

    /** She is set down elsewhere, and from then on the mist about her thins by itself. */
    static void crosses(ServerPlayer p, LabyrinthPayloads.Cross how) {
        TOLD.remove(p.getUUID());
        Net.toPlayer(p, how);
    }

    /** For the tests: how thick her client was last told it is. */
    public static float told(ServerPlayer p) {
        return TOLD.getOrDefault(p.getUUID(), 0f);
    }

    /** How thick it is about that one. */
    public static float thick(ServerPlayer p) {
        Mist m = ALL.get(p.getUUID());
        return m == null ? 0 : m.thick;
    }

    /** On her feet, or on the back of a horse of hers, which comes along. */
    private static boolean onFoot(ServerPlayer p) {
        Entity on = p.getRootVehicle();
        return !p.isFallFlying() && !p.getAbilities().flying && !p.isInWater() && (on == p || mount(on));
    }

    static boolean mount(Entity e) {
        return e instanceof AbstractHorse h && h.isTamed() && h.getOwnerUUID() != null;
    }

    /** How high over the ground she is just then, or below 0 if that is not close under her. */
    private static double above(ServerPlayer p) {
        Vec3 feet = p.getRootVehicle().position();
        var hit = p.level().clip(new ClipContext(feet.add(0, 0.05, 0), feet.add(0, -1.5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (hit.getType() == HitResult.Type.MISS) return p.getRootVehicle().onGround() ? 0 : -1;
        return Math.max(0, feet.y - hit.getLocation().y);
    }

    // ------------------------------------------------------------------------------------------------ the banks that lead home

    public static final class Bank {
        public final long id;
        public final ServerLevel level;
        public final Vec3 at;
        private long until;
        private final Map<UUID, Integer> in = new HashMap<>();

        private Bank(ServerLevel level, Vec3 at, long until) {
            id = ++ids;
            this.level = level;
            this.at = at;
            this.until = until;
        }

        public void gone() {
            until = 0;
        }
    }

    private static long ids;
    private static final List<Bank> BANKS = new ArrayList<>();

    /** A bank of mist gathers there, for so many ticks, or until {@link Bank#gone} if that is below 0. */
    public static Bank bank(ServerLevel level, Vec3 at, int ticks) {
        Bank b = new Bank(level, at, ticks < 0 ? Long.MAX_VALUE : level.getGameTime() + ticks);
        BANKS.add(b);
        return b;
    }

    public static List<Bank> banks(ServerLevel level) {
        return BANKS.stream().filter(b -> b.level == level).toList();
    }

    /** The mist in an alley, the same for all who come: whoever goes into it goes on in his labyrinth. */
    public static final class Alley {
        /** From where to where on the way through it thickens, how wide it lies, and how long it stays once he is gone into it. */
        private static final double FROM = 0.22, FULL = 0.5;
        private static final float WIDE = 3.4f;
        private static final double[] LIES = {0.45, 0.62, 0.79};
        public static final int STAYS = 500;
        public final ServerLevel level;
        public final KalhnAlley way;
        private final LabyrinthLives.Ready ready;
        private final long[] ids = new long[LIES.length];
        private long until = Long.MAX_VALUE;

        private Alley(ServerLevel level, KalhnAlley way, LabyrinthLives.Ready ready) {
            this.level = level;
            this.way = way;
            this.ready = ready;
            for (int i = 0; i < ids.length; i++) ids[i] = ++Mists.ids;
        }

        public void lasts(int ticks) { until = level.getGameTime() + ticks; }

        private boolean tick() {
            if (level.getGameTime() >= until || !LabyrinthLives.allowed()) {
                LabyrinthLives.of(level.getServer()).release(ready);
                return false;
            }
            if (level.getGameTime() % 10 == 0) for (int i = 0; i < ids.length; i++) Net.toNear(level, way.mouth(), NEAR, new LabyrinthPayloads.Bank(ids[i], way.at(LIES[i]), WIDE));
            for (ServerPlayer p : level.players()) {
                double in = p.isAlive() && !p.isSpectator() ? way.in(p.position()) : -1;
                // who is through it before the city is there still goes in it for some steps
                if (in < 0 && thick(p) > 0.9f && p.position().distanceTo(way.at(1)) < 9) in = 1;
                if (in < 0) continue;
                awaits(p, ready, way.axis());
                of(p).into = (float) Mth.clamp((in - FROM) / (FULL - FROM), 0, 1);
            }
            return true;
        }
    }

    private static final List<Alley> ALLEYS = new ArrayList<>();

    /** Mist gathers in that alley, until {@link Alley#lasts} says for how long yet. */
    public static Alley alley(ServerLevel level, KalhnAlley way, LabyrinthLives.Ready ready) {
        Alley a = new Alley(level, way, ready);
        ALLEYS.add(a);
        return a;
    }

    static void clear() {
        ALLEYS.clear();
        ALL.clear();
        TOLD.clear();
        BANKS.clear();
    }

    static void tick(MinecraftServer server) {
        ALLEYS.removeIf(a -> !a.tick());
        ALL.values().removeIf(m -> {
            ServerPlayer p = server.getPlayerList().getPlayer(m.who);
            if (p == null || !p.isAlive() || p.isSpectator() || p.level() == LabyrinthLives.labyrinth(server) || !LabyrinthLives.allowed()) {
                if (p != null && m.told > 0) tell(p, 0);
                return true;
            }
            return !m.tick(p);
        });
        TOLD.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        BANKS.removeIf(b -> b.level.getGameTime() >= b.until);
        for (Bank b : List.copyOf(BANKS)) {
            // told again and again while it is there; whoever is not told any more sees it thin out
            if (b.level.getGameTime() % 10 == 0) Net.toNear(b.level, b.at, NEAR, new LabyrinthPayloads.Bank(b.id, b.at, 6.5f));
            for (ServerPlayer p : List.copyOf(b.level.players())) {
                Vec3 off = p.position().subtract(b.at);
                if (!p.isAlive() || p.isSpectator() || off.horizontalDistance() > MIDDLE || Math.abs(off.y) > 2.5) b.in.remove(p.getUUID());
                else if (b.in.merge(p.getUUID(), 1, Integer::sum) >= THROUGH) {
                    b.in.remove(p.getUUID());
                    WitchsAtelier.LOGGER.debug("{} walks home through the mist at {}", p.getGameProfile().getName(), BlockPos.containing(b.at));
                    LabyrinthLives.of(server).leave(p);
                }
            }
        }
    }
}
