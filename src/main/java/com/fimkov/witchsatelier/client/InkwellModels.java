package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.item.InkwellItem;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import org.jetbrains.annotations.Nullable;

/**
 * The inkwell item has one model per fill level (empty, a third, two thirds, full): the same icon and in-hand model
 * with the ink body as high as the ink it carries. The item's own model only picks among them.
 */
public final class InkwellModels {
    private InkwellModels() {}

    private static ModelResourceLocation level(int fill) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "item/inkwell_f" + fill));
    }

    static void registerAdditional(ModelEvent.RegisterAdditional e) {
        for (int f = 0; f <= 3; f++) e.register(level(f));
    }

    static void wrap(ModelEvent.ModifyBakingResult e) {
        BakedModel[] by = new BakedModel[4];
        for (int f = 0; f <= 3; f++) by[f] = e.getModels().get(level(f));
        if (by[0] == null) return;
        ModelResourceLocation inv = ModelResourceLocation.inventory(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "inkwell"));
        e.getModels().computeIfPresent(inv, (k, m) -> new Held(m, by));
    }

    private static final class Held extends BakedModelWrapper<BakedModel> {
        private final ItemOverrides overrides;

        Held(BakedModel original, BakedModel[] by) {
            super(original);
            this.overrides = new ItemOverrides() {
                @Override
                public @Nullable BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed) {
                    return by[InkwellItem.fillLevel(stack)];
                }
            };
        }

        @Override
        public ItemOverrides getOverrides() { return overrides; }
    }
}
