package com.fimkov.witchsatelier.compat.create;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.glyph.GlyphCarry;
import com.fimkov.witchsatelier.glyph.Turn;
import com.simibubi.create.content.contraptions.StructureTransform;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Ink on blocks a Create contraption carries. While the blocks are a contraption they are no blocks of the world, and
 * the ink is kept with them (in the contraption's own saved data), asleep and unseen; set down, it is drawn on them
 * again, turned as they were, and glyphs that were lit wake with the time they had left. (A Glyph Plate works on the way
 * too: see {@link PlateMovement}.) Called from {@link com.fimkov.witchsatelier.mixin.create.ContraptionMixin}.
 */
public final class ContraptionInk {
    private ContraptionInk() {}

    /** The blocks at {@code at} (the contraption's zero) are about to be taken out of the world; null when they bear no ink. */
    public static GlyphCarry.Lifted lift(ServerLevel level, Map<BlockPos, StructureBlockInfo> blocks, BlockPos at) {
        try {
            Set<BlockPos> set = new HashSet<>();
            for (BlockPos p : blocks.keySet()) set.add(p.offset(at));
            GlyphCarry.Lifted ink = GlyphCarry.lift(level, set, false, false);
            return ink.isEmpty() ? null : ink.moved(Turn.shift(BlockPos.ZERO.subtract(at)));
        } catch (RuntimeException e) {
            WitchsAtelier.LOGGER.error("Taking the ink along on a contraption failed", e);
            return null;
        }
    }

    /** The blocks have been set down. One that found its place taken broke, and its ink with it. */
    public static void settle(ServerLevel level, GlyphCarry.Lifted ink, Map<BlockPos, StructureBlockInfo> blocks, StructureTransform way) {
        if (blocks.isEmpty()) return;
        try {
            Set<BlockPos> there = new HashSet<>();
            for (StructureBlockInfo b : blocks.values()) {
                BlockPos at = way.apply(b.pos());
                BlockState now = level.getBlockState(at);
                if (now.getBlock() == b.state().getBlock()) there.add(at);
            }
            ink.settle(level, Turn.of(way::apply, blocks.keySet().iterator().next()), there::contains);
        } catch (RuntimeException e) {
            WitchsAtelier.LOGGER.error("Setting the ink down off a contraption failed", e);
        }
    }
}
