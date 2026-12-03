package com.fimkov.witchsatelier.client.fx;

import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.registry.ModParticles;
import com.fimkov.witchsatelier.spell.TakeoffCurve;
import net.minecraft.client.player.LocalPlayer;

/**
 * What the witch sees of her own takeoff from a fall in the Drawn style: speed lines streaming up past her while the
 * shoes catch the fall, the impact frames on the wind-up, then the gust: a ring of wind sickles thrown out round
 * her feet, streamlines shot down and cloud puffs. Spawned on her own client only (others see the worn lift as
 * before).
 */
public final class TakeoffFx {
    private TakeoffFx() {}

    /** Accent for the impact frame: the wind's shade tone. */
    private static final int WIND_SHADE = 0x3FB98A;

    public static void tick(LocalPlayer p, int t) {
        if (!DrawnFx.drawn()) return;
        var level = p.level();
        var r = level.random;
        double x = p.getX(), y = p.getY(), z = p.getZ();
        if (t < TakeoffCurve.CATCH) {
            for (int i = 0; i < 4; i++) {
                double a = r.nextDouble() * Math.PI * 2, d = 0.5 + r.nextDouble() * 0.6;
                level.addParticle(Drawn.only(ModParticles.CEL_STREAK, -1, 1.6f), x + Math.cos(a) * d, y + r.nextDouble() * 1.8, z + Math.sin(a) * d,
                        0, 0.9 + r.nextDouble() * 0.4, 0);
            }
        } else if (t == TakeoffCurve.CATCH) {
            ImpactFrame.trigger(WIND_SHADE);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI * 2 / 8;
                double ox = Math.cos(a) * 2.2, oz = Math.sin(a) * 2.2;
                level.addParticle(Drawn.only(ModParticles.CEL_STREAK, -1, 1.4f), x + ox, y + 0.3, z + oz, -ox * 0.18, 0.02, -oz * 0.18);
            }
        } else if (t == TakeoffCurve.GUST_AT) {
            for (int i = 0; i < 12; i++) {
                double a = i * Math.PI * 2 / 12 + r.nextDouble() * 0.2;
                double c = Math.cos(a), s = Math.sin(a);
                level.addParticle(Drawn.only(ModParticles.CEL_SICKLE, -1, 1.7f), x + c * 0.6, y + 0.1, z + s * 0.6, c * 0.32, 0.02, s * 0.32);
            }
            for (int i = 0; i < 10; i++) {
                double a = r.nextDouble() * Math.PI * 2, d = 0.2 + r.nextDouble() * 0.5;
                level.addParticle(Drawn.only(ModParticles.CEL_STREAK, -1, 2.0f), x + Math.cos(a) * d, y - 0.2, z + Math.sin(a) * d,
                        Math.cos(a) * 0.08, -0.9 - r.nextDouble() * 0.5, Math.sin(a) * 0.08);
            }
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI * 2 / 6 + 0.4;
                level.addParticle(Drawn.only(ModParticles.CEL_PUFF, Drawn.CLOUD, 2.2f), x + Math.cos(a) * 0.5, y - 0.2, z + Math.sin(a) * 0.5,
                        Math.cos(a) * 0.12, -0.02, Math.sin(a) * 0.12);
            }
            level.addParticle(Drawn.only(ModParticles.CEL_STAR, 0xFFE6FFF0, 3.0f), x, y - 0.1, z, 0, 0, 0);
        }
    }
}
