package com.fimkov.witchsatelier.client.dev;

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
 * The Brimhats, each with its own look ({@link BrimhatEntity#look}, picked at spawn; set here so every look is seen):
 * stills of each look from the front, three quarters, the side and the back ({@code brimhat_<look>_front|quarter|side|back}),
 * and films: three of them walking together, running back with a jump and standing in a wind
 * ({@code film_brimhat_group_walk}), one casting at a stand and taking blows ({@code film_brimhat_cast}), and one
 * stepping out of the air twice and dying ({@code film_brimhat_teleport}). The asking scene per look is in
 * {@link RecruitShots}.
 */
final class BrimhatShots {
    private BrimhatShots() {}

    private static final BlockPos B = VisualCheck.BASE;
    private static final double GY = B.getY() + 1;

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        for (int look = 1; look <= 3; look++) {
            int lk = look - 1;
            String n = "brimhat_" + look;
            Vec3 eye = new Vec3(0.5, GY + 1.35, 4.6);
            float[] yaws = {0, 35, 90, 180};
            String[] names = {"front", "quarter", "side", "back"};
            for (int i = 0; i < yaws.length; i++) {
                float y = yaws[i];
                out.add(new VisualCheck.Shot(n + "_" + names[i], 40, l -> still(l, lk, y), eye, 180, 0, false));
            }
        }
        out.add(new VisualCheck.Shot("film_brimhat_group_walk", 10, BrimhatShots::stage, new Vec3(0.5, GY + 1.6, 6.0), 180, 6, false, 230,
                (l, t) -> { during(t >= 229 ? 160 : 0); groupWalk(l, t); }));
        out.add(new VisualCheck.Shot("film_brimhat_cast", 10, BrimhatShots::stage, new Vec3(5.6, GY + 1.45, 4.1), 125, 5, false, 160,
                (l, t) -> { during(t >= 159 ? 160 : 0); cast(l, t); }));
        out.add(new VisualCheck.Shot("film_brimhat_teleport", 10, BrimhatShots::stage, new Vec3(0.5, GY + 1.25, 6.4), 180, 5, false, 165,
                (l, t) -> { during(t >= 164 ? 160 : 0); special(l, t); }));
        return out;
    }

    private static void stage(ServerLevel l) {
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
        group = new BrimhatEntity[0];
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

    private static BrimhatEntity spawn(ServerLevel l, double x, double z, float yaw, boolean ai, int look) {
        BrimhatEntity b = ModEntities.BRIMHAT.get().create(l);
        if (b == null) return null;
        b.moveTo(x, GY, z, yaw, 0);
        b.finalizeSpawn(l, l.getCurrentDifficultyAt(BlockPos.containing(x, GY, z)), MobSpawnType.COMMAND, null);
        b.setLook(look);
        b.setYHeadRot(yaw);
        b.setYBodyRot(yaw);
        b.setPersistenceRequired();
        if (ai) b.removeFreeWill();
        if (ai) VisualCheck.<net.minecraft.world.entity.ai.goal.GoalSelector>field(net.minecraft.world.entity.Mob.class, "targetSelector", b).removeAllGoals(g -> true);
        b.setNoAi(!ai);
        l.addFreshEntity(b);
        return b;
    }

    private static void still(ServerLevel l, int look, float yaw) {
        stage(l);
        spawn(l, 0.5, 0.5, yaw, false, look);
    }

    private static BrimhatEntity actor;
    private static ArmorStand stand;

    private static void face(BrimhatEntity b, float yaw) {
        b.setYRot(yaw);
        b.setYBodyRot(yaw);
        b.setYHeadRot(yaw);
    }

    private static BrimhatEntity[] group = new BrimhatEntity[0];

    /** Three of them abreast, one of each look, walk up towards the camera a little out of step, turn and run back
     * with a jump each, stand in a gust, then come up again and stop. */
    private static void groupWalk(ServerLevel l, int t) {
        double[] x = {-1.7, 0.5, 2.7};
        int[] lag = {0, 7, 3};
        if (t == 1) {
            group = new BrimhatEntity[3];
            for (int i = 0; i < 3; i++) group[i] = spawn(l, x[i], -6.0 - (i == 1 ? 0.8 : 0), 0, true, i);
        }
        for (int i = 0; i < group.length; i++) {
            BrimhatEntity b = group[i];
            if (b == null) continue;
            int u = t - lag[i];
            if (u >= 8 && u < 80) b.getMoveControl().setWantedPosition(x[i], GY, 1.5 - (i == 1 ? 0.8 : 0), 0.75);
            if (u >= 95 && u < 145) b.getMoveControl().setWantedPosition(x[i], GY, -6.5, 1.4);
            if (u == 112 + i * 5) b.getJumpControl().jump();
            if (u >= 188 && u < 228) b.getMoveControl().setWantedPosition(x[i], GY, 2.0 - (i == 1 ? 0.8 : 0), 0.7);
        }
        if (t == 150) HatSway.testWind = new Vec3(0.9, 0, -0.3);
        if (t == 185) HatSway.testWind = null;
    }

    /** Casts at a stand off to its right twice, then takes two blows. */
    private static void cast(ServerLevel l, int t) {
        if (t == 1) {
            actor = spawn(l, 0.5, 0.5, 0, false, 0);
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
        if (t == 1) actor = spawn(l, -2.0, 0.5, 0, false, 2);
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
