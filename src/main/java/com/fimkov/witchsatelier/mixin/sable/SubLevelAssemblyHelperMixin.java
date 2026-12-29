package com.fimkov.witchsatelier.mixin.sable;

import com.fimkov.witchsatelier.compat.SableCarry;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;

/** Ink rides along with blocks Sable moves onto a ship or off it (see {@link SableCarry}). */
@Mixin(value = SubLevelAssemblyHelper.class, remap = false)
public abstract class SubLevelAssemblyHelperMixin {
    @WrapMethod(method = "moveBlocks")
    private static void witchsatelier$carryInk(ServerLevel level, SubLevelAssemblyHelper.AssemblyTransform transform, Iterable<BlockPos> blocks,
                                               Operation<Void> original) {
        SableCarry.around(level, transform, blocks, () -> original.call(level, transform, blocks));
    }
}
