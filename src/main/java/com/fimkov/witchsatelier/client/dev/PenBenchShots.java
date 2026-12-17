package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.PenBenchBlockEntity;
import com.fimkov.witchsatelier.client.PageScreen;
import com.fimkov.witchsatelier.client.PenBenchScreen;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.item.PenLook;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The pen-maker's table, filmed and photographed: the table in the world with its blank thinning in the vise, the
 * whittling and putting together on its screen, and a few finished pens held, in the inventory and on a drawing page.
 * Named {@code penbench_...}.
 */
final class PenBenchShots {
    private PenBenchShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;
    private static final BlockPos TABLE = BASE.offset(0, 1, -2);
    private static final Vec3 EYE = new Vec3(0.5, 222.62, 0.5);

    /** Finished pens, each of its own making. */
    static final PenLook[] LOOKS = {
            new PenLook("cherry", shape(1, 0.85f, 0.25f, 0.9f), "gold", "gold", "tassel"),
            new PenLook("dark_oak", shape(2, 0.9f, 0.35f, 0.7f), "iron", "iron", "feather"),
            new PenLook("birch", shape(3, 0.8f, 0.3f, 0.85f), "copper", "leather", "plain"),
            new PenLook("silverwood", shape(1, 0.7f, 0.25f, 0.6f), "gold", "none", "gem"),
            new PenLook("spruce", shape(2, 1f, 0.4f, 1f), "iron", "copper", "feather"),
            new PenLook("mangrove", shape(3, 0.75f, 0.3f, 0.95f), "copper", "gold", "tassel")};

    /** A whittled profile: a grip {@code grip} thick tapering to a point {@code nib} thick, the top {@code top}. */
    static byte[] shape(int kind, float grip, float nib, float top) {
        byte[] b = new byte[PenLook.SAMPLES];
        for (int i = 0; i < b.length; i++) {
            float t = i / (float) (b.length - 1);
            float r = switch (kind) {
                // a long straight taper
                case 1 -> t < 0.3f ? nib + (grip - nib) * t / 0.3f : grip + (top - grip) * (t - 0.3f) / 0.7f;
                // a waisted grip, a swelling above it
                case 2 -> t < 0.25f ? nib + (grip - nib) * t / 0.25f : t < 0.45f ? grip * 0.8f : grip + (top - grip) * (float) Math.sin((t - 0.45f) / 0.55f * Math.PI) * 0.6f + 0.05f;
                // ringed: beads along the body
                default -> t < 0.2f ? nib + (grip - nib) * t / 0.2f : top * (0.75f + 0.25f * (float) Math.abs(Math.sin(t * 18)));
            };
            b[i] = (byte) Math.round(Math.max(PenLook.MIN_RADIUS / 255f, Math.min(1, r)) * 255);
        }
        return b;
    }

    static ItemStack pen(PenLook look) {
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        pen.set(ModComponents.PEN_LOOK.get(), look);
        InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
        return pen;
    }

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("penbench_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        out.add(new VisualCheck.Shot("penbench_table", 40, l -> stageTable(l, true), new Vec3(2.3, 222.9, 0.3), 140, 32, true));
        out.add(new VisualCheck.Shot("penbench_world", 30, l -> stageTable(l, false), new Vec3(1.86, 222.48, -0.22), 140, 32, true, 200,
                PenBenchShots::worldDuring));
        out.add(new VisualCheck.Shot("penbench_whittle", 30, l -> stageTable(l, false), EYE, 180, 40, true, 340, null));
        for (int i = 0; i < 4; i++) {
            int k = i;
            out.add(new VisualCheck.Shot("penbench_held_" + i, 40, l -> stageHeld(l, k), EYE, 180, 10, true));
        }
        out.add(new VisualCheck.Shot("penbench_held_3p", 40, l -> stageHeld(l, 0), EYE, 180, 8, false));
        out.add(new VisualCheck.Shot("penbench_inventory", 40, PenBenchShots::stageInventory, EYE, 180, 10, true));
        out.add(new VisualCheck.Shot("penbench_page", 40, PenBenchShots::stagePage, EYE, 180, 10, true));
        WitchsAtelier.LOGGER.info("[visualcheck] pen bench shots: {}", out.size());
        return out;
    }

    private static ServerPlayer witch(ServerLevel l, GameType mode) {
        var p = VisualCheck.player(l.getServer());
        if (p == null) return null;
        p.setGameMode(mode);
        p.getInventory().clearContent();
        for (EquipmentSlot s : EquipmentSlot.values()) p.setItemSlot(s, ItemStack.EMPTY);
        return p;
    }

    private static void stageTable(ServerLevel l, boolean worked) {
        VisualCheck.clear(l, BASE, 8);
        VisualCheck.platform(l, BASE, 6);
        l.setDayTime(5000);
        l.setWeatherParameters(12000, 0, false, false);
        l.setBlock(TABLE, ModBlocks.PEN_BENCH.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH), 3);
        if (l.getBlockEntity(TABLE) instanceof PenBenchBlockEntity be) {
            be.setBlank(worked ? "cherry" : "");
            if (worked) {
                be.whittle(shape(1, 0.9f, 0.3f, 0.95f));
                for (int i = 0; i < 6; i++) be.whittle(shape(1, 0.85f - i * 0.02f, 0.28f, 0.9f - i * 0.03f));
            }
        }
        witch(l, GameType.CREATIVE);
    }

    /** The blank in the vise thins stroke by stroke, as a player at the table would whittle it. */
    private static void worldDuring(ServerLevel l, Integer tick) {
        if (!(l.getBlockEntity(TABLE) instanceof PenBenchBlockEntity be)) return;
        if (tick == 5) be.setBlank("birch");
        if (tick > 20 && tick % 8 == 0 && tick < 180) {
            float k = (tick - 20) / 160f;
            be.whittle(shape(2, 1 - 0.25f * k, 1 - 0.7f * k, 1 - 0.2f * k));
        }
    }

    private static void stageHeld(ServerLevel l, int k) {
        VisualCheck.clear(l, BASE, 8);
        VisualCheck.platform(l, BASE, 6);
        l.setDayTime(5000);
        var p = witch(l, GameType.CREATIVE);
        if (p == null) return;
        p.setItemSlot(EquipmentSlot.MAINHAND, pen(LOOKS[k]));
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.WITCH_HAT.get()));
    }

    private static void stageInventory(ServerLevel l) {
        stageHeld(l, 0);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.setGameMode(GameType.SURVIVAL);
        // the rest of the pens beside the held one in the hotbar, the table and a plain pen above
        int slot = 0;
        for (int i = 1; i < LOOKS.length; i++) {
            if (slot == p.getInventory().selected) slot++;
            p.getInventory().setItem(slot++, pen(LOOKS[i]));
        }
        p.getInventory().setItem(9, new ItemStack(ModItems.PEN_BENCH.get()));
        p.getInventory().setItem(10, new ItemStack(ModItems.INK_PEN.get()));
    }

    private static void stagePage(ServerLevel l) {
        stageHeld(l, 1);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        ItemStack book = new ItemStack(ModItems.WITCH_GRIMOIRE.get());
        book.set(ModComponents.GLYPH_PAGES.get(), GlyphPages.blank(4));
        p.setItemSlot(EquipmentSlot.OFFHAND, p.getMainHandItem().copy());
        p.setItemSlot(EquipmentSlot.MAINHAND, book);
    }

    // ---- the client side ----------------------------------------------------------------------------------------

    /** A knife stroke: from and to along the blank (0 the top, 1 the nib), how far from the middle (of the full half height), and which side. */
    private record Stroke(float from, float to, float depth, int side) {}

    private static final Stroke[] STROKES = {
            new Stroke(0.45f, 1.02f, 0.85f, -1), new Stroke(0.5f, 1.02f, 0.85f, 1),
            new Stroke(0.62f, 1.02f, 0.66f, -1), new Stroke(0.65f, 1.02f, 0.66f, 1),
            new Stroke(0.78f, 1.02f, 0.5f, -1), new Stroke(0.8f, 1.02f, 0.48f, 1),
            new Stroke(0.12f, 0.36f, 0.8f, -1), new Stroke(0.14f, 0.34f, 0.78f, 1),
            new Stroke(0.88f, 1.02f, 0.4f, -1)};
    private static final int STROKE_AT = 50, STROKE_LEN = 16;

    private static void whittleTick(Minecraft mc, int t) {
        if (t < 0) return;
        if (t == 4) mc.setScreen(new PenBenchScreen(TABLE));
        if (!(mc.screen instanceof PenBenchScreen s)) return;
        float[] b = s.debugBlank();
        float[] wood = s.debugSwatch(0, "cherry");
        // the hand goes to the cherry swatch and sets a blank in the vise
        if (t >= 8 && t <= 26) glide(s, t, 8, 26, b[0] + 40, b[2] + 40, wood[0], wood[1]);
        if (t == 30) click(s, wood);
        int end = STROKE_AT + STROKES.length * STROKE_LEN;
        if (t >= 34 && t < STROKE_AT) {
            Stroke st = STROKES[0];
            glide(s, t, 34, STROKE_AT - 1, wood[0], wood[1], at(b, st.from), b[2] + st.side * st.depth * b[3]);
        }
        if (t >= STROKE_AT && t < end) {
            int k = (t - STROKE_AT) / STROKE_LEN, at = (t - STROKE_AT) % STROKE_LEN;
            Stroke st = STROKES[k];
            float y = b[2] + st.side * st.depth * b[3];
            if (at == 0) {
                s.debugMouse(at(b, st.from), y);
                s.mouseClicked(at(b, st.from), y, 0);
            }
            if (at >= 2 && at <= 11) {
                float e = (at - 2) / 9f;
                e = e * e * (3 - 2 * e);
                s.debugMouse(at(b, st.from) + (at(b, st.to) - at(b, st.from)) * e, y);
            }
            if (at == 12) s.mouseReleased(at(b, st.to), y, 0);
            // back to the start of the next stroke
            if (at >= 13 && k + 1 < STROKES.length) {
                Stroke nx = STROKES[k + 1];
                glide(s, at, 13, STROKE_LEN - 1, at(b, st.to), y, at(b, nx.from), b[2] + nx.side * nx.depth * b[3]);
            }
        }
        // then the parts: a gold nib, a copper band, the knob and tassel; and it is put together
        String[][] parts = {{"1", "gold"}, {"2", "copper"}, {"3", "tassel"}};
        float[] last = {at(b, 1), b[2]};
        for (int i = 0; i < parts.length; i++) {
            int t0 = end + 6 + i * 22;
            float[] sw = s.debugSwatch(Integer.parseInt(parts[i][0]), parts[i][1]);
            if (t >= t0 && t <= t0 + 14) glide(s, t, t0, t0 + 14, last[0], last[1], sw[0], sw[1]);
            if (t == t0 + 17) click(s, sw);
            last = sw;
        }
        int t1 = end + 6 + parts.length * 22;
        float[] btn = s.debugButton();
        if (t >= t1 && t <= t1 + 14) glide(s, t, t1, t1 + 14, last[0], last[1], btn[0], btn[1]);
        if (t == t1 + 18) click(s, btn);
        if (t == t1 + 75) s.onClose();
    }

    private static float at(float[] b, float f) {
        return b[0] + (b[1] - b[0]) * f;
    }

    private static void glide(PenBenchScreen s, int t, int t0, int t1, float x0, float y0, float x1, float y1) {
        float e = Math.min(1, Math.max(0, (t - t0) / (float) Math.max(1, t1 - t0)));
        e = e * e * (3 - 2 * e);
        s.debugMouse(x0 + (x1 - x0) * e, y0 + (y1 - y0) * e);
    }

    private static void click(PenBenchScreen s, float[] at) {
        s.debugMouse(at[0], at[1]);
        s.mouseClicked(at[0], at[1], 0);
        s.mouseReleased(at[0], at[1], 0);
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int filmTick, int timer) {
        if (now.name().endsWith("_3p") && timer <= 30) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        switch (now.name()) {
            case "penbench_whittle" -> whittleTick(mc, filmTick);
            case "penbench_inventory" -> {
                if (mc.player != null && !(mc.screen instanceof InventoryScreen)) mc.setScreen(new InventoryScreen(mc.player));
            }
            case "penbench_page" -> {
                if (mc.player != null && !(mc.screen instanceof PageScreen)) mc.setScreen(new PageScreen(InteractionHand.MAIN_HAND, 0));
                if (mc.screen instanceof PageScreen ps) ps.debugCursor(0.2f, -0.1f, false);
            }
            default -> {}
        }
    }
}
