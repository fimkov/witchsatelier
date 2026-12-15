package com.fimkov.witchsatelier.mixin.client;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MultiPlayerGameMode.class)
public interface MultiPlayerGameModeAccess {
    /** Tells the server which hotbar slot she holds, if it changed since it was last told. */
    @Invoker("ensureHasSentCarriedItem")
    void witchsatelier$ensureHasSentCarriedItem();
}
