package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A stand-in for another mod's fluid container (a Create tank, say), for GameTests only: a vanilla block that takes
 * fluid through the NeoForge capability, but only at the places a test has put a tank. Registered only where this mod's
 * GameTests are enabled; everywhere else, and at every other place, the block is just itself.
 */
public final class TestTanks {
    private TestTanks() {}

    /** Tanks by absolute position; a test adds one and takes it away when done. */
    public static final Map<BlockPos, FluidTank> TANKS = new ConcurrentHashMap<>();

    public static boolean enabled() {
        String ns = System.getProperty("neoforge.enabledGameTestNamespaces", "");
        return java.util.Arrays.asList(ns.split(",")).contains(WitchsAtelier.MODID);
    }

    public static void register(RegisterCapabilitiesEvent e) {
        e.registerBlock(Capabilities.FluidHandler.BLOCK, (level, pos, state, be, side) -> TANKS.get(pos), Blocks.BARREL);
    }
}
