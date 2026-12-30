package com.fimkov.witchsatelier.fabric.extra;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.BlockState;

/** What NeoForge has every entity do besides; here a mixin gives it to them. */
public interface EntityExtra {
    /** What is written on the entity and saved with it. A player's is not carried over a death. */
    default CompoundTag getPersistentData() { throw new AssertionError(); }

    default void onAddedToLevel() {}

    default void onRemovedFromLevel() {}

    /** Whether it treads down the farmland it falls on. */
    default boolean canTrample(BlockState state, BlockPos pos, float fallDistance) {
        Entity me = (Entity) this;
        return me.level().random.nextFloat() < fallDistance - 0.5f && this instanceof LivingEntity
                && (this instanceof Player || me.level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING))
                && me.getBbWidth() * me.getBbWidth() * me.getBbHeight() > 0.512f;
    }
}
