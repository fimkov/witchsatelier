package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.registry.ModParticles;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/**
 * One gesture of the Drawn effect style: a handful of uneven ink strokes (see {@link InkStroke}) drawn round one
 * point. Every stroke has its own length, width, bend, delay, life and speed; it is born as a point, shoots out to
 * its length, then snaps away (its tail races after its head), and its joints jitter on 2s, as hand-drawn effects
 * boil. The {@link Look} picks how the strokes are thrown: speed lines, wind slashes, flame tongues and sparks, burst
 * lines, splash arcs, drops, smoke curls, crackling ticks, and the shoes' air burst and broken shock ring.
 * <p>
 * All strokes are made when the particle is (a few small arrays, sized for its look); each frame only
 * computes points into shared scratch arrays.
 */
public class StrokeParticle extends Particle {
    public enum Look {
        STREAK(2), SICKLE(2), FLAME(4), BURST(12), SPLASH(10), DROP(1), WISP(3), CRACKLE(6), AIR_BURST(22), SHOCK_RING(12), SPEED(1);

        /** The most strokes one particle of this look has. */
        final int max;

        Look(int max) {
            this.max = max;
        }
    }

    /** Wind and air: white lines with a deep teal ink edge (white alone vanishes against snow and cloud). */
    static final int AIR_INK = 0xFF2C7462, AIR_CORE = 0xFFF4FFFA;
    static final int FIRE_INK = 0xFFC22E16, FIRE_CORE = 0xFFFFD36A;
    static final int FIRE_INNER_INK = 0xFFF07A1E, FIRE_INNER_CORE = 0xFFFFF6D2;
    static final int SPARK_INK = 0xFFE0601A, SPARK_CORE = 0xFFFFF4C0;
    static final int WATER_INK = 0xFF1C56A4, WATER_CORE = 0xFFE2F6FF;

    // per stroke, STRIDE floats: start offset, direction, bend direction, own velocity
    private static final int OX = 0, OY = 1, OZ = 2, DX = 3, DY = 4, DZ = 5, NX = 6, NY = 7, NZ = 8, VX = 9, VY = 10, VZ = 11,
            LEN = 12, WID = 13, BEND = 14, JIT = 15, DELAY = 16, LIFE = 17, GROW = 18, SNAP = 19, EXPAND = 20, STRIDE = 21;

    private final Look look;
    private final float[] s;
    /** Per stroke: segment count, taper mode, ink, core, seed, flags. */
    private final int[] segs, taper, ink, core, seed;
    private final boolean[] flicker, anchored;
    private int n;
    private float reach;
    /** DROP: its one stroke follows the flight, head at the particle. */
    private boolean follow;
    private final float texU, texV;
    private AABB box;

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
        flicker = new boolean[max];
        anchored = new boolean[max];
        build(scale, argb);
        float end = 0;
        for (int i = 0; i < n; i++) end = Math.max(end, s[i * STRIDE + DELAY] + s[i * STRIDE + LIFE]);
        lifetime = Mth.ceil(end) + 1;
        for (int i = 0; i < n; i++) {
            int o = i * STRIDE;
            float sp = (float) Math.sqrt(s[o + VX] * s[o + VX] + s[o + VY] * s[o + VY] + s[o + VZ] * s[o + VZ]);
            float off = (float) Math.sqrt(s[o + OX] * s[o + OX] + s[o + OY] * s[o + OY] + s[o + OZ] * s[o + OZ]);
            float life = s[o + LIFE] + s[o + DELAY];
            reach = Math.max(reach, (off + s[o + LEN] * 1.5f) * (1 + s[o + EXPAND] * life) + sp * life);
        }
        reach += 0.5f + (float) Math.sqrt(vx * vx + vy * vy + vz * vz) * lifetime;
    }

    // ------------------------------------------------------------------ the looks

    private void build(float sc, int argb) {
        var r = random;
        float vl = (float) Math.sqrt(xd * xd + yd * yd + zd * zd);
        float fx = vl > 1e-4f ? (float) (xd / vl) : 0, fy = vl > 1e-4f ? (float) (yd / vl) : 0, fz = vl > 1e-4f ? (float) (zd / vl) : 0;
        boolean moving = vl > 1e-4f;
        switch (look) {
            case STREAK -> {
                if (!moving) { float a = r.nextFloat() * Mth.TWO_PI; fx = Mth.cos(a); fz = Mth.sin(a); fy = 0; }
                float len = Math.min(2.5f, (0.45f + 0.6f * r.nextFloat()) * sc * (1 + 2.5f * vl));
                int inkC = argb == -1 ? AIR_INK : InkMath.darken(argb, 0.45f), coreC = argb == -1 ? AIR_CORE : InkMath.lighten(argb, 0.45f);
                int i = stroke(0, 0, 0, fx, fy, fz, len, (0.022f + 0.02f * r.nextFloat()) * sc, rnd(0.04f, 0.14f), 0.02f,
                        r.nextInt(2), 6 + r.nextInt(5), 0.3f, 0.45f, InkMath.SPEAR, 4, inkC, coreC);
                if (r.nextFloat() < 0.5f && i >= 0) {
                    int o = i * STRIDE;
                    float off = 0.07f * sc;
                    stroke(s[o + NX] * off, s[o + NY] * off, s[o + NZ] * off, fx, fy, fz, len * 0.65f, s[o + WID] * 0.6f, s[o + BEND], 0.02f,
                            (int) s[o + DELAY] + 1, (int) s[o + LIFE] - 1, 0.3f, 0.45f, InkMath.SPEAR, 3, inkC, coreC);
                }
                friction = 0.88f;
            }
            case SPEED -> {
                if (!moving) { fx = 0; fy = 1; fz = 0; }
                float len = (1.2f + 1.6f * r.nextFloat()) * sc;
                stroke(-fx * len * 0.5f, -fy * len * 0.5f, -fz * len * 0.5f, fx, fy, fz, len, (0.014f + 0.022f * r.nextFloat()) * sc,
                        rnd(0.01f, 0.04f), 0.015f, 0, 6 + r.nextInt(4), 0.25f, 0.45f, InkMath.SPEAR, 4, AIR_INK, AIR_CORE);
                friction = 1f;
            }
            case SICKLE -> {
                float a = r.nextFloat() * Mth.TWO_PI, dy = (r.nextFloat() - 0.5f) * 0.6f;
                float dx = Mth.cos(a), dz = Mth.sin(a);
                float len = (0.7f + 0.4f * r.nextFloat()) * sc;
                float wid = (0.06f + 0.03f * r.nextFloat()) * sc;
                int i = stroke(-dx * len * 0.5f, -dy * len * 0.5f, -dz * len * 0.5f, dx, dy, dz, len, wid, rnd(0.26f, 0.4f), 0.015f,
                        0, 7 + r.nextInt(5), 0.22f, 0.5f, InkMath.SPEAR, 6, AIR_INK, AIR_CORE);
                if (i >= 0 && r.nextFloat() < 0.6f) {
                    int o = i * STRIDE;
                    float off = -0.13f * sc;
                    stroke(s[o + OX] + s[o + NX] * off, s[o + OY] + s[o + NY] * off, s[o + OZ] + s[o + NZ] * off, dx, dy, dz, len * 0.7f,
                            wid * 0.6f, s[o + BEND], 0.02f, 1, (int) s[o + LIFE] - 1, 0.22f, 0.5f, InkMath.SPEAR, 5, AIR_INK, AIR_CORE);
                }
                friction = 0.9f;
            }
            case FLAME -> {
                int tongues = 2 + r.nextInt(2);
                for (int k = 0; k < tongues; k++) {
                    boolean inner = k == tongues - 1;
                    float lx = (r.nextFloat() - 0.5f) * 0.7f + fx * 0.5f, lz = (r.nextFloat() - 0.5f) * 0.7f + fz * 0.5f;
                    float ly = 1 + Math.max(0, fy) * 0.5f;
                    float dl = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
                    float len = (inner ? 0.2f + 0.15f * r.nextFloat() : 0.3f + 0.22f * r.nextFloat()) * sc;
                    int i = stroke((r.nextFloat() - 0.5f) * 0.12f * sc, 0, (r.nextFloat() - 0.5f) * 0.12f * sc, lx / dl, ly / dl, lz / dl,
                            len, (inner ? 0.05f : 0.075f + 0.035f * r.nextFloat()) * sc, rnd(0.08f, 0.2f), 0.1f,
                            r.nextInt(3), 6 + r.nextInt(5), 0.3f, 0.55f, InkMath.BASE, 5,
                            inner ? FIRE_INNER_INK : FIRE_INK, inner ? FIRE_INNER_CORE : FIRE_CORE);
                    if (i >= 0) { flicker[i] = true; anchored[i] = true; }
                }
                if (r.nextFloat() < 0.6f) spark(sc, 1 + r.nextInt(4));
                friction = 0.94f;
            }
            case BURST -> {
                int lines = 9 + r.nextInt(4);
                int inkC = argb == -1 ? FIRE_INK : InkMath.darken(argb, 0.45f), coreC = argb == -1 ? FIRE_CORE : InkMath.lighten(argb, 0.35f);
                for (int k = 0; k < lines; k++) {
                    float dy = r.nextFloat() * 2 - 1, a = r.nextFloat() * Mth.TWO_PI, h = (float) Math.sqrt(1 - dy * dy);
                    float dx = h * Mth.cos(a), dz = h * Mth.sin(a);
                    float sp = (0.04f + 0.1f * r.nextFloat()) * sc;
                    int i = stroke(dx * 0.12f * sc, dy * 0.12f * sc, dz * 0.12f * sc, dx, dy, dz, (0.35f + 0.55f * r.nextFloat()) * sc,
                            (0.04f + 0.04f * r.nextFloat()) * sc * (k % 4 == 0 ? 1.5f : 1), rnd(0.02f, 0.1f), 0.03f,
                            r.nextInt(3), 5 + r.nextInt(4), 0.25f, 0.4f, InkMath.HEAD, 4, inkC, coreC);
                    vel(i, dx * sp, dy * sp, dz * sp);
                }
                xd *= 0.15; yd *= 0.15; zd *= 0.15;
                friction = 0.8f;
            }
            case SPLASH -> {
                int arcs = 5 + r.nextInt(3);
                for (int k = 0; k < arcs; k++) {
                    float a = (k + r.nextFloat() * 0.7f) * Mth.TWO_PI / arcs, el = rnd(0.6f, 1.2f);
                    float c = Mth.cos(el);
                    float dx = c * Mth.cos(a), dy = Mth.sin(el), dz = c * Mth.sin(a);
                    int i = stroke(0, 0, 0, dx, dy, dz, (0.3f + 0.25f * r.nextFloat()) * sc, (0.035f + 0.025f * r.nextFloat()) * sc,
                            0, 0.02f, r.nextInt(2), 6 + r.nextInt(4), 0.3f, 0.5f, InkMath.SPEAR, 5, WATER_INK, WATER_CORE);
                    // bend down, in the arc's own vertical plane: a fountain's curve
                    bendToward(i, 0, -1, 0, rnd(0.18f, 0.3f));
                }
                int drops = 2 + r.nextInt(2);
                for (int k = 0; k < drops; k++) {
                    float a = r.nextFloat() * Mth.TWO_PI, el = rnd(0.9f, 1.4f), c = Mth.cos(el);
                    float dx = c * Mth.cos(a), dy = Mth.sin(el), dz = c * Mth.sin(a);
                    float sp = rnd(0.07f, 0.13f) * sc;
                    int i = stroke(dx * 0.2f * sc, dy * 0.2f * sc, dz * 0.2f * sc, dx, dy, dz, 0.12f * sc, 0.03f * sc, 0, 0,
                            1 + r.nextInt(3), 5 + r.nextInt(3), 0.2f, 0.6f, InkMath.HEAD, 2, WATER_INK, WATER_CORE);
                    vel(i, dx * sp, dy * sp, dz * sp);
                }
                xd *= 0.15; yd *= 0.15; zd *= 0.15;
                friction = 0.8f;
            }
            case DROP -> {
                follow = true;
                stroke(0, 0, 0, 0, -1, 0, 0.12f * sc, 0.032f * sc, 0, 0, 0, 24 + r.nextInt(16), 0.05f, 0.92f, InkMath.HEAD, 2, WATER_INK, WATER_CORE);
                gravity = 0.9f;
                friction = 0.98f;
                hasPhysics = true;
                orientDrop();
            }
            case WISP -> {
                int coreC = argb == -1 ? Drawn.SMOKE : argb, inkC = InkMath.darken(coreC, 0.5f);
                int curls = 2 + r.nextInt(2);
                for (int k = 0; k < curls; k++) {
                    float a = r.nextFloat() * Mth.TWO_PI, dy = (r.nextFloat() - 0.3f) * 0.8f;
                    float dx = Mth.cos(a), dz = Mth.sin(a);
                    float len = (0.25f + 0.2f * r.nextFloat()) * sc;
                    stroke((r.nextFloat() - 0.5f) * 0.25f * sc - dx * len * 0.5f, (r.nextFloat() - 0.5f) * 0.2f * sc,
                            (r.nextFloat() - 0.5f) * 0.25f * sc - dz * len * 0.5f, dx, dy, dz, len, (0.03f + 0.02f * r.nextFloat()) * sc,
                            rnd(0.35f, 0.5f), 0.03f, r.nextInt(5), 11 + r.nextInt(7), 0.4f, 0.6f, InkMath.SPEAR, 5, inkC, coreC);
                }
                friction = 0.92f;
            }
            case CRACKLE -> {
                int coreC = InkMath.lighten(argb == -1 ? Drawn.SPARK : argb, 0.3f), inkC = InkMath.darken(argb == -1 ? Drawn.SPARK : argb, 0.45f);
                int ticks = 4 + r.nextInt(3);
                for (int k = 0; k < ticks; k++) {
                    float dy = r.nextFloat() * 2 - 1, a = r.nextFloat() * Mth.TWO_PI, h = (float) Math.sqrt(1 - dy * dy);
                    float dx = h * Mth.cos(a), dz = h * Mth.sin(a);
                    float off = rnd(0.06f, 0.14f) * sc, sp = rnd(0.01f, 0.03f) * sc;
                    int i = stroke(dx * off, dy * off, dz * off, dx, dy, dz, rnd(0.15f, 0.3f) * sc, rnd(0.022f, 0.038f) * sc, rnd(0, 0.15f), 0.08f,
                            r.nextInt(7), 3 + r.nextInt(3), 0.35f, 0.55f, InkMath.HEAD, 3, inkC, coreC);
                    vel(i, dx * sp, dy * sp, dz * sp);
                }
                friction = 0.9f;
            }
            case AIR_BURST -> {
                int lines = 18 + r.nextInt(5);
                for (int k = 0; k < lines; k++) {
                    float a = (k + r.nextFloat() * 0.8f) * Mth.TWO_PI / lines;
                    float dx = Mth.cos(a), dz = Mth.sin(a), dy = -rnd(0, 0.14f);
                    float dl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                    dx /= dl; dy /= dl; dz /= dl;
                    float off = rnd(0.3f, 0.6f) * sc, sp = rnd(0.22f, 0.7f) * sc;
                    boolean bold = r.nextInt(4) == 0;
                    int i = stroke(dx * off, dy * off - 0.05f, dz * off, dx, dy, dz, rnd(1.0f, 2.4f) * sc,
                            rnd(0.022f, 0.045f) * sc * (bold ? 1.9f : 1), rnd(0, 0.14f), 0.035f, r.nextInt(3), 7 + r.nextInt(6),
                            0.2f, 0.4f, InkMath.HEAD, 5, AIR_INK, AIR_CORE);
                    vel(i, dx * sp, dy * sp, dz * sp);
                    if (i >= 0) bendToward(i, -dz, 0.3f, dx, s[i * STRIDE + BEND] * (r.nextBoolean() ? 1 : -1));
                }
            }
            case SHOCK_RING -> {
                int arcs = 9 + r.nextInt(4);
                float rad = 0.6f * sc;
                for (int k = 0; k < arcs; k++) {
                    float span = Mth.TWO_PI / arcs * rnd(0.45f, 0.8f);
                    float a0 = (k + r.nextFloat() * 0.3f) * Mth.TWO_PI / arcs, a1 = a0 + span, am = (a0 + a1) * 0.5f;
                    float x0 = Mth.cos(a0) * rad, z0 = Mth.sin(a0) * rad, x1 = Mth.cos(a1) * rad, z1 = Mth.sin(a1) * rad;
                    float cx = x1 - x0, cz = z1 - z0, chord = (float) Math.sqrt(cx * cx + cz * cz);
                    float sag = rad * (1 - Mth.cos(span * 0.5f));
                    float y0 = (r.nextFloat() - 0.5f) * 0.08f * sc;
                    int i = stroke(x0, y0, z0, cx / chord, 0, cz / chord, chord, rnd(0.04f, 0.08f) * sc, sag / chord, 0.03f,
                            r.nextInt(2), 7 + r.nextInt(4), 0.15f, 0.5f, InkMath.SPEAR, 4, AIR_INK, AIR_CORE);
                    if (i >= 0) {
                        int o = i * STRIDE;
                        s[o + NX] = Mth.cos(am);
                        s[o + NY] = 0;
                        s[o + NZ] = Mth.sin(am);
                        s[o + EXPAND] = rnd(0.18f, 0.26f);
                    }
                }
            }
        }
        if (look == Look.AIR_BURST || look == Look.SHOCK_RING) {
            xd = yd = zd = 0;
            friction = 1;
        }
    }

    /** A fire spark: a short bright streak shot up and out after a delay. */
    private void spark(float sc, int delay) {
        var r = random;
        float dx = (r.nextFloat() - 0.5f) * 1.2f, dy = 1, dz = (r.nextFloat() - 0.5f) * 1.2f;
        float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        dx /= l; dy /= l; dz /= l;
        float sp = rnd(0.1f, 0.18f) * sc;
        int i = stroke(dx * 0.1f * sc, dy * 0.1f * sc, dz * 0.1f * sc, dx, dy, dz, 0.13f * sc, 0.022f * sc, rnd(0, 0.2f), 0.05f,
                delay, 4 + r.nextInt(3), 0.3f, 0.5f, InkMath.SPEAR, 3, SPARK_INK, SPARK_CORE);
        vel(i, dx * sp, dy * sp, dz * sp);
    }

    private float rnd(float a, float b) {
        return a + (b - a) * random.nextFloat();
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
            case DROP -> {
                if (onGround) {
                    if (DrawnFx.drawn())
                        level.addParticle(Drawn.only(ModParticles.CEL_SPLASH, -1, 0.5f), x, y + 0.05, z, 0, 0, 0);
                    remove();
                    return;
                }
            }
            default -> {}
        }
        if (follow) orientDrop();
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTicks) {
        var cam = camera.getPosition();
        float px = (float) (Mth.lerp(partialTicks, xo, x) - cam.x);
        float py = (float) (Mth.lerp(partialTicks, yo, y) - cam.y);
        float pz = (float) (Mth.lerp(partialTicks, zo, z) - cam.z);
        float now = age + partialTicks;
        int step = age >> 1;
        float[] P = InkStroke.P, W = InkStroke.W;
        for (int i = 0; i < n; i++) {
            int o = i * STRIDE;
            float t = now - s[o + DELAY], life = s[o + LIFE];
            if (t <= 0 || t >= life) continue;
            float p = t / life;
            float head = InkMath.head(p, s[o + GROW]), tail = InkMath.tail(p, s[o + SNAP]);
            if (head - tail < 0.02f) continue;
            float len = s[o + LEN];
            if (flicker[i]) len *= 0.78f + 0.36f * (InkMath.noise(seed[i], 99, step) * 0.5f + 0.5f);
            float grow = 1 + s[o + EXPAND] * t;
            // snapping away: the stroke is also flung on along itself
            float fling = tail * tail * 0.35f * len;
            float vx = s[o + VX] * t, vy = s[o + VY] * t, vz = s[o + VZ] * t;
            float dx = s[o + DX], dy = s[o + DY], dz = s[o + DZ];
            float nx = s[o + NX], ny = s[o + NY], nz = s[o + NZ];
            // second axis across the stroke, for jitter
            float mx = dy * nz - dz * ny, my = dz * nx - dx * nz, mz = dx * ny - dy * nx;
            float bend = s[o + BEND] * len, jit = s[o + JIT] * len;
            float wid = s[o + WID] * Math.min(1, 0.35f + 2.5f * (head - tail));
            int seg = segs[i];
            for (int k = 0; k <= seg; k++) {
                float u = (float) k / seg;
                float a = tail + (head - tail) * u;
                float along = a * len + fling;
                float arc = 4 * a * (1 - a) * bend;
                float j1 = 0, j2 = 0;
                if (jit > 0 && !(anchored[i] && k == 0)) {
                    j1 = InkMath.noise(seed[i], k, step) * jit;
                    j2 = InkMath.noise(seed[i], k + 17, step) * jit;
                }
                float lx = s[o + OX] + dx * along + nx * (arc + j1) + mx * j2;
                float ly = s[o + OY] + dy * along + ny * (arc + j1) + my * j2;
                float lz = s[o + OZ] + dz * along + nz * (arc + j1) + mz * j2;
                P[k * 3] = px + lx * grow + vx;
                P[k * 3 + 1] = py + ly * grow + vy;
                P[k * 3 + 2] = pz + lz * grow + vz;
                W[k] = wid * InkMath.taper(taper[i], u);
            }
            InkStroke.emit(buffer, null, seg + 1, 0, 0, 0, Math.max(0.006f, s[o + WID] * 0.32f), ink[i], core[i], texU, texV, 0xF000F0);
        }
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
