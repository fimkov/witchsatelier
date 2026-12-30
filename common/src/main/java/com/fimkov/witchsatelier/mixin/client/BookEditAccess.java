package com.fimkov.witchsatelier.mixin.client;

import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BookEditScreen.class)
public interface BookEditAccess {
    @Accessor("currentPage")
    int witchsatelier$currentPage();
}
