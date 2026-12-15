package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.PenPoses;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The drawing pose once more, after everything else has posed the player's arms. Mods that add their own arm angles at the
 * end of {@link PlayerModel#setupAnim} (WATUT's "using a screen" pose) would otherwise stack on top of the pen pose and lift
 * both arms above the head. The later priority runs this after them; the sleeves follow the arms again.
 */
@Mixin(value = PlayerModel.class, priority = 1500)
public abstract class PlayerModelMixin<T extends LivingEntity> {
    @Shadow @Final public ModelPart leftSleeve;
    @Shadow @Final public ModelPart rightSleeve;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void witchsatelier$drawingLast(T entity, float limbSwing, float amount, float age, float headYaw, float headPitch, CallbackInfo ci) {
        if (!(entity instanceof net.minecraft.world.entity.player.Player)) return;
        PlayerModel<?> self = (PlayerModel<?>) (Object) this;
        float rx = self.rightArm.xRot, ry = self.rightArm.yRot, lx = self.leftArm.xRot, ly = self.leftArm.yRot;
        boolean book = com.fimkov.witchsatelier.client.BookPoses.pose(entity, self, age);
        com.fimkov.witchsatelier.client.BorrowshadeClient.pose(entity, self.rightArm, self.leftArm);
        PenPoses.pose(entity, self.rightArm, self.leftArm, age, headPitch, self.crouching);
        com.fimkov.witchsatelier.client.PenMotion.pose(entity, self, age);
        if (book || rx != self.rightArm.xRot || ry != self.rightArm.yRot || lx != self.leftArm.xRot || ly != self.leftArm.yRot) {
            rightSleeve.copyFrom(self.rightArm);
            leftSleeve.copyFrom(self.leftArm);
        }
    }
}
