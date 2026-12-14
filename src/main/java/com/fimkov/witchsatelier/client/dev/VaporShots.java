package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.item.artifact.VaporBubbleItem;
import com.fimkov.witchsatelier.registry.ModItems;
import com.fimkov.witchsatelier.util.TimedBlocks;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The Vapor Bubble: its icon; first person at rest, opening, full and pouring; a holder seen from the front and the side
 * (a stand-in player whose use is set the way a watcher's game receives it); and two films, first person (open, gather,
 * float, a long pour filling two bottles, then onto the floor) and third person (the same seen by someone else: a long
 * pour, looking up, letting go).
 */
final class VaporShots {
    private VaporShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;
    private static final Vec3 EYE = new Vec3(0.5, BASE.getY() + 2.62, 0.5);
    private static RemotePlayer standIn;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("vapor_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        out.add(new VisualCheck.Shot("vapor_icon", 30, l -> hold(l, false, false), EYE, 180, 10, true));
        out.add(new VisualCheck.Shot("vapor_fp_idle", 30, l -> hold(l, false, false), EYE, 180, 10, true));
        out.add(new VisualCheck.Shot("vapor_fp_idle_torch", 30, l -> hold(l, true, false), EYE, 180, 10, true));
        out.add(new VisualCheck.Shot("vapor_fp_opening", 60, l -> hold(l, false, false), EYE, 180, 10, true));
        out.add(new VisualCheck.Shot("vapor_fp_gather", 100, l -> hold(l, false, false), EYE, 180, 10, true));
        out.add(new VisualCheck.Shot("vapor_fp_full", 100, l -> hold(l, false, false), EYE, 180, 10, true));
        out.add(new VisualCheck.Shot("vapor_fp_pouring", 100, l -> hold(l, false, false), EYE, 180, 10, true));
        Vec3 front = new Vec3(0.75, BASE.getY() + 2.35, 3.0), side = new Vec3(3.0, BASE.getY() + 2.35, 1.9);
        for (String pose : new String[]{"rest", "gather", "full", "pour"}) {
            out.add(new VisualCheck.Shot("vapor_3p_front_" + pose, 100, l -> hold(l, false, true), front, yaw(front), pitch(front), false));
            out.add(new VisualCheck.Shot("vapor_3p_side_" + pose, 100, l -> hold(l, false, true), side, yaw(side), pitch(side), false));
        }
        out.add(new VisualCheck.Shot("vapor_film_fp", 30, l -> { hold(l, false, false); pit(l); }, EYE, 90, 10, true, 330, VaporShots::fpFilm));
        out.add(new VisualCheck.Shot("vapor_film_cauldron", 30, l -> { hold(l, false, false); cauldron(l); }, EYE, 180, 10, true, 220,
                VaporShots::cauldronFilm));
        Vec3 film = new Vec3(1.9, BASE.getY() + 2.4, 2.7);
        out.add(new VisualCheck.Shot("vapor_film_3p", 30, l -> hold(l, false, true), film, yaw(film), pitch(film), false, 270,
                VaporShots::thirdFilm));
        return out;
    }

    /** Looking from there at the stand-in's hands. */
    private static float yaw(Vec3 from) {
        return (float) Math.toDegrees(Math.atan2(-(0.5 - from.x), 0.9 - from.z));
    }

    private static float pitch(Vec3 from) {
        double dx = 0.5 - from.x, dz = 0.9 - from.z, dy = BASE.getY() + 2.25 - from.y;
        return (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
    }

    private static void hold(ServerLevel l, boolean torch, boolean watcher) {
        VisualCheck.clear(l, BASE, 10);
        VisualCheck.platform(l, BASE, 8);
        l.setDayTime(6000);
        l.setWeatherParameters(12000, 0, false, false);
        // a plain water block sunk in the floor, to hold the bubble's water up against
        l.setBlock(BASE.offset(1, -1, -3), Blocks.STONE.defaultBlockState(), 3);
        l.setBlock(BASE.offset(1, 0, -3), Blocks.WATER.defaultBlockState(), 3);
        var p = VisualCheck.player(l.getServer());
        if (p == null) return;
        p.getInventory().clearContent();
        p.getCooldowns().removeCooldown(ModItems.VAPOR_BUBBLE.get());
        p.setItemSlot(EquipmentSlot.MAINHAND, watcher ? ItemStack.EMPTY : new ItemStack(ModItems.VAPOR_BUBBLE.get()));
        p.setItemSlot(EquipmentSlot.OFFHAND, torch ? new ItemStack(Items.TORCH) : ItemStack.EMPTY);
        if (!watcher) p.getInventory().setItem(5, new ItemStack(Items.GLASS_BOTTLE, 2));
    }

    /** An empty cauldron on the floor just in front of her, for the stream to fill. */
    private static void cauldron(ServerLevel l) {
        l.setBlock(BASE.offset(0, 1, -1), Blocks.CAULDRON.defaultBlockState(), 3);
    }

    /** A drop off the platform's west side, out of reach below, so a pour there goes into a bottle. */
    private static void pit(ServerLevel l) {
        for (int x = -8; x <= -1; x++) for (int z = -3; z <= 3; z++) for (int y = -12; y <= 0; y++)
            l.setBlock(BASE.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
    }

    // ------------------------------------------------------------------ the client's part

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int timer) {
        if (mc.level == null || mc.player == null) return;
        String n = now.name();
        if (n.equals("vapor_icon")) {
            if (!(mc.screen instanceof Icon)) mc.setScreen(new Icon());
            return;
        }
        if (mc.screen instanceof Icon) mc.setScreen(null);
        if (timer <= 40) mc.options.fov().set(n.startsWith("vapor_3p") || n.startsWith("vapor_film_3p") ? 50 : 70);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (n.startsWith("vapor_fp_")) {
            int press = switch (n) {
                case "vapor_fp_opening" -> 7;
                case "vapor_fp_gather" -> 32;
                case "vapor_fp_full", "vapor_fp_pouring" -> 88;
                default -> -1;
            };
            mc.options.keyUse.setDown(press > 0 && timer <= press && timer > 1);
            if (n.equals("vapor_fp_pouring")) mc.player.setXRot(timer > 8 ? 10 : 52);
        }
        if (n.startsWith("vapor_3p_") || n.equals("vapor_film_3p")) {
            RemotePlayer s = standIn(mc);
            if (n.startsWith("vapor_3p_")) {
                String pose = n.substring(n.lastIndexOf('_') + 1);
                int press = switch (pose) { case "gather" -> 32; case "full", "pour" -> 88; default -> -1; };
                using(s, press > 0 && timer <= press);
                look(s, pose.equals("pour") && timer <= 8 ? 50 : 8);
            }
        }
    }

    /** Called when another kind of shot comes up: the stand-in goes, the hands let go. */
    static void finish(Minecraft mc) {
        mc.options.keyUse.setDown(false);
        if (standIn != null && mc.level != null) mc.level.removeEntity(standIn.getId(), Entity.RemovalReason.DISCARDED);
        standIn = null;
    }

    private static RemotePlayer standIn(Minecraft mc) {
        if (standIn == null || standIn.isRemoved()) {
            standIn = new RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("vaporholder".getBytes()), "Holder"));
            standIn.setId(Integer.MAX_VALUE - 93);
            mc.level.addEntity(standIn);
            standIn.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.VAPOR_BUBBLE.get()));
        }
        standIn.moveTo(0.5, BASE.getY() + 1, 0.5, 0, standIn.getXRot());
        standIn.xo = 0.5; standIn.yo = BASE.getY() + 1; standIn.zo = 0.5;
        standIn.setYHeadRot(0); standIn.yHeadRotO = 0; standIn.yBodyRot = 0; standIn.yBodyRotO = 0;
        return standIn;
    }

    private static void look(RemotePlayer s, float pitch) {
        s.xRotO = s.getXRot();
        s.setXRot(pitch);
    }

    @SuppressWarnings("unchecked")
    private static void using(LivingEntity e, boolean on) {
        if (e.isUsingItem() == on) return;
        // what a watcher's game receives from the server: the entity's flags, from which it starts or stops the use
        try {
            var f = LivingEntity.class.getDeclaredField("DATA_LIVING_ENTITY_FLAGS");
            f.setAccessible(true);
            e.getEntityData().set((EntityDataAccessor<Byte>) f.get(null), (byte) (on ? 1 : 0));
        } catch (ReflectiveOperationException x) {
            throw new IllegalStateException(x);
        }
    }

    private static float ease(int t, int a, int b, float from, float to) {
        float k = Mth.clamp((t - a) / (float) (b - a), 0, 1);
        k = k * k * (3 - 2 * k);
        return Mth.lerp(k, from, to);
    }

    /**
     * First person: at rest facing a drop, then held open while it gathers, and tipped over the drop, out of reach, so
     * the stream fills two bottles one after the other; looked up, the stream stops and the water stays; turned to the
     * floor and tipped again, it pours there on and on; looked up once more, then let go.
     */
    private static void fpFilm(ServerLevel l, int t) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player == null) return;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.keyUse.setDown(t >= 12 && t < 300);
            float pitch = t < 130 ? ease(t, 72, 84, 10, 52) - ease(t, 112, 122, 0, 40)
                    : ease(t, 142, 154, 12, 54) - ease(t, 262, 274, 0, 42);
            mc.player.setXRot(pitch);
            mc.player.setYRot(ease(t, 122, 138, 90, 180));
        });
    }

    /**
     * First person over a cauldron: open, gather, tip into it and keep pouring while it fills level by level (once
     * full, the stream goes into the two bottles she carries, then runs over), look up, let go.
     */
    private static void cauldronFilm(ServerLevel l, int t) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player == null) return;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.keyUse.setDown(t >= 12 && t < 196);
            mc.player.setXRot(ease(t, 74, 86, 12, 56) - ease(t, 172, 184, 0, 44));
            mc.player.setYRot(180);
        });
    }

    /**
     * Third person, as a watcher sees it: the holder lifts the saucers apart, the water gathers, she tips them and pours
     * onto the floor for a while, looks up (the stream stops, the water stays), and lets go: the saucers close on it.
     */
    private static void thirdFilm(ServerLevel l, int t) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.level == null) return;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            RemotePlayer s = standIn(mc);
            look(s, ease(t, 76, 88, 8, 50) - ease(t, 190, 202, 0, 42));
            if (t <= 2) poured = false;
            // the server puts the water where the stream lands: here the film does it
            if (!poured && com.fimkov.witchsatelier.client.VaporBubble.debugTipped(s) >= VaporBubbleItem.POUR_TICKS) {
                poured = true;
                l.getServer().execute(() -> TimedBlocks.set(l, BASE.offset(0, 1, 1), Blocks.WATER.defaultBlockState(), 130));
            }
            using(s, t >= 12 && t < 236);
        });
    }

    private static volatile boolean poured;

    /** The icon, large, on a plain ground. */
    private static final class Icon extends Screen {
        Icon() {
            super(Component.empty());
        }

        @Override
        public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
            g.fill(0, 0, width, height, 0xFF8A8F99);
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            renderBackground(g, mx, my, pt);
            float k = height * 0.6f / 16f;
            g.pose().pushPose();
            g.pose().translate(width / 2f - 8 * k, height / 2f - 8 * k, 0);
            g.pose().scale(k, k, 1);
            g.renderItem(new ItemStack(ModItems.VAPOR_BUBBLE.get()), 0, 0);
            g.pose().popPose();
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
