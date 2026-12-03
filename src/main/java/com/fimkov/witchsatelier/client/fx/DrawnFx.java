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
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

/** The Drawn effect style on the client: its particle providers, and the Drawn look of the older WA particles. */
public final class DrawnFx {
    private DrawnFx() {}

    private static final Map<CelKind, SpriteSet> SPRITES = new EnumMap<>(CelKind.class);

    public static boolean drawn() {
        return FxConfig.drawn();
    }

    public static SpriteSet sprites(CelKind kind) {
        return SPRITES.get(kind);
    }

    public static void registerProviders(RegisterParticleProvidersEvent e) {
        styled(e, ModParticles.CEL_FLAME, CelKind.FLAME);
        styled(e, ModParticles.CEL_BURST, CelKind.BURST);
        styled(e, ModParticles.CEL_PUFF, CelKind.PUFF);
        styled(e, ModParticles.CEL_SPLASH, CelKind.SPLASH);
        styled(e, ModParticles.CEL_DROP, CelKind.DROP);
        styled(e, ModParticles.CEL_SICKLE, CelKind.SICKLE);
        styled(e, ModParticles.CEL_STREAK, CelKind.STREAK);
        styled(e, ModParticles.CEL_STAR, CelKind.STAR);
        styled(e, ModParticles.CEL_BOLT, CelKind.BOLT);
    }

    private static void styled(RegisterParticleProvidersEvent e, Supplier<ParticleType<StyledParticleOption>> type, CelKind kind) {
        e.registerSpriteSet(type.get(), s -> {
            SPRITES.put(kind, s);
            return new Styled(kind, s);
        });
    }

    /** In the Classic style the particle the spell always used (spawned here, so this returns nothing); else the cel drawing. */
    record Styled(CelKind kind, SpriteSet sprites) implements ParticleProvider<StyledParticleOption> {
        @Override
        public Particle createParticle(StyledParticleOption o, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            if (!drawn()) {
                o.classic().ifPresent(c -> Minecraft.getInstance().particleEngine.createParticle(c, x, y, z, vx, vy, vz));
                return null;
            }
            if (o.scale() <= 0) return null;
            return new CelParticle(level, x, y, z, vx, vy, vz, kind, sprites, o.argb(), o.scale());
        }
    }

    public enum Legacy { MOTE, SPARK, DROPLET, MIST }

    /**
     * The Drawn look of WA's older soft particles (motes, sparks, droplets, mist), chosen by their colour, which
     * names the element ({@link ElementLook#color}); null keeps the soft particle (runes, and colours no element owns).
     */
    public static Particle legacy(Legacy what, ColorParticleOption o, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
        int rgb = (Math.round(o.getRed() * 255) << 16) | (Math.round(o.getGreen() * 255) << 8) | Math.round(o.getBlue() * 255);
        Sigil el = element(rgb);
        CelKind kind;
        float scale;
        int tint = 0xFF000000 | rgb;
        switch (what) {
            case DROPLET -> { kind = CelKind.DROP; scale = 1f; }
            case MIST -> {
                // spray (pale blue) beads into drops; steam (white) is a cloud puff
                if ((rgb & 0xFF) > ((rgb >> 16) & 0xFF) + 8) { kind = CelKind.DROP; scale = 0.8f; }
                else { kind = CelKind.PUFF; scale = 1.1f; tint = com.fimkov.witchsatelier.fx.Drawn.CLOUD; }
            }
            default -> {
                boolean spark = what == Legacy.SPARK;
                if (el == Sigil.FIRE) { kind = CelKind.FLAME; scale = spark ? 0.6f : 0.85f; }
                else if (el == Sigil.WIND || el == Sigil.WIND_UNDERFOOT || el == Sigil.AERIFORMS) {
                    kind = spark ? CelKind.STREAK : CelKind.SICKLE;
                    scale = spark ? 0.9f : 0.6f;
                } else if (el == Sigil.WATER) { kind = CelKind.DROP; scale = 1f; }
                else { kind = CelKind.STAR; scale = spark ? 0.7f : 0.9f; tint = lighten(tint, 0.25f); }
            }
        }
        SpriteSet s = SPRITES.get(kind);
        if (s == null) return null;
        return new CelParticle(level, x, y, z, vx, vy, vz, kind, s, tint, scale);
    }

    private static Sigil element(int rgb) {
        for (Sigil s : Sigil.values()) if ((ElementLook.color(s, null) & 0xFFFFFF) == rgb) return s;
        return null;
    }

    static int lighten(int argb, float t) {
        int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        r += (int) ((255 - r) * t);
        g += (int) ((255 - g) * t);
        b += (int) ((255 - b) * t);
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }
}
