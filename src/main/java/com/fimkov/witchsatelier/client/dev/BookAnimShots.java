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
 * Reading and drawing in a held book: stills in first person (read, a page turning, drawing, typing, with the screen
 * open over it) and from the front and side, and films of a whole sitting with each kind of book (open, read, turn
 * pages, draw a few strokes or type a line where one can, shut). Shots are named {@code bookanim_...}; only made when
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
    private static final Vec3 FRONT = new Vec3(1.35, 222.45, 2.45), SIDE = new Vec3(-1.75, 222.3, 0.75), QUARTER = new Vec3(1.05, 222.75, 2.3),
            BACK = new Vec3(-0.75, 222.85, -1.25);

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        if (!System.getProperty("witchsatelier.visualcheck", "all").contains("bookanim_")) return out;
        String n = "bookanim_";
        for (String what : new String[]{"read_wg", "turn_wg", "draw_quire", "draw_wgpen", "read_old", "read_vanilla", "type_quill", "mark_wg", "gui_wg", "gui_quire", "gui_quill"})
            out.add(new VisualCheck.Shot(n + "1p_" + what, 50, l -> hold(l, sceneOf(what)), EYE, 180, 8, true));
        for (String what : new String[]{"read_wg", "read_old"})
            out.add(new VisualCheck.Shot(n + "3pb_" + what, 50, BookAnimShots::empty, BACK, yaw(BACK, 0.5, 0.5), pitch(BACK, 222.1, 0.5, 0.5), false));
        for (String what : new String[]{"read_wg", "draw_quire", "draw_wgpen", "read_old", "read_vanilla", "type_quill", "turn_wg", "mark_wg"}) {
            out.add(new VisualCheck.Shot(n + "3pf_" + what, 50, BookAnimShots::empty, FRONT, yaw(FRONT, 0.5, 0.5), pitch(FRONT, 222.0, 0.5, 0.5), false));
            if (!what.startsWith("turn") && !what.startsWith("mark"))
                out.add(new VisualCheck.Shot(n + "3ps_" + what, 50, BookAnimShots::empty, SIDE, yaw(SIDE, 0.5, 0.6), pitch(SIDE, 222.0, 0.5, 0.6), false));
        }
        for (Scene sc : new Scene[]{WG_PEN, QUIRE, OLD, VANILLA, QUILL}) {
            String id = sc == WG_PEN ? "wg" : sc.id();
            out.add(new VisualCheck.Shot(n + "film1p_" + id, 20, l -> hold(l, sc), EYE, 180, 8, true, FILM, null));
            out.add(new VisualCheck.Shot(n + "film3p_" + id, 20, BookAnimShots::empty, QUARTER, yaw(QUARTER, 0.5, 0.5), pitch(QUARTER, 222.0, 0.5, 0.5), false, FILM, null));
        }
        // the palm quire picked up off the ground and opened at once
        out.add(new VisualCheck.Shot(n + "film1p_pickup", 20, l -> dropped(l, 0.5, -0.35), EYE, 180, 22, true, PICKUP_FILM, null));
        out.add(new VisualCheck.Shot(n + "film3p_pickup", 20, l -> dropped(l, 0.5, 1.25), QUARTER, yaw(QUARTER, 0.5, 0.8), pitch(QUARTER, 221.9, 0.5, 0.8), false, PICKUP_FILM, null));
        WitchsAtelier.LOGGER.info("[visualcheck] book animation shots: {}", out.size());
        return out;
    }

    /** A sitting's length in ticks: open at 10, pages turned, strokes or a typed line from 85 to 150, put away at 172. */
    private static final int FILM = 228;

    /** The pickup film: picked up at 25, opened at 45, a leaf turned at 70, a ring drawn from 85, put away at 130. */
    private static final int PICKUP_FILM = 165;

    /** Empty hands, and a palm quire lying on the ground at (x, z), to be picked up. */
    private static void dropped(ServerLevel l, double x, double z) {
        empty(l);
        l.getEntities(net.minecraft.world.entity.EntityType.ITEM, e -> true).forEach(Entity::discard);
        var e = new net.minecraft.world.entity.item.ItemEntity(l, x, BASE.getY() + 1.0, z, new ItemStack(ModItems.PALM_QUIRE.get()), 0, 0, 0);
        e.setNeverPickUp();
        e.setUnlimitedLifetime();
        l.addFreshEntity(e);
    }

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
        if (n.endsWith("_pickup")) return QUIRE;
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
        }
        boolean third = n.contains("_3p") || n.contains("film3p");
        boolean film = n.contains("film");
        if (timer <= 50) mc.options.fov().set(third ? 50 : 70);
        Scene s = sceneFor(n);
        boolean pickup = n.endsWith("_pickup");
        if (pickup && film && timer <= 1) filmTick++;
        // until it is picked up, the hands are empty
        boolean holding = !pickup || filmTick >= 25;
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
            standIn.setItemSlot(EquipmentSlot.MAINHAND, holding && s.pen() ? new ItemStack(ModItems.INK_PEN.get()) : ItemStack.EMPTY);
            standIn.setItemSlot(EquipmentSlot.OFFHAND, holding ? bookStack(s) : ItemStack.EMPTY);
            who = standIn;
        } else {
            if (standIn != null) { mc.level.removeEntity(standIn.getId(), Entity.RemovalReason.DISCARDED); standIn = null; }
            who = mc.player;
        }

        if (pickup) {
            pickUp(mc, who, third, filmTick);
            if (who.getOffhandItem().isEmpty()) return;
            if (anim == null) {
                anim = BookAnim.script(who, InteractionHand.OFF_HAND);
                BookAnim.scriptWrite(anim, true, new ItemStack(ModItems.INK_PEN.get()));
            }
            int t = filmTick;
            if (t == 45) BookAnim.scriptOpen(anim, true);
            if (t == 70) BookAnim.scriptTurn(anim, 1);
            if (t == 130) BookAnim.scriptOpen(anim, false);
            if (t >= 88 && t < 112) {
                float a = (t - 88) / 24f * Mth.TWO_PI * 1.05f;
                BookAnim.scriptCursor(anim, 0.32f * Mth.cos(a), 0.05f + 0.32f * Mth.sin(a), t > 89);
            } else BookAnim.scriptCursor(anim, 0.2f, -0.2f, false);
            return;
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
        // wait until the scene's book has reached the hand, so the animation starts with the right one
        if (anim == null && !who.getOffhandItem().is(bookStack(s).getItem())) return;
        if (anim == null) {
            anim = BookAnim.script(who, InteractionHand.OFF_HAND);
            BookAnim.scriptWrite(anim, s.pen() || s == QUILL, s.pen() ? new ItemStack(ModItems.INK_PEN.get()) : ItemStack.EMPTY);
        }
        if (film) {
            if (timer <= 1) filmTick++;
            if (s == OLD || s == VANILLA) reading(anim, filmTick);
            else if (s == QUILL) typing(anim, filmTick);
            else sitting(anim, filmTick, s.pen());
            return;
        }
        // stills: open from the start, and the moment shot in the last ticks
        // the bookmark caught half way over the head of the book: opened 20 ticks before the shot
        if (timer == (n.contains("_mark_") ? 20 : 40)) BookAnim.scriptOpen(anim, true);
        boolean draws = n.contains("_draw_");
        if (n.contains("_type_")) typed(anim, 120 - timer);
        else if (draws) {
            float a = (60 - timer) * 0.3f;
            BookAnim.scriptCursor(anim, 0.3f * Mth.cos(a) + 0.05f, 0.15f + 0.3f * Mth.sin(a), timer < 30);
        } else BookAnim.scriptCursor(anim, 0.2f, -0.2f, false);
        // the leaf about half over: the hand carries it 4 ticks after the turn starts, the leaf is half way 4 later
        if (n.contains("_turn_") && timer == 9) BookAnim.scriptTurn(anim, 1);
    }

    /**
     * The moment of the pickup: in first person the server gives the player the quire and plays the pickup, in third
     * person the item flies to the stand-in as a picked up item does.
     */
    private static void pickUp(Minecraft mc, LivingEntity who, boolean third, int t) {
        if (t != 25) return;
        var server = mc.getSingleplayerServer();
        net.minecraft.world.entity.item.ItemEntity item = null;
        for (Entity e : mc.level.entitiesForRendering())
            if (e instanceof net.minecraft.world.entity.item.ItemEntity ie) item = ie;
        if (third && item != null)
            mc.particleEngine.add(new net.minecraft.client.particle.ItemPickupParticle(mc.getEntityRenderDispatcher(), mc.renderBuffers(), mc.level, item, who));
        if (server == null) return;
        server.execute(() -> {
            var p = VisualCheck.player(server);
            var l = server.overworld();
            for (var e : l.getEntities(net.minecraft.world.entity.EntityType.ITEM, e -> true)) {
                if (!third && p != null) p.take(e, 1);
                e.discard();
            }
            if (!third && p != null) {
                p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModItems.PALM_QUIRE.get()));
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.INK_PEN.get()));
            }
        });
    }

    /** Reading only: opened, three leaves turned on and one back, put away. */
    private static void reading(BookAnim.Anim a, int t) {
        if (t == 10) BookAnim.scriptOpen(a, true);
        if (t == 50 || t == 76 || t == 102) BookAnim.scriptTurn(a, 1);
        if (t == 130) BookAnim.scriptTurn(a, -1);
        if (t == 172) BookAnim.scriptOpen(a, false);
        BookAnim.scriptCursor(a, 0.2f, -0.2f, false);
    }

    /** A book and quill: opened, a leaf turned, two lines typed (the hand writing along them), put away. */
    private static void typing(BookAnim.Anim a, int t) {
        if (t == 10) BookAnim.scriptOpen(a, true);
        if (t == 50) BookAnim.scriptTurn(a, 1);
        if (t == 172) BookAnim.scriptOpen(a, false);
        if (t >= 80 && t < 150) typed(a, t - 80);
        else BookAnim.scriptCursor(a, 0.2f, -0.2f, false);
    }

    /** The hand at the {@code k}-th tick of typing: a letter every two ticks, along a line, then the next line. */
    private static void typed(BookAnim.Anim a, int k) {
        int letter = Math.max(0, k) / 2;
        float u = -0.8f + (letter % 20) * 0.085f, v = 0.7f - (letter / 20) * 0.16f;
        BookAnim.scriptCursor(a, u, v, k % 2 == 0);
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
