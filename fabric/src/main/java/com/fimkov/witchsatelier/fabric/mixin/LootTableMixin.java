package com.fimkov.witchsatelier.fabric.mixin;

import com.fimkov.witchsatelier.fabric.WorldAdditions;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LootTable.class)
abstract class LootTableMixin {
    @ModifyReturnValue(method = "getRandomItems(Lnet/minecraft/world/level/storage/loot/LootContext;)Lit/unimi/dsi/fastutil/objects/ObjectArrayList;", at = @At("RETURN"))
    private ObjectArrayList<ItemStack> witchsatelier$spells(ObjectArrayList<ItemStack> loot, LootContext context) {
        var ours = WorldAdditions.in((LootTable) (Object) this);
        if (ours != null) ours.add(loot, context.getRandom());
        return loot;
    }
}
