package com.fimkov.witchsatelier.recipe;

import com.fimkov.witchsatelier.item.attire.ReinforcedSoles;
import com.fimkov.witchsatelier.registry.ModItems;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

/**
 * Reinforces the soles of any shoes: a shaped recipe like any other in the book and in JEI or EMI, but the shoes
 * come out of it as they went in, glyph, enchantments, trim, dye and wear and all, only with reinforced soles.
 * Shoes already reinforced do not take it again.
 */
public class ReinforcedSolesRecipe extends ShapedRecipe {
    public ReinforcedSolesRecipe(ShapedRecipe shape) {
        super(shape.getGroup(), shape.category(), shape.pattern, shape.getResultItem(null), shape.showNotification());
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        if (!super.matches(input, level)) return false;
        ItemStack boots = boots(input);
        return !boots.isEmpty() && !ReinforcedSoles.on(boots);
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack boots = boots(input);
        return boots.isEmpty() || ReinforcedSoles.on(boots) ? ItemStack.EMPTY : ReinforcedSoles.reinforce(boots);
    }

    private static ItemStack boots(CraftingInput input) {
        ItemStack found = ItemStack.EMPTY;
        for (int i = 0; i < input.size(); i++) {
            ItemStack st = input.getItem(i);
            if (st.isEmpty() || com.fimkov.witchsatelier.glyph.page.PageKind.of(st) != com.fimkov.witchsatelier.glyph.page.PageKind.BOOTS) continue;
            if (!found.isEmpty()) return ItemStack.EMPTY;
            found = st;
        }
        return found;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.REINFORCED_SOLES.get();
    }

    public static final class Serializer implements RecipeSerializer<ReinforcedSolesRecipe> {
        private static final MapCodec<ReinforcedSolesRecipe> CODEC = ShapedRecipe.Serializer.CODEC.xmap(ReinforcedSolesRecipe::new, r -> r);
        private static final StreamCodec<RegistryFriendlyByteBuf, ReinforcedSolesRecipe> STREAM_CODEC =
                ShapedRecipe.Serializer.STREAM_CODEC.map(ReinforcedSolesRecipe::new, r -> r);

        @Override
        public MapCodec<ReinforcedSolesRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ReinforcedSolesRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
