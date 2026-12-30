package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.platform.Platform;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.UnaryOperator;

/** The part of the visual check only one loader can play: its settings screen, and the mods the mod works with there. */
public interface LoaderShots {
    LoaderShots INSTANCE = Platform.load(LoaderShots.class);

    default List<VisualCheck.Shot> shots() { return List.of(); }

    /** Sets up its machines on the first shots' stage. */
    default void stage(ServerLevel level, BlockPos base) {}

    default void clientTick(Minecraft mc, VisualCheck.Shot now, int timer) {}

    /** Whether there are ships; the rest is asked only then. */
    default boolean ships() { return false; }

    default void clearShips(ServerLevel level) {}

    /** Makes the blocks there a ship; where a place in them lies from then on. */
    default UnaryOperator<Vec3> assemble(ServerLevel level, BlockPos min, BlockPos max) { throw new UnsupportedOperationException(); }

    default void drift(ServerLevel level, Vec3 speed) {}
}
