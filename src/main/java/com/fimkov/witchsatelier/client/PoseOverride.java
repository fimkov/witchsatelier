package com.fimkov.witchsatelier.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;

/**
 * A humanoid's whole pose set from outside its model, after the model and the mod's own poses have had their say. Only the
 * harness's cutscenes set the hook; with none set, nothing changes.
 */
public final class PoseOverride {
    private PoseOverride() {}

    public interface Hook {
        void pose(LivingEntity e, HumanoidModel<?> m);
    }

    public static Hook hook;

    public static void apply(LivingEntity e, HumanoidModel<?> m) {
        if (hook != null) hook.pose(e, m);
    }
}
