package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.client.model.HatSway;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * How a Knight Moralis moves between frames: its speed through the air, how its cloth hangs on soft springs, and the
 * springs its pose rides on. The cloth trails behind as the knight walks, streams out behind it in flight, lifts as it
 * falls and is pulled down straight as it rises; turning and side steps swing it the other way, and when the knight stops
 * it swings once past and settles. Lower rows answer later than upper ones, so a change runs down the cloth. The wind is
 * a soft breeze (or the films' wind), felt more the faster the knight goes.
 * <p>
 * The pose springs add wind-up and follow-through to the casting arm, a recoil when hit, the heel click of a takeoff,
 * the landing and the lean into a flight; {@link KnightMoralisRenderer} reads them.
 */
public final class KnightMotion {
    private KnightMotion() {}

    public static final int CAPE_ROWS = 10, SKIRT_ROWS = 6, TAIL_ROWS = 5;

    /** Pose spring slots. */
    public static final int LEAN = 0, BANK = 1, FLY = 2, SPREAD = 3, RECOIL = 4, CLICK = 5, CAST_X = 6, CAST_Y = 7,
            TWIST = 8, BIND = 9, HAT_PITCH = 10, HAT_ROLL = 11, BRIM = 12, WING = 13, SIDE = 14, SQUAT = 15, N = 16;

    public static final class State {
        public final float[] cape = new float[CAPE_ROWS], capeV = new float[CAPE_ROWS];
        public final float[] skirt = new float[SKIRT_ROWS], skirtV = new float[SKIRT_ROWS];
        public final float[] tail = new float[TAIL_ROWS], tailV = new float[TAIL_ROWS];
        public final float[] pos = new float[N], vel = new float[N], goal = new float[N];
        /** Speeds in blocks a second in the knight's own frame (fwd ahead, side to its left), and turning in degrees a second. */
        public float fwd, side, vy, turn;
        /** The air on the knight in its own frame: its motion less the wind. */
        public float airFwd, airSide;
        public boolean flying;
        public float sinceTakeoff = 1e4f, sinceLanding = 1e4f;
        public int lastHurt;
        double lastT = Double.NaN, lx, ly, lz;
        float lastYaw;
        /** The age these springs were last stepped to, for the render passes that come after setupAnim. */
        public float age;
    }

    private static final Map<LivingEntity, State> STATES = new WeakHashMap<>();

    public static State of(LivingEntity e) {
        return STATES.computeIfAbsent(e, k -> new State());
    }

    /** Whether the knight is up on its sylph shoes: lifted off gravity and off the ground. */
    public static boolean flying(LivingEntity e) {
        return e.isNoGravity() && !e.onGround() && !e.isPassenger();
    }

    /**
     * Steps the state to {@code age} (ticks, with the partial tick). {@code drag} is the rite's pull on the cloth, -1 to
     * 1; {@code gravity} the angle the body leans from upright, which the cloth hangs against.
     */
    public static State step(LivingEntity e, float age, float partialTick, float drag, float gravity) {
        State s = of(e);
        double x = Mth.lerp(partialTick, e.xo, e.getX()), y = Mth.lerp(partialTick, e.yo, e.getY()), z = Mth.lerp(partialTick, e.zo, e.getZ());
        float yaw = Mth.rotLerp(partialTick, e.yBodyRotO, e.yBodyRot);
        if (Double.isNaN(s.lastT) || age - s.lastT > 10 || age < s.lastT) {
            s.lastT = age; s.lx = x; s.ly = y; s.lz = z; s.lastYaw = yaw;
            for (int i = 0; i < CAPE_ROWS; i++) s.cape[i] = 0.06f;
            s.flying = flying(e);
            s.pos[FLY] = s.flying ? 1 : 0;
            s.age = age;
            return s;
        }
        double dtTicks = age - s.lastT;
        if (dtTicks <= 1e-4) return s;
        float dt = (float) Math.min(dtTicks, 4) / 20f;
        float k = 1 - (float) Math.exp(-dt / 0.1f);
        float vx = (float) ((x - s.lx) / dtTicks * 20), vy = (float) ((y - s.ly) / dtTicks * 20), vz = (float) ((z - s.lz) / dtTicks * 20);
        // a teleport or the rite's jump cut: no speed from it
        if (vx * vx + vy * vy + vz * vz > 400) { vx = 0; vy = 0; vz = 0; }
        float r = yaw * Mth.DEG_TO_RAD;
        float fwd = -vx * Mth.sin(r) + vz * Mth.cos(r);
        float side = vx * Mth.cos(r) + vz * Mth.sin(r);
        s.fwd += (fwd - s.fwd) * k;
        s.side += (side - s.side) * k;
        s.vy += (vy - s.vy) * k;
        s.turn += (Mth.wrapDegrees(yaw - s.lastYaw) / (float) dtTicks * 20 - s.turn) * k;
        s.lastT = age; s.lx = x; s.ly = y; s.lz = z; s.lastYaw = yaw;
        s.age = age;

        // the wind: the films' own, else a soft breeze that swells and fades
        Vec3 w = HatSway.testWind;
        float wx, wz;
        if (w != null) { wx = (float) w.x * 8; wz = (float) w.z * 8; }
        else {
            float gust = 0.6f + 0.4f * Mth.sin(age * 0.013f) * Mth.sin(age * 0.007f + 1.1f);
            wx = 0.9f * gust; wz = 0.5f * gust;
        }
        float windFwd = -wx * Mth.sin(r) + wz * Mth.cos(r), windSide = wx * Mth.cos(r) + wz * Mth.sin(r);
        s.airFwd = s.fwd - windFwd;
        s.airSide = s.side - windSide;

        boolean fly = flying(e);
        if (fly && !s.flying) {
            // the heels click and the knight is lifted: arms flick out, legs snap together, the body is drawn up straight
            s.sinceTakeoff = 0;
            s.vel[SPREAD] += 7;
            s.vel[CLICK] += 9;
            s.vel[LEAN] -= 2.5f;
        }
        if (!fly && s.flying) {
            s.sinceLanding = 0;
            s.vel[SQUAT] += 6;
            s.vel[SPREAD] += 3.5f;
            s.vel[LEAN] += 2.2f;
        }
        s.flying = fly;
        s.sinceTakeoff += (float) dtTicks;
        s.sinceLanding += (float) dtTicks;
        if (e.hurtTime > s.lastHurt) {
            s.vel[RECOIL] -= 7;
            s.vel[SPREAD] += 3;
            s.vel[HAT_PITCH] -= 3;
        }
        s.lastHurt = e.hurtTime;

        int sub = Math.max(1, (int) Math.ceil(dt / 0.01f));
        float h = dt / sub;
        float fall = s.vy < 0 ? Math.min(1.2f, -s.vy * 0.09f) : 0;
        float rise = s.vy > 0 ? Math.min(0.4f, s.vy * 0.06f) : 0;
        float airMul = fly ? 0.085f : 0.05f;
        float airF = Mth.clamp(s.airFwd, -3, 11);

        // the cape: each row a spring, the lower ones softer and following the ones above
        chain(s.cape, s.capeV, CAPE_ROWS, sub, h, age, gravity, i -> {
            float depth = i / (float) (CAPE_ROWS - 1), reach = 0.4f + 0.6f * depth;
            return 0.06f + 0.015f * i + (airF * airMul + fall - rise - 0.35f * drag) * reach;
        }, 1.7f, 0.95f);
        chain(s.skirt, s.skirtV, SKIRT_ROWS, sub, h, age, gravity, i -> {
            float depth = i / (float) (SKIRT_ROWS - 1), reach = 0.3f + 0.7f * depth;
            return 0.02f + (airF * airMul * 0.6f + fall * 0.6f - rise * 0.5f - 0.2f * drag) * reach;
        }, 2.0f, 1.2f);
        chain(s.tail, s.tailV, TAIL_ROWS, sub, h, age, gravity, i -> {
            float depth = i / (float) (TAIL_ROWS - 1), reach = 0.5f + 0.5f * depth;
            return 0.25f + 0.05f * i + (airF * airMul * 1.1f + fall * 0.8f - rise) * reach;
        }, 1.6f, 1.0f);

        // the pose
        float lean = fly ? Mth.clamp(s.fwd * 0.045f, -0.15f, 0.42f) : Mth.clamp((s.fwd - 3.5f) * 0.05f, 0, 0.14f);
        s.goal[LEAN] = lean;
        s.goal[BANK] = Mth.clamp(s.turn * (fly ? 0.0025f : 0.0008f), -0.35f, 0.35f);
        s.goal[FLY] = fly ? 1 : 0;
        s.goal[SIDE] = Mth.clamp(-s.airSide * 0.06f - s.turn * 0.0018f, -0.35f, 0.35f);
        s.goal[HAT_PITCH] = Mth.clamp(airF * 0.03f, -0.1f, 0.35f) + fall * 0.25f - rise * 0.3f;
        s.goal[HAT_ROLL] = Mth.clamp(-s.airSide * 0.04f - s.turn * 0.0015f, -0.3f, 0.3f);
        s.goal[BRIM] = -fall * 0.5f + rise * 0.4f - Math.max(0, airF) * 0.012f;
        s.goal[WING] = Mth.clamp(airF * 0.04f, -0.1f, 0.45f) + fall * 0.3f;
        for (int j = 0; j < sub; j++) {
            spring(s, LEAN, h, 1.4f, 0.55f);
            spring(s, BANK, h, 1.2f, 0.6f);
            spring(s, FLY, h, 1.6f, 0.75f);
            spring(s, SPREAD, h, 1.5f, 0.35f);
            spring(s, RECOIL, h, 1.8f, 0.32f);
            spring(s, CLICK, h, 2.2f, 0.4f);
            spring(s, SIDE, h, 1.2f, 0.55f);
            spring(s, HAT_PITCH, h, 1.5f, 0.3f);
            spring(s, HAT_ROLL, h, 1.3f, 0.35f);
            spring(s, BRIM, h, 2.2f, 0.28f);
            spring(s, WING, h, 1.1f, 0.4f);
            spring(s, SQUAT, h, 2.4f, 0.45f);
            spring(s, CAST_X, h, 3.2f, 0.55f);
            spring(s, CAST_Y, h, 3.2f, 0.55f);
            spring(s, TWIST, h, 2.2f, 0.5f);
            spring(s, BIND, h, 2.0f, 0.6f);
        }
        return s;
    }

    private interface Goal {
        float at(int row);
    }

    private static void chain(float[] a, float[] v, int n, int sub, float h, float age, float gravity, Goal goal, float topHz, float bottomHz) {
        float prevGoal = 0;
        for (int i = 0; i < n; i++) {
            float depth = n == 1 ? 1 : i / (float) (n - 1);
            float g = goal.at(i) + gravity + Mth.sin(age * 0.05f + i) * 0.006f;
            if (i > 0) g += 0.5f * (a[i - 1] - prevGoal);
            prevGoal = g;
            float w = Mth.TWO_PI * Mth.lerp(depth, topHz, bottomHz), zeta = 0.45f;
            for (int j = 0; j < sub; j++) {
                v[i] += (w * w * (g - a[i]) - 2 * zeta * w * v[i]) * h;
                a[i] += v[i] * h;
            }
            a[i] = Mth.clamp(a[i], -0.9f, 1.52f);
        }
    }

    private static void spring(State s, int i, float h, float hz, float zeta) {
        float w = Mth.TWO_PI * hz;
        s.vel[i] += (w * w * (s.goal[i] - s.pos[i]) - 2 * zeta * w * s.vel[i]) * h;
        s.pos[i] += s.vel[i] * h;
    }
}
