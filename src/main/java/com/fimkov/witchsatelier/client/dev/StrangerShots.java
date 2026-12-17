package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The Stranger and its stall. Stills: three standing side by side, front, side and back ({@code stranger_views}), a
 * close look at the head ({@code stranger_close}), the stall from the front and the side ({@code stranger_stall},
 * {@code stranger_stall_side}), and the capped pen held, with its icon in the hotbar ({@code stranger_pen_held}).
 * Films: the whole scene from the visitor's eye and from the side ({@code film_stranger_scene_eye}, {@code _scene_side}),
 * the book fetched and handed over close up ({@code _offer}), a book not taken put back ({@code _return}), sitting
 * down ({@code _sit}), seated idle ({@code _idle}), a walk ({@code _walk}), hurt at the stall ({@code _hurt}), a death
 * ({@code _death}), getting up and leaving ({@code _leave}), and the vial pulled off the pen in first and third person
 * ({@code _detach_1p}, {@code _detach_3p}). The Stranger films drive one that lives only on the client, with a stand-in
 * visitor where one is needed, so every step is exact; the pen films use the real item through the use key.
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
        out.add(new VisualCheck.Shot("stranger_stall", 50, StrangerShots::stall, new Vec3(2.0, GROUND + 1.5, 4.6), 160, 17, false));
        out.add(new VisualCheck.Shot("stranger_stall_side", 50, StrangerShots::stall, new Vec3(4.6, GROUND + 1.3, 0.3), 92, 14, false));
        // seated, round about: straight in front, the other side and behind
        out.add(new VisualCheck.Shot("stranger_stall_front", 50, StrangerShots::stall, new Vec3(0.5, GROUND + 1.4, 4.4), 180, 15, false));
        out.add(new VisualCheck.Shot("stranger_stall_left", 50, StrangerShots::stall, new Vec3(-3.6, GROUND + 1.3, 0.3), -88, 14, false));
        out.add(new VisualCheck.Shot("stranger_stall_top", 50, StrangerShots::stall, new Vec3(0.5, GROUND + 4.2, 2.6), 180, 62, false));
        out.add(new VisualCheck.Shot("stranger_stall_back", 50, StrangerShots::stall, new Vec3(0.5, GROUND + 1.5, -3.6), 0, 18, false));
        out.add(new VisualCheck.Shot("stranger_pen_held", 40, StrangerShots::penKit, new Vec3(0.5, GROUND + 1.62, 6.5), 180, -5, true));

        out.add(film("scene_eye", new Vec3(0.5, GROUND + 1.62, 5.4), 180, 14, StrangerEntity.GIVE_AT + 70, StrangerShots::sceneEye));
        out.add(film("scene_side", new Vec3(5.4, GROUND + 1.25, 1.7), 90, 8, StrangerEntity.GIVE_AT + 70, StrangerShots::sceneSide));
        out.add(film("offer", new Vec3(1.9, GROUND + 1.0, 2.7), 145, 10, 110, StrangerShots::offer));
        out.add(film("return", new Vec3(1.9, GROUND + 1.0, 2.7), 145, 10, 100, StrangerShots::giveBack));
        out.add(film("sit", new Vec3(2.2, GROUND + 1.2, 3.4), 147, 6, 80, StrangerShots::sit));
        out.add(film("idle", new Vec3(1.7, GROUND + 1.1, 3.0), 150, 8, 280, StrangerShots::idle));
        out.add(film("walk", new Vec3(-2.4, GROUND + 1.2, 5.4), 180, 3, 200, StrangerShots::walk));
        out.add(film("hurt", new Vec3(-3.0, GROUND + 1.2, 5.0), 180, 3, 110, StrangerShots::hurt));
        out.add(film("death", new Vec3(2.9, GROUND + 1.6, 4.4), 140, 12, 60, StrangerShots::death));
        out.add(film("leave", new Vec3(2.2, GROUND + 1.2, 3.4), 147, 6, 110, StrangerShots::leave));

        out.add(new VisualCheck.Shot("film_stranger_detach_1p", 30, StrangerShots::penOnly, new Vec3(0.5, GROUND + 1.62, 6.5), 180, -8, true,
                70, (l, t) -> press(t)));
        out.add(new VisualCheck.Shot("film_stranger_detach_3p", 30, l -> {
            penOnly(l);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        }, new Vec3(0.5, GROUND + 1.62, 6.5), 0, 0, false, 70, (l, t) -> press(t)));
        return out;
    }

    private static VisualCheck.Shot film(String name, Vec3 eye, float yaw, float pitch, int ticks, Script script) {
        return new VisualCheck.Shot("film_stranger_" + name, 20, StrangerShots::ground, eye, yaw, pitch, false, ticks,
                (l, t) -> drive(t, script));
    }

    static void ground(ServerLevel l) {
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
        if (p != null) {
            p.getInventory().clearContent();
            // the stills' Stranger live on the server: the camera has had its book, so none starts a showing for it
            p.getPersistentData().putBoolean(StrangerEntity.GIFT_TAG, true);
        }
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            gone(mc);
            mc.options.fov().set(50);
        });
    }

    static StrangerEntity place(ServerLevel l, double x, double z, float yaw, boolean seated) {
        var s = ModEntities.STRANGER.get().create(l);
        if (s == null) return null;
        s.moveTo(x, GROUND, z, yaw, 0);
        s.finalizeSpawn(l, l.getCurrentDifficultyAt(BlockPos.containing(x, GROUND, z)), MobSpawnType.COMMAND, null);
        s.setNoAi(true);
        s.setYRot(yaw);
        s.setYHeadRot(yaw);
        s.setYBodyRot(yaw);
        s.setDespawnDelay(0);
        s.setPersistenceRequired();
        if (seated) s.sitAt(new Vec3(x, GROUND, z), yaw);
        else s.debugSeat(StrangerEntity.STANDING, true);
        l.addFreshEntity(s);
        return s;
    }

    /** Front, side and back, standing side by side. */
    private static void views(ServerLevel l) {
        ground(l);
        place(l, -1.3, 0.5, 0, false);
        place(l, 0.5, 0.5, -90, false);
        place(l, 2.3, 0.5, 180, false);
    }

    private static void close(ServerLevel l) {
        ground(l);
        place(l, 0.5, 0.5, -20, false);
    }

    private static void stall(ServerLevel l) {
        ground(l);
        place(l, 0.5, 0.5, 0, true);
    }

    /** The pen with its vial in the main hand, a plain pen and a bottle of ink beside it in the hotbar. */
    private static void penKit(ServerLevel l) {
        penOnly(l);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().setItem(1, new ItemStack(ModItems.INK_PEN.get()));
        p.getInventory().setItem(2, new ItemStack(ModItems.CONJURING_INK.get()));
    }

    private static void penOnly(ServerLevel l) {
        ground(l);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().selected = 0;
        p.getInventory().setItem(0, InkPenItem.withInkAttached());
    }

    /** Holds the use key from tick 12 until the vial is off and a little after: the real pull, as a player does it. */
    private static void press(int t) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.options.keyUse.setDown(t >= 12 && t < 12 + InkPenItem.DETACH_TICKS + 6));
    }

    // ------------------------------------------------------------------------------------------------- the films

    /**
     * Where the Stranger is on one tick, which way it and its head face, what happens to it this tick, and where the
     * stand-in visitor is (NaN for none).
     */
    record Beat(double x, double z, float yaw, float head, float pitch, int event, double vx, double vz, float vyaw) {
        static final int NONE = 0, GIFT = 1, HURT = 2, DIE = 3, VANISH = 4, REMOVE = 5, SHOW = 6, FETCH = 7, RETURN = 8,
                SIT = 9, STAND = 10, STARTLE = 11, SEATED = 12, STANDING = 13;

        Beat(double x, double z, float yaw, int event) {
            this(x, z, yaw, yaw, 0, event, Double.NaN, 0, 0);
        }

        Beat with(int e) {
            return new Beat(x, z, yaw, head, pitch, e, vx, vz, vyaw);
        }

        Beat look(float h, float p) {
            return new Beat(x, z, yaw, h, p, event, vx, vz, vyaw);
        }

        Beat visitor(double x2, double z2, float y2) {
            return new Beat(x, z, yaw, head, pitch, event, x2, z2, y2);
        }
    }

    interface Script {
        Beat at(int t, Beat last);
    }

    /** The gallery shots: the stand-in visitor is a witch in a hat. */
    static boolean dress;
    private static StrangerEntity actor;
    private static RemotePlayer visitor;
    private static Beat beat;

    private static float turn(int t, int from, int to, float a, float b) {
        if (t <= from) return a;
        if (t >= to) return b;
        float u = (t - from) / (float) (to - from);
        u = u * u * (3 - 2 * u);
        return a + (b - a) * u;
    }

    private static double glide(int t, int from, int to, double a, double b) {
        return turn(t, from, to, (float) a, (float) b);
    }

    /**
     * From the visitor's eyes: walking up to the stall, the scene takes over (StrangerShow directs the camera and the
     * steps): the call, the talk of magic, the lit stones, the book held out with the pen and handed over.
     */
    private static Beat sceneEye(int t, Beat b) {
        if (t == 1) return new Beat(0.5, 0.5, 0, Beat.SEATED);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            if (t < 30) mc.player.setDeltaMovement(0, 0, -0.055);
            if (actor != null && t == 2) actor.setShowTarget(mc.player);
        }
        int ev = t == 30 ? Beat.SHOW : t == 30 + StrangerEntity.GIVE_AT ? Beat.GIFT : Beat.NONE;
        return b.with(ev).look(0, -18);
    }

    /** From the side: a stand-in visitor walks up, steps onto the lit stones, and is handed the book and the pen. */
    static Beat sceneSide(int t, Beat b) {
        return standIn(t, b, 32, 6.5);
    }

    /** The tick the visitor clicks the Stranger in the alley films: the scene starts there, with nothing before. */
    static final int CLICK = 10;

    /**
     * In the showcase alley, seen from the side like the anime's shot of the two of them on the lit cobbles: the
     * visitor already stands before him and clicks; called a step nearer, then two small steps on the light.
     */
    static Beat sceneAlley(int t, Beat b) {
        double x0 = 1.62, z0 = 3.95;
        if (t == 1) return new Beat(0.5, 0.5, 0, Beat.SEATED).visitor(x0, z0, 180);
        int start = CLICK, p = start + StrangerEntity.PATH_AT;
        double u = t < p ? glide(t, start + 6, start + 26, 0, 0.62)
                : 0.62 + 0.13 * (glide(t, p + 18, p + 25, 0, 1) + glide(t, p + 34, p + 41, 0, 1));
        double x = x0 + (1.75 - x0) * u, z = z0 + (1.75 - z0) * u;
        float face = (float) Math.toDegrees(Math.atan2(-(0.5 - x), 0.5 - z));
        if (visitor != null && t == start - 1) visitor.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        Beat out = standIn(t, b, start, z0);
        float lookUp = (float) (-Math.toDegrees(Math.atan2(0.9, Math.hypot(x - 0.5, z - 0.5))));
        float toward = (float) Math.toDegrees(Math.atan2(-(x - 0.5), z - 0.5));
        return new Beat(out.x, out.z, out.yaw, toward, lookUp, out.event, x, z, face);
    }

    /**
     * From the visitor's eyes in the showcase alley: already standing before him, a click on him, and the scene
     * directs from there.
     */
    static Beat sceneAlleyEye(int t, Beat b) {
        if (t == 1) return new Beat(0.5, 0.5, 0, Beat.SEATED);
        var p = Minecraft.getInstance().player;
        if (p != null && actor != null && t == 2) actor.setShowTarget(p);
        if (p != null && t == CLICK - 1) p.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        int ev = t == CLICK ? Beat.SHOW : t == CLICK + StrangerEntity.GIVE_AT ? Beat.GIFT : Beat.NONE;
        return b.with(ev).look(0, -18);
    }

    private static Beat standIn(int t, Beat b, int start, double from) {
        if (t == 1) return new Beat(0.5, 0.5, 0, Beat.SEATED).visitor(0.5, from, 180);
        int p = start + StrangerEntity.PATH_AT;
        // walked in before the call, called nearer, then two small steps on the light
        double z = t < start ? glide(t, 2, start - 2, from, 3.4)
                : t < p ? glide(t, start + 10, start + 36, 3.4, 2.8)
                : 2.8 - 0.25 * (glide(t, p + 18, p + 25, 0, 1) + glide(t, p + 34, p + 41, 0, 1));
        if (actor != null && visitor != null && t == 2) actor.setShowTarget(visitor);
        if (visitor != null && t == p) com.fimkov.witchsatelier.client.GlowstonePath.begin(visitor);
        if (t == start + StrangerEntity.GIVE_AT) com.fimkov.witchsatelier.client.GlowstonePath.release();
        int ev = t == start ? Beat.SHOW : t == start + StrangerEntity.GIVE_AT ? Beat.GIFT : Beat.NONE;
        float lookUp = (float) (-Math.toDegrees(Math.atan2(1.0, z - 0.5)));
        return b.with(ev).look(0, lookUp).visitor(0.5, z, 180);
    }

    /** Close, at three quarters: the book fetched from the trunk (the magic seen already), held out, and taken. */
    static Beat offer(int t, Beat b) {
        if (t == 1) return new Beat(0.5, 0.5, 0, Beat.SEATED);
        return b.with(t == 10 ? Beat.FETCH : t == 70 ? Beat.GIFT : Beat.NONE).look(10, -12);
    }

    /** The same, but nobody takes it: it is put back in the trunk. */
    private static Beat giveBack(int t, Beat b) {
        if (t == 1) return new Beat(0.5, 0.5, 0, Beat.SEATED);
        return b.with(t == 10 ? Beat.FETCH : t == 60 ? Beat.RETURN : Beat.NONE).look(10, -12);
    }

    /** Standing at the stall, it sits down onto the cloak. */
    private static Beat sit(int t, Beat b) {
        if (t == 1) return new Beat(0.5, 0.5, 0, Beat.SEATED);
        if (t == 2) return b.with(Beat.STANDING);
        return b.with(t == 15 ? Beat.SIT : Beat.NONE);
    }

    /** Seated at the stall, long enough for the tilt of the cone. */
    private static Beat idle(int t, Beat b) {
        if (t == 1) return new Beat(0.5, 0.5, 0, Beat.SEATED);
        return b.with(Beat.NONE).look(18, 0);
    }

    /** Seen side-on: it stands, walks right, stops, turns to the camera, turns away and runs back, stops short and looks round. */
    private static Beat walk(int t, Beat b) {
        if (t == 1) return new Beat(-4.4, 0.5, -90, Beat.STANDING);
        double x = b.x;
        if (t >= 15 && t < 55) x += 0.1 * Math.min(1, (t - 15) / 6.0) * Math.min(1, (55 - t) / 4.0);
        if (t >= 118 && t < 142) x -= 0.26 * Math.min(1, (t - 118) / 4.0);
        float yaw = t < 80 ? -90 : t < 110 ? turn(t, 80, 90, -90, 0) : t < 150 ? turn(t, 110, 118, 0, 90) : turn(t, 150, 162, 90, 0);
        return new Beat(x, b.z, yaw, Beat.NONE);
    }

    /** Hurt at the stall: up at once, then it runs off, stops, looks back, and is hurt again where it stands. */
    private static Beat hurt(int t, Beat b) {
        if (t == 1) return new Beat(-0.6, 0.5, 0, Beat.SEATED);
        double x = b.x, z = b.z;
        if (t >= 30 && t < 56) { x -= 0.2 * Math.min(1, (t - 30) / 4.0); z -= 0.08 * Math.min(1, (t - 30) / 4.0); }
        float yaw = t < 22 ? 0 : t < 60 ? turn(t, 22, 30, 0, 68) : turn(t, 60, 70, 68, 10);
        int ev = t == 12 ? Beat.STARTLE : t == 85 ? Beat.HURT : Beat.NONE;
        return new Beat(x, z, yaw, ev);
    }

    private static Beat death(int t, Beat b) {
        if (t == 1) return new Beat(0.5, 0.5, -30, Beat.STANDING);
        return new Beat(b.x, b.z, -30, t == 10 ? Beat.DIE : Beat.NONE);
    }

    /** Its time is up: it gets up from the stall, turns in its cloak and is gone with it. */
    private static Beat leave(int t, Beat b) {
        if (t == 1) return new Beat(0.5, 0.5, 0, Beat.SEATED);
        int v = 10 + StrangerEntity.STAND_TICKS + 6;
        return b.with(t == 10 ? Beat.STAND : t == v ? Beat.VANISH : t == v + StrangerEntity.VANISH_TICKS ? Beat.REMOVE : Beat.NONE);
    }

    static void gone(Minecraft mc) {
        if (mc.level != null) {
            if (actor != null) mc.level.removeEntity(actor.getId(), Entity.RemovalReason.DISCARDED);
            if (visitor != null) mc.level.removeEntity(visitor.getId(), Entity.RemovalReason.DISCARDED);
        }
        actor = null;
        visitor = null;
    }

    static void drive(int t, Script script) {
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
                if (beat.event == Beat.SEATED) actor.sitAt(new Vec3(beat.x, GROUND, beat.z), beat.yaw);
                else actor.debugSeat(StrangerEntity.STANDING, true);
                mc.level.addEntity(actor);
                if (!Double.isNaN(beat.vx)) {
                    visitor = dress ? ShowcaseShots.witch(mc.level, "strangervisitor") : new RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("strangervisitor".getBytes()), "Visitor"));
                    visitor.setId(Integer.MAX_VALUE - 141);
                    visitor.moveTo(beat.vx, GROUND, beat.vz, beat.vyaw, 0);
                    visitor.xo = beat.vx; visitor.yo = GROUND; visitor.zo = beat.vz;
                    visitor.setYHeadRot(beat.vyaw); visitor.yHeadRotO = beat.vyaw; visitor.yBodyRot = beat.vyaw; visitor.yBodyRotO = beat.vyaw;
                    mc.level.addEntity(visitor);
                }
                return;
            }
            if (actor == null) return;
            beat = script.at(t, beat);
            switch (beat.event) {
                case Beat.GIFT -> actor.handleEntityEvent(StrangerEntity.GIFT_EVENT);
                case Beat.SHOW -> actor.handleEntityEvent(StrangerEntity.SHOW_EVENT);
                case Beat.FETCH -> actor.handleEntityEvent(StrangerEntity.FETCH_EVENT);
                case Beat.RETURN -> actor.handleEntityEvent(StrangerEntity.RETURN_EVENT);
                case Beat.VANISH -> actor.handleEntityEvent(StrangerEntity.VANISH_EVENT);
                case Beat.SIT -> actor.debugSeat(StrangerEntity.SEATED, false);
                case Beat.STAND -> actor.debugSeat(StrangerEntity.STANDING, false);
                case Beat.STANDING -> actor.debugSeat(StrangerEntity.STANDING, true);
                case Beat.STARTLE -> { actor.debugSeat(StrangerEntity.STARTLED, false); actor.hurtDuration = 10; actor.hurtTime = 10; }
                case Beat.HURT -> { actor.hurtDuration = 10; actor.hurtTime = 10; }
                case Beat.DIE -> { actor.hurtDuration = 10; actor.hurtTime = 10; actor.setHealth(0); }
                case Beat.REMOVE -> { gone(mc); return; }
                default -> {}
            }
            actor.lerpTo(beat.x, GROUND, beat.z, beat.yaw, beat.pitch, 1);
            actor.lerpHeadTo(beat.head, 1);
            actor.yBodyRot = beat.yaw;
            actor.setOnGround(true);
            if (visitor != null && !Double.isNaN(beat.vx)) {
                visitor.lerpTo(beat.vx, GROUND, beat.vz, beat.vyaw, 0, 1);
                visitor.lerpHeadTo(beat.vyaw, 1);
                visitor.setOnGround(true);
            }
        });
    }
}
