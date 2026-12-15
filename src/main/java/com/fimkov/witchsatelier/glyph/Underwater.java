package com.fimkov.witchsatelier.glyph;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FluidState;

/**
 * No one draws with their eyes under water: ink will not take there, on a page or on a block, and a hand reaching up out of
 * the water to a dry face is no better. Checked from the blocks round the eyes, the same on both sides.
 */
public final class Underwater {
    private Underwater() {}

    public static final String HINT = "message.witchsatelier.no_drawing_underwater";

    public static boolean eyesIn(Player p) {
        BlockPos at = BlockPos.containing(p.getX(), p.getEyeY(), p.getZ());
        FluidState f = p.level().getFluidState(at);
        return f.is(FluidTags.WATER) && p.getEyeY() - 0.11111 < at.getY() + f.getHeight(p.level(), at);
    }

    /** True, and the player told why, when the eyes are under water. */
    public static boolean refuses(Player p) {
        if (!eyesIn(p)) return false;
        p.displayClientMessage(Component.translatable(HINT), true);
        return true;
    }
}
