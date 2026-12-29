package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.extra.KeyMappingExtra;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(KeyMapping.class)
abstract class KeyMappingMixin implements KeyMappingExtra {
    @Shadow private InputConstants.Key key;

    @Override
    public InputConstants.Key getKey() { return key; }
}
