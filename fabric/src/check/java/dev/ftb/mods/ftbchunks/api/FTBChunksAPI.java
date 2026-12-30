package dev.ftb.mods.ftbchunks.api;

import com.fimkov.witchsatelier.check.FabricTestLoader;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;

import java.util.UUID;

/** Stands in for the API of that name in the GameTests. */
public class FTBChunksAPI {
    private static final ClaimedChunkManager MANAGER = new ClaimedChunkManager() {
        @Override
        public boolean shouldPreventInteraction(Entity actor, InteractionHand hand, BlockPos pos, Protection protection, Entity target) {
            return protection == Protection.EDIT_AND_INTERACT_BLOCK && FabricTestLoader.claimed(1, pos);
        }

        @Override
        public ClaimedChunk getChunk(ChunkDimPos pos) { return null; }

        @Override
        public boolean getBypassProtection(UUID player) { return false; }
    };

    public static API api() { return () -> MANAGER; }

    public interface API {
        ClaimedChunkManager getManager();
    }
}
