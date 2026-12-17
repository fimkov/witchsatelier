package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.entity.KnightMoralisEntity;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;

final class PennantShots {
    private static final BlockPos BASE = VisualCheck.BASE;
    private static final Vec3 MARK = Vec3.atBottomCenterOf(BASE.above());
    private static final Vec3 CLOSE = MARK.add(0, 1.35, 3.65);
    private static KnightMoralisEntity knight;
    private static Mob quarry;
    private static ItemStack heldBefore = ItemStack.EMPTY;
    private static ItemStack offhandBefore = ItemStack.EMPTY;
    private static TutorialSteps tutorialBefore;

    private PennantShots() {}

    static List<VisualCheck.Shot> shots() {
        Vec3 bindEye = MARK.add(1.7, 1.35, 3.55);
        Vec3 handEye = MARK.add(0, 1.62, 4);
        return List.of(
                still("pennant_knight", 17), still("pennant_profile", 72), still("pennant_reverse", 153),
                new VisualCheck.Shot("film_pennant_knight", 20, l -> {
                    stage(l);
                    knight = spawn(l, MARK.add(1.05, 0, 0), 62);
                }, CLOSE, 180, 0, false, 150, PennantShots::turn),
                new VisualCheck.Shot("film_pennant_hand", 20, l -> {
                    stage(l);
                    Minecraft mc = Minecraft.getInstance();
                    mc.execute(() -> {
                        tutorialBefore = mc.options.tutorialStep;
                        mc.getTutorial().setStep(TutorialSteps.NONE);
                    });
                    var p = VisualCheck.player(l.getServer());
                    if (p != null) {
                        heldBefore = p.getMainHandItem().copy();
                        offhandBefore = p.getOffhandItem().copy();
                        p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
                        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CAPTURE_PENNANT.get()));
                    }
                }, handEye, 180, 0, true, 160, PennantShots::hand),
                new VisualCheck.Shot("film_pennant_bind", 20, PennantShots::stageBind, bindEye, 154, 0, false, 155,
                        PennantShots::bind));
    }

    private static VisualCheck.Shot still(String name, float yaw) {
        return new VisualCheck.Shot(name, 35, l -> {
            stage(l);
            spawn(l, MARK, yaw);
        }, CLOSE, 180, 0, false);
    }

    private static void stage(ServerLevel level) {
        VisualCheck.clear(level, BASE, 16);
        VisualCheck.platform(level, BASE, 14);
        level.setDayTime(6000);
        level.setWeatherParameters(12000, 0, false, false);
    }

    private static KnightMoralisEntity spawn(ServerLevel level, Vec3 point, float yaw) {
        var k = ModEntities.KNIGHT_MORALIS.get().create(level);
        place(k, point, yaw);
        k.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(point)), MobSpawnType.COMMAND, null);
        k.setLook(1);
        k.setNoAi(true);
        level.addFreshEntity(k);
        return k;
    }

    private static void place(KnightMoralisEntity k, Vec3 point, float yaw) {
        k.moveTo(point.x, point.y, point.z, yaw, 0);
        k.setYHeadRot(yaw);
        k.setYBodyRot(yaw);
        k.setOnGround(true);
    }

    private static float ease(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static void turn(ServerLevel level, int t) {
        float walk = ease((t - 17) / 38f);
        float turn = ease((t - 63) / 58f);
        place(knight, MARK.add(1.05 - walk * 2.1, 0, 0), 62 - 262 * turn);
    }

    private static void hand(ServerLevel level, int t) {
        Minecraft mc = Minecraft.getInstance();
        var p = VisualCheck.player(level.getServer());
        if (p == null) return;
        if (t == 1) {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
        if (t == 75) {
            p.teleportTo(level, MARK.x, MARK.y, MARK.z + 4, 180, 0);
            mc.execute(() -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                mc.options.hideGui = true;
            });
        }
        boolean walk = (t > 12 && t < 43) || (t > 88 && t < 115);
        mc.execute(() -> mc.options.keyUp.setDown(walk));
        if (t == 158) {
            p.setItemSlot(EquipmentSlot.MAINHAND, heldBefore);
            p.setItemSlot(EquipmentSlot.OFFHAND, offhandBefore);
            heldBefore = offhandBefore = ItemStack.EMPTY;
            mc.execute(() -> {
                mc.options.hideGui = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.getTutorial().setStep(tutorialBefore);
            });
        }
    }

    private static void stageBind(ServerLevel level) {
        stage(level);
        knight = spawn(level, MARK.add(-1.85, 0, 0), -90);
        quarry = EntityType.VILLAGER.create(level);
        quarry.moveTo(MARK.x + 1.55, MARK.y, MARK.z, 90, 0);
        quarry.setNoAi(true);
        quarry.setInvulnerable(true);
        level.addFreshEntity(quarry);
    }

    /** Let the real bind goal send the animation and capture payload to the filming client. */
    private static void bind(ServerLevel level, int t) {
        if (t == 8) {
            knight.setNoAi(false);
            knight.setTarget(quarry);
        }
        if (t == 82) {
            knight.setTarget(null);
            knight.setNoAi(true);
        }
    }
}
