package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.GlyphPicker;
import com.fimkov.witchsatelier.client.GlyphPickerScreen;
import com.fimkov.witchsatelier.client.PageScreen;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The creative glyph stamp, filmed: picked from the slip over the world and stamped three times on a wall, and picked on
 * a Witch Grimoire's page screen and stamped on two of its pages.
 * Named {@code stamp_...}.
 */
final class StampShots {
    private StampShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;
    private static final Vec3 EYE = new Vec3(0.5, 222.62, 0.5);

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("stamp_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        out.add(new VisualCheck.Shot("stamp_wall", 30, StampShots::stageWall, EYE, 180, -8, true, 330, null));
        out.add(new VisualCheck.Shot("stamp_book", 30, StampShots::stageBook, EYE, 180, 10, true, 300, null));
        WitchsAtelier.LOGGER.info("[visualcheck] stamp shots: {}", out.size());
        return out;
    }

    private static ItemStack pen() {
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
        return pen;
    }

    private static net.minecraft.server.level.ServerPlayer witch(ServerLevel l) {
        var p = VisualCheck.player(l.getServer());
        if (p == null) return null;
        p.setGameMode(GameType.CREATIVE);
        p.getInventory().clearContent();
        for (EquipmentSlot s : EquipmentSlot.values()) p.setItemSlot(s, ItemStack.EMPTY);
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.WITCH_HAT.get()));
        return p;
    }

    private static void stageWall(ServerLevel l) {
        VisualCheck.clear(l, BASE, 10);
        VisualCheck.platform(l, BASE, 8);
        for (int x = -6; x <= 6; x++)
            for (int y = 1; y <= 7; y++) l.setBlock(BASE.offset(x, y, -4), Blocks.SMOOTH_STONE.defaultBlockState(), 3);
        l.setDayTime(13200);
        l.setWeatherParameters(12000, 0, false, false);
        var p = witch(l);
        if (p == null) return;
        p.setItemSlot(EquipmentSlot.MAINHAND, pen());
    }

    private static void stageBook(ServerLevel l) {
        VisualCheck.clear(l, BASE, 10);
        VisualCheck.platform(l, BASE, 8);
        l.setDayTime(6000);
        var p = witch(l);
        if (p == null) return;
        ItemStack book = new ItemStack(ModItems.WITCH_GRIMOIRE.get());
        book.set(ModComponents.GLYPH_PAGES.get(), GlyphPages.blank(16));
        p.setItemSlot(EquipmentSlot.MAINHAND, book);
        p.setItemSlot(EquipmentSlot.OFFHAND, pen());
    }

    // ---- the client side ----------------------------------------------------------------------------------------

    /** The wall: the slip opened over the world, a glyph picked, sized with the wheel and stamped; three times, aimed anew. */
    private static final String[] WALL = {"lantern", "beacon_of_birds", "great_lantern"};
    private static final float[] WALL_YAW = {180, 160, 200}, WALL_PITCH = {-10, -18, -18}, WALL_SIZE = {1.6f, 1.2f, 1.2f};

    private static void wallTick(Minecraft mc, int t) {
        var p = mc.player;
        if (p == null || t < 0) return;
        int k = t / 100, at = t % 100;
        if (k >= WALL.length) return;
        if (at == 0) GlyphPicker.disarm();
        // the view turns to the next place on the wall, slowly, as a head turns
        float yaw = WALL_YAW[k], pitch = WALL_PITCH[k];
        float from = k == 0 ? yaw : WALL_YAW[k - 1], fromP = k == 0 ? pitch : WALL_PITCH[k - 1];
        float e = Math.min(1, at / 18f);
        e = e * e * (3 - 2 * e);
        p.setYRot(from + (yaw - from) * e);
        p.setXRot(fromP + (pitch - fromP) * e);
        p.yRotO = p.getYRot();
        p.xRotO = p.getXRot();
        if (at == 22 && mc.screen == null) mc.setScreen(new GlyphPickerScreen());
        if (at == 44 && mc.screen instanceof GlyphPickerScreen s) {
            int[] row = GlyphPicker.debugRow(WALL[k]);
            if (row != null) s.mouseClicked(row[0], row[1], 0);
        }
        // the wheel grows it notch by notch up to its size
        if (at >= 50 && at < 70) GlyphPicker.debugScales(1f, 0.8f + (WALL_SIZE[k] - 0.8f) * (at - 50) / 19f);
        // the last is turned with Ctrl and the wheel before it goes down
        if (k == WALL.length - 1 && at >= 60 && at < 74) GlyphPicker.debugBlockTurn((float) (Math.PI / 4) * (at - 60) / 13f);
        if (at == 0) GlyphPicker.debugBlockTurn(0);
        if (at == 78) KeyMapping.click(mc.options.keyUse.getKey());
    }

    /** The book: the tab opened, a glyph picked, the ghost carried onto the page and stamped; then the next page. */
    private static void bookTick(Minecraft mc, int t) {
        if (t == 2) {
            GlyphPicker.disarm();
            GlyphPicker.debugScales(0.9f, 2f);
            mc.setScreen(new PageScreen(InteractionHand.MAIN_HAND, 0));
        }
        if (!(mc.screen instanceof PageScreen ps)) return;
        int[] tab = GlyphPicker.debugTab();
        String[] glyph = {"pillar_of_flame", "petrification"};
        float[] size = {0.9f, 0.75f};
        for (int k = 0; k < 2; k++) {
            int b = 20 + k * 130;
            if (t == b) ps.debugMouse(tab[0], tab[1]);
            if (t == b + 6) ps.mouseClicked(tab[0], tab[1], 0);
            int[] row = t >= b + 30 && t <= b + 40 ? GlyphPicker.debugRow(glyph[k]) : null;
            if (row != null) ps.debugMouse(row[0], row[1]);
            if (t == b + 40 && row != null) {
                GlyphPicker.debugScales(size[k], 2f);
                ps.mouseClicked(row[0], row[1], 0);
            }
            // the ghost is carried from the slip onto the page and set down a little off the middle
            // the second is turned an eighth round with Ctrl and the wheel on its way
            if (t == b + 2) GlyphPicker.debugPageTurn(0);
            if (k == 1 && t > b + 60 && t <= b + 76 && t % 4 == 0) GlyphPicker.debugPageTurn((float) (Math.PI / 32) * ((t - b - 60) / 4));
            if (t > b + 40 && t <= b + 80) {
                float e = (t - b - 40) / 40f;
                e = e * e * (3 - 2 * e);
                float[] to = {0.05f, -0.02f};
                ps.debugCursor(-1.6f + (to[0] + 1.6f) * e, 0.7f + (to[1] - 0.7f) * e, false);
            }
            if (t == b + 86) {
                ps.debugCursor(0.05f, -0.02f, true);
                ps.debugCursor(0.05f, -0.02f, false);
            }
            if (k == 0 && t == b + 115) ps.debugTurn(1);
        }
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int filmTick) {
        if (mc.options.tutorialStep != net.minecraft.client.tutorial.TutorialSteps.NONE) {
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            mc.getToasts().clear();
        }
        switch (now.name()) {
            case "stamp_wall" -> wallTick(mc, filmTick);
            case "stamp_book" -> bookTick(mc, filmTick);
            default -> {}
        }
    }
}
