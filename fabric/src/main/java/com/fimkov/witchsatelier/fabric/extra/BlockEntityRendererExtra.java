package com.fimkov.witchsatelier.fabric.extra;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

/** Where a block entity is drawn. The game itself does not ask for it. */
public interface BlockEntityRendererExtra<T extends BlockEntity> {
    default AABB getRenderBoundingBox(T blockEntity) { return new AABB(blockEntity.getBlockPos()); }
}
