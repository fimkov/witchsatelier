package com.fimkov.witchsatelier.mixin.client;

import com.fimkov.witchsatelier.client.StrangerShow;
import com.fimkov.witchsatelier.client.fx.RiteScene;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While the rite of forgetting holds the taken witch's view, her camera is the scene's. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    private boolean detached;

    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Shadow
    public abstract Vec3 getPosition();

    @Shadow
    public abstract float getYRot();

    @Shadow
    public abstract float getXRot();

    @Inject(method = "setup", at = @At("TAIL"))
    private void witchsatelier$riteCamera(BlockGetter level, Entity entity, boolean detached, boolean mirror, float partial, CallbackInfo ci) {
        if (com.fimkov.witchsatelier.client.fx.RecruitScene.directing()) {
            this.detached = true;
            setRotation(com.fimkov.witchsatelier.client.fx.RecruitScene.cameraYaw(), com.fimkov.witchsatelier.client.fx.RecruitScene.cameraPitch());
            setPosition(com.fimkov.witchsatelier.client.fx.RecruitScene.cameraAt());
            return;
        }
        if (com.fimkov.witchsatelier.client.fx.DropScene.directing()) {
            this.detached = true;
            setRotation(com.fimkov.witchsatelier.client.fx.DropScene.cameraYaw(), com.fimkov.witchsatelier.client.fx.DropScene.cameraPitch());
            setPosition(com.fimkov.witchsatelier.client.fx.DropScene.cameraAt());
            return;
        }
        if (com.fimkov.witchsatelier.client.PenMotion.debugCamAt != null) {
            this.detached = true;
            setRotation(com.fimkov.witchsatelier.client.PenMotion.debugCamYaw, com.fimkov.witchsatelier.client.PenMotion.debugCamPitch);
            setPosition(com.fimkov.witchsatelier.client.PenMotion.debugCamAt);
            return;
        }
        if (RiteScene.directing()) {
            this.detached = true;
            setRotation(RiteScene.cameraYaw(), RiteScene.cameraPitch());
            setPosition(RiteScene.cameraAt());
            return;
        }
        if (!detached && entity instanceof net.minecraft.world.entity.LivingEntity who) {
            float heave = com.fimkov.witchsatelier.client.fx.LabyrinthFall.heave(who, partial);
            Vec3 lies = com.fimkov.witchsatelier.client.fx.FaintClient.eyes(who, partial);
            if (heave != 0 || lies != Vec3.ZERO) setPosition(getPosition().add(lies.x, lies.y + heave, lies.z));
        }
        StrangerShow.Look look = StrangerShow.camera(entity, getPosition(), getYRot(), getXRot(), partial);
        if (look != null) setRotation(look.yaw(), look.pitch());
    }
}
