package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.registry.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The Stranger: a still of three standing side by side, front, side and back ({@code stranger_views}), a close look at
 * the head ({@code stranger_close}), and films of a walk with a stop and a run ({@code film_stranger_walk}), standing
 * idle long enough for the tilt of the cone ({@code _idle}), the giving of the book ({@code _gift}), a hurt and the
 * flight from it ({@code _hurt}), a death ({@code _death}) and the leaving ({@code _vanish}). The films drive a Stranger that lives only on the client, so every step is exact.
 */
final class StrangerShots {
    private StrangerShots() {}

    private static final BlockPos B = VisualCheck.BASE;
    private static final double GROUND = B.getY() + 1;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("stranger_") || s.name().startsWith("film_stranger_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        out.add(new VisualCheck.Shot("stranger_views", 40, StrangerShots::views, new Vec3(0.5, GROUND + 1.25, 5.6), 180, 5, false));
        out.add(new VisualCheck.Shot("stranger_close", 40, StrangerShots::close, new Vec3(0.5, GROUND + 1.55, 2.9), 180, 2, false));
        out.add(film("walk", new Vec3(-2.4, GROUND + 1.2, 5.4), 180, 3, 200, StrangerShots::walk));
        out.add(film("idle", new Vec3(1.9, GROUND + 1.3, 3.4), 152, 4, 280, StrangerShots::idle));
        out.add(film("gift", new Vec3(1.9, GROUND + 1.3, 3.4), 152, 4, 90, StrangerShots::gift));
        out.add(film("hurt", new Vec3(-3.0, GROUND + 1.2, 5.0), 180, 3, 110, StrangerShots::hurt));
        out.add(film("death", new Vec3(2.9, GROUND + 1.6, 4.4), 140, 12, 60, StrangerShots::death));
        out.add(film("vanish", new Vec3(1.9, GROUND + 1.3, 3.4), 152, 4, 70, StrangerShots::vanish));
        return out;
    }

    private static VisualCheck.Shot film(String name, Vec3 eye, float yaw, float pitch, int ticks, Script script) {
        return new VisualCheck.Shot("film_stranger_" + name, 20, StrangerShots::ground, eye, yaw, pitch, false, ticks,
                (l, t) -> drive(t, script));
    }

    private static void ground(ServerLevel l) {
        VisualCheck.clear(l, B, 20);
        // and anything left standing further out, which would show on the skyline
        for (int x = -48; x <= 48; x++) for (int z = -48; z <= 48; z++) for (int y = 1; y <= 30; y++) {
            BlockPos q = B.offset(x, y, z);
            if (!l.getBlockState(q).isAir()) l.setBlock(q, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        }
        VisualCheck.platform(l, B, 12);
        l.setDayTime(6000);
        l.setWeatherParameters(12000, 0, false, false);
        var p = VisualCheck.player(l.getServer());
        if (p != null) p.getInventory().clearContent();
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            gone(mc);
            mc.options.fov().set(50);
        });
    }

    private static void standing(ServerLevel l, double x, double z, float yaw) {
        var s = ModEntities.STRANGER.get().create(l);
        if (s == null) return;
        s.moveTo(x, GROUND, z, yaw, 0);
        s.finalizeSpawn(l, l.getCurrentDifficultyAt(BlockPos.containing(x, GROUND, z)), MobSpawnType.COMMAND, null);
        s.setNoAi(true);
        s.setYRot(yaw);
        s.setYHeadRot(yaw);
        s.setYBodyRot(yaw);
        s.setDespawnDelay(0);
        s.setPersistenceRequired();
        l.addFreshEntity(s);
    }

    /** Front, side and back, side by side. */
    private static void views(ServerLevel l) {
        ground(l);
        standing(l, -1.3, 0.5, 0);
        standing(l, 0.5, 0.5, -90);
        standing(l, 2.3, 0.5, 180);
    }

    private static void close(ServerLevel l) {
        ground(l);
        standing(l, 0.5, 0.5, -20);
    }

    // ------------------------------------------------------------------------------------------------- the films

    /** Where the Stranger is on one tick, which way it faces, and what happens to it this tick. */
    private record Beat(double x, double z, float yaw, int event) {
        static final int NONE = 0, GIFT = 1, HURT = 2, DIE = 3, VANISH = 4, REMOVE = 5;
    }

    private interface Script {
        Beat at(int t, Beat last);
    }

    private static StrangerEntity actor;
    private static Beat beat;

    private static float turn(int t, int from, int to, float a, float b) {
        if (t <= from) return a;
        if (t >= to) return b;
        float u = (t - from) / (float) (to - from);
        u = u * u * (3 - 2 * u);
        return a + (b - a) * u;
    }

    /** Seen side-on: it stands, walks right, stops, turns to the camera, turns away and runs back, stops short and looks round. */
    private static Beat walk(int t, Beat b) {
        if (t == 1) return new Beat(-4.4, 0.5, -90, Beat.NONE);
        double x = b.x;
        if (t >= 15 && t < 55) x += 0.1 * Math.min(1, (t - 15) / 6.0) * Math.min(1, (55 - t) / 4.0);
        if (t >= 118 && t < 142) x -= 0.26 * Math.min(1, (t - 118) / 4.0);
        float yaw = t < 80 ? -90 : t < 110 ? turn(t, 80, 90, -90, 0) : t < 150 ? turn(t, 110, 118, 0, 90) : turn(t, 150, 162, 90, 0);
        return new Beat(x, b.z, yaw, Beat.NONE);
    }

    /** Faces the camera and stands. */
    private static Beat idle(int t, Beat b) {
        if (t == 1) return new Beat(0.5, 0.5, -30, Beat.NONE);
        return b;
    }

    /** Faces the camera and gives the book. */
    private static Beat gift(int t, Beat b) {
        if (t == 1) return new Beat(0.5, 0.5, -30, Beat.NONE);
        return new Beat(b.x, b.z, -30, t == 14 ? Beat.GIFT : Beat.NONE);
    }

    /** Faces the camera, is hurt, turns and runs, stops, looks back, is hurt again where it stands. */
    private static Beat hurt(int t, Beat b) {
        if (t == 1) return new Beat(-0.6, 0.5, 0, Beat.NONE);
        double x = b.x, z = b.z;
        if (t >= 30 && t < 56) { x -= 0.2 * Math.min(1, (t - 30) / 4.0); z -= 0.08 * Math.min(1, (t - 30) / 4.0); }
        float yaw = t < 22 ? 0 : t < 60 ? turn(t, 22, 30, 0, 68) : turn(t, 60, 70, 68, 10);
        return new Beat(x, z, yaw, t == 12 || t == 85 ? Beat.HURT : Beat.NONE);
    }

    private static Beat death(int t, Beat b) {
        if (t == 1) return new Beat(0.5, 0.5, -30, Beat.NONE);
        return new Beat(b.x, b.z, -30, t == 10 ? Beat.DIE : Beat.NONE);
    }

    private static Beat vanish(int t, Beat b) {
        if (t == 1) return new Beat(0.5, 0.5, -30, Beat.NONE);
        return new Beat(b.x, b.z, -30, t == 12 ? Beat.VANISH : t == 12 + StrangerEntity.VANISH_TICKS ? Beat.REMOVE : Beat.NONE);
    }

    private static void gone(Minecraft mc) {
        if (actor != null && mc.level != null) mc.level.removeEntity(actor.getId(), Entity.RemovalReason.DISCARDED);
        actor = null;
    }

    private static void drive(int t, Script script) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.level == null) return;
            if (t == 1) {
                gone(mc);
                beat = script.at(1, null);
                actor = ModEntities.STRANGER.get().create(mc.level);
                if (actor == null) return;
                actor.setId(Integer.MAX_VALUE - 140);
                actor.moveTo(beat.x, GROUND, beat.z, beat.yaw, 0);
                actor.xo = beat.x; actor.yo = GROUND; actor.zo = beat.z;
                actor.setYHeadRot(beat.yaw); actor.yHeadRotO = beat.yaw; actor.yBodyRot = beat.yaw; actor.yBodyRotO = beat.yaw;
                actor.setOnGround(true);
                mc.level.addEntity(actor);
                return;
            }
            if (actor == null) return;
            beat = script.at(t, beat);
            switch (beat.event) {
                case Beat.GIFT -> actor.handleEntityEvent(StrangerEntity.GIFT_EVENT);
                case Beat.VANISH -> actor.handleEntityEvent(StrangerEntity.VANISH_EVENT);
                case Beat.HURT -> { actor.hurtDuration = 10; actor.hurtTime = 10; }
                case Beat.DIE -> { actor.hurtDuration = 10; actor.hurtTime = 10; actor.setHealth(0); }
                case Beat.REMOVE -> { gone(mc); return; }
                default -> {}
            }
            actor.lerpTo(beat.x, GROUND, beat.z, beat.yaw, 0, 1);
            actor.lerpHeadTo(beat.yaw, 1);
            actor.yBodyRot = beat.yaw;
            actor.setOnGround(true);
        });
    }
}
