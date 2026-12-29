package com.fimkov.witchsatelier.fabric.mixin;

import com.fimkov.witchsatelier.fabric.extra.ItemExtra;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Item.class)
abstract class ItemMixin implements ItemExtra {}
