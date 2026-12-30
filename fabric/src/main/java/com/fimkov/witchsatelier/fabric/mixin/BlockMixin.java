package com.fimkov.witchsatelier.fabric.mixin;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.BlockDropsEvent;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import com.fimkov.witchsatelier.fabric.extra.BlockExtra;
import org.spongepowered.asm.mixin.Mixin;

/** The drops of a block somebody broke are gathered first, so that a listener may take some of them away. */
@Mixin(Block.class)
abstract class BlockMixin implements BlockExtra {
    @WrapMethod(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V")
    private static void witchsatelier$drops(BlockState state, Level level, BlockPos pos, @Nullable BlockEntity be, @Nullable Entity by, ItemStack tool, Operation<Void> game) {
        if (level instanceof ServerLevel sl && FabricEvents.tell(new BlockDropsEvent(sl, pos, state, new ArrayList<>(), 0)).isCanceled()) return;
        game.call(state, level, pos, be, by, tool);
    }
}
