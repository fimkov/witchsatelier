package com.fimkov.witchsatelier.mixin;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ServerGamePacketListenerImpl.class)
public interface ServerGamePacketListenerAccess {
    @Accessor("aboveGroundTickCount")
    void witchsatelier$setAboveGroundTickCount(int ticks);

    /** For the GameTests: a mock player's client never confirms where it was put, so it is told it did. */
    @Accessor("awaitingPositionFromClient")
    void witchsatelier$setAwaitingPositionFromClient(net.minecraft.world.phys.Vec3 pos);

    /** Where the server put the player and waits for her client to confirm; null when it waits for nothing. */
    @Accessor("awaitingPositionFromClient")
    net.minecraft.world.phys.Vec3 witchsatelier$awaitingPositionFromClient();
}
