package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.entity.StrangerEntity;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.page.GlyphLibrary;
import com.fimkov.witchsatelier.glyph.page.PageService;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The store gallery, second take: four quiet stills in the player's own skin ({@code -Pskin=<png>}). A cottage
 * after Petrification, a glyph glowing on a stone floor, the witch before the Stranger in his passage, and the
 * witch high in the sky in the middle of a push on her shoes. Each is a short film; the still is picked from it.
 */
final class GalleryShots {
    private GalleryShots() {}

    private static final BlockPos B = VisualCheck.BASE;

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        if (!System.getProperty("witchsatelier.visualcheck", "all").contains("gallery_")) return out;
        out.add(new VisualCheck.Shot("gallery_stone", 60, l -> { ShowcaseShots.scene(l, 6); l.setDayTime(12350); },
                new Vec3(-11.5, B.getY() + 4.0, 16.5), -146, 7, false, 300, GalleryShots::stone));
        for (String g : new String[]{"great_lantern", "birds_of_light", "ring_of_fire", "water_horse", "wall_of_wind", "spike_ring", "crystal_lance", "beacon_of_birds", "firestorm", "rising_wave"})
            out.add(new VisualCheck.Shot("gallery_floor_" + g, 60, l -> floor(l, g),
                    new Vec3(-3.4, B.getY() + 3.6, 5.0), -137, 27, false, 150, GalleryShots::floorFilm));
        out.add(new VisualCheck.Shot("gallery_stranger", 50, l -> ShowcaseShots.passageVillage(l, "plains", true),
                new Vec3(2.4, B.getY() + 2.62, 11.5), 175, 7, false, 90, GalleryShots::stranger));
        // Distant Horizons builds its far terrain while she hangs high over the start of the push (a long still)
        out.add(new VisualCheck.Shot("gallery_lodwarm", 300, l -> { dashSet(l); var p = VisualCheck.player(l.getServer());
                    if (p != null) { p.getAbilities().flying = true; p.onUpdateAbilities(); } },
                new Vec3(DX, DY + 30, DZ), 180, 10, true));
        for (int d = 0; d < 4; d++) {
            float yaw = d * 90;
            out.add(new VisualCheck.Shot("gallery_scout_" + d, 200, GalleryShots::dashSet, new Vec3(DX, DY + 40, DZ), yaw, 12, true));
        }
        out.add(new VisualCheck.Shot("gallery_dash", 40, GalleryShots::dashSet,
                new Vec3(DX, DY, DZ), 180, 0, false, 190, GalleryShots::dash));
        return out;
    }

    // ------------------------------------------------------------------------------------------- the stand-in

    private static RemotePlayer coco;

    /** The witch in the player's skin, no hat over it (the skin has its own), put where she stands this tick. */
    private static void stand(Vec3 at, float yaw, float pitch, ItemStack hand) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.level == null) return;
            FilmSkin.apply(mc);
            mc.options.hideGui = true;
            if (coco == null || coco.isRemoved() || coco.level() != mc.level) {
                coco = ShowcaseShots.witch(mc.level, "gallery-coco");
                coco.setId(Integer.MAX_VALUE - 97);
                coco.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                coco.setItemSlot(EquipmentSlot.MAINHAND, hand);
                mc.level.addEntity(coco);
            }
            coco.moveTo(at.x, at.y, at.z, yaw, pitch);
            coco.xo = at.x; coco.yo = at.y; coco.zo = at.z;
            coco.setYHeadRot(yaw); coco.yHeadRotO = yaw;
            coco.yBodyRot = yaw; coco.yBodyRotO = yaw;
            coco.xRotO = pitch;
        });
    }

    private static void away() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (coco != null && mc.level != null) mc.level.removeEntity(coco.getId(), Entity.RemovalReason.DISCARDED);
            coco = null;
        });
    }

    // ----------------------------------------------------------------------------------------- the cottage

    private static void stone(ServerLevel l, int t) {
        if (t == 1) away();
        ShowcaseShots.stoneOut(l, t);
        // she watches from the path, a little way off
        stand(new Vec3(-5.2, B.getY() + 1, 9.6), -149, 6, new ItemStack(ModItems.INK_PEN.get()));
    }

    // ------------------------------------------------------------------------------------- the floor glyph

    private static SpellFilms.Glyph glyph;

    private static void floor(ServerLevel l, String name) {
        ShowcaseShots.scene(l, 8);
        // a round floor of old stone in the meadow, worn at the rim
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
            double d = Math.hypot(x, z);
            if (d > 5.2) continue;
            var s = d > 4.3 ? ((x * 7 + z * 3) % 3 == 0 ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS)
                    : (x + z) % 2 == 0 ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_STONE;
            l.setBlock(B.offset(x, 0, z), s.defaultBlockState(), 3);
            for (int y = 1; y <= 2; y++) l.setBlock(B.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
        }
        l.setDayTime(12650);
        var plane = SurfacePlane.of(B, Direction.UP);
        glyph = SpellFilms.page(GlyphLibrary.byName(name), plane, plane.toUV(Vec3.atCenterOf(B).add(0, 0.5, 0)), 2.7, new Vec3(0, 0, -1));
        GlyphService.inscribe(l, glyph.plane(), glyph.open(), null);
    }

    private static void floorFilm(ServerLevel l, int t) {
        if (t == 1) away();
        if (t == 30 && glyph != null) GlyphService.inscribe(l, glyph.plane(), glyph.closer(), null);
        stand(new Vec3(3.0, B.getY() + 1, 1.9), 115, 32, new ItemStack(ModItems.INK_PEN.get()));
    }

    // ----------------------------------------------------------------------------------------- the Stranger

    private static void stranger(ServerLevel l, int t) {
        if (t == 1) away();
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        var found = l.getEntitiesOfClass(StrangerEntity.class, new AABB(B).inflate(30));
        if (found.isEmpty()) return;
        StrangerEntity s = found.get(0);
        Vec3 ahead = new Vec3(0, 0, 1), right = new Vec3(-ahead.z, 0, ahead.x);
        Vec3 feet = new Vec3(s.getX(), B.getY() + 1, s.getZ());
        Vec3 her = feet.add(ahead.scale(2.0)).add(right.scale(0.55));
        float faceHim = 194;
        stand(her, faceHim, 18, ItemStack.EMPTY);
        if (t == 3) {
            Vec3 eye = feet.add(ahead.scale(5.4)).add(right.scale(-0.75)).add(0, 1.45, 0);
            Vec3 look = feet.add(ahead.scale(1.1)).add(0, 0.9, 0).subtract(eye);
            float camYaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
            float camPitch = (float) -Math.toDegrees(Math.atan2(look.y, Math.hypot(look.x, look.z)));
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(l, eye.x, eye.y - p.getEyeHeight(), eye.z, camYaw, camPitch);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> mc.options.fov().set(58));
        }
    }

    // --------------------------------------------------------------------------------------------- the push

    private static final ArmorStand[] CAM = new ArmorStand[1];
    private static final int[] FROM = {-1};

    /** Far out west of the test area, over untouched land, at sunset. */
    private static final double DX = -520.5, DY = 172, DZ = 200.5;
    private static boolean hooked;
    private static volatile boolean flying;

    private static void dashSet(ServerLevel l) {
        l.setDayTime(10600);
        var p = VisualCheck.player(l.getServer());
        if (p != null) {
            p.getInventory().clearContent();
            SpellFilms.flightShoes(p);
        }
        CAM[0] = null;
        FROM[0] = -1;
        flying = false;
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            FilmSkin.apply(mc);
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.renderDistance().set(12);
            if (!hooked) {
                hooked = true;
                // the camera keeps step with her on the client's own ticks, so she never slides out of frame
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> follow());
            }
        });
    }

    private static void follow() {
        Minecraft mc = Minecraft.getInstance();
        var c = CAM[0];
        if (!flying || c == null || mc.player == null) return;
        c.setOldPosAndRot();
        c.setPos(mc.player.getX() + 5.4, mc.player.getY() + 1.6, mc.player.getZ() + 0.3);
        c.setYRot(92); c.yRotO = 92;
        c.setXRot(12); c.xRotO = 12;
        c.yHeadRot = 92; c.yHeadRotO = 92;
    }

    private static void dash(ServerLevel l, int t) {
        if (t == 1) away();
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        if (t == 8) {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
        if (t == 10) PageService.handleBootsJoin(p);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player == null || mc.level == null) return;
            mc.options.hideGui = true;
            if (t == 1) {
                // a camera off to her east, looking west into the low sun past her
                var c = new ArmorStand(mc.level, mc.player.getX() + 5.4, mc.player.getY() + 1.6, mc.player.getZ());
                c.setInvisible(true);
                CAM[0] = c;
                flying = true;
                mc.setCameraEntity(c);
                mc.options.fov().set(50);
            }
            mc.player.setYRot(180);
            mc.player.yRotO = 180;
            mc.player.setXRot(2);
            mc.player.xRotO = 2;
            if (FROM[0] < 0 && com.fimkov.witchsatelier.client.fx.SpellFxClient.soaring(mc.player)) FROM[0] = t;
            int k = FROM[0] < 0 ? -1 : t - FROM[0];
            // a short rise, then three pushes struck fast for a rush
            mc.options.keyUp.setDown(k >= 0 && k < 150);
            mc.options.keyJump.setDown(k >= 0 && k < 12);
            mc.options.keySprint.setDown(k == 50 || k == 51 || k == 56 || k == 57 || k == 62 || k == 63);
            if (t == 188) { flying = false; mc.setCameraEntity(mc.player); }
        });
    }
}
