package com.fimkov.witchsatelier.util;

import com.fimkov.witchsatelier.platform.Platform;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Asks claim mods (FTB Chunks, Open Parties and Claims and the like) whether a player may mark a block: draw ink on it,
 * rub ink off it, write on a sheet. Vanilla's {@code mayInteract} knows only spawn protection and the world border;
 * claim mods listen to the loader's block events instead. Ink is no block, so this posts a place event of the block's
 * own state at its place: claim mods refuse it inside a claim the player may not build in, and nothing else in the
 * world takes it for a block that was broken or gained.
 */
public final class Claims {
    private Claims() {}

    public static boolean mayMark(ServerPlayer player, ServerLevel level, BlockPos pos) {
        if (!player.mayBuild() || !level.mayInteract(player, pos)) return false;
        if (!level.isLoaded(pos)) return false;
        return Platform.INSTANCE.mayPlace(level, pos, level.getBlockState(pos), player);
    }

    /**
     * Whether a player may have a block raised at {@code pos} for her (an artifact's dome, not one she places by hand,
     * so no event is posted for it otherwise): asked of claim mods as a place event, placed against the block below.
     */
    public static boolean mayRaise(ServerPlayer player, ServerLevel level, BlockPos pos) {
        if (!player.mayBuild() || !level.mayInteract(player, pos)) return false;
        if (!level.isLoaded(pos)) return false;
        return Platform.INSTANCE.mayPlace(level, pos, level.getBlockState(pos.below()), player);
    }
}
