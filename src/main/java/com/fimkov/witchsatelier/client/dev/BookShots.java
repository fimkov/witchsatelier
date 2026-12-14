package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.client.BookLooks;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * The palm quire, the two grimoires and the arcane lens in each of their looks ({@link BookLooks}), for choosing one:
 * held in first person in either hand, held by someone seen from the front and from the side, lying on the ground,
 * and their icons. Shots are named {@code books_<id>_v<look>_main|off|3p|3ps|ground} and {@code books_icons_v<look>};
 * they are only made when asked for by name.
 */
final class BookShots {
    private BookShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;

    private record Book(String id, Supplier<Item> item, int looks, boolean offhand) {}

    private static final Book[] BOOKS = {
            new Book("palm_quire", ModItems.PALM_QUIRE::get, 3, true),
            new Book("witch_grimoire", ModItems.WITCH_GRIMOIRE::get, 3, false),
            new Book("grimoire", ModItems.GRIMOIRE::get, 2, false),
            new Book("arcane_lens", ModItems.ARCANE_LENS::get, 2, false),
    };

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("books_");
    }

    private static void look(String id, int v) {
        switch (id) {
            case "palm_quire" -> BookLooks.palmQuire = v;
            case "witch_grimoire" -> BookLooks.witchGrimoire = v;
            case "grimoire" -> BookLooks.grimoire = v;
            default -> BookLooks.arcaneLens = v;
        }
    }

    private static void allLooks(int v) {
        for (Book b : BOOKS) look(b.id(), v);
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        if (!System.getProperty("witchsatelier.visualcheck", "all").contains("books_")) return out;
        Vec3 eye = new Vec3(0.5, 222.62, 0.5);
        for (Book b : BOOKS)
            for (int v = 1; v <= b.looks(); v++) {
                String n = "books_" + b.id() + "_v" + v;
                int k = v;
                out.add(new VisualCheck.Shot(n + "_main", 30, l -> { look(b.id(), k); hold(l, b.item().get(), false, false); }, eye, 180, 10, true));
                out.add(new VisualCheck.Shot(n + "_off", 30, l -> { look(b.id(), k); hold(l, b.item().get(), true, b.offhand()); }, eye, 180, 10, true));
                // the stand-in faces south from (0.5, 221, 0.5); her right hand is to the west
                boolean left = b.offhand();
                Vec3 cam = new Vec3(0.5 + (left ? 1.55 : -1.55), 222.35, 2.65);
                out.add(new VisualCheck.Shot(n + "_3p", 30, l -> { look(b.id(), k); empty(l); }, cam, yaw(cam, 0.5, 0.5), pitch(cam, 222.05, 0.5, 0.5), false));
                Vec3 side = new Vec3(-2.1, 222.25, 0.9);
                out.add(new VisualCheck.Shot(n + "_3ps", 30, l -> { look(b.id(), k); empty(l); }, side, yaw(side, 0.5, 0.75), pitch(side, 222.0, 0.5, 0.75), false));
                Vec3 g = new Vec3(0.5, 222.5, 1.75);
                out.add(new VisualCheck.Shot(n + "_ground", 40, l -> { look(b.id(), k); ground(l, b.item().get()); }, g, 180, 42, false));
            }
        for (int v = 1; v <= 3; v++) {
            int k = v;
            out.add(new VisualCheck.Shot("books_icons_v" + v, 30, l -> { allLooks(k); empty(l); }, eye, 180, 10, false));
        }
        WitchsAtelier.LOGGER.info("[visualcheck] book shots: {}", out.size());
        return out;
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
        l.getEntities(net.minecraft.world.entity.EntityType.ITEM, e -> true).forEach(Entity::discard);
    }

    /** The item in the main hand; or, with {@code off}, in the off hand, and the pen in the main hand if {@code pen}. */
    private static void hold(ServerLevel l, Item item, boolean off, boolean pen) {
        stage(l);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().clearContent();
        p.setItemSlot(EquipmentSlot.MAINHAND, off ? (pen ? new ItemStack(ModItems.INK_PEN.get()) : ItemStack.EMPTY) : new ItemStack(item));
        p.setItemSlot(EquipmentSlot.OFFHAND, off ? new ItemStack(item) : ItemStack.EMPTY);
    }

    private static void empty(ServerLevel l) {
        stage(l);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().clearContent();
        for (EquipmentSlot s : EquipmentSlot.values()) p.setItemSlot(s, ItemStack.EMPTY);
    }

    private static void ground(ServerLevel l, Item item) {
        empty(l);
        // three of it side by side: a dropped item turns, and one of them will show its face
        for (int i = -1; i <= 1; i++) {
            var e = new ItemEntity(l, 0.5 + i * 0.55, BASE.getY() + 1.0, 0.5, new ItemStack(item), 0, 0, 0);
            e.setNeverPickUp();
            e.setUnlimitedLifetime();
            l.addFreshEntity(e);
        }
    }

    private static RemotePlayer standIn;

    private static Book book(String name) {
        for (Book b : BOOKS) if (name.startsWith("books_" + b.id() + "_v")) return b;
        return null;
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        if (mc.level == null) return;
        String n = now.name();
        boolean third = n.endsWith("_3p") || n.endsWith("_3ps");
        if (timer <= 40) mc.options.fov().set(third ? 50 : n.endsWith("_ground") ? 40 : 70);
        if (n.startsWith("books_icons_")) {
            if (!(mc.screen instanceof Icons)) mc.setScreen(new Icons());
        } else if (mc.screen != null) mc.setScreen(null);
        if (!third) {
            if (standIn != null) { mc.level.removeEntity(standIn.getId(), Entity.RemovalReason.DISCARDED); standIn = null; }
            return;
        }
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        Book b = book(n);
        if (b == null) return;
        if (standIn == null || standIn.isRemoved()) {
            standIn = new RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("bookholder".getBytes()), "Holder"));
            standIn.setId(Integer.MAX_VALUE - 92);
            mc.level.addEntity(standIn);
        }
        standIn.moveTo(0.5, BASE.getY() + 1, 0.5, 0, 0);
        standIn.xo = 0.5; standIn.yo = BASE.getY() + 1; standIn.zo = 0.5;
        standIn.setYHeadRot(0); standIn.yHeadRotO = 0; standIn.yBodyRot = 0; standIn.yBodyRotO = 0;
        ItemStack item = new ItemStack(b.item().get());
        // the front view of the quire shows it in the off hand with the pen in the main hand, as it is used
        boolean offView = b.offhand() && n.endsWith("_3p");
        standIn.setItemSlot(EquipmentSlot.MAINHAND, offView ? new ItemStack(ModItems.INK_PEN.get()) : item);
        standIn.setItemSlot(EquipmentSlot.OFFHAND, offView ? item : ItemStack.EMPTY);
    }

    /** The four items' icons, large, on a plain ground. */
    private static final class Icons extends Screen {
        Icons() {
            super(Component.empty());
        }

        @Override
        public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
            g.fill(0, 0, width, height, 0xFF8A8F99);
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            renderBackground(g, mx, my, pt);
            float cell = width / 4f, k = cell * 0.7f / 16f;
            for (int i = 0; i < BOOKS.length; i++) {
                g.pose().pushPose();
                g.pose().translate(i * cell + cell * 0.15f, height / 2f - cell * 0.35f, 0);
                g.pose().scale(k, k, 1);
                g.renderItem(new ItemStack(BOOKS[i].item().get()), 0, 0);
                g.pose().popPose();
            }
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
