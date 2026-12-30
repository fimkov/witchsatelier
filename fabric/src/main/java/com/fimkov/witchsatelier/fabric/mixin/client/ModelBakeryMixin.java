package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.fabric.FabricEvents;
import com.fimkov.witchsatelier.platform.event.ModelEvent;
import java.util.Map;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelBakery.class)
abstract class ModelBakeryMixin {
    @Shadow @Final private Map<ModelResourceLocation, BakedModel> bakedTopLevelModels;

    @Inject(method = "bakeModels", at = @At("TAIL"))
    private void witchsatelier$baked(CallbackInfo ci) {
        FabricEvents.tell(ModelEvent.ModifyBakingResult.class, new ModelEvent.ModifyBakingResult() {
            @Override
            public Map<ModelResourceLocation, BakedModel> getModels() { return bakedTopLevelModels; }

            @Override
            public @Nullable BakedModel additional(ResourceLocation model) {
                return bakedTopLevelModels.get(new ModelResourceLocation(model, "fabric_resource"));
            }
        });
    }
}
