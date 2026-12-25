package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.world.labyrinth.ArchWall;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives;
import com.fimkov.witchsatelier.world.labyrinth.Passages;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * The Stranger as in the fifth episode: he stands at a corner, looks at somebody who has his book, and when he is noticed he turns
 * and runs, always a little too far ahead, round the corners to some plain wall, draws his arch on it and is gone in the dark behind
 * it. Whoever does not follow is let be: he waits a while, and then he simply is not there any more. He changes no block, hurts
 * nobody and cannot be hurt.
 */
public final class StrangerRun {
    public enum Phase {
        NONE, LOOK, RUN, WAIT, DRAW, GO;

        static final Phase[] ALL = values();
    }

    /** How long he stands there for somebody who does not see him, waits for somebody who stays behind, and is about in all, in ticks. */
    static final int PATIENCE = 900, WAITS = 240, LONGEST = 2400;
    /** How long the passage stands open. */
    public static final int STANDS = 260;
    /** Nobody is troubled again for so long after a labyrinth. */
    private static final long REST = 24000 * 8;
    /** Ticks somebody has spent about their bed before the place is a settlement of theirs. */
    private static final long LIVED = 24000;

    private final StrangerEntity he;
    private final UUID quarry;
    private ArchWall goal;
    private LabyrinthLives.Ready ready;
    private Passages.Passage passage;
    private int age, phaseAge, seen, still, struck = -100, turns;
    private Vec3 last;
    private double speed;

    private StrangerRun(StrangerEntity he, ServerPlayer quarry, ArchWall goal) {
        this.he = he;
        this.quarry = quarry.getUUID();
        this.goal = goal;
        last = he.position();
        ready = LabyrinthLives.of(quarry.server).ready(quarry.server);
    }

    /** Whether the labyrinth he leads to can be gone into by now; asking makes it so, in time. */
    public boolean ready() {
        return ready != null && ready.tick();
    }

    public ArchWall goal() {
        return goal;
    }

    public Passages.Passage passage() {
        return passage;
    }

    // ------------------------------------------------------------------------------------------------ whether he comes

    /** Looks once in a while whether tonight he turns up for one of them. */
    static void evening(ServerLevel level) {
        if (!LabyrinthLives.allowed() || !StrangerSpawner.dusk(level)) return;
        long night = StrangerSpawner.night(level), time = level.getDayTime() % 24000;
        LabyrinthLives lives = LabyrinthLives.of(level.getServer());
        // a search for a corner and a way costs something: where there is none it is tried again only every ten seconds
        for (ServerPlayer p : level.players()) {
            if ((level.getGameTime() + p.getId() * 20L) % 200 >= 20 || time < hour(level, p, night) || time > 22000 || !wanted(level, p, night) || lives.ranOn(p.getUUID(), night)) continue;
            if (!athome(level, p) && !level.isCloseToVillage(p.blockPosition(), 2)) continue;
            if (appear(p) != null) lives.ran(p.getUUID(), night);
        }
    }

    private static double lot(ServerLevel level, ServerPlayer p, long night, int salt) {
        long h = level.getSeed() ^ p.getUUID().getLeastSignificantBits() * 0x9E3779B97F4A7C15L ^ (night * 31 + salt) * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        return ((h ^ h >>> 31) >>> 11) * 0x1.0p-53;
    }

    /** The time of that evening he would turn up at. */
    private static double hour(ServerLevel level, ServerPlayer p, long night) {
        return 12200 + lot(level, p, night, 1) * 6000;
    }

    /** Whether this is one of her nights: she has had his book, has not been in a labyrinth lately, and the lot falls on her. It falls once a night. */
    public static boolean wanted(ServerLevel level, ServerPlayer p, long night) {
        return !p.isSpectator() && p.isAlive() && p.getPersistentData().getBoolean(StrangerEntity.GIFT_TAG)
                && lot(level, p, night, 0) < ServerConfig.get(ServerConfig.LABYRINTH_CHANCE) && !LabyrinthLives.of(level.getServer()).lately(p.getUUID(), REST);
    }

    /** Whether she is about her own bed, and has been for a good while in all. */
    public static boolean athome(ServerLevel level, ServerPlayer p) {
        BlockPos bed = p.getRespawnPosition();
        return bed != null && p.getRespawnDimension() == level.dimension() && bed.closerThan(p.blockPosition(), 72) && level.hasChunkAt(bed)
                && level.getChunkAt(bed).getInhabitedTime() >= LIVED;
    }

    /**
     * Has him turn up near her: one who sits in the village already takes to his heels, else he stands at a corner in sight that she
     * is not looking at. Null if there is no such place, or no wall he could run to.
     */
    public static StrangerEntity appear(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        if (LabyrinthLives.labyrinth(p.server) == null || !level.getEntitiesOfClass(StrangerEntity.class, p.getBoundingBox().inflate(96), StrangerEntity::running).isEmpty()) return null;
        for (StrangerEntity s : level.getEntitiesOfClass(StrangerEntity.class, p.getBoundingBox().inflate(36), s -> s.isAlive() && s.getDespawnDelay() > 0 && s.seat() == StrangerEntity.SEATED && !s.isTrading() && s.showTarget() == null)) {
            ArchWall wall = wall(level, s, p);
            if (wall != null) return begin(s, p, wall);
        }
        List<BlockPos> spots = new ArrayList<>();
        for (int i = 0; i < 220 && spots.size() < 12; i++) {
            double a = level.random.nextDouble() * Math.PI * 2, d = 13 + level.random.nextDouble() * 15;
            BlockPos at = ground(level, Mth.floor(p.getX() + Math.cos(a) * d), p.getBlockY(), Mth.floor(p.getZ() + Math.sin(a) * d));
            if (at == null || Math.abs(at.getY() - p.getY()) > 6) continue;
            Vec3 feet = Vec3.atBottomCenterOf(at);
            if (!clear(level, p, p.getEyePosition(), feet.add(0, 1.5, 0)) || !StrangerSpawner.unseen(level, feet, level.players())) continue;
            spots.add(at);
        }
        spots.sort(Comparator.comparingInt(at -> corner(level, at) ? 0 : 1));
        for (int i = 0; i < Math.min(4, spots.size()); i++) {
            StrangerEntity s = ModEntities.STRANGER.get().create(level);
            Vec3 feet = Vec3.atBottomCenterOf(spots.get(i));
            float yaw = (float) (Mth.atan2(p.getZ() - feet.z, p.getX() - feet.x) * Mth.RAD_TO_DEG) - 90;
            s.moveTo(feet.x, feet.y, feet.z, yaw, 0);
            s.setYHeadRot(yaw);
            s.setYBodyRot(yaw);
            s.setOnGround(true);
            ArchWall wall = wall(level, s, p);
            if (wall == null) continue;
            s.finalizeSpawn(level, level.getCurrentDifficultyAt(spots.get(i)), MobSpawnType.EVENT, null);
            s.debugSeat(StrangerEntity.STANDING, true);
            begin(s, p, wall);
            level.addFreshEntity(s);
            return s;
        }
        return null;
    }

    /** For what tests and films set up: he is there already, and that is his wall. */
    public static StrangerEntity begin(StrangerEntity s, ServerPlayer p, ArchWall wall) {
        StrangerRun run = new StrangerRun(s, p, wall);
        s.begin(run);
        s.runPhase(Phase.LOOK);
        return s;
    }

    /** Where one stands in that column, near that height: under the open sky or under a bridge, not on a roof. */
    private static BlockPos ground(ServerLevel level, int x, int y, int z) {
        if (!level.hasChunk(x >> 4, z >> 4)) return null;
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
        if (top.getY() > y + 4) return null;
        BlockState floor = level.getBlockState(top.below());
        if (!floor.isFaceSturdy(level, top.below(), Direction.UP) && !floor.is(net.minecraft.world.level.block.Blocks.DIRT_PATH)) return null;
        for (int k = 0; k < 2; k++) if (!level.getBlockState(top.above(k)).getCollisionShape(level, top.above(k)).isEmpty() || !level.getFluidState(top.above(k)).isEmpty()) return null;
        return top;
    }

    /** Something to stand beside. */
    private static boolean corner(ServerLevel level, BlockPos at) {
        int walls = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) if (!level.getBlockState(at.above().relative(d)).getCollisionShape(level, at.above().relative(d)).isEmpty()) walls++;
        return walls > 0 && walls < 3;
    }

    private static boolean clear(ServerLevel level, net.minecraft.world.entity.Entity who, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, who)).getType() == HitResult.Type.MISS;
    }

    /**
     * A wall for him to run to: some way off, not to be seen from where he stands, so that there is a corner to be rounded, away from
     * her, and with a way there. What somebody built is better than bare rock.
     */
    private static ArchWall wall(ServerLevel level, StrangerEntity s, ServerPlayer p) {
        record Found(ArchWall wall, double how) {}
        List<Found> found = new ArrayList<>();
        Vec3 from = s.position();
        for (int i = 0; i < 700 && found.size() < 40; i++) {
            double a = level.random.nextDouble() * Math.PI * 2, d = 14 + level.random.nextDouble() * 34;
            BlockPos at = ground(level, Mth.floor(from.x + Math.cos(a) * d), s.getBlockY(), Mth.floor(from.z + Math.sin(a) * d));
            if (at == null || Math.abs(at.getY() - from.y) > 8) continue;
            for (Direction face : Direction.Plane.HORIZONTAL) {
                if (!ArchWall.fits(level, at, face)) continue;
                ArchWall wall = new ArchWall(at, face);
                Vec3 front = wall.before(1.5).add(0, 1.4, 0);
                BlockState stone = level.getBlockState(at.above().relative(face.getOpposite()));
                boolean wild = stone.is(BlockTags.DIRT) || stone.is(BlockTags.BASE_STONE_OVERWORLD) || stone.is(BlockTags.SAND);
                double off = front.distanceTo(p.position()), how = -Math.abs(d - 30) * 0.12;
                if (off < 12) continue;
                if (!clear(level, s, from.add(0, 1.6, 0), front)) how += 4;
                if (!clear(level, p, p.getEyePosition(), front)) how += 2;
                how += off > s.distanceTo(p) ? 2 : -2;
                if (wild) how -= 5;
                found.add(new Found(wall, how));
            }
        }
        found.sort(Comparator.comparingDouble(f -> -f.how));
        for (int i = 0; i < Math.min(6, found.size()); i++) {
            Path path = way(s, found.get(i).wall, 80);
            if (path == null) continue;
            boolean past = false;
            for (int k = 1; k < path.getNodeCount() && !past; k++) past = path.getNode(k).asVec3().distanceTo(p.position()) < Math.min(6, s.distanceTo(p) - 1);
            if (!past) return found.get(i).wall;
        }
        return null;
    }

    private static Path way(StrangerEntity s, ArchWall to, int range) {
        s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE).setBaseValue(range);
        Path path = s.getNavigation().createPath(to.floor(), 0);
        return path != null && path.canReach() ? path : null;
    }

    // ------------------------------------------------------------------------------------------------ the run

    private void phase(Phase p) {
        he.runPhase(p);
        phaseAge = 0;
    }

    /** Struck at: if he stood, that sets him off; if he runs, he starts forward. */
    void struck() {
        if (age - struck < 10) return;
        struck = age;
        he.playSound(ModSounds.CLOTH_RUSTLE.get(), 0.8f, 1.2f);
        if (he.runPhase() == Phase.LOOK) startle();
    }

    private void startle() {
        if (he.seat() == StrangerEntity.SEATED) he.debugSeat(StrangerEntity.STARTLED, false);
        he.playSound(ModSounds.CLOTH_RUSTLE.get(), 0.7f, 0.8f);
        phase(Phase.RUN);
    }

    /** Whatever takes him away: the labyrinth he had ready is there for the next time, unless somebody is in it. */
    void over() {
        if (passage == null) LabyrinthLives.of(he.getServer()).release(ready);
    }

    void tick() {
        ServerLevel level = (ServerLevel) he.level();
        age++;
        phaseAge++;
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(quarry);
        if (he.runPhase() == Phase.GO) {
            go();
            return;
        }
        // whoever he led went in before him, died or left: his arch stands open as long as it does, but he has no business here
        boolean lost = p == null || !p.isAlive() || p.isSpectator() || p.serverLevel() != level;
        if (age > LONGEST || !LabyrinthLives.allowed() || lost && passage == null) {
            vanish(level);
            return;
        }
        double off = lost ? 99 : he.distanceTo(p);
        boolean waking = ready != null && he.runPhase() != Phase.LOOK && ready.tick();
        switch (he.runPhase()) {
            case LOOK -> look(level, p, off);
            case RUN -> run(level, p, off, waking);
            case WAIT -> waits(level, p, off);
            case DRAW -> draw(level, p, off, waking);
            default -> { }
        }
    }

    private void look(ServerLevel level, ServerPlayer p, double off) {
        turnTo(p.getEyePosition(), he.seat() == StrangerEntity.SEATED);
        Vec3 to = he.getEyePosition().subtract(p.getEyePosition());
        boolean sees = off < 48 && p.getViewVector(1).dot(to.normalize()) > 0.965 && clear(level, p, p.getEyePosition(), he.getEyePosition());
        seen = sees ? seen + 1 : Math.max(0, seen - 1);
        // one who sat there all along is not startled by a look from afar
        boolean sat = he.seat() == StrangerEntity.SEATED;
        if (!sat && seen > 14 || off < (sat ? 9 : 8) && clear(level, p, p.getEyePosition(), he.getEyePosition())) startle();
        else if (phaseAge > (sat ? 12000 : PATIENCE) || off > 72) vanish(level);
    }

    private void run(ServerLevel level, ServerPlayer p, double off, boolean waking) {
        if (he.atStall()) return;
        var nav = he.getNavigation();
        double left = he.position().distanceTo(goal.before(1.5));
        if (nav.getPath() == null || nav.isDone() || phaseAge % 20 == 1) {
            Path path = nav.createPath(goal.floor(), 0);
            if (path != null) nav.moveTo(path, 1);
        }
        // whoever has cut him off sees him turn on his heel for another wall
        if (left > 7 && turns < 3 && phaseAge % 10 == 0 && p.position().distanceTo(goal.before(1.5)) < left - 3 && p.position().distanceTo(goal.before(1.5)) < 9) {
            ArchWall other = wall(level, he, p);
            if (other != null) {
                goal = other;
                turns++;
                nav.stop();
                return;
            }
        }
        // ahead by what can nearly be made good: the nearer she comes, the faster he is, and he idles when she falls back
        double want = age - struck < 16 ? 0.36 : off < 4 ? 0.32 : off < 6.5 ? 0.285 : off < 10 ? 0.25 : off < 15 ? 0.21 : 0.16;
        speed += (want - speed) * 0.2;
        // a mob's stride grows with the square of what it is told
        nav.setSpeedModifier(Math.sqrt(speed * 0.454) / he.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED));
        // now and then a look back over the shoulder, longer when she is far
        int beat = phaseAge % 52;
        if (beat > 18 && beat < (off > 12 ? 44 : 34)) headTo(p.getEyePosition(), 80, 14);
        if (left < 7.5 && waking && passage == null && off < 26) cast(level);
        if (left < 1.1 || left < 2.5 && nav.isDone()) {
            nav.stop();
            phase(Phase.DRAW);
            return;
        }
        if (off > 20 && left > 6 || off > 15 && !clear(level, he, he.getEyePosition(), p.getEyePosition()) && phaseAge > 40) {
            nav.stop();
            phase(Phase.WAIT);
            return;
        }
        stuck(level);
    }

    /** Walled in or held: he does not break out, he is gone. */
    private void stuck(ServerLevel level) {
        if (he.position().distanceTo(last) > 0.6) {
            last = he.position();
            still = 0;
        } else if (++still > 50) vanish(level);
    }

    private void waits(ServerLevel level, ServerPlayer p, double off) {
        turnTo(p.getEyePosition(), false);
        boolean sees = clear(level, he, he.getEyePosition(), p.getEyePosition());
        if (phaseAge > 12 && (off < 12 || sees && off < 17)) {
            still = 0;
            phase(Phase.RUN);
        } else if (phaseAge > WAITS || off > 56) vanish(level);
    }

    private void cast(ServerLevel level) {
        passage = Passages.open(level, goal, Passages.Kind.IN, ready, STANDS);
    }

    /** Before his wall: he looks round for her, draws the arch if he has not in running, and is off into it as soon as it is open. */
    private void draw(ServerLevel level, ServerPlayer p, double off, boolean waking) {
        if (passage == null) {
            if (p != null) turnTo(p.getEyePosition(), false);
            if (waking && (off < 16 || phaseAge > 60 && off < 30)) cast(level);
            else if (phaseAge > WAITS + 60) vanish(level);
            return;
        }
        if (passage.gone()) {
            vanish(level);
            return;
        }
        turnTo(goal.foot().add(0, 1.6, 0), false);
        if (passage.open()) {
            he.noPhysics = true;
            he.setNoGravity(true);
            phase(Phase.GO);
        }
    }

    /** Into the arch, through where the wall is for everybody else; the wall itself hides him. */
    private void go() {
        Vec3 to = goal.before(-0.75), by = to.subtract(he.position());
        double d = by.length();
        turnTo(goal.before(-4).add(0, 1.6, 0), false);
        if (d < 0.35 || phaseAge > 40) {
            if (passage != null) passage.ranIn();
            he.discard();
            return;
        }
        Vec3 step = by.scale(Math.min(1, 0.27 / d));
        he.setDeltaMovement(step);
        he.setPos(he.position().add(step));
    }

    /** He is not there any more: at once if nobody sees it, else with a turn in his cloak. */
    private void vanish(ServerLevel level) {
        he.getNavigation().stop();
        if (StrangerSpawner.unseen(level, he.position(), level.players())) {
            he.discard();
            return;
        }
        he.setDespawnDelay(StrangerEntity.VANISH_TICKS + 1);
    }

    private void turnTo(Vec3 at, boolean headOnly) {
        if (!headOnly) {
            float want = (float) (Mth.atan2(at.z - he.getZ(), at.x - he.getX()) * Mth.RAD_TO_DEG) - 90;
            float yaw = Mth.approachDegrees(he.getYRot(), want, 14);
            he.setYRot(yaw);
            he.setYBodyRot(yaw);
        }
        headTo(at, 75, 10);
    }

    private void headTo(Vec3 at, float most, float by) {
        double dx = at.x - he.getX(), dz = at.z - he.getZ(), dy = at.y - he.getEyeY();
        float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90;
        float yaw = he.yBodyRot + Mth.clamp(Mth.wrapDegrees(want - he.yBodyRot), -most, most);
        he.setYHeadRot(Mth.approachDegrees(he.getYHeadRot(), yaw, by));
        he.setXRot(Mth.approach(he.getXRot(), Mth.clamp((float) (-Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG), -35, 30), 4));
    }
}
