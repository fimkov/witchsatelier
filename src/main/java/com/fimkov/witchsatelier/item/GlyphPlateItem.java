package com.fimkov.witchsatelier.item;

import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.registry.ModComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.List;

/** A Glyph Plate: drawn on in the page screen, then fixed to a block face, where it keeps its spell going. */
public class GlyphPlateItem extends BlockItem {
    public GlyphPlateItem(Block block, Properties props) {
        super(block, props.stacksTo(16));
    }

    /** A plate with one of the grimoire's glyphs already drawn on it. */
    public static ItemStack drawn(ItemStack plate, GlyphLibrary.Recipe recipe, RandomSource rnd) {
        plate.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(GlyphLibrary.draw(recipe, rnd, false, InkType.CONJURING)), 0));
        plate.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return plate;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) PalmQuireItem.clientOpener.accept(hand);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.witchsatelier.glyph_plate.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
