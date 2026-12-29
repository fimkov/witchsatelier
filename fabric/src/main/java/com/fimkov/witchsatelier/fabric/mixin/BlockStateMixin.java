package com.fimkov.witchsatelier.fabric.mixin;

import com.fimkov.witchsatelier.fabric.extra.BlockStateExtra;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateMixin implements BlockStateExtra {}
