package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.block.SealchairBlock;
import com.fimkov.witchsatelier.client.FluttergramRenderer;
import com.fimkov.witchsatelier.client.FluttergramScreen;
import com.fimkov.witchsatelier.client.SealchairRenderer;
import com.fimkov.witchsatelier.entity.FluttergramEntity;
import com.fimkov.witchsatelier.entity.SealchairEntity;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.GlyphPages;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModComponents;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The letters group: the sealchair and the fluttergram in each of their looks (the digit in a shot's name), held,
 * placed and in films, and the fluttergram's letter screen. Shots: letters_icons; letters_chair{k}_main|off|3p|placed;
 * letters_film_chair{k} (gets up, walks, stops, settles); letters_flutter{k}_main|off|3p; letters_film_flutter{k};
 * letters_ui{k}_open|write|hit|sealed.
 */
final class LettersShots {
    private LettersShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;
    private static final Vec3 EYE = new Vec3(0.5, 222.62, 0.5);

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("letters_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        out.add(new VisualCheck.Shot("letters_icons", 30, l -> stage(l, -1, -1), EYE, 180, 10, false));
        for (int k = 0; k < 3; k++) {
            int look = k;
            Item chair = ModItems.SEALCHAIR.get();
            out.add(new VisualCheck.Shot("letters_chair" + k + "_main", 30, l -> hold(l, look, -1, chair, true, false), EYE, 180, 10, true));
            out.add(new VisualCheck.Shot("letters_chair" + k + "_off", 30, l -> hold(l, look, -1, chair, false, true), EYE, 180, 10, true));
            out.add(new VisualCheck.Shot("letters_chair" + k + "_3p", 34, l -> hold(l, look, -1, chair, true, true), EYE, 180, 8, false));
            out.add(new VisualCheck.Shot("letters_chair" + k + "_placed", 34, l -> placed(l, look), new Vec3(0.5, 222.9, 3.4), 160, 26, false));
            out.add(new VisualCheck.Shot("letters_film_chair" + k, 10, l -> chairStage(l, look), new Vec3(0.5, 222.6, 5.6), 180, 9, false, 200,
                    (l, t) -> chairFilm(l, t, look)));
        }
        for (int k = 0; k < 3; k++) {
            int look = k;
            Item bird = ModItems.FLUTTERGRAM.get();
            out.add(new VisualCheck.Shot("letters_flutter" + k + "_main", 30, l -> hold(l, -1, look, bird, true, false), EYE, 180, 10, true));
            out.add(new VisualCheck.Shot("letters_flutter" + k + "_off", 30, l -> hold(l, -1, look, bird, false, true), EYE, 180, 10, true));
            out.add(new VisualCheck.Shot("letters_flutter" + k + "_3p", 34, l -> hold(l, -1, look, bird, true, true), EYE, 180, 8, false));
            out.add(new VisualCheck.Shot("letters_film_flutter" + k, 10, l -> stage(l, -1, look), new Vec3(0.5, 222.62, 4.2), 180, 4, false, 230,
                    (l, t) -> flutterFilm(l, t)));
        }
        for (int k = 0; k < 3; k++) {
            int look = k;
            for (String step : new String[]{"open", "write", "hit", "sealed"})
                out.add(new VisualCheck.Shot("letters_ui" + k + "_" + step, 30, l -> desk(l, look), EYE, 180, 10, false));
        }
        return out;
    }

    private static void stage(ServerLevel l, int chairLook, int flutterLook) {
        VisualCheck.clear(l, BASE, 10);
        VisualCheck.platform(l, BASE, 8);
        l.setDayTime(6000);
        l.setWeatherParameters(12000, 0, false, false);
        if (chairLook >= 0) SealchairRenderer.look = chairLook;
        if (flutterLook >= 0) FluttergramRenderer.look = flutterLook;
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().clearContent();
        for (EquipmentSlot s : EquipmentSlot.values()) p.setItemSlot(s, ItemStack.EMPTY);
    }

    private static void hold(ServerLevel l, int chairLook, int flutterLook, Item item, boolean main, boolean off) {
        stage(l, chairLook, flutterLook);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().selected = 0;
        p.setItemSlot(EquipmentSlot.MAINHAND, main ? new ItemStack(item) : ItemStack.EMPTY);
        p.setItemSlot(EquipmentSlot.OFFHAND, off ? new ItemStack(item) : ItemStack.EMPTY);
    }

    /** Three chairs of one look set down on the floor, turned three ways, so its front, side and back all show. */
    private static void placed(ServerLevel l, int look) {
        stage(l, look, -1);
        Direction[] faces = {Direction.SOUTH, Direction.EAST, Direction.NORTH};
        for (int i = 0; i < 3; i++)
            l.setBlock(BASE.offset(-1 + i, 1, 0), ModBlocks.SEALCHAIR.get().defaultBlockState().setValue(SealchairBlock.FACING, faces[i]), 3);
    }

    private static final BlockPos CHAIR_AT = BASE.offset(-3, 1, 0);

    private static void chairStage(ServerLevel l, int look) {
        stage(l, look, -1);
        l.setBlock(CHAIR_AT, ModBlocks.SEALCHAIR.get().defaultBlockState().setValue(SealchairBlock.FACING, Direction.EAST), 3);
    }

    private static SealchairEntity walker;
    private static RemotePlayer rider;
    private static double wx, wz, wv;
    private static float wyaw;

    /**
     * Sat in, the chair gets up, walks off to the right (setting off slowly, a gentle curve, a little faster), stops,
     * and with its rider up again it settles where it stands. The walking chair and its rider are the client's own, so
     * the walk is the chair's renderer alone; the getting up and the settling are the real block's.
     */
    private static void chairFilm(ServerLevel l, int t, int look) {
        Minecraft mc = Minecraft.getInstance();
        if (t == 1) mc.execute(() -> { mc.options.hideGui = true; mc.options.fov().set(60); });
        if (t == 20) l.setBlock(CHAIR_AT, Blocks.AIR.defaultBlockState(), 3);
        if (t == 150) {
            Vec3 at = new Vec3(wx, CHAIR_AT.getY(), wz);
            float yaw = wyaw;
            mc.execute(LettersShots::dropWalker);
            SealchairBlock.settle(l, BlockPos.containing(at.x, at.y + 0.2, at.z), yaw, at);
        }
        mc.execute(() -> {
            if (mc.level == null) return;
            if (t == 20) {
                dropWalker();
                walker = new SealchairEntity(ModEntities.SEALCHAIR.get(), mc.level);
                walker.setId(Integer.MAX_VALUE - 131);
                wx = CHAIR_AT.getX() + 0.5;
                wz = CHAIR_AT.getZ() + 0.5;
                wv = 0;
                wyaw = -90;
                walker.moveTo(wx, CHAIR_AT.getY(), wz, wyaw, 0);
                walker.setYBodyRot(wyaw);
                walker.yBodyRotO = wyaw;
                mc.level.addEntity(walker);
                rider = new RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(UUID.nameUUIDFromBytes("chairrider".getBytes()), "Rider"));
                rider.setId(Integer.MAX_VALUE - 132);
                rider.moveTo(wx, CHAIR_AT.getY() + 0.8, wz, wyaw, 0);
                rider.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.APPRENTICE_HAT.get()));
                mc.level.addEntity(rider);
                rider.startRiding(walker, true);
            }
            if (walker == null || t < 21 || t >= 150) return;
            // sets off slowly, keeps on, slows to a stop; turns a little toward the camera and back on the way
            double target = t < 36 ? 0 : t < 118 ? 0.06 : 0;
            wv += (target - wv) * (target > wv ? 0.08 : 0.16);
            wyaw = -90 + 18 * Mth.sin((float) Mth.clamp((t - 46) / 70.0, 0, 1) * Mth.TWO_PI);
            float rad = wyaw * Mth.DEG_TO_RAD;
            wx += -Mth.sin(rad) * wv;
            wz += Mth.cos(rad) * wv;
            walker.lerpTo(wx, CHAIR_AT.getY(), wz, wyaw, 0, 1);
            walker.lerpHeadTo(wyaw, 1);
            rider.setYRot(wyaw);
            rider.yRotO = wyaw;
            rider.setYHeadRot(wyaw);
            rider.yBodyRot = wyaw;
        });
    }

    private static void dropWalker() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (rider != null) {
            rider.stopRiding();
            mc.level.removeEntity(rider.getId(), Entity.RemovalReason.DISCARDED);
        }
        if (walker != null) mc.level.removeEntity(walker.getId(), Entity.RemovalReason.DISCARDED);
        rider = null;
        walker = null;
    }

    private static final List<FluttergramEntity> PAPERS = new ArrayList<>();

    /**
     * Fluttergrams gliding past close to the camera on set paths, the client's own so they keep to them: one crosses
     * left to right, one right to left a little higher and nearer, and one comes in from far off straight toward the
     * camera and passes just over it, so the flutter shows from the side, from below and head on.
     */
    private static void flutterFilm(ServerLevel l, int t) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.level == null) return;
            if (t == 1) {
                mc.options.hideGui = true;
                mc.options.fov().set(55);
                for (FluttergramEntity e : PAPERS) mc.level.removeEntity(e.getId(), Entity.RemovalReason.DISCARDED);
                PAPERS.clear();
                for (int i = 0; i < 3; i++) {
                    FluttergramEntity e = new FluttergramEntity(ModEntities.FLUTTERGRAM.get(), mc.level);
                    e.setId(Integer.MAX_VALUE - 140 - i);
                    e.moveTo(paperAt(i, 0));
                    mc.level.addEntity(e);
                    PAPERS.add(e);
                }
            }
            for (int i = 0; i < PAPERS.size(); i++) {
                Vec3 now = paperAt(i, t), next = paperAt(i, t + 1);
                FluttergramEntity e = PAPERS.get(i);
                Vec3 v = next.subtract(now);
                e.setDeltaMovement(v);
                // its own tick adds the motion once more, so it is set a step short
                e.setPos(next.subtract(v));
            }
            if (t >= 228) {
                for (FluttergramEntity e : PAPERS) mc.level.removeEntity(e.getId(), Entity.RemovalReason.DISCARDED);
                PAPERS.clear();
            }
        });
    }

    private static Vec3 paperAt(int i, int t) {
        double y0 = BASE.getY() + 1;
        if (i == 0) {
            double u = Mth.clamp((t - 5) / 110.0, 0, 1);
            return new Vec3(-3.5 + 8 * u, y0 + 1.35 + 0.22 * Math.sin(t * 0.07), 1.0 + 0.3 * Math.sin(u * Math.PI));
        }
        if (i == 1) {
            double u = Mth.clamp((t - 70) / 100.0, 0, 1);
            return new Vec3(4.5 - 8.5 * u, y0 + 2.2 + 0.18 * Math.sin(t * 0.06 + 1), 1.9 - 0.2 * Math.sin(u * Math.PI));
        }
        double u = Mth.clamp((t - 140) / 85.0, 0, 1);
        return new Vec3(0.2 + 0.6 * u, y0 + 1.6 + 0.6 * u * u + 0.12 * Math.sin(t * 0.08), -8 + 12.5 * u);
    }

    /** The letter screen: a fluttergram in hand, and a satchel holding two drawn pages, a torn page, a book and paper. */
    private static void desk(ServerLevel l, int look) {
        stage(l, -1, -1);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().selected = 0;
        p.getInventory().setItem(0, new ItemStack(ModItems.FLUTTERGRAM.get(), 4));
        p.getInventory().setItem(1, drawn("lantern", 5));
        p.getInventory().setItem(2, drawn("fire_bolts", 9));
        ItemStack torn = new ItemStack(ModItems.TORN_PAGE.get());
        torn.set(ModComponents.GLYPH_PAGES.get(), new GlyphPages(List.of(GlyphLibrary.draw(GlyphLibrary.byName("water_jet"), RandomSource.create(3), true, InkType.CONJURING)), 0));
        p.getInventory().setItem(3, torn);
        ItemStack book = new ItemStack(Items.WRITABLE_BOOK);
        book.set(DataComponents.CUSTOM_NAME, Component.literal("Notes for Coco"));
        p.getInventory().setItem(4, book);
        p.getInventory().setItem(5, new ItemStack(Items.PAPER, 12));
        p.getInventory().setItem(6, new ItemStack(Items.COBBLESTONE, 8));
        p.getInventory().setItem(9, drawn("gathering_wind", 2));
    }

    private static ItemStack drawn(String glyph, int seed) {
        ItemStack paper = new ItemStack(Items.PAPER);
        paper.set(ModComponents.GLYPH_PAGES.get(), GlyphPages.blank(1).withPage(0,
                GlyphLibrary.draw(GlyphLibrary.byName(glyph), RandomSource.create(seed), false, InkType.CONJURING)));
        return paper;
    }

    /** Called every tick of every shot: keeps the letter screen to its own shots and puts the camera where each wants. */
    static void clientTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        boolean ui = now.name().startsWith("letters_ui");
        if (!owns(now) || !ui) {
            if (mc.screen instanceof FluttergramScreen) mc.setScreen(null);
            FluttergramScreen.debugName = null;
            FluttergramScreen.debugEnclose = null;
            FluttergramScreen.debugStamp = -1;
        }
        if (mc.screen instanceof IconScreen && !now.name().equals("letters_icons")) mc.setScreen(null);
        if (!owns(now)) return;
        if (timer <= 30 && now.film() == 0) mc.options.fov().set(70);
        if (now.name().endsWith("_3p") && timer <= 30) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        if (now.name().equals("letters_icons") && timer == 20) mc.setScreen(new IconScreen());
        if (ui && timer == 20) {
            String name = now.name();
            FluttergramScreen.look = name.charAt("letters_ui".length()) - '0';
            boolean open = name.endsWith("_open");
            FluttergramScreen.debugName = open ? null : "Coco";
            FluttergramScreen.debugEnclose = open ? null : new int[]{1, 3};
            FluttergramScreen.debugStamp = name.endsWith("_hit") ? 4.4f : name.endsWith("_sealed") ? 15f : -1;
            mc.setScreen(new FluttergramScreen(InteractionHand.MAIN_HAND));
        }
    }

    /** Both items in each look, big, on plain ground, and at the size the inventory shows them. */
    static final class IconScreen extends Screen {
        IconScreen() {
            super(Component.empty());
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
            g.fill(0, 0, width, height, 0xFF8B8B8B);
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            renderBackground(g, mx, my, pt);
            int cell = width / 6;
            float big = Math.min(cell, height / 2.6f) / 16f * 0.8f;
            for (int row = 0; row < 2; row++) {
                for (int k = 0; k < 3; k++) {
                    ItemStack st = new ItemStack(row == 0 ? ModItems.SEALCHAIR.get() : ModItems.FLUTTERGRAM.get());
                    SealchairRenderer.look = k;
                    FluttergramRenderer.look = k;
                    float cx = (k * 2 + 1) * cell, cy = height * (row == 0 ? 0.27f : 0.72f);
                    g.pose().pushPose();
                    g.pose().translate(cx - 8 * big - cell * 0.35f, cy - 8 * big, 0);
                    g.pose().scale(big, big, big);
                    g.renderItem(st, 0, 0);
                    g.pose().popPose();
                    g.flush();
                    // and as small as in a slot, at the same gui scale
                    g.renderItem(st, Math.round(cx + cell * 0.55f), Math.round(cy - 8));
                    g.flush();
                }
            }
            SealchairRenderer.look = 0;
            FluttergramRenderer.look = 0;
        }
    }
}
