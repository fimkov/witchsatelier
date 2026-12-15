package com.fimkov.witchsatelier.client.model;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The Stranger's attire, Iguin as in the anime's first episode: a cloth cloak under a feather ruff moved by
 * {@link MantleCloth}, and the tall cone with the lidless eye, its rods and its ribbon moved by {@link HatSway}, both
 * from {@link StrangerData}.
 */
public final class StrangerAttire {
    private StrangerAttire() {}

    public static final ModelLayerLocation CLOAK = loc("stranger_cloak");
    public static final ModelLayerLocation HAT = loc("stranger_hat");

    private static ModelLayerLocation loc(String name) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, name), "main");
    }

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(CLOAK, () -> MantleModels.build(StrangerData.CLOAK));
        e.registerLayerDefinition(HAT, StrangerData::hat);
    }

    public static void moveCloak(HumanoidModel<?> m, LivingEntity e, float limbSwing, float amount, float partialTick, float age) {
        MantleCloth.apply(m, StrangerData.CLOAK, e, limbSwing, amount, partialTick, age);
    }
}
