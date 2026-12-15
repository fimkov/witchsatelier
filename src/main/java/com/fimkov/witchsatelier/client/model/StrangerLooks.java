package com.fimkov.witchsatelier.client.model;

import com.fimkov.witchsatelier.WitchsAtelier;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The Stranger's looks (mock round): each a cloth cloak moved by {@link MantleCloth} and a hat moved by
 * {@link HatSway}, from {@link StrangerData}. Look 0 is the old one, kept only to compare against.
 */
public final class StrangerLooks {
    private StrangerLooks() {}

    public static final int COUNT = 3;
    private static final MantleModels.Shape[] CLOAKS = {StrangerData.CLOAK_1, StrangerData.CLOAK_2, StrangerData.CLOAK_3};

    private static ModelLayerLocation loc(String name) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, name), "main");
    }

    public static ModelLayerLocation cloakLayer(int look) {
        return loc("stranger_cloak_" + look);
    }

    public static ModelLayerLocation hatLayer(int look) {
        return loc("stranger_hat_" + look);
    }

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        for (int i = 1; i <= COUNT; i++) {
            MantleModels.Shape s = CLOAKS[i - 1];
            e.registerLayerDefinition(cloakLayer(i), () -> MantleModels.build(s));
        }
        e.registerLayerDefinition(hatLayer(1), StrangerData::hat1);
        e.registerLayerDefinition(hatLayer(2), StrangerData::hat2);
        e.registerLayerDefinition(hatLayer(3), StrangerData::hat3);
    }

    public static void moveCloak(HumanoidModel<?> m, int look, LivingEntity e, float limbSwing, float amount, float partialTick, float age) {
        MantleCloth.apply(m, CLOAKS[look - 1], e, limbSwing, amount, partialTick, age);
    }
}
