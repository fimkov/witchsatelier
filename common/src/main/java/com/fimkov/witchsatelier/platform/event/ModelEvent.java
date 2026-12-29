package com.fimkov.witchsatelier.platform.event;

import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

public final class ModelEvent {
    private ModelEvent() {}

    /** Asks for models no block or item has for its own. */
    @FunctionalInterface
    public interface RegisterAdditional {
        void register(ResourceLocation model);
    }

    /** All models are baked and may be exchanged. */
    public interface ModifyBakingResult {
        Map<ModelResourceLocation, BakedModel> getModels();

        /** One asked for in {@link RegisterAdditional}. */
        @Nullable BakedModel additional(ResourceLocation model);
    }
}
