package com.fimkov.witchsatelier.fabric.mixin;

import com.fimkov.witchsatelier.fabric.extra.ConnectionExtra;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerConnectionMixin implements ConnectionExtra {}
