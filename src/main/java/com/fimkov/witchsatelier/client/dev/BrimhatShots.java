package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.client.BrimhatRenderer;
import com.fimkov.witchsatelier.client.fx.RecruitScene;
import com.fimkov.witchsatelier.client.model.HatSway;
import com.fimkov.witchsatelier.entity.BrimhatEntity;
import com.fimkov.witchsatelier.entity.Recruitment;
import com.fimkov.witchsatelier.registry.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The Brimhat's looks (the mock round), each with {@link BrimhatRenderer#look} set: stills from the front, three
 * quarters, the side and the back ({@code brimhat_<look>_front|quarter|side|back}), and films of it walking, running,
 * jumping and standing in a wind ({@code film_brimhat_<look>_walk}), casting at a stand and taking blows
 * ({@code _cast}), and stepping out of the air twice and dying ({@code _special}).
 */
final class BrimhatShots {
    private BrimhatShots() {}

    private static final BlockPos B = VisualCheck.BASE;
    private static final double GY = B.getY() + 1;

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        for (int look = 1; look <= 3; look++) {
            int lk = look;
            String n = "brimhat_" + look;
            Vec3 eye = new Vec3(0.5, GY + 1.35, 4.6);
            float[] yaws = {0, 35, 90, 180};
            String[] names = {"front", "quarter", "side", "back"};
            for (int i = 0; i < yaws.length; i++) {
                float y = yaws[i];
                out.add(new VisualCheck.Shot(n + "_" + names[i], 40, l -> still(l, lk, y), eye, 180, 0, false));
            }
            out.add(new VisualCheck.Shot("film_" + n + "_walk", 10, l -> stage(l, lk), new Vec3(0.5, GY + 1.3, 7.4), 180, 3, false, 215,
                    (l, t) -> { during(t >= 214 ? 160 : 0); walk(l, t); }));
            out.add(new VisualCheck.Shot("film_" + n + "_cast", 10, l -> stage(l, lk), new Vec3(5.6, GY + 1.45, 4.1), 125, 5, false, 160,
                    (l, t) -> { during(t >= 159 ? 160 : 0); cast(l, t); }));
            out.add(new VisualCheck.Shot("film_" + n + "_special", 10, l -> stage(l, lk), new Vec3(0.5, GY + 1.25, 6.4), 180, 5, false, 165,
                    (l, t) -> { during(t >= 164 ? 160 : 0); special(l, t); }));
        }
        return out;
    }

    private static void stage(ServerLevel l, int look) {
        BrimhatRenderer.look = look;
        HatSway.testWind = null;
        // the asking scene's shots may have run just before: end its cutscene
        Recruitment.clear();
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            RecruitScene.finish();
            RecruitScene.frozen = -1;
            RecruitScene.onlooker = false;
            RecruitScene.debugCam = null;
            RecruitScene.filmClock = null;
            RecruitScene.debugEyes(false);
            view(mc);
        });
        VisualCheck.clear(l, B, 12);
        VisualCheck.platform(l, B, 12);
        l.setDayTime(6000);
        l.setWeatherParameters(12000, 0, false, false);
        l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, l.getServer());
        actor = null;
    }

    /** No hud, no hand, a narrower lens so the figure fills the frame. */
    private static void view(Minecraft mc) {
        mc.options.hideGui = true;
        mc.options.fov().set(50);
        mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
    }

    private static void during(int t) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            view(mc);
            if (t >= 150) mc.options.fov().set(t >= 160 ? 70 : 50);
        });
    }

    private static BrimhatEntity spawn(ServerLevel l, double x, double z, float yaw, boolean ai) {
        BrimhatEntity b = ModEntities.BRIMHAT.get().create(l);
        if (b == null) return null;
        b.moveTo(x, GY, z, yaw, 0);
        b.finalizeSpawn(l, l.getCurrentDifficultyAt(BlockPos.containing(x, GY, z)), MobSpawnType.COMMAND, null);
        b.setYHeadRot(yaw);
        b.setYBodyRot(yaw);
        b.setPersistenceRequired();
        if (ai) b.goalSelector.removeAllGoals(g -> true);
        if (ai) b.targetSelector.removeAllGoals(g -> true);
        b.setNoAi(!ai);
        l.addFreshEntity(b);
        return b;
    }

    private static void still(ServerLevel l, int look, float yaw) {
        stage(l, look);
        spawn(l, 0.5, 0.5, yaw, false);
    }

    private static BrimhatEntity actor;
    private static ArmorStand stand;

    private static void face(BrimhatEntity b, float yaw) {
        b.setYRot(yaw);
        b.setYBodyRot(yaw);
        b.setYHeadRot(yaw);
    }

    /** Walks right, stops, runs back left with a jump, stands in a gust, then walks up to the camera. */
    private static void walk(ServerLevel l, int t) {
        if (t == 1) actor = spawn(l, -4.0, 0.5, -90, true);
        BrimhatEntity b = actor;
        if (b == null) return;
        if (t >= 8 && t < 70) b.getMoveControl().setWantedPosition(3.5, GY, 0.5, 0.75);
        if (t >= 92 && t < 140) b.getMoveControl().setWantedPosition(-4.0, GY, 0.5, 1.4);
        if (t == 116) b.getJumpControl().jump();
        if (t == 145) HatSway.testWind = new Vec3(0.9, 0, -0.3);
        if (t == 180) HatSway.testWind = null;
        if (t >= 182 && t < 214) b.getMoveControl().setWantedPosition(0.5, GY, 3.0, 0.75);
    }

    /** Casts at a stand off to its right twice, then takes two blows. */
    private static void cast(ServerLevel l, int t) {
        if (t == 1) {
            actor = spawn(l, 0.5, 0.5, 0, false);
            stand = EntityType.ARMOR_STAND.create(l);
            if (stand != null) {
                stand.moveTo(6.5, GY, -1.5, 0, 0);
                stand.setInvulnerable(true);
                l.addFreshEntity(stand);
            }
        }
        BrimhatEntity b = actor;
        if (b == null || stand == null) return;
        Vec3 to = stand.position().subtract(b.position());
        face(b, (float) Math.toDegrees(Math.atan2(-to.x, to.z)));
        if (t == 20 || t == 62) b.cast(BrimhatEntity.Spell.BOLTS, stand);
        if (t == 105 || t == 132) b.hurt(l.damageSources().generic(), 1f);
    }

    /** Steps out of the air twice (as its STEP does, smoke and all), then dies. */
    private static void special(ServerLevel l, int t) {
        if (t == 1) actor = spawn(l, -2.0, 0.5, 0, false);
        BrimhatEntity b = actor;
        if (b == null) return;
        if (t == 25) step(l, b, 1.5, -0.5, 0);
        if (t == 70) step(l, b, -1.0, 1.0, 20);
        if (t == 118) b.hurt(l.damageSources().generic(), 1000f);
    }

    private static void step(ServerLevel l, BrimhatEntity b, double x, double z, float yaw) {
        l.sendParticles(ParticleTypes.LARGE_SMOKE, b.getX(), b.getY() + 1, b.getZ(), 15, 0.3, 0.6, 0.3, 0.02);
        b.teleportTo(x + 0.5, GY, z + 0.5);
        face(b, yaw);
        l.sendParticles(ParticleTypes.LARGE_SMOKE, b.getX(), b.getY() + 1, b.getZ(), 15, 0.3, 0.6, 0.3, 0.02);
        l.playSound(null, b.getX(), b.getY(), b.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 1f, 0.8f);
    }
}
