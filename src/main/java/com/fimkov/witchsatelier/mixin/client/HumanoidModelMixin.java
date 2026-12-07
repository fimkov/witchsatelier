package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.PenPoses;
import com.fimkov.witchsatelier.client.fx.SpellFxClient;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin<T extends LivingEntity> {
    @Shadow @Final public ModelPart rightLeg;
    @Shadow @Final public ModelPart leftLeg;
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;
    @Shadow public boolean crouching;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void witchsatelier$drawing(T entity, float limbSwing, float amount, float age, float headYaw, float headPitch, CallbackInfo ci) {
        if (entity instanceof Player) PenPoses.pose(entity, rightArm, leftArm, age, headPitch, crouching);
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void witchsatelier$soaring(T entity, float limbSwing, float amount, float age, float headYaw, float headPitch, CallbackInfo ci) {
        if (!(entity instanceof Player) || !SpellFxClient.soaring(entity)) return;

        double dx = entity.getX() - entity.xo, dz = entity.getZ() - entity.zo;
        double yaw = Math.toRadians(entity.yBodyRot);
        double forward = -dx * Math.sin(yaw) + dz * Math.cos(yaw);
        double right = -(dx * Math.cos(yaw) + dz * Math.sin(yaw));
        float turn = Mth.wrapDegrees(entity.yBodyRot - entity.yBodyRotO);

        float[] eased = com.fimkov.witchsatelier.client.FlightLean.ease(entity, age,
                (float) Mth.clamp(forward * 1.6, -0.25, 0.7), (float) Mth.clamp(right * 1.8 + turn * 0.025, -0.45, 0.45));
        float trail = eased[0], lean = eased[1];

        float bob = (float) Math.sin(age * 0.22f);
        float tuck = 0.18f + trail + 0.08f * bob;
        leftLeg.xRot = tuck;
        rightLeg.xRot = tuck + 0.05f * (float) Math.sin(age * 0.22f + 1.2f);
        leftLeg.yRot = 0;
        rightLeg.yRot = 0;
        leftLeg.zRot = -0.03f + lean;
        rightLeg.zRot = 0.03f + lean;
        float sway = (float) Math.sin(age * 0.12f) * 0.06f;

        leftArm.zRot = -0.5f - sway - Math.max(0, lean) * 0.6f;
        rightArm.zRot = 0.5f + sway - Math.min(0, lean) * 0.6f;
        leftArm.xRot = -0.1f;
        rightArm.xRot = -0.1f;

        // a takeoff from a fall: knees drawn up and arms in for the wind-up, then let go with the gust
        float c = com.fimkov.witchsatelier.client.SoaringClient.crouch(entity);
        if (c > 0) {
            leftLeg.xRot = Mth.lerp(c, leftLeg.xRot, -1.1f);
            rightLeg.xRot = Mth.lerp(c, rightLeg.xRot, -0.85f);
            leftArm.zRot = Mth.lerp(c, leftArm.zRot, -0.15f);
            rightArm.zRot = Mth.lerp(c, rightArm.zRot, 0.15f);
            leftArm.xRot = Mth.lerp(c, leftArm.xRot, -0.7f);
            rightArm.xRot = Mth.lerp(c, rightArm.xRot, -0.7f);
        }
    }

    /** A pose set from outside the model (the harness's cutscenes), over everything else. */
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void witchsatelier$override(T entity, float limbSwing, float amount, float age, float headYaw, float headPitch, CallbackInfo ci) {
        com.fimkov.witchsatelier.client.PoseOverride.apply(entity, (HumanoidModel<?>) (Object) this);
    }
}
