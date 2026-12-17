package com.fimkov.witchsatelier.client.dev;

import com.fimkov.witchsatelier.WitchsAtelier;
import com.fimkov.witchsatelier.block.PlantedRaincleaverBlock;
import com.fimkov.witchsatelier.entity.WaterHorseEntity;
import com.fimkov.witchsatelier.registry.ModEntities;
import com.fimkov.witchsatelier.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The remade Water Horse and Raincleaver for review ({@code wa201m_} stills, {@code film_wa201m_} films, made only when
 * asked for by name):
 * <ul>
 * <li>{@code wa201m_horse_turn_0..7} the horse standing, turned 45 degrees a still, and {@code wa201m_horse_night} at
 * night by its pond; {@code film_wa201m_horse_gallop} it gallops round a pond, in and out of the shallows, and
 * {@code film_wa201m_horse_ride} ridden round it, seen from behind and then from the front;</li>
 * <li>{@code wa201m_rc_turn_0..7} the Raincleaver in the air, turned 45 degrees a still; {@code wa201m_rc_1p},
 * {@code wa201m_rc_3p} held; {@code wa201m_rc_planted} planted; films {@code film_wa201m_rc_1p} and
 * {@code film_wa201m_rc_3p}: swung, then swung at a pool to cleave it.</li>
 * </ul>
 */
final class ModelShots {
    private ModelShots() {}

    private static final BlockPos BASE = VisualCheck.BASE;
    private static final int R = 22;
    /** The pond's middle, and the gallop's ring round it. */
    private static final double PX = 0.5, PZ = -8.5, RING = 6.5;
    private static WaterHorseEntity horse;

    static boolean owns(VisualCheck.Shot s) {
        return s.name().startsWith("wa201m_") || s.name().startsWith("film_wa201m_");
    }

    static List<VisualCheck.Shot> shots() {
        List<VisualCheck.Shot> out = new ArrayList<>();
        String want = System.getProperty("witchsatelier.visualcheck", "all");
        if (!want.contains("wa201m_")) return out;
        double y = BASE.getY();
        for (int i = 0; i < 8; i++) {
            int yaw = i * 45;
            out.add(new VisualCheck.Shot("wa201m_horse_turn_" + i, 40, l -> standingHorse(l, yaw, 6000),
                    new Vec3(0.5, y + 2.15, 4.9), 180, 8, false));
        }
        out.add(new VisualCheck.Shot("wa201m_horse_night", 50, l -> standingHorse(l, 150, 18000),
                new Vec3(0.5, y + 2.6, 5.8), 180, 14, false));
        for (int i = 0; i < 8; i++) {
            int yaw = i * 45;
            out.add(new VisualCheck.Shot("wa201m_rc_turn_" + i, 30, l -> floatingSword(l, yaw),
                    new Vec3(0.5, y + 2.0, 3.2), 180, 0, false));
        }
        // close on the guard and the lower blade, to hold the etched seals against the ch 10 close-up
        out.add(new VisualCheck.Shot("wa201m_rc_close", 30, l -> floatingSword(l, 0),
                new Vec3(0.35, y + 1.85, 1.45), 180, 0, false));
        out.add(new VisualCheck.Shot("wa201m_rc_1p", 40, l -> pool(l, false), new Vec3(0.5, y + 2.62, 4.5), 180, 20, true));
        out.add(new VisualCheck.Shot("wa201m_rc_3p", 40, l -> pool(l, false), new Vec3(0.5, y + 2.62, 4.5), 180, 20, true));
        // the same two with a vanilla iron sword, to hold the new model's hand poses against
        out.add(new VisualCheck.Shot("wa201m_ref_1p", 40, l -> { pool(l, false); held(l, new ItemStack(net.minecraft.world.item.Items.IRON_SWORD)); },
                new Vec3(0.5, y + 2.62, 4.5), 180, 20, true));
        out.add(new VisualCheck.Shot("wa201m_ref_3p", 40, l -> { pool(l, false); held(l, new ItemStack(net.minecraft.world.item.Items.IRON_SWORD)); },
                new Vec3(0.5, y + 2.62, 4.5), 180, 20, true));
        out.add(new VisualCheck.Shot("wa201m_rc_planted", 40, l -> pool(l, true), new Vec3(2.7, y + 2.4, 6.2), 150, 22, false));
        out.add(new VisualCheck.Shot("film_wa201m_rc_1p", 30, l -> pool(l, false), new Vec3(0.5, y + 2.62, 4.5), 180, 20, true, 170, null));
        out.add(new VisualCheck.Shot("film_wa201m_rc_3p", 30, l -> pool(l, false), new Vec3(0.5, y + 2.62, 4.5), 180, 20, true, 150, null));
        out.add(new VisualCheck.Shot("film_wa201m_horse_gallop", 30, l -> gallopStage(l), new Vec3(PX + 8, y + 3.4, PZ + 6),
                127, 16, false, 260, ModelShots::gallop));
        out.add(new VisualCheck.Shot("film_wa201m_horse_ride", 30, l -> rideStage(l), new Vec3(PX + RING, y + 2.62, PZ),
                180, 10, false, 300, (l, t) -> {
                    // the harness teleports the camera player after the stage is set, which unseats it: mount now
                    var p = VisualCheck.player(l.getServer());
                    if (t == 1 && p != null && horse != null && p.getVehicle() != horse) p.startRiding(horse, true);
                }));
        WitchsAtelier.LOGGER.info("[visualcheck] model shots: {}", out.size());
        return out;
    }

    // ---- stages ---------------------------------------------------------------------------------------------------

    /** A wide meadow with a pond in it: grass all round, sand under the water, a couple of reeds. */
    private static void meadow(ServerLevel l, long time) {
        l.setDayTime(time);
        var p = VisualCheck.player(l.getServer());
        if (p != null) {
            p.stopRiding();
            p.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
        VisualCheck.clear(l, BASE, R);
        // a planted sword cleared away drops itself: take that up too
        for (var e : l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(BASE).inflate(R + 4, 16, R + 4)))
            e.discard();
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            l.setBlock(BASE.offset(x, -1, z), Blocks.DIRT.defaultBlockState(), 2);
            l.setBlock(BASE.offset(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
        }
    }

    /** A round pond of the given radius and depth at (PX, PZ), its rim of sand. */
    private static void pond(ServerLevel l, double cx, double cz, double r, int depth) {
        for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) {
            double d = Math.hypot(x + 0.5 + Math.floor(cx) - cx, z + 0.5 + Math.floor(cz) - cz);
            BlockPos top = BASE.offset((int) Math.floor(cx) + x, 0, (int) Math.floor(cz) + z);
            if (d <= r) {
                for (int k = 0; k < depth; k++) l.setBlock(top.below(k), Blocks.WATER.defaultBlockState(), 2);
                l.setBlock(top.below(depth), Blocks.SAND.defaultBlockState(), 2);
            } else if (d <= r + 1.2) {
                l.setBlock(top, Blocks.SAND.defaultBlockState(), 2);
            }
        }
    }

    private static WaterHorseEntity spawnHorse(ServerLevel l, double x, double y, double z, float yaw, boolean ai) {
        WaterHorseEntity h = ModEntities.WATER_HORSE.get().create(l);
        if (h == null) return null;
        h.moveTo(x, y, z, yaw, 0);
        h.setYBodyRot(yaw);
        h.setYHeadRot(yaw);
        h.conjure(VisualCheck.player(l.getServer()));
        h.setNoAi(!ai);
        h.setPersistenceRequired();
        l.addFreshEntity(h);
        return h;
    }

    private static void standingHorse(ServerLevel l, int yaw, long time) {
        meadow(l, time);
        pond(l, 4.5, -3.5, 2.6, 1);
        for (int k = 0; k < 3; k++) l.setBlock(BASE.offset(-4 + k * 2, 1, -6), Blocks.SHORT_GRASS.defaultBlockState(), 2);
        horse = spawnHorse(l, 0.5, BASE.getY() + 1, 0.5, yaw, false);
    }

    private static void floatingSword(ServerLevel l, int yaw) {
        meadow(l, 6000);
        // a dark wall behind, so the pale blade shows against something
        for (int x = -4; x <= 4; x++) for (int y = 1; y <= 5; y++) l.setBlock(BASE.offset(x, y, -3), Blocks.DARK_OAK_PLANKS.defaultBlockState(), 2);
        String cmd = String.format(Locale.ROOT, "summon minecraft:item_display %.2f %.2f %.2f {item:{id:\"witchsatelier:raincleaver\",count:1},"
                        + "item_display:\"none\",Rotation:[%df,0f],transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],"
                        + "translation:[0f,0f,0f],scale:[1.8f,1.8f,1.8f]}}",
                0.5, BASE.getY() + 2.0, 0.5, yaw);
        run(l, cmd);
    }

    /** A deep pool before the camera, the Raincleaver in hand (or planted at its edge). */
    private static void pool(ServerLevel l, boolean planted) {
        meadow(l, 6000);
        pond(l, 0.5, -3.5, 3.6, 3);
        var p = VisualCheck.player(l.getServer());
        ItemStack sword = new ItemStack(ModItems.RAINCLEAVER.get());
        if (planted) {
            PlantedRaincleaverBlock.plant(l, BASE.offset(2, 1, 1), sword);
            return;
        }
        if (p != null) {
            p.setItemSlot(EquipmentSlot.MAINHAND, sword);
            p.getInventory().selected = 0;
            p.getInventory().setItem(0, sword);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
    }

    private static void held(ServerLevel l, ItemStack stack) {
        var p = VisualCheck.player(l.getServer());
        if (p != null) p.setItemSlot(EquipmentSlot.MAINHAND, stack);
    }

    private static void gallopStage(ServerLevel l) {
        meadow(l, 6000);
        pond(l, PX, PZ, 5.6, 1);
        double a = 0;
        horse = spawnHorse(l, PX + Math.cos(a) * RING, BASE.getY() + 1, PZ + Math.sin(a) * RING, 0, true);
        var p = VisualCheck.player(l.getServer());
        if (p != null) {
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }
    }

    /** Server, each film tick: the horse runs round the ring, its path dipping into the pond's shallows and out again. */
    private static void gallop(ServerLevel l, int t) {
        if (horse == null || !horse.isAlive()) return;
        double speed = Math.min(1.8, 0.4 + t * 0.04);
        double a = Math.atan2(horse.getZ() - PZ, horse.getX() - PX);
        double r = RING - 1.6 * Math.sin(a * 2 + 0.6);
        // a point a little further on round the ring: the horse's own legs carry it there
        double aim = a + 0.5;
        double tx = PX + Math.cos(aim) * r, tz = PZ + Math.sin(aim) * r;
        horse.getNavigation().stop();
        horse.getMoveControl().setWantedPosition(tx, BASE.getY() + 1, tz, speed);
    }

    private static void rideStage(ServerLevel l) {
        meadow(l, 6000);
        pond(l, PX, PZ, 5.0, 1);
        var p = VisualCheck.player(l.getServer());
        horse = spawnHorse(l, PX + RING, BASE.getY() + 1, PZ, 180, true);
        if (p != null) {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
    }

    private static void run(ServerLevel l, String cmd) {
        CommandSourceStack src = l.getServer().createCommandSourceStack().withSuppressedOutput().withPermission(4).withLevel(l);
        l.getServer().getCommands().performPrefixedCommand(src, cmd);
    }

    // ---- the client side ------------------------------------------------------------------------------------------

    static void clientTick(Minecraft mc, VisualCheck.Shot now, int timer, int filmTick) {
        String n = now.name();
        if (mc.player == null) return;
        mc.gui.getChat().clearMessages(false);
        mc.getToasts().clear();
        if ((n.equals("wa201m_rc_3p") || n.equals("wa201m_ref_3p")) && timer <= 30) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        if (n.equals("film_wa201m_rc_1p") || n.equals("film_wa201m_rc_3p")) {
            if (filmTick < 0) {
                if (n.endsWith("_3p")) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                return;
            }
            // a swing, another, then the cut at the pool, and a last swing after it
            if (filmTick == 20 || filmTick == 48) mc.player.swing(InteractionHand.MAIN_HAND);
            if (filmTick == 82 && mc.gameMode != null) mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            if (filmTick == 130) mc.player.swing(InteractionHand.MAIN_HAND);
            if (n.endsWith("_3p")) mc.player.setYRot(180 + (float) Math.sin(filmTick * 0.03) * 12);
        }
        if (n.equals("film_wa201m_horse_ride")) {
            if (filmTick < 0) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.keyUp.setDown(false);
                return;
            }
            boolean go = filmTick > 15 && filmTick < now.film() - 25;
            mc.options.keyUp.setDown(go);
            if (go) mc.player.setYRot(mc.player.getYRot() - 5.4f);
            mc.player.setXRot(18);
            if (filmTick == 160) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            if (filmTick >= now.film() - 2) mc.options.keyUp.setDown(false);
        }
    }
}
