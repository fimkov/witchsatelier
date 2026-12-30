package com.fimkov.witchsatelier.client;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemModelGenerator;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** The model files' {@code neoforge:separate_transforms}: one model in the hand, another in the inventory. */
public final class SeparateModel extends BlockModel {
    public static final String LOADER = "neoforge:separate_transforms";
    private static final ItemModelGenerator FLAT = new ItemModelGenerator();

    private final BlockModel base;
    private final Map<ItemDisplayContext, BlockModel> perspectives = new EnumMap<>(ItemDisplayContext.class);

    public SeparateModel(BlockModel outer, JsonObject json, JsonDeserializationContext context) {
        super(null, List.of(), Map.of(), outer.hasAmbientOcclusion(), outer.getGuiLight(), outer.getTransforms(), outer.getOverrides());
        base = context.deserialize(json.get("base"), BlockModel.class);
        JsonObject all = json.getAsJsonObject("perspectives");
        for (ItemDisplayContext c : ItemDisplayContext.values()) if (all.has(c.getSerializedName())) perspectives.put(c, context.deserialize(all.get(c.getSerializedName()), BlockModel.class));
    }

    @Override
    public Collection<ResourceLocation> getDependencies() {
        Set<ResourceLocation> all = new HashSet<>(super.getDependencies());
        all.addAll(base.getDependencies());
        perspectives.values().forEach(m -> all.addAll(m.getDependencies()));
        return all;
    }

    @Override
    public void resolveParents(Function<ResourceLocation, UnbakedModel> models) {
        super.resolveParents(models);
        base.resolveParents(models);
        perspectives.values().forEach(m -> m.resolveParents(models));
    }

    @Override
    public BakedModel bake(ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state) {
        Map<ItemDisplayContext, BakedModel> baked = new EnumMap<>(ItemDisplayContext.class);
        perspectives.forEach((c, m) -> baked.put(c, one(m, baker, sprites, state)));
        ItemOverrides overrides = getOverrides().isEmpty() ? ItemOverrides.EMPTY : new ItemOverrides(baker, this, getOverrides());
        return new Baked(one(base, baker, sprites, state), baked, getGuiLight().lightLikeBlock(), overrides);
    }

    @Override
    public BakedModel bake(ModelBaker baker, BlockModel owner, Function<Material, TextureAtlasSprite> sprites, ModelState state, boolean gui3d) {
        return bake(baker, sprites, state);
    }

    private static BakedModel one(BlockModel m, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state) {
        return m.getRootModel() == ModelBakery.GENERATION_MARKER ? FLAT.generateBlockModel(sprites, m).bake(baker, m, sprites, state, false) : m.bake(baker, sprites, state);
    }

    /** One that looks different held, worn and in the inventory. */
    public interface ByPlace extends BakedModel {
        BakedModel in(ItemDisplayContext place);
    }

    private record Baked(BakedModel base, Map<ItemDisplayContext, BakedModel> perspectives, boolean usesBlockLight, ItemOverrides overrides) implements ByPlace {
        @Override
        public BakedModel in(ItemDisplayContext place) { return perspectives.getOrDefault(place, base); }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) { return base.getQuads(state, side, random); }

        @Override
        public boolean useAmbientOcclusion() { return base.useAmbientOcclusion(); }

        @Override
        public boolean isGui3d() { return base.isGui3d(); }

        @Override
        public boolean isCustomRenderer() { return base.isCustomRenderer(); }

        @Override
        public TextureAtlasSprite getParticleIcon() { return base.getParticleIcon(); }

        @Override
        public ItemTransforms getTransforms() { return base.getTransforms(); }

        @Override
        public ItemOverrides getOverrides() { return overrides; }
    }
}
