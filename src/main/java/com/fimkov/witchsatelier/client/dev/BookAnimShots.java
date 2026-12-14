package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.BookAnim;
import com.fimkov.witchsatelier.client.PageScreen;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Reading and drawing in a held book, in each of the three looks ({@link BookAnim#look}): stills in first person (read,
 * a page turning, drawing, with the screen open over it) and from the front and side, and films of a whole sitting
 * (open, read, turn two pages, draw a few strokes, shut). Shots are named {@code bookanim_v<look>_...}; only made when
 * asked for by name.
 */
final class BookAnimShots {
    private BookAnimShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;

    private record Scene(String id, Supplier<Item> book, boolean pen) {}

    private static final Scene WG = new Scene("wg", ModItems.WITCH_GRIMOIRE::get, false);
    private static final Scene WG_PEN = new Scene("wgpen", ModItems.WITCH_GRIMOIRE::get, true);
    private static final Scene QUIRE = new Scene("quire", ModItems.PALM_QUIRE::get, true);
    private static final Scene OLD = new Scene("old", ModItems.GRIMOIRE::get, false);
    private static final Scene VANILLA = new Scene("vanilla", () -> Items.WRITTEN_BOOK, false);
    private static final Scene QUILL = new Scene("quill", () -> Items.WRITABLE_BOOK, false);
    private static final Scene[] SCENES = {WG, WG_PEN, QUIRE, OLD, VANILLA, QUILL};

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("bookanim_");
    }

    private static final Vec3 EYE = new Vec3(0.5, 222.62, 0.5);
    private static final Vec3 FRONT = new Vec3(1.35, 222.45, 2.45), SIDE = new Vec3(-1.75, 222.3, 0.75), QUARTER = new Vec3(1.05, 222.75, 2.3);

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        if (!System.getProperty("witchsatelier.visualcheck", "all").contains("bookanim_")) return out;
        for (int v = 1; v <= 3; v++) {
            String n = "bookanim_v" + v + "_";
            for (String what : new String[]{"read_wg", "turn_wg", "draw_quire", "draw_wgpen", "read_old", "read_vanilla", "gui_wg", "gui_quire", "gui_quill"})
                out.add(new VisualCheck.Shot(n + "1p_" + what, 50, l -> hold(l, sceneOf(what)), EYE, 180, 8, true));
            for (String what : new String[]{"read_wg", "draw_quire", "turn_wg", "draw_wgpen", "read_old", "read_vanilla"}) {
                out.add(new VisualCheck.Shot(n + "3pf_" + what, 50, BookAnimShots::empty, FRONT, yaw(FRONT, 0.5, 0.5), pitch(FRONT, 222.0, 0.5, 0.5), false));
                if (what.startsWith("read_wg") || what.startsWith("draw_quire") || what.startsWith("draw_wgpen"))
                    out.add(new VisualCheck.Shot(n + "3ps_" + what, 50, BookAnimShots::empty, SIDE, yaw(SIDE, 0.5, 0.6), pitch(SIDE, 222.0, 0.5, 0.6), false));
            }
            out.add(new VisualCheck.Shot(n + "film1p_wg", 20, l -> hold(l, WG_PEN), EYE, 180, 8, true, FILM, null));
            out.add(new VisualCheck.Shot(n + "film3p_wg", 20, BookAnimShots::empty, QUARTER, yaw(QUARTER, 0.5, 0.5), pitch(QUARTER, 222.0, 0.5, 0.5), false, FILM, null));
            out.add(new VisualCheck.Shot(n + "film1p_quire", 20, l -> hold(l, QUIRE), EYE, 180, 8, true, FILM, null));
            out.add(new VisualCheck.Shot(n + "film3p_quire", 20, BookAnimShots::empty, QUARTER, yaw(QUARTER, 0.5, 0.5), pitch(QUARTER, 222.0, 0.5, 0.5), false, FILM, null));
            out.add(new VisualCheck.Shot(n + "film3p_vanilla", 20, BookAnimShots::empty, FRONT, yaw(FRONT, 0.5, 0.5), pitch(FRONT, 222.0, 0.5, 0.5), false, FILM, null));
        }
        WitchsAtelier.LOGGER.info("[visualcheck] book animation shots: {}", out.size());
        return out;
    }

    /** A sitting's length in ticks: open at 10, turns at 45 and 62, strokes from 85 to 150, shut at 172. */
    private static final int FILM = 205;

    private static Scene sceneOf(String name) {
        String id = name.substring(name.lastIndexOf('_') + 1);
        for (Scene s : SCENES) if (s.id().equals(id)) return s;
        return WG;
    }

    private static float yaw(Vec3 from, double x, double z) {
        return (float) Math.toDegrees(Math.atan2(-(x - from.x), z - from.z));
    }

    private static float pitch(Vec3 from, double y, double x, double z) {
        return (float) -Math.toDegrees(Math.atan2(y - from.y, Math.hypot(x - from.x, z - from.z)));
    }

    private static void stage(ServerLevel l) {
        VisualCheck.clear(l, BASE, 10);
        VisualCheck.platform(l, BASE, 8);
        l.setDayTime(6000);
        l.setWeatherParameters(12000, 0, false, false);
    }

    private static ItemStack bookStack(Scene s) {
        ItemStack st = new ItemStack(s.book().get());
        if (s == QUILL) st.set(DataComponents.WRITABLE_BOOK_CONTENT, WritableBookContent.EMPTY);
        return st;
    }

    /** The book in the off hand, the pen (if the scene has one) in the main hand. */
    private static void hold(ServerLevel l, Scene s) {
        stage(l);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().clearContent();
        p.setItemSlot(EquipmentSlot.MAINHAND, s.pen() ? new ItemStack(ModItems.INK_PEN.get()) : ItemStack.EMPTY);
        p.setItemSlot(EquipmentSlot.OFFHAND, bookStack(s));
    }

    private static void empty(ServerLevel l) {
        stage(l);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().clearContent();
        for (EquipmentSlot s : EquipmentSlot.values()) p.setItemSlot(s, ItemStack.EMPTY);
    }

    // ---- the client side ----------------------------------------------------------------------------------------

    private static RemotePlayer standIn;
    private static String current;
    private static int filmTick;
    private static BookAnim.Anim anim;

    private static Scene sceneFor(String n) {
        if (n.contains("film") && n.endsWith("_wg")) return WG_PEN;
        String last = n.substring(n.lastIndexOf('_') + 1);
        for (Scene s : SCENES) if (s.id().equals(last)) return s;
        return WG;
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        if (mc.level == null || mc.player == null) return;
        String n = now.name();
        if (!n.equals(current)) {
            current = n;
            filmTick = 0;
            anim = null;
            BookAnim.unscript();
            if (mc.screen != null) mc.setScreen(null);
            BookAnim.look = n.charAt("bookanim_v".length()) - '0';
        }
        boolean third = n.contains("_3p") || n.contains("film3p");
        boolean film = n.contains("film");
        if (timer <= 50) mc.options.fov().set(third ? 50 : 70);
        Scene s = sceneFor(n);
        LivingEntity who;
        if (third) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            if (standIn == null || standIn.isRemoved()) {
                standIn = new RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("bookreader".getBytes()), "Reader"));
                standIn.setId(Integer.MAX_VALUE - 93);
                mc.level.addEntity(standIn);
            }
            standIn.moveTo(0.5, BASE.getY() + 1, 0.5, 0, 0);
            standIn.xo = 0.5; standIn.yo = BASE.getY() + 1; standIn.zo = 0.5;
            standIn.setYHeadRot(0); standIn.yHeadRotO = 0; standIn.yBodyRot = 0; standIn.yBodyRotO = 0;
            standIn.setXRot(15); standIn.xRotO = 15;
            standIn.setItemSlot(EquipmentSlot.MAINHAND, s.pen() ? new ItemStack(ModItems.INK_PEN.get()) : ItemStack.EMPTY);
            standIn.setItemSlot(EquipmentSlot.OFFHAND, bookStack(s));
            who = standIn;
        } else {
            if (standIn != null) { mc.level.removeEntity(standIn.getId(), Entity.RemovalReason.DISCARDED); standIn = null; }
            who = mc.player;
        }

        if (n.contains("_1p_gui_")) {
            // the real thing: the screen opened over the held book, the pose from the screen itself
            if (timer == 30 && mc.screen == null) {
                if (s == QUILL) {
                    ItemStack st = mc.player.getOffhandItem();
                    mc.setScreen(new BookEditScreen(mc.player, st, InteractionHand.OFF_HAND));
                } else mc.setScreen(new PageScreen(InteractionHand.OFF_HAND));
            }
            if (mc.screen instanceof PageScreen ps && s == QUIRE && timer < 22) {
                float a = (22 - timer) * 0.35f;
                ps.debugCursor(0.35f * Mth.cos(a), 0.1f + 0.35f * Mth.sin(a), true);
            }
            return;
        }
        if (who.getOffhandItem().isEmpty()) return;
        if (anim == null) {
            anim = BookAnim.script(who, InteractionHand.OFF_HAND);
            BookAnim.scriptWrite(anim, s.pen() || s == QUILL, s.pen() ? new ItemStack(ModItems.INK_PEN.get()) : ItemStack.EMPTY);
        }
        if (film) {
            if (timer <= 1) filmTick++;
            sitting(anim, filmTick, s.pen());
            return;
        }
        // stills: open from the start, and the moment shot in the last ticks
        if (timer == 40) BookAnim.scriptOpen(anim, true);
        boolean draws = n.contains("_draw_");
        if (draws) {
            float a = (60 - timer) * 0.3f;
            BookAnim.scriptCursor(anim, 0.3f * Mth.cos(a) + 0.05f, 0.15f + 0.3f * Mth.sin(a), timer < 30);
        } else BookAnim.scriptCursor(anim, 0.2f, -0.2f, false);
        // the leaf about half over: the hand carries it 4 ticks after the turn starts, the leaf is half way 4 later
        if (n.contains("_turn_") && timer == 9) BookAnim.scriptTurn(anim, 1);
    }

    /** One sitting with a book: opened, read, two leaves turned, a few strokes drawn (with a pen), shut. */
    private static void sitting(BookAnim.Anim a, int t, boolean pen) {
        if (t == 10) BookAnim.scriptOpen(a, true);
        if (t == 45 || t == 62) BookAnim.scriptTurn(a, 1);
        if (t == 172) BookAnim.scriptOpen(a, false);
        if (t < 85 || t > 155) {
            BookAnim.scriptCursor(a, 0.2f, -0.2f, false);
            return;
        }
        // three strokes: a ring, a line under it, a small tick; the pen moves between them lifted
        float u, v;
        boolean down;
        if (t < 106) {
            float k = (t - 85) / 21f, ang = k * Mth.TWO_PI * 1.05f;
            u = 0.34f * Mth.cos(ang) - 0.05f; v = 0.2f + 0.34f * Mth.sin(ang); down = t > 86;
        } else if (t < 114) {
            float k = (t - 106) / 8f;
            u = Mth.lerp(k, 0.29f, -0.5f); v = Mth.lerp(k, 0.2f, -0.4f); down = false;
        } else if (t < 130) {
            float k = (t - 114) / 16f;
            u = Mth.lerp(k, -0.5f, 0.5f); v = -0.4f + 0.04f * Mth.sin(k * 6); down = true;
        } else if (t < 137) {
            float k = (t - 130) / 7f;
            u = Mth.lerp(k, 0.5f, 0.1f); v = Mth.lerp(k, -0.4f, -0.62f); down = false;
        } else {
            float k = (t - 137) / 14f;
            u = 0.1f + k * 0.3f; v = -0.62f + (k < 0.4f ? -k * 0.3f : -0.12f + (k - 0.4f) * 0.5f); down = t < 151;
        }
        BookAnim.scriptCursor(a, u, v, down);
    }
}
