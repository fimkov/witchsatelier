package com.fimkov.witchsatelier.mixin.client;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How ready the hand is: a new player starts with it lowered, and one who only stepped through a window keeps hers. */
@Mixin(LivingEntity.class)
public interface AttackStrengthAccess {
    @Accessor("attackStrengthTicker")
    int witchsatelier$attackStrength();

    @Accessor("attackStrengthTicker")
    void witchsatelier$attackStrength(int ticks);
}
