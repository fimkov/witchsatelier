package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.fx.Drawn;
import com.fimkov.witchsatelier.glyph.model.Sigil;
import com.fimkov.witchsatelier.spell.SpellHits;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The horse of light: it lights the way at night, leaves a trail that fades, and the undead turn from it. */
public class LightHorseEntity extends ElementHorse {
    /** How near the undead dare to come. */
    public static final double SHUNNED = 7;
    private static final int LOOK_ROUND = 10;

    public LightHorseEntity(EntityType<? extends AbstractHorse> type, Level level) {
        super(type, level, HorseKind.LIGHT);
    }

    @Override
    protected void serverTick(ServerLevel level) {
        if (tickCount % LOOK_ROUND != 0) return;
        for (Mob m : level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(SHUNNED), m -> m.isAlive() && m.isInvertedHealAndHarm())) {
            if (m.distanceToSqr(this) > SHUNNED * SHUNNED || SpellHits.spared(m, master()) || SpellHits.immovable(m)) continue;
            SpellHits.daze(level, m, master(), LOOK_ROUND * 2);
            Vec3 away = m instanceof PathfinderMob p ? DefaultRandomPos.getPosAway(p, 12, 5, position()) : null;
            if (away != null) m.getNavigation().moveTo(away.x, away.y, away.z, 1.25);
        }
    }

    @Override
    public int markTicks() {
        return 45;
    }

    @Override
    protected void clientTick(boolean whole) {
        var r = getRandom();
        if (!whole) {
            // drawn from the nose back, and let go the same way the other way round: sparkles where the line is now
            float p = dissolving() ? 1 - gone(0) : came(0);
            Vec3 at = spot(1.2 - 2.4 * p, 0.3 + r.nextDouble() * 1.4, r.nextGaussian() * 0.3);
            level().addParticle(Drawn.star(Sigil.LIGHT, 0.9f), at.x, at.y, at.z, 0, dissolving() ? 0.04 : 0.01, 0);
            return;
        }
        if (pace > 0.05) marks.addLast(new Mark(position(), yBodyRot, tickCount));
        if (r.nextInt(pace > 0.1 ? 6 : 16) == 0) {
            Vec3 at = spot(-0.4 + r.nextGaussian() * 0.7, 0.5 + r.nextDouble() * 1.3, r.nextGaussian() * 0.5);
            level().addParticle(Drawn.star(Sigil.LIGHT, 0.6f), at.x, at.y, at.z, 0, 0.01, 0);
        }
    }
}
