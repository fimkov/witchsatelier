package com.fimkov.witchsatelier.mixin;

import com.fimkov.witchsatelier.windowway.WindowwayService;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A block of wall a Windowway hollows is not taken away, only stood in for until the window shuts: so it is not told it
 * is being removed. Some blocks answer that by pulling down more than themselves, Twilight Forest's giant blocks the
 * whole 4x4x4 they make up, which left a window on giant obsidian a single opened block in a vanished wall.
 */
@Mixin(LevelChunk.class)
public abstract class LevelChunkHollowMixin {
    @WrapWithCondition(method = "setBlockState",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;onRemove(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)V"),
            require = 0)
    private boolean witchsatelier$hollowQuietly(BlockState was, Level level, BlockPos pos, BlockState now, boolean moving) {
        return !WindowwayService.hollowing();
    }
}
