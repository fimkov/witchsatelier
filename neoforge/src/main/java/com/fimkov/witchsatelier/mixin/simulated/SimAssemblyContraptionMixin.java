package com.fimkov.witchsatelier.mixin.simulated;

import com.fimkov.witchsatelier.windowway.WindowwayGapBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Create Aeronautics' assembler takes the wall an open Windowway hollows for a block that cannot be moved, and would
 * leave it behind as a hole in the ship. It is asked about the wall instead, which is back by the time the blocks move
 * (see {@link com.fimkov.witchsatelier.glyph.GlyphCarry}).
 */
@Pseudo
@Mixin(targets = "dev.simulated_team.simulated.util.assembly.SimAssemblyContraption", remap = false)
public abstract class SimAssemblyContraptionMixin {
    @Shadow
    protected abstract boolean movementAllowed(BlockState state, Level world, BlockPos pos);

    @Inject(method = "movementAllowed", at = @At("HEAD"), cancellable = true)
    private void witchsatelier$hollowWall(BlockState state, Level world, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (world.getBlockState(pos) == state && world.getBlockEntity(pos) instanceof WindowwayGapBlockEntity gap && gap.original() != state)
            cir.setReturnValue(movementAllowed(gap.original(), world, pos));
    }
}
