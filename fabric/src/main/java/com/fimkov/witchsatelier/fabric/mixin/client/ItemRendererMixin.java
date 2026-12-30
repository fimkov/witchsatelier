package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.client.SeparateModel;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemRenderer.class)
abstract class ItemRendererMixin {
    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true)
    private BakedModel witchsatelier$place(BakedModel model, ItemStack stack, ItemDisplayContext place) {
        return model instanceof SeparateModel.ByPlace m ? m.in(place) : model;
    }
}
