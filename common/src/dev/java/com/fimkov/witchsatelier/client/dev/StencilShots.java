package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.PageScreen;
import com.fimkov.witchsatelier.client.StencilGuide;
import com.fimkov.witchsatelier.gametest.GlyphSketch;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.item.InkPenItem;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Stencils ("stencil_" shots): a glyph done with them on the floor, a page with one, and the stonecutter that cuts them. */
final class StencilShots {
    private StencilShots() {}

    private static final BlockPos B = VisualCheck.BASE;
    private static final Vec3 EYE = new Vec3(0.5, 222.62, 0.5), MID = new Vec3(0.5, 221, -1.0);
    private static final SurfacePlane FLOOR = SurfacePlane.of(B, Direction.UP);
    private static final double RING = 1.25;

    static void add(List<VisualCheck.Shot> out) {
        out.add(new VisualCheck.Shot("film_stencil_floor", 40, StencilShots::floor, EYE, 180, 47, true, 620, null));
        out.add(new VisualCheck.Shot("film_stencil_page", 40, StencilShots::page, EYE, 180, 20, true, 300, null));
        out.add(new VisualCheck.Shot("stencil_cutter", 60, StencilShots::cutter, EYE, 180, 20, true));
    }

    static boolean owns(VisualCheck.Shot s) { return s.name().contains("stencil_"); }

    private static void stage(ServerLevel l) {
        VisualCheck.clear(l, B, 10);
        VisualCheck.platform(l, B, 9);
        for (int x = -4; x <= 4; x++) for (int z = -5; z <= 3; z++) l.setBlock(B.offset(x, 0, z), Blocks.SMOOTH_STONE.defaultBlockState(), 3);
        l.setDayTime(4000);
        l.setWeatherParameters(12000, 0, false, false);
        VisualCheck.player(l.getServer()).getInventory().clearContent();
    }

    private static ItemStack pen() {
        ItemStack pen = new ItemStack(ModItems.INK_PEN.get());
        InkPenItem.setLoaded(pen, InkType.CONJURING, InkPenItem.NIB_CAPACITY);
        return pen;
    }

    private static ItemStack stencil(String shape) {
        for (var s : ModItems.STENCILS) if (s.get().shape().equals(shape)) return new ItemStack(s.get());
        return ItemStack.EMPTY;
    }

    private static void floor(ServerLevel l) {
        stage(l);
        var p = VisualCheck.player(l.getServer());
        p.setItemSlot(EquipmentSlot.MAINHAND, pen());
        p.setItemSlot(EquipmentSlot.OFFHAND, stencil("fire"));
        GlyphService.inscribe(l, FLOOR, new GlyphSketch(FLOOR.toUV(MID), RING).ring(-50, 276).strokes, p);
        Minecraft.getInstance().execute(() -> StencilGuide.debugSizes(0.33, 0.3));
    }

    private static void page(ServerLevel l) {
        stage(l);
        var p = VisualCheck.player(l.getServer());
        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.PALM_QUIRE.get()));
        p.setItemSlot(EquipmentSlot.OFFHAND, stencil("water"));
        p.getInventory().setItem(20, pen());
    }

    private static void cutter(ServerLevel l) {
        stage(l);
        var p = VisualCheck.player(l.getServer());
        p.getInventory().setItem(9, new ItemStack(ModItems.STENCIL_BLANK.get(), 4));
        l.setBlock(B.offset(0, 1, -2), Blocks.STONECUTTER.defaultBlockState(), 3);
        BlockPos at = B.offset(0, 1, -2);
        p.openMenu(new SimpleMenuProvider((id, inv, who) -> {
            var m = new StonecutterMenu(id, inv, ContainerLevelAccess.create(l, at));
            m.getSlot(0).set(new ItemStack(ModItems.STENCIL_BLANK.get(), 4));
            return m;
        }, Component.translatable("container.stonecutter")));
    }

    // ---- by hand --------------------------------------------------------------------------------------------------

    private static String current = "";
    private static int job, since, go;
    private static List<Vec3> way = List.of();
    private static List<Boolean> down = List.of();
    private static Vec3 aim = MID;
    private static final String[] SHAPES = {"fire", "column", "column", "column", "column"};
    private static final double[] TURNS = {0, 90, 0, -90, 180};
    private static final Random RND = new Random(3);

    private static void offhand(Minecraft mc, ItemStack s) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> VisualCheck.player(server).setItemSlot(EquipmentSlot.OFFHAND, s));
    }

    private static Vec3 place(int job) {
        if (job == 0) return MID;
        double a = Math.toRadians(TURNS[job]);
        Pt c = FLOOR.toUV(MID);
        return FLOOR.toWorld(c.x() + Math.cos(a) * RING * 0.75, c.y() + Math.sin(a) * RING * 0.75, 0);
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int t) {
        if (mc.player == null) return;
        if (!current.equals(now.name())) {
            current = now.name();
            job = since = go = 0;
            way = List.of();
            aim = MID.add(0.9, 0, 0.5);
            mc.options.keyUse.setDown(false);
            mc.options.keyShift.setDown(false);
        }
        mc.getToasts().clear();
        mc.gui.getChat().clearMessages(false);
        mc.options.fov().set(70);
        if (mc.player.getAbilities().flying && now.name().startsWith("film_")) {
            mc.player.getAbilities().flying = false;
            mc.player.onUpdateAbilities();
        }
        if (now.name().equals("film_stencil_floor")) floorTick(mc, t);
        if (now.name().equals("film_stencil_page")) pageTick(mc, t);
    }

    private static void floorTick(Minecraft mc, int t) {
        if (t < 0) {
            look(mc, aim);
            return;
        }
        since++;
        if (job < SHAPES.length) {
            int press = job == 0 ? 34 : 22;
            if (since < press) {
                aim = aim.add(place(job).subtract(aim).scale(0.22));
                // the wheel makes the first sign as small as it should be
                if (job == 1 && since > 10) StencilGuide.debugSizes(0.33, Math.max(0.19, 0.3 - (since - 10) * 0.014));
                look(mc, since > press - 6 ? aim = place(job) : aim);
                return;
            }
            mc.options.keyShift.setDown(since < press + 3);
            if (since == press + 5) lay(StencilGuide.debugSlots(), job == 0 ? 0.022 : 0.016, job == 0 ? 0.02 : 0.014);
            if (since > press + 5) {
                if (go >= way.size()) {
                    mc.options.keyUse.setDown(false);
                    if (go++ < way.size() + 4) return;
                    WitchsAtelier.LOGGER.info("[visualcheck] stencil: job {} at t={} ink {}", job, t, StencilGuide.debugInk());
                    job++;
                    since = 0;
                    if (job < SHAPES.length) offhand(mc, stencil(SHAPES[job]));
                    else offhand(mc, ItemStack.EMPTY);
                    return;
                }
                aim = way.get(go);
                look(mc, aim);
                mc.options.keyUse.setDown(down.get(go++));
            }
            return;
        }
        // the last of the ring, by hand
        Pt c = FLOOR.toUV(MID);
        double a = Math.toRadians(Mth.clamp(268 + (since - 16) * 1.5, 268, 316));
        Vec3 want = FLOOR.toWorld(c.x() + Math.cos(a) * RING, c.y() + Math.sin(a) * RING, 0);
        if (since < 16) aim = aim.add(want.subtract(aim).scale(0.3));
        else if (since < 50) aim = want;
        else aim = aim.add(MID.subtract(aim).scale(0.05));
        look(mc, aim);
        mc.options.keyUse.setDown(since >= 16 && since < 50);
        if (since == 54) WitchsAtelier.LOGGER.info("[visualcheck] stencil: spells {}", GlyphService.activeSpells(mc.getSingleplayerServer().overworld()).size());
    }

    /** The hand's way along those slots, shaking, with the pen lifted from one to the next. */
    private static void lay(List<List<Vec3>> slots, double pace, double shake) {
        way = new ArrayList<>();
        down = new ArrayList<>();
        go = 0;
        pace *= 2;
        Vec3 last = aim;
        for (List<Vec3> s : slots) {
            for (int i = 1; i <= 5; i++) {
                way.add(last.lerp(s.get(0), i / 5.0));
                down.add(false);
            }
            // (the pen is set down, and then goes)
            for (int i = 0; i < 3; i++) {
                way.add(s.get(0));
                down.add(true);
            }
            double owed = 0;
            for (int i = 0; i < s.size(); i++) {
                if (i > 0) owed += s.get(i).distanceTo(s.get(i - 1));
                if (i > 0 && owed < pace && i < s.size() - 1) continue;
                owed = 0;
                way.add(s.get(i).add((RND.nextDouble() - 0.5) * 2 * shake, 0, (RND.nextDouble() - 0.5) * 2 * shake));
                down.add(true);
            }
            last = s.get(s.size() - 1);
            way.add(last);
            down.add(true);
            way.add(last);
            down.add(false);
        }
    }

    private static List<float[]> trail = List.of();

    private static void pageTick(Minecraft mc, int t) {
        if (!(mc.screen instanceof PageScreen)) {
            if (t < 2) mc.setScreen(new PageScreen(InteractionHand.MAIN_HAND));
            trail = List.of();
            return;
        }
        PageScreen ps = (PageScreen) mc.screen;
        if (t < 0) { ps.debugCursor(0.7f, -0.5f, false); return; }
        if (t < 40) {
            float f = 1 - (float) Math.pow(0.86, t);
            ps.debugCursor(0.7f * (1 - f), -0.5f * (1 - f), false);
            return;
        }
        if (t == 40) {
            ps.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT, 0, 0);
            trail = new ArrayList<>();
            for (List<Pt> s : ps.debugSlots()) {
                trail.add(new float[]{(float) s.get(0).x(), (float) s.get(0).y(), 0});
                for (Pt q : s) trail.add(new float[]{(float) (q.x() + (RND.nextDouble() - 0.5) * 0.04), (float) (q.y() + (RND.nextDouble() - 0.5) * 0.04), 1});
                trail.add(new float[]{(float) s.get(s.size() - 1).x(), (float) s.get(s.size() - 1).y(), 1});
                trail.add(new float[]{(float) s.get(s.size() - 1).x(), (float) s.get(s.size() - 1).y(), 0});
            }
            go = 0;
            return;
        }
        if (t < 48) return;
        if (t % 40 == 0) WitchsAtelier.LOGGER.info("[visualcheck] stencil: page at t={} ink {}", t, ps.debugInk());
        for (int k = 0; k < 1 && go < trail.size(); k++) {
            float[] q = trail.get(go++);
            ps.debugCursor(q[0], q[1], q[2] > 0);
        }
    }

    private static void look(Minecraft mc, Vec3 w) {
        var p = mc.player;
        Vec3 d = w.subtract(p.getEyePosition());
        float yaw = p.getYRot() + Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-d.x, d.z)) - p.getYRot());
        p.yRotO = p.getYRot();
        p.xRotO = p.getXRot();
        p.setYRot(yaw);
        p.setXRot((float) Math.toDegrees(-Math.atan2(d.y, Math.hypot(d.x, d.z))));
    }
}
