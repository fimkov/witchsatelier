package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.InkwellBlock;
import com.fimkov.witchsatelier.block.InkwellBlockEntity;
import com.fimkov.witchsatelier.item.InkwellItem;
import com.fimkov.witchsatelier.registry.ModBlocks;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The look of the inkwell, block and item, picked by {@link #look} (1 squat bottle, 2 tall ink bottle, 3 open pot with
 * a quill). Each look has a block model and an item model per fill level; the item takes its level from the ink it
 * carries, the block from its state. Temporary switch for the review, the losers are deleted after the pick.
 */
public final class InkwellLook {
    private InkwellLook() {}

    public static volatile int look = 1;
    private static final int LOOKS = 3;

    private static ModelResourceLocation block(int look, int fill) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "block/inkwell_l" + look + "_fill" + fill));
    }

    private static ModelResourceLocation item(int look, int fill) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "item/inkwell_l" + look + "_f" + fill));
    }

    static void registerAdditional(ModelEvent.RegisterAdditional e) {
        for (int l = 1; l <= LOOKS; l++) for (int f = 0; f <= 3; f++) { e.register(block(l, f)); e.register(item(l, f)); }
    }

    static void wrap(ModelEvent.ModifyBakingResult e) {
        BakedModel[][] blocks = new BakedModel[LOOKS + 1][4], items = new BakedModel[LOOKS + 1][4];
        for (int l = 1; l <= LOOKS; l++) for (int f = 0; f <= 3; f++) {
            blocks[l][f] = e.getModels().get(block(l, f));
            items[l][f] = e.getModels().get(item(l, f));
        }
        if (blocks[1][0] == null) return;
        for (BlockState st : ModBlocks.INKWELL.get().getStateDefinition().getPossibleStates())
            e.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(st), (k, m) -> new Placed(m, blocks, st.getValue(InkwellBlock.FILL)));
        ModelResourceLocation inv = ModelResourceLocation.inventory(ResourceLocation.fromNamespaceAndPath(WitchsAtelier.MODID, "inkwell"));
        e.getModels().computeIfPresent(inv, (k, m) -> new Held(m, items));
    }

    private static int clampLook() {
        return Math.max(1, Math.min(LOOKS, look));
    }

    private static final class Placed extends BakedModelWrapper<BakedModel> {
        private final BakedModel[][] models;
        private final int fill;

        Placed(BakedModel original, BakedModel[][] models, int fill) {
            super(original);
            this.models = models;
            this.fill = fill;
        }

        private BakedModel cur() { return models[clampLook()][fill]; }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState st, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType type) {
            return cur().getQuads(st, side, rand, data, type);
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState st, RandomSource rand, ModelData data) {
            return cur().getRenderTypes(st, rand, data);
        }

        @Override
        public TextureAtlasSprite getParticleIcon(ModelData data) {
            return cur().getParticleIcon(data);
        }
    }

    /** The item: its own model only picks the look and the fill, the pick does the rest. */
    private static final class Held extends BakedModelWrapper<BakedModel> {
        private final ItemOverrides overrides;

        Held(BakedModel original, BakedModel[][] items) {
            super(original);
            this.overrides = new ItemOverrides() {
                @Override
                public @Nullable BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed) {
                    var c = InkwellItem.contents(stack);
                    int fill = c == null ? 0 : InkwellBlock.fillFor(c.amount());
                    return items[clampLook()][fill];
                }
            };
        }

        @Override
        public ItemOverrides getOverrides() { return overrides; }
    }
}
