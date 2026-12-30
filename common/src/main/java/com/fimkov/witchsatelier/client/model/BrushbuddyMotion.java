package com.fimkov.witchsatelier.client.model;

import com.fimkov.witchsatelier.entity.BrushbuddyEntity;
import com.fimkov.witchsatelier.entity.BrushbuddyEntity.Act;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

/**
 * How one Brushbuddy stands from frame to frame. Every joint hangs on a damped spring: an act or a mood only says where
 * the joints would like to be, so one pose flows into the next with weight and overshoot. The long tail keeps its heading
 * in the world when the body turns and catches up length by length, softer the further out. Kept on the entity itself, so
 * nothing is looked up and it goes when the entity goes.
 */
public final class BrushbuddyMotion {
    /** Lengths of the tail. */
    public static final int TAIL = 9;
    static final int ROOT_Y = 0, ROOT_YAW = 1, BODY_Y = 2, BODY_Z = 3, BODY_PITCH = 4, BODY_YAW = 5, BODY_ROLL = 6, SQUASH = 7, PUFF = 8,
            HEAD_Y = 9, HEAD_Z = 10, HEAD_PITCH = 11, HEAD_YAW = 12, HEAD_TILT = 13, NECK = 14, JAW = 15, EYE_L = 16, EYE_R = 17,
            GAZE_X = 18, GAZE_Y = 19, PUPIL = 20, SMILE = 21, ARM_L = 22, ARM_R = 23, PAW_L = 24, PAW_R = 25, LEG_L = 26, LEG_R = 27,
            FOOT_L = 28, FOOT_R = 29, LEGS_OUT = 30, FUR = 31, GAIT = 32, TAIL_ROLL = 33, TAIL_PITCH = 34, TAIL_YAW = TAIL_PITCH + TAIL,
            COUNT = TAIL_YAW + TAIL;

    /** Stiffness per tick squared and damping ratio of each joint. */
    private static final float[] K = new float[COUNT], Z = new float[COUNT];

    private static void joint(float k, float z, int... which) {
        for (int i : which) { K[i] = k; Z[i] = z; }
    }

    static {
        joint(0.10f, 0.72f, ROOT_YAW, BODY_Y, BODY_Z, BODY_PITCH, BODY_YAW, BODY_ROLL, LEGS_OUT);
        joint(0.55f, 0.8f, ROOT_Y);
        joint(0.20f, 0.36f, SQUASH);
        joint(0.20f, 0.45f, PUFF);
        joint(0.13f, 0.62f, HEAD_Y, HEAD_Z, HEAD_PITCH, HEAD_YAW);
        joint(0.08f, 0.55f, HEAD_TILT);
        joint(0.12f, 0.5f, NECK);
        joint(0.12f, 0.8f, JAW);
        joint(0.9f, 0.9f, EYE_L, EYE_R);
        joint(0.5f, 0.8f, GAZE_X, GAZE_Y);
        joint(0.14f, 0.5f, PUPIL);
        joint(0.2f, 0.8f, SMILE);
        joint(0.16f, 0.7f, ARM_L, ARM_R, PAW_L, PAW_R, LEG_L, LEG_R, FOOT_L, FOOT_R);
        joint(0.09f, 0.33f, FUR, TAIL_ROLL);
        joint(0.14f, 0.85f, GAIT);
        for (int i = 0; i < TAIL; i++) joint(0.095f - i * 0.005f, 0.6f - i * 0.022f, TAIL_PITCH + i, TAIL_YAW + i);
    }

    private final float[] x = new float[COUNT], v = new float[COUNT], want = new float[COUNT], add = new float[COUNT];
    private float age = Float.NaN, bodyYaw, lastT;
    private double lastVy;
    private boolean grounded = true;
    private float blinkAt, tiltSide = 1, tiltUntil, gazeUntil, gazeX, gazeY;
    private float still;
    private int seed;
    /** The chest's rise and fall. */
    float breath;
    /** Whether the tail rests on the floor it stands on. */
    boolean lies = true;

    /** Where it rides, for one that does. */
    public enum Seat { NONE, SHOULDER, BRIM }

    /** For one that rides on a witch: how she moves, in place of the entity's own movement. */
    public Vec3 carried;
    public Seat seat = Seat.NONE;

    public static BrushbuddyMotion of(BrushbuddyEntity e) {
        if (e.motion instanceof BrushbuddyMotion m) return m;
        BrushbuddyMotion m = new BrushbuddyMotion();
        m.seed = e.getId();
        e.motion = m;
        return m;
    }

    float at(int joint) {
        return x[joint] + add[joint];
    }

    float eye(int joint) {
        return Mth.clamp(x[joint], 0, 1.18f);
    }

    private static float ramp(float t, float from, float to) {
        float u = Mth.clamp((t - from) / (to - from), 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** Up over {@code in} ticks from {@code from}, held, and down again by {@code to}. */
    private static float hold(float t, float from, float in, float to, float out) {
        return ramp(t, from, from + in) * (1 - ramp(t, to - out, to));
    }

    private boolean passes(float t, float at) {
        return lastT < at && t >= at;
    }

    /** The tail's bends from the rump out: how far each length turns up (or aside) from the one before it. */
    private void tail(int from, float share, float... bends) {
        for (int i = 0; i < TAIL; i++) want[from + i] = Mth.lerp(share, want[from + i], bends[Math.min(i, bends.length - 1)]);
    }

    private void kick(int from, float by) {
        for (int i = 0; i < TAIL; i++) v[from + i] += by * (0.4f + i * 0.12f);
    }

    BrushbuddyMotion step(BrushbuddyEntity e, float swing, float amount, float now, float headYaw, float headPitch) {
        // a mirror, a window or the inventory may draw it a hair earlier than the frame did: the same moment
        if (now <= age && age - now < 2) return this;
        boolean first = Float.isNaN(age) || now < age || now - age > 20;
        float dt = first ? 0 : Math.min(now - age, 3);
        float turned = first ? 0 : Mth.clamp(Mth.wrapDegrees(e.yBodyRot - bodyYaw), -60, 60);
        float turn = dt > 0 ? turned / dt : 0;
        age = now;
        bodyYaw = e.yBodyRot;

        Act act = e.act();
        float t = now - e.actSince;
        if (t < lastT) lastT = -1;
        boolean perched = seat != Seat.NONE;
        boolean sit = perched || act == Act.WATCH || act == Act.PREEN || act == Act.EAT || act == Act.NONE && e.isInSittingPose();
        boolean asleep = act == Act.SLEEP;
        float side = (seed & 1) == 0 ? 1 : -1;

        Arrays.fill(want, 0);
        Arrays.fill(add, 0);
        float slow = Mth.sin(now * 0.035f + seed), slower = Mth.sin(now * 0.021f + seed * 1.7f);

        // -------------------------------------------------------------------------------- standing, the ground of it all
        breath = Mth.sin(now * (asleep ? 0.075f : 0.13f) + seed) * (asleep ? 1.6f : 1);
        want[EYE_L] = want[EYE_R] = 1;
        want[HEAD_YAW] = Mth.clamp(headYaw, -75, 75) * Mth.DEG_TO_RAD;
        want[HEAD_PITCH] = Mth.clamp(headPitch, -40, 40) * Mth.DEG_TO_RAD * 0.8f;
        want[BODY_ROLL] = slower * 0.015f;
        want[FUR] = breath * 0.05f;
        // up from the rump, over, along the ground and up again at the end: the wave of the manga's sheet
        tail(TAIL_PITCH, 1, 0.28f, 0.3f, -0.12f, -0.5f, -0.42f, 0.1f, 0.5f, 0.5f, 0.36f);
        for (int i = 0; i < TAIL; i++) {
            want[TAIL_PITCH + i] += Mth.sin(now * 0.05f - i * 0.7f + seed) * 0.035f * (0.4f + i * 0.12f);
            want[TAIL_YAW + i] = Mth.sin(now * 0.033f - i * 0.55f + seed * 1.3f) * 0.08f + side * (i < 3 ? 0.02f : 0.11f);
        }

        // curiosity: the head tips to one side, and after a while to the other
        if (now > tiltUntil || tiltUntil - now > 300) {
            tiltSide = -tiltSide;
            tiltUntil = now + 50 + e.getRandom().nextInt(90);
        }
        boolean curious = act == Act.WATCH || act == Act.SNIFF;
        want[HEAD_TILT] = tiltSide * (curious ? 0.24f : 0.05f) + want[HEAD_YAW] * 0.1f;
        want[NECK] = curious ? 0.09f : slow * 0.012f;
        // the eyes go first and the head follows; now and then they wander by themselves
        if (now > gazeUntil || gazeUntil - now > 300) {
            gazeUntil = now + 25 + e.getRandom().nextInt(70);
            boolean ahead = e.getRandom().nextInt(3) > 0;
            gazeX = ahead ? 0 : e.getRandom().nextFloat() - 0.5f;
            gazeY = ahead ? 0 : (e.getRandom().nextFloat() - 0.6f) * 0.6f;
        }
        want[GAZE_X] = gazeX - (want[HEAD_YAW] - x[HEAD_YAW]) * 1.4f;
        want[GAZE_Y] = gazeY + (want[HEAD_PITCH] - x[HEAD_PITCH]) * 1.4f;
        if (curious) want[PUPIL] = 0.14f;

        if (sit) {
            want[BODY_PITCH] = -1.15f;
            want[BODY_Y] = 3.9f;
            want[BODY_Z] = 1.2f;
            want[HEAD_Y] = 1;
            want[HEAD_Z] = -1.9f;
            want[PAW_L] = want[PAW_R] = 1 + breath * 0.03f;
            want[LEGS_OUT] = 1.1f;
            // wound about its own feet
            tail(TAIL_PITCH, 1, 0, 0, 0, 0, 0, 0, 0, 0.12f, 0.2f);
            tail(TAIL_YAW, 1, side * 0.95f, side * 0.62f, side * 0.5f, side * 0.5f, side * 0.5f, side * 0.48f, side * 0.45f, side * (0.4f + slow * 0.12f), side * (0.3f + slow * 0.2f));
        }
        // ------------------------------------------------------------------------------------------------- scurrying
        Vec3 move = carried != null ? carried : e.isPassenger() ? Vec3.ZERO : e.position().subtract(e.xo, e.yo, e.zo);
        want[GAIT] = perched || sit || asleep ? 0 : Mth.clamp(amount * 1.5f, 0, 1.1f);
        float go = Mth.clamp(x[GAIT], 0, 1.2f), ph = swing * 1.5f;
        if (go > 0.02f) {
            // quick little legs under a body that humps along, and the hump runs on out through the tail
            add[BODY_Y] = -Math.abs(Mth.sin(ph)) * 2.1f * go;
            add[BODY_PITCH] = Mth.sin(ph * 2 + 0.6f) * 0.09f * go;
            add[HEAD_PITCH] = -Mth.sin(ph * 2 + 0.1f) * 0.06f * go;
            add[HEAD_TILT] = Mth.sin(ph) * 0.045f * go;
            add[NECK] = Mth.sin(ph * 2 - 0.6f) * 0.035f * go;
            add[ARM_L] = Mth.cos(ph) * 0.9f * go;
            add[ARM_R] = Mth.cos(ph + Mth.PI) * 0.9f * go;
            add[LEG_L] = Mth.cos(ph + 2.7f) * 0.85f * go;
            add[LEG_R] = Mth.cos(ph - 0.44f) * 0.85f * go;
            add[FOOT_L] = Math.max(0, Mth.sin(ph + 2.7f)) * go;
            add[FOOT_R] = Math.max(0, Mth.sin(ph - 0.44f)) * go;
            tail(TAIL_PITCH, Math.min(1, go), 0.22f, 0.1f, -0.08f, -0.1f, -0.06f, 0, 0.06f, 0.12f, 0.14f);
            for (int i = 0; i < TAIL; i++) {
                add[TAIL_PITCH + i] = Mth.sin(ph * 2 - i * 0.85f) * 0.11f * go * (0.6f + i * 0.06f);
                add[TAIL_YAW + i] = Mth.sin(ph - i * 0.6f) * 0.06f * go;
            }
        }
        want[BODY_ROLL] += Mth.clamp(turn * 0.03f, -0.6f, 0.6f) * 0.25f * go;
        // the body turns and the tail stays where it was, then comes after
        if (!perched) for (int i = 0; i < 4; i++) x[TAIL_YAW + i] = Mth.clamp(x[TAIL_YAW + i] + turned * Mth.DEG_TO_RAD * 0.24f, -1.3f, 1.3f);

        // ----------------------------------------------------------------------------------------- in the air, and down
        // one that has only just come into sight is not told to be on the ground until it moves: hanging still, it stands
        still = Math.abs(move.y) < 1e-3 ? still + dt : 0;
        boolean ground = perched || e.onGround() || e.isInWater() || e.isPassenger() || still > 3 || first && still == 0 && move.y == 0;
        lies = !perched && ground && !e.isInWater() && x[ROOT_Y] > -0.6f;
        double vy = move.y;
        if (!ground) {
            float fall = Mth.clamp((float) -vy, -0.6f, 1);
            want[SQUASH] = -0.1f - Math.abs(fall) * 0.16f;
            want[NECK] = 0.1f * Math.abs(fall);
            for (int i = 0; i < TAIL; i++) want[TAIL_PITCH + i] = fall * (i == 0 ? 1.0f : 0.1f);
            want[ARM_L] = want[ARM_R] = -0.9f;
            want[LEG_L] = want[LEG_R] = 0.8f;
            want[FUR] -= fall * 0.7f;
            want[HEAD_PITCH] += 0.2f;
            want[EYE_L] = want[EYE_R] = 1.12f;
            want[PUPIL] = -0.25f * Math.max(0, fall);
        } else if (!grounded && !first) {
            float hit = Mth.clamp((float) -lastVy, 0, 1);
            v[SQUASH] += 0.09f + hit * 0.2f;
            v[HEAD_Y] += 0.3f + hit * 0.9f;
            v[FUR] += 0.1f + hit * 0.25f;
            kick(TAIL_PITCH, -0.03f - hit * 0.08f);
        }
        if (perched) {
            // she lands or starts, it takes the jolt
            float jolt = Mth.clamp((float) (vy - lastVy), -0.5f, 0.5f);
            v[SQUASH] += Math.max(0, jolt) * 0.25f * dt;
            v[TAIL_PITCH + 7] -= jolt * 0.35f * dt;
            v[TAIL_PITCH + 8] -= jolt * 0.35f * dt;
        }
        grounded = ground;
        lastVy = vy;

        act(act, t, now, dt, side, slow);
        // whatever else it is about, up there its tail keeps its hold
        if (seat == Seat.SHOULDER) {
            // round behind her neck and over the other shoulder, like a scarf
            tail(TAIL_PITCH, 1, 0, 0, 0, 0, 0, 0, -0.3f, -0.4f, -0.2f + slow * 0.12f);
            tail(TAIL_YAW, 1, -0.75f, -0.55f, -0.25f, 0, 0, -0.25f, -0.55f, -0.55f, -0.3f + slower * 0.1f);
        } else if (seat == Seat.BRIM) {
            // round behind the crown of the hat
            tail(TAIL_PITCH, 1, 0, 0, 0, 0, 0, 0, 0.05f, 0.1f, 0.15f + slow * 0.1f);
            tail(TAIL_YAW, 1, -0.2f, -0.35f, -0.38f, -0.36f, -0.34f, -0.32f, -0.3f, -0.3f, -0.2f + slower * 0.1f);
        }

        // eyes: a blink now and then, sometimes two
        if (now > blinkAt || blinkAt - now > 300) blinkAt = now + (e.getRandom().nextInt(5) == 0 ? 7 : 50 + e.getRandom().nextInt(80));
        if (blinkAt - now < 3) want[EYE_L] = want[EYE_R] = 0;

        // each length of the tail is thrown by the one it hangs from
        for (int i = 1; i < TAIL; i++) {
            want[TAIL_PITCH + i] -= v[TAIL_PITCH + i - 1] * 0.7f;
            want[TAIL_YAW + i] -= (v[TAIL_YAW + i - 1] + (i < 4 ? v[ROOT_YAW] * 0.5f : 0)) * 0.7f;
        }
        want[FUR] += v[HEAD_PITCH] * 1.2f + v[SQUASH] * 0.8f + v[HEAD_Y] * 0.1f;

        if (first) {
            System.arraycopy(want, 0, x, 0, COUNT);
            Arrays.fill(v, 0);
        } else {
            int n = Math.max(1, Mth.ceil(dt / 0.5f));
            float h = dt / n;
            for (int j = 0; j < n; j++) for (int i = 0; i < COUNT; i++) {
                v[i] += (K[i] * (want[i] - x[i]) - 2 * Z[i] * Mth.sqrt(K[i]) * v[i]) * h;
                x[i] += v[i] * h;
            }
        }
        lastT = t;
        return this;
    }

    private void act(Act act, float t, float now, float dt, float side, float slow) {
        switch (act) {
            case SLEEP -> {
                // wound up in its own tail, the chin on the end of it
                want[BODY_PITCH] = -0.05f;
                want[BODY_Y] = 4.0f;
                want[BODY_YAW] = -side * 0.12f;
                want[BODY_ROLL] = 0;
                want[SQUASH] = 0.12f;
                want[HEAD_YAW] = side * 0.2f;
                want[HEAD_PITCH] = 0.1f + breath * 0.02f;
                want[HEAD_TILT] = side * 0.1f;
                want[HEAD_Y] = -1.8f + breath * 0.15f;
                want[HEAD_Z] = 0.5f;
                want[NECK] = -0.16f;
                want[ARM_L] = want[ARM_R] = 0;
                want[PAW_L] = want[PAW_R] = 0;
                want[LEGS_OUT] = 0.2f;
                want[EYE_L] = want[EYE_R] = 0;
                want[SMILE] = 1;
                tail(TAIL_PITCH, 1, 0);
                tail(TAIL_YAW, 1, side * 1.05f, side * 0.6f, side * 0.45f, side * 0.4f, side * 0.45f, side * 0.5f, side * 0.5f, side * 0.45f, side * 0.4f);
                // the end of the tail stirs at a dream
                if (now % 170 < dt) { v[TAIL_PITCH + 7] += 0.09f; v[TAIL_PITCH + 8] += 0.12f; }
            }
            case WAKE -> {
                float bow = hold(t, 8, 12, 36, 8), yawn = hold(t, 26, 10, 54, 9), up = ramp(t, 0, 10);
                want[BODY_Y] = 4.2f * (1 - up) + bow * 0.8f;
                want[BODY_PITCH] = bow * 0.4f - yawn * 0.22f;
                want[BODY_Z] = bow * 2;
                want[SQUASH] = -bow * 0.12f + yawn * 0.05f;
                want[ARM_L] = want[ARM_R] = -bow * 1.05f;
                want[LEG_L] = want[LEG_R] = bow * 0.3f;
                want[HEAD_PITCH] = -bow * 0.2f - yawn * 0.42f;
                want[HEAD_YAW] *= 1 - Math.max(bow, yawn);
                want[HEAD_TILT] = yawn * 0.14f;
                want[NECK] = yawn * 0.16f - bow * 0.06f;
                want[JAW] = yawn;
                want[EYE_L] = want[EYE_R] = Math.min(ramp(t, 10, 26), 1 - yawn) * 0.8f + ramp(t, 54, 60) * 0.2f;
                // the whole tail stretches out and quivers up into a hook
                tail(TAIL_PITCH, bow, 0.75f, 0.2f, 0.1f, 0.05f, 0, 0, -0.1f, -0.25f, -0.35f);
                tail(TAIL_YAW, bow, 0);
            }
            case SNIFF -> {
                float down = hold(t, 0, 8, 38, 8), pulse = Math.max(0, Mth.sin(t * 0.62f));
                want[BODY_PITCH] = 0.12f * down;
                want[BODY_Z] = -1.4f * down;
                want[HEAD_Z] = -1.8f * down - pulse * 0.45f * down;
                want[HEAD_PITCH] += (0.24f + pulse * 0.06f) * down;
                want[HEAD_Y] = 1.5f * down;
                want[NECK] = (0.04f + pulse * 0.04f) * down;
                want[ARM_R] = -0.5f * down;
                tail(TAIL_PITCH, down, 0.4f, 0.22f, 0.1f, 0, -0.1f, -0.15f, -0.1f, 0.15f, 0.3f);
            }
            case DIP -> {
                // the nose goes in first; then it turns about and lets the end of its tail down into the ink, looking back
                float nose = hold(t, 0, 8, 20, 6), about = hold(t, 17, 10, 56, 10), dunk = hold(t, 26, 7, 45, 5);
                want[HEAD_YAW] = about * 0.95f;
                want[HEAD_PITCH] = nose * 0.6f + dunk * 0.1f;
                want[HEAD_Z] = -nose * 2;
                want[HEAD_Y] = nose * 3;
                want[HEAD_TILT] = about * 0.2f;
                want[BODY_PITCH] = nose * 0.26f - dunk * 0.12f;
                want[ROOT_YAW] = about * Mth.PI;
                // up, over and down, as a brush goes into its well
                tail(TAIL_PITCH, about, 1.1f, 0.1f, -0.3f, -0.55f, -0.65f, -0.55f, -0.4f, -0.15f, 0);
                want[TAIL_PITCH] += about * (1 - dunk) * 0.4f;
                tail(TAIL_YAW, about, 0);
                want[EYE_L] = want[EYE_R] = nose > 0.6f ? 0 : 1;
                if (passes(t, 46)) kick(TAIL_PITCH, 0.05f);
            }
            case EAT -> {
                // the fruit in both paws, eyes shut for joy, and nibbling
                float in = hold(t, 0, 8, 56, 8), chew = Mth.sin(t * 0.75f);
                want[PAW_L] = want[PAW_R] = Mth.lerp(in, 1, 1.5f);
                want[ARM_L] = want[ARM_R] = -0.55f * in;
                // the tail to one side, out of the way
                tail(TAIL_YAW, in, side * 0.6f, side * 0.4f, side * 0.32f, side * 0.28f, side * 0.2f, side * 0.05f, -side * 0.1f, -side * 0.25f, -side * 0.3f);
                want[HEAD_PITCH] = (0.24f + chew * 0.05f) * in;
                want[HEAD_YAW] *= 1 - in;
                want[HEAD_TILT] = slow * 0.1f * in;
                want[NECK] = chew * 0.025f * in;
                want[SQUASH] = chew * 0.018f * in;
                want[JAW] = (0.2f + 0.25f * Math.max(0, chew)) * in;
                want[EYE_L] = want[EYE_R] = 1 - in;
                want[SMILE] = in;
            }
            case HOP -> {
                float crouch = hold(t, 0, 4, 7, 3), air = Mth.clamp((t - 5.5f) / 9, 0, 1);
                boolean up = air > 0 && air < 1;
                want[ROOT_Y] = -4 * 9f * air * (1 - air);
                want[SQUASH] = crouch * 0.26f - (up ? 0.12f : 0);
                want[NECK] = up ? 0.12f : -crouch * 0.08f;
                want[BODY_PITCH] = up ? -0.45f + air * 0.5f : crouch * 0.05f;
                want[ARM_L] = want[ARM_R] = up ? -1.2f : 0;
                want[LEG_L] = want[LEG_R] = up ? 0.7f : 0;
                want[EYE_L] = want[EYE_R] = t > 5 && t < 19 ? 0 : 1;
                want[SMILE] = 1;
                want[HEAD_PITCH] = -0.22f;
                tail(TAIL_PITCH, up ? 1 : 0, 0.5f, 0.2f, 0.1f, 0, -0.1f, -0.1f, -0.1f, -0.1f, -0.1f);
                if (passes(t, 14.5f)) { v[SQUASH] += 0.15f; v[HEAD_Y] += 0.6f; v[FUR] += 0.2f; kick(TAIL_PITCH, -0.04f); }
            }
            case PET -> {
                float in = hold(t, 0, 7, 46, 8), stroke = Mth.sin(t * 0.24f);
                want[EYE_L] = want[EYE_R] = 1 - in;
                want[SMILE] = in;
                want[HEAD_PITCH] = -0.14f * in + stroke * 0.07f * in;
                want[HEAD_YAW] *= 1 - in * 0.6f;
                want[HEAD_TILT] = 0.17f * in + stroke * 0.05f * in;
                want[HEAD_Y] = 0.5f * in + stroke * 0.5f * in;
                want[NECK] = 0.08f * in - stroke * 0.05f * in;
                want[BODY_ROLL] = 0.09f * in;
                want[SQUASH] = 0.04f * in + stroke * 0.035f * in;
                want[PUFF] = 0.15f * in;
                // the tail comes up and sways, slowly
                if (seat == Seat.NONE) {
                    tail(TAIL_PITCH, in * 0.8f, 0.7f, 0.25f, 0.1f, 0.05f, -0.05f, -0.15f, -0.25f, -0.3f, -0.3f);
                    for (int i = 0; i < TAIL; i++) want[TAIL_YAW + i] = Mth.lerp(in, want[TAIL_YAW + i], Mth.sin(t * 0.16f - i * 0.4f) * 0.13f);
                }
            }
            case SHAKE -> {
                // gathers itself, then rolls from the nose out to the end of the tail, each part a beat behind the one before
                float env = hold(t, 5, 4, 32, 14), w = 0.8f;
                want[SQUASH] = hold(t, 0, 4, 9, 4) * 0.16f;
                add[HEAD_TILT] = Mth.sin((t - 5) * w) * 0.2f * env;
                add[BODY_ROLL] = Mth.sin((t - 6.2f) * w) * 0.2f * env;
                tail(TAIL_PITCH, env, 0.3f, 0.1f, 0, -0.05f, -0.1f, -0.05f, 0, 0.1f, 0.1f);
                for (int i = 0; i < TAIL; i++) add[TAIL_YAW + i] = Mth.sin((t - 7 - i * 0.7f) * w) * 0.2f * env;
                want[TAIL_ROLL] = Mth.sin((t - 7) * w) * 0.9f * env;
                want[EYE_L] = want[EYE_R] = 1 - env;
                want[PUFF] = env * 0.25f + ramp(t, 26, 32) * (1 - ramp(t, 36, 40)) * 0.55f;
                want[HEAD_PITCH] = 0.12f * env;
            }
            case PUFF -> {
                // every hair on end and the tail straight up, hooked at the top
                float big = 1 - ramp(t, 24, 38);
                want[PUFF] = big * 1.1f;
                want[BODY_Y] = -0.7f * big;
                want[BODY_PITCH] = 0.1f * big;
                want[HEAD_Y] = 1.6f * big;
                want[HEAD_Z] = 1.2f * big;
                want[NECK] = -0.1f * big;
                want[EYE_L] = want[EYE_R] = 1 + 0.17f * big;
                want[PUPIL] = -0.42f * big;
                want[LEGS_OUT] = -0.2f * big;
                tail(TAIL_PITCH, big, 1.05f, 0.32f, 0.12f, 0.05f, 0, -0.1f, -0.25f, -0.4f, -0.5f);
                tail(TAIL_YAW, big, 0);
                if (passes(t, 0.01f)) { v[SQUASH] -= 0.12f; v[PUFF] += 0.35f; v[ROOT_Y] -= 1.6f; }
            }
            case PREEN -> {
                // the end of its tail brought up before it, held in both paws and nibbled smooth
                float in = hold(t, 0, 14, 72, 12), comb = Mth.sin(t * 0.2f);
                tail(TAIL_PITCH, in, 0, 0, 0, 0, 0, 0.05f, 0.14f, 0.22f + comb * 0.05f, 0.25f);
                tail(TAIL_YAW, in, side * 1.0f, side * 0.72f, side * 0.58f, side * 0.56f, side * 0.55f, side * 0.5f, side * 0.3f, side * 0.1f, 0);
                want[PAW_L] = want[PAW_R] = Mth.lerp(in, 1, 0.75f + comb * 0.12f);
                want[HEAD_YAW] = Mth.lerp(in, want[HEAD_YAW], -side * 0.12f + comb * 0.12f);
                want[HEAD_PITCH] = Mth.lerp(in, want[HEAD_PITCH], 0.34f + comb * 0.1f);
                want[HEAD_TILT] = side * 0.12f * in;
                want[GAZE_Y] = 0.4f * in;
                want[EYE_L] = want[EYE_R] = 1 - 0.35f * in;
            }
            default -> { }
        }
    }
}
