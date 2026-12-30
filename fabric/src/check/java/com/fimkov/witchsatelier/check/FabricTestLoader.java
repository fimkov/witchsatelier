package com.fimkov.witchsatelier.check;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.gametest.TestLoader;
import com.fimkov.witchsatelier.platform.event.LivingExperienceDropEvent;
import com.fimkov.witchsatelier.platform.event.PlayerEvent;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.base.SingleFluidStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntSupplier;

/** Other mods as Fabric has them, for the GameTests. */
public final class FabricTestLoader implements TestLoader {
    private static final List<AABB> CLAIMS = new CopyOnWriteArrayList<>();
    private static final Map<BlockPos, SingleFluidStorage> TANKS = new ConcurrentHashMap<>();
    private static final long UNIT = FluidConstants.BUCKET / 1000;

    public FabricTestLoader() {
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> CLAIMS.stream().noneMatch(b -> b.contains(Vec3.atCenterOf(pos))));
        FluidStorage.SIDED.registerForBlocks((level, pos, state, be, side) -> TANKS.get(pos), Blocks.BARREL);
    }

    @Override
    public Runnable claim(AABB box) {
        CLAIMS.add(box);
        return () -> CLAIMS.remove(box);
    }

    @Override
    public boolean claimsPlacing() { return true; }

    /** Every third block of a claim is kept by another of the claim mods that are asked: one that is not heard leaves holes. */
    public static boolean claimed(int mod, BlockPos pos) {
        return Math.floorMod(pos.getX() + pos.getY() + pos.getZ(), 3) == mod && CLAIMS.stream().anyMatch(b -> b.contains(Vec3.atCenterOf(pos)));
    }

    @Override
    public void cloned(Player fresh, Player old, boolean death) {
        FabricEvents.tell(new PlayerEvent.Clone(fresh, old, death));
    }

    @Override
    public int experience(LivingEntity dead, Player killer, int xp) {
        return FabricEvents.tell(new LivingExperienceDropEvent(dead, xp)).getDroppedExperience();
    }

    @Override
    public MobSpawnSettings spawns(Biome biome) { return biome.getMobSettings(); }

    @Override
    public IntSupplier tank(BlockPos pos, int size) {
        if (size == 0) {
            TANKS.remove(pos);
            return () -> 0;
        }
        SingleFluidStorage tank = SingleFluidStorage.withFixedCapacity(size * UNIT, () -> {});
        TANKS.put(pos.immutable(), tank);
        return () -> (int) (tank.amount / UNIT);
    }
}
