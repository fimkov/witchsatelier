package com.fimkov.witchsatelier.fabric.extra;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** What NeoForge has a block state answer by its place. */
public interface BlockStateExtra {
    default SoundType getSoundType(LevelReader level, BlockPos pos, @Nullable Entity entity) { return ((BlockState) this).getSoundType(); }

    default boolean canHarvestBlock(BlockGetter level, BlockPos pos, Player player) {
        BlockState me = (BlockState) this;
        return me.getBlock().canHarvestBlock(me, level, pos, player);
    }
}
