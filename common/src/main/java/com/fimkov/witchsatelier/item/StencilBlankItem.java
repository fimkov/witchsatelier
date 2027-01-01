package com.fimkov.witchsatelier.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** A plain plate of copper, for the stonecutter to make a {@link StencilItem} of. */
public final class StencilBlankItem extends Item {
    public StencilBlankItem(Properties p) {
        super(p);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.witchsatelier.stencil_blank.desc").withStyle(ChatFormatting.DARK_GRAY));
    }
}
