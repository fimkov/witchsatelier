package com.fimkov.witchsatelier.mixin;

import com.fimkov.witchsatelier.spell.Airborne;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Shoe flight reaches 20 blocks a second. Vanilla lets a player cover 10 blocks between two server ticks before it
 * calls the move "too quick" and sets them back; on a server that stalls for half a second a soaring witch's client
 * runs that far ahead. While the server holds a player aloft by a glyph (see {@link Airborne}) the move check gives
 * them the same room an elytra gets.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerMixin {
    @ModifyConstant(method = "handleMovePlayer", constant = @Constant(floatValue = 100.0F))
    private float witchsatelier$soaringRoom(float limit) {
        var player = ((ServerGamePacketListenerImpl) (Object) this).player;
        return player != null && Airborne.held(player) ? Math.max(limit, Airborne.MOVE_ROOM) : limit;
    }
}
