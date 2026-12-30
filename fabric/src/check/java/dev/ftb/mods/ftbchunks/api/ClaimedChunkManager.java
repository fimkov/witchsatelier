package dev.ftb.mods.ftbchunks.api;

import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;

import java.util.UUID;

/** Stands in for the API of that name in the GameTests. */
public interface ClaimedChunkManager {
    boolean shouldPreventInteraction(Entity actor, InteractionHand hand, BlockPos pos, Protection protection, Entity target);

    ClaimedChunk getChunk(ChunkDimPos pos);

    boolean getBypassProtection(UUID player);
}
