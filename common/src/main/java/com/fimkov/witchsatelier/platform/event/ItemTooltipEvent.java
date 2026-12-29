package com.fimkov.witchsatelier.platform.event;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import java.util.List;

public final class ItemTooltipEvent {
    private final ItemStack itemStack;
    private final List<Component> toolTip;

    public ItemTooltipEvent(ItemStack itemStack, List<Component> toolTip) {
        this.itemStack = itemStack;
        this.toolTip = toolTip;
    }

    public ItemStack getItemStack() { return itemStack; }

    public List<Component> getToolTip() { return toolTip; }
}
