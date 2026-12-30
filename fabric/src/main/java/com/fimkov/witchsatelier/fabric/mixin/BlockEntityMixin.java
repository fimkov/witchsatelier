package com.fimkov.witchsatelier.fabric.mixin;

import com.fimkov.witchsatelier.fabric.extra.BlockEntityExtra;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(BlockEntity.class)
abstract class BlockEntityMixin implements BlockEntityExtra {}
