package com.fimkov.witchsatelier.fabric.mixin.client;

import com.fimkov.witchsatelier.client.SeparateModel;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.lang.reflect.Type;
import net.minecraft.client.renderer.block.model.BlockModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockModel.Deserializer.class)
abstract class BlockModelMixin {
    @ModifyReturnValue(method = "deserialize(Lcom/google/gson/JsonElement;Ljava/lang/reflect/Type;Lcom/google/gson/JsonDeserializationContext;)Lnet/minecraft/client/renderer/block/model/BlockModel;", at = @At("RETURN"))
    private BlockModel witchsatelier$separate(BlockModel model, JsonElement json, Type type, JsonDeserializationContext context) {
        var all = json.getAsJsonObject();
        boolean ours = all.has("loader") && all.has("base") && all.has("perspectives") && all.get("loader").getAsString().equals(SeparateModel.LOADER);
        return ours ? new SeparateModel(model, all, context) : model;
    }
}
