package com.fimkov.witchsatelier.platform.event;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import java.util.List;

public final class ExplosionEvent {
    private ExplosionEvent() {}

    public static final class Detonate {
        private final Level level;
        private final Explosion explosion;
        private final List<BlockPos> affectedBlocks;

        public Detonate(Level level, Explosion explosion, List<BlockPos> affectedBlocks) {
            this.level = level;
            this.explosion = explosion;
            this.affectedBlocks = affectedBlocks;
        }

        public Level getLevel() { return level; }

        public Explosion getExplosion() { return explosion; }

        public List<BlockPos> getAffectedBlocks() { return affectedBlocks; }
    }
}
