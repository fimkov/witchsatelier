package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.level.LevelAccessor;

public final class LevelEvent {
    private LevelEvent() {}

    public static final class Load {
        private final LevelAccessor level;

        public Load(LevelAccessor level) {
            this.level = level;
        }

        public LevelAccessor getLevel() { return level; }
    }

    public static final class Unload {
        private final LevelAccessor level;

        public Unload(LevelAccessor level) {
            this.level = level;
        }

        public LevelAccessor getLevel() { return level; }
    }
}
