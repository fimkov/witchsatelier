package com.fimkov.witchsatelier.fabric.hook;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.fabric.mixin.client.FrustumAccess;
import com.fimkov.witchsatelier.platform.event.RenderLevelStageEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

public final class Stages {
    private Stages() {}

    public static void tell(RenderLevelStageEvent.Stage stage, Matrix4f modelView, Matrix4f projection, DeltaTracker delta, Camera camera) {
        FabricEvents.tell(new RenderLevelStageEvent(stage, new PoseStack(), modelView, projection, delta, camera,
                ((FrustumAccess) Minecraft.getInstance().levelRenderer).witchsatelier$frustum()));
    }
}
