package com.fimkov.witchsatelier.entity;

import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import com.fimkov.witchsatelier.registry.ModSounds;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Shoulder first through what stands between it and someone: it sets itself for a moment, then goes straight on until it is
 * through, held up by every wall it brings down. Its line is fixed when it sets out. Nothing under its feet gives way, and
 * nothing is begun that it could not finish.
 */
final class DragonBarge {
    /** Blocks that give way in one tick, and in one go of it at the most. */
    static final int EACH = 12, WHOLE = 210;
    private static final int LONGEST = 110, FARTHEST = 24, TALL = 7;

    private final LabyrinthDragonEntity dragon;
    /** 0 while there is none, 1 while it sets itself, 2 on its way. */
    private int stage;
    private Vec3 dir = Vec3.ZERO, from = Vec3.ZERO;
    private double end, speed, fall;
    private int t;
    /** Blocks this one has broken, and the most in one tick of any. */
    int broke, most;

    DragonBarge(LabyrinthDragonEntity dragon) {
        this.dragon = dragon;
    }

    boolean active() {
        return stage > 0;
    }

    /** Sets itself to go through to there, if something stands in between that it can bring down. */
    boolean begin(Vec3 to) {
        ServerLevel level = (ServerLevel) dragon.level();
        if (active() || !dragon.onGround() || dragon.isInWater() || !DragonBreak.allowed(level, dragon)) return false;
        Vec3 pos = dragon.position(), on = to.subtract(pos).multiply(1, 0, 1);
        double far = on.length();
        if (far < 3 || far > FARTHEST + 6) return false;
        Vec3 way = on.scale(1 / far);
        LongOpenHashSet seen = new LongOpenHashSet();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int feet = Mth.floor(pos.y + 0.05), walls = 0, last = -1, blocks = 0;
        for (int k = 0; k <= Math.min(FARTHEST, Mth.ceil(far) + 3); k++) {
            // past them only as far as the wall it stands in
            if (k > far && (last < 0 || k > last + 3)) break;
            Vec3 at = pos.add(way.scale(k));
            int found = 0;
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = 0; y < TALL; y++) {
                p.set(Mth.floor(at.x) + x, feet + y, Mth.floor(at.z) + z);
                if (!seen.add(p.asLong())) continue;
                if (!level.isLoaded(p)) return false;
                BlockState s = level.getBlockState(p);
                if (s.getCollisionShape(level, p).isEmpty()) continue;
                if (!DragonBreak.yields(level, p, dragon, false)) return false;
                found++;
            }
            if (found > 0) { last = k; walls++; blocks += found; }
            boolean held = false;
            for (int y = -1; y >= -4 && !held; y--) held = !level.getBlockState(p.set(Mth.floor(at.x), feet + y, Mth.floor(at.z))).getCollisionShape(level, p).isEmpty();
            if (!held || blocks > WHOLE) return false;
        }
        if (blocks < 4 || walls == 0) return false;
        dir = way;
        end = Math.max(far - 3, last + 3.5);
        stage = 1;
        t = broke = 0;
        speed = fall = 0;
        dragon.gaze(null);
        // the shoulder on the side it leads with
        dragon.act(Act.BRACE, dragon.getRandom().nextBoolean());
        dragon.voice.say(DragonVoice.Call.GROWL, 1);
        return true;
    }

    void tick() {
        if (dragon.isDeadOrDying() || dragon.stiff() || dragon.asleep() || dragon.act() == Act.STAGGER || dragon.act() == Act.WAKE) { stage = 0; return; }
        Vec3 pos = dragon.position();
        double off = dragon.way.turn(pos.add(dir.scale(10)), 6);
        if (stage == 1) {
            move(0);
            if (dragon.act() == Act.BRACE) return;
            if (dragon.act() != Act.NONE || off > 14) { stage = 0; dragon.act(Act.NONE); return; }
            stage = 2;
            from = pos;
            dragon.act(Act.BARGE, dragon.left());
        }
        t++;
        double gone = pos.subtract(from).dot(dir);
        if (gone >= end || t > LONGEST || !DragonBreak.allowed((ServerLevel) dragon.level(), dragon)) { done(); return; }
        int left = shove((ServerLevel) dragon.level(), pos);
        if (left < 0) { done(); return; }
        dragon.mind.blows.trample(dir);
        move(speed);
        if (!dragon.onGround() && fall < -0.8) done();
    }

    /** Breaks what is right before it, nearest first; how much of that still stands, or -1 when some of it will not give. */
    private int shove(ServerLevel level, Vec3 pos) {
        Vec3 at = pos.add(dir.scale(1.1));
        List<BlockPos> found = new ArrayList<>();
        int feet = Mth.ceil(pos.y - 0.05);
        for (BlockPos p : BlockPos.betweenClosed(Mth.floor(at.x - 2.4), feet, Mth.floor(at.z - 2.4), Mth.floor(at.x + 2.4), feet + TALL - 1, Mth.floor(at.z + 2.4))) {
            if (level.getBlockState(p).getCollisionShape(level, p).isEmpty()) continue;
            if (!DragonBreak.may(level, p, dragon, false)) return -1;
            found.add(p.immutable());
        }
        if (found.isEmpty()) {
            speed = Math.min(speed + 0.035, 0.44 * dragon.way.slowed());
            return 0;
        }
        Vec3 chest = pos.add(dir.scale(2.2)).add(0, 2.6, 0);
        found.sort(Comparator.comparingDouble(p -> p.distToCenterSqr(chest)));
        List<BlockPos> gone = List.copyOf(found.subList(0, Math.min(EACH, found.size())));
        if (broke == 0) dragon.sound(ModSounds.DRAGON_STEP, 3, 0.5f);
        broke += gone.size();
        most = Math.max(most, gone.size());
        DragonBreak.gone(level, dragon, gone, chest, dir.scale(0.32).add(0, 0.05, 0));
        int left = found.size() - gone.size();
        // the wall takes the run out of it, and until all of it is down it stands and pushes
        speed = left > 0 ? 0.02 : Math.max(0.12, speed * 0.8);
        return left;
    }

    private void move(double by) {
        fall = dragon.onGround() ? -0.08 : Math.max(-1, fall - 0.08);
        dragon.setDeltaMovement(dir.x * by, fall, dir.z * by);
        dragon.move(MoverType.SELF, dragon.getDeltaMovement());
    }

    private void done() {
        stage = 0;
        if (dragon.act() == Act.BARGE) dragon.act(Act.NONE);
        dragon.way.freed();
    }
}
