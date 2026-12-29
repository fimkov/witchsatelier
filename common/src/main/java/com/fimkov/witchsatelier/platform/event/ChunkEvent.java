package com.fimkov.witchsatelier.platform.event;

import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;

public final class ChunkEvent {
    private ChunkEvent() {}

    public static final class Load {
        private final LevelAccessor level;
        private final ChunkAccess chunk;

        public Load(LevelAccessor level, ChunkAccess chunk) {
            this.level = level;
            this.chunk = chunk;
        }

        public LevelAccessor getLevel() { return level; }

        public ChunkAccess getChunk() { return chunk; }
    }
}
