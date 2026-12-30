package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.extra.BlockEntityRendererExtra;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(BlockEntityRenderer.class)
interface BlockEntityRendererMixin<T extends BlockEntity> extends BlockEntityRendererExtra<T> {}
