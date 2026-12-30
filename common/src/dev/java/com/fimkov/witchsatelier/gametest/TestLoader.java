package com.fimkov.witchsatelier.gametest;

import com.fimkov.witchsatelier.platform.Platform;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.phys.AABB;

import java.util.function.IntSupplier;

/** What the GameTests need of the loader: to do as another mod would, and to have the loader tell of something. */
public interface TestLoader {
    TestLoader INSTANCE = Platform.load(TestLoader.class);

    /** From now on a claim mod lets nobody break or place blocks in that box; run what comes back to lift the claim. */
    Runnable claim(AABB box);

    /** Whether this loader's claim mods can refuse a block placed. */
    boolean claimsPlacing();

    /** Tells that {@code fresh} takes the place of {@code old}. */
    void cloned(Player fresh, Player old, boolean death);

    /** The experience {@code dead} leaves when another mod would have it leave that much. */
    int experience(LivingEntity dead, Player killer, int xp);

    /** What spawns in that biome once mods have had their say. */
    MobSpawnSettings spawns(Biome biome);

    /** Makes the barrel there another mod's tank of that many millibuckets, or a barrel again for 0; what it holds then. */
    IntSupplier tank(BlockPos pos, int size);
}
