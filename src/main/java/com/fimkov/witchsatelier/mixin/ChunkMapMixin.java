package com.fimkov.witchsatelier.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A chunk that was let go and taken back before it was put away leaves its unloading behind in the queue. While something near it
 * is still being generated that unloading puts itself back again and again, on the thread the generating waits for: the server's
 * spare time is gone, and a world closed just then never closes. Whoever was taken back has nothing to put away, so it is dropped.
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin {
    @Shadow @Final private Long2ObjectLinkedOpenHashMap<ChunkHolder> pendingUnloads;

    @Inject(method = "scheduleUnload", at = @At("HEAD"), cancellable = true, require = 0)
    private void witchsatelier$notTakenBack(long pos, ChunkHolder holder, CallbackInfo ci) {
        com.fimkov.witchsatelier.world.labyrinth.Labyrinths.guarded = true;
        if (pendingUnloads.get(pos) != holder) ci.cancel();
    }
}
