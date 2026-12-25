package com.fimkov.witchsatelier.compat;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.GlyphCarry;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.Turn;
import com.fimkov.witchsatelier.util.TimedBlocks;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper.AssemblyTransform;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Glyphs go along when Sable moves blocks between the world and a ship: when a ship is built, when it breaks in two and
 * when it is taken apart. All of these move their blocks through {@code SubLevelAssemblyHelper.moveBlocks} (Create
 * Aeronautics' assembler too), which {@link com.fimkov.witchsatelier.mixin.sable.SubLevelAssemblyHelperMixin} wraps.
 */
public final class SableCarry {
    private SableCarry() {}

    public static void around(ServerLevel level, AssemblyTransform way, Iterable<BlockPos> blocks, Runnable move) {
        Set<BlockPos> set = new HashSet<>();
        for (BlockPos p : blocks) set.add(p.immutable());
        if (set.isEmpty()) {
            move.run();
            return;
        }
        ServerLevel to = way.getLevel();
        Turn turn = null;
        GlyphCarry.Lifted ink = null;
        List<TimedBlocks.Taken> timed = List.of();
        // whatever goes wrong with the ink, the ship is built
        try {
            turn = Turn.of(way::apply, set.iterator().next());
            // every change to blocks (light put out, a window shut) is made now: once the blocks have moved, the ship they
            // were on may be going, and Sable does not survive a change beside a ship it is removing
            ink = GlyphCarry.lift(level, set, to == level, true);
            timed = TimedBlocks.lift(level, set);
        } catch (RuntimeException e) {
            WitchsAtelier.LOGGER.error("Taking the ink along to a ship failed", e);
        }
        try {
            move.run();
        } finally {
            try {
                for (TimedBlocks.Taken t : timed) {
                    BlockPos at = way.apply(t.pos());
                    BlockState now = to.getBlockState(at);
                    if (now.getBlock() != t.placed().getBlock()) continue;
                    TimedBlocks.settle(to, t, at, now, way.apply(t.original()));
                    for (var spell : GlyphService.activeSpells(level)) spell.tempMoved(t.pos(), at, now);
                }
                if (ink != null) ink.settle(to, turn, null);
            } catch (RuntimeException e) {
                WitchsAtelier.LOGGER.error("Setting the ink down on a ship failed", e);
            }
        }
    }
}
