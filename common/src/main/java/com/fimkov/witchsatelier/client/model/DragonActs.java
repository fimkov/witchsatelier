package com.fimkov.witchsatelier.client.model;

import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Mood;

import static com.fimkov.witchsatelier.client.model.DragonMotion.*;

/**
 * What each act and mood asks of the body: goals for {@link DragonMotion}'s springs, set anew every step. Nothing here moves
 * anything itself, so one act may cut into another at any moment and the body only changes its mind.
 */
final class DragonActs {
    private DragonActs() {}

    /** Channels that quicken together. */
    private static final int[] HEAD_WAY = {NX, NY, NZ, HYAW, HPITCH}, HEAD_ALL = {NX, NY, NZ, HYAW, HPITCH, HROLL}, LIDS = {LID, LID + 1},
            ROAR_WAY = {NX, NY, NZ, HYAW, HPITCH, PITCH, ARCH, HZ}, SNAP_BODY = {HZ, HY, PITCH, HROLL}, CLAW_BODY = {HX, HZ, HY, PITCH, ROLL, TWIST}, TAIL_BODY = {BYAW, TWIST, HY, ROLL},
            SMASH_BODY = {HY, HZ, PITCH, ARCH}, CROUCH_BODY = {HY, HZ, PITCH}, LAND_BODY = {HY, PITCH, ARCH}, REEL_BODY = {HX, HZ, HY, ROLL, TWIST}, AIR_BODY = {PITCH, ROLL, HY},
            LIE_BODY = {HY, PITCH, ROLL, TWIST}, FALL_BODY = {HX, HY, PITCH, ROLL};
    private static final int[][] FLARES = {{TIGHT, FLARE, FLAP}, {TIGHT + 1, FLARE + 1, FLAP + 1}}, STROKES = {{SPREAD, FLAP}, {SPREAD + 1, FLAP + 1}}, REARS = {{FLARE, SPREAD, FLAP}, {FLARE + 1, SPREAD + 1, FLAP + 1}};

    /** 0 before a, 1 after b, smooth between. */
    static float up(float t, float a, float b) {
        float k = Math.clamp((t - a) / (b - a), 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** Rises over a to b, holds, sinks over c to d. */
    static float hold(float t, float a, float b, float c, float d) {
        return up(t, a, b) * (1 - up(t, c, d));
    }

    private static float mix(float a, float b, float k) {
        return a + (b - a) * k;
    }

    static void goals(DragonMotion m) {
        float[] g = m.goal, w = m.rate;
        System.arraycopy(RATES, 0, w, 0, CHANNELS);
        java.util.Arrays.fill(g, 0);
        for (int i = 0; i < 4; i++) {
            m.freed[i] = false;
            m.stance[i * 2] = m.stance[i * 2 + 1] = 0;
        }
        m.calmTail();
        float s = m.seconds, t = m.actTime, run = m.run, go = m.going;
        Mood mood = m.mood;
        boolean wary = mood == Mood.WARY, hunting = mood == Mood.HUNTING, hurt = mood == Mood.HURT;

        // ---- how it stands and goes in this mood
        float shift = noise(s * 0.16f, 3) * (1 - go);
        g[HX] = shift * 0.32f;
        g[ROLL] = -shift * 0.045f;
        g[HY] = (wary ? -0.35f : hunting ? -0.45f : hurt ? -0.55f : 0) - 0.25f * run;
        g[PITCH] = hunting ? -0.05f : hurt ? -0.05f : 0;
        float high = wary ? 6.9f : hunting ? 6.3f : hurt ? 5.7f : 8.75f, ahead = wary ? 7.4f : hunting ? 8.0f : hurt ? 7.6f : 5.75f;
        high = mix(high, Math.min(high, 6.9f), run);
        ahead = mix(ahead, Math.max(ahead, 7.7f), run);
        float yaw, pitch;
        if (m.gazing) {
            yaw = m.gazeYaw;
            pitch = m.gazePitch;
        } else if (wary) {
            // a held stare, then a quick turn to the next thing
            yaw = 0.95f * hash((int) Math.floor(s / 1.7f + 0.3f * noise(s * 0.2f, 9)), 5);
            pitch = -0.10f + 0.12f * hash((int) Math.floor(s / 1.7f), 6);
        } else {
            yaw = 0.62f * noise(s * 0.23f, 1) * (1 - 0.5f * go);
            pitch = -0.40f + 0.16f * noise(s * 0.19f, 2) + (hurt ? -0.15f : hunting ? 0.25f : 0);
        }
        head(m, yaw, pitch, high, ahead);
        g[HROLL] = (wary ? 0.10f : 0.05f) * noise(s * 0.3f, 4);
        if (wary) w[HYAW] = w[HPITCH] = 9;
        if (hunting) w[HYAW] = w[HPITCH] = 8;
        g[FRILL] = wary ? 0.35f : hunting ? 0.75f : hurt ? -0.3f : -0.1f + 0.1f * noise(s * 0.21f, 7);
        g[JAW] = hunting ? 0.10f + 0.05f * m.breath : hurt ? 0.16f + 0.08f * m.breath : 0.02f;
        g[TONGUE] = hurt ? 0.35f : 0;
        float lid = m.blink(wary ? 5.5f : hunting ? 7f : 3.7f);
        float open = hunting ? 0.16f : hurt ? 0.38f : wary ? 0 : 0.10f;
        g[LID] = g[LID + 1] = Math.max(lid, open);
        // every so often a wing is lifted and laid again
        float settle = hold((s * 20) % 260, 8, 30, 40, 78) * (1 - run);
        for (int i = 0; i < 2; i++) {
            g[SPREAD + i] = 0.10f * settle * (i == 0 ? 1 : 0.7f) + 0.05f * noise(s * 0.2f, 11 + i) + (hunting ? 0.10f : 0);
            g[FLAP + i] = 0.12f * settle + 0.03f * m.breath + (hunting ? 0.1f : 0);
            g[TIGHT + i] = wary ? 0.35f : 0.35f * run;
        }
        if (hurt) {
            g[HANG] = 1;
            g[FRILL] = -0.35f;
        }
        g[TLIFT] = hunting ? 0.30f : 0.42f * run;
        g[TWAG] = (hunting ? 0.10f : 0.055f) * (float) Math.sin(s * (hunting ? 2.1 : 0.9)) + 0.05f * noise(s * 0.25f, 14);
        g[TSTIFF] = 1 + run + (hunting ? 0.5f : 0);
        g[TIP] = hunting || wary ? 0.35f * (float) Math.sin(s * 3.1f) * Math.max(0, noise(s * 0.4f, 15)) : 0.15f * noise(s * 0.6f, 16);

        float side = m.left ? 1 : -1;
        switch (m.act) {
            case NONE -> {}
            case SNIFF -> {
                float down = hold(t, 0, 14, 52, 64), swing = (float) Math.sin((t - 8) * 0.125f) * up(t, 6, 18);
                // the breath comes in short draughts, each a small lift of the nose
                float draught = (float) Math.pow(Math.max(0, Math.sin(t * 0.62f)), 3) * down;
                g[HY] = mix(g[HY], -0.75f, down);
                g[PITCH] = mix(g[PITCH], -0.13f, down);
                place(m, down, swing * 2.1f, 1.75f + 0.16f * draught, 7.4f - 0.25f * swing * swing);
                aim(m, down, swing * 0.62f, -0.32f + 0.10f * draught, -swing * 0.12f);
                alongWall(m, down);
                w[HYAW] = w[NX] = 6;
                g[FRILL] = 0.1f;
                g[JAW] = 0.04f * draught;
                g[NOSE] = draught;
                g[TLIFT] = 0.25f;
            }
            case PEER -> peer(m, t);
            case ROAR -> {
                float gather = hold(t, 0, 13, 16, 21), roar = hold(t, 17, 22, 52, 66), sweep = (float) Math.sin((t - 22) * 0.105f) * roar;
                g[HY] = -0.75f * gather + 0.15f * roar - 0.1f;
                g[HZ] = -0.65f * gather + 0.45f * roar;
                g[PITCH] = -0.08f * gather + 0.17f * roar;
                g[ARCH] = -0.10f * gather + 0.22f * roar;
                place(m, Math.max(gather, roar), m.aimX * 1.4f * roar + sweep * 0.5f, 6.6f * gather + 9.0f * roar, 5.1f * gather + 6.9f * roar);
                aim(m, Math.max(gather, roar), m.gazeYaw * 0.5f * roar + sweep * 0.22f, -0.75f * gather + 0.16f * roar, sweep * 0.08f);
                fast(w, 15 + 2 * gather, ROAR_WAY);
                g[JAW] = Math.max(g[JAW] * (1 - roar), 0.98f * roar + 0.05f * roar * noise(s * 2.2f, 20));
                w[JAW] = roar > 0.5f ? 19 : 9;
                g[TONGUE] = -0.8f * roar;
                g[FRILL] = -0.4f * gather + 1.5f * roar;
                w[FRILL] = 13;
                g[LID] = g[LID + 1] = 0.35f * gather + 0.28f * roar;
                for (int i = 0; i < 2; i++) {
                    g[TIGHT + i] = gather;
                    g[FLARE + i] = roar;
                    g[SPREAD + i] = 0.1f;
                    g[FLAP + i] = -0.25f * gather + 0.12f * roar + 0.05f * roar * noise(s * 1.3f, 21 + i);
                    fast(w, 10, FLARES[i]);
                }
                g[TLIFT] = 0.5f * roar + 0.2f * gather;
                g[TWAG] = 0.12f * sweep;
                m.stance[0] = 0.25f * roar;
                m.stance[2] = -0.25f * roar;
            }
            case SNAP -> {
                float hit = Act.SNAP.hit, back = hold(t, 0, 10, hit - 3.4f, hit - 2.8f), strike = hold(t, hit - 3.4f, hit - 2.8f, hit + 5, hit + 16);
                float a = m.gazing ? m.gazeYaw : 0;
                place(m, back, (float) Math.sin(a) * 2.2f, 7.5f, 4.0f + 1.5f * (float) Math.cos(a));
                aim(m, back, a, (m.gazing ? m.gazePitch : -0.3f) - 0.12f, side * 0.08f);
                // what is close it backs off from, so the head still comes at it from before and above
                float room = m.gazing ? Math.clamp((float) Math.sqrt(m.gx * m.gx + m.gz * m.gz) - 7.6f, -1.9f, 0.85f) : 0.85f;
                g[HZ] = -0.6f * back + room * strike;
                g[HY] += -0.35f * back - 0.55f * strike;
                g[PITCH] += 0.05f * back - 0.09f * strike;
                if (strike > 0) {
                    float tug = hold(t, hit + 1, hit + 4, hit + 6, hit + 12);
                    // open jaws go over it, one before and one behind; then they shut and it is between them
                    m.reach(strike, 2.15f, mix(1.05f, 0.42f, up(t, hit - 1, hit + 0.6f)));
                    g[HROLL] = side * 0.32f * tug;
                    g[NY] += 0.7f * tug;
                    g[NZ] -= 0.6f * tug;
                }
                fast(w, t > hit - 4 && t < hit + 3 ? 34 : 11, HEAD_WAY);
                fast(w, t > hit - 4 && t < hit + 3 ? 22 : 9, SNAP_BODY);
                g[JAW] = Math.max(0.85f * hold(t, 7, 13, hit - 0.8f, hit - 0.1f), 0.10f);
                w[JAW] = t > hit - 2 ? 52 : 14;
                g[FRILL] = 0.3f + 0.9f * hold(t, 4, 12, hit + 8, 34);
                g[LID] = g[LID + 1] = 0.7f * hold(t, hit - 2, hit, hit + 3, hit + 8);
                g[TLIFT] = 0.35f;
                g[TWAG] = -side * 0.10f * strike;
                g[TSTIFF] = 2;
            }
            case CLAW -> {
                float hit = Act.CLAW.hit, lift = hold(t, 0, 12, 27, 36), wind = hold(t, 1, 12, hit - 4, hit - 2.5f), blow = up(t, hit - 4, hit - 2.5f) * (1 - up(t, 28, 38)),
                        past = up(t, hit, hit + 6);
                int f = m.left ? 0 : 1;
                g[HX] = -side * 0.55f * lift;
                g[ROLL] = side * (0.12f * wind - 0.13f * blow);
                g[HZ] = -0.45f * wind + 0.65f * blow;
                g[HY] = -0.35f * lift - 0.35f * blow;
                g[PITCH] = 0.10f * wind - 0.05f * blow;
                g[TWIST] = side * (0.22f * wind - 0.32f * blow);
                fast(w, t > hit - 4 ? 17 : 8, CLAW_BODY);
                float aim = m.gazing ? Math.clamp(m.gazeYaw, -0.7f, 0.7f) : 0;
                place(m, lift, -side * 0.9f * wind + side * 0.5f * blow, 7.3f - 0.8f * blow, 6.4f + 0.5f * blow);
                aim(m, lift, aim + side * 0.12f, -0.62f, -side * 0.12f * wind);
                g[JAW] = 0.35f * lift;
                g[FRILL] = 1.1f * lift;
                if (t > 1 && t < 33) {
                    // up and out, then down and across, and on past the other foot before it is set down
                    float x = side * mix(mix(2.7f, 0.3f, blow), -1.7f, past * blow), y = mix(mix(5.7f, 0.75f, blow), 0.9f, past), z = mix(mix(5.2f, 6.6f, blow), 5.3f, past);
                    float c = (float) Math.cos(aim), sn = (float) Math.sin(aim);
                    m.free(f, x * c + z * sn - 2 * sn, y, z * c - x * sn, t > hit - 4 && t < hit + 1 ? 34 : 13, blow > 0.5f && past < 0.6f ? 0.15f : 0.55f);
                    m.toes[f] = 1;
                }
                for (int i = 0; i < 2; i++) g[SPREAD + i] = 0.25f * lift * (i == f ? 0.4f : 1);
                g[TWAG] = side * 0.12f * lift;
            }
            case TAIL -> {
                float hit = Act.TAIL.hit, wind = hold(t, 0, 9, hit - 12, hit - 8), swing = up(t, hit - 13, hit), gone = up(t, hit + 9, 46);
                float k = swing * (1 - gone);
                // the hips give the first of the turn, the tail follows from its root to its tip
                g[BYAW] = side * (0.30f * wind - 0.75f * k);
                g[TWIST] = side * (-0.35f * wind + 0.60f * k);
                g[HY] = -0.55f * wind - 0.6f * k;
                g[ROLL] = side * (0.05f * wind - 0.08f * k);
                fast(w, 11, TAIL_BODY);
                g[SWEEP] = side * (0.85f * wind - 2.35f * k) * (1 - gone);
                m.sweeping = Math.max(wind, swing) * (1 - up(t, hit + 9, 42));
                g[TSTIFF] = mix(1, 9, m.sweeping);
                w[TSTIFF] = 12;
                w[SWEEP] = 22;
                g[TLIFT] = 0.45f * m.sweeping;
                float look = m.gazing ? m.gazeYaw : side * 1.2f;
                place(m, m.sweeping, -side * -1.3f, 7.0f, 6.2f);
                aim(m, m.sweeping, Math.clamp(look, -1.5f, 1.5f), -0.25f, 0);
                g[FRILL] = 0.8f * m.sweeping;
                g[JAW] = 0.25f * k;
                for (int i = 0; i < 2; i++) g[SPREAD + i] = 0.30f * m.sweeping * (i == 0 == m.left ? 0.4f : 1);
                m.stance[1] = m.stance[3] = 0.2f;
            }
            case SMASH -> {
                float hit = Act.SMASH.hit, crouch = hold(t, 0, 7, 8, 12), rear = hold(t, 8, 19, hit - 5.0f, hit - 3.6f), down = hold(t, hit - 4.2f, hit - 3, hit + 7, 46);
                g[HY] = -0.95f * crouch - 0.25f * rear - 1.05f * down;
                // the paws come down on what it is after, as far as it can throw its chest after them
                float far = m.gazing ? Math.clamp(m.gz - 0.45f, 4.4f, 6.7f) : 5, across = m.gazing ? Math.clamp(m.gx, -1.3f, 1.3f) : 0;
                g[HZ] = -0.3f * crouch - 0.9f * rear + (0.4f + (far - 4.4f) * 0.55f) * down;
                g[PITCH] = -0.10f * crouch + 0.88f * rear - 0.13f * down;
                g[ARCH] = 0.18f * rear - 0.22f * down;
                fast(w, t > hit - 5 && t < hit + 3 ? 24 : t > hit ? 8 : 9, SMASH_BODY);
                place(m, Math.max(rear, down), 0, 11.4f * rear + 4.6f * down, 3.9f * rear + 7.6f * down);
                aim(m, Math.max(rear, down), m.gazing ? Math.clamp(m.gazeYaw, -0.5f, 0.5f) : 0, -0.55f * rear - 0.35f * down, 0);
                fast(w, t > hit - 5 && t < hit + 3 ? 20 : 9, HEAD_WAY);
                g[JAW] = 0.75f * hold(t, 14, 20, hit + 2, hit + 12);
                g[FRILL] = 1.3f * Math.max(rear, down);
                for (int f = 0; f < 2; f++) {
                    float x = f == 0 ? 1 : -1;
                    if (t > 9 && t < hit + 1) {
                        if (t < hit - 4) m.free(f, x * 1.5f, 7.6f, 3.3f, 12, 0.45f);
                        else m.free(f, across + x * mix(1.45f, 0.95f, (far - 4.4f) / 2.3f), 0.05f, far, 36, 0);
                        m.toes[f] = 1;
                    }
                    if (t >= hit - 1) m.stance[f * 2 + 1] = (far - 2.95f - 0.25f * m.val[HZ]) * (1 - up(t, hit + 10, hit + 14));
                    m.stance[f * 2] = x * 0.2f;
                    g[FLARE + f] = 0.9f * rear + 0.2f * down;
                    g[SPREAD + f] = 0.35f * down;
                    g[FLAP + f] = 0.45f * rear - 0.12f * down;
                    fast(w, 12, REARS[f]);
                }
                g[TLIFT] = 0.1f + 0.4f * down;
                g[TSTIFF] = 2;
            }
            case CROUCH -> {
                float k = up(t, 0, 13);
                g[HY] = -1.55f * k;
                g[HZ] = -0.75f * k;
                g[PITCH] = -0.02f * k;
                g[ARCH] = -0.18f * k;
                fast(w, 9, CROUCH_BODY);
                place(m, k, m.aimX, 4.6f, 6.4f);
                aim(m, k, yaw, m.gazing ? pitch : 0.12f, 0);
                g[FRILL] = 0.6f * k;
                for (int i = 0; i < 2; i++) {
                    g[TIGHT + i] = 1 - 0.6f * k;
                    g[FLAP + i] = 0.55f * k;
                }
                g[TLIFT] = 0.55f * k;
                g[TWAG] = 0;
            }
            case LEAP, GLIDE, FLY -> air(m, t);
            case DIVE -> stoop(m, t);
            case RISE -> rise(m, t);
            case BRACE, BARGE -> barge(m, t, side);
            case SNATCH -> snatch(m, t, side);
            case LAND -> {
                float squash = hold(t, 0, 3, 6, 22), brake = 1 - up(t, 4, 20);
                g[HY] = -1.7f * squash;
                g[PITCH] = -0.10f * squash + 0.05f * hold(t, 10, 14, 16, 26);
                g[ARCH] = -0.12f * squash;
                fast(w, t < 5 ? 22 : 8, LAND_BODY);
                place(m, squash, 0, 5.6f, 6.7f);
                aim(m, squash, m.gazing ? m.gazeYaw : 0, -0.25f, 0);
                w[NY] = 8;
                for (int i = 0; i < 2; i++) {
                    g[SPREAD + i] = 0.85f * brake;
                    g[FLAP + i] = 0.6f * brake;
                    fast(w, 8, STROKES[i]);
                    m.stance[i * 4 + 1] = 0.35f * squash;
                }
                g[FRILL] = 0.8f * squash;
                g[TLIFT] = 0.7f * brake;
            }
            case STAGGER -> {
                float reel = hold(t, 0, 3, 9, 26), sway = (float) Math.sin((t - 3) * 0.21f) * hold(t, 2, 8, 22, 40);
                g[HX] = side * 1.05f * reel;
                g[HZ] = -0.55f * reel;
                g[HY] = -0.75f * hold(t, 1, 8, 20, 40);
                g[ROLL] = -side * 0.20f * reel + 0.05f * sway;
                g[PITCH] = -0.09f * hold(t, 4, 10, 18, 36);
                g[TWIST] = side * 0.22f * reel;
                fast(w, 9, REEL_BODY);
                float k = hold(t, 0, 3, 28, 44);
                place(m, k, side * 2.4f * reel - sway * 0.9f, 6.0f, 6.1f);
                aim(m, k, side * 0.95f * reel - 0.45f * sway, -0.45f, side * 0.45f * reel + 0.22f * sway);
                fast(w, t < 6 ? 14 : 7, HEAD_ALL);
                g[JAW] = 0.42f * hold(t, 0, 3, 12, 26);
                g[LID] = g[LID + 1] = 0.85f * hold(t, 0, 3, 8, 22) + 0.35f * hold(t, 20, 24, 30, 42);
                g[FRILL] = -0.6f * reel;
                for (int i = 0; i < 2; i++) {
                    g[SPREAD + i] = (i == 0 == m.left ? 0.65f : 0.35f) * reel;
                    g[FLAP + i] = 0.35f * reel;
                    fast(w, 9, STROKES[i]);
                }
                // it catches itself on feet set wide
                for (int i = 0; i < 4; i++) m.stance[i * 2] = side * 0.5f * reel + (i % 2 == 0 ? 0.3f : -0.3f) * reel;
                g[TWAG] = side * 0.2f * reel;
            }
            case SETTLE -> {
                float drowsy = up(t, 0, 24);
                float sway = (float) Math.sin(t * 0.11f) * drowsy * (1 - up(t, 40, 66));
                lie(m, up(t, 34, 58), up(t, 46, 74), up(t, 62, 92), sway);
                // it blinks, slower and slower; one last look, and it is gone
                float lids = 0.3f + 0.25f * up(t, 10, 60);
                for (int i = 0; i < 4; i++) lids = Math.max(lids, hold(t, 6 + i * (13 + i * 2), 11 + i * (13 + i * 2), 13 + i * (15 + i * 2), 19 + i * (16 + i * 2)));
                lids = Math.max(lids, up(t, 72, 80));
                float look = hold(t, 88, 93, 99, 107);
                g[LID] = lids - 0.55f * look * (m.curl > 0 ? 1 : 0);
                g[LID + 1] = lids - 0.55f * look * (m.curl > 0 ? 0 : 1);
                fast(w, 9, LIDS);
                g[JAW] = 0.30f * hold(t, 14, 21, 26, 34);
                g[NOSE] = 0;
            }
            case SLEEP -> {
                lie(m, 1, 1, 1, 0);
                g[LID] = g[LID + 1] = 1;
                // a dream runs through it now and then: a foot, the tail's tip, the brow
                float dream = Math.max(0, noise(s * 0.35f, 30) - 0.35f) * 1.5f;
                g[TIP] = 0.8f * dream * (float) Math.sin(s * 5);
                g[JAW] = 0.03f + 0.03f * m.breath + 0.05f * dream;
                g[FRILL] = -0.8f + 0.35f * dream;
                m.toes[0] = 0.8f * dream * Math.max(0, (float) Math.sin(s * 6));
                g[HPITCH] += 0.03f * dream;
            }
            case WAKE -> {
                float rise = up(t, 26, 52), headUp = up(t, 8, 30);
                lie(m, 1 - rise, 1 - up(t, 20, 46), 1 - headUp, 0);
                g[LID] = g[LID + 1] = Math.max(1 - up(t, 2, 10), Math.max(hold(t, 12, 14, 15, 18), hold(t, 20, 22, 23, 26)));
                fast(w, 14, LIDS);
                // up on all fours it stretches, wings out, and shakes the sleep off its neck
                float stretch = hold(t, 46, 58, 62, 76);
                g[ARCH] += 0.20f * stretch;
                g[HZ] += -0.5f * stretch;
                g[NY] += 1.0f * stretch;
                g[HPITCH] += 0.45f * stretch;
                g[JAW] = Math.max(g[JAW], 0.75f * hold(t, 48, 56, 60, 68));
                g[TONGUE] = -0.6f * stretch;
                g[FRILL] = 0.9f * stretch - 0.5f * (1 - headUp);
                for (int i = 0; i < 2; i++) {
                    g[SPREAD + i] = Math.max(g[SPREAD + i], 0.55f * stretch);
                    g[FLAP + i] += 0.45f * stretch;
                }
                g[TLIFT] += 0.3f * stretch;
            }
            case DIE -> die(m, t);
        }
    }

    private static void fast(float[] w, float rate, int[] channels) {
        for (int c : channels) w[c] = rate;
    }

    /** Nosing at a wall it turns to follow it, to the side it was turning anyway. */
    private static void alongWall(DragonMotion m, float k) {
        float off = m.goal[HYAW] - m.wallYaw, turn = 1.15f - Math.abs(off);
        if (turn > 0) m.goal[HYAW] += (off < 0 ? -1 : 1) * turn * up(m.shove, 0.1f, 1.1f) * k;
    }

    /** The head this high and this far ahead of the middle, turned to yaw and pitch, the neck swinging round with it. */
    private static void head(DragonMotion m, float yaw, float pitch, float high, float ahead) {
        float a = yaw * 0.62f, r = ahead - NECK_ROOT;
        m.goal[NX] = (float) Math.sin(a) * r;
        m.goal[NZ] = NECK_ROOT + (float) Math.cos(a) * r - Math.abs(a) * 0.5f;
        // looking down at something close it lifts the back of its head over it
        m.goal[NY] = high + pitch * 0.5f + Math.max(0, -pitch - 0.45f) * 2.4f;
        m.goal[HYAW] = yaw;
        m.goal[HPITCH] = Math.clamp(pitch, -1.05f, 0.7f);
    }

    /** Moves the head's goal by k toward a place in the body's frame. */
    static void place(DragonMotion m, float k, float x, float y, float z) {
        k = Math.clamp(k, 0, 1);
        m.goal[NX] = mix(m.goal[NX], x, k);
        m.goal[NY] = mix(m.goal[NY], y, k);
        m.goal[NZ] = mix(m.goal[NZ], z, k);
    }

    static void aim(DragonMotion m, float k, float yaw, float pitch, float roll) {
        k = Math.clamp(k, 0, 1);
        m.goal[HYAW] = mix(m.goal[HYAW], yaw, k);
        m.goal[HPITCH] = mix(m.goal[HPITCH], pitch, k);
        m.goal[HROLL] = mix(m.goal[HROLL], roll, k);
    }

    /** One eye brought to the gap it looks through, the head turned aside for it, held almost still. */
    private static void peer(DragonMotion m, float t) {
        float[] g = m.goal, w = m.rate;
        float k = up(t, 0, 16), s = m.seconds;
        float gx = m.gazing ? m.gx : 0, gy = m.gazing ? m.gy : 2, gz = m.gazing ? m.gz : 8;
        float dx = gx, dz = gz - NECK_ROOT, dy = gy - 4.5f, d = Math.max(0.1f, (float) Math.sqrt(dx * dx + dz * dz));
        float to = (float) Math.atan2(dx, dz), turn = m.peerSide * 1.15f, yaw = to + turn, near = 1.0f + 0.12f * noise(s * 0.4f, 25);
        float pitch = 0.10f * noise(s * 0.33f, 26), cy = (float) Math.cos(yaw), sy = (float) Math.sin(yaw);
        // the eye lies aside, over and ahead of the back of the skull
        float ex = -m.peerSide * 0.62f, ey = 0.2f, ez = 0.95f;
        float px = gx - dx / d * near - (ex * cy + ez * sy), pz = gz - dz / d * near - (ez * cy - ex * sy), py = gy - ey;
        float rx = px, rz = pz - NECK_ROOT, ry = py - 3.6f, r = (float) Math.sqrt(rx * rx + ry * ry + rz * rz), most = 5.9f;
        if (r > most) {
            px = rx / r * most;
            py = 3.6f + ry / r * most;
            pz = NECK_ROOT + rz / r * most;
        }
        place(m, k, px, Math.max(0.9f, py), pz);
        aim(m, k, yaw, pitch, -m.peerSide * (0.10f + 0.10f * noise(s * 0.25f, 27)));
        g[HY] = mix(g[HY], Math.clamp((gy - 5) * 0.35f, -1.3f, 0.1f), k);
        g[PITCH] = mix(g[PITCH], Math.clamp((gy - 5) * 0.03f, -0.12f, 0.05f), k);
        // it draws its body back from what is right before it, to have room for the neck
        g[HZ] = -Math.clamp(6.3f - d, 0, 1.6f) * k;
        fast(w, 5.5f, HEAD_ALL);
        // the side horns are laid back, out of the wall's way
        g[FRILL] = mix(g[FRILL], -0.8f, k);
        g[JAW] = 0.02f;
        // the near eye wide, and a slow blink
        float lid = m.blink(4.3f);
        g[LID] = Math.max(lid, m.peerSide < 0 ? 0 : 0.2f);
        g[LID + 1] = Math.max(lid, m.peerSide < 0 ? 0.2f : 0);
        w[LID] = w[LID + 1] = 15;
        g[TWAG] = 0.06f * (float) Math.sin(s * 0.8f);
        g[TIP] = 0.5f * (float) Math.sin(s * 2.4f) * Math.max(0, noise(s * 0.5f, 28));
        for (int i = 0; i < 2; i++) g[TIGHT + i] = 0.7f * k;
        g[NOSE] = 0.5f + 0.5f * m.breath;
    }

    /** Off the ground: legs drawn up, neck out, the body hung between wings that mostly hold still and now and then beat. */
    private static void air(DragonMotion m, float t) {
        float[] g = m.goal, w = m.rate;
        boolean leap = m.act == Act.LEAP;
        float push = leap ? hold(t, 0, 3, 7, 14) : 0, climb = Math.clamp(m.vy * 0.09f, -0.45f, 0.55f), near = m.landing;
        boolean fly = m.act == Act.FLY;
        float beat = m.beat, stroke = (float) Math.sin(beat + (fly ? 0.35f * Math.sin(beat) : 0));
        // the stroke down throws the body up, and it sinks again while the wings are drawn up
        g[HY] = -0.55f - (fly ? 0.42f * m.beating * stroke : 0);
        g[HX] = g[TWIST] = 0;
        g[PITCH] = climb * 0.85f + 0.32f * near + (fly ? 0.05f * m.beating * (float) Math.cos(beat) : 0);
        g[ARCH] = 0.05f + 0.15f * push;
        g[ROLL] = -Math.clamp(m.turning * 0.55f, -0.7f, 0.7f);
        if (fly) g[TWIST] = Math.clamp(m.turning * 0.14f, -0.2f, 0.2f);
        fast(w, 6, AIR_BODY);
        float yaw = m.gazing ? Math.clamp(m.gazeYaw, -0.8f, 0.8f) : Math.clamp(m.turning * 0.5f, -0.6f, 0.6f);
        place(m, 1, yaw * 1.8f, 5.0f + 3.5f * g[PITCH] + 0.8f * near, 9.0f - 0.8f * near);
        aim(m, 1, yaw, m.gazing ? Math.clamp(m.gazePitch, -0.7f, 0.4f) : climb * 0.6f - 0.08f, 0);
        for (int i = 0; i < 2; i++) {
            g[SPREAD + i] = leap ? 0.45f + 0.55f * up(t, 2, 9) : 1 - 0.28f * m.beating * Math.max(0, (float) Math.cos(beat));
            g[FLAP + i] = 0.10f + 0.03f * noise(m.seconds * 0.7f, 40 + i) + m.beating * (fly ? 0.80f : 0.62f) * stroke + (fly ? 0.12f * (1 - m.beating) : 0) + 0.35f * near;
            g[TIGHT + i] = 0;
            fast(w, 11, STROKES[i]);
        }
        g[TLIFT] = 1.0f;
        g[TSTIFF] = 1.4f;
        g[TWAG] = -Math.clamp(m.turning * (fly ? 0.16f : 0.10f), -0.16f, 0.16f);
        g[FRILL] = -0.5f + 0.6f * near;
        g[JAW] = 0.05f;
        for (int f = 0; f < 4; f++) {
            float x = f % 2 == 0 ? 1 : -1, up = g[PITCH];
            if (f < 2) m.free(f, x * mix(0.95f, 1.35f, near), mix(2.5f + 2.2f * up, 0.4f, near), mix(0.1f, 3.7f, near), 7, 0.9f * (1 - near));
            else m.free(f, x * mix(0.85f, 1.45f, near), mix(3.0f - 6.4f * up - 0.8f * push, 0.1f, near), mix(-7.4f, -1.6f, near), 7, 1.0f * (1 - near));
            m.trail(f, (f < 2 ? 0.75f : 1) * (1 - near));
        }
    }

    /** Shooting down at someone: wings half shut and swept up, neck and body one line, claws held ready under its chest. */
    private static void stoop(DragonMotion m, float t) {
        air(m, t);
        float[] g = m.goal;
        float k = up(t, 0, 9);
        g[PITCH] = mix(g[PITCH], Math.clamp(m.vy * 0.055f, -0.75f, 0.3f), k);
        g[ARCH] = -0.06f * k;
        float yaw = m.gazing ? Math.clamp(m.gazeYaw, -0.6f, 0.6f) : 0;
        place(m, k, yaw * 1.6f, 5.0f + 4.2f * g[PITCH], 9.4f);
        aim(m, k, yaw, m.gazing ? Math.clamp(m.gazePitch, -0.9f, 0.4f) : g[PITCH], 0);
        for (int i = 0; i < 2; i++) {
            g[SPREAD + i] = mix(g[SPREAD + i], 0.42f, k);
            g[FLAP + i] = mix(g[FLAP + i], 0.42f + 0.03f * noise(m.seconds * 1.3f, 44 + i), k);
            m.toes[i] = 0.6f * k;
            m.trail(i, 0.75f * (1 - k));
        }
        g[JAW] = 0.25f * up(t, 6, 16);
        g[FRILL] = -0.7f * k;
        g[TSTIFF] = 2.2f;
    }

    /** Drawn back with the head tucked to one side, then the shoulder first, all its weight behind it. */
    private static void barge(DragonMotion m, float t, float side) {
        float[] g = m.goal, w = m.rate;
        boolean go = m.act == Act.BARGE;
        float set = go ? 1 : up(t, 0, 13), on = go ? up(t, 0, 5) : 0, back = go ? 1 - on : set;
        // it works its way on, first with one side and then with the other
        float work = go ? noise(m.seconds * 1.6f, 61) : 0;
        g[HY] = -0.85f * set - 0.15f * on;
        g[HZ] = -0.75f * back + 0.55f * on;
        g[HX] = side * 0.25f * set;
        g[PITCH] = -0.05f * back - 0.13f * on;
        g[BYAW] = -side * (0.10f * back + 0.24f * on) + 0.05f * work;
        g[TWIST] = side * (0.10f * back + 0.16f * on);
        g[ROLL] = side * 0.10f * on + 0.05f * work;
        fast(w, go && t < 8 ? 15 : 8, CLAW_BODY);
        // the head out of the way, close by the other shoulder and low
        place(m, set, -side * (1.3f + 0.4f * on), 4.7f - 0.6f * on, 5.7f);
        aim(m, set, -side * 0.35f, -0.35f, -side * 0.18f);
        g[LID] = g[LID + 1] = 0.55f * set;
        g[FRILL] = -0.6f * set;
        g[JAW] = 0.12f * set;
        for (int i = 0; i < 2; i++) {
            g[TIGHT + i] = set;
            g[SPREAD + i] = 0;
            g[FLAP + i] = -0.1f * set;
        }
        g[TLIFT] = 0.35f * set;
        g[TSTIFF] = 1.8f;
    }

    /** Low on its legs, wings thrown up; the first beat only lifts it on its toes, the second takes it off the ground. */
    private static void rise(DragonMotion m, float t) {
        float[] g = m.goal, w = m.rate;
        float low = hold(t, 0, 11, 12, 18) + 0.75f * hold(t, 20, 25, 26, 31), one = hold(t, 12, 18, 20, 25), two = up(t, 26, 33);
        g[HY] = -1.55f * low + 0.55f * one + 0.75f * two;
        g[HZ] = -0.45f * low + 0.25f * two;
        g[PITCH] = -0.03f * low + 0.16f * one + 0.30f * two;
        g[ARCH] = -0.14f * low + 0.12f * one;
        fast(w, t < 11 ? 8 : 12, CROUCH_BODY);
        place(m, up(t, 0, 10), m.aimX, 5.4f + 1.6f * one + 1.8f * two, 7.0f);
        aim(m, up(t, 0, 10), m.gazing ? m.gazeYaw * 0.7f : 0, m.gazing ? m.gazePitch : 0.2f, 0);
        g[FRILL] = 0.8f;
        g[JAW] = 0.3f * low;
        float high = hold(t, 2, 11, 12, 18) + hold(t, 19, 25, 26, 32), down = one * (1 - up(t, 19, 24)) + two;
        for (int i = 0; i < 2; i++) {
            g[TIGHT + i] = 0;
            g[SPREAD + i] = 0.95f * up(t, 1, 9) - 0.22f * hold(t, 18, 21, 23, 26);
            g[FLAP + i] = 0.95f * high - 0.62f * down;
            fast(w, 12, STROKES[i]);
        }
        g[TLIFT] = 0.4f + 0.5f * two;
        g[TSTIFF] = 1.6f;
    }

    /** At the top of a leap: all of it drawn back and up, then neck and claws thrown out together, and it is carried on by its own throw. */
    private static void snatch(DragonMotion m, float t, float side) {
        air(m, t);
        float[] g = m.goal, w = m.rate;
        float hit = Act.SNATCH.hit, back = hold(t, 0, 7, hit - 3.6f, hit - 2.8f), strike = hold(t, hit - 3.6f, hit - 2.6f, hit + 4, hit + 13), after = hold(t, hit, hit + 5, hit + 8, 32);
        float a = m.gazing ? Math.clamp(m.gazeYaw, -1, 1) : 0;
        g[PITCH] += 0.30f * back - 0.16f * strike - 0.12f * after;
        g[ARCH] += 0.20f * back - 0.24f * strike;
        g[HZ] = -0.7f * back + 0.7f * strike;
        g[ROLL] += side * (0.12f * back - 0.20f * after);
        g[TWIST] = side * (0.16f * back - 0.22f * strike);
        fast(w, t > hit - 4 && t < hit + 3 ? 16 : 8, SNAP_BODY);
        w[ARCH] = w[TWIST] = w[ROLL] = 9;
        place(m, back, (float) Math.sin(a) * 1.6f, 8.2f, 4.6f);
        aim(m, back, a, m.gazing ? m.gazePitch : 0, side * 0.12f);
        if (strike > 0) {
            m.reach(strike, 2.15f, mix(1.05f, 0.42f, up(t, hit - 1, hit + 0.6f)));
            float tug = hold(t, hit + 1, hit + 4, hit + 6, hit + 12);
            g[HROLL] = side * 0.35f * tug;
            g[NY] -= 0.9f * tug;
        }
        fast(w, t > hit - 4 && t < hit + 3 ? 34 : 11, HEAD_WAY);
        g[JAW] = Math.max(0.92f * hold(t, 2, 8, hit - 0.8f, hit - 0.1f), 0.12f);
        w[JAW] = t > hit - 2 ? 52 : 14;
        g[FRILL] = 0.3f + 1.0f * hold(t, 1, 8, hit + 8, 32);
        for (int i = 0; i < 2; i++) {
            // the wings go up with the head and beat down with the blow
            g[SPREAD + i] = 1;
            g[FLAP + i] = mix(g[FLAP + i], 0.95f * back - 0.55f * strike + 0.25f * after, Math.max(Math.max(back, strike), after));
            fast(w, 13, STROKES[i]);
            // claws open at its chest, then out before it, one a little after the other
            float x = i == 0 ? 1 : -1, late = i == 0 == m.left ? 0 : 1.6f, out = hold(t, hit - 3.6f + late, hit - 1.6f + late, hit + 4 + late, hit + 11), k = Math.max(back, out);
            if (k > 0.02f) {
                float up = g[PITCH];
                m.free(i, x * mix(1.55f, 0.75f, out), mix(3.9f, 4.6f, out) + 2.2f * up, mix(3.0f, 6.0f, out), t > hit - 4 && t < hit + 3 ? 26 : 10, 0.35f * (1 - out));
                m.toes[i] = k;
            }
        }
        g[TLIFT] = 1.0f - 0.7f * strike;
        g[TWAG] += -side * 0.18f * strike;
    }

    /** Down on its belly: the hind legs folded by k1, the forelegs by k2, the head laid down and all of it curled by k3. */
    private static void lie(DragonMotion m, float k1, float k2, float k3, float sway) {
        float[] g = m.goal, w = m.rate;
        float c = m.curl, low = Math.max(k1, k2);
        g[HX] = mix(g[HX], 0, low) + sway * 0.25f;
        g[HY] = mix(g[HY] - 0.3f * Math.abs(sway), -2.92f, k1);
        g[PITCH] = mix(g[PITCH], 0.03f, k1) - 0.50f * k2 * (1 - k1) + 0.35f * k1 * (1 - k2);
        g[ROLL] = mix(sway * 0.05f, -c * 0.10f, k3);
        g[TWIST] = c * 0.42f * k3;
        g[ARCH] = 0;
        fast(w, 4.2f, LIE_BODY);
        // from hanging and nodding, to the ground beside its own flank
        float nod = Math.max(Math.abs(sway), low);
        place(m, Math.min(1, nod), sway * 0.9f, mix(6.6f, 4.0f, low), mix(6.4f, 6.8f, low));
        aim(m, Math.min(1, nod), sway * 0.25f, -0.55f, sway * 0.16f);
        place(m, k3, c * 5.0f, 0.62f, 2.0f);
        aim(m, k3, c * 2.85f, -0.03f, 0);
        fast(w, 3.4f, HEAD_ALL);
        for (int i = 0; i < 2; i++) {
            float x = i == 0 ? 1 : -1;
            m.stance[i * 2] = x * 0.35f * k2;
            m.stance[i * 2 + 1] = 1.1f * k2;
            m.stance[4 + i * 2] = x * 0.75f * k1;
            m.stance[5 + i * 2] = 1.35f * k1;
            g[TIGHT + i] = Math.max(g[TIGHT + i], low);
            g[SPREAD + i] *= 1 - low;
            g[FLAP + i] = -0.05f * low + 0.02f * m.breath;
            g[HANG + i] *= 1 - low;
        }
        m.lying = low;
        m.curling = k3;
        g[TLIFT] = 0;
        g[TWAG] *= 1 - k3;
        g[TSTIFF] = mix(0.8f, 1.1f, k3);
        g[FRILL] = -0.8f * low;
        g[JAW] = 0.02f;
        g[LID] = Math.max(g[LID], 0.4f);
        g[LID + 1] = Math.max(g[LID + 1], 0.4f);
    }

    /** One last cry, the forelegs go, then the hips, and it rolls onto its side; there it stays. */
    private static void die(DragonMotion m, float t) {
        float[] g = m.goal, w = m.rate;
        float c = m.curl, cry = hold(t, 2, 12, 22, 34), knees = up(t, 24, 40), hips = up(t, 40, 56), fall = up(t, 46, 64), flat = up(t, 56, 74);
        g[HX] = c * (0.5f * fall);
        g[HY] = -0.35f * cry - 1.7f * knees * (1 - hips) - mix(2.7f, 2.5f, fall) * hips;
        g[PITCH] = 0.12f * cry - 0.34f * knees * (1 - hips) + 0.02f * hips;
        g[ROLL] = -c * 1.38f * fall;
        g[TWIST] = c * 0.18f * fall;
        g[ARCH] = 0.15f * cry - 0.1f * fall;
        fast(w, 8, FALL_BODY);
        head(m, 0, -0.3f, 7.4f, 6.4f);
        place(m, cry, c * 0.8f, 9.6f, 5.4f);
        aim(m, cry, c * 0.35f, 0.55f, c * 0.2f);
        place(m, knees, -c * 0.5f, 4.6f, 7.2f);
        aim(m, knees, -c * 0.2f, -0.35f, -c * 0.15f);
        place(m, flat, c * 0.9f, 0.72f, 9.5f);
        aim(m, flat, c * 0.45f, -0.05f, -c * 0.95f);
        fast(w, t < 30 ? 6 : 9, HEAD_ALL);
        g[JAW] = Math.max(0.7f * cry, 0.24f * flat);
        g[TONGUE] = 0.9f * flat;
        g[LID] = g[LID + 1] = Math.max(0.3f, Math.max(0.6f * knees, up(t, 78, 100)));
        fast(w, 6, LIDS);
        // the frill shuts, clear of the spikes on the neck that lies stretched out behind it
        g[FRILL] = 0.8f * cry - 1.2f * knees;
        for (int i = 0; i < 2; i++) {
            boolean under = i == 0 == c > 0;
            g[SPREAD + i] = 0.5f * hold(t, 28, 40, 52, 70) + (under ? 0 : 0.5f * flat);
            g[FLAP + i] = 0.5f * hold(t, 28, 40, 50, 66) + (under ? 0 : 1.55f * flat);
            g[TIGHT + i] = under ? fall : 0.4f * fall;
            g[HANG + i] = 0;
        }
        g[TLIFT] = 0.4f * cry;
        g[TSTIFF] = 1 - 0.7f * flat;
        g[TWAG] = g[TIP] = 0;
        m.limp = fall;
        // laid on its side, the legs lie out before the belly
        if (hips > 0) for (int f = 0; f < 4; f++) {
            boolean lower = f % 2 == 0 == c > 0;
            m.free(f, -c * mix(1.6f, lower ? 4.0f : 4.3f, fall), 0.1f + (lower ? 0 : 0.55f * fall), f < 2 ? 3.6f - (lower ? 1.3f : 0) : -2.0f - (lower ? 1.4f : 0), 6, 0.7f);
        }
        else for (int f = 0; f < 2; f++) m.stance[f * 2 + 1] = -0.9f * knees;
    }
}
