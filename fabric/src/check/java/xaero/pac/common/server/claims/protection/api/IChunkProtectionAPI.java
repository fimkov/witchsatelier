package xaero.pac.common.server.claims.protection.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;

/** Stands in for the API of that name in the GameTests. */
public interface IChunkProtectionAPI {
    boolean onEntityPlaceBlock(BlockState state, Entity entity, ServerLevel level, BlockPos pos);
}
