package dev.ftb.mods.ftblibrary.math;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Stands in for the API of that name in the GameTests. */
public record ChunkDimPos(Level level, BlockPos pos) {}
