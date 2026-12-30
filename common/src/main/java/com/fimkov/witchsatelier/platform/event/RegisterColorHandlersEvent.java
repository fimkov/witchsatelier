package com.fimkov.witchsatelier.platform.event;

import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.world.level.ItemLike;

public final class RegisterColorHandlersEvent {
    private RegisterColorHandlersEvent() {}

    public interface Block {
        BlockColors getBlockColors();

        void register(BlockColor color, net.minecraft.world.level.block.Block... blocks);
    }

    @FunctionalInterface
    public interface Item {
        void register(ItemColor color, ItemLike... items);
    }
}
