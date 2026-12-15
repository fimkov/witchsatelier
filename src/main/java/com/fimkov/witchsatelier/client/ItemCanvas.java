package com.fimkov.witchsatelier.client;

import com.fimkov.witchsatelier.glyph.page.PageKind;
import com.fimkov.witchsatelier.item.InkPenItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;

public final class ItemCanvas {
    private ItemCanvas() {}

    /**
     * The hand holding something to draw on, when Use in the air should open it: a pen held in the other hand
     * opens any page (shoes and dormant artifacts too, whose own Use does something else); a sheet of paper
     * opens with the pen only carried. Items with their own Use (quire, plate, grimoire) open themselves.
     */
    public static InteractionHand findPage(LocalPlayer p) {
        if (p == null) return null;
        if (p.getMainHandItem().getItem() instanceof InkPenItem && PageKind.of(p.getOffhandItem()) != null) return InteractionHand.OFF_HAND;
        if (p.getOffhandItem().getItem() instanceof InkPenItem && PageKind.of(p.getMainHandItem()) != null) return InteractionHand.MAIN_HAND;
        if (InkPenItem.pagePen(p).isEmpty()) return null;
        if (p.getMainHandItem().is(Items.PAPER)) return InteractionHand.MAIN_HAND;
        if (p.getMainHandItem().isEmpty() && p.getOffhandItem().is(Items.PAPER)) return InteractionHand.OFF_HAND;
        return null;
    }

    public static void open(LocalPlayer p) {
        InteractionHand hand = findPage(p);
        if (hand != null && com.fimkov.witchsatelier.glyph.Underwater.refuses(p)) return;
        if (hand != null) Minecraft.getInstance().setScreen(new PageScreen(hand));
    }
}
