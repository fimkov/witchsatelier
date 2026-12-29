package com.fimkov.witchsatelier.mixin.client;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What she held a tick ago: a new player would take the thing in her hand for a new one, and lower it. */
@Mixin(Player.class)
public interface LastHeldAccess {
    @Accessor("lastItemInMainHand")
    ItemStack witchsatelier$lastHeld();

    @Accessor("lastItemInMainHand")
    void witchsatelier$lastHeld(ItemStack stack);
}
