package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.client.KnightUniform;
import com.fimkov.witchsatelier.client.fx.RiteScene;
import com.fimkov.witchsatelier.client.fx.TvOff;
import com.fimkov.witchsatelier.entity.KnightMoralisEntity;
import com.fimkov.witchsatelier.entity.RiteSession;
import com.fimkov.witchsatelier.registry.ModEntities;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The Knights Moralis in each look of {@link KnightMoralisEntity#look()}: stills from the front, the side and the back
 * ({@code knight_<look>_front|side|back}), and films of a walk and a run ({@code film_knight_<look>_walk}), a flight on
 * the sylph shoes from takeoff to landing ({@code _fly}), casting, a hit, the binding light and a death ({@code _cast}),
 * and the rite of forgetting as the taken witch sees it ({@code _rite}).
 */
final class KnightShots {
    private KnightShots() {}

    private static final BlockPos B = VisualCheck.BASE;
    private static final Vec3 SPOT = new Vec3(0.5, B.getY() + 1, 0.5);

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        for (int lk = 1; lk <= KnightUniform.LOOKS; lk++) {
            int look = lk;
            String n = "knight_" + lk;
            Vec3 eye = new Vec3(0.5, B.getY() + 2.2, 3.0);
            out.add(new VisualCheck.Shot(n + "_front", 40, l -> still(l, look, 0), eye, 180, 8, false));
            out.add(new VisualCheck.Shot(n + "_side", 40, l -> still(l, look, 90), eye, 180, 8, false));
            out.add(new VisualCheck.Shot(n + "_back", 40, l -> still(l, look, 180), eye, 180, 8, false));
            Vec3 walkEye = new Vec3(0.0, B.getY() + 2.3, 8.0), flyEye = new Vec3(0.0, B.getY() + 3.6, 12.5),
                    castEye = new Vec3(0.3, B.getY() + 2.3, 4.6);
            out.add(new VisualCheck.Shot("film_" + n + "_walk", 10, l -> stage(l, look), walkEye, 180, 6, false, 230,
                    (l, t) -> { camera(l, t, 230, 44, walkEye, 6); walk(l, t); }));
            out.add(new VisualCheck.Shot("film_" + n + "_fly", 10, l -> stage(l, look), flyEye, 180, -2, false, 260,
                    (l, t) -> { camera(l, t, 260, 42, flyEye, -2); fly(l, t); }));
            out.add(new VisualCheck.Shot("film_" + n + "_cast", 10, l -> stage(l, look), castEye, 180, 8, false, 210,
                    (l, t) -> { camera(l, t, 210, 48, castEye, 8); cast(l, t); }));
        }
        out.addAll(pennant());
        // the rites last: each plays to its end before the next shot sets its scene
        for (int lk = 1; lk <= KnightUniform.LOOKS; lk++) out.add(rite(lk));
        return out;
    }

    /**
     * Holds the filming player still in the air at the film's eye (looking north), and gives the film a narrower
     * lens, put back to the usual at its end.
     */
    private static void camera(ServerLevel l, int t, int film, int deg, Vec3 eye, float pitch) {
        var p = VisualCheck.player(l.getServer());
        if (p != null) {
            if (!p.getAbilities().flying) { p.getAbilities().flying = true; p.onUpdateAbilities(); }
            if (p.getEyePosition().distanceToSqr(eye) > 1e-4)
                p.teleportTo(l, eye.x, eye.y - p.getEyeHeight(), eye.z, 180, pitch);
            p.setDeltaMovement(Vec3.ZERO);
        }
        Minecraft mc = Minecraft.getInstance();
        if (t == 1) mc.execute(() -> mc.options.fov().set(deg));
        if (t >= film - 3) mc.execute(() -> mc.options.fov().set(70));
    }

    /** The look the next knights spawned by these shots wear, 1 to 3. */
    private static int wearing = 1;

    private static void stage(ServerLevel l, int look) {
        wearing = look;
        VisualCheck.clear(l, B, 16);
        VisualCheck.platform(l, B, 14);
        l.setDayTime(6000);
        l.setWeatherParameters(12000, 0, false, false);
        // a rite filmed before (in this run or the last) leaves the witch dazed and in the memory fog
        var p = VisualCheck.player(l.getServer());
        if (p != null) {
            p.removeAllEffects();
            com.fimkov.witchsatelier.entity.MemoryFog.clear(p);
        }
        knight = null;
    }

    private static KnightMoralisEntity knight;

    private static KnightMoralisEntity spawn(ServerLevel l, Vec3 at, float yaw) {
        var k = ModEntities.KNIGHT_MORALIS.get().create(l);
        k.moveTo(at.x, at.y, at.z, yaw, 0);
        k.finalizeSpawn(l, l.getCurrentDifficultyAt(BlockPos.containing(at)), MobSpawnType.COMMAND, null);
        k.setLook(wearing - 1);
        k.setNoAi(true);
        k.setYHeadRot(yaw);
        k.setYBodyRot(yaw);
        l.addFreshEntity(k);
        return k;
    }

    private static void still(ServerLevel l, int look, float yaw) {
        stage(l, look);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.options.fov().set(70));
        spawn(l, SPOT, yaw);
    }

    /** Puts the knight at {@code p} facing {@code yaw}, standing or not. */
    private static void place(KnightMoralisEntity k, Vec3 p, float yaw, boolean ground) {
        k.moveTo(p.x, p.y, p.z, yaw, 0);
        k.setYHeadRot(yaw);
        k.setYBodyRot(yaw);
        k.setOnGround(ground);
    }

    private static float ease(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // the capture pennant

    private static net.minecraft.world.item.ItemStack heldBefore = net.minecraft.world.item.ItemStack.EMPTY;

    private static List<VisualCheck.Shot> pennant() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        String n = "pennant";
        Vec3 near = new Vec3(1.3, B.getY() + 2.0, 3.4);
        out.add(new VisualCheck.Shot(n + "_knight", 40, l -> {
            stagePennant(l);
            spawn(l, SPOT, 20);
            var drop = new net.minecraft.world.entity.item.ItemEntity(l, 1.7, B.getY() + 1.05, 2.0,
                    new net.minecraft.world.item.ItemStack(com.fimkov.witchsatelier.registry.ModItems.CAPTURE_PENNANT.get()));
            drop.setNeverPickUp();
            drop.setUnlimitedLifetime();
            drop.setDeltaMovement(Vec3.ZERO);
            l.addFreshEntity(drop);
        }, near, 165, 12, false));
        Vec3 filmEye = new Vec3(0.8, B.getY() + 2.3, 5.0);
        out.add(new VisualCheck.Shot("film_" + n + "_knight", 10, l -> stagePennant(l), filmEye, 180, 4, false, 230,
                (l, t) -> { camera(l, t, 230, 62, filmEye, 4); pennantKnight(l, t); if (t >= 227) com.fimkov.witchsatelier.client.PennantItemRenderer.debugLog = false; }));
        Vec3 handEye = new Vec3(0.5, B.getY() + 1 + 1.62, 4.5);
        out.add(new VisualCheck.Shot("film_" + n + "_hand", 10, l -> {
            stagePennant(l);
            var p = VisualCheck.player(l.getServer());
            if (p != null) {
                heldBefore = p.getMainHandItem().copy();
                p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,
                        new net.minecraft.world.item.ItemStack(com.fimkov.witchsatelier.registry.ModItems.CAPTURE_PENNANT.get()));
            }
        }, handEye, 180, 0, true, 240, (l, t) -> pennantHand(l, t, 240)));
        Vec3 bindEye = new Vec3(4.2, B.getY() + 2.4, 3.6);
        out.add(new VisualCheck.Shot("film_" + n + "_bind", 10, l -> stagePennant(l), bindEye, 135, 8, false, 150,
                (l, t) -> { camera(l, t, 150, 60, bindEye, 8); pennantBind(l, t); }));
        return out;
    }

    private static void stagePennant(ServerLevel l) {
        stage(l, 2);
    }

    /** A knight walks in for three seconds and stops, turns, takes off, sweeps out and back, and lands. */
    private static void pennantKnight(ServerLevel l, int t) {
        debug(t);
        double ground = B.getY() + 1;
        // walking right to left, so the pennant hand (its left) is the side toward the camera
        if (t == 1) knight = spawn(l, new Vec3(3.5, ground, 0.5), 90);
        if (knight == null) return;
        double x = knight.getX();
        if (t < 100) {
            if (t >= 15 && t < 75) x -= 0.09;
            float yaw = t < 80 ? 90 : 90 - 60 * ease((t - 80) / 15f);
            place(knight, new Vec3(x, ground, 0.5), yaw, true);
            return;
        }
        if (t == 100) knight.setNoGravity(true);
        if (t < 200) {
            float u = (t - 100) / 100f;
            float ang = Mth.TWO_PI * ease(u);
            double x0 = -1.9;
            double px = x0 + 3.0 * Mth.sin(ang), pz = 0.5 - 2.5 * (1 - Mth.cos(ang)), py = ground + 1.8 * Mth.sin(Mth.PI * ease(u));
            double dx = 3.0 * Mth.cos(ang), dz = -2.5 * Mth.sin(ang);
            place(knight, new Vec3(px, py, pz), (float) Math.toDegrees(Math.atan2(-dx, dz)), false);
            return;
        }
        place(knight, new Vec3(-1.9, ground, 0.5), knight.getYRot(), true);
        knight.setNoGravity(false);
    }

    private static net.minecraft.world.entity.Mob quarry;

    /** A knight binds a stand-in quarry with its pennant's ribbon, holds it, and the ribbon winds back in. */
    private static void pennantBind(ServerLevel l, int t) {
        double ground = B.getY() + 1;
        if (t == 1) {
            knight = spawn(l, new Vec3(-1.5, ground, 0.5), -90);
            quarry = net.minecraft.world.entity.EntityType.VILLAGER.create(l);
            if (quarry != null) {
                quarry.moveTo(2.5, ground, 0.5, 90, 0);
                quarry.setNoAi(true);
                l.addFreshEntity(quarry);
            }
        }
        if (knight == null || quarry == null) return;
        place(knight, new Vec3(-1.5, ground, 0.5), -90, true);
        if (t == 30) {
            var p = new com.fimkov.witchsatelier.network.Payloads.PennantFx(knight.getId(), quarry.getId(),
                    (float) quarry.getX(), (float) quarry.getY(), (float) quarry.getZ(), 80);
            Minecraft.getInstance().execute(() -> com.fimkov.witchsatelier.client.PennantRibbons.add(p));
        }
        if (t >= 147) {
            quarry.discard();
            quarry = null;
        }
    }

    private static void debug(int t) {
        com.fimkov.witchsatelier.client.PennantItemRenderer.debugTick = t;
        com.fimkov.witchsatelier.client.PennantItemRenderer.debugLog = true;
    }

    /**
     * The witch holds the pennant and really walks (the forward key held, so the view bobs and the legs swing): in
     * first person she stands, walks for three seconds and stops; then from the front in third person, the same.
     */
    private static void pennantHand(ServerLevel l, int t, int film) {
        debug(t);
        var p = VisualCheck.player(l.getServer());
        Minecraft mc = Minecraft.getInstance();
        if (p == null) return;
        double ground = B.getY() + 1;
        if (t == 1) {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            mc.execute(() -> mc.options.fov().set(70));
        }
        boolean walking = (t >= 30 && t < 90) || (t >= 150 && t < 210);
        mc.execute(() -> mc.options.keyUp.setDown(walking));
        if (t <= 2 || t == 120) {
            p.teleportTo(l, 0.5, ground, 4.5, 180, t < 120 ? 0 : 10);
            p.setDeltaMovement(Vec3.ZERO);
        }
        if (t == 120) mc.execute(() -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        if (t >= film - 3) {
            mc.execute(() -> {
                mc.options.keyUp.setDown(false);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            });
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, heldBefore);
            heldBefore = net.minecraft.world.item.ItemStack.EMPTY;
            com.fimkov.witchsatelier.client.PennantItemRenderer.debugLog = false;
        }
    }

    /**
     * Seen from the side: it stands, walks to the right, stops, turns to face the camera and away, runs back to the
     * left, stops dead and turns to face the camera.
     */
    private static void walk(ServerLevel l, int t) {
        double x0 = -3.0, ground = B.getY() + 1;
        if (t == 1) knight = spawn(l, new Vec3(x0, ground, 0.5), -90);
        if (knight == null) return;
        double x = knight.getX();
        float yaw;
        if (t >= 20 && t < 60) x += 0.15;
        if (t >= 130 && t < 160) x -= 0.2;
        if (t < 80) yaw = -90;
        else if (t < 90) yaw = -90 + 90 * ease((t - 80) / 10f);
        else if (t < 105) yaw = 0;
        else if (t < 120) yaw = 90 * ease((t - 105) / 15f);
        else if (t < 185) yaw = 90;
        else yaw = 90 - 90 * ease((t - 185) / 12f);
        place(knight, new Vec3(x, ground, 0.5), yaw, true);
    }

    /**
     * Takes off on the sylph shoes, rises, sweeps across and back in a wide curve, hangs a moment, and settles down.
     */
    private static void fly(ServerLevel l, int t) {
        double ground = B.getY() + 1;
        if (t == 1) knight = spawn(l, new Vec3(-4, ground, 0.5), 0);
        if (knight == null) return;
        if (t < 30) { place(knight, new Vec3(-4, ground, 0.5), 0, true); return; }
        if (t == 30) {
            knight.setNoGravity(true);
            l.sendParticles(com.fimkov.witchsatelier.fx.Drawn.cloud(1f), knight.getX(), knight.getY(), knight.getZ(), 8, 0.3, 0.05, 0.3, 0.02);
        }
        if (t < 220) {
            // a curve: up and to the right, round behind, back to the left, then hovering above the start
            float u = (t - 30) / 170f;
            double px, py, pz;
            float yaw;
            if (u < 0.15f) {
                float a = ease(u / 0.15f);
                px = -4; py = ground + 2.2 * a; pz = 0.5; yaw = 0;
            } else if (u < 1) {
                float a = (u - 0.15f) / 0.85f;
                float ang = Mth.TWO_PI * ease(a);
                px = -4 + 4 * (1 - Mth.cos(ang)) - 0.0;
                pz = 0.5 + 3.5 * Mth.sin(ang);
                py = ground + 2.2 + 0.8 * Mth.sin(ang * 0.5f);
                double dx = 4 * Mth.sin(ang), dz = 3.5 * Mth.cos(ang);
                yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            } else {
                px = -4; py = ground + 2.2; pz = 0.5; yaw = 0;
            }
            place(knight, new Vec3(px, py, pz), yaw, false);
            if (t % 4 == 0) l.sendParticles(com.fimkov.witchsatelier.fx.Drawn.cloud(0.6f), px, py, pz, 1, 0.15, 0.02, 0.15, 0.01);
            return;
        }
        // settling down on the spot
        float a = ease((t - 220) / 25f);
        boolean down = t >= 245;
        place(knight, new Vec3(-4, ground + 2.2 * (1 - a), 0.5), 0, down);
        if (down) knight.setNoGravity(false);
    }

    /** Casts twice (the ink circle drawn as the server draws it), is hit, raises the binding light, and dies. */
    private static void cast(ServerLevel l, int t) {
        double ground = B.getY() + 1;
        Vec3 at = new Vec3(-0.6, ground, 0.5);
        if (t == 1) knight = spawn(l, at, -90);
        if (knight == null) return;
        place(knight, at, -90, true);
        for (int start : new int[] {20, 70}) {
            if (t == start) l.broadcastEntityEvent(knight, KnightMoralisEntity.CAST_EVENT);
            int d = t - start;
            if (d >= 0 && d < 14) {
                Vec3 look = Vec3.directionFromRotation(0, -90);
                Vec3 side = look.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(look).normalize();
                Vec3 hand = knight.getEyePosition().add(look.scale(0.8)).subtract(0, 0.2, 0);
                double a = Math.PI * 2 * d / 14;
                for (int k = 0; k < 2; k++) {
                    double b = a + k * Math.PI / 14;
                    Vec3 ink = hand.add(side.scale(Math.cos(b) * 0.4)).add(up.scale(Math.sin(b) * 0.4));
                    l.sendParticles(ParticleTypes.SQUID_INK, ink.x, ink.y, ink.z, 1, 0, 0, 0, 0);
                }
            }
        }
        if (t == 115) knight.hurt(l.damageSources().generic(), 1);
        if (t == 140) l.broadcastEntityEvent(knight, KnightMoralisEntity.BIND_EVENT);
        if (t == 175) knight.kill();
    }

    /**
     * The rite of forgetting as the taken witch sees it (the scene's own film, {@code film_rite_side}), in this look.
     */
    private static VisualCheck.Shot rite(int look) {
        Vec3 stand = new Vec3(B.getX() + 0.5, B.getY() + 1, B.getZ() + 3.5);
        boolean[] begun = {false};
        Consumer<ServerLevel> setup = l -> {
            stage(l, look);
            begun[0] = false;
            var p = VisualCheck.player(l.getServer());
            if (p != null) {
                p.removeAllEffects();
                p.setGameMode(GameType.SURVIVAL);
                p.setHealth(p.getMaxHealth());
                p.teleportTo(l, stand.x, stand.y, stand.z, 180, 0);
            }
            spawn(l, stand.add(0, 0, -2.6), 0).setNoAi(false);
            RiteScene.filmClock = FilmRecorder::clock;
            RiteSession.filmTicks = () -> RiteScene.running() || TvOff.active() ? (int) (RiteScene.clock() * 20) : 0;
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                if (mc.player != null && mc.player.isDeadOrDying()) {
                    mc.player.respawn();
                    mc.setScreen(null);
                }
                mc.options.hideGui = true;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                float total = RiteScene.ERASE + TvOff.OFF + TvOff.DARK + TvOff.BACK + 0.3f;
                FilmRecorder.fixedFrames = (int) (total * FilmRecorder.FPS);
            });
        };
        BiConsumer<ServerLevel, Integer> during = (l, t) -> {
            var p = VisualCheck.player(l.getServer());
            if (p == null || begun[0]) return;
            if (t <= 2) {
                p.setGameMode(GameType.SURVIVAL);
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.teleportTo(l, stand.x, stand.y, stand.z, 180, 0);
                return;
            }
            var k = l.getEntitiesOfClass(KnightMoralisEntity.class, p.getBoundingBox().inflate(6)).stream().findFirst().orElse(null);
            if (k == null) return;
            begun[0] = true;
            RiteSession.begin(p, k);
        };
        return new VisualCheck.Shot("film_knight_" + look + "_rite", 10, setup, stand.add(0, 1.62, 0), 180, 0, true, 2400, during);
    }
}
