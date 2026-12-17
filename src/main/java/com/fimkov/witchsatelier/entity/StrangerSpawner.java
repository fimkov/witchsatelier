package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

public final class StrangerSpawner {
    private StrangerSpawner() {}

    public static void onLevelTick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        double chance = ServerConfig.get(ServerConfig.STRANGER_CHANCE);
        int period = ServerConfig.get(ServerConfig.STRANGER_CHECK_SECONDS) * 20;
        if (chance <= 0 || level.getGameTime() % period != 0 || !level.getGameRules().getBoolean(GameRules.RULE_DO_TRADER_SPAWNING)) return;
        boolean nearVillages = ServerConfig.get(ServerConfig.STRANGER_NEAR_VILLAGES);
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || (nearVillages && !level.isCloseToVillage(p.blockPosition(), 2))
                    || level.random.nextFloat() >= chance) continue;
            if (!level.getEntities(ModEntities.STRANGER.get(), new AABB(p.blockPosition()).inflate(256), x -> true).isEmpty()) continue;
            trySpawn(level, p);
        }
    }

    /**
     * Sets the Stranger's stall down near the player: by preference on a path in a quiet lane beside a house wall,
     * with their back to the wall, as Coco found Iguin in a back alley off the festival; failing that, on any open
     * flat ground, facing the player.
     */
    public static StrangerEntity trySpawn(ServerLevel level, ServerPlayer near) {
        BlockPos best = null;
        float bestYaw = 0;
        int bestScore = -1;
        for (int attempt = 0; attempt < 48; attempt++) {
            double a = level.random.nextDouble() * Math.PI * 2, d = 10 + level.random.nextDouble() * 16;
            int x = (int) Math.floor(near.getX() + Math.cos(a) * d), z = (int) Math.floor(near.getZ() + Math.sin(a) * d);
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            if (!open(level, top)) continue;
            int score = 0;
            if (level.getBlockState(top.below()).is(Blocks.DIRT_PATH)) score += 2;
            // a wall at the back: solid at body height one or two blocks off, open ground on the other side
            Direction wall = null;
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                for (int k = 1; k <= 2 && wall == null; k++) {
                    BlockPos w = top.relative(dir, k);
                    if (level.getBlockState(w).isFaceSturdy(level, w, dir.getOpposite())
                            && level.getBlockState(w.above()).isFaceSturdy(level, w.above(), dir.getOpposite())
                            && open(level, top.relative(dir.getOpposite()))) wall = dir;
                }
            }
            if (wall != null) score += 3;
            if (score < bestScore || score == bestScore && level.random.nextBoolean()) continue;
            bestScore = score;
            best = top;
            bestYaw = wall != null ? wall.getOpposite().toYRot()
                    : (float) (Math.atan2(near.getZ() - (z + 0.5), near.getX() - (x + 0.5)) * 180 / Math.PI) - 90;
        }
        if (best == null) return null;
        StrangerEntity s = ModEntities.STRANGER.get().spawn(level, best, MobSpawnType.EVENT);
        if (s == null) return null;
        s.setDespawnDelay(ServerConfig.get(ServerConfig.STRANGER_VISIT_SECONDS) * 20);
        BlockPos floor = best.below();
        double y = floor.getY() + level.getBlockState(floor).getCollisionShape(level, floor).max(Direction.Axis.Y);
        s.sitAt(new Vec3(best.getX() + 0.5, y, best.getZ() + 0.5), bestYaw);
        return s;
    }

    /** Room to sit with the trunk beside: sturdy ground and air above it here and on every side. */
    private static boolean open(ServerLevel level, BlockPos top) {
        BlockPos floor = top.below();
        if (!level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP) && !level.getBlockState(floor).is(Blocks.DIRT_PATH)) return false;
        if (!level.getBlockState(top).isAir() || !level.getBlockState(top.above()).isAir()) return false;
        return level.getBlockState(top).getFluidState().isEmpty();
    }
}
