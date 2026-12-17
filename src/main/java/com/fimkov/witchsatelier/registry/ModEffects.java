package com.fimkov.witchsatelier.registry;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEffects {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, WitchsAtelier.MODID);
    public static final DeferredHolder<MobEffect, MobEffect> FESTIVAL_LIGHT = EFFECTS.register("festival_light",
            () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0xFFD58E) {});

    private ModEffects() {}
}
