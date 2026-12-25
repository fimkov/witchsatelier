package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.block.InkwellBlock;
import com.fimkov.witchsatelier.entity.QuillkitEntity;
import com.fimkov.witchsatelier.entity.QuillkitEntity.Act;
import com.fimkov.witchsatelier.entity.QuillkitEntity.Coat;
import com.fimkov.witchsatelier.entity.QuillkitPerch;
import com.fimkov.witchsatelier.glyph.GlyphService;
import com.fimkov.witchsatelier.glyph.ink.InkType;
import com.fimkov.witchsatelier.glyph.recognize.Pt;
import com.fimkov.witchsatelier.glyph.surface.SurfacePlane;
import com.fimkov.witchsatelier.registry.ModBlocks;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The Quillkit: stills of its build and coats ({@code quillkit_*}), a film of each thing it does ({@code film_quillkit_*})
 * and the montage's scenes ({@code film_quillkit_day_*}). The creature is a real one on the server throughout.
 */
final class QuillkitShots {
    private QuillkitShots() {}

    private static final BlockPos B = VisualCheck.BASE;
    private static final double G = B.getY() + 1;
    private static QuillkitEntity q;
    /** Client ticks into a riding shot, for turning her body to the front once she stands there. */
    private static int LATE;

    static void clientTick(Minecraft mc, VisualCheck.Shot s) {
        if (mc.player == null || !s.name().contains("quillkit_perch") && !s.name().contains("quillkit_shoulder") && !s.name().contains("quillkit_brim") || LATE++ > 60) return;
        mc.player.yBodyRot = mc.player.yBodyRotO = mc.player.getYRot();
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        out.add(still("views", l -> { at(l, -1.1, 0, 0, Coat.RUSSET); at(l, 0, 0, -55, Coat.RUSSET); at(l, 1.1, 0, -90, Coat.RUSSET); at(l, 2.2, 0, 180, Coat.RUSSET); }, new Vec3(0.55, G + 0.75, 2.9), 180, 9));
        out.add(still("coats", l -> { int i = 0; for (Coat c : Coat.values()) at(l, -1.2 + i++ * 0.8, 0, 25 - i * 12, c); }, new Vec3(0, G + 0.6, 2.5), 180, 8));
        out.add(still("close", l -> at(l, 0, 0, -20, Coat.RUSSET), new Vec3(0, G + 0.45, 1.35), 180, 6));
        out.add(still("sit", l -> { at(l, -0.55, 0, 20, Coat.RUSSET).act(Act.WATCH); at(l, 0.55, 0, -70, Coat.ASH).act(Act.WATCH); }, new Vec3(0, G + 0.55, 1.8), 180, 7));
        out.add(still("sleep", l -> { at(l, -0.5, 0, 0, Coat.CREAM).act(Act.SLEEP); at(l, 0.6, 0, -100, Coat.RUSSET).act(Act.SLEEP); }, new Vec3(0, G + 0.85, 1.7), 180, 24));
        out.add(still("inky", l -> { at(l, -0.5, 0, 150, Coat.CREAM).dip(QuillkitEntity.tailColor(InkType.CONJURING)); at(l, 0.6, 0, -110, Coat.RUSSET).dip(QuillkitEntity.tailColor(InkType.WATERPROOF)); }, new Vec3(0, G + 0.7, 1.9), 180, 12));
        out.add(still("kit", l -> { at(l, -0.3, 0, -20, Coat.RUSSET); at(l, 0.45, 0.2, 25, Coat.CREAM).setAge(-24000); }, new Vec3(0, G + 0.5, 1.6), 180, 8));
        for (boolean hat : new boolean[]{false, true})
            out.add(new VisualCheck.Shot("quillkit_perch_" + (hat ? "brim" : "shoulder"), 60, l -> ride(l, hat), new Vec3(0, G + 1.62, 0), 0, 4, false));

        Vec3 near = new Vec3(0, G + 0.6, 1.9);
        out.add(film("idle", near, 180, 10, 200, l -> at(l, 0, 0, -25, Coat.RUSSET), (l, t) -> { if (t == 90) q.act(Act.PREEN); }));
        out.add(film("scurry", new Vec3(0, G + 0.7, 3.3), 180, 8, 170, l -> at(l, -1.7, 0, -90, Coat.RUSSET), (l, t) -> {
            if (t == 6) q.setNoAi(false);
            if (t == 12) q.getNavigation().moveTo(1.7, G, 0, 1.3);
            if (t == 75) q.getNavigation().moveTo(-1.2, G, 0.5, 1.6);
        }));
        out.add(film("sleepy", new Vec3(0, G + 0.75, 1.8), 180, 17, 230, l -> at(l, 0, 0, -30, Coat.RUSSET), (l, t) -> {
            if (t == 20) q.act(Act.SLEEP);
            if (t == 140) q.rouse();
        }));
        out.add(film("pet", near, 180, 10, 130, l -> at(l, 0, 0, -15, Coat.RUSSET), (l, t) -> {
            if (t == 20 || t == 66) { q.act(Act.PET); l.broadcastEntityEvent(q, (byte) 18); }
        }));
        out.add(film("ink", new Vec3(-0.1, G + 0.8, 2.5), 180, 14, 290, l -> {
            at(l, -1.5, 0.1, -90, Coat.CREAM);
            l.setBlock(BlockPos.containing(0.5, G, -0.5), ModBlocks.INKWELL.get().defaultBlockState().setValue(InkwellBlock.FILL, 3), 3);
        }, (l, t) -> {
            if (t == 10) q.setNoAi(false);
            // and away again on inky feet
            if (t == 205) q.getNavigation().moveTo(-1.6, G, 0.9, 1);
        }));
        out.add(film("startle", near, 180, 10, 110, l -> at(l, 0, 0, -25, Coat.ASH), (l, t) -> { if (t == 25) q.startle(q.position().add(0, 0, 1)); }));
        out.add(film("shake", near, 180, 10, 100, l -> at(l, 0, 0, -35, Coat.RUSSET), (l, t) -> { if (t == 20) q.act(Act.SHAKE); }));
        out.add(film("fall", new Vec3(0, G + 1.0, 3.4), 180, 6, 90, l -> { at(l, 0, 0, -30, Coat.RUSSET).setNoGravity(true); q.setPos(0, G + 2.0, 0); }, (l, t) -> { if (t == 8) { q.setNoAi(false); q.setNoGravity(false); } }));
        out.add(film("watch", new Vec3(0, G + 1.05, 2.9), 180, 18, 430, l -> at(l, -1.7, -0.5, -90, Coat.RUSSET), (l, t) -> { if (t == 40) q.setNoAi(false); draw(l, t); }));
        out.add(new VisualCheck.Shot("film_quillkit_shoulder", 60, l -> ride(l, false), new Vec3(0, G + 1.62, 0), 0, 4, false, 200, (l, t) -> walkAbout(t)));
        out.add(new VisualCheck.Shot("film_quillkit_brim", 60, l -> ride(l, true), new Vec3(0, G + 1.62, 0), 0, 4, false, 200, (l, t) -> walkAbout(t)));
        out.add(film("prints", new Vec3(0, G + 1.3, 2.3), 180, 32, 200, l -> {
            at(l, -1.6, 0, -90, Coat.CREAM);
            q.dip(0x3A2A78);
        }, (l, t) -> {
            if (t == 6) q.setNoAi(false);
            if (t == 12) q.getNavigation().moveTo(1.5, G, 0, 0.9);
            if (t == 90) q.getNavigation().moveTo(-0.6, G, 0.8, 0.9);
        }));
        // what a crowd costs: the same view empty, then with 80 of them, the frame rate in the log
        for (int n : new int[]{0, 80})
            out.add(film("crowd_" + n, new Vec3(0, G + 2.2, 7), 180, 18, 160, l -> {
                for (int i = 0; i < n; i++) live(l, i % 10 - 4.5, i / 10 - 4, i * 37, Coat.values()[i % 4]).dip(0x3A2A78);
            }, (l, t) -> { if (t % 40 == 0) com.fimkov.witchsatelier.WitchsAtelier.LOGGER.info("[visualcheck] scene quillkits {} fps {} server tick {} ms", n, Minecraft.getInstance().getFps(), String.format("%.2f", l.getServer().getAverageTickTimeNanos() / 1e6)); }));
        return out;
    }

    private static VisualCheck.Shot still(String name, Consumer<ServerLevel> set, Vec3 eye, float yaw, float pitch) {
        return new VisualCheck.Shot("quillkit_" + name, 60, l -> { stage(l); set.accept(l); }, eye, yaw, pitch, false);
    }

    private static VisualCheck.Shot film(String name, Vec3 eye, float yaw, float pitch, int ticks, Consumer<ServerLevel> set, BiConsumer<ServerLevel, Integer> during) {
        return new VisualCheck.Shot("film_quillkit_" + name, 30, l -> { stage(l); set.accept(l); }, eye, yaw, pitch, false, ticks, during);
    }

    /** A meadow with birches behind. */
    private static void stage(ServerLevel l) {
        StrangerShots.ground(l);
        for (int x = -16; x <= 16; x++) for (int z = -16; z <= 16; z++) {
            l.setBlock(B.offset(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState(), 3);
            int h = Math.floorMod(x * 31 + z * 57 + x * z * 7, 23);
            if (z < -2 || z > 6) {
                if (h < 5) l.setBlock(B.offset(x, 1, z), Blocks.SHORT_GRASS.defaultBlockState(), 2);
                else if (h == 6) l.setBlock(B.offset(x, 1, z), Blocks.OXEYE_DAISY.defaultBlockState(), 2);
                else if (h == 7) l.setBlock(B.offset(x, 1, z), Blocks.CORNFLOWER.defaultBlockState(), 2);
            }
        }
        for (int[] t : new int[][]{{-7, -8}, {-2, -11}, {4, -9}, {9, -7}, {-11, -5}}) {
            for (int y = 1; y <= 5; y++) l.setBlock(B.offset(t[0], y, t[1]), Blocks.BIRCH_LOG.defaultBlockState(), 2);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = 4; y <= 7; y++)
                if (Math.abs(x) + Math.abs(z) + Math.max(0, y - 5) < 4 && l.getBlockState(B.offset(t[0] + x, y, t[1] + z)).isAir())
                    l.setBlock(B.offset(t[0] + x, y, t[1] + z), Blocks.BIRCH_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true), 2);
        }
        for (int x = -16; x <= 16; x++) for (int y = 1; y <= 5 + Math.floorMod(x / 3, 2); y++)
            l.setBlock(B.offset(x, y, -15), Blocks.MOSS_BLOCK.defaultBlockState(), 2);
        l.setDayTime(3500);
        ServerPlayer p = VisualCheck.player(l.getServer());
        if (p != null) {
            p.getInventory().clearContent();
            p.setData(com.fimkov.witchsatelier.registry.ModAttachments.QUILLKIT.get(), new net.minecraft.nbt.CompoundTag());
        }
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            mc.options.fov().set(50);
            if (mc.player == null) return;
            QuillkitPerch.client.accept(new QuillkitPerch.Look(mc.player.getId(), (byte) -1, 0));
        });
    }

    /** One that only does what the shot tells it. */
    private static QuillkitEntity at(ServerLevel l, double x, double z, float yaw, Coat coat) {
        live(l, x, z, yaw, coat).setNoAi(true);
        return q;
    }

    private static QuillkitEntity live(ServerLevel l, double x, double z, float yaw, Coat coat) {
        q = ModEntities.QUILLKIT.get().create(l);
        q.moveTo(x, G, z, yaw, 0);
        q.setYBodyRot(yaw);
        q.setYHeadRot(yaw);
        q.coat(coat);
        ServerPlayer p = VisualCheck.player(l.getServer());
        if (p != null) q.tame(p);
        q.setOrderedToSit(false);
        l.addFreshEntity(q);
        // tame ones would run to the camera
        q.setTame(false, true);
        q.setOwnerUUID(null);
        return q;
    }

    private static void ride(ServerLevel l, boolean hat) {
        stage(l);
        ServerPlayer p = VisualCheck.player(l.getServer());
        if (p == null) return;
        if (hat) p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.BRIMHAT_HAT.get()));
        QuillkitPerch.climb(p, live(l, 0, 1, 0, Coat.RUSSET));
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> { mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); mc.options.fov().set(35); });
        LATE = 0;
    }

    private static void walkAbout(int t) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player == null) return;
            double go = t > 60 && t < 130 ? 0.12 : 0;
            float yaw = mc.player.getYRot() * net.minecraft.util.Mth.DEG_TO_RAD;
            mc.player.setDeltaMovement(-Math.sin(yaw) * go, 0, Math.cos(yaw) * go);
            if (t > 95 && t < 150) mc.player.setYRot(mc.player.getYRot() + 1.6f);
        });
    }

    /** A ring drawn before it by a pen that keeps its pace, told to the creatures as a player's pen is. */
    private static void draw(ServerLevel l, int t) {
        int from = 30, to = 190, n = to - from;
        if (t < from || t > to || t % 2 != 0) return;
        ServerPlayer p = VisualCheck.player(l.getServer());
        if (p == null) return;
        SurfacePlane floor = SurfacePlane.of(B, Direction.UP);
        double[] uv = new double[6];
        for (int i = 0; i < 3; i++) {
            double a = (t - from + i) * Math.PI * 1.9 / n + 2.4;
            Pt c = floor.toUV(new Vec3(0.6 + Math.cos(a) * 0.8, G, 0.1 + Math.sin(a) * 0.6));
            uv[i * 2] = c.x();
            uv[i * 2 + 1] = c.y();
        }
        GlyphService.inkWithoutReading(l, floor, List.of(uv), InkType.CONJURING, p.getUUID());
        com.fimkov.witchsatelier.entity.InkScent.drawn(p, floor.toWorld(uv[4], uv[5], 0), QuillkitEntity.tailColor(InkType.CONJURING));
    }
}
