package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.item.attire.WitchAttireItem;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The cloth mantles in every look, for choosing between them: worn by the player seen from the front and the back
 * ({@code mantle_<id>_<look>_front|back}), and filmed on someone else walking about
 * ({@code film_mantle_<id>_<look>_walk}); the Wingcloak also leaps, opens into a glide and lands
 * ({@code film_mantle_wingcloak_<look>_glide}).
 */
final class MantleShots {
    private MantleShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;
    private static final String[] IDS = {"wingcloak", "brimhat_mantle", "mirror_mantle"};

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("mantle_") || s.name().startsWith("film_mantle_");
    }

    private static Item item(String id) {
        return switch (id) {
            case "wingcloak" -> ModItems.WINGCLOAK.get();
            case "brimhat_mantle" -> ModItems.BRIMHAT_MANTLE.get();
            default -> ModItems.MIRROR_MANTLE.get();
        };
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        Vec3 eye = new Vec3(0.5, 222.62, 0.5);
        for (String id : IDS)
            for (int look = 1; look <= 3; look++) {
                int k = look;
                Item it = item(id);
                String n = "mantle_" + id + "_" + k;
                out.add(new VisualCheck.Shot(n + "_front", 34, l -> wear(l, it, k), eye, 180, 8, false));
                out.add(new VisualCheck.Shot(n + "_back", 34, l -> wear(l, it, k), eye, 180, 8, false));
                out.add(new VisualCheck.Shot("film_" + n + "_walk", 20, l -> stage(l, k), new Vec3(0.1, 222.7, 4.6), 180, 6, true, 215,
                        (l, t) -> walker(t, it, MantleShots::walkScript, false)));
                if (id.equals("wingcloak"))
                    out.add(new VisualCheck.Shot("film_" + n + "_glide", 20, l -> stage(l, k), new Vec3(0.1, 226.2, 4.4), 180, 38, true, 130,
                            (l, t) -> walker(t, it, MantleShots::glideScript, true)));
            }
        return out;
    }

    private static void ground(ServerLevel l) {
        VisualCheck.clear(l, BASE, 16);
        VisualCheck.platform(l, BASE, 8);
        l.setDayTime(6000);
        l.setWeatherParameters(12000, 0, false, false);
    }

    private static void wear(ServerLevel l, Item item, int look) {
        WitchAttireItem.mantleLook = look;
        ground(l);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().clearContent();
        for (EquipmentSlot s : EquipmentSlot.values()) p.setItemSlot(s, ItemStack.EMPTY);
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(item));
    }

    private static void stage(ServerLevel l, int look) {
        WitchAttireItem.mantleLook = look;
        ground(l);
        var p = VisualCheck.player(l.getServer());
        if (p != null) {
            p.getInventory().clearContent();
            for (EquipmentSlot s : EquipmentSlot.values()) p.setItemSlot(s, ItemStack.EMPTY);
        }
    }

    /** Where the walker is on one tick: position, facing, and whether she is gliding. */
    private record Beat(double x, double y, float yaw, boolean glide) {}

    private interface Script {
        Beat at(int t, Beat last);
    }

    private static RemotePlayer walker;
    private static double vy;

    /**
     * Seen from the side: she stands, walks right, stops dead, turns to face the camera, turns away and walks back with
     * a hop, stops, shows her back, and turns side-on again.
     */
    private static Beat walkScript(int t, Beat b) {
        double ground = BASE.getY() + 1;
        double x = b.x;
        if (t >= 20 && t < 44) x += 0.2;
        if (t >= 112 && t < 140) x -= 0.17;
        float yaw;
        if (t < 70) yaw = -90;
        else if (t < 78) yaw = -90 + (t - 70) * 11.25f;
        else if (t < 100) yaw = 0;
        else if (t < 108) yaw = (t - 100) * 11.25f;
        else if (t < 165) yaw = 90;
        else if (t < 173) yaw = 90 + (t - 165) * 11.25f;
        else if (t < 195) yaw = 180;
        else yaw = 180 + Math.min(8, t - 195) * 11.25f;
        double y = b.y;
        boolean onGround = y <= ground + 1e-4;
        if (onGround && t == 124) vy = 0.42;
        y += vy;
        if (y <= ground) { y = ground; vy = 0; } else vy = (vy - 0.08) * 0.98;
        return new Beat(x, y, yaw, false);
    }

    /** She runs in, leaps, opens the cloak into a glide (the gust throws her up), sails across and lands. */
    private static Beat glideScript(int t, Beat b) {
        double ground = BASE.getY() + 1;
        double x = b.x, y = b.y;
        boolean glide = b.glide;
        if (t >= 10 && t < 22) x += 0.22;
        if (t == 22) vy = 0.42;
        if (t > 22 && !glide && y > ground) x += 0.14;
        if (t == 28) glide = true;
        if (glide) {
            x += 0.045;
            if (t == 29) vy = Math.max(vy, 0) + 0.28;
            y += vy;
            vy += (-0.035 - vy) * 0.1;
            if (y <= ground) { y = ground; vy = 0; glide = false; }
        } else {
            y += vy;
            if (y <= ground) { y = ground; vy = 0; } else vy = (vy - 0.08) * 0.98;
        }
        return new Beat(x, y, -90, glide);
    }

    private static Beat beat;

    private static void walker(int t, Item item, Script script, boolean flight) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.level == null) return;
            double ground = BASE.getY() + 1;
            if (t == 1) {
                mc.options.hideGui = true;
                mc.options.fov().set(flight ? 62 : 48);
                if (walker != null) mc.level.removeEntity(walker.getId(), Entity.RemovalReason.DISCARDED);
                walker = new RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("mantlewearer".getBytes()), "Wearer"));
                walker.setId(Integer.MAX_VALUE - 92);
                beat = new Beat(flight ? -5.0 : -2.4, ground, -90, false);
                vy = 0;
                walker.moveTo(beat.x, beat.y, 0.5, -90, 0);
                walker.xo = beat.x; walker.yo = beat.y; walker.zo = 0.5;
                walker.setYHeadRot(-90); walker.yHeadRotO = -90; walker.yBodyRot = -90; walker.yBodyRotO = -90;
                walker.setItemSlot(EquipmentSlot.CHEST, new ItemStack(item));
                mc.level.addEntity(walker);
            }
            if (walker == null || t < 2) return;
            boolean was = beat.glide;
            beat = script.at(t, beat);
            if (beat.glide && !was) walker.startFallFlying();
            if (!beat.glide && was) walker.stopFallFlying();
            walker.lerpTo(beat.x, beat.y, 0.5, beat.yaw, beat.glide ? 8 : 0, 1);
            walker.lerpHeadTo(beat.yaw, 1);
            walker.setOnGround(beat.y <= ground + 1e-4);
            if (t >= (flight ? 127 : 212)) {
                mc.options.hideGui = false;
                mc.options.fov().set(70);
                mc.level.removeEntity(walker.getId(), Entity.RemovalReason.DISCARDED);
                walker = null;
            }
        });
    }

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        if (now.name().startsWith("film_")) return;
        if (mc.screen != null) mc.setScreen(null);
        if (timer <= 30) {
            mc.options.fov().set(50);
            mc.options.setCameraType(now.name().endsWith("_back") ? CameraType.THIRD_PERSON_BACK : CameraType.THIRD_PERSON_FRONT);
        }
    }
}
