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
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The pen-maker's table, filmed: its screen opening, the pen turned in the light, whittled and built up from several
 * sides, parts fitted, slid and taken off, and the pen finished; the table in the world; and finished pens held.
 * Named {@code penbench_...}.
 */
final class PenBenchShots {
    private PenBenchShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;
    private static final BlockPos TABLE = BASE.offset(0, 1, -2);
    private static final Vec3 EYE = new Vec3(0.5, 222.62, 0.5);

    /** Finished pens, each of its own making. */
    static final PenLook[] LOOKS = {
            new PenLook("cherry", shape(1, 0.85f, 0.25f, 0.9f, false), "gold", "gold", "tassel", 0.04f),
            new PenLook("dark_oak", shape(2, 0.9f, 0.35f, 0.7f, true), "iron", "iron", "feather", 0.3f),
            new PenLook("birch", shape(3, 0.8f, 0.3f, 0.85f, false), "copper", "leather", "plain", 0.12f),
            new PenLook("silverwood", shape(1, 0.7f, 0.2f, 0.6f, true), "gold", "none", "gem", 0.04f),
            new PenLook("spruce", shape(2, 1f, 0.4f, 1f, false), "iron", "copper", "feather", 0.5f),
            new PenLook("mangrove", shape(3, 0.75f, 0.3f, 0.95f, false), "copper", "gold", "tassel", 0.2f)};

    /** A shaped profile: a grip {@code grip} thick tapering to a point {@code nib} thick, the top {@code top}; {@code flat} flattens the grip on two faces. */
    static byte[] shape(int kind, float grip, float nib, float top, boolean flat) {
        byte[] b = new byte[PenLook.SAMPLES];
        for (int i = 0; i < b.length; i++) {
            float t = i / (float) (b.length - 1);
            float r = switch (kind) {
                case 1 -> t < 0.3f ? nib + (grip - nib) * t / 0.3f : grip + (top - grip) * (t - 0.3f) / 0.7f;
                case 2 -> t < 0.25f ? nib + (grip - nib) * t / 0.25f : t < 0.45f ? grip * 0.8f
                        : grip + (top - grip) * (float) Math.sin((t - 0.45f) / 0.55f * Math.PI) * 0.6f + 0.05f;
                default -> t < 0.2f ? nib + (grip - nib) * t / 0.2f : top * (0.75f + 0.25f * (float) Math.abs(Math.sin(t * 18)));
            };
            b[i] = (byte) Math.round(Math.max(PenLook.MIN_RADIUS / 255f, Math.min(1, r)) * 255);
        }
        byte[] all = PenLook.round(b);
        if (flat) for (int i = 3; i < 10; i++) {
            all[2 * PenLook.SAMPLES + i] = (byte) Math.max(PenLook.MIN_RADIUS, Byte.toUnsignedInt(all[2 * PenLook.SAMPLES + i]) * 55 / 100);
            all[3 * PenLook.SAMPLES + i] = (byte) Math.max(PenLook.MIN_RADIUS, Byte.toUnsignedInt(all[3 * PenLook.SAMPLES + i]) * 55 / 100);
        }
        return all;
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
        out.add(new VisualCheck.Shot("penbench_table", 40, l -> stageTable(l, 1), new Vec3(2.3, 222.9, 0.3), 140, 32, true));
        out.add(new VisualCheck.Shot("penbench_open", 30, l -> stageTable(l, 1), EYE, 180, 40, true, 130, null));
        out.add(new VisualCheck.Shot("penbench_rotate", 30, l -> stageTable(l, 2), EYE, 180, 40, true, 200, null));
        out.add(new VisualCheck.Shot("penbench_shape", 30, l -> stageTable(l, 0), EYE, 180, 40, true, 420, null));
        out.add(new VisualCheck.Shot("penbench_parts", 30, l -> stageTable(l, 1), EYE, 180, 40, true, 360, null));
        out.add(new VisualCheck.Shot("penbench_finish", 30, l -> stageTable(l, 2), EYE, 180, 40, true, 150, null));
        for (int i = 0; i < 4; i++) {
            int k = i;
            out.add(new VisualCheck.Shot("penbench_held_" + i, 40, l -> stageHeld(l, k), EYE, 180, 10, true));
        }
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

    /** The table, with: 0 nothing in the vise, 1 a shaped cherry blank, 2 a shaped blank with its parts fitted. */
    private static void stageTable(ServerLevel l, int state) {
        VisualCheck.clear(l, BASE, 8);
        VisualCheck.platform(l, BASE, 6);
        l.setDayTime(5000);
        l.setWeatherParameters(12000, 0, false, false);
        l.setBlock(TABLE, ModBlocks.PEN_BENCH.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH), 3);
        if (l.getBlockEntity(TABLE) instanceof PenBenchBlockEntity be) {
            be.setBlank("");
            if (state > 0) {
                be.setBlank("cherry");
                be.whittle(shape(1, 0.9f, 0.3f, 0.95f, false));
                for (int i = 0; i < 6; i++) be.whittle(shape(1, 0.85f - i * 0.02f, 0.28f, 0.9f - i * 0.03f, i > 3));
            }
            if (state > 1) {
                be.setPart(0, "gold", 0);
                be.setPart(1, "copper", 0.08f);
                be.setPart(2, "tassel", 0);
            }
        }
        witch(l, GameType.CREATIVE);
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

    private static PenBenchScreen open(Minecraft mc, int t, int at) {
        if (t == at && !(mc.screen instanceof PenBenchScreen)) mc.setScreen(new PenBenchScreen(TABLE));
        return mc.screen instanceof PenBenchScreen s ? s : null;
    }

    private static float smooth(float e) {
        e = Math.max(0, Math.min(1, e));
        return e * e * (3 - 2 * e);
    }

    private static void glide(PenBenchScreen s, int t, int t0, int t1, float[] a, float[] b) {
        float e = smooth((t - t0) / (float) Math.max(1, t1 - t0));
        s.debugMouse(a[0] + (b[0] - a[0]) * e, a[1] + (b[1] - a[1]) * e);
    }

    /** The screen opening on the table's blank; the hand wanders over the pen. */
    private static void openTick(Minecraft mc, int t) {
        PenBenchScreen s = open(mc, t, 12);
        if (s == null) return;
        float[] c = s.debugCentre();
        if (t > 40) s.debugMouse(c[0] + (float) Math.sin((t - 40) * 0.05) * 60, c[1] - 30 + (float) Math.cos((t - 40) * 0.04) * 12);
    }

    /** Turned with the right button: a slow drag, a quick flick that spins on and settles. */
    private static void rotateTick(Minecraft mc, int t) {
        PenBenchScreen s = open(mc, t, 4);
        if (s == null) return;
        float[] c = s.debugCentre();
        if (t == 20) {
            s.debugMouse(c[0] - 40, c[1]);
            s.mouseClicked(c[0] - 40, c[1], 1);
        }
        if (t > 20 && t <= 70) s.debugMouse(c[0] - 40 + (t - 20) * 1.6f, c[1] + (float) Math.sin((t - 20) * 0.08) * 20);
        if (t == 71) s.mouseReleased(c[0] + 40, c[1], 1);
        if (t == 90) {
            s.debugMouse(c[0], c[1] - 50);
            s.mouseClicked(c[0], c[1] - 50, 1);
        }
        if (t > 90 && t <= 96) s.debugMouse(c[0], c[1] - 50 + (t - 90) * 9);
        if (t == 96) s.mouseReleased(c[0], c[1] + 4, 1);
        if (t == 150) s.mouseScrolled(c[0], c[1], 0, 2);
        if (t == 175) s.mouseScrolled(c[0], c[1], 0, -2);
    }

    /** A cherry blank set, whittled round down to a taper, turned, flattened on one face at the grip, and built back up a little. */
    private static void shapeTick(Minecraft mc, int t) {
        PenBenchScreen s = open(mc, t, 4);
        if (s == null) return;
        float[] c = s.debugCentre();
        float[] wood = s.debugWood("cherry");
        if (t == 10) s.debugMouse(c[0], c[1]);
        if (t > 10 && t <= 24) glide(s, t, 10, 24, c, wood);
        if (t == 28) {
            s.mouseClicked(wood[0], wood[1], 0);
            s.mouseReleased(wood[0], wood[1], 0);
        }
        if (t == 50) s.debugTurn(new Quaternionf().rotateX(0.42f).rotateZ((float) Math.toRadians(-90)));
        // round whittling: three passes down the nib end, along the top face as seen
        int[][] passes = {{60, 100}, {104, 144}, {148, 178}};
        float[][] span = {{0.02f, 0.45f}, {0.02f, 0.3f}, {0.55f, 0.95f}};
        for (int i = 0; i < passes.length; i++) {
            int a = passes[i][0], b = passes[i][1];
            if (t >= a - 3 && t <= b) {
                float e = smooth((t - a) / (float) (b - a));
                float along = span[i][0] + (span[i][1] - span[i][0]) * (i == 1 ? 1 - e : e);
                float[] at = s.debugBody(along, 2);
                s.debugMouse(at[0], at[1]);
                if (t == a) s.mouseClicked(at[0], at[1], 0);
                if (t == b) s.mouseReleased(at[0], at[1], 0);
            }
        }
        // turned a quarter round with the right button
        if (t == 190) {
            s.debugMouse(c[0], c[1] - 40);
            s.mouseClicked(c[0], c[1] - 40, 1);
        }
        if (t > 190 && t <= 215) s.debugMouse(c[0], c[1] - 40 + (t - 190) * 2.2f);
        if (t == 216) s.mouseReleased(c[0], c[1] + 15, 1);
        // one face: the grip flattened
        if (t == 240) s.keyPressed(GLFW.GLFW_KEY_R, 0, 0);
        if (t >= 250 && t <= 300) {
            float e = smooth((t - 250) / 50f);
            float[] at = s.debugBody(0.2f + 0.25f * (float) Math.sin(e * Math.PI), 2);
            s.debugMouse(at[0], at[1]);
            if (t == 250) s.mouseClicked(at[0], at[1], 0);
            if (t == 300) s.mouseReleased(at[0], at[1], 0);
        }
        // the build-up tool lays a swelling back on near the top, round
        if (t == 320) s.keyPressed(GLFW.GLFW_KEY_TAB, 0, 0);
        if (t == 326) s.keyPressed(GLFW.GLFW_KEY_R, 0, 0);
        if (t >= 335 && t <= 375) {
            float[] at = s.debugBody(0.72f, 2);
            s.debugMouse(at[0], at[1]);
            if (t == 335) s.mouseClicked(at[0], at[1], 0);
            if (t == 375) s.mouseReleased(at[0], at[1], 0);
        }
    }

    /** A nib, a band and a feather dragged on; the band slid down; the feather dragged off and a tassel fitted. */
    private static void partsTick(Minecraft mc, int t) {
        PenBenchScreen s = open(mc, t, 4);
        if (s == null) return;
        float[] c = s.debugCentre();
        record Drag(int at, int group, String id, int target, float along) {}
        Drag[] drags = {new Drag(20, 0, "gold", 0, 0), new Drag(80, 1, "copper", 1, 0.35f), new Drag(140, 2, "feather", 2, 0),
                new Drag(290, 2, "tassel", 2, 0)};
        for (Drag d : drags) {
            float[] from = s.debugTray(d.group, d.id);
            float[] to = d.target == 1 ? s.debugBody(d.along, 2) : s.debugPartOnPen(d.target);
            if (t == d.at) {
                s.debugMouse(from[0], from[1]);
                s.mouseClicked(from[0], from[1], 0);
            }
            if (t > d.at && t <= d.at + 30) glide(s, t, d.at, d.at + 30, from, to);
            if (t == d.at + 34) s.mouseReleased(to[0], to[1], 0);
        }
        // the band picked and slid towards the nib
        if (t == 200) {
            float[] b = s.debugPartOnPen(1);
            s.debugMouse(b[0], b[1]);
            s.mouseClicked(b[0], b[1], 0);
        }
        if (t > 200 && t <= 225) {
            float[] b = s.debugPartOnPen(1), to = s.debugBody(0.1f, 2);
            glide(s, t, 200, 225, b, to);
        }
        if (t == 226) {
            float[] to = s.debugBody(0.1f, 2);
            s.mouseReleased(to[0], to[1], 0);
        }
        // the feather picked and dragged off the pen
        if (t == 240) {
            float[] e = s.debugPartOnPen(2);
            s.debugMouse(e[0], e[1]);
            s.mouseClicked(e[0], e[1], 0);
        }
        if (t > 240 && t <= 268) {
            float[] e = s.debugPartOnPen(2);
            glide(s, t, 240, 268, e, new float[]{c[0] - 60, c[1] + 90});
        }
        if (t == 270) s.mouseReleased(c[0] - 60, c[1] + 90, 0);
    }

    /** Finished: the hero turn in the warm light, and the pen in hand. */
    private static void finishTick(Minecraft mc, int t) {
        PenBenchScreen s = open(mc, t, 4);
        if (s == null) return;
        float[] f = s.debugFinish();
        float[] c = s.debugCentre();
        if (t == 8) s.debugMouse(c[0], c[1]);
        if (t > 8 && t <= 26) glide(s, t, 8, 26, c, f);
        if (t == 30) {
            s.mouseClicked(f[0], f[1], 0);
            s.mouseReleased(f[0], f[1], 0);
        }
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int filmTick, int timer) {
        if (mc.player != null && mc.player.getInventory().selected != 0 && now.name().startsWith("penbench_")) mc.player.getInventory().selected = 0;
        // no glyph left on the pen from the stamp's films
        if (com.fimkov.witchsatelier.client.GlyphPicker.chosen() != null) com.fimkov.witchsatelier.client.GlyphPicker.disarm();
        // no tutorial toasts over the films
        if (mc.options.tutorialStep != net.minecraft.client.tutorial.TutorialSteps.NONE) {
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            mc.getToasts().clear();
        }
        if (mc.options.fov().get() != 70) mc.options.fov().set(70);
        switch (now.name()) {
            case "penbench_open" -> openTick(mc, filmTick);
            case "penbench_rotate" -> rotateTick(mc, filmTick);
            case "penbench_shape" -> shapeTick(mc, filmTick);
            case "penbench_parts" -> partsTick(mc, filmTick);
            case "penbench_finish" -> finishTick(mc, filmTick);
            case "penbench_inventory" -> {
                if (mc.player != null && !(mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen))
                    mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
            }
            case "penbench_page" -> {
                if (mc.player != null && !(mc.screen instanceof PageScreen)) mc.setScreen(new PageScreen(InteractionHand.MAIN_HAND, 0));
                if (mc.screen instanceof PageScreen ps) ps.debugCursor(0.2f, -0.1f, false);
            }
            default -> {}
        }
    }
}
