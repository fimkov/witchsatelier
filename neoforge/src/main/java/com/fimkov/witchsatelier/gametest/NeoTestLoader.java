package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntSupplier;

/** Other mods as NeoForge has them, for the GameTests. */
public final class NeoTestLoader implements TestLoader {
    private static final List<AABB> CLAIMS = new CopyOnWriteArrayList<>();
    private static final AtomicBoolean LISTENS = new AtomicBoolean();
    /** Tanks by absolute position; every other barrel is just a barrel. */
    private static final Map<BlockPos, FluidTank> TANKS = new ConcurrentHashMap<>();

    /** Whether this mod's GameTests run in this game. */
    public static boolean enabled() {
        String ns = System.getProperty("neoforge.enabledGameTestNamespaces", "");
        return List.of(ns.split(",")).contains(WitchsAtelier.MODID);
    }

    public static void registerTanks(RegisterCapabilitiesEvent e) {
        e.registerBlock(Capabilities.FluidHandler.BLOCK, (level, pos, state, be, side) -> TANKS.get(pos), Blocks.BARREL);
    }

    @Override
    public Runnable claim(AABB box) {
        if (LISTENS.compareAndSet(false, true)) {
            NeoForge.EVENT_BUS.addListener((BlockEvent.EntityPlaceEvent e) -> { if (claimed(e.getPos())) e.setCanceled(true); });
            NeoForge.EVENT_BUS.addListener((BlockEvent.BreakEvent e) -> { if (claimed(e.getPos())) e.setCanceled(true); });
        }
        CLAIMS.add(box);
        return () -> CLAIMS.remove(box);
    }

    private static boolean claimed(BlockPos pos) {
        return CLAIMS.stream().anyMatch(b -> b.contains(Vec3.atCenterOf(pos)));
    }

    @Override
    public boolean claimsPlacing() { return true; }

    @Override
    public void cloned(Player fresh, Player old, boolean death) {
        NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(fresh, old, death));
    }

    @Override
    public int experience(LivingEntity dead, Player killer, int xp) {
        return NeoForge.EVENT_BUS.post(new LivingExperienceDropEvent(dead, killer, xp)).getDroppedExperience();
    }

    @Override
    public MobSpawnSettings spawns(Biome biome) { return biome.modifiableBiomeInfo().get().mobSpawnSettings(); }

    @Override
    public IntSupplier tank(BlockPos pos, int size) {
        if (size == 0) {
            TANKS.remove(pos);
            return () -> 0;
        }
        FluidTank tank = new FluidTank(size);
        TANKS.put(pos.immutable(), tank);
        return tank::getFluidAmount;
    }
}
