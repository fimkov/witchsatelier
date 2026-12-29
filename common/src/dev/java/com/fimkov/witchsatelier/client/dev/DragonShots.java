package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Act;
import com.fimkov.witchsatelier.entity.LabyrinthDragonEntity.Mood;
import com.fimkov.witchsatelier.registry.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The labyrinth dragon among block houses under a dim sky: stills of its build ({@code dragon_*}) and a film of each thing it
 * does ({@code film_dragon_*}). It is a real one on the server; the shot moves it and tells it what to do.
 */
final class DragonShots {
    private DragonShots() {}

    private static final BlockPos B = VisualCheck.BASE;
    private static final double G = B.getY() + 1;
    private static LabyrinthDragonEntity d;

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        out.add(still("side", 50, l -> at(l, 0, 1.5, 0).gaze(new Vec3(0, G + 1.6, 13)), new Vec3(-24, G + 5.2, 0), -90, 1));
        out.add(still("quarter", 50, l -> { at(l, 0, -2, 0).gaze(new Vec3(-7, G + 4, 16)); figure(l, -4.5, 7); }, new Vec3(-13, G + 3.6, 15), -140, -5));
        out.add(still("behind", 50, l -> at(l, 0, 0, 0).gaze(new Vec3(6, G + 4, 12)), new Vec3(11, G + 8, -21), 28, 11));
        out.add(still("mouth", 40, l -> { at(l, 0, -4, 0).gaze(new Vec3(-3, G + 5, 14)); d.mood(Mood.HUNTING); LATE.run = () -> d.act(Act.ROAR); LATE.at = 44; }, new Vec3(-7.5, G + 6.2, 12), -135, -10));
        out.add(still("eye", 30, l -> at(l, 0, -3, 0).gaze(new Vec3(-9, G + 6, 9)), new Vec3(-5.2, G + 7.2, 6.6), -130, -13));
        out.add(still("sleep", 50, l -> { at(l, 0, 0, 0).act(Act.SLEEP); figure(l, -6, 5); }, new Vec3(-10, G + 9, 12), -140, 33));
        out.add(still("wings", 60, l -> { at(l, 0, 0, 0).gaze(new Vec3(0, G + 8, 40)); d.setNoGravity(true); d.setPos(0, G + 6, -4); d.setOnGround(false); d.act(Act.GLIDE); }, new Vec3(-9, G + 6, 17), -152, -11));
        out.add(still("above", 50, l -> { at(l, 0, 0, 0).gaze(new Vec3(3, G + 2, 14)); figure(l, 4, 9); }, new Vec3(0, G + 27, 0.5), 180, 88));
        out.add(still("face", 40, l -> { at(l, 0, -3, 0).mood(Mood.HUNTING); d.gaze(new Vec3(0, G + 3.4, 12)); LATE.run = () -> d.act(Act.SNAP); LATE.at = 16; }, new Vec3(0, G + 5.6, 17.5), 180, 3));
        out.add(still("far", 50, l -> at(l, 0, -18, 0), new Vec3(-6, G + 5, 28), -174, 0));

        out.add(film("walk", 58, new Vec3(-21, G + 4.5, 0.5), -90, -1, 200, l -> { uneven(l); at(l, 0, -13, 0); }, (l, t) -> { if (t > 12 && t < 172) go(0, 0.13); }));
        out.add(film("walk_front", 44, new Vec3(-9, G + 4.5, 26), -160, -2, 200, l -> { uneven(l); at(l, 0, -13, 0); }, (l, t) -> { if (t > 12 && t < 175) go(0, 0.13); }));
        out.add(film("run", 60, new Vec3(-25, G + 5, 0), -90, 3, 90, l -> { at(l, 0, -20, 0).mood(Mood.HUNTING); d.gaze(new Vec3(0, G + 2, 34)); }, (l, t) -> { if (t > 8 && t < 82) go(0, Math.min(0.5, (t - 8) * 0.03)); }));
        out.add(film("turn", 56, new Vec3(-15, G + 9, 16), -137, 20, 200, l -> at(l, 0, 0, 0), (l, t) -> {
            if (t > 15 && t <= 75) turn(2.5f);
            if (t > 110 && t <= 165) turn(-3);
        }));
        out.add(film("idle", 50, new Vec3(-14, G + 5, 15), -138, 0, 240, l -> at(l, 0, 0, 0), (l, t) -> {
            if (t == 70) d.gaze(new Vec3(-14, G + 3, 12));
            if (t == 120) { d.mood(Mood.WARY); d.gaze(new Vec3(10, G + 1, 14)); }
            if (t == 150) d.gaze(new Vec3(-8, G + 1, 14));
            if (t == 195) { d.mood(Mood.CALM); d.gaze(null); }
        }));
        Vec3 close = new Vec3(-17, G + 5, 12);
        out.add(film("snap", 54, close, -115, 3, 90, l -> hunting(l, 0, 9), strike(Act.SNAP, false)));
        out.add(film("claw", 54, new Vec3(-13, G + 5, 16), -140, 5, 90, l -> hunting(l, 0, 7), strike(Act.CLAW, true)));
        out.add(film("tail", 60, new Vec3(11.5, G + 9.5, 14), 148, 25, 100, l -> hunting(l, 8, 1), strike(Act.TAIL, true)));
        out.add(film("smash", 60, close.add(-3, 0, -2), -112, -1, 100, l -> hunting(l, 0, 7), strike(Act.SMASH, false)));
        out.add(film("roar", 58, new Vec3(-10, G + 3.5, 18), -148, -9, 120, l -> hunting(l, 0, 13), strike(Act.ROAR, false)));
        out.add(film("peer", 54, new Vec3(11, G + 5, 4.5), 72, 12, 230, l -> {
            at(l, 0, 0, 0);
            house(l, -3, 9, 7, 6, 4);
            l.setBlock(B.offset(0, 2, 9), Blocks.AIR.defaultBlockState(), 2);
            l.setBlock(B.offset(0, 3, 9), Blocks.AIR.defaultBlockState(), 2);
        }, (l, t) -> {
            Vec3 window = new Vec3(0.5, G + 2, 9);
            if (t == 15) { d.mood(Mood.WARY); d.gaze(new Vec3(0.5, G + 0.5, 8)); d.act(Act.SNIFF); }
            if (t == 95) { d.gaze(window); d.act(Act.PEER); }
            if (t == 195) { d.act(Act.NONE); d.gaze(null); }
        }));
        out.add(film("window", 60, new Vec3(0.5, G + 1.9, 13.6), 180, -2, 130, l -> {
            at(l, 0, 0, 0).mood(Mood.WARY);
            house(l, -3, 9, 7, 6, 4);
            for (int x = -1; x <= 1; x++) for (int y = 2; y <= 3; y++) l.setBlock(B.offset(x, y, 9), Blocks.AIR.defaultBlockState(), 2);
        }, (l, t) -> {
            if (t == 8) { d.gaze(new Vec3(0.5, G + 2, 9)); d.act(Act.PEER); }
        }));
        out.add(film("fly", 66, new Vec3(-31, G + 6, 1), -90, -5, 170, l -> { at(l, 0, -22, 0).mood(Mood.HUNTING); }, DragonShots::fly));
        out.add(film("settle", 52, new Vec3(-14, G + 6.5, 14), -135, 14, 235, l -> at(l, 0, 0, 0), (l, t) -> { if (t == 12) d.act(Act.SETTLE); }));
        out.add(film("wake", 54, new Vec3(-14, G + 6.5, 14), -135, 8, 150, l -> at(l, 0, 0, 0).act(Act.SLEEP), (l, t) -> { if (t == 40) d.act(Act.WAKE); }));
        out.add(film("stagger", 52, new Vec3(-14, G + 5, 14), -135, 2, 90, l -> hunting(l, 0, 14), strike(Act.STAGGER, false)));
        out.add(film("hurt", 56, new Vec3(-23, G + 6, 2), -90, 4, 150, l -> at(l, 0, -9, 0).mood(Mood.HURT), (l, t) -> {
            if (t > 10) go(0, 0.09);
            if (t == 60) d.hurt(l.damageSources().generic(), 1);
        }));
        // killed in earnest; only the corpse is kept from fading before the fall is over
        out.add(film("die", 62, new Vec3(11.5, G + 8, 14), 138, 18, 170, l -> at(l, 0, 0, 0).mood(Mood.HURT), (l, t) -> {
            if (t == 15) { d.hurt(l.damageSources().generic(), 10000); d.act(Act.DIE); }
            d.deathTime = Math.min(d.deathTime, 1);
        }));
        return out;
    }

    // ------------------------------------------------------------------------------------------------ direction

    /** A still whose dragon does something at its moment, counted down from the shot's own wait. */
    private static final class LATE {
        static Runnable run;
        static int at;
    }

    static void clientTick(Minecraft mc, int timer) {
        if (LATE.run == null || timer != LATE.at) return;
        Runnable r = LATE.run;
        LATE.run = null;
        var server = mc.getSingleplayerServer();
        if (server != null) server.execute(r);
    }

    /** The body goes where it is turned at once, as it does under its own mind, not when the game's common creature would follow its head. */
    static void turnTick(Minecraft mc) {
        if (mc.level != null) for (var e : mc.level.entitiesForRendering()) if (e instanceof LabyrinthDragonEntity c) c.yBodyRot = c.getYRot();
    }

    private static BiConsumer<ServerLevel, Integer> strike(Act a, boolean left) {
        return (l, t) -> { if (t == 14) d.act(a, left); };
    }

    private static void go(double x, double z) {
        d.move(MoverType.SELF, new Vec3(x, 0, z));
    }

    private static void turn(float by) {
        face(d.getYRot() + by);
    }

    private static void face(float yaw) {
        d.setYRot(yaw);
        d.yBodyRot = d.yHeadRot = yaw;
    }

    /** Up from a crouch, over the roofs with a turn, and down again. */
    private static void fly(ServerLevel l, int t) {
        if (t == 10) d.act(Act.CROUCH);
        if (t == 27) { d.setNoGravity(true); d.act(Act.LEAP); }
        if (t == 48) d.act(Act.GLIDE);
        if (t > 27 && t < 122) {
            float k = (t - 27) / 95f;
            double up = 11 * Math.sin(Math.PI * Math.pow(k, 0.8));
            float yaw = (float) (28 * Math.sin(Math.PI * 2 * k));
            double z = -22 + 40 * k, x = d.getX() - Math.sin(Math.toRadians(yaw)) * 0.42;
            d.setDeltaMovement(Vec3.ZERO);
            d.setPos(x, G + Math.max(0, up), z);
            d.setOnGround(false);
            face(yaw);
        }
        if (t == 122) { d.setPos(d.getX(), G, d.getZ()); d.setNoGravity(false); d.act(Act.LAND); }
    }

    // ------------------------------------------------------------------------------------------------ the stage

    private static LabyrinthDragonEntity at(ServerLevel l, double x, double z, float yaw) {
        // the side it curls to and the eye it looks with go by its number: the same in every take
        // (its parts take numbers too, twelve in all, so something small moves the count on)
        do {
            EntityType.MARKER.create(l);
            d = ModEntities.LABYRINTH_DRAGON.get().create(l);
        } while ((d.getId() & 3) != 1);
        d.moveTo(x, G, z, yaw, 0);
        d.setPersistenceRequired();
        d.setSilent(true);
        d.puppet = true;
        face(yaw);
        l.addFreshEntity(d);
        return d;
    }

    private static void hunting(ServerLevel l, double x, double z) {
        at(l, 0, 0, 0).mood(Mood.HUNTING);
        d.gaze(new Vec3(x, G + 0.9, z));
        figure(l, x, z);
    }

    /** Someone as tall as a player, for the measure of it. */
    private static void figure(ServerLevel l, double x, double z) {
        var s = EntityType.ARMOR_STAND.create(l);
        if (s == null) return;
        s.moveTo(x, G, z, 180, 0);
        s.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
        s.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
        s.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.LEATHER_LEGGINGS));
        l.addFreshEntity(s);
    }

    private static VisualCheck.Shot still(String name, int fov, Consumer<ServerLevel> set, Vec3 eye, float yaw, float pitch) {
        // the first take waits for the town to be seen
        return new VisualCheck.Shot("dragon_" + name, name.equals("side") ? 500 : 80, l -> { stage(l, fov); set.accept(l); }, eye, yaw, pitch, false);
    }

    private static VisualCheck.Shot film(String name, int fov, Vec3 eye, float yaw, float pitch, int ticks, Consumer<ServerLevel> set, BiConsumer<ServerLevel, Integer> during) {
        return new VisualCheck.Shot("film_dragon_" + name, 50, l -> { stage(l, fov); set.accept(l); }, eye, yaw, pitch, false, ticks, during);
    }

    /** Streets between flat roofed houses of grey stone, late in the day. */
    private static void stage(ServerLevel l, int fov) {
        LATE.run = null;
        for (var old : l.getEntities(ModEntities.LABYRINTH_DRAGON.get(), e -> true)) old.discard();
        StrangerShots.ground(l);
        for (int x = -46; x <= 46; x++) for (int z = -46; z <= 46; z++) {
            int h = Math.floorMod(x * 31 + z * 57 + x * z * 7, 19);
            BlockState s = (h < 3 ? Blocks.ANDESITE : h < 5 ? Blocks.COBBLESTONE : Blocks.STONE).defaultBlockState();
            if (l.getBlockState(B.offset(x, 0, z)) != s) l.setBlock(B.offset(x, 0, z), s, 2);
        }
        int[][] houses = {{13, -30, 9, 10, 8}, {13, -17, 8, 9, 11}, {13, -5, 10, 8, 7}, {13, 6, 8, 11, 9}, {26, -26, 9, 22, 13}, {27, 0, 9, 18, 12},
                {-12, -44, 9, 9, 9}, {0, -45, 10, 9, 12}, {13, -44, 9, 9, 7}, {-24, -40, 9, 12, 12}, {-36, -30, 9, 14, 9},
                {-42, -14, 9, 12, 13}, {-44, 0, 9, 11, 10}, {-42, 13, 9, 13, 12}, {-34, 30, 12, 9, 11}, {-20, 32, 9, 10, 13}, {-9, 34, 10, 9, 10}, {3, 33, 9, 10, 12}, {14, 30, 11, 9, 9}, {28, 24, 9, 14, 12},
                {38, -40, 8, 30, 14}, {38, -6, 8, 30, 10}, {25, -44, 10, 8, 11}, {-44, -44, 12, 12, 13}};
        for (int[] h : houses) house(l, h[0], h[1], h[2], h[3], h[4]);
        l.setDayTime(12500);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.options.fov().set(fov));
    }

    /** A block of a house with a flat roof and dark square windows. */
    private static void house(ServerLevel l, int x0, int z0, int w, int deep, int high) {
        for (int x = 0; x < w; x++) for (int z = 0; z < deep; z++) for (int y = 1; y <= high; y++) {
            boolean wall = x == 0 || z == 0 || x == w - 1 || z == deep - 1;
            if (!wall && y < high) continue;
            boolean hole = wall && y < high && y % 4 >= 2 && Math.floorMod((x == 0 || x == w - 1 ? z : x), 4) == 2;
            l.setBlock(B.offset(x0 + x, y, z0 + z), (hole ? Blocks.BLACK_CONCRETE : y == high ? Blocks.SMOOTH_STONE : Blocks.STONE_BRICKS).defaultBlockState(), 2);
        }
    }

    /** Ledges, steps and a slab to walk over. */
    private static void uneven(ServerLevel l) {
        for (int x = -3; x <= 3; x++) for (int z = -6; z <= 12; z++) {
            int h = z < -4 ? 1 : z < 0 ? (x < 0 ? 2 : 1) : z < 3 ? 1 : z < 5 ? 0 : z < 8 ? (x > 0 ? 1 : 0) : 0;
            for (int y = 1; y <= h; y++) l.setBlock(B.offset(x, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            if (z == -7 || z == 8 && x < 2) l.setBlock(B.offset(x, h + 1, z), Blocks.STONE_BRICK_SLAB.defaultBlockState(), 2);
        }
    }
}
