package com.fimkov.witchsatelier.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

import java.util.List;

/** A Drawing Sheet: laid on top of a block, drawn on where it lies; see {@link com.fimkov.witchsatelier.block.DrawingSheetBlock}. */
public class DrawingSheetItem extends BlockItem {
    public DrawingSheetItem(Block block, Properties props) {
        super(block, props.stacksTo(16));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.witchsatelier.drawing_sheet.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
