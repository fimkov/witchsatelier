package com.fimkov.witchsatelier.recipe;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.platform.Reg;
import com.fimkov.witchsatelier.platform.Registrar;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;

public final class ModRecipes {
    private ModRecipes() {}

    public static final Registrar<RecipeSerializer<?>> SERIALIZERS = Registrar.of(Registries.RECIPE_SERIALIZER);

    public static final Reg<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<WitchGrimoireCloning>> WITCH_GRIMOIRE_CLONING =
            SERIALIZERS.register("witch_grimoire_cloning", () -> new SimpleCraftingRecipeSerializer<>(WitchGrimoireCloning::new));
    public static final Reg<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<GlyphArrowRecipe>> GLYPH_ARROW =
            SERIALIZERS.register("glyph_arrow", () -> new SimpleCraftingRecipeSerializer<>(GlyphArrowRecipe::new));
}
