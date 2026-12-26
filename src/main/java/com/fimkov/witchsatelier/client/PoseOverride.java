package com.fimkov.witchsatelier.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;

/**
 * A humanoid's whole pose set from outside its model, after the model and the mod's own poses have had their say. The end of
 * the labyrinth does so for those who float, and for whoever lies senseless; else only the harness's cutscenes, through the hook.
 */
public final class PoseOverride {
    private PoseOverride() {}

    public interface Hook {
        void pose(LivingEntity e, HumanoidModel<?> m);
    }

    public static Hook hook;

    public static void apply(LivingEntity e, HumanoidModel<?> m) {
        com.fimkov.witchsatelier.client.fx.LabyrinthFall.pose(e, m);
        com.fimkov.witchsatelier.client.fx.FaintClient.pose(e, m);
        if (hook != null) hook.pose(e, m);
    }
}
