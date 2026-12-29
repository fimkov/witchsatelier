package com.fimkov.witchsatelier.platform.event;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;

public final class PistonEvent {
    private PistonEvent() {}

    public static final class Post {
        private final LevelAccessor level;
        private final BlockPos pos;
        private final Direction direction;

        public Post(LevelAccessor level, BlockPos pos, Direction direction) {
            this.level = level;
            this.pos = pos;
            this.direction = direction;
        }

        public LevelAccessor getLevel() { return level; }

        public BlockPos getPos() { return pos; }

        public Direction getDirection() { return direction; }
    }
}
