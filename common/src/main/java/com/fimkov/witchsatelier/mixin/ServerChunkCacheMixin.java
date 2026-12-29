package com.fimkov.witchsatelier.mixin;

import com.fimkov.witchsatelier.windowway.FarView;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the far views of Windowways that a block changed, so the clients that see it through a window are sent it. */
@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheMixin {
    @Inject(method = "blockChanged", at = @At("HEAD"))
    private void witchsatelier$blockChanged(BlockPos pos, CallbackInfo ci) {
        FarView.blockChanged(((ServerChunkCache) (Object) this).level, pos);
    }
}
