package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.block.InkwellBlock;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.ink.LoadedInk;
import com.fimkov.witchsatelier.item.InkwellItem;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The inkwell at every fill level: its icon, placed on grass, and held. Shots inkwell_icons, inkwell_placed, inkwell_held_f<N>. */
final class InkwellShots {
    private InkwellShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;
    private static final int[] AMOUNT = {0, 500, 2000, 4096};
    private static final InkType[] ICON_INKS = {InkType.CONJURING, InkType.INVISIBLE, InkType.SEARED, InkType.BLOOD};

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("inkwell_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        out.add(new VisualCheck.Shot("inkwell_icons", 40, InkwellShots::stage, new Vec3(0.5, 222.62, 0.5), 180, 10, true));
        out.add(new VisualCheck.Shot("inkwell_placed_far", 34, l -> row(l, 3.0), new Vec3(0.5, 222.62, 3.0), 180, 24, false));
        out.add(new VisualCheck.Shot("inkwell_placed", 34, l -> row(l, 3.0), new Vec3(0.5, 223.2, 4.4), 180, 32, false));
        for (int f = 0; f <= 3; f++) {
            int k = f;
            out.add(new VisualCheck.Shot("inkwell_held_f" + f, 30, l -> hold(l, k, InkType.CONJURING, false), new Vec3(0.5, 222.62, 0.5), 180, 10, true));
        }
        out.add(new VisualCheck.Shot("inkwell_held_blood", 30, l -> hold(l, 3, InkType.BLOOD, false), new Vec3(0.5, 222.62, 0.5), 180, 10, true));
        out.add(new VisualCheck.Shot("inkwell_3p_f3", 34, l -> hold(l, 3, InkType.LASTING, true), new Vec3(0.5, 222.62, 0.5), 180, 8, false));
        out.add(new VisualCheck.Shot("inkwell_3p_f1", 34, l -> hold(l, 1, InkType.LASTING, true), new Vec3(0.5, 222.62, 0.5), 180, 8, false));
        return out;
    }

    private static void stage(ServerLevel l) {
        VisualCheck.clear(l, BASE, 10);
        VisualCheck.platform(l, BASE, 8);
        l.setDayTime(6000);
        l.setWeatherParameters(12000, 0, false, false);
    }

    /** Four wells in a row at the four fill levels, conjuring, and behind them one of each other fill with other inks. */
    private static void row(ServerLevel l, double z) {
        stage(l);
        for (int x = -4; x <= 4; x++) for (int dz = 0; dz <= 3; dz++) l.setBlock(BASE.offset(x, 0, dz), Blocks.GRASS_BLOCK.defaultBlockState(), 3);
        var p = VisualCheck.player(l.getServer());
        if (p != null) p.getInventory().clearContent();
        for (int f = 0; f < 4; f++) {
            l.setBlock(BASE.offset(f - 2, 1, 2), ModBlocks.INKWELL.get().defaultBlockState().setValue(InkwellBlock.FILL, f), 3);
            l.setBlock(BASE.offset(f - 2, 1, 1), ModBlocks.INKWELL.get().defaultBlockState().setValue(InkwellBlock.FILL, Math.max(1, f)).setValue(InkwellBlock.INK, ICON_INKS[f]), 3);
        }
    }

    private static void hold(ServerLevel l, int fill, InkType ink, boolean thirdPerson) {
        stage(l);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().clearContent();
        ItemStack well = new ItemStack(ModItems.INKWELL.get());
        if (fill > 0) InkwellItem.setContents(well, new LoadedInk(ink, AMOUNT[fill]));
        p.setItemSlot(EquipmentSlot.MAINHAND, well);
        if (thirdPerson) p.setItemSlot(EquipmentSlot.OFFHAND, well.copy());
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        if (timer <= 30) mc.options.fov().set(70);
        if (now.name().startsWith("inkwell_3p") && timer <= 30) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        if (now.name().equals("inkwell_icons")) {
            if (timer == 20) mc.setScreen(new Icons());
        } else if (mc.screen != null) mc.setScreen(null);
    }

    /** Every fill level (columns) for four inks (rows), on inventory-grey slots. */
    private static final class Icons extends Screen {
        Icons() { super(Component.empty()); }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            g.fill(0, 0, width, height, 0xFF303036);
            float cell = Math.min(width / 6f, height / 5f);
            float k = cell / 18f;
            for (int r = 0; r < ICON_INKS.length; r++) for (int f = 0; f <= 3; f++) {
                g.pose().pushPose();
                g.pose().translate(cell * (f + 1), cell * (r + 0.5f), 0);
                g.pose().scale(k, k, 1);
                g.fill(0, 0, 18, 18, 0xFF373737);
                g.fill(0, 0, 17, 17, 0xFF8B8B8B);
                g.fill(17, 0, 18, 18, 0xFFFFFFFF);
                g.fill(0, 17, 18, 18, 0xFFFFFFFF);
                g.fill(1, 1, 17, 17, 0xFF8B8B8B);
                ItemStack s = new ItemStack(ModItems.INKWELL.get());
                if (f > 0) InkwellItem.setContents(s, new LoadedInk(ICON_INKS[r], AMOUNT[f]));
                g.renderItem(s, 1, 1);
                g.pose().popPose();
            }
        }

        @Override
        public boolean isPauseScreen() { return false; }
    }
}
