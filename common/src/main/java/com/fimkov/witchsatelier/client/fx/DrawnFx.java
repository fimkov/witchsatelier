package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.fx.StyledParticleOption;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.registry.ModParticles;
import com.fimkov.witchsatelier.spell.ElementLook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.ParticleStatus;
import com.fimkov.witchsatelier.client.fx.StrokeParticle.Look;
import com.fimkov.witchsatelier.platform.event.ClientTickEvent;
import com.fimkov.witchsatelier.platform.event.RegisterParticleProvidersEvent;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleType;

import java.util.function.Supplier;

/**
 * The Drawn (storybook) effect style on the client: its particle providers (pen strokes), the Drawn look of the older
 * WA particles, and the composed moments (a glyph ring drawing itself, the shoes' gust, a fire bolt's landing), some
 * of whose parts come a few ticks late (a small fixed queue, no allocation).
 */
public final class DrawnFx {
    private DrawnFx() {}

    /** The particle atlas sprite every stroke samples (one white texel), from whichever set is stitched. */
    private static SpriteSet ink;

    /** The harness only: true to film a scene without the drawn strokes in the way. */
    public static boolean devPlain;

    /** Whether the drawn strokes show: always, but for the harness's clean close-ups. */
    public static boolean drawn() {
        return !devPlain && com.fimkov.witchsatelier.config.ClientConfig.drawnEffects();
    }

    public static TextureAtlasSprite inkSprite() {
        return ink == null ? null : ink.get(0, 1);
    }

    public static void registerProviders(RegisterParticleProvidersEvent e) {
        styled(e, ModParticles.CEL_FLAME, Look.FLAME);
        styled(e, ModParticles.CEL_BURST, Look.BURST);
        styled(e, ModParticles.CEL_PUFF, Look.WISP);
        styled(e, ModParticles.CEL_SPLASH, Look.SPLASH);
        styled(e, ModParticles.CEL_DROP, Look.DROP);
        styled(e, ModParticles.CEL_SICKLE, Look.SICKLE);
        styled(e, ModParticles.CEL_STREAK, Look.STREAK);
        styled(e, ModParticles.CEL_STAR, Look.STAR);
        styled(e, ModParticles.CEL_BOLT, Look.STREAK);
    }

    private static void styled(RegisterParticleProvidersEvent e, Supplier<ParticleType<StyledParticleOption>> type, Look look) {
        e.registerSpriteSet(type.get(), s -> {
            ink = s;
            return new Styled(look, s);
        });
    }

    /** The ink strokes a spell's particle is drawn as. */
    record Styled(Look look, SpriteSet sprites) implements ParticleProvider<StyledParticleOption> {
        @Override
        public Particle createParticle(StyledParticleOption o, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            if (!drawn() || o.scale() <= 0) return null;
            return new StrokeParticle(level, x, y, z, vx, vy, vz, look, sprites.get(0, 1), o.argb(), o.scale());
        }
    }

    /**
     * Spawns strokes on this client only (the witch's own flight), in the Drawn style and unless particles are set
     * to Minimal.
     */
    public static void spawn(Look look, double x, double y, double z, double vx, double vy, double vz, int argb, float scale) {
        Minecraft mc = Minecraft.getInstance();
        TextureAtlasSprite s = inkSprite();
        if (s == null || mc.level == null || !drawn() || mc.options.particles().get() == ParticleStatus.MINIMAL) return;
        mc.particleEngine.add(new StrokeParticle(mc.level, x, y, z, vx, vy, vz, look, s, argb, scale));
    }

    public enum Legacy { MOTE, SPARK, DROPLET, MIST }

    /**
     * The Drawn look of WA's older soft particles (motes, sparks, droplets, mist), chosen by their colour, which
     * names the element ({@link ElementLook#color}); null keeps the soft particle (runes, and colours no element owns).
     */
    public static Particle legacy(Legacy what, ColorParticleOption o, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
        int rgb = (Math.round(o.getRed() * 255) << 16) | (Math.round(o.getGreen() * 255) << 8) | Math.round(o.getBlue() * 255);
        Sigil el = element(rgb);
        Look look;
        float scale;
        int tint = 0xFF000000 | rgb;
        switch (what) {
            case DROPLET -> { look = Look.DROP; scale = 1f; }
            case MIST -> {
                // spray (pale blue) beads into drops; steam (white) curls as smoke
                if ((rgb & 0xFF) > ((rgb >> 16) & 0xFF) + 8) { look = Look.DROP; scale = 0.8f; }
                else { look = Look.WISP; scale = 1.1f; tint = com.fimkov.witchsatelier.fx.Drawn.CLOUD; }
            }
            default -> {
                boolean spark = what == Legacy.SPARK;
                if (el == Sigil.FIRE) { look = Look.FLAME; scale = spark ? 0.6f : 0.85f; }
                else if (el == Sigil.WIND || el == Sigil.WIND_UNDERFOOT || el == Sigil.AERIFORMS) {
                    look = spark ? Look.STREAK : Look.SICKLE;
                    scale = spark ? 0.9f : 0.6f;
                } else if (el == Sigil.WATER) { look = Look.DROP; scale = 1f; }
                else { look = Look.STAR; scale = spark ? 0.7f : 0.85f; }
            }
        }
        TextureAtlasSprite s = inkSprite();
        if (s == null) return null;
        return new StrokeParticle(level, x, y, z, vx, vy, vz, look, s, tint, scale);
    }

    private static Sigil element(int rgb) {
        for (Sigil s : Sigil.values()) if ((ElementLook.color(s, null) & 0xFFFFFF) == rgb) return s;
        return null;
    }

    // ------------------------------------------------------------------ composed moments

    private static final int QUEUE = 64;
    private static final int[] Q_AT = new int[QUEUE], Q_LOOK = new int[QUEUE], Q_ARGB = new int[QUEUE];
    private static final double[] Q_POS = new double[QUEUE * 6];
    private static final float[] Q_SCALE = new float[QUEUE];
    private static int queued, clock;
    private static final Look[] LOOKS = Look.values();

    /** Like {@link #spawn} but {@code delay} ticks from now (dropped when the small queue is full). */
    public static void later(int delay, Look look, double x, double y, double z, double vx, double vy, double vz, int argb, float scale) {
        if (delay <= 0) { spawn(look, x, y, z, vx, vy, vz, argb, scale); return; }
        if (queued >= QUEUE) return;
        int q = queued++;
        Q_AT[q] = clock + delay;
        Q_LOOK[q] = look.ordinal();
        Q_ARGB[q] = argb;
        Q_SCALE[q] = scale;
        int o = q * 6;
        Q_POS[o] = x; Q_POS[o + 1] = y; Q_POS[o + 2] = z; Q_POS[o + 3] = vx; Q_POS[o + 4] = vy; Q_POS[o + 5] = vz;
    }

    public static void onClientTick(ClientTickEvent.Post e) {
        clock++;
        if (queued == 0) return;
        if (Minecraft.getInstance().level == null) { queued = 0; return; }
        for (int q = 0; q < queued; ) {
            if (Q_AT[q] > clock) { q++; continue; }
            int o = q * 6;
            spawn(LOOKS[Q_LOOK[q]], Q_POS[o], Q_POS[o + 1], Q_POS[o + 2], Q_POS[o + 3], Q_POS[o + 4], Q_POS[o + 5], Q_ARGB[q], Q_SCALE[q]);
            int last = --queued;
            Q_AT[q] = Q_AT[last]; Q_LOOK[q] = Q_LOOK[last]; Q_ARGB[q] = Q_ARGB[last]; Q_SCALE[q] = Q_SCALE[last];
            System.arraycopy(Q_POS, last * 6, Q_POS, o, 6);
        }
    }

    /**
     * A glyph's ring closes and lights: its circle draws itself round in glowing pen arcs, thin curls rise out of the
     * drawing, and a few sparkles twinkle over it.
     */
    public static void glyphRing(double x, double y, double z, double nx, double ny, double nz, double radius, int argb) {
        if (!drawn()) return;
        double r = Math.max(0.25, radius);
        spawn(Look.RING_TRACE, x, y, z, nx * r, ny * r, nz * r, argb, (float) Math.min(1.3, 0.7 + r * 0.15));
        var rand = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.random;
        if (rand == null) return;
        // two axes in the ring's plane
        double ax = -nz, az = nx, al = Math.sqrt(ax * ax + az * az);
        if (al < 1e-3) { ax = 1; az = 0; al = 1; }
        ax /= al; az /= al;
        double bx = ny * az, by = nz * ax - nx * az, bz = -ny * ax;
        int stars = Math.min(9, 4 + (int) (r * 1.5));
        for (int i = 0; i < stars; i++) {
            double a = rand.nextDouble() * Math.PI * 2, d = r * (0.6 + rand.nextDouble() * 0.5), up = 0.1 + rand.nextDouble() * 0.7;
            later(3 + rand.nextInt(14), Look.STAR, x + (ax * Math.cos(a) + bx * Math.sin(a)) * d + nx * up,
                    y + by * Math.sin(a) * d + ny * up, z + (az * Math.cos(a) + bz * Math.sin(a)) * d + nz * up,
                    nx * 0.015, ny * 0.015, nz * 0.015, argb, 0.7f + rand.nextFloat() * 0.5f);
        }
    }

    /**
     * A puff of air bursting out from under the feet, drawn as flowing curls along the ground: {@code size} 1 for a
     * takeoff out of a fall, smaller for lifting off the ground or landing.
     */
    public static void gust(double x, double y, double z, float size, boolean landing) {
        Minecraft mc = Minecraft.getInstance();
        if (!drawn() || mc.level == null) return;
        var r = mc.level.random;
        // the ground below, if near: the gust lifts a few curls of dust and leaves there
        double ground = Double.NaN;
        var at = net.minecraft.core.BlockPos.containing(x, y + 0.2, z).mutable();
        for (int i = 0; i < 4; i++, at.move(0, -1, 0)) {
            if (!mc.level.getBlockState(at).getCollisionShape(mc.level, at).isEmpty()) { ground = at.getY() + 1.05; break; }
        }
        // on the ground the curls lie a little above it, or the ground would hide half of every line
        double low = Double.isNaN(ground) ? y : Math.max(y, ground + 0.3);
        spawn(Look.AIR_BURST, x, low + 0.05, z, 0, 0, 0, -1, (landing ? 1.0f : 1.4f) * size);
        if (!landing) spawn(Look.AIR_BURST, x, low - (Double.isNaN(ground) ? 0.1 : -0.25), z, 0, 0, 0, -1, 0.75f * size);
        if (!Double.isNaN(ground)) {
            int puffs = landing ? 2 : 3;
            for (int i = 0; i < puffs; i++) {
                double a = r.nextDouble() * Math.PI * 2, d = 0.4 + r.nextDouble() * 0.6;
                spawn(Look.WISP, x + Math.cos(a) * d, ground + 0.15, z + Math.sin(a) * d, Math.cos(a) * 0.08, 0.02, Math.sin(a) * 0.08,
                        com.fimkov.witchsatelier.fx.Drawn.CLOUD, 1.1f * size);
            }
            for (int i = 0; i < 3; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                later(1 + r.nextInt(3), Look.LEAF, x + Math.cos(a) * 0.5, ground + 0.2, z + Math.sin(a) * 0.5,
                        Math.cos(a) * 0.12, 0.12 + r.nextDouble() * 0.08, Math.sin(a) * 0.12, -1, 1f);
            }
        }
        if (!landing) {
            for (int i = 0; i < 3; i++) {
                double a = r.nextDouble() * Math.PI * 2, d = 0.15 + r.nextDouble() * 0.3;
                spawn(Look.STREAK, x + Math.cos(a) * d, y - 0.3, z + Math.sin(a) * d,
                        Math.cos(a) * 0.12, -0.5 - r.nextDouble() * 0.3, Math.sin(a) * 0.12, -1, 1.0f);
            }
            for (int i = 0; i < 2; i++)
                later(3 + i * 3, Look.SICKLE, x, y + 0.6 + i * 0.4, z, 0, 0.02, 0, -1, 0.9f * size);
        }
    }

    /** Where a fire bolt lands: a burst of curling pen lines and stipple, inked flame tongues, smoke curls and sparks. */
    public static void boltImpact(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (!drawn() || mc.level == null) return;
        var r = mc.level.random;
        spawn(Look.BURST, x, y, z, 0, 0, 0, -1, 1.7f);
        for (int i = 0; i < 3; i++)
            spawn(Look.FLAME, x, y, z, r.nextGaussian() * 0.05, 0.04 + r.nextFloat() * 0.05, r.nextGaussian() * 0.05, -1, 1.3f);
        for (int i = 0; i < 2; i++)
            later(2 + i * 3, Look.WISP, x, y + 0.2, z, r.nextGaussian() * 0.03, 0.03, r.nextGaussian() * 0.03,
                    com.fimkov.witchsatelier.fx.Drawn.SMOKE, 1.3f);
        for (int i = 0; i < 4; i++)
            later(1 + r.nextInt(8), Look.STAR, x + r.nextGaussian() * 0.3, y + r.nextFloat() * 0.4, z + r.nextGaussian() * 0.3,
                    r.nextGaussian() * 0.03, 0.03, r.nextGaussian() * 0.03, 0xFFFF9A3C, 0.55f + r.nextFloat() * 0.3f);
    }

    /** What a watching client draws for another witch's shoes ({@link com.fimkov.witchsatelier.network.Payloads.FlightPuffFx}). */
    public static void flightPuff(int kind, double x, double y, double z) {
        switch (kind) {
            case 0 -> gust(x, y, z, 1f, false);
            case 1 -> gust(x, y, z, 0.7f, false);
            default -> gust(x, y, z, 0.8f, true);
        }
    }
}
