package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.block.DrawingSheetBlock;
import com.fimkov.witchsatelier.block.DrawingSheetBlockEntity;
import com.fimkov.witchsatelier.client.PageScreen;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The Drawing Sheet: lying on a desk with a glyph on it (and a blank one beside it), and opened to draw on. */
final class SheetShots {
    private SheetShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;
    static final BlockPos SHEET = BASE.offset(0, 2, 0);

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("sheet_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        out.add(new VisualCheck.Shot("sheet_desk", 40, SheetShots::stage, new Vec3(1.0, 224.9, 3.2), 170, 42, false));
        out.add(new VisualCheck.Shot("sheet_close", 40, SheetShots::stage, new Vec3(0.5, 224.0, 1.6), 180, 62, false));
        out.add(new VisualCheck.Shot("sheet_draw", 40, SheetShots::stage, new Vec3(0.5, 224.0, 1.6), 180, 62, true));
        // rubbing out: a right-drag across the ring and a sign, the brush still down, the hand and its circle on show
        out.add(new VisualCheck.Shot("sheet_rub", 50, SheetShots::stage, new Vec3(0.5, 224.0, 1.6), 180, 62, true));
        // the rag cursor's looks, side by side for a pick: inked ring, linen, smudge; and a bigger rag
        for (String look : new String[]{"ring", "cloth", "smudge", "big"})
            out.add(new VisualCheck.Shot("sheet_rub_" + look, 50, SheetShots::stage, new Vec3(0.5, 224.0, 1.6), 180, 62, true));
        return out;
    }

    private static void stage(ServerLevel l) {
        VisualCheck.clear(l, BASE, 10);
        VisualCheck.platform(l, BASE, 8);
        for (int x = 0; x <= 1; x++) l.setBlock(BASE.offset(x, 1, 0), Blocks.SPRUCE_PLANKS.defaultBlockState(), 3);
        l.setBlock(BASE.offset(0, 1, 1), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH), 3);
        l.setBlock(SHEET, ModBlocks.DRAWING_SHEET.get().defaultBlockState().setValue(DrawingSheetBlock.FACING, Direction.NORTH), 3);
        if (l.getBlockEntity(SHEET) instanceof DrawingSheetBlockEntity be)
            be.setPage(GlyphLibrary.draw(GlyphLibrary.byName("lantern"), RandomSource.create(5), false, InkType.CONJURING));
        l.setBlock(SHEET.east(), ModBlocks.DRAWING_SHEET.get().defaultBlockState().setValue(DrawingSheetBlock.FACING, Direction.NORTH), 3);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().clearContent();
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
        p.getInventory().setItem(9, pen);
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        boolean rub = now.name().startsWith("sheet_rub");
        if (rub && timer == 21) {
            String look = now.name().substring(Math.min(now.name().length(), 10));
            PageScreen.rubLook = look.equals("cloth") ? 1 : look.equals("smudge") ? 2 : 0;
            PageScreen.debugRubRadius(look.equals("big") ? 0.2f : 0.09f);
        }
        if ((now.name().equals("sheet_draw") || rub) && timer == 20 && !(mc.screen instanceof PageScreen)) mc.setScreen(new PageScreen(SHEET));
        if (rub && timer == 12 && mc.screen instanceof PageScreen ps) {
            ps.debugRub(new float[]{-0.95f, 0.35f, -0.75f, 0.3f, -0.55f, 0.22f, -0.38f, 0.12f, -0.25f, 0.02f});
        }
    }
}
