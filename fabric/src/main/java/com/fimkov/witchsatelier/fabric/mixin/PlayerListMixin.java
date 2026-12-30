package com.fimkov.witchsatelier.fabric.mixin;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.PlayerEvent;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fabric tells of a player joining before she is in the world, and of one leaving by her connection, sometimes on its own thread. */
@Mixin(PlayerList.class)
abstract class PlayerListMixin {
    @Inject(method = "placeNewPlayer", at = @At("TAIL"))
    private void witchsatelier$joined(Connection connection, ServerPlayer player, CommonListenerCookie cookie, CallbackInfo ci) {
        FabricEvents.tell(new PlayerEvent.PlayerLoggedInEvent(player));
    }

    @Inject(method = "remove", at = @At("HEAD"))
    private void witchsatelier$leaves(ServerPlayer player, CallbackInfo ci) {
        FabricEvents.tell(new PlayerEvent.PlayerLoggedOutEvent(player));
    }
}
