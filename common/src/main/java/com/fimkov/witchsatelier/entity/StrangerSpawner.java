package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.worldgen.StrangerPassage;
import com.fimkov.witchsatelier.platform.event.LevelTickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class StrangerSpawner {
    private StrangerSpawner() {}

    public static void onLevelTick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        double chance = ServerConfig.get(ServerConfig.STRANGER_CHANCE);
        if (chance > 0 && level.getGameTime() % EVENING_PERIOD == 0 && dusk(level) && ServerConfig.get(ServerConfig.STRANGER_EVENINGS)
                && level.getGameRules().getBoolean(GameRules.RULE_DO_TRADER_SPAWNING)) evenings(level);
        if (level.getGameTime() % EVENING_PERIOD == 50 && level.getGameRules().getBoolean(GameRules.RULE_DO_TRADER_SPAWNING)) StrangerRun.evening(level);
        int period = ServerConfig.get(ServerConfig.STRANGER_CHECK_SECONDS) * 20;
        if (chance <= 0 || level.getGameTime() % period != 0 || !level.getGameRules().getBoolean(GameRules.RULE_DO_TRADER_SPAWNING)) return;
        boolean nearVillages = ServerConfig.get(ServerConfig.STRANGER_NEAR_VILLAGES);
        boolean sure = ServerConfig.get(ServerConfig.STRANGER_EVENINGS) && dusk(level);
        for (ServerPlayer p : level.players()) {
            boolean village = level.isCloseToVillage(p.blockPosition(), 2);
            if (p.isSpectator() || (nearVillages && !village) || level.random.nextFloat() >= chance) continue;
            // in the evening a village's own visit is certain, and once it is over he does not come back that night
            if (sure && (village || StrangerVisits.of(level).came(night(level), p.blockPosition(), 160))) continue;
            if (!level.getEntities(ModEntities.STRANGER.get(), new AABB(p.blockPosition()).inflate(256), x -> true).isEmpty()) continue;
            if (!sure && dusk(level) && inPassage(level, p) != null) continue;
            trySpawn(level, p);
        }
    }

    /** From dusk to dawn, when he sits in the villages' passages. */
    public static boolean dusk(ServerLevel level) {
        long time = level.getDayTime() % 24000;
        return time >= 11800 && time < 23200;
    }

    /** Ticks between looks round the players for a village still waiting for him tonight. */
    private static final int EVENING_PERIOD = 100;
    /** How near a village a player has to come, and how far off or out of sight his place must be when he takes it. */
    private static final int COMING = 64, NEVER_WITHIN = 10, IN_VIEW = 64;

    /** The number of the night, by the clock of the day; under a sun that stands still, by the time played. */
    public static long night(ServerLevel level) {
        return Math.floorDiv(level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT) ? level.getDayTime() : level.getGameTime(), 24000L);
    }

    /** From dusk to dawn he is simply there, once a night, in every living village a player comes near. */
    private static void evenings(ServerLevel level) {
        StrangerVisits visits = StrangerVisits.of(level);
        long night = night(level);
        List<ServerPlayer> players = level.players().stream().filter(p -> !p.isSpectator()).toList();
        for (ServerPlayer p : players) {
            BlockPos here = p.blockPosition();
            boolean laid = false;
            for (StrangerPassage.Village v : StrangerPassage.villages(level, here, 6)) {
                if (v.distance(here) > COMING) break;
                laid = true;
                if (visits.came(night, v.centre(), 0) || !level.isCloseToVillage(here, 4) && !level.isCloseToVillage(v.centre(), 4)) continue;
                evening(level, v, night, players);
            }
            // a village people built themselves has no plan to go by: a lane near the player
            if (laid || !level.isCloseToVillage(here, 2) || visits.came(night, here, 160)) continue;
            if (hosted(level, new AABB(here).inflate(128)) || lane(level, players, () -> {
                double a = level.random.nextDouble() * Math.PI * 2, d = 18 + level.random.nextDouble() * 26;
                return new BlockPos((int) Math.floor(p.getX() + Math.cos(a) * d), 0, (int) Math.floor(p.getZ() + Math.sin(a) * d));
            }, top -> level.isCloseToVillage(top, 1) && Math.abs(top.getY() - p.getY()) < 12) != null) visits.mark(night, here);
        }
    }

    /**
     * The evening's visit to one village: sits him down in its passage or, in a village without one (or with it built
     * up), in its best lane, where none of {@code watchers} sees him appear. Null when he has come already tonight, or
     * while every place is in someone's sight or not loaded (asked again soon).
     */
    public static StrangerEntity evening(ServerLevel level, StrangerPassage.Village v, long night, List<? extends Player> watchers) {
        StrangerVisits visits = StrangerVisits.of(level);
        if (visits.came(night, v.centre(), 0)) return null;
        if (hosted(level, AABB.of(v.box()).inflate(32, 64, 32))) {
            visits.mark(night, v.centre());
            return null;
        }
        StrangerEntity s = null;
        boolean wait = false;
        for (StrangerPassage.Seat seat : v.seats()) {
            BlockPos at = BlockPos.containing(seat.at());
            if (!ready(level, at)) {
                wait = true;
                continue;
            }
            if (!level.getBlockState(at).isAir() || !level.getBlockState(at.above()).isAir()
                    || !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)) continue;
            if (!unseen(level, seat.at(), watchers)) {
                wait = true;
                continue;
            }
            s = ModEntities.STRANGER.get().spawn(level, at, MobSpawnType.EVENT);
            if (s == null) return null;
            s.sitAt(seat.at(), seat.yaw());
            break;
        }
        if (s == null && wait) return null;
        if (s == null) {
            List<BoundingBox> ground = v.streets().isEmpty() ? List.of(v.box()) : v.streets();
            s = lane(level, watchers, () -> {
                BoundingBox b = ground.get(level.random.nextInt(ground.size()));
                return new BlockPos(b.minX() - 2 + level.random.nextInt(b.getXSpan() + 4), 0, b.minZ() - 2 + level.random.nextInt(b.getZSpan() + 4));
            }, top -> {
                // beside the houses, not up on their roofs
                for (BoundingBox h : v.houses())
                    if (top.getX() >= h.minX() && top.getX() <= h.maxX() && top.getZ() >= h.minZ() && top.getZ() <= h.maxZ() && top.getY() > h.minY() + 2) return false;
                return true;
            });
        }
        if (s == null) return null;
        s.stayTillDawn();
        visits.mark(night, v.centre());
        return s;
    }

    /** Whether he is here already; one who came by himself then stays the night. */
    private static boolean hosted(ServerLevel level, AABB round) {
        List<StrangerEntity> here = level.getEntitiesOfClass(StrangerEntity.class, round, s -> s.isAlive() && !s.running());
        for (StrangerEntity s : here) if (s.getDespawnDelay() > 0) s.stayTillDawn();
        return !here.isEmpty();
    }

    /** Loaded, and with whoever was saved there loaded too, so that he is never sat down twice. */
    private static boolean ready(ServerLevel level, BlockPos at) {
        return level.hasChunkAt(at) && level.areEntitiesLoaded(ChunkPos.asLong(at));
    }

    /** Whether nobody would see him appear there: not close by, and not in front of anyone's eyes. */
    static boolean unseen(ServerLevel level, Vec3 at, List<? extends Player> watchers) {
        for (Player p : watchers) {
            Vec3 eye = p.getEyePosition();
            double d = eye.distanceTo(at);
            if (d < NEVER_WITHIN) return false;
            if (d > IN_VIEW || p.getViewVector(1).dot(at.subtract(eye).normalize()) < 0.2) continue;
            for (double up : new double[]{0.4, 1.3})
                if (level.clip(new ClipContext(eye, at.add(0, up, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS) return false;
        }
        return true;
    }

    /** Sits him down at the best of many spots tried: on a path, a wall at his back, out of the watchers' sight. */
    private static StrangerEntity lane(ServerLevel level, List<? extends Player> watchers, Supplier<BlockPos> where, Predicate<BlockPos> fits) {
        Spot best = null;
        for (int i = 0; i < 160 && (best == null || best.score < 5); i++) {
            BlockPos column = where.get();
            if (!ready(level, column)) continue;
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            if (!fits.test(top)) continue;
            Spot s = rate(level, top);
            if (s == null || best != null && s.score <= best.score || !unseen(level, Vec3.atBottomCenterOf(top), watchers)) continue;
            best = s;
        }
        if (best == null) return null;
        Player near = watchers.isEmpty() ? null : watchers.get(0);
        for (Player p : watchers) if (p.distanceToSqr(Vec3.atCenterOf(best.at)) < near.distanceToSqr(Vec3.atCenterOf(best.at))) near = p;
        StrangerEntity s = settle(level, best, near == null ? Vec3.atCenterOf(best.at).add(0, 0, 1) : near.position());
        if (s != null) s.stayTillDawn();
        return s;
    }

    /** A spot he could sit at, the wall at his back if there is one, and how good it is. */
    private record Spot(BlockPos at, Direction wall, int score) {}

    private static Spot rate(ServerLevel level, BlockPos top) {
        if (!open(level, top)) return null;
        int score = level.getBlockState(top.below()).is(Blocks.DIRT_PATH) ? 2 : 0;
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
        return new Spot(top, wall, wall != null ? score + 3 : score);
    }

    /** Sits him down there, his back to the wall, or facing {@code toward} on open ground. */
    private static StrangerEntity settle(ServerLevel level, Spot spot, Vec3 toward) {
        BlockPos at = spot.at;
        StrangerEntity s = ModEntities.STRANGER.get().spawn(level, at, MobSpawnType.EVENT);
        if (s == null) return null;
        s.setDespawnDelay(ServerConfig.get(ServerConfig.STRANGER_VISIT_SECONDS) * 20);
        float yaw = spot.wall != null ? spot.wall.getOpposite().toYRot()
                : (float) (Math.atan2(toward.z - (at.getZ() + 0.5), toward.x - (at.getX() + 0.5)) * 180 / Math.PI) - 90;
        BlockPos floor = at.below();
        double y = floor.getY() + level.getBlockState(floor).getCollisionShape(level, floor).max(Direction.Axis.Y);
        s.sitAt(new Vec3(at.getX() + 0.5, y, at.getZ() + 0.5), yaw);
        return s;
    }

    /**
     * Sits the Stranger down in the nearest covered passage of a village around the player (see
     * {@link StrangerPassage}), at its raised back facing the mouth; null if no passage there is loaded and free.
     */
    public static StrangerEntity inPassage(ServerLevel level, ServerPlayer near) {
        for (StrangerPassage.Seat seat : StrangerPassage.near(level, near.blockPosition(), 6)) {
            BlockPos at = BlockPos.containing(seat.at());
            if (!level.getBlockState(at).isAir() || !level.getBlockState(at.above()).isAir()) continue;
            StrangerEntity s = ModEntities.STRANGER.get().spawn(level, at, MobSpawnType.EVENT);
            if (s == null) return null;
            s.setDespawnDelay(ServerConfig.get(ServerConfig.STRANGER_VISIT_SECONDS) * 20);
            s.sitAt(seat.at(), seat.yaw());
            return s;
        }
        return null;
    }

    /**
     * The fallback, for villages without a passage (and those generated before there were passages), and by day:
     * sets the Stranger's stall down near the player: by preference on a path in a quiet lane beside a house wall,
     * with their back to the wall, as Coco found Iguin in a back alley off the festival; failing that, on any open
     * flat ground, facing the player.
     */
    public static StrangerEntity trySpawn(ServerLevel level, ServerPlayer near) {
        Spot best = null;
        for (int attempt = 0; attempt < 48; attempt++) {
            double a = level.random.nextDouble() * Math.PI * 2, d = 10 + level.random.nextDouble() * 16;
            int x = (int) Math.floor(near.getX() + Math.cos(a) * d), z = (int) Math.floor(near.getZ() + Math.sin(a) * d);
            Spot s = rate(level, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z)));
            if (s == null || best != null && (s.score < best.score || s.score == best.score && level.random.nextBoolean())) continue;
            best = s;
        }
        return best == null ? null : settle(level, best, near.position());
    }

    /** Room to sit with the trunk beside: sturdy ground and air above it here and on every side. */
    private static boolean open(ServerLevel level, BlockPos top) {
        BlockPos floor = top.below();
        if (!level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP) && !level.getBlockState(floor).is(Blocks.DIRT_PATH)) return false;
        if (!level.getBlockState(top).isAir() || !level.getBlockState(top.above()).isAir()) return false;
        return level.getBlockState(top).getFluidState().isEmpty();
    }
}
