package com.fimkov.witchsatelier.check;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.CreativeModeTab;

/** Turns the creative inventory to a tab. */
final class Tabs {
    private Tabs() {}

    static void open(Screen screen, CreativeModeTab tab) {
        ((net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen) (CreativeModeInventoryScreen) screen).setSelectedItemGroup(tab);
    }
}
