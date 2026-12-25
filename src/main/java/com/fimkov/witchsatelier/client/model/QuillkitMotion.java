package com.fimkov.witchsatelier.client.model;

import com.fimkov.witchsatelier.entity.QuillkitEntity;
import com.fimkov.witchsatelier.entity.QuillkitEntity.Act;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * How one Quillkit stands from frame to frame. Every joint hangs on a damped spring: an act or a mood only says where the
 * joints would like to be, so one pose flows into the next with weight and overshoot, and ears, fur, tail and feather,
 * softer the further out they are, trail behind the body and settle after it. Kept on the entity itself, so nothing is
 * looked up and it goes when the entity goes.
 */
public final class QuillkitMotion {
    static final int ROOT_Y = 0, ROOT_YAW = 1, BODY_Y = 2, BODY_Z = 3, BODY_PITCH = 4, BODY_YAW = 5, BODY_ROLL = 6, SQUASH = 7, PUFF = 8,
            HEAD_Y = 9, HEAD_Z = 10, HEAD_PITCH = 11, HEAD_YAW = 12, HEAD_TILT = 13, JAW = 14, NOSE = 15, EYE_L = 16, EYE_R = 17,
            EAR_L = 18, EAR_R = 19, EAR_SPREAD = 20, EARTIP = 21, TAIL1 = 22, TAIL2 = 23, TAIL3 = 24, TAIL_YAW = 25, TAIL_YAW2 = 26,
            VANE1 = 27, VANE2 = 28, VANE_YAW = 29, VANE_ROLL = 30, ARM_L = 31, ARM_R = 32, PAW_L = 33, PAW_R = 34, LEG_L = 35, LEG_R = 36,
            FOOT_L = 37, FOOT_R = 38, LEGS_UP = 39, LEGS_OUT = 40, FUR = 41, FUR_SIDE = 42, GAIT = 43, COUNT = 44;

    /** Stiffness per tick squared and damping ratio of each joint. */
    private static final float[] K = new float[COUNT], Z = new float[COUNT];

    private static void joint(float k, float z, int... which) {
        for (int i : which) { K[i] = k; Z[i] = z; }
    }

    static {
        joint(0.10f, 0.75f, ROOT_YAW, BODY_Y, BODY_Z, BODY_PITCH, BODY_YAW, BODY_ROLL, LEGS_UP, LEGS_OUT);
        joint(0.55f, 0.8f, ROOT_Y);
        joint(0.22f, 0.38f, SQUASH);
        joint(0.20f, 0.5f, PUFF);
        joint(0.13f, 0.68f, HEAD_Y, HEAD_Z, HEAD_PITCH, HEAD_YAW);
        joint(0.08f, 0.6f, HEAD_TILT);
        joint(0.12f, 0.8f, JAW);
        joint(0.30f, 0.6f, NOSE);
        joint(0.9f, 0.9f, EYE_L, EYE_R);
        joint(0.12f, 0.42f, EAR_L, EAR_R, EAR_SPREAD);
        joint(0.09f, 0.34f, EARTIP);
        joint(0.09f, 0.55f, TAIL1, TAIL_YAW);
        joint(0.07f, 0.48f, TAIL2, TAIL_YAW2);
        joint(0.06f, 0.44f, TAIL3);
        joint(0.05f, 0.38f, VANE1, VANE_YAW, VANE_ROLL);
        joint(0.04f, 0.34f, VANE2);
        joint(0.16f, 0.7f, ARM_L, ARM_R, PAW_L, PAW_R, LEG_L, LEG_R, FOOT_L, FOOT_R);
        joint(0.09f, 0.33f, FUR, FUR_SIDE);
        joint(0.14f, 0.85f, GAIT);
    }

    private final float[] x = new float[COUNT], v = new float[COUNT], want = new float[COUNT], add = new float[COUNT];
    private float age = Float.NaN, bodyYaw, lastT;
    private double lastVy;
    private boolean grounded = true;
    private float blinkAt, tiltSide = 1, tiltUntil;
    private int seed;
    /** The chest's rise and fall, -1 to 1. */
    float breath;

    /** For one that rides on a witch: how she moves, in place of the entity's own movement. */
    public Vec3 carried;
    /** For one that rides: it keeps its seat and nothing of the ground's gait shows. */
    public boolean perched;

    public static QuillkitMotion of(QuillkitEntity e) {
        if (e.motion instanceof QuillkitMotion m) return m;
        QuillkitMotion m = new QuillkitMotion();
        m.seed = e.getId();
        e.motion = m;
        return m;
    }

    float at(int joint) {
        return x[joint] + add[joint];
    }

    float eye(int joint) {
        return Mth.clamp(x[joint], 0, 1.15f);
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

    QuillkitMotion step(QuillkitEntity e, float swing, float amount, float now, float headYaw, float headPitch) {
        boolean first = Float.isNaN(age) || now < age || now - age > 20;
        float dt = first ? 0 : Math.min(now - age, 3);
        if (!first && dt == 0) return this;
        float turn = dt > 0 ? Mth.wrapDegrees(e.yBodyRot - bodyYaw) / dt : 0;
        age = now;
        bodyYaw = e.yBodyRot;

        Act act = e.act();
        float t = now - e.actSince;
        if (t < lastT) lastT = -1;
        boolean sit = perched || act == Act.WATCH || act == Act.PREEN || act == Act.NONE && e.isInSittingPose();
        boolean asleep = act == Act.SLEEP;

        java.util.Arrays.fill(want, 0);
        java.util.Arrays.fill(add, 0);
        float slow = Mth.sin(now * 0.035f + seed), slower = Mth.sin(now * 0.021f + seed * 1.7f);

        // -------------------------------------------------------------------------------- standing, the ground of it all
        breath = Mth.sin(now * (asleep ? 0.075f : 0.13f) + seed) * (asleep ? 1.7f : 1);
        want[EYE_L] = want[EYE_R] = 1;
        want[HEAD_YAW] = Mth.clamp(headYaw, -75, 75) * Mth.DEG_TO_RAD;
        want[HEAD_PITCH] = Mth.clamp(headPitch, -40, 40) * Mth.DEG_TO_RAD * 0.9f;
        want[EAR_SPREAD] = 0.28f + slow * 0.03f;
        want[EAR_L] = 0.12f;
        want[EAR_R] = 0.12f;
        want[EARTIP] = 0.12f + breath * 0.02f;
        // an S: up from the rump, back over, the feather nodding outward like a plume in an inkwell
        want[TAIL1] = 0.75f + breath * 0.02f;
        want[TAIL2] = 0.45f;
        want[TAIL3] = 0.25f + slower * 0.05f;
        want[VANE1] = -0.35f + slow * 0.07f;
        want[VANE2] = -0.5f + slower * 0.09f;
        want[TAIL_YAW] = slower * 0.14f;
        want[TAIL_YAW2] = slower * 0.12f;
        want[VANE_YAW] = slow * 0.1f;
        want[BODY_ROLL] = slower * 0.018f;
        want[FUR] = breath * 0.05f;

        // curiosity: the head tips to one side, and after a while to the other
        if (now > tiltUntil) {
            tiltSide = -tiltSide;
            tiltUntil = now + 50 + e.getRandom().nextInt(90);
        }
        boolean curious = act == Act.WATCH || act == Act.SNIFF;
        want[HEAD_TILT] = tiltSide * (curious ? 0.3f : 0.07f) + want[HEAD_YAW] * 0.14f;
        if (curious) {
            want[EAR_L] = -0.12f - tiltSide * 0.1f;
            want[EAR_R] = -0.12f + tiltSide * 0.1f;
        }

        if (sit) {
            want[BODY_PITCH] = -0.4f;
            want[BODY_Z] = 0.8f;
            want[BODY_Y] = 1.1f;
            want[HEAD_Y] = 0.2f;
            want[HEAD_Z] = -0.8f;
            want[PAW_L] = want[PAW_R] = 0.16f + breath * 0.02f;
            want[LEG_L] = want[LEG_R] = 0.05f;
            want[LEGS_OUT] = 0.3f;
            want[TAIL1] = 0.1f;
            want[TAIL2] = 0.5f;
            want[TAIL3] = 0.55f;
            want[VANE1] = 0.1f + slow * 0.06f;
            want[VANE2] = -0.35f + slower * 0.08f;
        }

        // ------------------------------------------------------------------------------------------------- scurrying
        Vec3 move = carried != null ? carried : e.isPassenger() ? Vec3.ZERO : e.position().subtract(e.xo, e.yo, e.zo);
        float yaw = e.yBodyRot * Mth.DEG_TO_RAD;
        float ahead = (float) (-Mth.sin(yaw) * move.x + Mth.cos(yaw) * move.z);
        want[GAIT] = perched || sit || asleep ? 0 : Mth.clamp(amount * 1.5f, 0, 1.1f);
        float go = Mth.clamp(x[GAIT], 0, 1.2f), ph = swing * 1.15f;
        if (go > 0.02f) {
            // a little bound: the forepaws reach together, nearly, then the hind feet, and the back rocks between them
            add[BODY_Y] = -Math.abs(Mth.sin(ph)) * 1.7f * go;
            add[BODY_PITCH] = Mth.sin(ph * 2 + 0.6f) * 0.11f * go;
            add[HEAD_PITCH] = -Mth.sin(ph * 2 + 0.1f) * 0.06f * go;
            add[ARM_L] = Mth.cos(ph) * 0.95f * go;
            add[ARM_R] = Mth.cos(ph + 2.5f) * 0.95f * go;
            add[LEG_L] = Mth.cos(ph + 2.9f) * 0.75f * go;
            add[LEG_R] = Mth.cos(ph + 0.4f) * 0.75f * go;
            add[FOOT_L] = Math.max(0, Mth.sin(ph + 2.9f)) * go;
            add[FOOT_R] = Math.max(0, Mth.sin(ph + 0.4f)) * go;
            want[TAIL1] = Mth.lerp(go, want[TAIL1], 0.35f) + Mth.sin(ph * 2) * 0.12f * go;
            want[TAIL2] = Mth.lerp(go, want[TAIL2], 0.2f);
            want[TAIL3] = Mth.lerp(go, want[TAIL3], 0.1f);
            want[VANE1] = Mth.lerp(go, want[VANE1], -0.1f);
            want[VANE2] = Mth.lerp(go, want[VANE2], -0.15f);
            want[EAR_L] += 0.35f * go + Mth.sin(ph * 2 + 1) * 0.1f * go;
            want[EAR_R] += 0.35f * go + Mth.sin(ph * 2 + 1.3f) * 0.1f * go;
            want[EARTIP] += 0.3f * go;
        }
        // speed and turning press on whatever hangs loose
        float gust = Mth.clamp(ahead * 2.2f, -0.7f, 0.9f), lean = Mth.clamp(turn * 0.03f, -0.6f, 0.6f);
        want[FUR] += gust * 0.4f;
        want[FUR_SIDE] = lean;
        want[EARTIP] += Math.max(0, gust) * 0.5f;
        want[TAIL_YAW] += lean * 0.9f;
        want[TAIL_YAW2] += lean * 0.7f;
        want[VANE_YAW] += lean * 0.8f;
        want[VANE_ROLL] = lean * 0.6f;
        want[BODY_ROLL] += lean * 0.25f * go;

        // ----------------------------------------------------------------------------------------- in the air, and down
        boolean ground = perched || e.onGround() || e.isInWater() || e.isPassenger();
        double vy = move.y;
        if (!ground) {
            float fall = Mth.clamp((float) -vy, -0.6f, 1);
            want[SQUASH] = -0.1f - Math.abs(fall) * 0.18f;
            want[EAR_L] -= fall * 0.9f;
            want[EAR_R] -= fall * 0.9f;
            want[EAR_SPREAD] += Math.max(0, fall) * 0.5f;
            want[TAIL1] += fall * 0.9f;
            want[VANE1] += fall * 0.6f;
            want[ARM_L] = want[ARM_R] = -0.8f;
            want[LEG_L] = want[LEG_R] = 0.6f;
            want[LEGS_OUT] = 0.35f;
            want[FUR] -= fall * 0.7f;
            want[HEAD_PITCH] += 0.2f;
        } else if (!grounded && !first) {
            float hit = Mth.clamp((float) -lastVy, 0, 1);
            v[SQUASH] += 0.09f + hit * 0.2f;
            v[HEAD_Y] += 0.3f + hit * 0.9f;
            v[TAIL1] -= 0.08f + hit * 0.2f;
            v[EARTIP] += 0.08f + hit * 0.2f;
            v[FUR] += 0.1f + hit * 0.25f;
        }
        if (perched) {
            // she lands or starts, it takes the jolt
            float jolt = Mth.clamp((float) (vy - lastVy), -0.5f, 0.5f);
            v[SQUASH] += Math.max(0, jolt) * 0.25f * dt;
            v[TAIL1] -= jolt * 0.3f * dt;
            v[EARTIP] += jolt * 0.3f * dt;
        }
        grounded = ground;
        lastVy = vy;

        act(act, t, now, dt);

        // eyes: a blink now and then, sometimes two
        if (now > blinkAt) blinkAt = now + (e.getRandom().nextInt(5) == 0 ? 7 : 50 + e.getRandom().nextInt(80));
        if (blinkAt - now < 3) want[EYE_L] = want[EYE_R] = 0;

        // what trails is thrown by the joint it hangs from
        want[TAIL2] -= v[TAIL1] * 1.6f;
        want[TAIL3] -= v[TAIL1] * 1.4f;
        want[VANE1] -= (v[TAIL1] + v[TAIL2]) * 1.6f;
        want[VANE2] -= (v[TAIL1] + v[VANE1]) * 1.8f;
        want[VANE_YAW] -= (v[TAIL_YAW] + v[ROOT_YAW]) * 1.5f;
        want[VANE_ROLL] += v[TAIL_YAW] * 1.2f - v[BODY_ROLL] * 1.5f;
        want[EARTIP] += v[HEAD_PITCH] * 1.2f + v[HEAD_Y] * 0.12f;
        want[EAR_SPREAD] -= Math.abs(v[HEAD_TILT]) * 0.5f;
        want[FUR] += v[HEAD_PITCH] * 0.6f + v[SQUASH] * 0.6f;
        want[FUR_SIDE] -= v[BODY_ROLL] * 1.8f;

        if (first) {
            System.arraycopy(want, 0, x, 0, COUNT);
            java.util.Arrays.fill(v, 0);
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

    private void act(Act act, float t, float now, float dt) {
        switch (act) {
            case SLEEP -> {
                // a ball: down on the belly, nose round to the flank, the feather laid over it for a blanket
                want[BODY_PITCH] = 0.05f;
                want[BODY_Y] = 2.6f;
                want[BODY_Z] = 0;
                want[BODY_YAW] = -0.25f;
                want[BODY_ROLL] = 0;
                want[SQUASH] = 0.1f;
                want[HEAD_YAW] = 1.0f;
                want[HEAD_PITCH] = 0.32f + breath * 0.02f;
                want[HEAD_TILT] = 0.3f;
                want[HEAD_Y] = 1.6f;
                want[HEAD_Z] = 1.4f;
                want[LEGS_UP] = 1;
                want[LEGS_OUT] = 0.35f;
                want[PAW_L] = want[PAW_R] = 0;
                want[EAR_L] = want[EAR_R] = 1.3f;
                want[EAR_SPREAD] = 0.75f;
                want[EARTIP] = 0.35f;
                want[TAIL1] = -0.12f;
                want[TAIL2] = want[TAIL3] = 0;
                want[TAIL_YAW] = -1.0f;
                want[TAIL_YAW2] = -1.05f;
                want[VANE1] = 0.12f + breath * 0.03f;
                want[VANE2] = 0.05f;
                want[VANE_YAW] = -0.62f;
                want[EYE_L] = want[EYE_R] = 0;
                // an ear twitches at a dream
                if (now % 170 < dt) v[EAR_L] -= 0.16f;
                if (now % 170 >= 9 && now % 170 < 9 + dt) v[EAR_L] -= 0.1f;
            }
            case WAKE -> {
                float bow = hold(t, 8, 12, 36, 8), yawn = hold(t, 26, 10, 54, 9), up = ramp(t, 0, 10);
                want[LEGS_UP] = (1 - up);
                want[BODY_Y] = 2.6f * (1 - up) + bow * 0.6f;
                want[BODY_PITCH] = bow * 0.36f - yawn * 0.12f;
                want[BODY_Z] = bow * 1.6f;
                want[SQUASH] = -bow * 0.12f + yawn * 0.05f;
                want[ARM_L] = want[ARM_R] = -bow * 1.05f;
                want[LEG_L] = want[LEG_R] = bow * 0.25f;
                want[HEAD_PITCH] = -bow * 0.25f - yawn * 0.5f;
                want[HEAD_YAW] *= 1 - Math.max(bow, yawn);
                want[HEAD_TILT] = yawn * 0.14f;
                want[JAW] = yawn;
                want[EAR_L] = want[EAR_R] = 0.12f + yawn * 0.8f;
                want[EAR_SPREAD] = 0.28f + yawn * 0.35f;
                want[TAIL1] = 0.75f + bow * 0.55f;
                want[VANE1] = -0.35f - bow * 0.4f;
                want[EYE_L] = want[EYE_R] = Math.min(ramp(t, 10, 26), 1 - yawn) * 0.8f + ramp(t, 54, 60) * 0.2f;
                want[PAW_L] = want[PAW_R] = 0;
            }
            case SNIFF -> {
                float down = hold(t, 0, 8, 38, 8), pulse = Math.max(0, Mth.sin(t * 0.62f));
                want[BODY_PITCH] = 0.12f * down;
                want[BODY_Z] = -0.9f * down;
                want[HEAD_Z] = -1.3f * down - pulse * 0.35f * down;
                want[HEAD_PITCH] += (0.22f + pulse * 0.07f) * down;
                want[HEAD_Y] = 0.7f * down;
                want[NOSE] = pulse * down;
                want[PAW_R] = 0.55f * down;
                want[TAIL1] = 1.05f;
                want[VANE1] = -0.15f;
            }
            case DIP -> {
                // the nose goes in first; then it turns about, lets the feather down into the ink and looks back at it
                float nose = hold(t, 0, 8, 20, 6), turned = hold(t, 17, 10, 56, 10), dunk = hold(t, 26, 7, 45, 5);
                want[HEAD_YAW] = turned * 0.85f;
                want[HEAD_PITCH] = nose * 0.75f + dunk * 0.18f;
                want[HEAD_Z] = -nose * 1.4f;
                want[HEAD_Y] = nose * 1.6f;
                want[HEAD_TILT] = turned * 0.25f;
                want[BODY_PITCH] = nose * 0.24f - dunk * 0.2f;
                want[NOSE] = nose;
                want[ROOT_YAW] = turned * 3.0f;
                // up, over and down, as a quill goes into its well
                want[TAIL1] = 0.75f + dunk * 0.2f;
                want[TAIL2] = 0.45f - dunk * 0.4f;
                want[TAIL3] = 0.25f - dunk * 0.9f;
                want[VANE1] = -0.35f - dunk * 0.6f;
                want[VANE2] = -0.5f - dunk * 0.1f;
                want[EYE_L] = want[EYE_R] = nose > 0.6f ? 0.45f : 1;
                want[EAR_L] = want[EAR_R] = 0.12f + nose * 0.5f - dunk * 0.25f;
                if (passes(t, 46)) v[TAIL1] += 0.24f;
            }
            case HOP -> {
                float crouch = hold(t, 0, 4, 7, 3);
                float air = Mth.clamp((t - 5.5f) / 9, 0, 1);
                want[ROOT_Y] = -4 * 7.5f * air * (1 - air);
                want[SQUASH] = crouch * 0.26f - (air > 0 && air < 1 ? 0.12f : 0);
                want[BODY_PITCH] = air > 0 && air < 1 ? -0.3f + air * 0.35f : crouch * 0.05f;
                want[PAW_L] = want[PAW_R] = air > 0 && air < 1 ? 0.8f : 0;
                want[LEG_L] = want[LEG_R] = air > 0 && air < 1 ? 0.5f : 0;
                want[EAR_L] = want[EAR_R] = -0.2f;
                want[EAR_SPREAD] = 0.5f;
                want[EYE_L] = want[EYE_R] = air > 0.1f && air < 1 ? 0 : 1;
                want[HEAD_PITCH] = -0.22f;
                if (passes(t, 6)) { v[TAIL1] -= 0.12f; v[EARTIP] += 0.15f; }
                if (passes(t, 14.5f)) { v[SQUASH] += 0.15f; v[HEAD_Y] += 0.5f; v[TAIL1] -= 0.14f; v[EARTIP] += 0.2f; v[FUR] += 0.2f; }
            }
            case PET -> {
                float in = hold(t, 0, 7, 46, 8), stroke = Mth.sin(t * 0.24f);
                want[EYE_L] = want[EYE_R] = 1 - in;
                want[HEAD_PITCH] = -0.3f * in + stroke * 0.1f * in;
                want[HEAD_YAW] *= 1 - in * 0.6f;
                want[HEAD_TILT] = 0.34f * in + stroke * 0.06f * in;
                want[HEAD_Y] = -0.5f * in + stroke * 0.4f * in;
                want[BODY_ROLL] = 0.13f * in;
                want[BODY_Z] -= 0.7f * in;
                want[SQUASH] = 0.04f * in + stroke * 0.035f * in;
                want[EAR_L] = want[EAR_R] = 0.12f + in * (0.75f + stroke * 0.12f);
                want[EAR_SPREAD] = 0.28f + in * 0.4f;
                want[TAIL_YAW] = Mth.sin(t * 0.16f) * 0.4f * in;
                want[TAIL_YAW2] = Mth.sin(t * 0.16f - 0.7f) * 0.35f * in;
                want[VANE_YAW] = Mth.sin(t * 0.16f - 1.4f) * 0.3f * in;
                want[PUFF] = 0.16f * in;
            }
            case SHAKE -> {
                // gathers itself, then rolls from the nose back to the feather, each part a beat behind the one before
                float env = hold(t, 5, 4, 32, 14), w = 0.8f;
                want[SQUASH] = hold(t, 0, 4, 9, 4) * 0.16f;
                add[HEAD_TILT] = Mth.sin((t - 5) * w) * 0.4f * env;
                add[BODY_ROLL] = Mth.sin((t - 6.2f) * w) * 0.3f * env;
                want[TAIL_YAW] = Mth.sin((t - 7) * w) * 0.8f * env;
                want[VANE_ROLL] = Mth.sin((t - 8) * w) * 1.1f * env;
                want[EAR_SPREAD] = 0.28f + 0.5f * env;
                want[EARTIP] = Mth.sin((t - 6.5f) * w) * 0.7f * env;
                want[FUR_SIDE] = -Mth.sin((t - 7) * w) * 1.2f * env;
                want[EYE_L] = want[EYE_R] = 1 - env;
                want[PUFF] = ramp(t, 26, 32) * (1 - ramp(t, 36, 40)) * 0.35f;
                want[HEAD_PITCH] = 0.15f * env;
            }
            case PUFF -> {
                float big = 1 - ramp(t, 24, 38);
                want[PUFF] = big;
                want[BODY_Y] = -0.8f * big;
                want[BODY_PITCH] = -0.12f * big;
                want[HEAD_Y] = -0.6f * big;
                want[HEAD_Z] = 0.9f * big;
                want[EAR_L] = want[EAR_R] = -0.25f * big;
                want[EAR_SPREAD] = 0.28f + 0.32f * big;
                want[EARTIP] = -0.15f * big;
                want[TAIL1] = 0.75f + 0.55f * big;
                want[TAIL2] = 0.45f - 0.3f * big;
                want[TAIL3] = 0.25f - 0.2f * big;
                want[VANE1] = -0.35f + 0.3f * big;
                want[VANE2] = -0.5f + 0.45f * big;
                want[EYE_L] = want[EYE_R] = 1 + 0.15f * big;
                want[LEGS_OUT] = 0.25f * big;
                if (passes(t, 0.01f)) { v[SQUASH] -= 0.12f; v[PUFF] += 0.35f; v[ROOT_Y] -= 1.6f; }
            }
            case PREEN -> {
                // the feather brought round to the front, held in both paws and combed with the nose from root to tip
                float in = hold(t, 0, 14, 72, 12), comb = Mth.sin(t * 0.2f);
                want[TAIL1] = Mth.lerp(in, 0.1f, 0.05f);
                want[TAIL2] = Mth.lerp(in, 0.5f, 0.25f);
                want[TAIL3] = Mth.lerp(in, 0.55f, 0.25f);
                want[TAIL_YAW] = -0.95f * in;
                want[TAIL_YAW2] = -1.0f * in;
                want[VANE_YAW] = -0.45f * in;
                want[VANE1] = 0.35f * in;
                want[VANE2] = 0.25f * in;
                want[HEAD_YAW] = Mth.lerp(in, want[HEAD_YAW], 0.75f + comb * 0.14f);
                want[HEAD_PITCH] = Mth.lerp(in, want[HEAD_PITCH], 0.55f + comb * 0.12f);
                want[HEAD_TILT] = 0.2f * in;
                want[PAW_L] = want[PAW_R] = 0.16f * (1 - in);
                want[EYE_L] = want[EYE_R] = 1 - 0.55f * in;
                want[NOSE] = Math.max(0, comb) * in;
            }
            default -> { }
        }
    }
}
