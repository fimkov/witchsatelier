package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.fx.FxConfig;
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
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

import java.util.function.Supplier;

/** The Drawn effect style on the client: its particle providers (ink strokes), and the Drawn look of the older WA particles. */
public final class DrawnFx {
    private DrawnFx() {}

    /** The particle atlas sprite every stroke samples (one white texel), from whichever set is stitched. */
    private static SpriteSet ink;

    public static boolean drawn() {
        return FxConfig.drawn();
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
        styled(e, ModParticles.CEL_STAR, Look.CRACKLE);
        styled(e, ModParticles.CEL_BOLT, Look.STREAK);
    }

    private static void styled(RegisterParticleProvidersEvent e, Supplier<ParticleType<StyledParticleOption>> type, Look look) {
        e.registerSpriteSet(type.get(), s -> {
            ink = s;
            return new Styled(look, s);
        });
    }

    /** In the Classic style the particle the spell always used (spawned here, so this returns nothing); else the ink strokes. */
    record Styled(Look look, SpriteSet sprites) implements ParticleProvider<StyledParticleOption> {
        @Override
        public Particle createParticle(StyledParticleOption o, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            if (!drawn()) {
                o.classic().ifPresent(c -> Minecraft.getInstance().particleEngine.createParticle(c, x, y, z, vx, vy, vz));
                return null;
            }
            if (o.scale() <= 0) return null;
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
                else { look = Look.CRACKLE; scale = spark ? 0.8f : 1f; }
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
}
