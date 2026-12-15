package com.fimkov.witchsatelier.util;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * Asks claim mods (FTB Chunks, Open Parties and Claims and the like) whether a player may mark a block: draw ink on it,
 * rub ink off it, write on a sheet. Vanilla's {@code mayInteract} knows only spawn protection and the world border;
 * claim mods listen to NeoForge's block events instead. Ink is no block, so this posts a place event of the block's
 * own state at its place: claim mods refuse it inside a claim the player may not build in, and nothing else in the
 * world takes it for a block that was broken or gained.
 */
public final class Claims {
    private Claims() {}

    public static boolean mayMark(ServerPlayer player, ServerLevel level, BlockPos pos) {
        if (!player.mayBuild() || !level.mayInteract(player, pos)) return false;
        if (!level.isLoaded(pos)) return false;
        BlockState state = level.getBlockState(pos);
        BlockSnapshot snap = BlockSnapshot.create(level.dimension(), level, pos);
        return !NeoForge.EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(snap, state, player)).isCanceled();
    }

    /**
     * Whether a player may have a block raised at {@code pos} for her (an artifact's dome, not one she places by hand,
     * so no event is posted for it otherwise): asked of claim mods as a place event, placed against the block below.
     */
    public static boolean mayRaise(ServerPlayer player, ServerLevel level, BlockPos pos) {
        if (!player.mayBuild() || !level.mayInteract(player, pos)) return false;
        if (!level.isLoaded(pos)) return false;
        BlockSnapshot snap = BlockSnapshot.create(level.dimension(), level, pos);
        return !NeoForge.EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(snap, level.getBlockState(pos.below()), player)).isCanceled();
    }
}
