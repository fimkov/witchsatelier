package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.block.InkwellBlock;
import com.fimkov.witchsatelier.client.InkwellLook;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.ink.LoadedInk;
import com.fimkov.witchsatelier.item.InkwellItem;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The inkwell's looks, placed on grass and held, for a review: shots inkwell_l1_..., _l2_..., _l3_.... */
final class InkwellShots {
    private InkwellShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("inkwell_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        for (int look = 1; look <= 3; look++) {
            int k = look;
            String n = "inkwell_l" + look + "_";
            // as the player sees it: one well on the grass a few blocks off, then close up
            out.add(new VisualCheck.Shot(n + "far", 34, l -> row(l, k, false), new Vec3(0.5, 222.62, 3.0), 180, 24, false));
            out.add(new VisualCheck.Shot(n + "close", 34, l -> row(l, k, false), new Vec3(0.5, 222.2, 1.6), 180, 38, false));
            out.add(new VisualCheck.Shot(n + "levels", 34, l -> row(l, k, true), new Vec3(0.5, 223.4, 3.6), 180, 36, false));
            out.add(new VisualCheck.Shot(n + "inks", 34, l -> row(l, k, false), new Vec3(0.5, 223.0, 5.6), 180, 28, false));
            out.add(new VisualCheck.Shot(n + "main", 30, l -> hold(l, k, true, InkType.CONJURING), new Vec3(0.5, 222.62, 0.5), 180, 10, true));
            out.add(new VisualCheck.Shot(n + "main_blood", 30, l -> hold(l, k, true, InkType.BLOOD), new Vec3(0.5, 222.62, 0.5), 180, 10, true));
            out.add(new VisualCheck.Shot(n + "empty", 30, l -> hold(l, k, true, null), new Vec3(0.5, 222.62, 0.5), 180, 10, true));
            out.add(new VisualCheck.Shot(n + "3p", 34, l -> hold(l, k, false, InkType.LASTING), new Vec3(0.5, 222.62, 0.5), 180, 8, false));
        }
        return out;
    }

    /** Seven inks at full, in a row along x, and behind them the four fill levels (or when {@code levels}, only those, large). */
    private static void row(ServerLevel l, int look, boolean levels) {
        InkwellLook.look = look;
        VisualCheck.clear(l, BASE, 10);
        VisualCheck.platform(l, BASE, 8);
        l.setDayTime(6000);
        l.setWeatherParameters(12000, 0, false, false);
        for (int x = -4; x <= 4; x++) l.setBlock(BASE.offset(x, 0, 0), Blocks.GRASS_BLOCK.defaultBlockState(), 3);
        for (int x = -4; x <= 4; x++) for (int z = 1; z <= 3; z++) l.setBlock(BASE.offset(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState(), 3);
        var p = VisualCheck.player(l.getServer());
        if (p != null) p.getInventory().clearContent();
        if (!levels) {
            InkType[] ink = InkType.values();
            for (int i = 0; i < ink.length; i++)
                l.setBlock(BASE.offset(i - 3, 1, 3), ModBlocks.INKWELL.get().defaultBlockState().setValue(InkwellBlock.FILL, 3).setValue(InkwellBlock.INK, ink[i]), 3);
            l.setBlock(BASE.offset(0, 1, 0), ModBlocks.INKWELL.get().defaultBlockState().setValue(InkwellBlock.FILL, 3), 3);
        }
        if (levels) for (int f = 0; f < 4; f++)
            l.setBlock(BASE.offset(f - 1, 1, 2), ModBlocks.INKWELL.get().defaultBlockState().setValue(InkwellBlock.FILL, f), 3);
    }

    private static void hold(ServerLevel l, int look, boolean first, InkType ink) {
        InkwellLook.look = look;
        VisualCheck.clear(l, BASE, 10);
        VisualCheck.platform(l, BASE, 8);
        l.setDayTime(6000);
        l.setWeatherParameters(12000, 0, false, false);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().clearContent();
        ItemStack well = new ItemStack(ModItems.INKWELL.get());
        if (ink != null) InkwellItem.setContents(well, new LoadedInk(ink, 4096));
        p.setItemSlot(EquipmentSlot.MAINHAND, well);
        if (!first) p.setItemSlot(EquipmentSlot.OFFHAND, well.copy());
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        if (mc.screen != null) mc.setScreen(null);
        if (timer <= 30) mc.options.fov().set(70);
        if (now.name().endsWith("_3p") && timer <= 30) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
    }
}
