package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.RenderHandEvent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {
    @Unique private int witchsatelier$slot;

    @WrapOperation(method = "renderHandsWithItems", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void witchsatelier$hand(ItemInHandRenderer me, AbstractClientPlayer player, float partial, float pitch, InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> game) {
        if (FabricEvents.tell(new RenderHandEvent(hand, pose, buffers, light, partial, pitch, swing, equip, stack)).isCanceled()) return;
        game.call(me, player, partial, pitch, hand, swing, stack, equip, pose, buffers, light);
    }

    /** Both stacks go through here, the main hand's first; a change the item makes light of moves no hand. */
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;matches(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z", ordinal = 0))
    private boolean witchsatelier$main(ItemStack shown, ItemStack now, Operation<Boolean> game) {
        int slot = Minecraft.getInstance().player.getInventory().selected;
        boolean moved = slot != witchsatelier$slot;
        witchsatelier$slot = slot;
        return game.call(shown, now) || witchsatelier$still(shown, now, moved);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;matches(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z", ordinal = 1))
    private boolean witchsatelier$off(ItemStack shown, ItemStack now, Operation<Boolean> game) {
        return game.call(shown, now) || witchsatelier$still(shown, now, false);
    }

    @Unique
    private static boolean witchsatelier$still(ItemStack shown, ItemStack now, boolean moved) {
        return !shown.isEmpty() && !now.isEmpty() && !shown.getItem().shouldCauseReequipAnimation(shown, now, moved);
    }
}
