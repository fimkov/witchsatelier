package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.ClientPlayerNetworkEvent;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
    /** She is another player object after a death or another dimension. */
    @WrapMethod(method = "handleRespawn")
    private void witchsatelier$respawn(ClientboundRespawnPacket packet, Operation<Void> game) {
        LocalPlayer was = Minecraft.getInstance().player;
        game.call(packet);
        LocalPlayer now = Minecraft.getInstance().player;
        if (was != null && now != null && was != now) FabricEvents.tell(new ClientPlayerNetworkEvent.Clone(was, now));
    }
}
