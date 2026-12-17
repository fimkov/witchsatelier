package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.registry.ModParticles;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

/**
 * One gesture of the Drawn (storybook) effect style: a handful of uneven pen strokes (see {@link InkStroke}) drawn
 * round one point, as magic is drawn in an illustrated book: a dark ink line round a light fill. Every stroke has its
 * own length, width, sweep and curl, delay, life and speed; it is born as a point, draws itself out to its length,
 * holds, then lifts away (its tail races after its head), and its joints boil on 2s, as hand-drawn animation does.
 * Strokes can curl up at their ends ({@link InkMath#curve}), wind round an axis (spirals), fall, face the camera
 * (sparkles), carry hatching (flames) and a soft light under them (glyph lines, sparkles, flames: drawn by a
 * {@link HaloParticle}).
 * <p>
 * The {@link Look} picks the gesture: streamlines, wind curves with leaves, inked flame tongues, a burst of pen lines
 * with stipple, water curls, drops, smoke curls, sparkles, the shoes' gust of curling air, a glyph ring drawing itself,
 * a water spiral and a trailing wind curl.
 * <p>
 * All strokes are made when the particle is (a few small arrays, sized for its look); each frame only computes points
 * into shared scratch arrays.
 */
public class StrokeParticle extends Particle {
    public enum Look {
        STREAK(2), SPEED(1), SICKLE(4), LEAF(2), FLAME(5), BURST(16), SPLASH(10), DROP(1), WISP(3), STAR(4),
        AIR_BURST(20), RING_TRACE(20), SPIRAL(2), TRAIL(1),
        /** A calm four-point twinkle (a Light lantern's): no flicker, a slow life and a soft round light under it. */
        TWINKLE(4);

        /** The most strokes one particle of this look has. */
        final int max;

        Look(int max) {
            this.max = max;
        }
    }

    /** Wind and air: a deep green-teal pen line round paper white. */
    static final int AIR_INK = 0xFF1F4D42, AIR_FILL = 0xFFF3FCF7;
    static final int FIRE_INK = 0xFF4A1810, FIRE_FILL = 0xFFFFB347;
    /** Fire drawn the way wind is: paper-pale strokes in a warm red-brown pen, the colour in the line, not the fill. */
    static final int FIRE_PEN = 0xFF8A2C10, FIRE_PAPER = 0xFFFFF1D8, FIRE_PEN_HOT = 0xFFC2491A;
    static final int FIRE_INNER_INK = 0xFF8C2E10, FIRE_INNER_FILL = 0xFFFFEFC2;
    /** The warm light under a flame: soft, never a blaze. */
    static final int FIRE_GLOW = 0x48FF8A2A;
    static final int WATER_INK = 0xFF153F73, WATER_FILL = 0xFFDDF3FF;
    static final int LEAF_INK = 0xFF2F4A1E, LEAF_FILL = 0xFFC8E29A;

    // per stroke, STRIDE floats
    private static final int OX = 0, OY = 1, OZ = 2, DX = 3, DY = 4, DZ = 5, NX = 6, NY = 7, NZ = 8, VX = 9, VY = 10, VZ = 11,
            LEN = 12, WID = 13, BEND = 14, JIT = 15, DELAY = 16, LIFE = 17, GROW = 18, SNAP = 19, EXPAND = 20,
            TRAD = 21, TWIST = 22, TPH = 23, SPIN = 24, GRAV = 25, STRIDE = 26;
    private static final int CURVE = (InkMath.CURVE_STEPS + 1) * 2;

    private final Look look;
    private final float[] s;
    /** Per stroke: segment count, taper mode, ink, fill, seed, glow (0 none), hatch lines. */
    private final int[] segs, taper, ink, core, seed, glow, hatch;
    private final boolean[] flicker, anchored, billboard, curled;
    /** Curled strokes' centre lines ({@link InkMath#curve}), made with the first one. */
    private float[] curves;
    private int n;
    private float reach;
    private boolean glows;
    /** DROP: its one stroke follows the flight, head at the particle. */
    private boolean follow;
    /** A tinted drop: an ember of fire rain when it is warm, which lights a small flame where it lands. */
    private int tint = -1;
    private final float texU, texV;
    private AABB box;
    /** TWINKLE: the colour (alpha included) of the soft round light under it, 0 for none, and its radius. */
    private int roundGlow;
    private float roundR;

    private static final float[] XY = new float[2];

    /** Timing for the harness: when on, the time spent laying strokes adds up in {@link #profileNs}. */
    public static boolean profile;
    public static long profileNs;

    public StrokeParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz,
                          Look look, TextureAtlasSprite ink, int argb, float scale) {
        super(level, x, y, z);
        this.look = look;
        this.texU = (ink.getU0() + ink.getU1()) * 0.5f;
        this.texV = (ink.getV0() + ink.getV1()) * 0.5f;
        this.hasPhysics = false;
        this.gravity = 0;
        this.friction = 0.9f;
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        int max = look.max;
        s = new float[max * STRIDE];
        segs = new int[max];
        taper = new int[max];
        this.ink = new int[max];
        core = new int[max];
        seed = new int[max];
        glow = new int[max];
        hatch = new int[max];
        flicker = new boolean[max];
        anchored = new boolean[max];
        billboard = new boolean[max];
        curled = new boolean[max];
        build(scale, argb);
        float end = 0;
        for (int i = 0; i < n; i++) end = Math.max(end, s[i * STRIDE + DELAY] + s[i * STRIDE + LIFE]);
        lifetime = Mth.ceil(end) + 1;
        for (int i = 0; i < n; i++) {
            int o = i * STRIDE;
            float sp = (float) Math.sqrt(s[o + VX] * s[o + VX] + s[o + VY] * s[o + VY] + s[o + VZ] * s[o + VZ]);
            float off = (float) Math.sqrt(s[o + OX] * s[o + OX] + s[o + OY] * s[o + OY] + s[o + OZ] * s[o + OZ]);
            float life = s[o + LIFE] + s[o + DELAY];
            reach = Math.max(reach, (off + s[o + LEN] * 1.5f + s[o + TRAD]) * (1 + s[o + EXPAND] * life) + sp * life
                    + 0.5f * s[o + GRAV] * life * life);
            if (glow[i] != 0) glows = true;
        }
        if (roundGlow != 0) glows = true;
        reach += 0.5f + (float) Math.sqrt(xd * xd + yd * yd + zd * zd) * lifetime * 2;
        if (glows) Minecraft.getInstance().particleEngine.add(new HaloParticle(level, this, lifetime));
    }

    /** The top of the ground within a few blocks under where the particle was born (NaN over a drop), and that top
     *  against the camera for the frame being drawn. */
    private float ground = Float.NaN, groundRel;
    private boolean groundLooked;

    private void lookForGround() {
        groundLooked = true;
        var hit = level.clip(new net.minecraft.world.level.ClipContext(new net.minecraft.world.phys.Vec3(x, y + 0.4, z),
                new net.minecraft.world.phys.Vec3(x, y - 4, z), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.ANY, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) ground = (float) hit.getLocation().y;
    }

    double x() { return x; }
    double y() { return y; }
    double z() { return z; }

    // ------------------------------------------------------------------ the looks

    private void build(float sc, int argb) {
        var r = random;
        float vl = (float) Math.sqrt(xd * xd + yd * yd + zd * zd);
        float fx = vl > 1e-4f ? (float) (xd / vl) : 0, fy = vl > 1e-4f ? (float) (yd / vl) : 0, fz = vl > 1e-4f ? (float) (zd / vl) : 0;
        boolean moving = vl > 1e-4f;
        switch (look) {
            case STREAK -> {
                if (!moving) { float a = r.nextFloat() * Mth.TWO_PI; fx = Mth.cos(a); fz = Mth.sin(a); fy = 0; }
                float len = Math.min(2.2f, (0.45f + 0.6f * r.nextFloat()) * sc * (1 + 2f * vl));
                int inkC = argb == -1 ? AIR_INK : InkMath.darken(argb, 0.55f), coreC = argb == -1 ? AIR_FILL : InkMath.lighten(argb, 0.6f);
                float cl = sign() * rnd(0.4f, 1.4f);
                int i = stroke(0, 0, 0, fx, fy, fz, len, (0.016f + 0.012f * r.nextFloat()) * sc, 0, 0.015f,
                        r.nextInt(2), 7 + r.nextInt(5), 0.3f, 0.5f, InkMath.SPEAR, 8, inkC, coreC);
                curl(i, rnd(-0.15f, 0.15f), cl);
                if (r.nextFloat() < 0.5f && i >= 0) {
                    int o = i * STRIDE;
                    float off = 0.06f * sc;
                    int k = stroke(s[o + NX] * off, s[o + NY] * off, s[o + NZ] * off, fx, fy, fz, len * 0.6f, s[o + WID] * 0.6f, 0, 0.015f,
                            (int) s[o + DELAY] + 1, (int) s[o + LIFE] - 1, 0.3f, 0.5f, InkMath.SPEAR, 6, inkC, coreC);
                    sameSide(k, i);
                    curl(k, 0, cl * 1.2f);
                }
                friction = 0.88f;
            }
            case SPEED -> {
                if (!moving) { fx = 0; fy = 1; fz = 0; }
                float len = (1.1f + 1.3f * r.nextFloat()) * sc;
                float sg = sign();
                int i = stroke(-fx * len * 0.5f, -fy * len * 0.5f, -fz * len * 0.5f, fx, fy, fz, len, (0.010f + 0.010f * r.nextFloat()) * sc,
                        0, 0.01f, 0, 6 + r.nextInt(4), 0.25f, 0.5f, InkMath.SPEAR, 8, AIR_INK, AIR_FILL);
                curl(i, sg * rnd(0.1f, 0.25f), -sg * rnd(0.25f, 0.6f));
                friction = 1f;
            }
            case SICKLE -> {
                float a = r.nextFloat() * Mth.TWO_PI, dy = (r.nextFloat() - 0.5f) * 0.5f;
                float dx = Mth.cos(a), dz = Mth.sin(a);
                float dl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                dx /= dl; dy /= dl; dz /= dl;
                float len = (0.9f + 0.5f * r.nextFloat()) * sc;
                float wid = (0.03f + 0.015f * r.nextFloat()) * sc;
                float sg = sign(), lean = -sg * rnd(0.2f, 0.5f), cl = sg * rnd(2.4f, 3.6f);
                int i = stroke(-dx * len * 0.5f, -dy * len * 0.5f, -dz * len * 0.5f, dx, dy, dz, len, wid, 0, 0.012f,
                        0, 11 + r.nextInt(6), 0.3f, 0.55f, InkMath.SPEAR, 12, AIR_INK, AIR_FILL);
                curl(i, lean, cl);
                if (i >= 0 && r.nextFloat() < 0.6f) {
                    int o = i * STRIDE;
                    float off = -0.1f * sc;
                    int k = stroke(s[o + OX] + s[o + NX] * off, s[o + OY] + s[o + NY] * off, s[o + OZ] + s[o + NZ] * off, dx, dy, dz, len * 0.75f,
                            wid * 0.55f, 0, 0.015f, 1, (int) s[o + LIFE] - 1, 0.3f, 0.55f, InkMath.SPEAR, 10, AIR_INK, AIR_FILL);
                    sameSide(k, i);
                    curl(k, lean, cl * 0.85f);
                }
                if (r.nextFloat() < 0.35f) leaf(sc, dx * len * rnd(-0.3f, 0.5f), (r.nextFloat() - 0.5f) * 0.3f * sc, dz * len * rnd(-0.3f, 0.5f),
                        dx * 0.04f, 0.01f, dz * 0.04f, argb);
                friction = 0.9f;
            }
            case LEAF -> {
                leaf(sc, 0, 0, 0, 0, 0, 0, argb);
                friction = 0.95f;
            }
            case FLAME -> {
                // three or four long tongues licking up and curling over at the tips, pale with a warm pen line: drawn
                // like the wind's strokes, rising instead of blowing
                int tongues = 2 + r.nextInt(2);
                float sway = sign();
                for (int k = 0; k < tongues; k++) {
                    boolean hot = k == 0;
                    float lx = (r.nextFloat() - 0.5f) * 0.3f + fx * 0.5f, lz = (r.nextFloat() - 0.5f) * 0.3f + fz * 0.5f;
                    float ly = 1 + Math.max(0, fy) * 0.5f;
                    float dl = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
                    float len = (hot ? 0.55f + 0.25f * r.nextFloat() : 0.32f + 0.3f * r.nextFloat()) * sc;
                    int i = stroke((r.nextFloat() - 0.5f) * 0.18f * sc, 0, (r.nextFloat() - 0.5f) * 0.18f * sc, lx / dl, ly / dl, lz / dl,
                            len, (hot ? 0.036f : 0.022f + 0.008f * r.nextFloat()) * sc, 0, 0.015f,
                            r.nextInt(4), 10 + r.nextInt(6), 0.4f, 0.5f, InkMath.BASE, 12, hot ? FIRE_PEN_HOT : FIRE_PEN, FIRE_PAPER);
                    float s1 = r.nextFloat() < 0.75f ? sway : -sway;
                    curl(i, s1 * rnd(0.1f, 0.35f), -s1 * rnd(1.6f, 2.8f));
                    if (i >= 0) {
                        flicker[i] = true;
                        anchored[i] = true;
                        if (hot) glow[i] = FIRE_GLOW;
                    }
                }
                if (r.nextFloat() < 0.35f) spark(sc, 3 + r.nextInt(5));
                friction = 0.94f;
            }
            case BURST -> {
                // a flare: long fine lines thrown out from the middle that curl over as they fly, and a few small swirls,
                // in the wind's gust language with a warm pen
                int lines = 9 + r.nextInt(3);
                int inkC = argb == -1 ? FIRE_PEN : InkMath.darken(argb, 0.55f), coreC = argb == -1 ? FIRE_PAPER : InkMath.lighten(argb, 0.75f);
                float a0 = r.nextFloat() * Mth.TWO_PI, sg = sign();
                for (int k = 0; k < lines; k++) {
                    float dy = rnd(-0.45f, 0.8f), a = a0 + (k + rnd(-0.25f, 0.25f)) * Mth.TWO_PI / lines, h = (float) Math.sqrt(1 - dy * dy);
                    float dx = h * Mth.cos(a), dz = h * Mth.sin(a);
                    float sp = rnd(0.06f, 0.11f) * sc;
                    int i = stroke(dx * 0.12f * sc, dy * 0.12f * sc, dz * 0.12f * sc, dx, dy, dz, rnd(0.3f, 0.5f) * sc,
                            rnd(0.007f, 0.011f) * sc, 0, 0.01f, r.nextInt(2), 8 + r.nextInt(4), 0.25f, 0.45f, InkMath.SPEAR, 12, inkC, coreC);
                    bendToward(i, -dz * sg, 0, dx * sg, 0.01f);
                    curl(i, rnd(-0.05f, 0.2f), rnd(1.4f, 2.8f));
                    vel(i, dx * sp, dy * sp, dz * sp);
                }
                int swirls = 3 + r.nextInt(2);
                for (int k = 0; k < swirls; k++) {
                    float a = r.nextFloat() * Mth.TWO_PI, dy = rnd(-0.2f, 0.6f), h = (float) Math.sqrt(1 - dy * dy);
                    float dx = h * Mth.cos(a), dz = h * Mth.sin(a), rad = rnd(0.3f, 0.45f) * sc;
                    int i = stroke(dx * rad, dy * rad, dz * rad, dx, dy, dz, rnd(0.13f, 0.2f) * sc, rnd(0.008f, 0.011f) * sc, 0, 0.012f,
                            2 + r.nextInt(3), 10 + r.nextInt(4), 0.35f, 0.55f, InkMath.SPEAR, 12, inkC, coreC);
                    curl(i, 0, rnd(4.2f, 5.6f));
                    vel(i, dx * 0.05f * sc, dy * 0.05f * sc + 0.01f, dz * 0.05f * sc);
                }
                xd *= 0.15; yd *= 0.15; zd *= 0.15;
                friction = 0.84f;
            }
            case SPLASH -> {
                // a crown of four or five fine lips curling outward and over, and a bead or two thrown up
                int arcs = 4 + r.nextInt(2);
                float a0 = r.nextFloat() * Mth.TWO_PI;
                for (int k = 0; k < arcs; k++) {
                    float a = a0 + (k + r.nextFloat() * 0.5f) * Mth.TWO_PI / arcs, el = rnd(0.9f, 1.25f);
                    float c = Mth.cos(el);
                    float dx = c * Mth.cos(a), dy = Mth.sin(el), dz = c * Mth.sin(a);
                    int i = stroke(dx * 0.05f * sc, 0, dz * 0.05f * sc, dx, dy, dz, (0.34f + 0.16f * r.nextFloat()) * sc, (0.016f + 0.008f * r.nextFloat()) * sc,
                            0, 0.008f, r.nextInt(2), 10 + r.nextInt(4), 0.3f, 0.5f, InkMath.SPEAR, 10, WATER_INK, WATER_FILL);
                    bendToward(i, Mth.cos(a), 0, Mth.sin(a), 0.01f);
                    curl(i, 0, rnd(1.8f, 2.6f));
                }
                int drops = 1 + r.nextInt(2);
                for (int k = 0; k < drops; k++) {
                    float a = r.nextFloat() * Mth.TWO_PI, el = rnd(1.1f, 1.45f), c = Mth.cos(el);
                    float dx = c * Mth.cos(a), dy = Mth.sin(el), dz = c * Mth.sin(a);
                    float sp = rnd(0.07f, 0.11f) * sc;
                    int i = stroke(dx * 0.15f * sc, dy * 0.15f * sc, dz * 0.15f * sc, dx, dy, dz, 0.07f * sc, 0.024f * sc, 0, 0,
                            2 + r.nextInt(3), 9 + r.nextInt(3), 0.2f, 0.7f, InkMath.HEAD, 2, WATER_INK, WATER_FILL);
                    vel(i, dx * sp, dy * sp, dz * sp);
                    if (i >= 0) s[i * STRIDE + GRAV] = 0.02f * sc;
                }
                xd *= 0.15; yd *= 0.15; zd *= 0.15;
                friction = 0.8f;
            }
            case DROP -> {
                // a bead with a hairline tail along its fall
                follow = true;
                tint = argb;
                int dropInk = argb == -1 ? WATER_INK : InkMath.darken(argb, 0.5f), dropFill = argb == -1 ? WATER_FILL : argb;
                stroke(0, 0, 0, 0, -1, 0, 0.12f * sc, 0.022f * sc, 0, 0, 0, 24 + r.nextInt(16), 0.05f, 0.92f, InkMath.HEAD, 3, dropInk, dropFill);
                gravity = 0.9f;
                friction = 0.98f;
                hasPhysics = true;
                orientDrop();
            }
            case WISP -> {
                // one or two long soft curls of smoke that rise and slowly unroll
                int coreC = argb == -1 ? Drawn.SMOKE : argb, inkC = InkMath.darken(coreC, 0.5f);
                int curls = 1 + r.nextInt(2);
                float sg = sign();
                for (int k = 0; k < curls; k++) {
                    float a = r.nextFloat() * Mth.TWO_PI, side = 0.35f;
                    float dx = Mth.cos(a) * side, dy = 1, dz = Mth.sin(a) * side;
                    float dl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                    dx /= dl; dy /= dl; dz /= dl;
                    float len = (0.5f + 0.3f * r.nextFloat()) * sc;
                    int i = stroke((r.nextFloat() - 0.5f) * 0.2f * sc, 0, (r.nextFloat() - 0.5f) * 0.2f * sc, dx, dy, dz, len,
                            (0.018f + 0.008f * r.nextFloat()) * sc, 0, 0.012f, k * 3 + r.nextInt(3), 18 + r.nextInt(8), 0.45f, 0.55f,
                            InkMath.SPEAR, 12, inkC, coreC);
                    curl(i, sg * rnd(0.2f, 0.45f), -sg * rnd(2.2f, 3.4f));
                    vel(i, 0, 0.01f * sc, 0);
                }
                friction = 0.92f;
            }
            case STAR -> {
                // a fine four-point sparkle: needle rays, the upright pair longer
                int c = argb == -1 ? Drawn.SPARK : argb;
                int fill = InkMath.lighten(c, 0.7f), inkC = InkMath.darken(c, 0.5f), gl = InkMath.alpha(c, 0x38);
                float len = rnd(0.24f, 0.34f) * sc, wid = rnd(0.016f, 0.02f) * sc;
                int delay = r.nextInt(3), life = 9 + r.nextInt(6);
                float tilt = rnd(-0.2f, 0.2f), ct = Mth.cos(tilt), st = Mth.sin(tilt);
                star(-st, ct, len, wid, delay, life, inkC, fill, gl);
                star(ct, st, len * rnd(0.55f, 0.7f), wid * 0.85f, delay, life, inkC, fill, 0);
                friction = 0.92f;
            }
            case TWINKLE -> {
                int c = argb == -1 ? Drawn.SPARK : argb;
                int fill = InkMath.lighten(c, 0.75f), inkC = InkMath.darken(c, 0.55f);
                float half = rnd(0.14f, 0.18f) * sc, wid = rnd(0.02f, 0.024f) * sc;
                int life = 22 + r.nextInt(8);
                float tilt = rnd(-0.12f, 0.12f), ct = Mth.cos(tilt), st = Mth.sin(tilt);
                // four half rays from the middle out, the upright pair longer: they open from the centre and slip off their tips
                twinkle(-st, ct, half, wid, life, inkC, fill);
                twinkle(st, -ct, half, wid, life, inkC, fill);
                twinkle(ct, st, half * 0.7f, wid * 0.85f, life, inkC, fill);
                twinkle(-ct, -st, half * 0.7f, wid * 0.85f, life, inkC, fill);
                roundGlow = InkMath.alpha(InkMath.lighten(c, 0.3f), 0x34);
                roundR = half * 1.1f;
                friction = 0.92f;
            }
            case AIR_BURST -> {
                float nx = 0, ny = 1, nz = 0;
                if (moving) { nx = fx; ny = fy; nz = fz; }
                // two axes in the plane the gust spreads over
                float ex = ny * 0 - nz * 1, ey = nz * 0 - nx * 0, ez = nx * 1 - ny * 0;
                float el = (float) Math.sqrt(ex * ex + ey * ey + ez * ez);
                if (el < 1e-3f) { ex = 1; ey = 0; ez = 0; el = 1; }
                ex /= el; ey /= el; ez /= el;
                float gx = ny * ez - nz * ey, gy = nz * ex - nx * ez, gz = nx * ey - ny * ex;
                int lines = 12 + r.nextInt(5);
                for (int k = 0; k < lines; k++) {
                    float a = (k + r.nextFloat() * 0.8f) * Mth.TWO_PI / lines, ca = Mth.cos(a), sa = Mth.sin(a);
                    float drop = rnd(-0.06f, 0.1f);
                    float dx = ex * ca + gx * sa - nx * drop, dy = ey * ca + gy * sa - ny * drop, dz = ez * ca + gz * sa - nz * drop;
                    float dl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                    dx /= dl; dy /= dl; dz /= dl;
                    float off = rnd(0.2f, 0.45f) * sc, sp = rnd(0.12f, 0.32f) * sc;
                    boolean bold = r.nextInt(4) == 0;
                    int i = stroke(dx * off, dy * off, dz * off, dx, dy, dz, rnd(1.1f, 2.1f) * sc,
                            rnd(0.028f, 0.05f) * sc * (bold ? 1.5f : 1), 0, 0.012f, r.nextInt(2), 11 + r.nextInt(6),
                            0.25f, 0.5f, InkMath.SPEAR, 12, AIR_INK, AIR_FILL);
                    vel(i, dx * sp, dy * sp, dz * sp);
                    // curls sideways in the gust's own plane, like a drawn swirl of air
                    float sg = sign();
                    bendToward(i, (-ex * sa + gx * ca) * sg, (-ey * sa + gy * ca) * sg, (-ez * sa + gz * ca) * sg, 0.01f);
                    curl(i, rnd(-0.1f, 0.25f), rnd(1.4f, 3.4f));
                }
                int swirls = 3 + r.nextInt(2);
                for (int k = 0; k < swirls; k++) {
                    float a = r.nextFloat() * Mth.TWO_PI, ca = Mth.cos(a), sa = Mth.sin(a);
                    float rx = ex * ca + gx * sa, ry = ey * ca + gy * sa, rz = ez * ca + gz * sa;
                    float rad = rnd(0.9f, 1.3f) * sc;
                    int i = stroke(rx * rad, ry * rad, rz * rad, rx, ry, rz, rnd(0.3f, 0.42f) * sc, rnd(0.022f, 0.03f) * sc, 0, 0.015f,
                            2 + r.nextInt(3), 12 + r.nextInt(5), 0.35f, 0.6f, InkMath.SPEAR, 12, AIR_INK, AIR_FILL);
                    bendToward(i, nx, ny, nz, 0.01f);
                    curl(i, 0, rnd(4.5f, 5.8f));
                    vel(i, rx * 0.08f * sc + nx * 0.02f, ry * 0.08f * sc + ny * 0.02f, rz * 0.08f * sc + nz * 0.02f);
                }
                xd = yd = zd = 0;
                friction = 1;
            }
            case RING_TRACE -> {
                float rad = Math.max(0.2f, vl);
                float nx = moving ? fx : 0, ny = moving ? fy : 1, nz = moving ? fz : 0;
                float ex = -nz, ey = 0, ez = nx;
                float el = (float) Math.sqrt(ex * ex + ez * ez);
                if (el < 1e-3f) { ex = 1; ez = 0; el = 1; }
                ex /= el; ez /= el;
                float gx = ny * ez - nz * ey, gy = nz * ex - nx * ez, gz = nx * ey - ny * ex;
                int c = argb == -1 ? Drawn.SPARK : argb;
                int fill = InkMath.lighten(c, 0.6f), inkC = InkMath.darken(c, 0.55f), gl = InkMath.alpha(InkMath.lighten(c, 0.2f), 0x40);
                int arcs = 14;
                float phase = r.nextFloat() * Mth.TWO_PI, step = Mth.TWO_PI / arcs;
                float thick = sc * Math.min(1.6f, 0.75f + rad * 0.2f);
                for (int k = 0; k < arcs; k++) {
                    float span = step * rnd(1.08f, 1.3f);
                    float a0 = phase + k * step - step * 0.1f, a1 = a0 + span, am = (a0 + a1) * 0.5f;
                    float r0 = rad * rnd(0.985f, 1.015f), r1 = rad * rnd(0.985f, 1.015f);
                    float x0 = (ex * Mth.cos(a0) + gx * Mth.sin(a0)) * r0, y0 = (ey * Mth.cos(a0) + gy * Mth.sin(a0)) * r0, z0 = (ez * Mth.cos(a0) + gz * Mth.sin(a0)) * r0;
                    float x1 = (ex * Mth.cos(a1) + gx * Mth.sin(a1)) * r1, y1 = (ey * Mth.cos(a1) + gy * Mth.sin(a1)) * r1, z1 = (ez * Mth.cos(a1) + gz * Mth.sin(a1)) * r1;
                    float cx = x1 - x0, cy = y1 - y0, cz = z1 - z0, chord = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
                    float sag = rad * (1 - Mth.cos(span * 0.5f));
                    int i = stroke(x0 + nx * 0.06f, y0 + ny * 0.06f, z0 + nz * 0.06f, cx / chord, cy / chord, cz / chord, chord,
                            rnd(0.022f, 0.032f) * thick, sag / chord, 0.006f, Math.round(k * 0.7f), 26 + r.nextInt(7),
                            0.25f, 0.75f, InkMath.SPEAR, 4, inkC, fill);
                    if (i >= 0) {
                        int o = i * STRIDE;
                        s[o + NX] = ex * Mth.cos(am) + gx * Mth.sin(am);
                        s[o + NY] = ey * Mth.cos(am) + gy * Mth.sin(am);
                        s[o + NZ] = ez * Mth.cos(am) + gz * Mth.sin(am);
                        glow[i] = gl;
                    }
                }
                // the spell rising out of the drawing: thin curls lifting off the ring
                int curls = 4;
                for (int k = 0; k < curls; k++) {
                    float a = phase + (k + r.nextFloat() * 0.6f) * Mth.TWO_PI / curls;
                    float ox = (ex * Mth.cos(a) + gx * Mth.sin(a)) * rad, oy = (ey * Mth.cos(a) + gy * Mth.sin(a)) * rad, oz = (ez * Mth.cos(a) + gz * Mth.sin(a)) * rad;
                    float len = rnd(0.5f, 0.9f) * sc * Math.min(2f, (float) Math.sqrt(rad));
                    int i = stroke(ox, oy, oz, nx, ny, nz, len, rnd(0.012f, 0.017f) * sc, 0, 0.01f, 8 + r.nextInt(7), 14 + r.nextInt(7),
                            0.4f, 0.6f, InkMath.SPEAR, 10, inkC, fill);
                    float sg = sign();
                    bendToward(i, ox, oy, oz, 0.01f);
                    curl(i, sg * rnd(0.1f, 0.35f), -sg * rnd(1.8f, 3.2f));
                    vel(i, nx * 0.03f, ny * 0.03f, nz * 0.03f);
                    if (i >= 0) glow[i] = gl;
                }
                xd = yd = zd = 0;
                friction = 1;
            }
            case SPIRAL -> {
                if (!moving) { fx = 0; fy = 1; fz = 0; }
                float len = rnd(1.4f, 2.4f) * sc, rad = rnd(0.14f, 0.22f) * sc, ph = r.nextFloat() * Mth.TWO_PI, tw = rnd(4f, 7f);
                for (int k = 0; k < 2; k++) {
                    boolean lineOnly = k == 1;
                    int i = stroke(-fx * len * 0.5f, -fy * len * 0.5f, -fz * len * 0.5f, fx, fy, fz, len * (lineOnly ? 0.8f : 1),
                            (lineOnly ? 0.012f : 0.024f) * sc, 0, 0.006f, k, 8 + r.nextInt(5), 0.3f, 0.5f, InkMath.SPEAR, 12,
                            WATER_INK, lineOnly ? 0xFFFFFFFF : WATER_FILL);
                    if (i >= 0) {
                        int o = i * STRIDE;
                        s[o + TRAD] = rad * (lineOnly ? 0.75f : 1);
                        s[o + TWIST] = tw;
                        s[o + TPH] = ph + (lineOnly ? Mth.PI : 0);
                        s[o + SPIN] = 0.35f;
                    }
                }
                friction = 1;
            }
            case TRAIL -> {
                if (!moving) { fx = 0; fy = -1; fz = 0; }
                float len = Mth.clamp(vl * 2.5f, 0.5f, 2.0f) * sc;
                int i = stroke(0, 0, 0, -fx, -fy, -fz, len, rnd(0.016f, 0.026f) * sc, 0, 0.01f, 0, 8 + r.nextInt(5),
                        0.3f, 0.5f, InkMath.SPEAR, 12, AIR_INK, AIR_FILL);
                curl(i, rnd(-0.1f, 0.1f), sign() * rnd(1.2f, 2.6f));
                xd *= 0.1; yd *= 0.1; zd *= 0.1;
                friction = 0.9f;
            }
        }
    }

    /** A leaf the wind carries: a small pointed pen leaf with a hairline stem, that flutters. */
    private void leaf(float sc, float ox, float oy, float oz, float vx, float vy, float vz, int argb) {
        var r = random;
        float a = r.nextFloat() * Mth.TWO_PI, dy = rnd(-0.4f, 0.4f);
        float dx = Mth.cos(a), dz = Mth.sin(a);
        int inkC = argb == -1 || argb == Drawn.CLOUD ? LEAF_INK : InkMath.darken(argb, 0.55f);
        int coreC = argb == -1 || argb == Drawn.CLOUD ? LEAF_FILL : InkMath.lighten(argb, 0.4f);
        float len = rnd(0.13f, 0.18f) * sc;
        int delay = r.nextInt(3), life = 26 + r.nextInt(12);
        int i = stroke(ox, oy, oz, dx, dy, dz, len, len * 0.32f, 0.12f, 0.05f, delay, life, 0.15f, 0.8f, InkMath.SPEAR, 6, inkC, coreC);
        float cl = sign() * rnd(0.3f, 0.7f);
        curl(i, 0, cl);
        vel(i, vx, vy, vz);
        int k = stroke(ox - dx * len * 0.25f, oy - dy * len * 0.25f, oz - dz * len * 0.25f, dx, dy, dz, len * 0.9f, 0.006f * sc, 0, 0,
                delay, life, 0.15f, 0.8f, InkMath.SPEAR, 3, inkC, inkC);
        sameSide(k, i);
        curl(k, 0, cl);
        vel(k, vx, vy, vz);
    }

    /** A fire spark: a short pen streak flicked up and out after a delay. */
    private void spark(float sc, int delay) {
        var r = random;
        float dx = (r.nextFloat() - 0.5f) * 1.2f, dy = 1, dz = (r.nextFloat() - 0.5f) * 1.2f;
        float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        dx /= l; dy /= l; dz /= l;
        float sp = rnd(0.08f, 0.14f) * sc;
        int i = stroke(dx * 0.1f * sc, dy * 0.1f * sc, dz * 0.1f * sc, dx, dy, dz, 0.12f * sc, 0.02f * sc, 0, 0.03f,
                delay, 5 + r.nextInt(3), 0.3f, 0.5f, InkMath.SPEAR, 4, FIRE_PEN_HOT, FIRE_PAPER);
        curl(i, 0, sign() * rnd(0.6f, 1.5f));
        vel(i, dx * sp, dy * sp, dz * sp);
    }

    /** Stipple: tiny dots of ink thrown out round the middle. */
    private void stipple(float sc, int count, int inkC) {
        var r = random;
        for (int k = 0; k < count; k++) {
            float dy = r.nextFloat() * 2 - 1, a = r.nextFloat() * Mth.TWO_PI, h = (float) Math.sqrt(1 - dy * dy);
            float dx = h * Mth.cos(a), dz = h * Mth.sin(a), off = rnd(0.15f, 0.45f) * sc, sp = rnd(0.01f, 0.03f) * sc;
            int i = stroke(dx * off, dy * off, dz * off, dx, dy, dz, 0.035f * sc, 0.024f * sc, 0, 0, 1 + r.nextInt(4), 5 + r.nextInt(4),
                    0.2f, 0.6f, InkMath.SPEAR, 1, inkC, inkC);
            vel(i, dx * sp, dy * sp, dz * sp);
        }
    }

    /** One ray of a sparkle, in the camera's plane: {@code (dx, dy)} right and up, through the middle. */
    private void star(float dx, float dy, float len, float wid, int delay, int life, int inkC, int fill, int gl) {
        int i = stroke(-dx * len * 0.5f, -dy * len * 0.5f, 0, dx, dy, 0, len, wid, 0, 0, delay, life, 0.35f, 0.6f, InkMath.SPEAR, 4, inkC, fill);
        if (i < 0) return;
        int o = i * STRIDE;
        s[o + NX] = -dy;
        s[o + NY] = dx;
        s[o + NZ] = 0;
        billboard[i] = true;
        flicker[i] = true;
        glow[i] = gl;
    }

    /**
     * One half ray of a {@link Look#TWINKLE}, in the camera's plane from the middle out along {@code (dx, dy)} (right and
     * up): wide at the middle, pointed at its tip, never flickering, and with no pen boil (two segments).
     */
    private void twinkle(float dx, float dy, float len, float wid, int life, int inkC, int fill) {
        int i = stroke(0, 0, 0, dx, dy, 0, len, wid, 0, 0, 0, life, 0.3f, 0.7f, InkMath.BASE, 2, inkC, fill);
        if (i < 0) return;
        int o = i * STRIDE;
        s[o + NX] = -dy;
        s[o + NY] = dx;
        s[o + NZ] = 0;
        billboard[i] = true;
    }

    private float rnd(float a, float b) {
        return a + (b - a) * random.nextFloat();
    }

    private float sign() {
        return random.nextBoolean() ? 1 : -1;
    }

    /** Adds a stroke; its bend side is a random direction across it. Returns its index, or -1 when full. */
    private int stroke(float ox, float oy, float oz, float dx, float dy, float dz, float len, float wid, float bend, float jit,
                       int delay, int life, float grow, float snap, int taperMode, int segments, int inkC, int coreC) {
        if (n >= segs.length) return -1;
        int i = n++, o = i * STRIDE;
        s[o + OX] = ox; s[o + OY] = oy; s[o + OZ] = oz;
        s[o + DX] = dx; s[o + DY] = dy; s[o + DZ] = dz;
        // a random direction across the stroke for its bend
        float rx = random.nextFloat() - 0.5f, ry = random.nextFloat() - 0.5f, rz = random.nextFloat() - 0.5f;
        float nx = dy * rz - dz * ry, ny = dz * rx - dx * rz, nz = dx * ry - dy * rx;
        float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl < 1e-4f) { nx = 0; ny = 0; nz = 1; nl = 1; }
        s[o + NX] = nx / nl; s[o + NY] = ny / nl; s[o + NZ] = nz / nl;
        s[o + LEN] = len; s[o + WID] = wid; s[o + BEND] = bend; s[o + JIT] = jit;
        s[o + DELAY] = delay; s[o + LIFE] = Math.max(2, life); s[o + GROW] = grow; s[o + SNAP] = snap;
        segs[i] = Math.max(1, Math.min(InkStroke.MAX_POINTS - 1, segments));
        taper[i] = taperMode;
        ink[i] = inkC;
        core[i] = coreC;
        seed[i] = random.nextInt();
        return i;
    }

    /** Stroke {@code i} sweeps off its direction by {@code lean} and curls {@code curl} radians by its head. */
    private void curl(int i, float lean, float curl) {
        if (i < 0) return;
        if (curves == null) curves = new float[segs.length * CURVE];
        InkMath.curve(lean, curl, curves, i * CURVE);
        curled[i] = true;
    }

    /** Stroke {@code k} bends to the same side as stroke {@code i}. */
    private void sameSide(int k, int i) {
        if (k < 0 || i < 0) return;
        System.arraycopy(s, i * STRIDE + NX, s, k * STRIDE + NX, 3);
    }

    private void vel(int i, float vx, float vy, float vz) {
        if (i < 0) return;
        int o = i * STRIDE;
        s[o + VX] = vx; s[o + VY] = vy; s[o + VZ] = vz;
    }

    /** Points stroke {@code i}'s bend across it, toward {@code (x, y, z)} with the part along it taken out (away for a negative bend). */
    private void bendToward(int i, float x, float y, float z, float bend) {
        if (i < 0) return;
        int o = i * STRIDE;
        float d = x * s[o + DX] + y * s[o + DY] + z * s[o + DZ];
        float nx = x - d * s[o + DX], ny = y - d * s[o + DY], nz = z - d * s[o + DZ];
        float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-4f) return;
        if (bend < 0) { l = -l; bend = -bend; }
        s[o + NX] = nx / l; s[o + NY] = ny / l; s[o + NZ] = nz / l;
        s[o + BEND] = bend;
    }

    /** A drop's streak lies along its flight, its head (the drop) at the particle, longer the faster it falls. */
    private void orientDrop() {
        double l = Math.sqrt(xd * xd + yd * yd + zd * zd);
        float dx = 0, dy = -1, dz = 0;
        if (l > 0.01) { dx = (float) (xd / l); dy = (float) (yd / l); dz = (float) (zd / l); }
        float len = (float) Math.min(0.6, 0.12 + l * 1.2);
        s[DX] = dx; s[DY] = dy; s[DZ] = dz;
        s[LEN] = len;
        s[OX] = -dx * len; s[OY] = -dy * len; s[OZ] = -dz * len;
    }

    // ------------------------------------------------------------------ life

    @Override
    public void tick() {
        super.tick();
        if (removed) return;
        switch (look) {
            case FLAME -> yd += 0.003;
            case WISP -> yd += 0.002;
            case STAR, TWINKLE -> yd += 0.001;
            case LEAF -> {
                yd -= 0.003;
                xd += Mth.sin(age * 0.35f + seed[0]) * 0.004;
                zd += Mth.cos(age * 0.29f + seed[0]) * 0.004;
            }
            case DROP -> {
                if (onGround) {
                    // only a warm drop (an ember of fire rain) lights a small flame where it lands; every tinted water
                    // drop (a spell's droplets and spray) splashes like a plain one. Before 2.0.1 any tinted drop lit a
                    // flame, so a Tidal Ring's spray seemed to throw fire about.
                    if (DrawnFx.drawn())
                        level.addParticle(warm(tint) ? Drawn.only(ModParticles.CEL_FLAME, -1, 0.45f) : Drawn.only(ModParticles.CEL_SPLASH, -1, 0.5f),
                                x, y + 0.05, z, 0, 0, 0);
                    remove();
                    return;
                }
            }
            default -> {}
        }
        if (follow) orientDrop();
    }

    /** Whether a drop's tint is warm (red well over blue): an ember, not water. */
    static boolean warm(int argb) {
        return argb != -1 && ((argb >> 16) & 0xFF) > (argb & 0xFF) + 24;
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTicks) {
        draw(buffer, camera, partialTicks, false);
    }

    /** The glowing strokes' soft light, for the {@link HaloParticle}. */
    void renderGlow(VertexConsumer buffer, Camera camera, float partialTicks) {
        draw(buffer, camera, partialTicks, true);
    }

    private void draw(VertexConsumer buffer, Camera camera, float partialTicks, boolean light) {
        long t0 = profile ? System.nanoTime() : 0;
        var cam = camera.getPosition();
        float px = (float) (Mth.lerp(partialTicks, xo, x) - cam.x);
        float py = (float) (Mth.lerp(partialTicks, yo, y) - cam.y);
        float pz = (float) (Mth.lerp(partialTicks, zo, z) - cam.z);
        float now = age + partialTicks;
        int step = age >> 1;
        Vector3f left = camera.getLeftVector(), up = camera.getUpVector();
        if (!groundLooked) lookForGround();
        groundRel = Float.isNaN(ground) ? Float.NaN : (float) (ground + 0.03 - cam.y);
        if (light && roundGlow != 0) disc(buffer, px, py, pz, now, left, up);
        for (int i = 0; i < n; i++) {
            if (light && glow[i] == 0) continue;
            int pts = shape(i, now, step, px, py, pz, left, up);
            if (pts == 0) continue;
            float wid = s[i * STRIDE + WID];
            if (light) {
                InkStroke.emitGlow(buffer, null, pts, 0, 0, 0, Math.max(0.05f, wid * 2.6f), glow[i], texU, texV, 0xF000F0);
            } else {
                InkStroke.emit(buffer, null, pts, 0, 0, 0, Math.max(0.005f, wid * 0.3f), ink[i], core[i], texU, texV, 0xF000F0);
                if (hatch[i] > 0)
                    InkStroke.hatch(buffer, null, pts, 0, 0, 0, 0.08f, 0.45f, hatch[i], Math.max(0.0035f, wid * 0.12f), 0.45f, ink[i], texU, texV, 0xF000F0);
            }
        }
        if (profile) profileNs += System.nanoTime() - t0;
    }

    /**
     * A TWINKLE's soft round light facing the camera: lit in the middle, clear at its rim, swelling in and out over the
     * twinkle's life (a smooth curve, no flicker).
     */
    private void disc(VertexConsumer vc, float px, float py, float pz, float now, Vector3f left, Vector3f up) {
        float p = (now - s[DELAY]) / s[LIFE];
        if (p <= 0 || p >= 1) return;
        float env = Mth.sin(Mth.PI * p);
        int a = Math.round((roundGlow >>> 24) * env);
        if (a <= 0) return;
        int lit = (a << 24) | (roundGlow & 0xFFFFFF), clear = roundGlow & 0xFFFFFF;
        float r = roundR * (0.7f + 0.3f * env);
        int seg = 10;
        float c0 = r, s0 = 0;
        for (int k = 1; k <= seg; k++) {
            float t = k * Mth.TWO_PI / seg, c1 = Mth.cos(t) * r, s1 = Mth.sin(t) * r;
            discVert(vc, px, py, pz, lit);
            discVert(vc, px, py, pz, lit);
            discVert(vc, px + left.x() * c1 + up.x() * s1, py + left.y() * c1 + up.y() * s1, pz + left.z() * c1 + up.z() * s1, clear);
            discVert(vc, px + left.x() * c0 + up.x() * s0, py + left.y() * c0 + up.y() * s0, pz + left.z() * c0 + up.z() * s0, clear);
            c0 = c1;
            s0 = s1;
        }
    }

    private void discVert(VertexConsumer vc, float x, float y, float z, int argb) {
        vc.addVertex(x, y, z).setUv(texU, texV).setColor(argb).setLight(0xF000F0);
    }

    /** Lays stroke {@code i} at this moment into {@link InkStroke#P} and {@link InkStroke#W}; returns its point count, 0 when not showing. */
    private int shape(int i, float now, int step, float px, float py, float pz, Vector3f left, Vector3f up) {
        int o = i * STRIDE;
        float t = now - s[o + DELAY], life = s[o + LIFE];
        if (t <= 0 || t >= life) return 0;
        float p = t / life;
        float head = InkMath.head(p, s[o + GROW]), tail = InkMath.tail(p, s[o + SNAP]);
        if (head - tail < 0.02f) return 0;
        float[] P = InkStroke.P, W = InkStroke.W;
        float len = s[o + LEN];
        if (flicker[i]) len *= 0.78f + 0.36f * (InkMath.noise(seed[i], 99, step) * 0.5f + 0.5f);
        float grow = 1 + s[o + EXPAND] * t;
        // lifting away: the stroke is also flung on along itself
        float fling = tail * tail * 0.3f * len;
        float vx = s[o + VX] * t, vy = s[o + VY] * t - 0.5f * s[o + GRAV] * t * t, vz = s[o + VZ] * t;
        float dx = s[o + DX], dy = s[o + DY], dz = s[o + DZ];
        float nx = s[o + NX], ny = s[o + NY], nz = s[o + NZ];
        float ox = s[o + OX], oy = s[o + OY], oz = s[o + OZ];
        if (billboard[i]) {
            // right = -left; the stored vectors are (right, up) in the camera's plane
            float rx = -left.x(), ry = -left.y(), rz = -left.z();
            float wx = dx * rx + dy * up.x(), wy = dx * ry + dy * up.y(), wz = dx * rz + dy * up.z();
            float qx = nx * rx + ny * up.x(), qy = nx * ry + ny * up.y(), qz = nx * rz + ny * up.z();
            float ax = ox * rx + oy * up.x(), ay = ox * ry + oy * up.y(), az = ox * rz + oy * up.z();
            dx = wx; dy = wy; dz = wz;
            nx = qx; ny = qy; nz = qz;
            ox = ax; oy = ay; oz = az;
        }
        // second axis across the stroke, for jitter and spirals
        float mx = dy * nz - dz * ny, my = dz * nx - dx * nz, mz = dx * ny - dy * nx;
        float bend = s[o + BEND] * len, jit = s[o + JIT] * len;
        float wid = s[o + WID] * Math.min(1, 0.35f + 2.5f * (head - tail));
        float trad = s[o + TRAD] * grow;
        int seg = segs[i];
        boolean c = curled[i];
        for (int k = 0; k <= seg; k++) {
            float u = (float) k / seg;
            float a = tail + (head - tail) * u;
            float along, across;
            if (c) {
                InkMath.curveAt(curves, i * CURVE, a, XY);
                along = XY[0] * len + fling;
                across = XY[1] * len;
            } else {
                along = a * len + fling;
                across = 4 * a * (1 - a) * bend;
            }
            float j1 = 0, j2 = 0;
            if (jit > 0 && !(anchored[i] && k == 0)) {
                j1 = InkMath.noise(seed[i], k, step) * jit;
                j2 = InkMath.noise(seed[i], k + 17, step) * jit;
            }
            float lx = ox + dx * along + nx * (across + j1) + mx * j2;
            float ly = oy + dy * along + ny * (across + j1) + my * j2;
            float lz = oz + dz * along + nz * (across + j1) + mz * j2;
            if (trad > 0) {
                float th = s[o + TPH] + s[o + TWIST] * a + s[o + SPIN] * t;
                float cs = Mth.cos(th) * trad, sn = Mth.sin(th) * trad;
                lx += nx * cs + mx * sn;
                ly += ny * cs + my * sn;
                lz += nz * cs + mz * sn;
            }
            P[k * 3] = px + lx * grow + vx;
            P[k * 3 + 1] = py + ly * grow + vy;
            P[k * 3 + 2] = pz + lz * grow + vz;
            if (!Float.isNaN(groundRel) && P[k * 3 + 1] < groundRel) {
                // a line meeting the ground is not swallowed by it: it lies down on the top and runs on outward from
                // where it was thrown, as a wave spreads over a floor
                float depth = groundRel - P[k * 3 + 1];
                float ex = P[k * 3] - px, ez = P[k * 3 + 2] - pz, el = (float) Math.sqrt(ex * ex + ez * ez);
                if (el < 1e-3f) { ex = dx; ez = dz; el = (float) Math.sqrt(ex * ex + ez * ez); }
                if (el > 1e-3f) {
                    P[k * 3] += ex / el * depth * 1.6f;
                    P[k * 3 + 2] += ez / el * depth * 1.6f;
                }
                P[k * 3 + 1] = groundRel;
            }
            // uneven pen pressure along the line, boiling with the joints
            float press = seg < 3 ? 1 : 0.8f + 0.4f * (InkMath.noise(seed[i], k + 33, step) * 0.5f + 0.5f);
            W[k] = wid * InkMath.taper(taper[i], u) * press;
        }
        return seg + 1;
    }

    /** Big enough for every stroke wherever it flies; made again only when the particle has moved. */
    @Override
    public AABB getRenderBoundingBox(float partialTicks) {
        if (box == null || box.minX != x - reach || box.minY != y - reach || box.minZ != z - reach)
            box = new AABB(x - reach, y - reach, z - reach, x + reach, y + reach, z + reach);
        return box;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return WitchRenderTypes.CEL_PARTICLES;
    }
}
