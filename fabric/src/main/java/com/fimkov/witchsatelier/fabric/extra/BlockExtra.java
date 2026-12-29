package com.fimkov.witchsatelier.fabric.extra;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** What NeoForge has every block answer besides. */
public interface BlockExtra {
    /** Whether whoever stands over the top of the block below is held up by this one. */
    default boolean collisionExtendsVertically(BlockState state, BlockGetter level, BlockPos pos, Entity entity) { return false; }

    /** True when the block makes its own dust where someone lands. */
    default boolean addLandingEffects(BlockState state, ServerLevel level, BlockPos pos, BlockState under, LivingEntity entity, int count) { return false; }

    /** The same where someone runs. */
    default boolean addRunningEffects(BlockState state, Level level, BlockPos pos, Entity entity) { return false; }

    /** Whether it is slept on though it is none of the game's beds. */
    default boolean isBed(BlockState state, BlockGetter level, BlockPos pos, LivingEntity sleeper) { return false; }

    default void setBedOccupied(BlockState state, Level level, BlockPos pos, LivingEntity sleeper, boolean occupied) {}

    default boolean canHarvestBlock(BlockState state, BlockGetter level, BlockPos pos, Player player) { return player.hasCorrectToolForDrops(state); }
}
