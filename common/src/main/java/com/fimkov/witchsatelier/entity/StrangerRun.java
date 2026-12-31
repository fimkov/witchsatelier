package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.config.ServerConfig;
import com.fimkov.witchsatelier.network.LabyrinthPayloads;
import com.fimkov.witchsatelier.network.Net;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModSounds;
import com.fimkov.witchsatelier.world.kalhn.KalhnAlley;
import com.fimkov.witchsatelier.world.labyrinth.LabyrinthLives;
import com.fimkov.witchsatelier.world.labyrinth.Mists;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The Stranger as in the fifth episode: in Kalhn he stands at the mouth of an alley, looks at somebody who has his book, and when he is
 * noticed he turns and runs into it, where the mist lies already ({@link Mists.Alley}); whoever goes in after him goes on in his labyrinth.
 * Called by command he may turn up anywhere: then he stands at a corner, looks at somebody who has his book, and when he is noticed he turns
 * and runs, round the corners and between the houses, always ahead at the edge of sight. As the chase goes on a mist comes up
 * ({@link Mists}), he is a shadow in it and then not even that, and whoever runs on is in his labyrinth. He is never caught: he runs
 * as fast as she does, and if that is faster than legs go there is a wisp of mist where he was, and his back again further on.
 * Whoever does not follow is let be. He changes no block, hurts nobody and cannot be hurt.
 */
public final class StrangerRun {
    public enum Phase {
        /** In the last he is gone in a wisp of mist, to come out of it further on or not at all. */
        NONE, LOOK, MEET, RUN, WAIT, SLIP;

        static final Phase[] ALL = values();
    }

    /** How long he stands there for somebody who does not see him, waits for somebody who stays behind, and is about in all, in ticks. */
    static final int PATIENCE = 900, WAITS = 240, LONGEST = 2400;
    /** How long he holds her eye once she has seen him, and crouches before he is off. */
    private static final int HOLDS = 36, CROUCH = 5;
    /** Nothing is looked for or at farther off than this: a ray over unloaded ground would have it generated on the spot. */
    private static final double FAR = 64;
    /** The fastest his legs go, in blocks a tick, how far ahead he keeps, and how near nobody gets. */
    private static final double LEGS = 0.44, AHEAD = 13, NEAREST = 6;
    /** Ticks until the wisp has closed about him, and until he comes out of it again. */
    public static final int HIDDEN = 5, OUT = 14;
    /** Nobody is troubled again for so long after a labyrinth. */
    private static final long REST = 24000 * 8;

    private final StrangerEntity he;
    private final UUID quarry;
    /** Whom he keeps ahead of: her he came for, until she lets him go and somebody else runs on after him. */
    private UUID lead;
    /** What each of those about him has had to do with him in this run. */
    private final Map<UUID, After> after = new HashMap<>();

    private static final class After {
        /** How often he was seen before her eyes, in clear sight; and the last tick she ran after him. */
        int seen, followed = -1000;
    }

    /** So often looked for, every {@link #LOOKS} ticks, she has seen him. And whoever he did not come for has to run, not walk. */
    private static final int KNOWN = 3, LOOKS = 4;
    private static final double RUNS = 0.23;
    /** Ticks she may stop before he turns to another who still runs after him. */
    private static final int LETS_GO = 40;
    private LabyrinthLives.Ready ready;
    /** The alley he leads into, with its mist, or null where he runs wherever there is a way. */
    private KalhnAlley alley;
    private Mists.Alley mist;
    /** How far in he is not seen any more. */
    private static final double SWALLOWED = 0.56;
    private int age, phaseAge, seen, still, struck = -100;
    /** The tick she last saw him run, where he was then, and until when he looks back over his shoulder. */
    private int inSight, lookTill, looked = -100;
    /** The last tick anybody ran after him, and the way she went when he slipped from her. */
    private int followed;
    /** At how many other places he has stood because she did not see him. */
    private int tried;
    private Vec3 course = Vec3.ZERO;
    private Vec3 last, sightAt, sightNext;
    /** Where he runs to just now, and the way he came, a step or two apart. */
    private Vec3 to;
    /** The way found from where he comes out of the wisp. */
    private Path next;
    private final java.util.ArrayDeque<Vec3> trail = new java.util.ArrayDeque<>();
    private double speed;
    /** Whether he comes out of the wisp again, and whether he has run already. */
    private boolean leaves, ran, slipped, waited;

    private StrangerRun(StrangerEntity he, ServerPlayer quarry) {
        this.he = he;
        this.quarry = lead = quarry.getUUID();
        last = he.position();
        ready = LabyrinthLives.of(quarry.server).ready(quarry.server);
        // the others are told when they run after him
        Net.toPlayer(quarry, new LabyrinthPayloads.Soon());
    }

    /** Whether the labyrinth he leads to is drawn up by now. */
    public boolean ready() {
        return ready != null && ready.planned();
    }

    public LabyrinthLives.Ready leadsTo() {
        return ready;
    }

    // ------------------------------------------------------------------------------------------------ whether he comes

    /** Since when each of them has been in the town without a break, in ticks looked at. */
    private static final Map<UUID, Integer> STAYED = new HashMap<>();
    /** How long somebody is there before he turns up, at least, and how much longer it may be; and how often it is looked. */
    private static final int SOON = 1000, LATER = 3000, PERIOD = 100;

    /** Looks once in a while whether today he turns up for one of those who are in Kalhn. */
    static void inTown(ServerLevel level) {
        if (!LabyrinthLives.allowed()) return;
        long day = StrangerSpawner.night(level);
        LabyrinthLives lives = LabyrinthLives.of(level.getServer());
        STAYED.keySet().removeIf(id -> level.getServer().getPlayerList().getPlayer(id) == null);
        for (ServerPlayer p : level.players()) {
            if (!KalhnAlley.town(level, p.position())) { STAYED.remove(p.getUUID()); continue; }
            int stayed = STAYED.merge(p.getUUID(), PERIOD, Integer::sum);
            if (stayed < SOON + lot(level, p, day, 1) * LATER || level.getGameTime() < lives.next(p.getUUID()) || !wanted(level, p, day) || lives.ranOn(p.getUUID(), day)) continue;
            // a day on which she did not even notice him is not used up
            lives.next(p.getUUID(), level.getGameTime() + (inAlley(p) != null ? PATIENCE + 700 : 200));
        }
    }

    /** Has him stand at the mouth of an alley of Kalhn that she can see from where she is but is not looking at. Null if there is none. */
    public static StrangerEntity inAlley(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        List<KalhnAlley> all = level.dimension() == net.minecraft.world.level.Level.OVERWORLD ? KalhnAlley.of(level) : null;
        if (all == null || LabyrinthLives.labyrinth(p.server) == null || !level.getEntitiesOfClass(StrangerEntity.class, p.getBoundingBox().inflate(96), StrangerEntity::running).isEmpty()) return null;
        List<KalhnAlley> near = new ArrayList<>(all);
        near.removeIf(a -> !fits(level, p, a));
        near.sort(Comparator.comparingDouble(a -> Math.abs(a.mouth().distanceTo(p.position()) - 16)));
        return near.isEmpty() ? null : at(p, near.get(0));
    }

    /** Whether he can stand there: not under her nose, in clear sight, unseen as he comes, and with the way in before him and not her. */
    private static boolean fits(ServerLevel level, ServerPlayer p, KalhnAlley a) {
        double off = a.mouth().distanceTo(p.position());
        if (off < 10 || off > 34 || !level.isPositionEntityTicking(BlockPos.containing(a.mouth()))) return false;
        Vec3 in = a.at(0.6);
        return in.distanceTo(p.position()) > off + 4 && clear(level, p, p.getEyePosition(), a.mouth().add(0, 1.5, 0)) && StrangerSpawner.unseen(level, a.mouth(), level.players());
    }

    /** He stands at the mouth of that alley for her, and the mist lies in it. */
    public static StrangerEntity at(ServerPlayer p, KalhnAlley a) {
        ServerLevel level = p.serverLevel();
        StrangerEntity s = ModEntities.STRANGER.get().create(level);
        Vec3 feet = a.mouth();
        float yaw = (float) (Mth.atan2(p.getZ() - feet.z, p.getX() - feet.x) * Mth.RAD_TO_DEG) - 90;
        s.moveTo(feet.x, feet.y, feet.z, yaw, 0);
        s.setYHeadRot(yaw);
        s.setYBodyRot(yaw);
        s.setOnGround(true);
        s.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(feet)), MobSpawnType.EVENT, null);
        s.debugSeat(StrangerEntity.STANDING, true);
        begin(s, p);
        s.run().alley = a;
        s.run().mist = Mists.alley(level, a, s.run().ready);
        level.addFreshEntity(s);
        WitchsAtelier.LOGGER.debug("The Stranger stands at the alley at {} for {}", BlockPos.containing(feet), p.getGameProfile().getName());
        return s;
    }

    private static double lot(ServerLevel level, ServerPlayer p, long night, int salt) {
        long h = level.getSeed() ^ p.getUUID().getLeastSignificantBits() * 0x9E3779B97F4A7C15L ^ (night * 31 + salt) * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        return ((h ^ h >>> 31) >>> 11) * 0x1.0p-53;
    }

    /** Whether this is one of her days: she has had his book, has not been in a labyrinth lately, and the lot falls on her. It falls once a day. */
    public static boolean wanted(ServerLevel level, ServerPlayer p, long day) {
        return !p.isSpectator() && p.isAlive() && p.getPersistentData().getBoolean(StrangerEntity.GIFT_TAG)
                && lot(level, p, day, 0) < ServerConfig.get(ServerConfig.LABYRINTH_CHANCE) && !LabyrinthLives.of(level.getServer()).lately(p.getUUID(), REST);
    }

    /**
     * Has him turn up near her, wherever she is, as the command does: in Kalhn at an alley; one who sits in a village takes to his heels, else he stands at a corner in sight that she
     * is not looking at. Null if there is no such place, or no way he could run.
     */
    public static StrangerEntity appear(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        StrangerEntity there = inAlley(p);
        if (there != null) return there;
        if (LabyrinthLives.labyrinth(p.server) == null || !level.getEntitiesOfClass(StrangerEntity.class, p.getBoundingBox().inflate(96), StrangerEntity::running).isEmpty()) return null;
        for (StrangerEntity s : level.getEntitiesOfClass(StrangerEntity.class, p.getBoundingBox().inflate(36), s -> s.isAlive() && s.getDespawnDelay() > 0 && s.seat() == StrangerEntity.SEATED && !s.isTrading() && s.showTarget() == null)) {
            if (flee(level, s, p, List.of(), away(s, p), false) != null) return begin(s, p);
        }
        List<BlockPos> spots = spots(level, p, 13, 28);
        spots.sort(Comparator.comparingInt(at -> corner(level, at) ? 0 : 1));
        for (int i = 0; i < Math.min(4, spots.size()); i++) {
            StrangerEntity s = ModEntities.STRANGER.get().create(level);
            Vec3 feet = Vec3.atBottomCenterOf(spots.get(i));
            float yaw = (float) (Mth.atan2(p.getZ() - feet.z, p.getX() - feet.x) * Mth.RAD_TO_DEG) - 90;
            s.moveTo(feet.x, feet.y, feet.z, yaw, 0);
            s.setYHeadRot(yaw);
            s.setYBodyRot(yaw);
            s.setOnGround(true);
            if (flee(level, s, p, List.of(), away(s, p), false) == null) continue;
            s.finalizeSpawn(level, level.getCurrentDifficultyAt(spots.get(i)), MobSpawnType.EVENT, null);
            s.debugSeat(StrangerEntity.STANDING, true);
            begin(s, p);
            level.addFreshEntity(s);
            return s;
        }
        return null;
    }

    /** Places in a clear line from her that she is not looking at. */
    private static List<BlockPos> spots(ServerLevel level, ServerPlayer p, double from, double to) {
        List<BlockPos> spots = new ArrayList<>();
        for (int i = 0; i < 220 && spots.size() < 12; i++) {
            double a = level.random.nextDouble() * Math.PI * 2, d = from + level.random.nextDouble() * (to - from);
            BlockPos at = ground(level, Mth.floor(p.getX() + Math.cos(a) * d), p.getBlockY(), Mth.floor(p.getZ() + Math.sin(a) * d));
            if (at == null || Math.abs(at.getY() - p.getY()) > 6) continue;
            Vec3 feet = Vec3.atBottomCenterOf(at);
            if (!clear(level, p, p.getEyePosition(), feet.add(0, 1.5, 0)) || !StrangerSpawner.unseen(level, feet, level.players())) continue;
            spots.add(at);
        }
        return spots;
    }

    /** She has not noticed him: when nobody sees it he is at another place, nearer, and as close to where she looks as he can be. */
    private void nearer(ServerLevel level, ServerPlayer p) {
        if (!StrangerSpawner.unseen(level, he.position(), level.players())) return;
        List<BlockPos> spots = spots(level, p, 11, 19);
        if (spots.isEmpty()) return;
        Vec3 eyes = p.getViewVector(1), was = he.position();
        spots.sort(Comparator.comparingDouble(at -> -eyes.dot(Vec3.atCenterOf(at).subtract(p.getEyePosition()).normalize())));
        Vec3 feet = Vec3.atBottomCenterOf(spots.get(0));
        he.moveTo(feet.x, feet.y, feet.z, he.getYRot(), 0);
        if (flee(level, he, p, List.of(), away(he, p), false) == null) he.moveTo(was.x, was.y, was.z, he.getYRot(), 0);
        else tried++;
        last = he.position();
    }

    /** For what tests and films set up: he is there already. */
    public static StrangerEntity begin(StrangerEntity s, ServerPlayer p) {
        StrangerRun run = new StrangerRun(s, p);
        s.begin(run);
        s.runPhase(Phase.LOOK);
        // it is he who ends it: were the ground to stop under him, he would stand there frozen for as long as nobody came by
        LabyrinthLives.hold(p.serverLevel(), s.blockPosition(), 4);
        return s;
    }

    /** Where one stands in that column, near that height: under the open sky or under a bridge, not on a roof. */
    private static BlockPos ground(ServerLevel level, int x, int y, int z) {
        // where nothing moves yet he would stand frozen
        if (!level.hasChunk(x >> 4, z >> 4) || !level.isPositionEntityTicking(new BlockPos(x, y, z))) return null;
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
        return from.closerThan(to, FAR) && level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, who)).getType() == HitResult.Type.MISS;
    }

    private static Vec3 away(StrangerEntity s, ServerPlayer p) {
        return s.position().subtract(p.position()).multiply(1, 0, 1).normalize();
    }

    /**
     * Where he runs next, and how: roughly {@code on}, away from her and never past her, best between houses and out of her sight; or,
     * when she is in the {@code thick} of the mist, as straight on as can be, so that she runs straight too. Null if there is nothing.
     */
    private static Path flee(ServerLevel level, StrangerEntity s, ServerPlayer p, List<ServerPlayer> others, Vec3 on, boolean thick) {
        record Found(BlockPos at, double how) {}
        List<Found> found = new ArrayList<>();
        Vec3 from = s.position();
        double off = s.distanceTo(p);
        for (int i = 0; i < 140 && found.size() < 28; i++) {
            double a = Math.atan2(on.z, on.x) + (level.random.nextDouble() - 0.5) * (thick ? 0.9 : i < 90 ? 2.6 : 4.4), d = 13 + level.random.nextDouble() * 15;
            BlockPos at = ground(level, Mth.floor(from.x + Math.cos(a) * d), s.getBlockY(), Mth.floor(from.z + Math.sin(a) * d));
            if (at == null || Math.abs(at.getY() - from.y) > 5) continue;
            Vec3 feet = Vec3.atBottomCenterOf(at);
            if (feet.distanceTo(p.position()) < off + 4 || others.stream().anyMatch(o -> feet.distanceTo(o.position()) < NEAREST + 4)) continue;
            double how = 2.5 * feet.subtract(from).multiply(1, 0, 1).normalize().dot(on);
            if (thick) how += clear(level, s, from.add(0, 1, 0), feet.add(0, 1, 0)) ? 5 : 0;
            else how += (narrow(level, at) ? 2.5 : 0) + (clear(level, p, p.getEyePosition(), feet.add(0, 1.4, 0)) ? 0 : 1.5) + (15 - level.getBrightness(net.minecraft.world.level.LightLayer.SKY, at)) * 0.1;
            found.add(new Found(at, how));
        }
        found.sort(Comparator.comparingDouble(f -> -f.how));
        s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE).setBaseValue(80);
        // round a few houses there is more to look at than a mob does by itself
        s.getNavigation().setMaxVisitedNodesMultiplier(3);
        int none = 0;
        for (int i = 0; i < Math.min(5, found.size()); i++) {
            Path path = s.getNavigation().createPath(found.get(i).at, 0);
            if (path == null || !path.canReach()) none++;
            else if (!past(path, s, p, others)) return path;
        }
        // the best lie behind a wall all of them: then whichever of the others can be got to
        if (none == 5 && found.size() > 5) {
            Path path = s.getNavigation().createPath(found.stream().skip(5).map(Found::at).collect(java.util.stream.Collectors.toSet()), 0);
            if (path != null && path.canReach() && !past(path, s, p, others)) return path;
        }
        WitchsAtelier.LOGGER.debug("no way for the Stranger from {}: {} places, {} not to be reached, on the ground {}", from, found.size(), none, s.onGround());
        return null;
    }

    /** Whether that way leads him past her, or one of the others. */
    private static boolean past(Path path, StrangerEntity s, ServerPlayer p, List<ServerPlayer> others) {
        return past(path, s, p) || others.stream().anyMatch(o -> past(path, s, o));
    }

    private static boolean past(Path path, StrangerEntity s, ServerPlayer p) {
        double off = s.distanceTo(p);
        for (int k = 1; k < path.getNodeCount(); k++) if (path.getNode(k).asVec3().distanceTo(p.position()) < Math.min(NEAREST, off - 1)) return true;
        return false;
    }

    /** Whether walls stand close on two sides that face each other. */
    private static boolean narrow(ServerLevel level, BlockPos at) {
        for (int turned = 0; turned < 2; turned++) {
            int sides = 0;
            for (int side = -1; side <= 1; side += 2) for (int k = 1; k <= 3; k++) {
                BlockPos wall = at.offset(turned == 0 ? side * k : 0, 1, turned == 0 ? 0 : side * k);
                if (level.getBlockState(wall).isSolidRender(level, wall)) {
                    sides++;
                    break;
                }
            }
            if (sides == 2) return true;
        }
        return false;
    }

    private static Vec3 along(Path path, int from, int to) {
        return path.getNode(to).asVec3().subtract(path.getNode(from).asVec3()).multiply(1, 0, 1).normalize();
    }

    // ------------------------------------------------------------------------------------------------ the run

    private void phase(Phase p) {
        he.runPhase(p);
        he.over(0);
        phaseAge = 0;
    }

    /** Struck at: if he stood, that sets him off; if he runs, she has struck at mist. */
    void struck() {
        if (age - struck < 10) return;
        struck = age;
        he.playSound(ModSounds.CLOTH_RUSTLE.get(), 0.8f, 1.2f);
        if (he.runPhase() == Phase.LOOK || he.runPhase() == Phase.MEET) startle();
        else if (he.runPhase() != Phase.SLIP) slip(false);
    }

    /** She has seen him: this was her night. */
    private void noticed() {
        LabyrinthLives.of(he.getServer()).ran(quarry, StrangerSpawner.night((ServerLevel) he.level()));
    }

    private void startle() {
        if (he.seat() == StrangerEntity.SEATED) he.debugSeat(StrangerEntity.STARTLED, false);
        he.playSound(ModSounds.CLOTH_RUSTLE.get(), 0.9f, 0.8f);
        noticed();
        inSight = followed = age;
        phase(Phase.RUN);
    }

    /** For the tests, whose ticks fly by while a city is still being drawn up: his patience only begins now. */
    public void debugPatience() {
        age = phaseAge = 0;
    }

    /** Whatever takes him away: the labyrinth he had ready is there for the next time, unless somebody is in it. */
    void over() {
        // the mist in the alley is still there for whoever comes after him, unless nobody saw him go in
        if (mist != null) mist.lasts(ran ? Mists.Alley.STAYS : 0);
        else LabyrinthLives.of(he.getServer()).release(ready);
    }

    /** Whom he leads: her he came for, or, once she is over there, gone, or has let him go, the nearest who still follows him. */
    private ServerPlayer leads(ServerLevel level) {
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(lead), other = null;
        if (!there(level, p)) p = null;
        for (ServerPlayer one : level.players()) if (one != p && there(level, one) && !Mists.of(one).spent() && age - of(one).followed < 5 && (other == null || he.distanceTo(one) < he.distanceTo(other))) other = one;
        if (other != null && (p == null || Mists.of(p).spent() || age - of(p).followed > (he.runPhase() == Phase.WAIT ? 5 : LETS_GO) || he.distanceTo(p) > 50 && he.distanceTo(other) < 50)) p = other;
        // held up for a moment, but still in the mist
        if (p == null) for (ServerPlayer one : level.players()) if (there(level, one) && Mists.thick(one) > 0 && (p == null || he.distanceTo(one) < he.distanceTo(p))) p = one;
        if (p != null) lead = p.getUUID();
        return p;
    }

    private After of(ServerPlayer p) {
        return after.computeIfAbsent(p.getUUID(), k -> new After());
    }

    /** The others who run after him just now, besides {@code lead}: to them he keeps his distance too. */
    private List<ServerPlayer> others(ServerLevel level, ServerPlayer lead) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer one : level.players()) if (one != lead && there(level, one) && age - of(one).followed < 20) out.add(one);
        return out;
    }

    /** Who has seen him: nobody else can be after him, whichever way they go. */
    private void watched(ServerLevel level) {
        for (ServerPlayer one : level.players()) {
            if (!there(level, one) || one.distanceToSqr(he) > 48 * 48 || of(one).seen >= KNOWN) continue;
            Vec3 eyes = one.getEyePosition();
            if (one.getViewVector(1).dot(he.getEyePosition().subtract(eyes).normalize()) > 0.6 && clear(level, one, eyes, he.getEyePosition())) of(one).seen++;
        }
    }

    /** Whether one of them is so near, or comes on so fast, that she would have him in a moment. */
    private boolean caught(ServerPlayer p, double room) {
        return he.distanceTo(p) < room + Math.max(0, Mists.of(p).pace() - speed) * 10;
    }

    private static boolean there(ServerLevel level, ServerPlayer p) {
        return p != null && p.isAlive() && !p.isSpectator() && p.serverLevel() == level;
    }

    void tick() {
        ServerLevel level = (ServerLevel) he.level();
        if (age % 20 == 0) LabyrinthLives.hold(level, he.blockPosition(), 4);
        age++;
        phaseAge++;
        if (age % LOOKS == 0 && he.runPhase() != Phase.SLIP) watched(level);
        ServerPlayer p = leads(level);
        if (ran && !leaves && LabyrinthLives.allowed()) for (ServerPlayer one : level.players()) if (there(level, one) && follows(one)) {
            if (alley == null) Mists.follows(one, ready);
            followed = of(one).followed = age;
        }
        if (he.runPhase() == Phase.SLIP) {
            if (phaseAge == 1 && p != null) {
                // he comes out of it ahead of her, but if she has turned her back on him not before her on her way home
                course = Mists.of(p).way().normalize();
                if (Mists.of(p).pace() < Mists.WALKS || course.dot(away(he, p)) < 0) course = away(he, p);
            }
            slipping(level, p);
            return;
        }
        if (age > LONGEST || !LabyrinthLives.allowed() || p == null || Mists.of(p).spent()) {
            vanish(level);
            return;
        }
        double off = he.distanceTo(p);
        if (alley != null) for (ServerPlayer one : level.players()) if (one == p || of(one).seen >= KNOWN) Mists.awaits(one, ready, alley.axis());
        if (alley == null && age % 20 == 0 && Mists.thick(p) == 0 && ready.planned()) ready.prepare(away(he, p), p);
        switch (he.runPhase()) {
            case LOOK, MEET -> look(level, p, off);
            case RUN -> run(level, p, off);
            case WAIT -> waits(level, p, off);
            default -> { }
        }
    }

    /** Whether somebody runs after him: towards him or along the way he took; in the thick of it, where nothing is seen, it is enough not to turn back. */
    private boolean follows(ServerPlayer p) {
        if (p.distanceToSqr(he) > 60 * 60 || of(p).seen < KNOWN) return false;
        Mists.Mist m = Mists.of(p);
        if (m.pace() < Mists.WALKS) return false;
        // somebody who only goes the same way, on the road or below it, is not after him
        if (!p.getUUID().equals(quarry) && (Math.abs(p.getY() - he.getY()) > 8 || m.thick() < 0.5f && m.pace() < RUNS)) return false;
        Vec3 way = m.way().normalize(), at = p.position();
        // he is not to be seen: she runs on where she lost him
        if (he.runPhase() == Phase.SLIP) return way.dot(course) > 0.3;
        double on = way.dot(he.position().subtract(at).multiply(1, 0, 1).normalize());
        if (on > (m.thick() > 0.5f ? -0.3 : 0.4)) return true;
        // the way he took, from where she is on it
        Vec3 near = null, next = null;
        int after = 0;
        for (Vec3 v : trail) {
            if (near == null || v.distanceToSqr(at) < near.distanceToSqr(at)) {
                near = next = v;
                after = 0;
            } else if (++after <= 3) next = v;
        }
        return near != null && near.closerThan(at, 7) && way.dot(next.subtract(at).multiply(1, 0, 1).normalize()) > 0.3;
    }

    private void look(ServerLevel level, ServerPlayer p, double off) {
        // one who sat there all along is not startled by a look from afar
        boolean sat = he.seat() == StrangerEntity.SEATED;
        turnTo(p.getEyePosition(), sat);
        if (off > 72) {
            vanish(level);
            return;
        }
        // the way in has to lead somewhere before he goes
        if (alley != null && !ready.planned() && phaseAge < PATIENCE) return;
        boolean clear = off < 48 && clear(level, p, p.getEyePosition(), he.getEyePosition());
        if (clear && off < (sat ? 4 : 8)) {
            startle();
            return;
        }
        if (he.runPhase() == Phase.MEET) {
            if (phaseAge > HOLDS) startle();
            return;
        }
        boolean sees = clear && p.getViewVector(1).dot(he.getEyePosition().subtract(p.getEyePosition()).normalize()) > 0.965;
        seen = sees ? seen + 1 : Math.max(0, seen - 1);
        if (sat ? clear && off < 9 : seen > 5) {
            noticed();
            phase(Phase.MEET);
        } else if (phaseAge > (sat ? 12000 : PATIENCE)) vanish(level);
        else if (!sat) {
            // a sound from where he stands, now and then: whoever turns round to it finds him there
            if (phaseAge % 170 == 50) {
                he.playSound(he.getBlockStateOn().getSoundType().getStepSound(), 1.2f, 0.8f);
                he.playSound(ModSounds.CLOTH_RUSTLE.get(), 1.6f, 0.8f);
            }
            if (alley == null && phaseAge > 300 && phaseAge % 50 == 30 && phaseAge > 270 * (1 + tried)) nearer(level, p);
        }
    }

    private void run(ServerLevel level, ServerPlayer p, double off) {
        ran = true;
        if (he.atStall()) {
            phaseAge = 0;
            return;
        }
        var nav = he.getNavigation();
        Mists.Mist mist = Mists.of(p);
        double hers = mist.pace();
        // when he starts he has not got far yet; faster than legs go: before she is there, there is only mist where he was
        double room = !slipped && !waited && phaseAge < 30 ? 3.5 : NEAREST;
        List<ServerPlayer> others = others(level, p);
        if (caught(p, room) || others.stream().anyMatch(o -> caught(o, room))) {
            slip(false);
            return;
        }
        if (phaseAge <= CROUCH) return;
        if (alley != null && alley.in(he.position()) > SWALLOWED) {
            // gone in the mist: nobody sees where
            WitchsAtelier.LOGGER.debug("The Stranger is gone into the mist of the alley after {} ticks", phaseAge);
            he.discard();
            return;
        }
        boolean thick = mist.thick() > 0.45f;
        if (to == null || nav.isDone() || nav.getPath() == null || he.position().distanceTo(to) < 4 && age % 4 == 0) {
            Vec3 on = thick && hers > Mists.WALKS ? mist.way().normalize() : he.getDeltaMovement().horizontalDistance() > 0.05 ? he.getDeltaMovement().multiply(1, 0, 1).normalize() : away(he, p);
            Path path = alley != null ? nav.createPath(BlockPos.containing(alley.at(SWALLOWED + 0.12)), 0) : next != null ? next : flee(level, he, p, others, on, thick);
            next = null;
            if (path == null && alley == null) path = flee(level, he, p, others, away(he, p), false);
            if (path != null) {
                to = Vec3.atBottomCenterOf(path.getTarget());
                nav.moveTo(path, 1);
            } else if (nav.isDone()) {
                // nowhere to run
                slip(false);
                return;
            }
        }
        if (trail.isEmpty() || trail.peekLast().distanceTo(he.position()) > 1.5) {
            trail.addLast(he.position());
            if (trail.size() > 40) trail.removeFirst();
        }
        if (age % 3 == 0 && clear(level, he, he.getEyePosition(), p.getEyePosition())) {
            inSight = age;
            // not the last place, at the very edge, but one a few steps before it, where he is seen well
            if (sightNext == null || he.position().distanceTo(sightNext) > 1.6) {
                sightAt = sightNext;
                sightNext = he.position();
            }
        }
        boolean sight = age - inSight < 4;
        // as fast as she is, and a little more or less until he is as far ahead as he likes to be
        double want = Mth.clamp(hers + (AHEAD - off) * 0.025, 0.12, LEGS), near = off;
        for (ServerPlayer o : others) {
            near = Math.min(near, he.distanceTo(o));
            want = Mth.clamp(Mists.of(o).pace() + (AHEAD - he.distanceTo(o)) * 0.025, want, LEGS);
        }
        // behind a corner he dawdles until she is round it too, unless she comes on at a run
        if (near > AHEAD && age - inSight > 10) want = Math.min(want, 0.14);
        speed += (want - speed) * 0.2;
        // a mob's stride grows with the square of what it is told
        nav.setSpeedModifier(Math.sqrt(speed * 0.454) / he.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED));
        // a look back: soon after he is off, before a corner, and now and then; over the one shoulder until it is done
        if (he.over() != 0) {
            if (age > lookTill) {
                he.over(0);
                looked = age;
            }
        } else if (sight && (phaseAge == CROUCH + 9 || age - looked > 60 || age - looked > 26 && corner(nav.getPath()))) lookBack(p, off > 12 ? 24 : 17);
        if (near > 64) {
            vanish(level);
            return;
        }
        if ((hers < Mists.WALKS || age - followed > 40) && others.isEmpty() && (off > 24 || off > 15 && phaseAge > 40 && age - inSight > 20)) {
            nav.stop();
            phase(Phase.WAIT);
            return;
        }
        stuck();
    }

    /** A wisp of mist closes about him. {@code goes} for good, or he is seen again further on. */
    private void slip(boolean goes) {
        WitchsAtelier.LOGGER.debug("The Stranger slips from {} after {} ticks, at {}, still for {}", he.runPhase(), phaseAge, he.position(), still);
        leaves = goes || alley != null;
        slipped = true;
        next = null;
        to = null;
        phase(Phase.SLIP);
    }

    private void slipping(ServerLevel level, ServerPlayer p) {
        if (phaseAge < HIDDEN + 2) return;
        he.getNavigation().stop();
        // only his weight is left him: a mob that does not press on the ground finds no way
        he.setDeltaMovement(0, Math.min(he.getDeltaMovement().y, -0.08), 0);
        if (leaves || p == null || phaseAge > OUT + 120) {
            if (!leaves) WitchsAtelier.LOGGER.debug("The Stranger found no place to be seen at again near {}; the ground sixteen off lives: {}", p == null ? null : p.position(), p == null ? null : Direction.Plane.HORIZONTAL.stream().map(d -> level.isPositionEntityTicking(p.blockPosition().relative(d, 16))).toList());
            he.discard();
            return;
        }
        if (to != null && phaseAge < OUT) return;
        if (phaseAge >= OUT && to != null) {
            phase(Phase.RUN);
            phaseAge = CROUCH + 10;
            to = null;
            still = 0;
            inSight = followed = age;
            return;
        }
        if (phaseAge % 3 == 0) to = further(level, p);
        // time for her client to have him there before he is seen again
        if (to != null) phaseAge = Math.min(phaseAge, OUT - 6);
    }

    /** Sets him down ahead of her, further off the faster she comes, and out of her sight if there is such a place; null if there is none. */
    private Vec3 further(ServerLevel level, ServerPlayer p) {
        Mists.Mist m = Mists.of(p);
        double hers = m.pace(), most = Math.min(46, 15 + hers * 26);
        // where there is no place so far off, or none is loaded yet, a nearer one has to do
        double far = Mth.lerp(Math.min(1, (phaseAge - HIDDEN) / 50.0), most, 12 + hers * 14);
        Vec3 on = course, was = he.position();
        List<BlockPos> found = new ArrayList<>();
        List<ServerPlayer> others = others(level, p);
        for (int i = 0; i < 120 && found.size() < 14; i++) {
            double a = Math.atan2(on.z, on.x) + (level.random.nextDouble() - 0.5) * (i < 60 ? 1.1 : 2.2), d = far * (0.85 + 0.35 * level.random.nextDouble());
            BlockPos at = ground(level, Mth.floor(p.getX() + Math.cos(a) * d), p.getBlockY(), Mth.floor(p.getZ() + Math.sin(a) * d));
            if (at != null && Math.abs(at.getY() - p.getY()) <= 9 && others.stream().noneMatch(o -> at.closerToCenterThan(o.position(), 11))) found.add(at);
        }
        // best where she does not see him come, but does a few steps on
        Vec3 eye = p.getEyePosition(), ahead = level.clip(new ClipContext(eye, eye.add(on.scale(9)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation().subtract(on.scale(0.4));
        Map<BlockPos, Integer> worse = new HashMap<>();
        for (BlockPos at : found) {
            Vec3 there = Vec3.atBottomCenterOf(at).add(0, 1.4, 0);
            worse.put(at, clear(level, p, eye, there) ? 2 : clear(level, p, ahead, there) ? 0 : 1);
        }
        found.sort(Comparator.comparingInt(worse::get));
        for (int i = 0; i < Math.min(6, found.size()); i++) {
            Vec3 feet = Vec3.atBottomCenterOf(found.get(i));
            he.moveTo(feet.x, feet.y, feet.z, he.getYRot(), 0);
            he.setOnGround(true);
            next = flee(level, he, p, others, on, false);
            if (next == null) continue;
            float yaw = (float) (Mth.atan2(on.z, on.x) * Mth.RAD_TO_DEG) - 90;
            he.setYRot(yaw);
            he.setYBodyRot(yaw);
            he.setYHeadRot(yaw);
            trail.clear();
            last = feet;
            sightAt = sightNext = null;
            speed = Mth.clamp(hers, 0.25, LEGS);
            return feet;
        }
        he.moveTo(was.x, was.y, was.z, he.getYRot(), 0);
        return null;
    }

    /** Looks back over the shoulder she is nearer to. */
    private void lookBack(ServerPlayer p, int ticks) {
        float to = (float) (Mth.atan2(p.getZ() - he.getZ(), p.getX() - he.getX()) * Mth.RAD_TO_DEG) - 90;
        he.over(Mth.wrapDegrees(to - he.yBodyRot) >= 0 ? 1 : -1);
        lookTill = age + ticks;
    }

    /** Whether his way turns sharply a few steps on. */
    private static boolean corner(Path path) {
        if (path == null) return false;
        int at = path.getNextNodeIndex();
        return at + 7 < path.getNodeCount() && at > 0 && along(path, at - 1, at + 2).dot(along(path, at + 4, at + 7)) < 0.6;
    }

    /** Walled in or held: he does not break out, he is gone, and seen again elsewhere if there is a way for him. */
    private void stuck() {
        if (he.position().distanceTo(last) > 0.6) {
            last = he.position();
            still = 0;
        } else if (++still > 25) slip(false);
    }

    /** She has fallen behind: he goes back to where she could see him last, and stands there and beckons. */
    private void waits(ServerLevel level, ServerPlayer p, double off) {
        if (off > 56 || phaseAge > WAITS) {
            vanish(level);
            return;
        }
        List<ServerPlayer> others = others(level, p);
        if (others.stream().anyMatch(o -> caught(o, NEAREST))) {
            slip(false);
            return;
        }
        boolean sees = clear(level, he, he.getEyePosition(), p.getEyePosition());
        var nav = he.getNavigation();
        if (phaseAge > 12 && (off < 12 || sees && off < 17 || others.stream().anyMatch(o -> he.distanceTo(o) < 17))) {
            still = 0;
            inSight = followed = age;
            waited = true;
            nav.stop();
            to = null;
            phase(Phase.RUN);
        } else if (!sees && sightAt == null && phaseAge % 10 == 5) {
            // she has not found him again since the mist closed about him: he comes out to where she can
            sightAt = shows(level, p, off);
        } else if (!sees && sightAt != null && phaseAge > 24 && he.position().distanceTo(sightAt) > 0.8) {
            if (nav.isDone()) nav.moveTo(sightAt.x, sightAt.y, sightAt.z, 1);
            nav.setSpeedModifier(Math.sqrt(0.12 * 0.454) / he.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED));
        } else {
            nav.stop();
            turnTo(p.getEyePosition(), false);
        }
    }

    /** A place on his side of her, not too near, that she sees and he can walk to, or null. */
    private Vec3 shows(ServerLevel level, ServerPlayer p, double off) {
        Vec3 on = away(he, p);
        for (int i = 0; i < 30; i++) {
            double a = Math.atan2(on.z, on.x) + (level.random.nextDouble() - 0.5) * 2, d = 13 + level.random.nextDouble() * Math.max(4, Math.min(24, off) - 13);
            BlockPos at = ground(level, Mth.floor(p.getX() + Math.cos(a) * d), p.getBlockY(), Mth.floor(p.getZ() + Math.sin(a) * d));
            if (at == null || !clear(level, p, p.getEyePosition(), Vec3.atBottomCenterOf(at).add(0, 1.4, 0))) continue;
            Path path = he.getNavigation().createPath(at, 0);
            return path != null && path.canReach() && !past(path, he, p, others(level, p)) ? Vec3.atBottomCenterOf(at) : null;
        }
        return null;
    }

    /** He is not there any more: at once if nobody sees it, else in a wisp of mist. */
    private void vanish(ServerLevel level) {
        WitchsAtelier.LOGGER.debug("The Stranger is gone from {} after {} ticks of it, at {}, sight lost {} ago, still for {}", he.runPhase(), phaseAge, he.position(), age - inSight, still);
        he.getNavigation().stop();
        if (StrangerSpawner.unseen(level, he.position(), level.players())) {
            he.discard();
            return;
        }
        slip(true);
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
